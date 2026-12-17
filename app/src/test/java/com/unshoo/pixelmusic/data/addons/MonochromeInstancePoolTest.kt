package com.unshoo.pixelmusic.data.addons

import androidx.datastore.preferences.core.preferencesOf
import com.unshoo.pixelmusic.data.lossless.constants.AudioSourceType
import com.unshoo.pixelmusic.data.lossless.constants.LosslessStreamingEnabledKey
import com.unshoo.pixelmusic.data.lossless.constants.MonochromeEnabledKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.runInterruptible
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

class MonochromeInstancePoolTest {

    @BeforeEach
    @AfterEach
    fun resetTracker() {
        AddonHealthTracker.clearAll()
        MonochromeInstancePool.resetRecoveryProbe()
    }

    private fun coolDownEveryDefaultMirror() {
        MonochromeInstancePool.DEFAULT_INSTANCES.forEach { AddonHealthTracker.recordFailure("mono:$it", "HTTP 503") }
    }

    @Test
    fun tracksAndConductorRaceAndShareTheVerifiedSession() {
        val searches = CountDownLatch(2)
        val stopped = CountDownLatch(1)
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val req = chain.request()
            val url = req.url
            val body = when (url.encodedPath) {
                "/catalog/search/tracks", "/search/tracks" -> {
                    searches.countDown()
                    check(searches.await(2, TimeUnit.SECONDS))
                    if (url.host == "conductor.monochrome.st") {
                        try {
                            while (!chain.call().isCanceled()) Thread.sleep(10)
                        } finally {
                            stopped.countDown()
                        }
                        throw java.io.IOException("Canceled")
                    }
                    check(url.host == "tracks.monochrome.st")
                    """{"tracks":[{"trackId":"123","title":"Never Fold","artistNames":["Sidhu Moose Wala"],"duration":180624}]}"""
                }
                "/track/123" -> {
                    check(url.queryParameter("s") == "verified")
                    check(req.header("Range") == "bytes=0-41")
                    "fLaC"
                }
                else -> error("Unexpected route")
            }
            Response.Builder().request(req).protocol(Protocol.HTTP_1_1)
                .code(200).message("OK").body(body.toResponseBody()).build()
        }.build()
        val sessions = MonochromeSessionManager({ error("unexpected challenge") }, client,
            load = { """{"session":"verified","expires":4102444800}""" })
        val stream = MonochromeInstancePool.resolve(
            client, "Never Fold", listOf("Sidhu Moose Wala"), null, 180624L, sessions = sessions,
        )
        assertEquals("https://tracks.monochrome.st/track/123", stream?.uri)
        assertTrue(stopped.await(2, TimeUnit.SECONDS))
        assertTrue(MonochromeInstancePool.activeInstances().contains(MonochromeInstancePool.CONDUCTOR))
    }

    @Test
    fun `html parked mirror enters cooldown while working monochrome server resolves flac`() {
        val available = AtomicBoolean(false)
        val client = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                val url = chain.request().url.toString()
                when {
                    url.startsWith("https://wolf.qqdl.site") -> Response.Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .header("Content-Type", "text/html")
                        .body("<html><body>Redirecting...</body></html>".toResponseBody("text/html".toMediaType()))
                        .build()

                    url.startsWith("https://conductor.monochrome.st/catalog/search/tracks") && !available.get() ->
                        Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                            .code(200).message("OK").body("""{"tracks":[]}""".toResponseBody()).build()

                    url.startsWith("https://conductor.monochrome.st/catalog/search/tracks") -> Response.Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .header("Content-Type", "application/json")
                        .body(
                            """
                            {"tracks":[{"id":"998877","title":"Blinding Lights","artistNames":["The Weeknd"],"duration":200040,"playable":true}]}
                            """.trimIndent().toResponseBody("application/json".toMediaType())
                        )
                        .build()

                    url == "https://conductor.monochrome.st/v2/play/998877?q=lossless&s=verified" ->
                        Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                            .code(200).message("OK").body("""{"url":"https://cdn.example/song.flac"}""".toResponseBody()).build()

                    url == "https://cdn.example/song.flac" &&
                        chain.request().header("Range") == "bytes=0-41" -> Response.Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(206)
                        .message("Partial Content")
                        .body("fLaC".toResponseBody())
                        .build()

                    else -> error("Unexpected probe URL: $url")
                }
            })
            .build()

        fun resolve(title: String) = MonochromeInstancePool.resolve(
            httpClient = client,
            sessions = MonochromeSessionManager(
                check = { error("Should reuse stored session") },
                client = client,
                load = { """{"session":"verified","expires":4102444800}""" },
            ),
            title = title,
            artists = listOf("The Weeknd"),
            album = null,
            durationMs = 200_040L,
            customInstancesRaw = "https://wolf.qqdl.site\nhttps://conductor.monochrome.st",
        )

        // Let both probes finish once. A winning stream may otherwise cancel the HTML mirror
        // before it has returned a response, in which case there is no failure to record.
        assertEquals(null, resolve("Unrelated recording"))
        assertFalse(AddonHealthTracker.isAvailable("mono:https://wolf.qqdl.site"))
        available.set(true)
        val stream = resolve("Blinding Lights")
        assertNotNull(stream)
        assertEquals(AudioSourceType.MONOCHROME, stream!!.source)
        assertEquals("https://cdn.example/song.flac", stream.uri)
        assertFalse(AddonHealthTracker.isAvailable("mono:https://wolf.qqdl.site"))
    }

    @Test
    fun `a search hit must open as FLAC and reports the STREAMINFO quality`() {
        var head = "<html>challenge</html>".encodeToByteArray()
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val body = when (chain.request().url.encodedPath) {
                "/catalog/search/tracks" -> """{"tracks":[{"trackId":"123","title":"Get Lucky","artistNames":["Daft Punk"]}]}""".toResponseBody()
                "/v2/play/123" -> """{"url":"/audio/123"}""".toResponseBody()
                "/audio/123" -> head.toResponseBody()
                else -> error("Unexpected route")
            }
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200)
                .message("OK").body(body).build()
        }.build()
        val sessions = MonochromeSessionManager({ error("unexpected challenge") }, client,
            load = { """{"session":"verified","expires":4102444800}""" })
        fun resolve() = MonochromeInstancePool.resolve(
            client, "Get Lucky", listOf("Daft Punk"), null, null, sessions = sessions,
        )
        assertEquals(null, resolve())
        head = ByteArray(42).apply {
            "fLaC".encodeToByteArray().copyInto(this)
            this[18] = 0x17
            this[19] = 0x70
            this[20] = 0x03
            this[21] = 0x70
        }
        val stream = resolve()
        assertEquals(96_000, stream?.sampleRate)
        assertEquals(24, stream?.bitDepth)
    }

    @Test
    fun conductorMatchesNeverFoldAndRetriesUsingFailedRequestId() {
        val reports = CountDownLatch(2)
        val attempts = mutableListOf<String?>()
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val req = chain.request()
            val url = req.url
            val body = when (url.encodedPath) {
                "/catalog/search/tracks" -> {
                    check(url.queryParameter("s") == null)
                    """{"tracks":[{"trackId":"x:abc","title":"Never Fold","artistNames":["Sidhu Moose Wala"],"duration":180624,"playable":true}]}"""
                }
                "/v2/play/x%3Aabc" -> {
                    check(url.queryParameter("s") == "verified" && url.queryParameter("q") == "lossless")
                    attempts.add(url.queryParameter("failed"))
                    if (attempts.size == 1) """{"url":"/audio/bad","rid":"first"}"""
                    else """{"url":"https://cdn.example/audio/good","rid":"second"}"""
                }
                "/audio/bad" -> "html"
                "/audio/good" -> {
                    check(req.header("Range") == "bytes=0-41" && url.queryParameter("s") == null)
                    "fLaC"
                }
                "/v2/report/first", "/v2/report/second" -> {
                    check(req.method == "POST" && url.queryParameter("s") == null)
                    reports.countDown()
                    ""
                }
                else -> error("Unexpected route")
            }
            Response.Builder().request(req).protocol(Protocol.HTTP_1_1)
                .code(200).message("OK").body(body.toResponseBody()).build()
        }.build()
        val sessions = MonochromeSessionManager({ error("unexpected challenge") }, client,
            load = { """{"session":"verified","expires":4102444800}""" })
        val stream = MonochromeInstancePool.resolve(
            client, "Never Fold", listOf("Sidhu Moose Wala"), null, 180624L, sessions = sessions,
        )
        assertEquals("https://cdn.example/audio/good", stream?.uri)
        assertEquals(listOf(null, "first"), attempts)
        assertTrue(reports.await(3, TimeUnit.SECONDS))
    }

    @Test
    fun `rate limited mirror is deprioritized behind healthy custom instances`() {
        AddonHealthTracker.noteOriginRateLimit("https://conductor.monochrome.st/track/1", "60")

        val active = MonochromeInstancePool.activeInstances("https://custom.mono.example")

        assertEquals("https://custom.mono.example", active.first())
        assertFalse(active.contains("https://conductor.monochrome.st"))
    }

    @Test
    fun `cancelling coroutine interrupts monochrome resolve and cancels active okhttp calls`() = runBlocking {
        val started = CountDownLatch(1)
        val sawCancel = AtomicBoolean(false)
        val client = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                started.countDown()
                val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
                while (System.nanoTime() < deadline) {
                    if (chain.call().isCanceled()) {
                        sawCancel.set(true)
                        throw java.io.IOException("Canceled")
                    }
                    try {
                        Thread.sleep(20)
                    } catch (_: InterruptedException) {
                        sawCancel.set(true)
                        throw java.io.IOException("Interrupted")
                    }
                }
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(504)
                    .message("Timeout")
                    .body("".toResponseBody())
                    .build()
            })
            .build()

        val job = async(Dispatchers.IO) {
            runInterruptible {
                MonochromeInstancePool.resolve(
                    httpClient = client,
                    title = "Blinding Lights",
                    artists = listOf("The Weeknd"),
                    album = null,
                    durationMs = 200_040L,
                    customInstancesRaw = "https://conductor.monochrome.st",
                )
            }
        }

        assertTrue(started.await(2, TimeUnit.SECONDS))
        val cancelStartedAt = System.nanoTime()
        job.cancelAndJoin()
        val elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - cancelStartedAt)

        assertTrue(elapsedMs < 1_000L, "Expected fast cancellation (<1s), took ${elapsedMs}ms")
        assertTrue(sawCancel.get(), "Expected OkHttp call to observe cancellation")
    }

    @Test
    fun `monochrome defaults to enabled when lossless master is on and explicit key is unset`() {
        val masterOnUnset = preferencesOf(LosslessStreamingEnabledKey to true)
        val masterOnExplicitOff = preferencesOf(
            LosslessStreamingEnabledKey to true,
            MonochromeEnabledKey to false,
        )
        val masterOffUnset = preferencesOf(LosslessStreamingEnabledKey to false)

        assertTrue(AddonManager.isBuiltInEnabled(AudioSourceType.MONOCHROME, masterOnUnset))
        assertFalse(AddonManager.isBuiltInEnabled(AudioSourceType.MONOCHROME, masterOnExplicitOff))
        assertFalse(AddonManager.isBuiltInEnabled(AudioSourceType.MONOCHROME, masterOffUnset))
    }

    @Test
    fun `wave 2 is skipped when wave 1 mirrors return clean JSON catalog misses`() {
        val hitHosts = java.util.concurrent.CopyOnWriteArrayList<String>()
        val client = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                val url = chain.request().url
                hitHosts.add(url.host)
                val body = if (url.host == "conductor.monochrome.st") {
                    """{"tracks":[]}"""
                } else {
                    """{"data":{"items":[]}}"""
                }
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .header("Content-Type", "application/json")
                    .body(body.toResponseBody("application/json".toMediaType()))
                    .build()
            })
            .build()

        val result = MonochromeInstancePool.resolve(
            httpClient = client,
            title = "Rare Missing Track",
            artists = listOf("Unknown Artist"),
            album = null,
            durationMs = 180_000L,
            customInstancesRaw = "https://conductor.monochrome.st\nhttps://api.monochrome.tf\nhttps://eu-central.monochrome.tf\nhttps://us-west.monochrome.tf\nhttps://arran.monochrome.tf",
        )

        assertEquals(null, result)
        assertFalse(hitHosts.contains("us-west.monochrome.tf"), "Wave 2 host should be skipped on clean Wave 1 misses: $hitHosts")
        assertFalse(hitHosts.contains("arran.monochrome.tf"), "Wave 2 host should be skipped on clean Wave 1 misses: $hitHosts")
    }

    @Test
    fun `wave 2 still runs when wave 1 hits HTTP errors`() {
        val hitHosts = java.util.concurrent.CopyOnWriteArrayList<String>()
        val client = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                val url = chain.request().url
                val urlString = url.toString()
                hitHosts.add(url.host)
                when {
                    urlString.contains("/track/?id=776655") -> Response.Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .header("Content-Type", "application/json")
                        .body("""{"data":{"OriginalTrackUrl":"https://cdn.example/wave2.flac"}}""".toResponseBody("application/json".toMediaType()))
                        .build()

                    url.host == "us-west.monochrome.tf" -> Response.Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .header("Content-Type", "application/json")
                        .body("""{"data":{"items":[{"id":"776655","title":"Found In Wave Two","artistNames":["Artist"],"duration":180}]}}""".toResponseBody("application/json".toMediaType()))
                        .build()

                    else -> Response.Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(502)
                        .message("Bad Gateway")
                        .body("".toResponseBody())
                        .build()
                }
            })
            .build()

        val result = MonochromeInstancePool.resolve(
            httpClient = client,
            title = "Found In Wave Two",
            artists = listOf("Artist"),
            album = null,
            durationMs = 180_000L,
            customInstancesRaw = "https://conductor.monochrome.st\nhttps://api.monochrome.tf\nhttps://eu-central.monochrome.tf\nhttps://us-west.monochrome.tf",
        )

        assertNotNull(result)
        assertEquals("https://cdn.example/wave2.flac", result!!.uri)
        assertTrue(hitHosts.contains("us-west.monochrome.tf"))
    }

    @Test
    fun `with every mirror cooling down only one recovery probe is allowed per window`() {
        coolDownEveryDefaultMirror()

        val first = MonochromeInstancePool.probeCandidates(null, forced = false, nowMs = 1_000_000L)
        val second = MonochromeInstancePool.probeCandidates(null, forced = false, nowMs = 1_001_000L)
        val afterWindow = MonochromeInstancePool.probeCandidates(null, forced = false, nowMs = 1_009_000L)

        assertEquals(1, first.size)
        assertTrue(second.isEmpty(), "Concurrent callers must fall through instead of re-probing dead mirrors")
        assertEquals(1, afterWindow.size)
    }

    @Test
    fun `manual pins and settings tests still probe cooling mirrors`() {
        coolDownEveryDefaultMirror()

        val forced = MonochromeInstancePool.probeCandidates(null, forced = true, nowMs = 1_000_000L)

        assertEquals(MonochromeInstancePool.DEFAULT_INSTANCES.toSet(), forced.toSet())
    }

    @Test
    fun `a healthy mirror keeps being used and does not consume the recovery window`() {
        AddonHealthTracker.recordFailure("mono:${MonochromeInstancePool.CONDUCTOR}", "HTTP 503")

        val candidates = MonochromeInstancePool.probeCandidates(null, forced = false, nowMs = System.currentTimeMillis())

        assertEquals(listOf(MonochromeInstancePool.TRACKS), candidates)
        coolDownEveryDefaultMirror()
        assertEquals(1, MonochromeInstancePool.probeCandidates(null, forced = false, nowMs = 1_000_000L).size)
    }

    @Test
    fun `resolve skips the network while every mirror is cooling down`() {
        coolDownEveryDefaultMirror()
        val hits = AtomicInteger()
        val client = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                hits.incrementAndGet()
                Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                    .code(503).message("Unavailable").body("".toResponseBody()).build()
            })
            .build()
        val sessions = MonochromeSessionManager({ error("unexpected challenge") }, client,
            load = { """{"session":"verified","expires":4102444800}""" })

        // The first caller is the recovery probe; the next one must not touch the network.
        MonochromeInstancePool.resolve(client, "Song", listOf("Artist"), null, 180_000L, sessions = sessions)
        val afterRecovery = hits.get()
        val result = MonochromeInstancePool.resolve(client, "Song", listOf("Artist"), null, 180_000L, sessions = sessions)

        assertNull(result)
        assertEquals(afterRecovery, hits.get())
    }

    @Test
    fun `playback stalls demote the mirror that served the stream`() {
        MonochromeInstancePool.notePlaybackFailure("https://tracks.monochrome.st/track/1", "Playback stall >4s")

        assertFalse(AddonHealthTracker.isAvailable("mono:${MonochromeInstancePool.TRACKS}"))
        assertTrue(AddonHealthTracker.isAvailable("mono:${MonochromeInstancePool.CONDUCTOR}"))
    }

    @Test
    fun `only stalls timeouts and 5xx blame the mirror`() {
        assertTrue(MonochromeInstancePool.isMirrorFault("Playback stall >2s"))
        assertTrue(MonochromeInstancePool.isMirrorFault("HTTP 503"))
        assertTrue(MonochromeInstancePool.isMirrorFault("Playback error ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT"))
        assertFalse(MonochromeInstancePool.isMirrorFault("HTTP 403"))
        assertFalse(MonochromeInstancePool.isMirrorFault("HTTP 429"))
        assertFalse(MonochromeInstancePool.isMirrorFault("Playback error ERROR_CODE_IO_FILE_NOT_FOUND"))
    }
}
