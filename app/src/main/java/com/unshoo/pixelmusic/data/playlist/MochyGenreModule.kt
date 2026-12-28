package com.unshoo.pixelmusic.data.playlist

import android.content.Context
import com.unshoo.pixelmusic.data.model.Song
import com.unshoo.pixelmusic.data.playlist.nlp.IndexedSong
import com.unshoo.pixelmusic.data.playlist.nlp.NlpText
import com.unshoo.pixelmusic.data.stats.WrappedGenreResolver
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import timber.log.Timber
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Collections
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Port of Mochy Music's artist/song genre module (`ArtistGenres.kt` + `ListeningGenres.kt`),
 * backed by the public Apple Music / iTunes catalog and unified with [WrappedGenreResolver].
 *
 * Results are persisted in `filesDir/mochy_artist_genres.json` so Smart Mix, Wrapped, and
 * genre-based Smart Mix suggestions agree on accurate genres even for YouTube and Telegram
 * songs that carry no genre tag.
 */
@Singleton
class MochyGenreModule @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val mutex = Mutex()
    private val cacheFile by lazy { File(context.filesDir, CACHE_FILE) }

    @Volatile
    private var memoryCache: Map<String, String>? = null

    /** Artists that already returned no genre this session, so we don't re-query them. */
    private val sessionMisses: MutableSet<String> = Collections.synchronizedSet(HashSet())

    /** Incremented whenever new genres are written so [NlpPlaylistGenerator] refreshes its index. */
    private val versionCounter = AtomicInteger(0)
    val cacheVersion: Int get() = versionCounter.get()

    /** Fast, zero-network snapshot of known artist genres (`normalizedArtistKey -> genre`). */
    fun cachedArtistGenres(songs: List<Song>): Map<String, String> {
        val persisted = loadFromDisk()
        val merged = HashMap<String, String>(persisted.size + 16)
        merged.putAll(persisted)
        for (song in songs) {
            val rawName = song.primaryArtist.name.trim()
            val key = IndexedSong.metadataKey(rawName)
            if (key.isEmpty() || key in merged) continue
            WrappedGenreResolver.cachedArtistGenre(context, rawName)
                ?.let(WrappedGenreResolver::normalize)
                ?.let { merged[key] = it }
        }
        return merged
    }

    /** Fast, zero-network snapshot of per-song genres already resolved by [WrappedGenreResolver]. */
    fun cachedSongGenres(songs: List<Song>): Map<String, String> {
        val map = HashMap<String, String>()
        for (song in songs) {
            WrappedGenreResolver.cachedGenre(context, song.id)
                ?.let(WrappedGenreResolver::normalize)
                ?.let { map[song.id] = it }
        }
        return map
    }

    /**
     * Resolves missing artist genres from Apple Music / iTunes (same strategy as Mochy Music's
     * `ArtistGenres.lookUp` + `ListeningGenres.itunesGenre`), prioritized by song count in [songs].
     * Never throws; returns the number of newly cached artist genres.
     */
    suspend fun enrichMissingArtists(
        songs: List<Song>,
        maxLookups: Int = DEFAULT_MAX_LOOKUPS,
        totalBudgetMs: Long = DEFAULT_BUDGET_MS,
    ): Int = withContext(Dispatchers.IO) {
        if (songs.isEmpty() || maxLookups <= 0) return@withContext 0
        val current = HashMap(loadFromDisk())
        // Rank uncached artists with missing/unusable song tags by how many songs benefit.
        val counts = LinkedHashMap<String, Pair<String, Int>>()
        for (song in songs) {
            val existingTag = song.genre?.let(WrappedGenreResolver::normalize)
            if (existingTag != null) continue
            if (WrappedGenreResolver.cachedGenre(context, song.id) != null) continue
            val artistName = song.primaryArtist.name.trim()
            val key = IndexedSong.metadataKey(artistName)
            if (key.isEmpty() || key in current || key in sessionMisses) continue
            if (WrappedGenreResolver.cachedArtistGenre(context, artistName) != null) continue
            val prev = counts[key]
            counts[key] = if (prev == null) artistName to 1 else prev.first to (prev.second + 1)
        }
        val candidates = counts.entries
            .sortedByDescending { it.value.second }
            .take(maxLookups)
            .map { it.key to it.value.first }
        if (candidates.isEmpty()) return@withContext 0

        val newlyFound = LinkedHashMap<String, String>()
        withTimeoutOrNull(totalBudgetMs) {
            candidates.forEachIndexed { index, (key, name) ->
                if (index > 0) delay(REQUEST_DELAY_MS)
                val genre = try {
                    fetchArtistGenreFromItunes(name)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Timber.tag(TAG).d(e, "iTunes genre lookup skipped for %s", name)
                    null
                }
                if (!genre.isNullOrBlank()) {
                    newlyFound[key] = genre
                } else {
                    sessionMisses.add(key)
                }
            }
        }
        if (newlyFound.isNotEmpty()) {
            mutex.withLock {
                val updated = HashMap(loadFromDisk())
                updated.putAll(newlyFound)
                writeToDisk(updated)
                memoryCache = updated
                versionCounter.incrementAndGet()
            }
            Timber.tag(TAG).d("MochyGenreModule cached %d new artist genres from iTunes/Apple Music", newlyFound.size)
        }
        newlyFound.size
    }

    /**
     * Mochy-style iTunes / Apple Music lookup:
     * 1. `entity=musicArtist&limit=5` (exact name match first, else top hit).
     * 2. Fallback `entity=song&limit=5` for newer/regional artists without an artist genre entry.
     */
    private fun fetchArtistGenreFromItunes(artistName: String): String? {
        val clean = artistName.trim()
        if (clean.isEmpty()) return null
        val country = Locale.getDefault().country.takeIf { it.length == 2 } ?: "US"
        val encoded = URLEncoder.encode(clean, "UTF-8")

        fetchJson("https://itunes.apple.com/search?term=$encoded&media=music&entity=musicArtist&country=$country&limit=5")
            ?.optJSONArray("results")
            ?.let { results ->
                val items = (0 until results.length()).mapNotNull { results.optJSONObject(it) }
                val match = items.firstOrNull {
                    NlpText.normalize(it.optString("artistName")).trim() == NlpText.normalize(clean).trim()
                } ?: items.firstOrNull()
                match?.optString("primaryGenreName")
                    ?.let(WrappedGenreResolver::normalize)
                    ?.let { return it }
            }

        fetchJson("https://itunes.apple.com/search?term=$encoded&media=music&entity=song&country=$country&limit=5")
            ?.optJSONArray("results")
            ?.let { results ->
                val wanted = NlpText.normalize(clean).trim()
                for (i in 0 until results.length()) {
                    val item = results.optJSONObject(i) ?: continue
                    val foundArtist = NlpText.normalize(item.optString("artistName")).trim()
                    if (wanted.isEmpty() || !foundArtist.contains(wanted)) continue
                    item.optString("primaryGenreName")
                        .let(WrappedGenreResolver::normalize)
                        ?.let { return it }
                }
            }
        return null
    }

    private fun fetchJson(urlString: String): JSONObject? {
        val connection = (URL(urlString).openConnection() as HttpURLConnection).apply {
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            setRequestProperty("User-Agent", "Mozilla/5.0")
        }
        return try {
            if (connection.responseCode != HttpURLConnection.HTTP_OK) return null
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            JSONObject(body)
        } finally {
            connection.disconnect()
        }
    }

    private fun loadFromDisk(): Map<String, String> {
        memoryCache?.let { return it }
        return synchronized(this) {
            memoryCache?.let { return it }
            val loaded = try {
                if (!cacheFile.exists()) {
                    emptyMap()
                } else {
                    val json = JSONObject(cacheFile.readText())
                    buildMap {
                        val keys = json.keys()
                        while (keys.hasNext()) {
                            val key = keys.next()
                            json.optString(key)
                                .let(WrappedGenreResolver::normalize)
                                ?.let { put(key, it) }
                        }
                    }
                }
            } catch (e: Exception) {
                Timber.tag(TAG).w(e, "Failed reading %s", CACHE_FILE)
                emptyMap()
            }
            memoryCache = loaded
            loaded
        }
    }

    private fun writeToDisk(map: Map<String, String>) {
        runCatching {
            val json = JSONObject()
            map.forEach { (k, v) -> json.put(k, v) }
            val temp = File(cacheFile.parentFile, "$CACHE_FILE.tmp")
            temp.writeText(json.toString())
            if (!temp.renameTo(cacheFile)) {
                cacheFile.writeText(json.toString())
                temp.delete()
            }
        }.onFailure { Timber.tag(TAG).w(it, "Failed saving %s", CACHE_FILE) }
    }

    private companion object {
        const val TAG = "MochyGenreModule"
        const val CACHE_FILE = "mochy_artist_genres_v2.json"
        const val DEFAULT_MAX_LOOKUPS = 16
        const val DEFAULT_BUDGET_MS = 5_500L
        const val REQUEST_DELAY_MS = 220L
        const val CONNECT_TIMEOUT_MS = 4_000
        const val READ_TIMEOUT_MS = 4_000
    }
}
