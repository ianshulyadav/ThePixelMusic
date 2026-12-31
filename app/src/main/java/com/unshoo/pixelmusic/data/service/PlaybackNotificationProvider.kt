package com.unshoo.pixelmusic.data.service

import android.app.Notification
import android.content.Context
import android.os.Bundle
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaNotification
import androidx.media3.session.MediaSession
import com.google.common.collect.ImmutableList

/** Keep a single bounded grace period across the error and seek callbacks of an automatic skip. */
internal class PlaybackRecoveryWindow {
    private var deadline = 0L

    fun remainingMs(now: Long, idle: Boolean, wantsPlayback: Boolean, foreground: Boolean,
                    failed: Boolean, hasNext: Boolean): Long {
        if (!idle || !wantsPlayback || !foreground) {
            deadline = 0L
            return 0L
        }
        // Seeking can clear the error and move to the last item before prepare() runs.
        if (deadline == 0L && failed && hasNext) deadline = now + 500L
        return (deadline - now).coerceAtLeast(0L)
    }
}

internal fun shouldDispatchAsyncNotificationToMedia3(
    sameTrack: Boolean,
    canStartForeground: Boolean,
): Boolean = sameTrack && canStartForeground

internal fun playbackNotificationFlags(flags: Int, playing: Boolean): Int {
    val shareable = flags and Notification.FLAG_LOCAL_ONLY.inv()
    return if (playing) shareable or Notification.FLAG_ONGOING_EVENT else shareable
}

/** Keep Media3's MediaStyle and session token on both initial and artwork updates. */
@UnstableApi
class PlaybackNotificationProvider(
    context: Context,
    private val delegate: DefaultMediaNotificationProvider =
        DefaultMediaNotificationProvider.Builder(context).build(),
    private val canPromoteAsyncUpdate: () -> Boolean = { true },
    private val onBackgroundArtworkUpdate: ((MediaNotification) -> Unit)? = null,
) : MediaNotification.Provider {

    fun setSmallIcon(iconResId: Int) {
        delegate.setSmallIcon(iconResId)
    }

    override fun createNotification(
        mediaSession: MediaSession,
        customLayout: ImmutableList<CommandButton>,
        actionFactory: MediaNotification.ActionFactory,
        callback: MediaNotification.Provider.Callback,
    ): MediaNotification {
        fun configure(result: MediaNotification): MediaNotification {
            val player = mediaSession.player
            val playing = player.playWhenReady && player.playbackState == Player.STATE_READY
            val notification = result.notification
            notification.flags = playbackNotificationFlags(notification.flags, playing)
            notification.category = Notification.CATEGORY_TRANSPORT
            LiveUpdateUtil.promoteIf(notification, playing)
            return result
        }

        val track = mediaSession.player.currentMediaItem?.mediaId
        val metadata = mediaSession.player.mediaMetadata
        val initial = delegate.createNotification(mediaSession, customLayout, actionFactory) { updated ->
            // Artwork may complete after a skip. Never republish a previous track's notification.
            val player = mediaSession.player
            val current = player.mediaMetadata
            val sameTrack = player.currentMediaItem?.mediaId == track && current.title == metadata.title &&
                current.artist == metadata.artist && current.artworkUri == metadata.artworkUri &&
                current.artworkData.contentEquals(metadata.artworkData)
            if (!sameTrack) return@createNotification
            val configured = configure(updated)
            // Media3's callback bypasses MusicService.onUpdateNotification() and can invoke
            // Service.startForeground() directly, crashing in the background if FGS was dropped.
            if (shouldDispatchAsyncNotificationToMedia3(sameTrack, canPromoteAsyncUpdate())) {
                callback.onNotificationChanged(configured)
            } else {
                configured.notification.flags =
                    configured.notification.flags and Notification.FLAG_FOREGROUND_SERVICE.inv()
                onBackgroundArtworkUpdate?.invoke(configured)
            }
        }
        return configure(initial)
    }

    override fun handleCustomCommand(
        session: MediaSession,
        action: String,
        extras: Bundle,
    ): Boolean = delegate.handleCustomCommand(session, action, extras)

    override fun getNotificationChannelInfo(): MediaNotification.Provider.NotificationChannelInfo =
        delegate.getNotificationChannelInfo()
}
