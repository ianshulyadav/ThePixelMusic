package com.unshoo.pixelmusic.data.service

import android.app.Notification
import org.junit.Assert.assertEquals
import org.junit.Test

class PlaybackNotificationProviderTest {
    @Test fun automaticSkipKeepsOneBoundedWindowUntilPrepared() {
        val window = PlaybackRecoveryWindow()
        assertEquals(500L, window.remainingMs(100, true, true, true, true, true))
        assertEquals(410L, window.remainingMs(190, true, true, true, false, false))
        assertEquals(0L, window.remainingMs(600, true, true, true, true, true))
        assertEquals(0L, window.remainingMs(610, false, true, true, false, true))
        assertEquals(500L, window.remainingMs(800, true, true, true, true, true))
        assertEquals(0L, window.remainingMs(820, true, false, true, true, true))
    }

    @Test fun terminalErrorsAndBackgroundStartsHaveNoGracePeriod() {
        val window = PlaybackRecoveryWindow()
        assertEquals(0L, window.remainingMs(100, true, true, true, true, false))
        assertEquals(0L, window.remainingMs(110, true, true, false, true, true))
        assertEquals(0L, window.remainingMs(120, true, true, true, false, true))
    }

    @Test fun initialNotificationIsShareableAndOngoingWhilePlaying() {
        val flags = Notification.FLAG_LOCAL_ONLY or Notification.FLAG_ONLY_ALERT_ONCE
        assertEquals(
            Notification.FLAG_ONGOING_EVENT or Notification.FLAG_ONLY_ALERT_ONCE,
            playbackNotificationFlags(flags, true),
        )
    }

    @Test fun artworkUpdateCanBeAppliedRepeatedlyWithoutLosingServiceFlags() {
        val initial = playbackNotificationFlags(Notification.FLAG_FOREGROUND_SERVICE, true)
        val updated = playbackNotificationFlags(initial or Notification.FLAG_LOCAL_ONLY, true)
        assertEquals(initial, updated)
        assertEquals(Notification.FLAG_FOREGROUND_SERVICE or Notification.FLAG_ONGOING_EVENT, updated)
    }

    @Test fun pausedNotificationRetainsMedia3OngoingPolicy() {
        assertEquals(0, playbackNotificationFlags(Notification.FLAG_LOCAL_ONLY, false))
        assertEquals(Notification.FLAG_ONGOING_EVENT, playbackNotificationFlags(Notification.FLAG_ONGOING_EVENT, false))
    }

    @Test fun asyncArtworkUpdateOnlyEntersMedia3WhenForegroundIsAllowed() {
        assertEquals(true, shouldDispatchAsyncNotificationToMedia3(sameTrack = true, canStartForeground = true))
        assertEquals(false, shouldDispatchAsyncNotificationToMedia3(sameTrack = true, canStartForeground = false))
        assertEquals(false, shouldDispatchAsyncNotificationToMedia3(sameTrack = false, canStartForeground = true))
    }
}
