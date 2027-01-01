package com.unshoo.pixelmusic.data.remote.youtube.playback

import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okhttp3.MediaType.Companion.toMediaType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import unshoo.ianshulyadav.pixelmusic.innertube.utils.StreamClientUtils

class CleanVisionClientTest {
    @Test fun warmTrackIsBoundToSongQualityAndLifetime() {
        val slot = WarmTrack("one", false, 0, 100L)
        assertTrue(slot.matches("one", false, 0, 101L))
        assertFalse(slot.matches("two", false, 0, 101L))
        assertFalse(slot.matches("one", true, 0, 101L))
        assertFalse(slot.matches("one", false, 128, 101L))
        assertFalse(slot.matches("one", false, 0, 600100L))
        assertFalse(slot.matches("one", false, 0, 99L))
    }


    @Test
    fun decodeVisitorDataDecodesPercentEncodedTrailingEquals() {
        val decoded = CleanVisionClient.decodeVisitorData("CgtTestVisitor%3D%3D")
        assertEquals("CgtTestVisitor==", decoded)
        assertEquals("CgtPlain==", CleanVisionClient.decodeVisitorData("CgtPlain=="))
    }

    @Test
    fun resolvesPlainOpusStreamWithDecodedVisitorAndMatchingHeaders() = runTest {
        val seenHeaders = mutableListOf<Triple<String, String?, String?>>()
        var timeMs = 1_000_000L
        val http = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                val url = req.url.toString()
                val body = when {
                    url.contains("/sw.js_data") -> {
                        ")]}'\n[[null,null,[\"CgtVisitor123%3D%3D\"]]]"
                    }
                    url.contains("/youtubei/v1/player") -> {
                        seenHeaders += Triple(
                            url,
                            req.header("X-Goog-Visitor-Id"),
                            req.header("Origin"),
                        )
                        """
                        {
                          "playabilityStatus": {"status": "OK"},
                          "videoDetails": {"isLive": false, "lengthSeconds": "200"},
                          "streamingData": {
                            "adaptiveFormats": [
                              {
                                "itag": 140,
                                "url": "https://rr1.googlevideo.com/videoplayback?expire=4102444800&clen=3000000&itag=140&c=VISIONOS&cver=1.02",
                                "mimeType": "audio/mp4; codecs=\"mp4a.40.2\"",
                                "bitrate": 129000
                              },
                              {
                                "itag": 251,
                                "url": "https://rr1.googlevideo.com/videoplayback?expire=4102444800&clen=3800000&itag=251&c=VISIONOS&cver=1.02",
                                "mimeType": "audio/webm; codecs=\"opus\"",
                                "bitrate": 146870
                              }
                            ]
                          }
                        }
                        """.trimIndent()
                    }
                    else -> error("Unexpected URL: $url")
                }
                Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(body.toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()

        val client = CleanVisionClient(clientProvider = { http }, nowMs = { timeMs })
        client.prewarmVisitor()
        client.warmNext("kI7gzxyxwGE", false, 0)
        client.warmNext("kI7gzxyxwGE", false, 0)
        assertEquals(1, seenHeaders.size)
        val resolved = client.resolve("kI7gzxyxwGE", lowQuality = false, maxBitrateKbps = 0)
        assertNotNull(resolved)
        assertTrue(resolved!!.url.contains("itag=251"))
        assertEquals(CleanVisionClient.ORIGIN, resolved.headers?.get("Origin"))
        assertEquals(CleanVisionClient.REFERER, resolved.headers?.get("Referer"))
        assertEquals(CleanVisionClient.USER_AGENT, resolved.headers?.get("User-Agent"))
        assertEquals(1, seenHeaders.size)
        assertEquals("https://www.youtube.com/youtubei/v1/player?prettyPrint=false", seenHeaders[0].first)
        assertEquals("CgtVisitor123==", seenHeaders[0].second)
        assertEquals("https://www.youtube.com", seenHeaders[0].third)

        // Refusing the minted URL excludes only that track for 60s.
        assertEquals("kI7gzxyxwGE", client.onRefused(resolved.url))
        assertTrue(client.isExcluded("kI7gzxyxwGE"))
        assertNull(client.resolve("kI7gzxyxwGE", lowQuality = false, maxBitrateKbps = 0))
        timeMs += 61_000L
        assertFalse(client.isExcluded("kI7gzxyxwGE"))
    }

    @Test
    fun botCheckSetsBackoffAndClearsOnNetworkChange() = runTest {
        var timeMs = 1_000_000L
        val http = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                val body = if (req.url.toString().contains("/sw.js_data")) {
                    ")]}'\n[[null,null,[\"CgtVisitorBot%3D\"]]]"
                } else {
                    """{"playabilityStatus":{"status":"LOGIN_REQUIRED","reason":"Sign in to confirm you're not a bot"}}"""
                }
                Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(body.toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()

        val client = CleanVisionClient(clientProvider = { http }, nowMs = { timeMs })
        assertNull(client.resolve("vid1", lowQuality = false, maxBitrateKbps = 0))
        assertTrue(client.isBotChecked())
        client.onNetworkChanged()
        assertFalse(client.isBotChecked())
    }

    @Test
    fun streamClientUtilsResolvesVisionOsAndAndroidVr165Headers() {
        val vision = StreamClientUtils.resolveRequestProfile("VISIONOS", "1.02")
        assertEquals("https://www.youtube.com", vision.origin)
        assertEquals("https://www.youtube.com/", vision.referer)
        assertEquals(CleanVisionClient.USER_AGENT, vision.userAgent)

        val vr = StreamClientUtils.resolveRequestProfile("ANDROID_VR", "1.65.10")
        assertEquals("1.65.10", vr.resolvedClientVersion)
        assertNull(vr.origin)
    }
}
