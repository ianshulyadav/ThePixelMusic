package com.unshoo.pixelmusic.data.service.player

import androidx.media3.common.C
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.LoadControl
import androidx.media3.exoplayer.analytics.PlayerId
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.upstream.DefaultAllocator

internal object PlaybackBuffer {
    const val MIN_MS = 20_000
    const val NEXT_US = 16_000_000L
    const val MAX_MS = 90_000
    private const val MIB = 1024 * 1024

    // A crossfade can temporarily have two independent players. Budget each separately.
    fun budgetBytes(heapBytes: Long): Int =
        (heapBytes / 12).coerceIn(8L * MIB, 32L * MIB).toInt()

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
