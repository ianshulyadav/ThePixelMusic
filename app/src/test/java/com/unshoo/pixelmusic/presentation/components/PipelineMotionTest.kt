package com.unshoo.pixelmusic.presentation.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PipelineMotionTest {
    private val motion = PipelineMotion

    @Test
    fun singleSignalReachesEveryMeasuredCenterAtPeakMorph() {
        val centers = listOf(32f, 108f, 175f, 233f, 302f)
        val start = centers.first()
        val end = centers.last()
        for (y in centers) {
            val phase = (y - start + 28f) / (end - start + 114.6f)
            assertEquals(y, motion.signalY(phase, start, end, 20f), 0.001f)
            val offset = motion.passage(phase, start, end, y, 20f)
            assertEquals(1f, motion.morphProgress(offset), 0.001f)
        }
    }

    @Test
    fun endpointsAreSettledAtWrapEvenWithJustTwoStages() {
        for (phase in listOf(0f, 0.9999f, 1f)) {
            for (y in listOf(21f, 79f)) {
                val offset = motion.passage(phase, 21f, 79f, y, 20f)
                assertEquals(0f, motion.morphProgress(offset), 0f)
                for (delay in listOf(motion.delay(0f, -1f), 0f, motion.delay(1f, 1f))) {
                    assertEquals(0f, motion.ripple(offset, delay), 0f)
                }
            }
        }
    }

    @Test
    fun rippleTravelsDownAndOutThenRecoils() {
        val upper = motion.delay(0f, -0.8f)
        val lower = motion.delay(0f, 0.8f)
        assertTrue(motion.delay(0.5f, 0.8f) > lower)
        assertEquals(1f, motion.ripple(upper, upper), 0f)
        assertEquals(0f, motion.ripple(upper, lower), 0f)
        assertEquals(1f, motion.ripple(lower, lower), 0f)
        assertTrue(motion.ripple(lower + 0.45f, lower) < 0f)
        assertEquals(0f, motion.ripple(PipelineMotion.REST, lower), 0f)
    }

    @Test
    fun waveFollowsOutputAndSettlesBeforeRestart() {
        for (x in listOf(0f, 0.5f, 1.04f)) {
            assertEquals(0f, motion.waterWave(0f, x), 0f)
            val peak = 0.9f + x * 2f
            var previous = motion.waterWave(peak, x)
            assertEquals(0.38f, previous, 0.0001f)
            for (step in 1..22) {
                val value = motion.waterWave(peak + step / 10f, x)
                assertTrue(value in 0f..previous)
                previous = value
            }
            assertEquals(0f, motion.waterWave(4.4f, x), 0f)
        }
    }

    @Test
    fun loopRestartsAsLastWaveSettles() {
        val distance = (motion.signalY(1f, 0f, 252f, 20f) - 252f) / 20f
        assertEquals(0f, motion.waterWave(distance, 1.04f), 0.00001f)
        assertTrue(motion.waterWave(distance - 0.05f, 1.04f) > 0f)
        assertTrue(motion.morphProgress(motion.passage(0.005f, 0f, 252f, 0f, 20f)) > 0f)
    }

    @Test
    fun unmeasuredLayoutStaysStill() {
        assertEquals(PipelineMotion.REST, motion.passage(0.2f, -1f, 100f, 30f, 20f), 0f)
        assertEquals(PipelineMotion.REST, motion.passage(0.2f, 10f, 100f, -1f, 20f), 0f)
        assertEquals(0f, motion.morphProgress(PipelineMotion.REST), 0f)
    }
}
