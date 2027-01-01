package com.unshoo.pixelmusic.data.service.player

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.selects.select

internal sealed interface StreamRaceResult {
    /** The higher-quality stream won before playback started (no swap needed). */
    data class Preferred(val url: String) : StreamRaceResult

    /** The fastest fallback stream is ready first; keep awaiting [upgrade] to swap in place. */
    data class FastWithPendingUpgrade(
        val fastUrl: String,
        val upgrade: Deferred<String?>,
    ) : StreamRaceResult

    /** No pending upgrade remains; use [url] directly (or null if both failed). */
    data class FastOnly(val url: String?) : StreamRaceResult
}

/**
 * Races [fast] against [preferred] without making playback wait for the slower lookup:
 * - If [preferred] returns a non-blank URL first, cancel [fast] and start on [preferred].
 * - If [fast] returns a non-blank URL first, return it immediately and keep [preferred] running
 *   so the caller can seamlessly upgrade in place if it succeeds.
 * - If either finishes with null/blank/exception, wait for the other.
 */
internal suspend fun raceFastAndPreferred(
    fast: Deferred<String?>,
    preferred: Deferred<String?>,
): StreamRaceResult {
    return select {
        preferred.onAwait { preferredUrl ->
            if (!preferredUrl.isNullOrBlank()) {
                fast.cancel()
                StreamRaceResult.Preferred(preferredUrl)
            } else {
                StreamRaceResult.FastOnly(fast.awaitOrNull()?.takeIf { it.isNotBlank() })
            }
        }
        fast.onAwait { fastUrl ->
            if (!fastUrl.isNullOrBlank()) {
                if (preferred.isCompleted) {
                    val readyPreferred = preferred.awaitOrNull()?.takeIf { it.isNotBlank() }
                    if (readyPreferred != null) {
                        StreamRaceResult.Preferred(readyPreferred)
                    } else {
                        StreamRaceResult.FastOnly(fastUrl)
                    }
                } else {
                    StreamRaceResult.FastWithPendingUpgrade(fastUrl = fastUrl, upgrade = preferred)
                }
            } else {
                val fallbackPreferred = preferred.awaitOrNull()?.takeIf { it.isNotBlank() }
                if (fallbackPreferred != null) {
                    StreamRaceResult.Preferred(fallbackPreferred)
                } else {
                    StreamRaceResult.FastOnly(null)
                }
            }
        }
    }
}

