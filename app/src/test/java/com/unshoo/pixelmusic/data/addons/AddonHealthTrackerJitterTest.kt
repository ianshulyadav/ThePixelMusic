package com.unshoo.pixelmusic.data.addons

import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class AddonHealthTrackerJitterTest {

    @BeforeEach
    @AfterEach
    fun reset() {
        AddonHealthTracker.clearAll()
    }

    @Test
    fun `first failure cooldown stays within 20 percent of 15 seconds`() {
        repeat(200) {
            AddonHealthTracker.recordFailure("jitter:probe", "HTTP 503", nowMs = 0L)
            val cooldown = AddonHealthTracker.stateOf("jitter:probe").cooldownUntilMs
            assertTrue(cooldown in 12_000L..18_000L, "cooldown $cooldown outside 12s..18s")
            AddonHealthTracker.reset("jitter:probe")
        }
    }

    @Test
    fun `a failed source is unavailable until its cooldown ends and healthy after success`() {
        AddonHealthTracker.recordFailure("jitter:probe", "HTTP 503", nowMs = 0L)

        assertFalse(AddonHealthTracker.isAvailable("jitter:probe", nowMs = 1_000L))
        assertTrue(AddonHealthTracker.isAvailable("jitter:probe", nowMs = 19_000L))

        AddonHealthTracker.recordFailure("jitter:probe", "HTTP 503", nowMs = 0L)
        AddonHealthTracker.recordSuccess("jitter:probe", latencyMs = 100L, nowMs = 2_000L)
        assertTrue(AddonHealthTracker.isAvailable("jitter:probe", nowMs = 2_001L))
    }
}
