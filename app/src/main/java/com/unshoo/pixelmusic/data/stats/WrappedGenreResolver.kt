package com.unshoo.pixelmusic.data.stats

import android.content.Context
import com.unshoo.pixelmusic.data.model.Song
import com.unshoo.pixelmusic.data.stats.PlaybackStatsRepository.SongPlaybackSummary
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Works out the genres behind a listening history for Pixel Wrapped.
 *
 * Streamed songs carry no genre tag (or only a source tag such as "YouTube"), so the
 * library's own tags are used where they exist, and the rest of the most played songs are
 * looked up once in the public iTunes catalogue. Results are cached on the device,
 * and each genre is weighted by the time spent listening to it.
 */
@Singleton
class WrappedGenreResolver @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    data class GenreShare(val genre: String, val durationMs: Long, val percent: Float)

    /** The genre of each song that could be resolved, by song id, from the last [resolve]. */
    @Volatile
    var songGenres: Map<String, String> = emptyMap()
        private set

    private val prefs by lazy { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE) }

    suspend fun resolve(
        songs: List<SongPlaybackSummary>,
        library: Map<String, Song>,
    ): List<GenreShare> = withContext(Dispatchers.IO) {
        val ranked = songs.sortedByDescending { it.totalDurationMs }.take(MAX_SONGS)
        val semaphore = Semaphore(PARALLEL_LOOKUPS)
        val resolved: List<Pair<SongPlaybackSummary, String?>> = withTimeoutOrNull(TOTAL_BUDGET_MS) {
            coroutineScope {
                ranked.map { song ->
                    async {
                        val tagged = library[song.songId]?.genre?.let(::normalize)
                        song to (tagged ?: semaphore.withPermit { lookup(song) })
                    }
                }.awaitAll()
            }
        } ?: ranked.map { song ->
            // Out of time: use whatever is already known.
            song to (library[song.songId]?.genre?.let(::normalize) ?: cached(song))
        }
        songGenres = resolved.mapNotNull { (song, genre) -> genre?.let { song.songId to it } }.toMap()
        val genres = resolved.map { (song, genre) -> genre to song.totalDurationMs }

        val totals = genres
            .mapNotNull { (genre, ms) -> genre?.let { it to ms } }
            .groupBy({ it.first }, { it.second })
            .mapValues { it.value.sum() }
        val sum = totals.values.sum().coerceAtLeast(1L)
        totals.entries
            .sortedByDescending { it.value }
            .map { GenreShare(it.key, it.value, it.value * 100f / sum) }
    }

    /**
     * The real genre of one song: its own tag when that is a genre, otherwise a (cached)
     * iTunes lookup. Returns null when nothing is found.
     */
    suspend fun genreFor(song: Song): String? {
        song.genre?.let(::normalize)?.let { return it }
        return withContext(Dispatchers.IO) {
            lookup(
                SongPlaybackSummary(
                    songId = song.id,
                    title = song.title,
                    artist = song.displayArtist.ifBlank { song.artist },
                    albumArtUri = null,
                    totalDurationMs = 0L,
                    playCount = 0,
                ),
            )
        }
    }

    private fun cacheKey(song: SongPlaybackSummary) = song.songId

    private fun cached(song: SongPlaybackSummary): String? =
        prefs.getString(cacheKey(song), null)?.takeIf { it != NONE }

    private suspend fun lookup(song: SongPlaybackSummary): String? {
        prefs.getString(cacheKey(song), null)?.let { return it.takeIf { v -> v != NONE } }
        val artist = song.artist.split(',', '&').first().trim()
        val title = cleanTitle(song.title)
        val result = withTimeoutOrNull(LOOKUP_TIMEOUT_MS) {
            runCatching {
                // Try the song first; when it isn't found, the artist's own songs still tell the genre.
                genreFromItunes("$artist $title", artist, title)
                    ?: genreFromItunes(artist, artist, title = null)
            }
        }
        // Remember answers and real misses; a network failure or timeout is tried again next time.
        if (result != null && result.isSuccess) {
            val genre = result.getOrNull()
            val editor = prefs.edit().putString(cacheKey(song), genre ?: NONE)
            if (genre != null && artist.isNotBlank()) editor.putString(artistKey(artist), genre)
            editor.apply()
        }
        return result?.getOrNull()
    }

    /**
     * Searches the public iTunes catalogue and returns the genre of the first song whose artist
     * matches [artist] (and whose title matches [title], when given).
     */
    private fun genreFromItunes(term: String, artist: String, title: String?): String? {
        val country = Locale.getDefault().country.takeIf { it.length == 2 } ?: "US"
        val url = URL(
            "https://itunes.apple.com/search?media=music&entity=song&limit=10" +
                "&country=$country&term=" + URLEncoder.encode(term, "UTF-8"),
        )
        val connection = (url.openConnection() as HttpURLConnection).apply {
            connectTimeout = 4_000
            readTimeout = 4_000
        }
        val body = try {
            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                throw java.io.IOException("iTunes search returned ${connection.responseCode}")
            }
            connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
        val results = JSONObject(body).optJSONArray("results") ?: return null
        val wantedArtist = simplify(artist)
        val wantedTitle = title?.let(::simplify)
        for (i in 0 until results.length()) {
            val item = results.optJSONObject(i) ?: continue
            val itemArtist = simplify(item.optString("artistName"))
            if (wantedArtist.isEmpty() || !itemArtist.contains(wantedArtist)) continue
            if (wantedTitle != null && !simplify(item.optString("trackName")).contains(wantedTitle)) continue
            normalize(item.optString("primaryGenreName"))?.let { return it }
        }
        return null
    }

    private fun simplify(value: String): String =
        value.lowercase(Locale.ROOT).replace(Regex("""[^\p{L}\p{N}]+"""), " ").trim()

    private fun cleanTitle(title: String): String =
        title.replace(Regex("""\s*[(\[].*?[)\]]"""), "").substringBefore(" - ").trim()

    companion object {
        private const val PREFS = "wrapped_genre_cache_v2"
        private const val NONE = "-"
        private const val MAX_SONGS = 40
        private const val PARALLEL_LOOKUPS = 4
        private const val LOOKUP_TIMEOUT_MS = 5_000L
        private const val TOTAL_BUDGET_MS = 12_000L

        private val NON_GENRES = setOf(
            "youtube", "youtube music", "yt music", "ytmusic", "telegram", "local", "unknown", "<unknown>", "other", "others", "none",
            "genre", "saavn", "jiosaavn", "music", "misc", "various", "all",
            "worldwide", "regional indian", "international", "global",
        )

        private val ALIASES = mapOf(
            "rap/hip hop" to "Hip-Hop & Rap",
            "hip hop" to "Hip-Hop & Rap",
            "hip-hop" to "Hip-Hop & Rap",
            "rap" to "Hip-Hop & Rap",
            "r&b" to "R&B",
            "rnb" to "R&B",
            "electro" to "Electronic",
            "dance" to "Dance",
            "films/games" to "Soundtrack",
            "film scores" to "Soundtrack",
            "indian music" to "Indian",
            "bollywood" to "Bollywood",
            "asian music" to "Asian",
            "alternative" to "Alternative",
            "singer & songwriter" to "Singer-Songwriter",
            "singer/songwriter" to "Singer-Songwriter",
            "hip-hop/rap" to "Hip-Hop & Rap",
        )

        /**
         * The saved genre of [songId] from an earlier lookup (Wrapped, song info or Listening
         * Stats), or null when it was never looked up or nothing was found.
         */
        fun cachedGenre(context: Context, songId: String): String? =
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(songId, null)?.takeIf { it != NONE }

        private fun artistKey(artist: String) = "artist:" + artist.trim().lowercase(Locale.ROOT)

        fun cachedArtistGenre(context: Context, artist: String): String? {
            val primary = artist.split(',', '&').first().trim()
            if (primary.isBlank()) return null
            return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(artistKey(primary), null)
        }

        /** Cleans a raw genre tag; returns null for tags that are not real genres. */
        fun normalize(raw: String): String? {
            val first = raw.split(';', '/', ',').first().trim().takeIf { it.isNotEmpty() } ?: return null
            val full = raw.trim().lowercase(Locale.ROOT)
            ALIASES[full]?.let { return it }
            val key = first.lowercase(Locale.ROOT)
            if (key in NON_GENRES) return null
            ALIASES[key]?.let { return it }
            return first.split(' ').joinToString(" ") { word ->
                word.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.ROOT) else it.toString() }
            }
        }
    }
}
