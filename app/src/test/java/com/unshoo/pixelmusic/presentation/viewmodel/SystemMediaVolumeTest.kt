package com.unshoo.pixelmusic.presentation.viewmodel

import org.junit.Assert.assertEquals
import org.junit.Test

class SystemMediaVolumeTest {
    @Test fun eachSupportedHardwareStepRoundTrips() {
        for (max in listOf(1, 7, 15, 25, 30, 100, 150)) {
            for (step in 0..max) assertEquals(step, volumeStep(volumeFraction(step, max), max))
        }
    }

    @Test fun hardwareRangeIsAppliedToNormalizedLevels() {
        assertEquals(8, volumeStep(0.5f, 15))
        assertEquals(12, volumeStep(0.48f, 25))
        assertEquals(0.48f, volumeFraction(12, 25), 0.0001f)
    }

    @Test fun invalidRangeAndOutOfRangeValuesStayBounded() {
        assertEquals(0f, volumeFraction(7, 0), 0f)
        assertEquals(0, volumeStep(0.8f, -1))
        assertEquals(0, volumeStep(-0.5f, 15))
        assertEquals(15, volumeStep(1.2f, 15))
        assertEquals(1f, volumeFraction(30, 25), 0f)
    }
}
