package com.unshoo.pixelmusic.data.playlist

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.IOException
import java.text.Normalizer
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs

internal data class SpotifyCandidate<T>(
    val id: String,
    val title: String,
    val artists: List<String>,
    val durationSeconds: Int?,
    val value: T
)

internal data class SpotifyMatches<T>(
    val songs: List<T>,
    val unmatched: Int,
    val duplicates: Int
)

internal object SpotifyTrackMatcher {
    private val nonLetters = Regex("[^\\p{L}\\p{N}]")
    private val words = Regex("[^\\p{L}\\p{N}]+")
    private val numbers = Regex("""\d+""")
    private val featuring = Regex("""(?i)\s*[(\[]?(?:feat\.|ft\.|featuring)\s+.*""")
    private val spotifyWithCredit = Regex("""(?i)\(with\s+""")
    private val spotifyDashTail = Regex("""^(.*\S)\s+-\s+([^-()]+)$""")
    private val takeWords = setOf(
        "live", "remix", "remixes", "rmx", "karaoke", "cover", "instrumental",
        "slowed", "sped", "spedup", "nightcore", "acoustic", "demo", "extended",
        "unplugged", "vip", "8d", "lofi", "reverb", "rework", "bootleg", "flip",
        "mashup", "acapella", "acappella"
    )

    /** Spotify writes "Song - Live" and "Song (with X)"; YouTube Music writes "Song (Live)" and "Song (feat. X)". */
    internal fun youTubeStyleTitle(title: String): String = title
        .replace(spotifyWithCredit, "(feat. ")
        .replace(spotifyDashTail, "$1 ($2)")

    private fun normalize(value: String): String =
        Normalizer.normalize(value.lowercase(), Normalizer.Form.NFKD).replace(nonLetters, "")

    private fun takeTokens(title: String, ignore: Set<String>): Set<String> =
        Normalizer.normalize(title.lowercase(), Normalizer.Form.NFKD)
            .split(words)
            .filter { it in takeWords && it !in ignore }
            .toSet()

    private fun isSameTake(candidateTitle: String, wantedTitle: String, artistsText: String, candidateArtists: List<String>): Boolean {
        val ignore = buildSet {
            addAll(Normalizer.normalize(artistsText.lowercase(), Normalizer.Form.NFKD).split(words))
            candidateArtists.forEach { artist ->
                addAll(Normalizer.normalize(artist.lowercase(), Normalizer.Form.NFKD).split(words))
            }
        }
        return takeTokens(candidateTitle, ignore) == takeTokens(wantedTitle, ignore)
    }

