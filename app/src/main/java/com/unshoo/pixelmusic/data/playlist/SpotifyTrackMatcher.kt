package com.unshoo.pixelmusic.data.playlist

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import java.io.IOException
import java.text.Normalizer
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
    private val numbers = Regex("""\d+""")
    private val featuring = Regex("""(?i)\s*[(\[]?(?:feat\.|ft\.|featuring)\s+.*""")

    private fun normalize(value: String): String =
        Normalizer.normalize(value.lowercase(), Normalizer.Form.NFKD).replace(nonLetters, "")

    private fun similarity(a: String, b: String): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.0
        if (a == b) return 1.0
        if (a.length < 3 || b.length < 3) return 0.0
        val left = a.windowed(2).toSet()
        val right = b.windowed(2).toSet()
        return 2.0 * left.intersect(right).size / (left.size + right.size)
    }

    private fun <T> best(track: SpotifyParsedTrack, results: List<SpotifyCandidate<T>>): SpotifyCandidate<T>? {
        val title = normalize(track.title.replace(featuring, ""))
        val titleNumbers = numbers.findAll(title).map { it.value }.toList()
        val artists = track.artist.split(", ", " • ").map(::normalize).filter(String::isNotBlank)
        return results.mapNotNull { song ->
            if (song.id.isBlank()) return@mapNotNull null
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
            if (artistScore < 0.5) return@mapNotNull null
            val durationScore = if (track.durationMs > 0 && song.durationSeconds != null) {
                val difference = abs(song.durationSeconds * 1000L - track.durationMs)
                if (difference > 30_000) return@mapNotNull null
                (1.0 - difference / 15_000.0).coerceAtLeast(0.0)
            } else 0.5
            song to (0.5 * titleScore + 0.3 * artistScore + 0.2 * durationScore)
        }.maxByOrNull { it.second }?.takeIf { it.second >= 0.72 }?.first
    }

    suspend fun <T> resolve(
        playlist: SpotifyParsedPlaylist,
        onProgress: (Int, Int) -> Unit,
        search: suspend (String) -> List<SpotifyCandidate<T>>
    ): SpotifyMatches<T> {
        val matched = linkedMapOf<String, T>()
        var unmatched = playlist.sourceCount - playlist.tracks.size
        var duplicates = 0
        playlist.tracks.forEachIndexed { index, track ->
            currentCoroutineContext().ensureActive()
            val query = "${track.title} ${track.artist}".trim()
            val results = try {
                search(query)
            } catch (e: IOException) {
                delay(750)
                search(query)
            }
            // Spotify often includes featured artists in both the title and subtitle.
            val simpleQuery = (track.title.replace(featuring, "") + " " + track.artist.substringBefore(", ").substringBefore(" • ")).trim()
            val song = best(track, results) ?: if (simpleQuery.isNotBlank() && simpleQuery != query) {
                best(track, search(simpleQuery))
            } else null
            when {
                song == null -> unmatched++
                song.id in matched -> duplicates++
                else -> matched[song.id] = song.value
            }
            onProgress(index + 1, playlist.tracks.size)
        }
        return SpotifyMatches(matched.values.toList(), unmatched, duplicates)
    }
}
