package com.unshoo.pixelmusic.data.repository

import android.util.Log
import android.util.LruCache
import com.unshoo.pixelmusic.data.network.canvas.CanvasApiService
import com.unshoo.pixelmusic.data.preferences.CANVAS_MODE_APPLE_ONLY
import com.unshoo.pixelmusic.data.preferences.CANVAS_MODE_ACCOUNT
import com.unshoo.pixelmusic.data.preferences.CANVAS_MODE_BOTH
import com.unshoo.pixelmusic.data.preferences.CANVAS_MODE_SPOTIFY_ONLY
import com.unshoo.pixelmusic.data.spotify.SpotifyAccountRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Looks up a looping video for a track through [CanvasApiService]: the Apple Music animated
 * album cover first, then the track's Spotify Canvas when the album has no animated cover.
 *
 * The service is unofficial and rate limited (about 60 requests a minute), so answers are cached
 * per track for the session, including "no canvas" answers, and lookups pause for a while after
 * the service says we are sending too many requests. Any failure simply means "no canvas": the
 * player keeps showing the still cover.
 */
@Singleton
class CanvasRepository @Inject constructor(
    private val api: CanvasApiService,
    private val spotifyAccountRepository: SpotifyAccountRepository
) {
    private sealed interface Entry {
        data class Found(val videoUrl: String) : Entry
        data object None : Entry
    }

    private val cache = LruCache<String, Entry>(CACHE_SIZE)

    @Volatile
    private var pausedUntilMillis = 0L

    /**
     * @param mode which source(s) to query: [CANVAS_MODE_BOTH], [CANVAS_MODE_APPLE_ONLY], or
     * [CANVAS_MODE_SPOTIFY_ONLY], or [CANVAS_MODE_ACCOUNT] for direct signed-in requests.
     * @param spotifyFirst when [mode] is [CANVAS_MODE_BOTH], try the Spotify Canvas before the
     * Apple Music animated cover. By default Apple comes first: its covers are square like the
     * cover frame and come in higher quality.
     */
    suspend fun findCanvasUrl(
        title: String,
        artist: String,
        album: String?,
        durationMillis: Long,
        mode: String = CANVAS_MODE_BOTH,
        spotifyFirst: Boolean = false
    ): String? {
        val cleanTitle = title.trim()
        val cleanArtist = primaryArtist(artist)
        if (cleanTitle.isEmpty() || cleanArtist.isEmpty()) return null

        val useAccountCanvas = mode == CANVAS_MODE_ACCOUNT || try {
            spotifyAccountRepository.shouldUseAccountCanvas()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }

        // Mode, order, and account-canvas toggle are part of the key so changes apply immediately.
        val key = "${cleanTitle.lowercase(Locale.ROOT)}|${cleanArtist.lowercase(Locale.ROOT)}|$mode|$spotifyFirst|$useAccountCanvas"
        cache.get(key)?.let { return (it as? Entry.Found)?.videoUrl }
        if (!useAccountCanvas && System.currentTimeMillis() < pausedUntilMillis) return null

        val cleanAlbum = cleanAlbum(album)
        val durationSeconds = (durationMillis / 1000).takeIf { it > 0 }
        val sources: List<suspend () -> Lookup> = if (useAccountCanvas) {
            // When Spotify canvas is enabled, use only the signed-in Spotify account and never call artwork.boidu.dev.
            listOf {
                try {
                    when (val res = spotifyAccountRepository.fetchCanvasUrl(cleanTitle, cleanArtist, durationMillis)) {
                        is SpotifyAccountRepository.SpotifyCanvasLookup.Found ->
                            res.url.takeIf { it.startsWith("https://") }?.let(Lookup::Found) ?: Lookup.None
                        SpotifyAccountRepository.SpotifyCanvasLookup.None -> Lookup.None
                        SpotifyAccountRepository.SpotifyCanvasLookup.Unavailable -> Lookup.Unknown
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.d(TAG, "Spotify account canvas lookup failed: ${e.message}")
                    Lookup.Unknown
                }
            }
        } else {
            // Apple Music animated album cover: square, up to 2160x2160. Prefer the HLS playlist (the
            // player picks a suitable variant) over the single full-size MP4.
            val apple: suspend () -> Lookup = {
                lookup {
                    api.findAnimatedArtwork(cleanTitle, cleanArtist, cleanAlbum, durationSeconds)
                        .map { it.animated ?: it.videoUrl }
                }
            }
            // Spotify Canvas via artwork.boidu.dev when the signed-in Spotify canvas toggle is off.
            val spotify: suspend () -> Lookup = {
                lookup {
                    api.findCanvas(cleanTitle, cleanArtist, cleanAlbum, durationSeconds)
                        .map { it.videoUrl }
                }
            }
            when (mode) {
                CANVAS_MODE_APPLE_ONLY -> listOf(apple)
                CANVAS_MODE_SPOTIFY_ONLY -> listOf(spotify)
                else -> if (spotifyFirst) listOf(spotify, apple) else listOf(apple, spotify)
            }
        }

        return withContext(Dispatchers.IO) {
            var allNone = true
            for (source in sources) {
                when (val result = source()) {
                    is Lookup.Found -> {
                        cache.put(key, Entry.Found(result.url))
                        return@withContext result.url
                    }
                    Lookup.Unknown -> allNone = false
                    Lookup.None -> Unit
                }
            }
            // Cache "nothing" only when every source answered definitively; after temporary
            // trouble, try again on a later play.
            if (allNone) cache.put(key, Entry.None)
            null
        }
    }

    private sealed interface Lookup {
        data class Found(val url: String) : Lookup
        data object None : Lookup
        data object Unknown : Lookup
    }

    /** Wraps a successful body into a URL; failures become [Lookup.Unknown]. */
    private inline fun <T> retrofit2.Response<T>.map(pick: (T) -> String?): Pair<Int, String?> =
        if (isSuccessful) 200 to body()?.let(pick) else code() to null

    private suspend fun lookup(call: suspend () -> Pair<Int, String?>): Lookup {
        if (System.currentTimeMillis() < pausedUntilMillis) return Lookup.Unknown
        return try {
            val (code, url) = call()
            when {
                code == 200 ->
                    url?.takeIf { it.startsWith("https://") }?.let { Lookup.Found(it) } ?: Lookup.None
                code == 429 -> {
                    pausedUntilMillis = System.currentTimeMillis() + RATE_LIMIT_PAUSE_MILLIS
                    Lookup.Unknown
                }
                else -> Lookup.Unknown // 502/503: upstream trouble, not an answer.
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.d(TAG, "Animated artwork lookup failed: ${e.message}")
            Lookup.Unknown
        }
    }

    /** The service only needs the primary artist; drop features and collaborators. */
    private fun primaryArtist(artist: String): String =
        artist.split(SEPARATORS).firstOrNull()?.trim().orEmpty()

    /**
     * YouTube rows often carry other metadata in the album slot (a duration like "4:11", a view
     * count, a year). The service matches on the album name, so send it only when it looks real.
     */
    private fun cleanAlbum(album: String?): String? {
        val value = album?.trim().orEmpty()
        return value.takeIf {
            it.isNotEmpty() &&
                !it.equals("<unknown>", ignoreCase = true) &&
                !it.equals("Unknown album", ignoreCase = true) &&
                !it.equals("Unknown", ignoreCase = true) &&
                !NOT_AN_ALBUM.matches(it)
        }
    }

    private companion object {
        val NOT_AN_ALBUM = Regex(
            """(?:\d{1,2}:)?\d{1,2}:\d{2}|\d{4}|[\d.,]+\s*[KMB]?\s*(?:views?|plays?)""",
            RegexOption.IGNORE_CASE
        )
        const val TAG = "CanvasRepository"
        const val CACHE_SIZE = 300
        const val RATE_LIMIT_PAUSE_MILLIS = 60_000L
        val SEPARATORS = Regex("""\s*(?:,|&|;|/|\bfeat\.?|\bft\.?)\s*""", RegexOption.IGNORE_CASE)
    }
}
