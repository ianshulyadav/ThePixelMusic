package com.unshoo.pixelmusic.data.repository

import com.unshoo.pixelmusic.data.model.OnlineLyricsProvider
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class OnlineLyricsOrderTest {
    @Test fun firstHitSkipsRemainingProviders() = runBlocking {
        val calls = mutableListOf<OnlineLyricsProvider>()
        val order = listOf(
            OnlineLyricsProvider.SPOTIFY,
            OnlineLyricsProvider.LRCLIB,
            OnlineLyricsProvider.LRC_RED
        )
        val result = firstOnlineMatch(order) { provider ->
            calls.add(provider)
            "hit".takeIf { provider == OnlineLyricsProvider.LRCLIB }
        }
        assertEquals("hit", result)
        assertEquals(listOf(OnlineLyricsProvider.SPOTIFY, OnlineLyricsProvider.LRCLIB), calls)
    }

    @Test fun missingMatchesReturnNullAfterCheckingWholeOrder() = runBlocking {
        val calls = mutableListOf<OnlineLyricsProvider>()
        val result = firstOnlineMatch(OnlineLyricsProvider.defaultOrder) { provider ->
            calls.add(provider)
            null
        }
        assertNull(result)
        assertEquals(OnlineLyricsProvider.defaultOrder, calls)
    }

    @Test fun parseOrderAlwaysContainsEveryProviderWithoutDuplicates() {
        val parsed = OnlineLyricsProvider.parseOrder("youtube_music,unknown,spotify,youtube_music,lrclib")
        assertEquals(
            listOf(
                OnlineLyricsProvider.YOUTUBE_MUSIC,
                OnlineLyricsProvider.SPOTIFY,
                OnlineLyricsProvider.LRCLIB,
            ),
            parsed.take(3)
        )
        assertEquals(OnlineLyricsProvider.entries.size, parsed.size)
        assertEquals(OnlineLyricsProvider.entries.toSet(), parsed.toSet())
    }

    @Test fun parseOrderHandlesNullBlankAndLegacyPresets() {
        assertEquals(OnlineLyricsProvider.defaultOrder, OnlineLyricsProvider.parseOrder(null))
        assertEquals(OnlineLyricsProvider.defaultOrder, OnlineLyricsProvider.parseOrder("   "))
        assertEquals(OnlineLyricsProvider.defaultOrder, OnlineLyricsProvider.parseOrder("lrclib"))

        val legacyLrcRed = OnlineLyricsProvider.parseOrder("lrc_red")
        assertEquals(OnlineLyricsProvider.LRC_RED, legacyLrcRed[0])
        assertEquals(OnlineLyricsProvider.entries.toSet(), legacyLrcRed.toSet())

        val legacyMornye = OnlineLyricsProvider.parseOrder("mornye")
        assertEquals(OnlineLyricsProvider.MORNYE, legacyMornye[0])
        assertEquals(OnlineLyricsProvider.entries.toSet(), legacyMornye.toSet())
    }

    @Test fun serializeAndParseRoundTrip() {
        val custom = OnlineLyricsProvider.defaultOrder.reversed()
        val serialized = OnlineLyricsProvider.serialize(custom)
        assertEquals(custom, OnlineLyricsProvider.parseOrder(serialized))
        assertEquals(
            "YouTube Music → Mornye (Zarz-LRC) → KuGou → +5 more",
            OnlineLyricsProvider.formatSummary(serialized)
        )
    }
}
