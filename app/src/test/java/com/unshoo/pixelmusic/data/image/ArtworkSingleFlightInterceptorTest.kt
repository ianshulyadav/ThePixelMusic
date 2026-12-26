package com.unshoo.pixelmusic.data.image

import io.mockk.every
import io.mockk.mockk
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody
import okio.Buffer
import okio.BufferedSource
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.IOException

class ArtworkSingleFlightInterceptorTest {

    private class CloseTrackingBody(
        private val bytes: ByteArray,
        private val mime: String = "image/jpeg"
    ) : ResponseBody() {
        var closed: Boolean = false
        override fun contentType() = mime.toMediaType()
        override fun contentLength() = bytes.size.toLong()
        override fun source(): BufferedSource = Buffer().write(bytes)
        override fun close() {
            closed = true
            super.close()
        }
    }

    private fun strictChain(
        initialRequest: Request,
        responder: (Request) -> Response
    ): Pair<Interceptor.Chain, MutableList<Pair<String, CloseTrackingBody>>> {
        val seen = mutableListOf<Pair<String, CloseTrackingBody>>()
        var lastBody: CloseTrackingBody? = null
        val chain = mockk<Interceptor.Chain>(relaxed = true)
        every { chain.request() } returns initialRequest
        every { chain.proceed(any()) } answers {
            val req = firstArg<Request>()
            if (lastBody != null && !lastBody!!.closed) {
                throw IllegalStateException("cannot make a new request because the previous response is still open: please call response.close()")
            }
            val resp = responder(req)
            val body = resp.body as CloseTrackingBody
            lastBody = body
            seen.add(req.url.toString() to body)
            resp
        }
        return chain to seen
    }

    private fun response(request: Request, code: Int, bodyBytes: ByteArray = byteArrayOf(1, 2, 3)): Response {
        val body = CloseTrackingBody(bodyBytes)
        return Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message(if (code == 200) "OK" else "Error")
            .body(body)
            .build()
    }

    @Test
    fun `closes 404 responses before requesting next thumbnail fallback tier`() {
        val interceptor = ArtworkSingleFlightInterceptor()
        val req = Request.Builder().url("https://i.ytimg.com/vi/testvid_close1/maxresdefault.jpg").build()
        val (chain, seen) = strictChain(req) { r ->
            when {
                r.url.toString().contains("maxresdefault") -> response(r, 404)
                r.url.toString().contains("sddefault") -> response(r, 404)
                else -> response(r, 200, byteArrayOf(9, 8, 7))
            }
        }

        val finalResp = interceptor.intercept(chain)
        assertEquals(200, finalResp.code)
        assertEquals(3, seen.size)
        assertTrue(seen[0].second.closed, "maxresdefault 404 must be closed before proceeding")
        assertTrue(seen[1].second.closed, "sddefault 404 must be closed before proceeding")
        assertTrue(seen[2].second.closed, "successful buffered response should be closed after buffering")
        finalResp.close()
    }

    @Test
    fun `returns final 404 response open when all fallback tiers return 404`() {
        val interceptor = ArtworkSingleFlightInterceptor()
        val req = Request.Builder().url("https://i.ytimg.com/vi/testvid_all404/maxresdefault.jpg").build()
        val (chain, seen) = strictChain(req) { r -> response(r, 404) }

        val finalResp = interceptor.intercept(chain)
        assertEquals(404, finalResp.code)
        assertEquals(4, seen.size)
        assertTrue(seen[0].second.closed)
        assertTrue(seen[1].second.closed)
        assertTrue(seen[2].second.closed)
        assertFalse(seen[3].second.closed, "final 404 must remain open for caller")
        finalResp.close()
    }

    @Test
    fun `stops immediately on non-404 status without leaking or retrying`() {
        val interceptor = ArtworkSingleFlightInterceptor()
        val req = Request.Builder().url("https://i.ytimg.com/vi/testvid_500/maxresdefault.jpg").build()
        val (chain, seen) = strictChain(req) { r -> response(r, 500) }

        val finalResp = interceptor.intercept(chain)
        assertEquals(500, finalResp.code)
        assertEquals(1, seen.size)
        assertFalse(seen[0].second.closed)
        finalResp.close()
    }

    @Test
    fun `handles IOException after closing previous 404 response`() {
        val interceptor = ArtworkSingleFlightInterceptor()
        val req = Request.Builder().url("https://i.ytimg.com/vi/testvid_ioerr/maxresdefault.jpg").build()
        val (chain, seen) = strictChain(req) { r ->
            when {
                r.url.toString().contains("maxresdefault") -> response(r, 404)
                r.url.toString().contains("sddefault") -> throw IOException("timeout")
                else -> response(r, 200, byteArrayOf(4, 5, 6))
            }
        }

        val finalResp = interceptor.intercept(chain)
        assertEquals(200, finalResp.code)
        assertEquals(2, seen.size)
        assertTrue(seen[0].second.closed)
        finalResp.close()
    }
}
