package com.unshoo.pixelmusic.data.remote.youtube

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.work.WorkManager
import java.util.UUID

/** Explicit, immutable notification actions target a single WorkManager execution. */
class DownloadCancelReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val workId = intent.getStringExtra(EXTRA_WORK_ID) ?: return
        when (intent.action) {
            ACTION_PAUSE, ACTION_RESUME -> {
                PlaylistDownloadWorker.setPaused(workId, intent.action == ACTION_PAUSE)
                return
            }
            ACTION_CANCEL -> {
                val uuid = runCatching { UUID.fromString(workId) }.getOrNull() ?: return
                WorkManager.getInstance(context).cancelWorkById(uuid)
            }
            else -> return
        }
        val notifId = intent.getIntExtra(EXTRA_NOTIF_ID, -1)
        if (notifId != -1) {
            runCatching {
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
                nm.cancel(notifId)
            }
        }
    }

    companion object {
        const val ACTION_PAUSE = "com.unshoo.pixelmusic.DOWNLOAD_PAUSE"
        const val ACTION_RESUME = "com.unshoo.pixelmusic.DOWNLOAD_RESUME"
        const val ACTION_CANCEL = "com.unshoo.pixelmusic.DOWNLOAD_CANCEL"
        const val EXTRA_WORK_ID = "extra_work_id"
        const val EXTRA_NOTIF_ID = "extra_notif_id"
    }
}
