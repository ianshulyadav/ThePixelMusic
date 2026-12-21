package com.unshoo.pixelmusic.data.service.player

/** Sampled on the player's looper. No asynchronous callback can act on an old queue item. */
internal class YouTubeStallMonitor {
    enum class Action { WAIT, REFRESH, STOP }

    private var track: String? = null
    private var index = -1
    private var position = -1L
    private var buffered = -1L
    private var lastProgressMs = 0L
    private var lastPositionChangeMs = 0L
    private var playingSinceMs: Long? = null
    private var retried = false

    fun reset() {
        track = null
        playingSinceMs = null
        retried = false
    }

    fun sample(
        videoId: String,
        itemIndex: Int,
        positionMs: Long,
        bufferedMs: Long,
        playing: Boolean,
        nowMs: Long,
    ): Action {
        val changed = track != videoId || index != itemIndex
        if (changed) {
            reset()
            track = videoId
            index = itemIndex
        }
        // Buffer growth counts while loading, but must not mask a frozen playback clock.
        val moved = changed || position != positionMs
        if (moved) lastPositionChangeMs = nowMs
        // A trickle of bytes must not extend buffering indefinitely.
        val progress = moved || (!playing && bufferedMs > buffered && nowMs - lastPositionChangeMs < 40_000L)
        position = positionMs
        buffered = bufferedMs
        if (progress) {
            lastProgressMs = nowMs
            if (playing) {
                val since = playingSinceMs ?: nowMs.also { playingSinceMs = it }
                if (nowMs - since >= 30_000L) retried = false
            } else playingSinceMs = null
            return Action.WAIT
        }
        playingSinceMs = null
        // A cold request can spend 12s on lossless and another 12s on the YouTube chain.
        val threshold = if (!playing && positionMs <= 0) 26_000L else 12_000L
        if (nowMs - lastProgressMs < threshold && nowMs - lastPositionChangeMs < 40_000L) return Action.WAIT
        lastPositionChangeMs = nowMs
        lastProgressMs = nowMs
        if (retried) return Action.STOP
        retried = true
        return Action.REFRESH
    }
}
