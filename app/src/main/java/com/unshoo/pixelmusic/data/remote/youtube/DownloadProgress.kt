package com.unshoo.pixelmusic.data.remote.youtube

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.atomic.AtomicLong

/** One meter per active track. Writers can run concurrently. Only the worker publishes UI updates. */
internal class DownloadMeter(private val paused: MutableStateFlow<Boolean>) {
    @Volatile var title: String = ""
    val bytes = AtomicLong()
    @Volatile var total = -1L
        private set

    fun reset(length: Long = -1L) {
        bytes.set(0)
        total = length
    }

    // All range writers of a song share one permit. A paused playlist must not
    // monopolize the process-wide slots needed by other playlists or single songs.
    private val gate = Mutex()
    private var pool: Semaphore? = null
    @Volatile private var released = false

    suspend fun <T> withSlot(slots: Semaphore, block: suspend () -> T): T {
        awaitRunning()
        slots.acquire()
        pool = slots
        try {
            awaitRunning()
            return block()
        } finally {
            if (!released) slots.release()
            pool = null
            released = false
        }
    }

    suspend fun awaitRunning() {
        if (!paused.value && !released) return
        gate.withLock {
            val slots = pool
            while (paused.value || released) {
                if (slots != null && !released) {
                    slots.release()
                    released = true
                }
                paused.first { !it }
                if (released && slots != null) {
                    slots.acquire()
                    released = false
                }
            }
        }
    }
}

internal data class PlaylistProgress(
    val title: String,
    val position: Int,
    val count: Int,
    val completed: Int,
    val bytes: Long,
    val total: Long,
    val paused: Boolean,
) {
    val percent: Int? get() = if (total > 0) (100.0 * bytes / total).toInt().coerceIn(0, 100) else null
}

internal class PlaylistTransfers(private val count: Int) {
    private data class Track(val position: Int, val meter: DownloadMeter)
    private val active = linkedMapOf<String, Track>()
    private val paused = MutableStateFlow(false)
    private var completed = 0
    private var failed = 0

    fun setPaused(value: Boolean) { paused.value = value }

    @Synchronized fun start(id: String, title: String, position: Int): DownloadMeter {
        val meter = DownloadMeter(paused)
        meter.title = title
        active[id] = Track(position, meter)
        return meter
    }

    @Synchronized fun finish(id: String, occurrences: Int, success: Boolean) {
        active.remove(id)
        completed += occurrences
        if (!success) failed += occurrences
    }

    @Synchronized fun failures(): Int = failed

    @Synchronized fun snapshot(): PlaylistProgress? {
        // Keep the oldest active song on screen instead of flickering between parallel writers.
        val track = active.values.minByOrNull { it.position } ?: return null
        return PlaylistProgress(track.meter.title, track.position, count, completed,
            track.meter.bytes.get(), track.meter.total, paused.value)
    }
}

internal suspend fun <T> Semaphore.withDownloadSlot(meter: DownloadMeter?, block: suspend () -> T): T {
    if (meter != null) return meter.withSlot(this, block)
    acquire()
    return try { block() } finally { release() }
}
