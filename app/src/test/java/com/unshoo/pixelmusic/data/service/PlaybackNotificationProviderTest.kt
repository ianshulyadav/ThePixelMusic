package com.unshoo.pixelmusic.data.service

import android.app.Notification
import org.junit.Assert.assertEquals
import org.junit.Test

class PlaybackNotificationProviderTest {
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
}
