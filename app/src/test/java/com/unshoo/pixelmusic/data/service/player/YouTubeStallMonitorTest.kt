package com.unshoo.pixelmusic.data.service.player

import com.unshoo.pixelmusic.data.service.player.YouTubeStallMonitor.Action.*
import org.junit.Assert.assertEquals
import org.junit.Test

class YouTubeStallMonitorTest {
    private val monitor = YouTubeStallMonitor()
    private fun sample(now: Long, position: Long = 5000, buffer: Long = 5000, playing: Boolean = false,
                       id: String = "song", index: Int = 0) =
        monitor.sample(id, index, position, buffer, playing, now)

    @Test fun coldStartAllowsFullResolveAndOnlyOneRetry() {
        assertEquals(WAIT, sample(0, 0))
        assertEquals(WAIT, sample(24000, 0))
        assertEquals(REFRESH, sample(26000, 0))
        assertEquals(STOP, sample(52000, 0))
    }

    @Test fun bufferingProgressAndSeeksRestartTheTimer() {
        assertEquals(WAIT, sample(0))
        assertEquals(WAIT, sample(10000, buffer = 6000))
        assertEquals(WAIT, sample(20000, position = 60000))
        assertEquals(REFRESH, sample(32000, position = 60000))
    }

    @Test fun pauseOrNewItemCannotInheritAStaleRetry() {
        sample(0)
        assertEquals(REFRESH, sample(12000))
        monitor.reset()
        assertEquals(WAIT, sample(80000))
        assertEquals(REFRESH, sample(92000))
        assertEquals(WAIT, sample(104000, index = 1))
        assertEquals(WAIT, sample(116000, id = "next", index = 1))
        assertEquals(REFRESH, sample(128000, id = "next", index = 1))
    }

    @Test fun frozenClockCountsEvenWhenMoreAudioArrives() {
        sample(0, playing = true)
        assertEquals(REFRESH, sample(12000, buffer = 8000, playing = true))
        assertEquals(STOP, sample(24000, buffer = 10000, playing = true))
    }

    @Test fun slowBytesWithoutAnyPlaybackHaveAnAbsoluteLimit() {
        for (t in 0L..38L step 2) assertEquals(WAIT, sample(t * 1000, position = 0, buffer = t))
        assertEquals(REFRESH, sample(40000, position = 0, buffer = 40))
        for (t in 42L..78L step 2) assertEquals(WAIT, sample(t * 1000, position = 0, buffer = t))
        assertEquals(STOP, sample(80000, position = 0, buffer = 80))
    }

    @Test fun stablePlaybackEarnsAnotherRecovery() {
        sample(0)
        sample(12000)
        for (t in 14L..46L step 2) assertEquals(WAIT, sample(t * 1000, position = t * 1000, playing = true))
        assertEquals(REFRESH, sample(58000, position = 46000, playing = true))
    }
}
