package com.unshoo.pixelmusic.data.remote.youtube

import java.util.Collections

/** Each refill keeps its own history reference so stale results cannot block a new queue. */
internal class AutoQueueHistory(
    previousIds: Collection<String> = emptyList(),
    previousSignatures: Collection<String> = emptyList(),
) {
    val queuedIds: MutableSet<String> = Collections.synchronizedSet(LinkedHashSet(previousIds))
    val queuedSignatures: MutableSet<String> = Collections.synchronizedSet(LinkedHashSet(previousSignatures))
    private var exhaustedSeed: String? = null
    private var retrySeed: String? = null
    private var emptyAttempts = 0

    fun isExhausted(seed: String?) = seed != null && seed == exhaustedSeed

    fun record(seed: String?, added: Int, maxAttempts: Int) {
        if (seed == null) return
        if (seed != retrySeed) emptyAttempts = 0
        retrySeed = seed
        emptyAttempts = if (added > 0) 0 else emptyAttempts + 1
        if (added > 0 || emptyAttempts >= maxAttempts) exhaustedSeed = seed
    }

    fun forNextSession(): AutoQueueHistory {
        val ids = synchronized(queuedIds) {
            val list = queuedIds.toList()
            if (list.size > 100) list.takeLast(30) else list
        }
        val sigs = synchronized(queuedSignatures) {
            val list = queuedSignatures.toList()
            if (list.size > 150) list.takeLast(60) else list
        }
        return AutoQueueHistory(ids, sigs)
    }
}

/** Remove the suffix first so the current index stays valid. Even a singleton needs a refill. */
internal inline fun clearAroundCurrent(
    count: Int,
    index: Int,
    remove: (Int, Int) -> Unit,
    onCleared: (AutoQueueHistory) -> Unit,
) {
    if (index !in 0 until count) return
    if (index + 1 < count) remove(index + 1, count)
    if (index > 0) remove(0, index)
    onCleared(AutoQueueHistory())
}
