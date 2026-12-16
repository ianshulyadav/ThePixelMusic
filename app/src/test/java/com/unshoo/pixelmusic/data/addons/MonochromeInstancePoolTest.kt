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
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

class MonochromeInstancePoolTest {

    @BeforeEach
    @AfterEach
    fun resetTracker() {
        AddonHealthTracker.clearAll()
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

                    url.startsWith("https://tracks.monochrome.st/search/tracks") && !available.get() ->
                        Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                            .code(200).message("OK").body("""{"tracks":[]}""".toResponseBody()).build()

                    url.startsWith("https://tracks.monochrome.st/search/tracks") -> Response.Builder()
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

                    url == "https://tracks.monochrome.st/track/998877?s=verified" &&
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
            customInstancesRaw = "https://wolf.qqdl.site\nhttps://tracks.monochrome.st",
        )

        // Let both probes finish once. A winning stream may otherwise cancel the HTML mirror
        // before it has returned a response, in which case there is no failure to record.
        assertEquals(null, resolve("Unrelated recording"))
        assertFalse(AddonHealthTracker.isAvailable("mono:https://wolf.qqdl.site"))
        available.set(true)
        val stream = resolve("Blinding Lights")
        assertNotNull(stream)
        assertEquals(AudioSourceType.MONOCHROME, stream!!.source)
        assertEquals("https://tracks.monochrome.st/track/998877", stream.uri)
        assertFalse(AddonHealthTracker.isAvailable("mono:https://wolf.qqdl.site"))
    }

    @Test
    fun `a search hit must open as FLAC and reports the STREAMINFO quality`() {
        var head = "<html>challenge</html>".encodeToByteArray()
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val body = when (chain.request().url.encodedPath) {
                "/search/tracks" -> """{"tracks":[{"trackId":"123","title":"Get Lucky","artistNames":["Daft Punk"]}]}""".toResponseBody()
                "/track/123" -> head.toResponseBody()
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
    fun `rate limited mirror is deprioritized behind healthy custom instances`() {
        AddonHealthTracker.noteOriginRateLimit("https://tracks.monochrome.st/track/1", "60")

        val active = MonochromeInstancePool.activeInstances("https://custom.mono.example")

        assertEquals("https://custom.mono.example", active.first())
        assertFalse(active.contains("https://tracks.monochrome.st"))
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
                    customInstancesRaw = "https://tracks.monochrome.st",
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
                val body = if (url.host == "tracks.monochrome.st") {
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
            customInstancesRaw = "https://tracks.monochrome.st\nhttps://api.monochrome.tf\nhttps://eu-central.monochrome.tf\nhttps://us-west.monochrome.tf\nhttps://arran.monochrome.tf",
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
            customInstancesRaw = "https://tracks.monochrome.st\nhttps://api.monochrome.tf\nhttps://eu-central.monochrome.tf\nhttps://us-west.monochrome.tf",
        )

        assertNotNull(result)
        assertEquals("https://cdn.example/wave2.flac", result!!.uri)
        assertTrue(hitHosts.contains("us-west.monochrome.tf"))
    }
}
