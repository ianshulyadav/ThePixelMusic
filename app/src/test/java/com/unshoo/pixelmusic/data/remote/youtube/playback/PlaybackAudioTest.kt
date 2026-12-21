package com.unshoo.pixelmusic.data.remote.youtube.playback

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException

class PlaybackAudioTest {
    private val url = "https://rr1.googlevideo.com/videoplayback?expire=4102444800&clen=8000000"
    private val direct = PlaybackAudio(url, "audio/webm", 127000,
        mapOf("User-Agent" to "player", "Cookie" to "private", "Range" to "bytes=0-9"), null)
    private val fallback = Triple("legacy", "audio/mp4", 64000)

    @Test fun validSourceWinsAndHeadersStayWithExactUrl() = runTest {
        val cache = MediaHeaders(1)
        val result = resolvePlaybackAudio({ direct }, { error("legacy unexpectedly called") }, cache::remember, 128)
        assertEquals(url, result.first)
        assertEquals(mapOf("User-Agent" to "player"), cache[url])
        assertNull(cache["$url&itag=2"])
        cache.remember(PlaybackAudio("$url&itag=2", null, null, emptyMap(), null))
        assertNull(cache[url])
        cache.clear()
        assertNull(cache["$url&itag=2"])
    }

    @Test fun incompatibleOrExpiredAudioDoesNotReachPlayer() {
        fun valid(location: String = url, range: Long? = null, mime: String = "audio/mp4") =
            PlaybackAudio(location, mime, 127000, emptyMap(), null, requiredRangeBytes = range).usable(1000, 128)
        assertTrue(valid(range = 1048576))
        assertFalse(valid(url.substringBefore("&clen"), 1048576))
        assertFalse(valid(range = 65536))
        assertFalse(valid(url.replace("4102444800", "100")))
        assertFalse(valid(url.replace("rr1.googlevideo.com", "notgooglevideo.com")))
        assertFalse(valid(url.replace("https:", "http:")))
        assertFalse(valid(mime = "video/mp4"))
        assertFalse(direct.usable(1000, 64))
    }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    @Test fun timeoutFailureAndEmptyResultFallBackOnceEach() = runTest {
        var calls = 0
        suspend fun checkFallback(block: suspend () -> PlaybackAudio?) {
            val result = resolvePlaybackAudio(block, { calls++; fallback }, { error("unexpected headers") }, 64)
            assertEquals(fallback, result)
        }
        checkFallback { null }
        checkFallback { throw IOException("offline") }
        checkFallback { direct }
        checkFallback { delay(30_000); direct }
        assertEquals(4, calls)
        assertEquals(2400L, testScheduler.currentTime)
    }

    @Test fun cancellationOnSkipDoesNotStartAnotherResolver() = runTest {
        var started = false
        var legacy = false
        val job = launch {
            resolvePlaybackAudio({ started = true; delay(10_000); direct }, { legacy = true; fallback }, {}, 128)
        }
        yield()
        assertTrue(started)
        job.cancel(CancellationException("skip"))
        job.join()
        assertFalse(legacy)
        assertTrue(job.isCancelled)
    }
}
