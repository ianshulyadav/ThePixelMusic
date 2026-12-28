package com.unshoo.pixelmusic.presentation.utils

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SharedArtworkLoadsTest {
    @Test fun duplicateCardsShareWorkUntilTheLastOneLeaves() = runTest {
        val loads = SharedArtworkLoads<Int>(this)
        val result = CompletableDeferred<Int>()
        var starts = 0
        val cards = List(2) {
            async { loads.load("album") { starts++; result.await() } }
        }
        runCurrent()
        assertEquals(1, starts)
        cards.first().cancelAndJoin()
        assertFalse(cards.last().isCompleted)
        result.complete(42)
        assertEquals(42, cards.last().await())
    }

    @Test fun leavingTheViewportCancelsUnobservedWorkAndAllowsReentry() = runTest {
        val loads = SharedArtworkLoads<Int>(this)
        var cancelled = false
        val card = async {
            loads.load("a") {
                try {
                    awaitCancellation()
                } finally {
                    cancelled = true
                }
            }
        }
        runCurrent()
        assertFalse(cancelled)
        card.cancelAndJoin()
        runCurrent()
        assertTrue(cancelled)
        assertEquals(7, loads.load("a") { 7 })
    }

    @Test fun invalidationDoesNotCancelOtherArtwork() = runTest {
        val loads = SharedArtworkLoads<Int>(this)
        val ready = CompletableDeferred<Int>()
        val a = async { loads.load("a") { ready.await() } }
        val b = async { loads.load("b") { ready.await() } }
        runCurrent()
        loads.invalidate("a")
        runCurrent()
        assertTrue(a.isCancelled)
        ready.complete(3)
        assertEquals(3, b.await())
    }
}
