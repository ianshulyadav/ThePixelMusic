package com.unshoo.pixelmusic.data.lossless

import com.unshoo.pixelmusic.data.service.player.PlaybackBuffer
import kotlin.math.abs

/** Times are Media3 positions in the selected recording, never wall time or estimated bytes. */
internal object MonochromeProbe {
    const val WINDOW_MS = 20_000L

    enum class Stage { PREFETCH, PLAY, PASSED, WRONG_DURATION, TRUNCATED, STALLED }

    data class Reading(val stage: Stage, val targetMs: Long, val durationMs: Long?)

    fun evaluate(
        expectedMs: Long?,
        durationMs: Long,
        bufferedMs: Long,
        positionMs: Long,
        started: Boolean,
        ended: Boolean,
        buffering: Boolean,
    ): Reading {
        val expected = expectedMs?.takeIf { it > 0 }
        val actual = durationMs.takeIf { it > 0 }
        val target = minOf(WINDOW_MS, actual ?: expected ?: WINDOW_MS)
        val stage = when {
            actual != null && expected != null &&
                abs(expected - actual) > minOf(5_000L, expected / 20) -> Stage.WRONG_DURATION
            started && positionMs >= target -> Stage.PASSED
            ended -> Stage.TRUNCATED
            started && buffering -> Stage.STALLED
            started -> Stage.PLAY
            bufferedMs >= minOf(target, PlaybackBuffer.MONOCHROME_START_MS.toLong()) && !buffering -> Stage.PLAY
            else -> Stage.PREFETCH
        }
        return Reading(stage, target, actual)
    }
}
