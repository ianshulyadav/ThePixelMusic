package com.unshoo.pixelmusic.data.spotify

import com.unshoo.pixelmusic.data.playlist.SpotifyCandidate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException

class SpotifyRequestPolicyTest {
    @Test
    fun retriesOnlyTransientReadsAndStopsAfterTwoRetries() {
        assertTrue(canRetrySpotifyRead("GET", null, 0))
        assertTrue(canRetrySpotifyRead("GET", 503, 1))
        assertFalse(canRetrySpotifyRead("GET", 503, 2))
        assertFalse(canRetrySpotifyRead("POST", 500, 0))
        for (status in listOf(400, 401, 403, 404, 429)) {
            assertFalse(canRetrySpotifyRead("GET", status, 0))
        }
    }

    @Test
    fun retryAfterSupportsSecondsAndDatesWithoutShorteningServerWait() {
        assertEquals(7200L, spotifyRetrySeconds(" 7200 ", 0L))
        assertEquals(90L, spotifyRetrySeconds("Thu, 1 Jan 1970 00:01:30 GMT", 500L))
        assertNull(spotifyRetrySeconds(null, 0L))
        assertNull(spotifyRetrySeconds("-1", 0L))
        assertNull(spotifyRetrySeconds("invalid", 0L))
    }

    @Test
    fun youtubePauseHonorsLongServerWaitsAndNeverShortensAnExistingPause() {
        val now = 1000L
        assertEquals(now + 900_000L, youtubePauseUntil(now, 0L, null))
        assertEquals(now + 900_000L, youtubePauseUntil(now, 0L, "10"))
        val until = youtubePauseUntil(now, 0L, "86400")
        assertEquals(now + 86_400_000L, until)
        assertEquals(until, youtubePauseUntil(now, until, "60"))
    }

    @Test
    fun youtubeMatchSearchCachesNormalizesPacesAndBacksOffOnErrors() = runBlocking {
        var clock = 0L
        val sleeps = mutableListOf<Long>()
        val search = YoutubeMatchSearch<String>(
            now = { clock },
            sleep = { ms ->
                sleeps.add(ms)
                clock += ms
            },
        )
        var calls = 0
        val hit = listOf(SpotifyCandidate("1", "Song", listOf("Artist"), 180, "v1"))

        assertEquals(hit, search.run("  Song   Artist  ") { calls++; hit })
        assertEquals(hit, search.run("song artist") { calls++; emptyList() })
        assertEquals(1, calls)
        assertTrue(sleeps.isEmpty())

        // Second unique query waits 2s from start of first uncached query.
        assertEquals(emptyList<SpotifyCandidate<String>>(), search.run("missing") { calls++; emptyList() })
        assertEquals(2, calls)
        assertEquals(listOf(2_000L), sleeps)

        // Empty result stays cached for 5 min, then expires while hit stays cached for 30 min.
        clock += 5 * 60_000L - 1
        assertEquals(emptyList<SpotifyCandidate<String>>(), search.run("missing") { calls++; hit })
        assertEquals(2, calls)
        clock += 1
        assertEquals(hit, search.run("missing") { calls++; hit })
        assertEquals(3, calls)
        assertEquals(hit, search.run("song artist") { calls++; emptyList() })
        assertEquals(3, calls)

        // Transient errors back off 5s, 10s, then reset after success.
        sleeps.clear()
        runCatching { search.run("fail1") { throw IOException("timeout") } }
        runCatching { search.run("fail2") { throw IOException("timeout") } }
        assertEquals(listOf(2_000L, 5_000L), sleeps)
        assertEquals(hit, search.run("ok") { hit })
        assertEquals(listOf(2_000L, 5_000L, 10_000L), sleeps)

        // Confirm backoff reset to 5s after success.
        sleeps.clear()
        runCatching { search.run("fail3") { throw IOException("timeout") } }
        assertEquals(hit, search.run("ok2") { hit })
        assertEquals(listOf(2_000L, 5_000L), sleeps)

        // Hard stops and cancellations rethrow without extending transient backoff.
        sleeps.clear()
        try {
            search.run("blocked") { throw SpotifySyncStopped("paused") }
            fail("expected SpotifySyncStopped")
        } catch (_: SpotifySyncStopped) {}
        try {
            search.run("cancelled") { throw CancellationException("cancel") }
            fail("expected CancellationException")
        } catch (_: CancellationException) {}
        assertEquals(hit, search.run("after-stop") { hit })
        assertEquals(listOf(2_000L, 2_000L, 2_000L), sleeps)
        // Priority taps bypass routine spacing, queue lookahead uses 700ms, bulk sync keeps 2s, and all respect error backoff.
        sleeps.clear()
        assertEquals(hit, search.run("priority-tap", spacing = YoutubeSearchSpacing.USER_TAP) { hit })
        assertTrue(sleeps.isEmpty())
        assertEquals(hit, search.run("queue-lookahead", spacing = YoutubeSearchSpacing.QUEUE_LOOKAHEAD) { hit })
        assertEquals(listOf(700L), sleeps)
        assertEquals(hit, search.run("bg-after-tap") { hit })
        assertEquals(listOf(700L, 2_000L), sleeps)

        sleeps.clear()
        runCatching { search.run("fail-before-tap") { throw IOException("timeout") } }
        assertEquals(hit, search.run("priority-after-error", spacing = YoutubeSearchSpacing.USER_TAP) { hit })
        assertEquals(listOf(2_000L, 5_000L), sleeps)
    }

    @Test
    fun youtubeMatchSearchEvictsOldestEntriesPast256() = runBlocking {
        var clock = 0L
        val search = YoutubeMatchSearch<String>(
            now = { clock },
            sleep = { clock += it },
        )
        var calls = 0
        repeat(257) { i ->
            search.run("q$i") {
                calls++
                listOf(SpotifyCandidate("$i", "T$i", listOf("A"), 120, "v$i"))
            }
        }
        assertEquals(257, calls)
        // q1 is still cached; q0 was evicted.
        search.run("q1") { calls++; emptyList() }
        assertEquals(257, calls)
        search.run("q0") { calls++; emptyList() }
        assertEquals(258, calls)
    }
}
