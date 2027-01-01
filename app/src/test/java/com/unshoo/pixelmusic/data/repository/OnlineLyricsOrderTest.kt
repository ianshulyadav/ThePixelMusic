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

    @Test fun bestOnlineMatchPrefersSyncedOverStaticAndStopsAtTargetTier() = runBlocking {
        val calls = mutableListOf<OnlineLyricsProvider>()
        val order = listOf(
            OnlineLyricsProvider.YOUTUBE_MUSIC,
            OnlineLyricsProvider.SPOTIFY,
            OnlineLyricsProvider.BETTER_LYRICS,
            OnlineLyricsProvider.LRCLIB
        )
        val result = bestOnlineMatch(
            order = order,
            targetTier = 3,
            tier = { it.first },
            skip = { provider, hasMatch -> provider == OnlineLyricsProvider.YOUTUBE_MUSIC && hasMatch }
        ) { provider ->
            calls.add(provider)
            when (provider) {
                OnlineLyricsProvider.YOUTUBE_MUSIC -> 1 to "plain"
                OnlineLyricsProvider.SPOTIFY -> 2 to "line-synced"
                OnlineLyricsProvider.BETTER_LYRICS -> 3 to "word-synced"
                else -> 1 to "fallback"
            }
        }
        assertEquals(3 to "word-synced", result)
        assertEquals(
            listOf(
                OnlineLyricsProvider.YOUTUBE_MUSIC,
                OnlineLyricsProvider.SPOTIFY,
                OnlineLyricsProvider.BETTER_LYRICS
            ),
            calls
        )
    }

    @Test fun bestOnlineMatchKeepsEarlierProviderWithinSameTierAndSkipsYouTubeFallback() = runBlocking {
        val calls = mutableListOf<OnlineLyricsProvider>()
        val order = listOf(
            OnlineLyricsProvider.SPOTIFY,
            OnlineLyricsProvider.LRCLIB,
            OnlineLyricsProvider.YOUTUBE_MUSIC
        )
        val result = bestOnlineMatch(
            order = order,
            targetTier = 3,
            tier = { it.first },
            skip = { provider, hasMatch -> provider == OnlineLyricsProvider.YOUTUBE_MUSIC && hasMatch }
        ) { provider ->
            calls.add(provider)
            when (provider) {
                OnlineLyricsProvider.SPOTIFY -> 2 to "spotify-synced"
                OnlineLyricsProvider.LRCLIB -> 2 to "lrclib-synced"
                else -> 1 to "yt-plain"
            }
        }
        assertEquals(2 to "spotify-synced", result)
        assertEquals(listOf(OnlineLyricsProvider.SPOTIFY, OnlineLyricsProvider.LRCLIB), calls)
    }

    @Test fun bestOnlineMatchPrefersLineSyncedOverPlainWhenNoWordSyncedExists() = runBlocking {
        val order = listOf(
            OnlineLyricsProvider.LRCLIB,
            OnlineLyricsProvider.SPOTIFY
        )
        val result = bestOnlineMatch(
            order = order,
            targetTier = 3,
            tier = { it.first }
        ) { provider ->
            when (provider) {
                OnlineLyricsProvider.LRCLIB -> 1 to "lrclib-plain"
                OnlineLyricsProvider.SPOTIFY -> 2 to "spotify-synced"
                else -> null
            }
        }
        assertEquals(2 to "spotify-synced", result)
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
