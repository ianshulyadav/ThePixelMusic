package com.unshoo.pixelmusic.data.notification

import android.app.NotificationChannel
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import com.unshoo.pixelmusic.MainActivity
import com.unshoo.pixelmusic.R
import dagger.hilt.android.qualifiers.ApplicationContext
import timber.log.Timber
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class JamNotificationManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    companion object {
        const val CHANNEL_ID = "pixelmusic_jam_local_wifi"
        const val CHANNEL_SESSION_ID = "pixelmusic_jam_session_events"
        const val NOTIFICATION_ID_BASE = 4000
        const val NOTIFICATION_ID_SESSION = 5000
    }

    private val notificationManager =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    private val lastNotifiedRooms = ConcurrentHashMap<String, Long>()
    private val lastNotifiedParticipants = ConcurrentHashMap<String, Long>()
    private val lastNotifiedUserJoinedRoom = ConcurrentHashMap<String, Long>()

    /** Every session notification we posted, so leaving a Jam clears all of them. */
    private val postedSessionIds = ConcurrentHashMap.newKeySet<Int>()

    init {
        createNotificationChannel()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nearbyChannel = NotificationChannel(
                CHANNEL_ID,
                "Nearby Jam Sessions",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Notifies you when friends start a PixelMusic Jam on the same Wi-Fi network"
                enableVibration(true)
                setShowBadge(true)
            }
            notificationManager.createNotificationChannel(nearbyChannel)

            val sessionChannel = NotificationChannel(
                CHANNEL_SESSION_ID,
                "Jam Session Updates",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Alerts when friends join your PixelMusic Jam session"
                enableVibration(true)
                setShowBadge(true)
            }
            notificationManager.createNotificationChannel(sessionChannel)
        }
    }

    fun notifyNearbyJam(roomId: String, hostName: String, hostIp: String, port: Int) {
        val now = System.currentTimeMillis()
        val lastTime = lastNotifiedRooms[roomId] ?: 0L
        // Avoid nagging more than once every 5 minutes for the same room
        if (now - lastTime < 5 * 60 * 1000L) {
            return
        }
        lastNotifiedRooms[roomId] = now

        val deepLinkUri = Uri.parse("pixelmusic://jam/$roomId?localHost=$hostIp&localPort=$port")
        val intent = Intent(Intent.ACTION_VIEW, deepLinkUri, context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }

        val pendingIntent = PendingIntent.getActivity(
            context,
            roomId.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.pixelmusic_base_monochrome)
            .setContentTitle("🎵 Jam Session nearby on Wi-Fi!")
            .setContentText("$hostName is jamming on this Wi-Fi. Tap to listen together!")
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText("$hostName is jamming on this Wi-Fi network. Tap to sync audio with 0ms delay without using mobile data!")
            )
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_EVENT)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .addAction(
                R.drawable.rounded_queue_music_24,
                "Join Jam",
                pendingIntent
            )
            .build()

        try {
            val notificationId = NOTIFICATION_ID_BASE + (roomId.hashCode() and 0x7FFF)
            notificationManager.notify(notificationId, notification)
            Timber.tag("PixelMusic-Jam").d("Posted nearby Wi-Fi Jam notification for room %s", roomId)
        } catch (e: SecurityException) {
            Timber.tag("PixelMusic-Jam").w("Missing POST_NOTIFICATIONS permission: %s", e.message)
        }
    }

    fun notifyParticipantJoined(participantName: String, roomId: String, isHost: Boolean) {
        val key = "$roomId-$participantName"
        val now = System.currentTimeMillis()
        val last = lastNotifiedParticipants[key] ?: 0L
        if (now - last < 5000L) return
        lastNotifiedParticipants[key] = now

        val title = if (isHost) "🎉 $participantName joined your Jam!" else "🎉 $participantName joined the Jam"
        val subtitle = "Room $roomId • Listening together"
        val bigText = if (isHost) {
            "$participantName has joined your Jam session. Playback and queue are now in sync!"
        } else {
            "$participantName has joined the Jam session (Room $roomId)."
        }

        postSessionNotification(
            notificationId = NOTIFICATION_ID_SESSION + (participantName.hashCode() and 0x1FFF),
            roomId = roomId,
            title = title,
            content = subtitle,
            bigText = bigText
        )

        Handler(Looper.getMainLooper()).post {
            Toast.makeText(context, title, Toast.LENGTH_SHORT).show()
        }
    }

    fun notifyParticipantRequested(participantName: String, roomId: String) {
        val key = "$roomId-$participantName-req"
        val now = System.currentTimeMillis()
        val last = lastNotifiedParticipants[key] ?: 0L
        if (now - last < 5000L) return
        lastNotifiedParticipants[key] = now

        val title = "🔔 $participantName requested to join"
        val subtitle = "Room $roomId • Host approval required"
        val bigText = "$participantName wants to join your Jam session. Tap to review and approve."

        postSessionNotification(
            // One notification per requester (they used to overwrite each other).
            notificationId = NOTIFICATION_ID_SESSION + 0x2000 + ("$roomId-$participantName".hashCode() and 0x1FFF),
            roomId = roomId,
            title = title,
            content = subtitle,
            bigText = bigText
        )

        Handler(Looper.getMainLooper()).post {
            Toast.makeText(context, title, Toast.LENGTH_SHORT).show()
        }
    }

    fun notifyUserJoinedJam(hostName: String, roomId: String) {
        val now = System.currentTimeMillis()
        val last = lastNotifiedUserJoinedRoom[roomId] ?: 0L
        if (now - last < 5000L) return
        lastNotifiedUserJoinedRoom[roomId] = now

        val title = "🎧 Connected to Jam"
        val subtitle = "Joined $hostName's Jam (Room $roomId)"
        val bigText = "You're now tuned into $hostName's PixelMusic Jam. Enjoy synced playback with low latency!"

        postSessionNotification(
            notificationId = NOTIFICATION_ID_SESSION,
            roomId = roomId,
            title = title,
            content = subtitle,
            bigText = bigText
        )

        Handler(Looper.getMainLooper()).post {
            Toast.makeText(context, "🎧 Connected to $hostName's Jam (Room $roomId)", Toast.LENGTH_SHORT).show()
        }
    }

    private fun postSessionNotification(
        notificationId: Int,
        roomId: String,
        title: String,
        content: String,
        bigText: String
    ) {
        val deepLinkUri = Uri.parse("pixelmusic://jam/$roomId")
        val intent = Intent(Intent.ACTION_VIEW, deepLinkUri, context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }

        val pendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_SESSION_ID)
            .setSmallIcon(R.drawable.pixelmusic_base_monochrome)
            .setContentTitle(title)
            .setContentText(content)
            .setStyle(NotificationCompat.BigTextStyle().bigText(bigText))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_SOCIAL)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        try {
            notificationManager.notify(notificationId, notification)
            postedSessionIds.add(notificationId)
            Timber.tag("PixelMusic-Jam").d("Posted Jam notification: %s", title)
        } catch (e: SecurityException) {
            Timber.tag("PixelMusic-Jam").w("Missing POST_NOTIFICATIONS permission: %s", e.message)
        }
    }

    fun cancelSessionNotification() {
        notificationManager.cancel(NOTIFICATION_ID_SESSION)
        postedSessionIds.forEach { notificationManager.cancel(it) }
        postedSessionIds.clear()
    }

    fun cancelNearbyNotification(roomId: String) {
        val notificationId = NOTIFICATION_ID_BASE + (roomId.hashCode() and 0x7FFF)
        notificationManager.cancel(notificationId)
    }
}

