package com.unshoo.pixelmusic.data.service.player

import androidx.media3.common.C
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.LoadControl
import androidx.media3.exoplayer.analytics.PlayerId
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.upstream.DefaultAllocator

/** Only real rebuffer events reach this policy. Seeks are handled separately by the engine. */
internal class MonochromeStalls {
    private var lastTrack: String? = null
    private var lastStallMs = 0L

    fun reset() {
        lastTrack = null
    }

    fun timeout(track: String, positionMs: Long, nowMs: Long): Long {
        if (positionMs <= 0L) return 6_000L
        val repeated = track == lastTrack && nowMs - lastStallMs in 0L..30_000L
        lastTrack = track
        lastStallMs = nowMs
        return if (repeated) 2_000L else 4_000L
    }
}

internal object PlaybackBuffer {
    const val MONOCHROME_START_MS = 1_250
    const val MIN_MS = 20_000
    const val NEXT_US = 16_000_000L
    const val MAX_MS = 90_000
    private const val MIB = 1024 * 1024

    // A crossfade can temporarily have two independent players. Budget each separately.
    // On low-RAM / constrained devices, android:largeHeap="true" still raises maxMemory() to
    // ~512 MB, so cap explicitly instead of allowing up to 64 MB of combined audio buffers.
    fun budgetBytes(
        heapBytes: Long,
        isLowRam: Boolean = false,
        isConstrained: Boolean = false
    ): Int {
        val base = (heapBytes / 12).coerceIn(8L * MIB, 32L * MIB)
        return when {
            isLowRam -> minOf(base, 8L * MIB)
            isConstrained -> minOf(base, 12L * MIB)
            else -> base
        }.toInt()
    }

    fun canPreload(allocated: Int, budget: Int, activeLoading: Boolean, aheadUs: Long): Boolean =
        allocated < budget - MIB && (!activeLoading || aheadUs >= 30_000_000L)
}

/**
 * Keep startup independent of the refill threshold. The same allocator holds the active
 * and preloaded periods. Reserve a third of its budget for early skips, and always give
 * the current track first use of that space if its reserve is running low.
 */
@UnstableApi
internal class PlaybackLoadControl(
    private val preloadAllowed: () -> Boolean = { true },
    private val canStartEarly: () -> Boolean = { false },
    private val budget: Int = PlaybackBuffer.budgetBytes(Runtime.getRuntime().maxMemory()),
    private val memory: DefaultAllocator = DefaultAllocator(true, C.DEFAULT_BUFFER_SEGMENT_SIZE),
) : DefaultLoadControl(
    memory,
    PlaybackBuffer.MIN_MS, PlaybackBuffer.MIN_MS,
    PlaybackBuffer.MAX_MS, PlaybackBuffer.MAX_MS,
    2_500, 1_500, // startup, network and local
    5_000, 3_000, // after rebuffer
    budget * 2 / 3,
    true, true,
    0, false,
) {
    private var aheadUs = 0L

    override fun shouldStartPlayback(parameters: LoadControl.Parameters): Boolean {
        if (super.shouldStartPlayback(parameters)) return true
        return !parameters.rebuffering &&
            parameters.bufferedDurationUs >= PlaybackBuffer.MONOCHROME_START_MS * 1_000L * parameters.playbackSpeed &&
            canStartEarly()
    }

    override fun shouldContinueLoading(parameters: LoadControl.Parameters): Boolean {
        aheadUs = (parameters.bufferedDurationUs / parameters.playbackSpeed.toDouble()).toLong()
        val load = super.shouldContinueLoading(parameters)
        // Leave enough to restart even for unusually large samples or after a seek.
        return load && (memory.totalBytesAllocated < budget || aheadUs < 5_000_000L)
    }

    override fun shouldContinuePreloading(
        playerId: PlayerId,
        timeline: Timeline,
        mediaPeriodId: MediaSource.MediaPeriodId,
        bufferedDurationUs: Long,
    ): Boolean {
        if (!preloadAllowed()) return false
        val idle = super.shouldContinuePreloading(playerId, timeline, mediaPeriodId, bufferedDurationUs)
        return PlaybackBuffer.canPreload(memory.totalBytesAllocated, budget, !idle, aheadUs)
    }
}
