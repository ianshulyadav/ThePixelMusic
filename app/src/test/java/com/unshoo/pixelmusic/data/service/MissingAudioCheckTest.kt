package com.unshoo.pixelmusic.data.service

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class MissingAudioCheckTest {
    @Test fun transientMissingAudioDoesNotSkipIncomingSong() {
        var selected = false
        var skips = 0
        runBlocking {
            MissingAudioCheck(this, 1).schedule({ !selected }) { skips++ }
            selected = true
        }
        assertEquals(0, skips)
    }

    @Test fun repeatedEventsRecoverOnceForPersistentFailure() {
        var skips = 0
        runBlocking {
            val check = MissingAudioCheck(this, 1)
            repeat(10) { check.schedule({ true }) { skips++ } }
        }
        assertEquals(1, skips)
    }

    @Test fun playerSwapCancelsPendingRecovery() {
        var skips = 0
        runBlocking {
            val check = MissingAudioCheck(this, 1)
            check.schedule({ true }) { skips++ }
            check.cancel()
        }
        assertEquals(0, skips)
    }
}
