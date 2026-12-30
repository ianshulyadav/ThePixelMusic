package com.unshoo.pixelmusic.data.service

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BriefBluetoothConnectionTest {
    private val route = BriefBluetoothConnection(42, "song", 100L)

    @Test fun acceptsExactlyOneSecondWithDelayedRemoval() {
        route.noisyPause(1100)
        assertFalse(route.canResume(1100))
        route.removed(42, 2100)
        assertTrue(route.canResume(2100))
    }

    @Test fun removalCanArriveBeforePause() {
        route.removed(42, 220)
        assertFalse(route.canResume(220))
        route.noisyPause(260)
        assertTrue(route.canResume(260))
    }

    @Test fun longerConnectionStaysPaused() {
        route.removed(42, 1101)
        route.noisyPause(1110)
        assertFalse(route.canResume(1110))
    }

    @Test fun ignoresOtherDevices() {
        route.noisyPause(222)
        route.removed(43, 240)
        assertFalse(route.canResume(240))
    }

    @Test fun stalePauseCannotTriggerPlayback() {
        route.noisyPause(200)
        route.removed(42, 2100)
        assertFalse(route.canResume(2100))
    }
}
