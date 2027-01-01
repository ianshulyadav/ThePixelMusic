package com.unshoo.pixelmusic.data.remote.youtube

import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoQueueRefillsTest {
    @Test fun clearSurvivesBurstDuringFetch() = runBlocking {
        val refills = AutoQueueRefills()
        val events = mutableListOf<String>()
        withTimeout(2000) {
            refills.explicit {
                repeat(100) {
                    launch(start = CoroutineStart.UNDISPATCHED) {
                        refills.check { events.add("check") }
                    }
                }
                launch(start = CoroutineStart.UNDISPATCHED) {
                    refills.explicit { events.add("clear") }
                }
                events.add("old fetch finished")
            }
        }
        assertEquals(listOf("old fetch finished", "check", "clear"), events)
    }

    @Test fun cancellationDoesNotBlockLaterChecks() = runBlocking {
        val refills = AutoQueueRefills()
        var calls = 0
        refills.explicit {
            launch(start = CoroutineStart.UNDISPATCHED) {
                refills.check { calls++ }
            }.cancelAndJoin()
        }
        withTimeout(2000) { refills.check { calls++ } }
        assertEquals(1, calls)
    }

    @Test fun youtubeRadioFallbackIsBlockedUnlessDisabledOrSpotify4xx() {
        assertTrue(AutoQueueManager.shouldAllowYoutubeRadioFallback(spotifySeedingReady = false, unavailableReason = "no_matches"))
        assertTrue(AutoQueueManager.shouldAllowYoutubeRadioFallback(spotifySeedingReady = true, unavailableReason = "disabled_or_disconnected"))
        assertTrue(
            AutoQueueManager.shouldAllowYoutubeRadioFallback(
                spotifySeedingReady = true,
                unavailableReason = "spotify_http_429",
                allowYoutubeFallbackOn4xx = true,
            ),
        )
        assertTrue(
            AutoQueueManager.shouldAllowYoutubeRadioFallback(
                spotifySeedingReady = true,
                unavailableReason = "spotify_cooldown",
                allowYoutubeFallbackOn4xx = true,
            ),
        )
        for (reason in listOf("no_matches", "empty_filtered", "spotify_cooldown", "library_sync_active", "youtube_cooldown", "policy_blocked", "exception", "empty_result", "remote_error", "spotify_http_500")) {
            assertFalse(
                "Expected no YouTube radio fallback for reason=$reason",
                AutoQueueManager.shouldAllowYoutubeRadioFallback(
                    spotifySeedingReady = true,
                    unavailableReason = reason,
                    allowYoutubeFallbackOn4xx = false,
                ),
            )
        }
    }
}
