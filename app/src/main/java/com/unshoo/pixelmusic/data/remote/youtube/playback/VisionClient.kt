package com.unshoo.pixelmusic.data.remote.youtube.playback

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Direct client order adapted from LastWave Native e226878 (GPL-3.0).
 * InnerTubeX calls version 0.1 VISIONOS_0_1 and version 1.02 VISIONOS.
 * Both attempts share the outer resolution budget with automatic extraction.
 */
internal object VisionClient {
    // The first attempt also loads the watch configuration. Leave time for automatic extraction.
    private val profiles = linkedMapOf("VISIONOS_0_1" to 1_200L, "VISIONOS" to 600L)
    val excludedOnFallback: Set<String> = profiles.keys

    suspend fun resolve(
        ceilingKbps: Int,
        request: suspend (String) -> PlaybackAudio?,
    ): PlaybackAudio? {
        for ((profile, budgetMs) in profiles) {
            currentCoroutineContext().ensureActive()
            val audio = try {
                withTimeoutOrNull(budgetMs) { request(profile) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
            if (audio != null && audio.usable(System.currentTimeMillis(), ceilingKbps)) return audio
        }
        currentCoroutineContext().ensureActive()
        return null
    }
}
