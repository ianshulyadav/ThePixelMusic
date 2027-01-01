package com.unshoo.pixelmusic.data.remote.youtube.playback

import com.unshoo.pixelmusic.data.preferences.PlayerStreamClient
import com.unshoo.pixelmusic.data.remote.youtube.YouTubePlaybackPolicy
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeoutOrNull
import java.net.URI

/** The URL can contain a signed query. Avoid data-class logging of streams and headers. */
internal class PlaybackAudio(
    val url: String,
    val mimeType: String?,
    val bitrate: Int?,
    // A null header set uses the player's existing URL-based client profile.
    val headers: Map<String, String>?,
    val expiresAtMs: Long?,
    val playbackUrl: String? = null,
    val watchtimeUrl: String? = null,
    val requiredRangeBytes: Long? = null,
) {
    fun usable(nowMs: Long, ceilingKbps: Int): Boolean {
        val uri = runCatching { URI(url) }.getOrNull() ?: return false
        if (uri.scheme != "https" || uri.userInfo != null || uri.host?.endsWith(".googlevideo.com") != true) return false
        if (mimeType != null && !mimeType.startsWith("audio/")) return false
        // Match the engine's freshness gate. ChunkedDataSource needs clen to split the request.
        val params = uri.rawQuery?.split('&') ?: return false
        fun number(key: String) = params.firstOrNull { it.startsWith("$key=") }?.substringAfter('=')?.toLongOrNull()
        val expiry = number("expire") ?: return false
        if (expiry <= nowMs / 1000 + 900 || (expiresAtMs != null && expiresAtMs <= nowMs + 900_000L)) return false
        if (requiredRangeBytes != null && (requiredRangeBytes < 1_048_576L || (number("clen") ?: 0) <= 0)) return false
        // YouTube's nominal 128 and 256 kbps encodes can be slightly above the advertised rate.
        return ceilingKbps <= 0 || (bitrate != null && bitrate in 1..(ceilingKbps * 1050))
    }
}

/** Share only non-sensitive media headers by exact URL, never by video ID or host. */
internal class MediaHeaders(private val capacity: Int = 200) {
    private val entries = LinkedHashMap<String, Map<String, String>>(16, 0.75f, true)

    @Synchronized fun remember(audio: PlaybackAudio) {
        if (audio.headers == null) return
        entries[audio.url] = audio.headers.filterKeys {
            it.lowercase() in ALLOWED
        }
        if (entries.size > capacity) entries.remove(entries.keys.first())
    }

    @Synchronized operator fun get(url: String): Map<String, String>? = entries[url]
    @Synchronized fun clear() = entries.clear()

    private companion object {
        val ALLOWED = setOf("user-agent", "origin", "referer", "accept", "accept-language")
    }
}

/** Leave time in the player's primary budget for the existing resolver. A parent timeout must win. */
internal suspend fun resolvePlaybackAudio(
    modern: suspend () -> PlaybackAudio?,
    legacy: suspend () -> Triple<String, String?, Int?>,
    onSelected: (PlaybackAudio) -> Unit,
    ceilingKbps: Int,
    client: PlayerStreamClient,
    mode: YouTubePlaybackPolicy.Mode = YouTubePlaybackPolicy.Mode.STANDARD,
    music: suspend () -> PlaybackAudio? = { null },
    directFallback: suspend () -> PlaybackAudio? = { null },
    cleanVision: suspend () -> PlaybackAudio? = { null },
    modernTimeoutMs: Long = 2_400L,
): Triple<String, String?, Int?> {
    suspend fun resolveModern(): PlaybackAudio? {
        if (!client.usesInnerTubeX) return null
        val audio = try {
            withTimeoutOrNull(modernTimeoutMs) { modern() }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
        currentCoroutineContext().ensureActive()
        return audio?.takeIf { it.usable(System.currentTimeMillis(), ceilingKbps) }
    }
    currentCoroutineContext().ensureActive()
    val audio = YouTubePlaybackPolicy.resolve(mode, music) {
        cleanVision()?.takeIf { it.usable(System.currentTimeMillis(), ceilingKbps) }
            ?: resolveModern()
            ?: directFallback()
    }
    currentCoroutineContext().ensureActive()
    if (audio == null) return legacy()
    onSelected(audio)
    return Triple(audio.url, audio.mimeType, audio.bitrate)
}
