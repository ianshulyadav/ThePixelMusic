package com.unshoo.pixelmusic.data.remote.youtube

import org.junit.Assert.*
import org.junit.Test

class AutoQueueHistoryTest {
    @Test fun retainsExactlyCurrentAndRefillsOnce() {
        for (count in listOf(1, 2, 3, 327, 10_000)) {
            for (index in listOf(0, count / 2, count - 1)) {
                val queue = (0 until count).toMutableList()
                var removals = 0
                var refills = 0
                clearAroundCurrent(count, index, { start, end ->
                    queue.subList(start, end).clear()
                    removals++
                }) {
                    assertEquals(listOf(index), queue)
                    refills++
                }
                assertTrue(removals <= 2)
                assertEquals(1, refills)
            }
        }
    }

    @Test fun invalidIndexDoesNothing() {
        for (index in listOf(-1, 3, 10)) {
            clearAroundCurrent(3, index, { _, _ -> fail() }) { fail() }
        }
        clearAroundCurrent(0, 0, { _, _ -> fail() }) { fail() }
    }

    @Test fun clearedRecommendationsAndSameSeedAreEligibleDespiteLateResults() {
        val old = AutoQueueHistory(listOf("B"))
        old.record("A", 20, 4)
        assertTrue(old.isExhausted("A"))
        assertFalse(old.isExhausted("B"))
        lateinit var fresh: AutoQueueHistory
        clearAroundCurrent(1, 0, { _, _ -> fail() }) { fresh = it }
        old.record("A", 10, 4)
        old.queuedIds.add("C")
        assertFalse(fresh.isExhausted("A"))
        assertTrue(fresh.queuedIds.isEmpty())
    }

    @Test fun boundsEmptyRetriesPerSeed() {
        val state = AutoQueueHistory()
        repeat(3) { state.record("A", 0, 4) }
        assertFalse(state.isExhausted("A"))
        state.record("A", 0, 4)
        assertTrue(state.isExhausted("A"))
        state.record("B", 0, 4)
        assertFalse(state.isExhausted("B"))
        assertFalse(state.isExhausted(null))
    }

    @Test fun normalSessionRetainsRecentIdsOnly() {
        val ids = (1..101).map { it.toString() }
        val state = AutoQueueHistory(ids)
        assertEquals(ids.takeLast(30), state.forNextSession().queuedIds.toList())
    }
}
