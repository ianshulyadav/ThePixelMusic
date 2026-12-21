package com.unshoo.pixelmusic.data.service

import com.unshoo.pixelmusic.data.model.PlayerInfo
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.math.abs

/** Only a completed refresh of all widget instances can suppress a later update. */
internal class WidgetDelivery {
    private val mutex = Mutex()
    private var delivered: PlayerInfo? = null

    fun invalidate() {
        delivered = null
    }

    suspend fun publish(next: PlayerInfo, send: suspend (PlayerInfo) -> Boolean) {
        mutex.withLock {
            val old = delivered
            if (old != null && abs(old.currentPositionMs - next.currentPositionMs) <= 3_000L &&
                old.copy(currentPositionMs = next.currentPositionMs) == next
            ) return

            // A cancelled write may have reached some widgets, even if playback
            // subsequently returns to the last successfully delivered state.
            invalidate()
            if (send(next)) delivered = next
        }
    }
}