private suspend fun Deferred<String?>.awaitOrNull(): String? = try {
    await()
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (_: Exception) {
    null
}

internal const val SEAMLESS_SWAP_DURATION_TOLERANCE_MS = 2_000L
internal const val SEAMLESS_SWAP_ALIGNED_DRIFT_MS = 40L
// When Bluetooth/AudioTrack jitter leaves 41..100ms residual drift, sourceSwapFadeDurationMs
// drops to the 96ms complementary smoothstep fade instead of staying stuck on lossy audio.
internal const val SEAMLESS_SWAP_AUTO_MAX_DRIFT_MS = 100L
// Separate AudioTrack clock readouts jump in ~20-45ms bursts during a live fade even when locked.
internal const val SEAMLESS_SWAP_MID_FADE_DRIFT_MS = 140L
internal const val SEAMLESS_SWAP_ALIGNED_FADE_MS = 320L
internal const val SEAMLESS_SWAP_LOCKED_FADE_MS = 480L
internal const val SEAMLESS_SWAP_NEAR_ALIGNED_FADE_MS = 220L
internal const val SEAMLESS_SWAP_UNALIGNED_FADE_MS = 140L
internal const val SEAMLESS_SWAP_LOCKED_DRIFT_MS = 15L
internal const val SEAMLESS_SWAP_PAUSE_SYNC_TRIGGER_MS = 12L

/**
 * Complementary crossfade gains for two renditions of the same song.
 * Unlike equal-power (cos/sin), which sums to +3 dB when aligned audio is phase-coherent,
 * linear gains sum to 1.0 (0 dB) so the switch produces no audible loudness swell.
 */
internal fun sourceSwapFadeGains(progress: Float, restVolume: Float): Pair<Float, Float> {
    val x = progress.coerceIn(0f, 1f)
    val p = x * x * (3f - 2f * x)  // Ease both endpoints while keeping total gain constant.
    val rest = restVolume.coerceIn(0f, 1f)
    return (rest * (1f - p)).coerceIn(0f, 1f) to (rest * p).coerceIn(0f, 1f)
}

/**
 * Smoothly blends loudness/tonal differences between Opus and FLAC:
 * tighter sync allows a longer 0 dB linear smoothstep fade without comb/echo artifacts.
 */
internal fun sourceSwapFadeDurationMs(driftMs: Long): Long {
    val absDrift = kotlin.math.abs(driftMs)
    return when {
        absDrift <= SEAMLESS_SWAP_LOCKED_DRIFT_MS -> SEAMLESS_SWAP_LOCKED_FADE_MS
        absDrift <= 30L -> SEAMLESS_SWAP_ALIGNED_FADE_MS
        absDrift <= 45L -> SEAMLESS_SWAP_NEAR_ALIGNED_FADE_MS
        else -> SEAMLESS_SWAP_UNALIGNED_FADE_MS
    }
}

/** True when both durations are known and differ enough to indicate different edits/masters. */
internal fun shouldAbortAutoSwapForDurationMismatch(
    outgoingDurationMs: Long,
    incomingDurationMs: Long,
    maxDiffMs: Long = SEAMLESS_SWAP_DURATION_TOLERANCE_MS,
): Boolean {
    if (outgoingDurationMs <= 0L || incomingDurationMs <= 0L) return false
    return kotlin.math.abs(outgoingDurationMs - incomingDurationMs) > maxDiffMs
}

// A READY callback can precede actual audio playout. Require two stable clock samples.
internal fun sourceClocksAligned(previousMs: Long, currentMs: Long): Boolean =
    previousMs in -6L..6L && currentMs in -6L..6L &&
        kotlin.math.abs(currentMs - previousMs) <= 6L

internal const val SEAMLESS_SWAP_SLEW_WINDOW_MS = 120L
internal const val SEAMLESS_SWAP_MAX_SLEW_START_MS = 450L
internal const val SEAMLESS_SWAP_MAX_LEAD_MS = 1_500L
internal const val SEAMLESS_SWAP_AUTO_PREROLL_MS = 5_500L
internal const val SEAMLESS_SWAP_MANUAL_PREROLL_MS = 3_500L
internal const val SEAMLESS_SWAP_PREROLL_TAIL_GUARD_MS = 5_000L
// On-device Bluetooth logs showed a 120ms pre-trigger consistently started incoming 126-179ms ahead
// of outgoing, causing SonicAudioProcessor overshoot during slew. Trigger at rendezvous instead.
internal const val SEAMLESS_SWAP_RENDEZVOUS_LEAD_MS = 0L

/**
 * Picks a future timestamp ahead of [outgoingPosMs] so a remote replacement stream can buffer
 * completely while paused, eliminating seek-chasing HTTP rebuffers. Returns null when the track
 * is too close to ending to swap cleanly.
 */
internal fun computeSwapRendezvousPosMs(
    outgoingPosMs: Long,
    outgoingDurationMs: Long,
    speed: Float,
    basePrerollMs: Long,
): Long? {
    val safeSpeed = speed.coerceAtLeast(1f)
    val prerollMs = (basePrerollMs * safeSpeed).toLong()
    val target = outgoingPosMs.coerceAtLeast(0L) + prerollMs
    if (outgoingDurationMs > 0L && target + SEAMLESS_SWAP_PREROLL_TAIL_GUARD_MS >= outgoingDurationMs) {
        return null
    }
    return target
}

/**
 * Silent speed multiplier that smoothly phase-locks a muted incoming ExoPlayer to the active
 * stream without issuing extra HTTP seeks or decoder flushes.
 * Positive [driftMs] means incoming is behind (speed up slightly); negative means ahead (slow down).
 */
internal fun sourceSlewSpeedFactor(driftMs: Long): Float {
    val absDrift = kotlin.math.abs(driftMs)
    val mag = when {
        absDrift <= 4L -> return 1f
        absDrift >= 120L -> 0.08f
        absDrift >= 40L -> 0.05f
        absDrift >= 16L -> 0.025f
        else -> 0.012f
    }
    return if (driftMs > 0L) 1f + mag else 1f - mag
}

internal fun sourceSwapHasBuffer(bufferMs: Long, speed: Float): Boolean =
    bufferMs >= (900L * speed.coerceAtLeast(1f)).toLong()

/**
 * Avoids mutating playbackParameters when the incoming stream is already within the
 * acceptable swap threshold, since toggling SonicAudioProcessor on software decoders
 * (e.g. FFmpeg FLAC) can stall the incoming player by ~120-220ms.
 */
internal fun shouldSkipSourceSlew(driftMs: Long, maxAllowedDriftMs: Long): Boolean =
    kotlin.math.abs(driftMs) <= maxAllowedDriftMs.coerceAtLeast(0L)

/**
 * When the incoming player starts ahead of outgoing (negative drift), pausing it briefly until
 * outgoing catches up aligns both streams from RAM without touching playbackParameters
 * (which can stall software FFmpeg FLAC via SonicAudioProcessor).
 */
internal fun shouldPauseSyncIncoming(driftMs: Long): Boolean =
    driftMs < -SEAMLESS_SWAP_PAUSE_SYNC_TRIGGER_MS && driftMs >= -SEAMLESS_SWAP_MAX_SLEW_START_MS

/** Positive drift means the new stream is behind. A stream ahead needs an earlier seek. */
internal fun correctedSourceLeadMs(
    previousLead: Long,
    drift: Long,
    maxLeadMs: Long = 250L,
): Long = (previousLead + drift).coerceIn(-maxLeadMs, maxLeadMs)

/**
 * Prevents a pinned session stream from hijacking an explicit HTTP(S) replacement URL
 * targeting a different format/provider cache key (e.g. YouTube itag 251 -> 774 or JioSaavn).
 */
internal fun shouldApplyPinnedStream(
    scheme: String?,
    explicitCacheKey: String?,
    pinnedCacheKey: String,
): Boolean {
    if ((scheme == "http" || scheme == "https") && !explicitCacheKey.isNullOrBlank()) {
        return explicitCacheKey == pinnedCacheKey
    }
    return true
}
