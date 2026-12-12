package com.unshoo.pixelmusic.data.network.lyrics

import com.unshoo.pixelmusic.data.model.LyricsSourcePreference
import kotlinx.coroutines.runBlocking
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import retrofit2.HttpException
import retrofit2.Response

class LyricsRequestGateTest {
    private fun failure(code: Int, retry: String = "10"): Nothing {
        val response = okhttp3.Response.Builder()
            .request(Request.Builder().url("https://lrclib.net/api/search").build())
            .protocol(Protocol.HTTP_1_1).code(code).message("error")
            .header("Retry-After", retry).build()
        throw HttpException(Response.error<String>("".toResponseBody(), response))
    }

    @Test fun missingTrackIsAnEmptyResult() = runBlocking {
        assertNull(LyricsRequestGate().request<String> { failure(404) })
    }

    @Test fun paymentRequiredIsNotAMissingTrack() {
        val error = assertThrows(HttpException::class.java) {
            runBlocking { LyricsRequestGate().request<String> { failure(402) } }
        }
        assertEquals(402, error.code())
    }

    @Test fun cooldownIsIsolatedAndExpires() = runBlocking {
        var time = 1000L
        val gate = LyricsRequestGate { time }
        assertTrue(runCatching { gate.request<String> { failure(429) } }.exceptionOrNull() is LyricsRateLimited)
        time += 9999
        assertTrue(runCatching { gate.request<String> { error("request leaked") } }.exceptionOrNull() is LyricsRateLimited)
        assertEquals("ok", LyricsRequestGate { time }.request { "ok" })
        time++
        assertEquals("ok", gate.request { "ok" })
    }

    @Test fun useOnlineFirstUnlessUserChoseAnotherPriority() {
        assertEquals(LyricsSourcePreference.API_FIRST, LyricsSourcePreference.fromName(null))
        assertEquals(LyricsSourcePreference.LOCAL_FIRST, LyricsSourcePreference.fromName("LOCAL_FIRST"))
    }
}
