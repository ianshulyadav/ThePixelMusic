package com.unshoo.pixelmusic.data.remote.youtube

import com.unshoo.pixelmusic.data.preferences.StreamingAudioQuality
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withTimeoutOrNull
import unshoo.ianshulyadav.pixelmusic.innertube.PlaybackAuthState
import unshoo.ianshulyadav.pixelmusic.innertube.models.response.PlayerResponse.StreamingData.Format

/** Only YouTube decides which formats the current account can play on a given track. */
internal object YouTubePlaybackPolicy {
    const val OPUS_HIGH = 774
    const val AAC_HIGH = 141
    const val AUTO_HIGH_MIN_KBPS = 3_500

    fun isPremiumItag(itag: Int?): Boolean = itag == OPUS_HIGH || itag == AAC_HIGH

    fun isPremiumUrl(url: String?): Boolean {
        if (url.isNullOrBlank() || !url.contains(".googlevideo.com/")) return false
        return isPremiumItag(url.substringAfter("itag=", "").substringBefore('&').toIntOrNull())
    }

    // Permit the 1.25 s initial buffer for standard and high-quality Opus/AAC
    // on a stable link. Media3 still applies the full rebuffer and refill thresholds.
    fun canStartEarly(url: String?, metered: Boolean, unstable: Boolean, downstreamKbps: Int): Boolean {
        if (metered || unstable || downstreamKbps < AUTO_HIGH_MIN_KBPS || url == null) return false
        if (!url.contains(".googlevideo.com/")) return false
        return when (url.substringAfter("itag=", "").substringBefore('&').toIntOrNull()) {
            OPUS_HIGH, AAC_HIGH, 251, 140 -> true
            else -> false
        }
    }

    fun highFormat(itag: String): Pair<Int, String>? = when (itag.toIntOrNull()) {
        OPUS_HIGH -> 256_000 to "audio/webm; codecs=\"opus\""
        AAC_HIGH -> 256_000 to "audio/mp4; codecs=\"mp4a.40.2\""
        else -> null
    }

    // Emergency low-bitrate retries must never overwrite higher-quality cache slots.
    fun cacheKeys(videoId: String, target: String, low: Boolean, fallback: Boolean): List<String> = when {
        low -> listOf(target, "${videoId}_low")
        fallback -> listOf("${videoId}_low")
        else -> listOf(target)
    }

    // Compare nominal kbps across codecs (5% VBR tolerance); input order breaks ties by codec rank.
    fun <T> selectFallback(
        streams: List<T>,
        low: Boolean,
        ceilingKbps: Int,
        kbps: (T) -> Int,
    ): T? {
        val known = streams.filter { kbps(it) > 0 }
        if (known.isEmpty()) return streams.firstOrNull()
        if (low) return known.minByOrNull(kbps)
        if (ceilingKbps <= 0) return known.maxByOrNull(kbps)
        val toleratedCeiling = (ceilingKbps * 105) / 100
        return known.filter { kbps(it) <= toleratedCeiling }.maxByOrNull(kbps)
            ?: known.minByOrNull(kbps)
    }

    /**
     * Tracks repeated failures/timeouts of signed-in WEB_REMIX requests (common on free accounts
     * without Premium audio or when WEB_REMIX is throttled) so High/Auto stops paying a 1.5-4.5s
     * penalty on every track. Resets on success or session change.
     */
    internal class MusicHealth(
        private val failureThreshold: Int = 3,
        private val pauseDurationMs: Long = 20 * 60 * 1000L,
        private val nowMs: () -> Long = System::currentTimeMillis,
    ) {
        @Volatile private var consecutiveFailures = 0
        @Volatile private var pausedUntilMs = 0L

        fun shouldPreferMusic(): Boolean = nowMs() >= pausedUntilMs

        @Synchronized
        fun recordSuccess() {
            consecutiveFailures = 0
            pausedUntilMs = 0L
        }

        @Synchronized
        fun recordFailure() {
            if (++consecutiveFailures >= failureThreshold) {
                consecutiveFailures = 0
                pausedUntilMs = nowMs() + pauseDurationMs
            }
        }

        @Synchronized
        fun reset() {
            consecutiveFailures = 0
            pausedUntilMs = 0L
        }
    }

    enum class Mode { STANDARD, HIGH, AUTO }

    fun mode(
        configured: StreamingAudioQuality?,
        maxBitrateKbps: Int,
        lowQuality: Boolean,
        auth: PlaybackAuthState,
        usePremium: Boolean = true,
    ): Mode = when {
        lowQuality || maxBitrateKbps > 0 || !auth.hasLoginCookie || !usePremium -> Mode.STANDARD
        configured == StreamingAudioQuality.HIGH || configured == StreamingAudioQuality.LOSSLESS -> Mode.HIGH
        configured == StreamingAudioQuality.AUTO -> Mode.AUTO
        else -> Mode.STANDARD
    }

    // High is a VBR tier. A 774 response can legitimately report a peak above 256 kbps.
    fun musicCandidates(formats: List<Format>): List<Format> = formats
        .filter {
            it.mimeType.startsWith("audio/", ignoreCase = true) && it.bitrate > 0 &&
                (!it.url.isNullOrBlank() || !it.signatureCipher.isNullOrBlank() || !it.cipher.isNullOrBlank())
        }
        .sortedWith(
            compareByDescending<Format> {
                when (it.itag) {
                    OPUS_HIGH -> 2
                    AAC_HIGH -> 1
                    else -> 0
                }
            }.thenByDescending { it.bitrate }
                .thenByDescending { it.mimeType.contains("opus", ignoreCase = true) }
                .thenByDescending { !it.url.isNullOrBlank() }
        )

    internal const val HIGH_HEAD_START_MS = 1_500L
    internal const val READY_FALLBACK_GRACE_MS = 500L
    internal const val MUSIC_TIMEOUT_MS = 4_500L

    /**
     * Race player responses only. The caller publishes the winner and opens a single media URL.
     * High gives Music a head start, then warms the fallback and gives Music a short grace period
     * once a usable fallback is ready. Auto takes the first successful result. A failure never
     * beats a pending success or cuts off Music's deadline.
     */
    suspend fun <T : Any> resolve(
        mode: Mode,
        music: suspend () -> T?,
        direct: suspend () -> T?,
    ): T? {
        if (mode == Mode.STANDARD) return direct()
        return coroutineScope {
            val account = async { withTimeoutOrNull(MUSIC_TIMEOUT_MS) { attempt(music) } }
            val guest = async {
                if (mode == Mode.HIGH) {
                    withTimeoutOrNull(HIGH_HEAD_START_MS) { account.join() }
                    if (account.isCompleted && account.await() != null) return@async null
                }
                attempt(direct)
            }
            try {
                if (mode == Mode.HIGH) {
                    select<T?> {
                        account.onAwait { it ?: guest.await() }
                        guest.onAwait { ready ->
                            if (ready == null) account.await()
                            else withTimeoutOrNull(READY_FALLBACK_GRACE_MS) { account.await() } ?: ready
                        }
                    }
                } else {
                    select {
                        account.onAwait { it ?: guest.await() }
                        guest.onAwait { it ?: account.await() }
                    }
                }
            } finally {
                account.cancel()
                guest.cancel()
            }
        }
    }

    private suspend fun <T> attempt(request: suspend () -> T?): T? = try {
        request().also { currentCoroutineContext().ensureActive() }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        currentCoroutineContext().ensureActive()
        null
    }
}
