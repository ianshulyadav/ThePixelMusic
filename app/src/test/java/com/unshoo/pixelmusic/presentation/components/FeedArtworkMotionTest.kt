package com.unshoo.pixelmusic.presentation.components

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import coil.size.Size
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class FeedArtworkMotionTest {
    @Test fun performanceOverridesBothIndependentPreferences() {
        for (home in listOf(true, false)) for (explore in listOf(true, false)) {
            val prefs = com.unshoo.pixelmusic.data.preferences.FeedColors(home, explore, false)
            assertEquals(home, prefs.enabled(true))
            assertEquals(explore, prefs.enabled(false))
            assertFalse(prefs.copy(performance = true).enabled(true))
            assertFalse(prefs.copy(performance = true).enabled(false))
        }
    }

    @Test fun bothAxesExtendTheSameQuietWindowWithoutConsumingScroll() = runTest {
        val motion = FeedArtworkMotion(2f) { testScheduler.currentTime }
        assertFalse(motion.isFastScroll())
        val consumed = motion.onPostScroll(Offset(0f, -64f), Offset.Zero, NestedScrollSource.UserInput)
        assertEquals(Offset.Zero, consumed)
        val waiting = async { motion.awaitPaletteWindow() }
        advanceTimeBy(80)
        motion.onPostScroll(Offset(48f, 0f), Offset.Zero, NestedScrollSource.SideEffect)
        advanceTimeBy(95)
        runCurrent()
        assertTrue(motion.isFastScroll())
        assertFalse(waiting.isCompleted)
        advanceTimeBy(1)
        runCurrent()
        assertTrue(waiting.isCompleted)
        assertFalse(motion.isFastScroll())
    }

    @Test fun slowDragsDoNotBlockAndThresholdTracksDensityAndRefreshRate() {
        for (density in listOf(1f, 2.5f, 3f)) {
            for (interval in listOf(8L, 16L)) {
                var t = 0L
                val motion = FeedArtworkMotion(density) { t }
                motion.recordScroll(1f, 0f)
                t += interval
                motion.recordScroll(0f, 0.3f * density * interval)
                assertFalse(motion.isFastScroll())
                t += interval
                motion.recordScroll(-0.8f * density * interval, 0f)
                assertTrue(motion.isFastScroll())
            }
        }
    }

    @Test fun coldFlingRequestKeepsItsSizeAndDoesNotWaitForIdle() = runTest {
        val target = Size(384, 384)
        val size = async { FlingArtworkSize(target).size() }
        advanceTimeBy(47)
        assertFalse(size.isCompleted)
        advanceTimeBy(1)
        runCurrent()
        assertTrue(size.isCompleted)
        assertEquals(target, size.await())
    }
}
