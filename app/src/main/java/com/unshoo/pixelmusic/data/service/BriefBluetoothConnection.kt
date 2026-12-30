package com.unshoo.pixelmusic.data.service

/** Android can send the noisy pause before it removes the output from AudioManager. */
internal class BriefBluetoothConnection(
    val deviceId: Int,
    val mediaId: String,
    private val connectedAt: Long,
) {
    private var removedAt: Long? = null
    private var pausedAt: Long? = null

    fun removed(id: Int, now: Long) {
        if (deviceId == id && removedAt == null) removedAt = now
    }

    fun noisyPause(now: Long) {
        if (pausedAt == null) pausedAt = now
    }

    fun canResume(now: Long): Boolean {
        val removal = removedAt ?: return false
        val pause = pausedAt ?: return false
        // The first event marks the disconnect. Audio policy may defer the other callback.
        val disconnect = minOf(removal, pause)
        return disconnect - connectedAt in 0L..1_000L && now - disconnect in 0L..1_500L
    }
}
