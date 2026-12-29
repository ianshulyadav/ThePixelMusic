package com.unshoo.pixelmusic.data.spotify

import kotlinx.coroutines.channels.Channel

/** One consumer per connected session. UI requests can promote work, never cancel it. */
internal class SpotifySyncQueue {
    private val pending = linkedSetOf<String>()
    private val wake = Channel<Unit>(Channel.CONFLATED)
    private var active: String? = null
    private var priority: String? = null

    @Synchronized
    fun refreshLibrary() {
        if (active != LIBRARY && pending.add(LIBRARY)) wake.trySend(Unit)
    }

    @Synchronized
    fun open(key: String) {
        if (key == active) return
        pending.add(key)
        priority = key
        wake.trySend(Unit)
    }

    @Synchronized
    fun poll(): String? {
        val next = priority?.takeIf { it in pending } ?: pending.firstOrNull()
        if (next != null) pending.remove(next)
        if (priority == next || next == null) priority = null
        active = next
        return next
    }

    @Synchronized
    fun isPending(key: String): Boolean = key in pending

    suspend fun awaitWork() = wake.receive()

    @Synchronized
    fun clear() {
        pending.clear()
        priority = null
        active = null
    }

    companion object {
        const val LIBRARY = "__list__"
    }
}

data class SpotifySyncProgress(val key: String, val done: Int, val total: Int)
