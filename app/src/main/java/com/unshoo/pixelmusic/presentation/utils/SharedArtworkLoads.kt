package com.unshoo.pixelmusic.presentation.utils

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async

/** Each URL has one producer. Leaving a lazy viewport releases only that card's interest. */
internal class SharedArtworkLoads<T>(private val scope: CoroutineScope) {
    private class Entry<T>(val result: Deferred<T>, var readers: Int = 0)
    private val pending = mutableMapOf<String, Entry<T>>()

    suspend fun load(url: String, block: suspend () -> T): T {
        val entry = synchronized(pending) {
            pending.getOrPut(url) {
                Entry(scope.async(start = CoroutineStart.LAZY) { block() })
            }.also { it.readers++ }
        }
        try {
            return entry.result.await()
        } finally {
            val lastReader = synchronized(pending) {
                entry.readers--
                if (entry.readers == 0 && pending[url] === entry) pending.remove(url)
                entry.readers == 0
            }
            if (lastReader) entry.result.cancel()
        }
    }

    fun invalidate(url: String) {
        synchronized(pending) { pending.remove(url) }?.result?.cancel()
    }

    fun clear() {
        val jobs = synchronized(pending) { pending.values.toList().also { pending.clear() } }
        jobs.forEach { it.result.cancel() }
    }
}
