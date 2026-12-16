package com.unshoo.pixelmusic.data.remote.youtube

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class QueuePreloadTest {
    @Test
    fun followsActualShuffleOrderAndRespectsLimit() {
        val order = listOf(2, 4, 3, 1, 0)
        assertEquals(listOf(3, 1, 4), upcomingIndices(2, 5, 3) { order[it] })
    }

    @Test
    fun repeatAllWrapsOnceWithoutReplayingCurrent() {
        assertEquals(listOf(0, 1, 2), upcomingIndices(3, 4, 30) { (it + 1) % 4 })
        assertEquals(emptyList<Int>(), upcomingIndices(1, 4, 5) { it })
    }

    @Test
    fun stopsAtEndAndIgnoresInvalidOrDisabledQueues() {
        assertEquals(listOf(2), upcomingIndices(1, 3, 5) { if (it == 2) -1 else it + 1 })
        assertEquals(emptyList<Int>(), upcomingIndices(-1, 5, 5) { error("no current item") })
        assertEquals(emptyList<Int>(), upcomingIndices(0, 5, 0) { error("disabled") })
        assertEquals(emptyList<Int>(), upcomingIndices(0, 1, 5) { error("single item") })
    }
}
