package com.unshoo.pixelmusic.data.remote.youtube

import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** One running fetch and at most one waiting timeline check. Explicit clears always get a turn. */
internal class AutoQueueRefills {
    private val mutex = Mutex()
    private val pendingCheck = AtomicBoolean()

    suspend fun explicit(block: suspend () -> Unit) = mutex.withLock { block() }

    suspend fun check(block: suspend () -> Unit) {
        if (!pendingCheck.compareAndSet(false, true)) return
        try {
            mutex.lock()
        } finally {
            pendingCheck.set(false)
        }
        try {
            block()
        } finally {
            mutex.unlock()
        }
    }
}
