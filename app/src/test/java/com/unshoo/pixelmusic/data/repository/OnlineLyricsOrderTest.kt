package com.unshoo.pixelmusic.data.repository

import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class OnlineLyricsOrderTest {
    @Test fun firstHitSkipsFallback() = runBlocking {
        assertEquals("LRC", firstOnlineMatch(false, { "LRC" }, { error("unexpected fallback") }))
        assertEquals("Lastwave", firstOnlineMatch(true, { error("unexpected fallback") }, { "Lastwave" }))
    }

    @Test fun missingMatchTriesOtherProviderOnce() = runBlocking {
        for (preferLastwave in listOf(false, true)) {
            val calls = mutableListOf<String>()
            val result = firstOnlineMatch(preferLastwave,
                { calls.add("LRC"); "LRC".takeIf { preferLastwave } },
                { calls.add("Lastwave"); "Lastwave".takeUnless { preferLastwave } }
            )
            assertEquals(if (preferLastwave) listOf("Lastwave", "LRC") else listOf("LRC", "Lastwave"), calls)
            assertEquals(calls.last(), result)
        }
    }
}
