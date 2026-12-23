package com.unshoo.pixelmusic.data.remote.youtube.playback

import com.unshoo.pixelmusic.data.preferences.PlayerStreamClient
import com.unshoo.pixelmusic.data.remote.youtube.YouTubePlaybackPolicy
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

    @Test fun highWaitsForMusicAndDoesNotPublishTheEarlierAutoResponse() = runTest {
        val music = PlaybackAudio("$url&itag=774", "audio/opus", 255840, null, null)
        val cache = MediaHeaders()
        val published = mutableListOf<PlaybackAudio>()
        var started = false
        val result = resolvePlaybackAudio(
            modern = { started = true; direct },
            legacy = { error("unexpected legacy fallback") },
            onSelected = { published.add(it); cache.remember(it) },
            ceilingKbps = 0,
            client = PlayerStreamClient.INNERTUBE_X_AUTO,
            mode = YouTubePlaybackPolicy.Mode.HIGH,
            music = { delay(1_700); music },
        )
        assertTrue(started)
        assertEquals(music.url, result.first)
        assertEquals(listOf(music), published)
        assertNull(cache[direct.url])
        assertNull(cache[music.url])
    }

    @Test fun autoAcceptsTheFirstValidDirectStreamAndKeepsItsHeaders() = runTest {
        val cache = MediaHeaders()
        val result = resolvePlaybackAudio(
            modern = { delay(30); direct },
            legacy = { error("unexpected legacy fallback") },
            onSelected = cache::remember,
            ceilingKbps = 0,
            client = PlayerStreamClient.INNERTUBE_X_AUTO,
            mode = YouTubePlaybackPolicy.Mode.AUTO,
            music = { delay(500); error("late Music request was not cancelled") },
        )
        assertEquals(direct.url, result.first)
        assertEquals(mapOf("User-Agent" to "player"), cache[direct.url])
    }

    @Test fun validSourceWinsAndHeadersStayWithExactUrl() = runTest {
        val cache = MediaHeaders(1)
        val result = resolvePlaybackAudio(
            { direct }, { error("legacy unexpectedly called") }, cache::remember, 128, PlayerStreamClient.INNERTUBE_X_AUTO,
        )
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
            val result = resolvePlaybackAudio(
                { block() }, { calls++; fallback }, { error("unexpected headers") }, 64, PlayerStreamClient.INNERTUBE_X_AUTO,
            )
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
            resolvePlaybackAudio(
                { started = true; delay(10_000); direct }, { legacy = true; fallback }, {}, 128, PlayerStreamClient.INNERTUBE_X_AUTO,
            )
        }
        yield()
        assertTrue(started)
        job.cancel(CancellationException("skip"))
        job.join()
        assertFalse(legacy)
        assertTrue(job.isCancelled)
    }

    @Test fun freshInstallAndLegacyVisionValuesMigrateToInnerTubeXAuto() = runTest {
        for (stored in listOf(null, "INNERTUBE_X", "INNERTUBE_X_AUTO", "VISIONOS", "unknown")) {
            val client = PlayerStreamClient.fromStored(stored)
            assertEquals(PlayerStreamClient.INNERTUBE_X_AUTO, client)
            val result = resolvePlaybackAudio(
                modern = { direct },
                legacy = { error("legacy should not be used") },
                onSelected = {},
                ceilingKbps = 128,
                client = client,
            )
            assertEquals(url, result.first)
        }
    }

    @Test fun moduleSwitchRestoresLegacySelectionAndSkipsModernRequestsWhenOff() = runTest {
        for (stored in listOf("ANDROID_VR", "WEB_REMIX")) {
            val original = PlayerStreamClient.fromStored(stored)
            val enabled = original.withModuleEnabled(true, null)
            assertEquals(PlayerStreamClient.INNERTUBE_X_AUTO, enabled)
            val disabled = enabled.withModuleEnabled(false, stored)
            assertEquals(original, disabled)
            assertEquals(fallback, resolvePlaybackAudio(
                modern = { throw AssertionError("disabled module started a request") },
                legacy = { fallback },
                onSelected = {},
                ceilingKbps = 128,
                client = disabled,
            ))
        }
        assertEquals(PlayerStreamClient.ANDROID_VR, PlayerStreamClient.INNERTUBE_X_AUTO.withModuleEnabled(false, null))
    }
}
