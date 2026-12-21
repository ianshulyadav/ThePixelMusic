package com.unshoo.pixelmusic.data.service.cast

import org.junit.Assert.assertEquals
import org.junit.Test

class NextActionTest {
    @Test fun emptyQueueIgnoresNext() {
        assertEquals(NextAction.NONE, nextAction(0, false, false, false))
    }

    @Test fun singletonAndLastTrackOnlyRequestRefill() {
        for (count in listOf(1, 17)) {
            assertEquals(NextAction.REQUEST_REFILL, nextAction(count, false, false, false))
        }
    }

    @Test fun singletonRepeatWrapsWithoutSilencingPlayback() {
        assertEquals(NextAction.DIRECT, nextAction(1, true, false, false))
    }

    @Test fun availableNextUsesNormalTransition() {
        assertEquals(NextAction.FADE, nextAction(2, true, false, false))
    }

    @Test fun liveAndCastKeepNativeNavigation() {
        assertEquals(NextAction.DIRECT, nextAction(1, false, true, false))
        assertEquals(NextAction.DIRECT, nextAction(2, true, false, true))
    }
}
