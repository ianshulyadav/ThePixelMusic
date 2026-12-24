package com.unshoo.pixelmusic.data.addons

import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class MonochromeSessionTest {
    private val track = Request.Builder().url("https://tracks.monochrome.st/track/42").build()

    private fun Interceptor.Chain.reply(body: String, code: Int = 200): Response =
        Response.Builder().request(request()).protocol(Protocol.HTTP_1_1).code(code)
            .message("test").body(body.toResponseBody()).build()

    @Test
    fun rejectedSessionRenewsOnceAndNextRangeReusesIt() {
        var checks = 0
        val sent = mutableListOf<String?>()
        val api = OkHttpClient.Builder().addInterceptor { chain ->
            check(chain.request().method == "POST")
            check(chain.request().url.toString() == "https://conductor.monochrome.st/session")
            chain.reply("""{"session":"new+/=","expires":4102444800}""")
        }.build()
        val sessions = MonochromeSessionManager(
            check = { checks++; "token" }, client = api,
            load = { """{"session":"old","expires":4102444800}""" },
        )
        val player = OkHttpClient.Builder().addInterceptor(sessions.interceptor()).addInterceptor { chain ->
            val value = chain.request().url.queryParameter("s")
            sent.add(value)
            chain.reply("", if (value == "old") 401 else 206)
        }.build()
        repeat(2) { player.newCall(track).execute().use { assertEquals(206, it.code) } }
        assertEquals(listOf("old", "new+/=", "new+/="), sent)
        assertEquals(1, checks)
    }

    @Test
    fun successfulEmptySessionDoesNotAppendAParameterOrRepeatTheChallenge() {
        var checks = 0
        val api = OkHttpClient.Builder().addInterceptor { it.reply("{}") }.build()
        val sessions = MonochromeSessionManager({ checks++; "token" }, api)
        val player = OkHttpClient.Builder().addInterceptor(sessions.interceptor()).addInterceptor { chain ->
            assertEquals(track.url, chain.request().url)
            chain.reply("fLaC")
        }.build()
        repeat(2) { player.newCall(track).execute().close() }
        assertEquals(1, checks)
    }

    @Test
    fun repeatedUnauthorizedResponseStopsAfterOneRetry() {
        var checks = 0
        val api = OkHttpClient.Builder().addInterceptor { it.reply("""{"session":"rejected"}""") }.build()
        val sessions = MonochromeSessionManager({ checks++; "token" }, api)
        val player = OkHttpClient.Builder().addInterceptor(sessions.interceptor()).addInterceptor {
            it.reply("", 401)
        }.build()
        player.newCall(track).execute().use { assertEquals(401, it.code) }
        assertEquals(2, checks)
    }

    @Test
    fun failedCheckRestsAndNeverSendsAnUnsignedRequest() {
        var checks = 0
        val sessions = MonochromeSessionManager({ checks++; null }, OkHttpClient())
        val player = OkHttpClient.Builder().addInterceptor(sessions.interceptor())
            .addInterceptor { error("unexpected network request") }.build()
        repeat(2) {
            assertThrows(MonochromeCheckPending::class.java) { player.newCall(track).execute().close() }
        }
        assertEquals(1, checks)
    }

    @Test
    fun publicDownloadNeverStartsVerification() {
        val sessions = MonochromeSessionManager({ error("unexpected challenge") }, OkHttpClient())
        val client = OkHttpClient.Builder().addInterceptor(sessions.interceptor(forDownload = true))
            .addInterceptor { chain ->
                assertEquals(track.url, chain.request().url)
                chain.reply("fLaC", 206)
            }.build()
        client.newCall(track).execute().use { assertEquals(206, it.code) }
    }

    @Test
    fun gatedDownloadRetriesTheSameRangeWithItsSession() {
        val sessions = MonochromeSessionManager({ error("unexpected challenge") }, OkHttpClient(),
            load = { """{"session":"valid","expires":4102444800}""" })
        val requests = mutableListOf<String?>()
        val client = OkHttpClient.Builder().addInterceptor(sessions.interceptor(forDownload = true))
            .addInterceptor { chain ->
                assertEquals("bytes=42-99", chain.request().header("Range"))
                requests.add(chain.request().url.queryParameter("s"))
                chain.reply("", if (requests.size == 1) 401 else 206)
            }.build()
        client.newCall(track.newBuilder().header("Range", "bytes=42-99").build()).execute().close()
        assertEquals(listOf(null, "valid"), requests)
    }

    @Test
    fun conductorOnlyAuthenticatesSearchWhenRequested() {
        val sent = mutableListOf<String?>()
        val sessions = MonochromeSessionManager({ error("unexpected verification") }, OkHttpClient(),
            load = { """{"session":"verified","expires":4102444800}""" })
        val client = OkHttpClient.Builder().addInterceptor(sessions.interceptor()).addInterceptor { chain ->
            sent.add(chain.request().url.queryParameter("s"))
            chain.reply("{}", if (sent.size == 1) 401 else 200)
        }.build()
        client.newCall(Request.Builder().url("https://conductor.monochrome.st/catalog/search/tracks?q=test").build())
            .execute().use { assertEquals(200, it.code) }
        assertEquals(listOf(null, "verified"), sent)
    }

    @Test
    fun customHostsAndSearchNeverReceiveTheSession() {
        val sessions = MonochromeSessionManager({ error("unexpected check") }, OkHttpClient(),
            load = { """{"session":"private","expires":4102444800}""" })
        val player = OkHttpClient.Builder().addInterceptor(sessions.interceptor()).addInterceptor { chain ->
            assertEquals(null, chain.request().url.queryParameter("s"))
            chain.reply("")
        }.build()
        for (url in listOf("https://tracks.monochrome.st.example/track/1", "http://tracks.monochrome.st/track/1",
            "https://tracks.monochrome.st/search/tracks", "https://tracks.monochrome.st:8443/track/1")) {
            player.newCall(track.newBuilder().url(url).build()).execute().close()
        }
    }

    @Test
    fun onSessionReadyFiresOnlyAfterSuccessfulExchange() {
        var readyCount = 0
        val failingSessions = MonochromeSessionManager(
            check = { null },
            client = OkHttpClient(),
            onSessionReady = { readyCount++ },
        )
        val failingClient = OkHttpClient.Builder().addInterceptor(failingSessions.interceptor()).build()
        assertThrows(MonochromeCheckPending::class.java) { failingClient.newCall(track).execute().close() }
        assertEquals(0, readyCount)

        val api = OkHttpClient.Builder().addInterceptor { it.reply("""{"session":"ok","expires":4102444800}""") }.build()
        val okSessions = MonochromeSessionManager(
            check = { "token" },
            client = api,
            onSessionReady = { readyCount++ },
        )
        val okClient = OkHttpClient.Builder()
            .addInterceptor(okSessions.interceptor())
            .addInterceptor { it.reply("fLaC", 206) }
            .build()
        okClient.newCall(track).execute().use { assertEquals(206, it.code) }
        assertEquals(1, readyCount)
    }
}
