package com.unshoo.pixelmusic.data.repository

import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class OnlineLyricsOrderTest {
    @Test fun firstHitSkipsFallback() = runBlocking {
        assertEquals("LRC", firstOnlineMatch(false, { "LRC" }, { error("unexpected fallback") }))
        assertEquals("lrc.red", firstOnlineMatch(true, { error("unexpected fallback") }, { "lrc.red" }))
    }

    @Test fun missingMatchTriesOtherProviderOnce() = runBlocking {
        for (preferLrcRed in listOf(false, true)) {
            val calls = mutableListOf<String>()
            val result = firstOnlineMatch(preferLrcRed,
                { calls.add("LRC"); "LRC".takeIf { preferLrcRed } },
                { calls.add("lrc.red"); "lrc.red".takeUnless { preferLrcRed } }
            )
            assertEquals(if (preferLrcRed) listOf("lrc.red", "LRC") else listOf("LRC", "lrc.red"), calls)
            assertEquals(calls.last(), result)
        }
    }
}