    private fun similarity(a: String, b: String): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.0
        if (a == b) return 1.0
        if (a.length < 3 || b.length < 3) return 0.0
        val left = a.windowed(2).toSet()
        val right = b.windowed(2).toSet()
        return 2.0 * left.intersect(right).size / (left.size + right.size)
    }

    internal fun <T> best(track: SpotifyParsedTrack, results: List<SpotifyCandidate<T>>): SpotifyCandidate<T>? {
        val wantedTitle = youTubeStyleTitle(track.title)
        val title = normalize(wantedTitle.replace(featuring, ""))
        val titleNumbers = numbers.findAll(title).map { it.value }.toList()
        val artists = track.artist.split(", ", " • ").map(::normalize).filter(String::isNotBlank)
        return results.mapNotNull { song ->
            if (song.id.isBlank()) return@mapNotNull null
            if (!isSameTake(song.title, wantedTitle, track.artist, song.artists)) return@mapNotNull null
            val candidateTitle = normalize(song.title.replace(featuring, ""))
            if (titleNumbers.isNotEmpty() && numbers.findAll(candidateTitle).map { it.value }.toList() != titleNumbers) {
                return@mapNotNull null
            }
            val titleScore = similarity(title, candidateTitle)
            if (titleScore < 0.65) return@mapNotNull null
            val artistScore = if (artists.isEmpty()) 0.5 else song.artists.maxOfOrNull { name ->
                val artist = normalize(name)
                artists.maxOf { similarity(it, artist) }
            } ?: 0.0
            val durationDiffMs = if (track.durationMs > 0 && song.durationSeconds != null) {
                abs(song.durationSeconds * 1000L - track.durationMs)
            } else null
            if (durationDiffMs != null && durationDiffMs > 30_000) return@mapNotNull null
            val durationScore = if (durationDiffMs != null) {
                (1.0 - durationDiffMs / 15_000.0).coerceAtLeast(0.0)
            } else 0.5
            // Runtime-confirmed title match handles composer-vs-singer credits on soundtracks,
            // scored strictly lower than an artist match so exact artist matches always win.
            val runtimeConfirmed = artistScore < 0.5 &&
                titleScore >= 0.95 &&
                durationDiffMs != null &&
                durationDiffMs <= 5_000L
            if (artistScore < 0.5 && !runtimeConfirmed) return@mapNotNull null
            val effectiveArtistScore = if (runtimeConfirmed) 0.30 else artistScore
            song to (0.5 * titleScore + 0.3 * effectiveArtistScore + 0.2 * durationScore)
        }.maxByOrNull { it.second }?.takeIf { it.second >= 0.72 }?.first
    }

    internal fun simpleQuery(track: SpotifyParsedTrack): String {
        val cleanedTitle = youTubeStyleTitle(track.title)
        return (cleanedTitle.replace(featuring, "") + " " + track.artist.substringBefore(", ").substringBefore(" • ")).trim()
    }

    internal suspend fun <T> matchOne(
        track: SpotifyParsedTrack,
        search: suspend (String) -> List<SpotifyCandidate<T>>
    ): SpotifyCandidate<T>? {
        val cleanedTitle = youTubeStyleTitle(track.title)
        val query = "$cleanedTitle ${track.artist}".trim()
        val results = try {
            search(query)
        } catch (e: IOException) {
            delay(750)
            search(query)
        }
        // Spotify often includes featured artists in both the title and subtitle.
        val simpleQuery = simpleQuery(track)
        return best(track, results) ?: if (simpleQuery.isNotBlank() && simpleQuery != query) {
            best(track, search(simpleQuery))
        } else null
    }

    suspend fun <T> resolve(
        playlist: SpotifyParsedPlaylist,
        onProgress: (Int, Int) -> Unit,
        checkpoint: (suspend (List<T>) -> Unit)? = null,
        concurrency: Int = 1,
        search: suspend (String) -> List<SpotifyCandidate<T>>
    ): SpotifyMatches<T> {
        val matched = linkedMapOf<String, T>()
        var unmatched = playlist.sourceCount - playlist.tracks.size
        var duplicates = 0
        if (concurrency <= 1 || playlist.tracks.size <= 1) {
            playlist.tracks.forEachIndexed { index, track ->
                currentCoroutineContext().ensureActive()
                val song = matchOne(track, search)
                when {
                    song == null -> unmatched++
                    song.id in matched -> duplicates++
                    else -> matched[song.id] = song.value
                }
                onProgress(index + 1, playlist.tracks.size)
                if (checkpoint != null && index < playlist.tracks.lastIndex &&
                    (index == 4 || (index + 1) % 25 == 0)) {
                    checkpoint(matched.values.toList())
                }
            }
            return SpotifyMatches(matched.values.toList(), unmatched, duplicates)
        }

        val limiter = Semaphore(concurrency.coerceIn(1, 4))
        val done = AtomicInteger(0)
        val total = playlist.tracks.size
        val results = coroutineScope {
            playlist.tracks.map { track ->
                async {
                    limiter.withPermit {
                        currentCoroutineContext().ensureActive()
                        matchOne(track, search).also {
                            onProgress(done.incrementAndGet(), total)
                        }
                    }
                }
            }.awaitAll()
        }
        for (song in results) {
            when {
                song == null -> unmatched++
                song.id in matched -> duplicates++
                else -> matched[song.id] = song.value
            }
        }
        return SpotifyMatches(matched.values.toList(), unmatched, duplicates)
    }
}
