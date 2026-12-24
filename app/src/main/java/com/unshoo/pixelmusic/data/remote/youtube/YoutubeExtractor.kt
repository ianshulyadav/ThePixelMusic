package com.unshoo.pixelmusic.data.remote.youtube

import com.unshoo.pixelmusic.data.remote.youtube.playback.YouTubeAddressFamily
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

internal class YoutubeExtractor(baseClient: OkHttpClient) : Downloader() {
    // Dedicated pool and hard callTimeout keep hung watch pages from stalling on stale sockets.
    private val connectionPool = ConnectionPool(4, 30, TimeUnit.SECONDS).also {
        YouTubeAddressFamily.registerConnectionPool(it)
    }
    private val client: OkHttpClient = baseClient.newBuilder()
        .dns(YouTubeAddressFamily.wrapDns(baseClient.dns))
        .addInterceptor(YouTubeAddressFamily.connectGuard)
        .connectionPool(connectionPool)
        .pingInterval(5, TimeUnit.SECONDS)
        .callTimeout(5, TimeUnit.SECONDS)
        .build()
    private val cookies = ConcurrentHashMap<String, String>()

    private fun getCookies(url: String): String {
        val resultCookies: MutableList<String> = ArrayList()
        if (url.contains(YOUTUBE_DOMAIN)) {
            val youtubeCookie = getCookie(YOUTUBE_RESTRICTED_MODE_COOKIE_KEY)
            if (youtubeCookie != null) {
                resultCookies.add(youtubeCookie)
            }
        }
        val recaptchaCookie = getCookie(RECAPTCHA_COOKIES_KEY)
        if (recaptchaCookie != null) {
            resultCookies.add(recaptchaCookie)
        }
        return concatCookies(resultCookies)
    }

    private fun getCookie(key: String): String? {
        return cookies[key]
    }

    @Throws(IOException::class, ReCaptchaException::class)
    override fun execute(request: Request): Response {
        val url = request.url()
        // NewPipe calls /next inside fetchPage() for related videos we never read.
        if (NEXT_ENDPOINT in url) {
            return Response(200, "OK", emptyMap(), EMPTY_NEXT_RESPONSE, url)
        }
        val httpMethod = request.httpMethod()
        val headers = request.headers()
        val dataToSend = request.dataToSend()
        val requestBody: RequestBody? = dataToSend?.toRequestBody()

        val requestBuilder = okhttp3.Request.Builder()
            .method(httpMethod, requestBody).url(url)
            .addHeader("User-Agent", USER_AGENT)
        val cookies = getCookies(url)
        if (cookies.isNotEmpty()) {
            requestBuilder.addHeader("Cookie", cookies)
        }
        for ((headerName, headerValueList) in headers) {
            if (headerValueList.size > 1) {
                requestBuilder.removeHeader(headerName)
                for (headerValue in headerValueList) {
                    requestBuilder.addHeader(headerName, headerValue)
                }
            } else if (headerValueList.size == 1) {
                requestBuilder.header(headerName, headerValueList[0])
            }
        }
        client.newCall(requestBuilder.build()).execute().use { response ->
            if (response.code == 429) {
                throw ReCaptchaException("reCaptcha Challenge requested", url)
            }
            val responseBodyToReturn = response.body?.string()
            val latestUrl = response.request.url.toString()
            return Response(
                response.code, response.message, response.headers.toMultimap(),
                responseBodyToReturn, latestUrl
            )
        }
    }

    private fun concatCookies(cookieStrings: Collection<String>): String {
        val cookieSet: MutableSet<String?> = HashSet()
        for (cookies in cookieStrings) {
            cookieSet.addAll(splitCookies(cookies))
        }
        return cookieSet.joinToString("; ").trim(' ')
    }

    private fun splitCookies(cookies: String): Set<String?> {
        return HashSet(listOf(*cookies.split("; *".toRegex()).toTypedArray()))
    }

    companion object {
        const val USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/141.0.0.0 Safari/537.36"
        const val YOUTUBE_RESTRICTED_MODE_COOKIE_KEY = "youtube_restricted_mode_key"
        const val YOUTUBE_DOMAIN = "youtube.com"
        const val RECAPTCHA_COOKIES_KEY = "recaptcha_cookies"
        private const val NEXT_ENDPOINT = "/youtubei/v1/next"
        private const val EMPTY_NEXT_RESPONSE =
            """{"responseContext":{},"contents":{},"currentVideoEndpoint":{},"trackingParams":""}"""
    }
}
