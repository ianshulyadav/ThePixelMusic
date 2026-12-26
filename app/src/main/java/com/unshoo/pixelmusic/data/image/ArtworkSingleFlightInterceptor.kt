package com.unshoo.pixelmusic.data.image

import okhttp3.Headers
import okhttp3.Interceptor
import okhttp3.MediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import java.io.IOException
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap

/**
 * OkHttp interceptor for Coil's image client that provides:
 * 1. **Single-flight deduplication**: concurrent GET requests for the same canonical artwork URL
 *    coalesce onto one network call instead of firing duplicate downloads.
 * 2. **Transparent YouTube thumbnail fallback**: when `maxresdefault.jpg` / `sddefault.jpg` /
 *    `hq720.jpg` returns 404, steps down `maxresdefault -> sddefault -> hqdefault` inside the
 *    same OkHttp call and records missing tiers in [YouTubeThumbnailCache] so future requests
 *    skip dead URLs without triggering UI `onError` retry storms.
 */
class ArtworkSingleFlightInterceptor : Interceptor {

    companion object {
        private const val MAX_SHARED_BODY_BYTES = 2 * 1024 * 1024 // 2 MiB safety cap
    }

    private data class BufferedImageResponse(
        val code: Int,
        val message: String,
        val protocol: Protocol,
        val headers: Headers,
        val contentType: MediaType?,
        val bytes: ByteArray,
        val requestUrl: String
    ) {
        fun toResponse(originalRequest: Request): Response {
            val resolvedRequest = if (originalRequest.url.toString() == requestUrl) {
                originalRequest
            } else {
                originalRequest.newBuilder().url(requestUrl).build()
            }
            return Response.Builder()
                .request(resolvedRequest)
                .protocol(protocol)
                .code(code)
                .message(message)
                .headers(headers)
                .body(bytes.toResponseBody(contentType))
                .build()
        }
    }

    private val inFlight = ConcurrentHashMap<String, CompletableFuture<BufferedImageResponse?>>()

    override fun intercept(chain: Interceptor.Chain): Response {
        val originalRequest = chain.request()
        if (!originalRequest.method.equals("GET", ignoreCase = true)) {
            return chain.proceed(originalRequest)
        }

        val initialUrl = originalRequest.url.toString()
        val rewrittenUrl = YouTubeThumbnailCache.rewriteIfMaxResMissing(initialUrl)
        val effectiveRequest = if (rewrittenUrl != initialUrl) {
            originalRequest.newBuilder().url(rewrittenUrl).build()
        } else {
            originalRequest
        }
        val key = effectiveRequest.url.toString()

        val mine = CompletableFuture<BufferedImageResponse?>()
        val existing = inFlight.putIfAbsent(key, mine)
        if (existing != null) {
            val shared = try {
                existing.get()
            } catch (_: Exception) {
                null
            }
            if (shared != null) {
                return shared.toResponse(originalRequest)
            }
            // Leader returned unbufferable/large/failed response; proceed independently.
            return executeWithFallback(chain, effectiveRequest)
        }

        var openResponse: Response? = null
        return try {
            val response = executeWithFallback(chain, effectiveRequest)
            openResponse = response
            val contentType = response.body.contentType()
            val contentLength = response.body.contentLength()
            val canBuffer = response.isSuccessful &&
                (contentType == null || contentType.type.equals("image", ignoreCase = true)) &&
                contentLength in -1L..MAX_SHARED_BODY_BYTES.toLong()

            if (!canBuffer) {
                mine.complete(null)
                openResponse = null
                response
            } else {
                // Only share if we actually read <= MAX_SHARED_BODY_BYTES.
                val source = response.body.source()
                val reachedLimit = source.request(MAX_SHARED_BODY_BYTES.toLong() + 1L)
                if (reachedLimit) {
                    // Exceeds cap: stream directly without buffering the whole payload in memory.
                    mine.complete(null)
                    openResponse = null
                    response
                } else {
                    val bytes = source.buffer.readByteArray()
                    val buffered = BufferedImageResponse(
                        code = response.code,
                        message = response.message,
                        protocol = response.protocol,
                        headers = response.headers,
                        contentType = contentType,
                        bytes = bytes,
                        requestUrl = response.request.url.toString()
                    )
                    response.close()
                    openResponse = null
                    mine.complete(buffered)
                    buffered.toResponse(originalRequest)
                }
            }
        } catch (t: Throwable) {
            runCatching { openResponse?.close() }
            mine.complete(null)
            throw t
        } finally {
            inFlight.remove(key, mine)
        }
    }

    private fun executeWithFallback(chain: Interceptor.Chain, request: Request): Response {
        val url = request.url.toString()
        val candidates = YouTubeThumbnailCache.fallbackCandidates(url)
        if (candidates.size <= 1) {
            return chain.proceed(request)
        }

        var lastException: IOException? = null
        for (index in candidates.indices) {
            val candidateUrl = candidates[index]
            val candidateRequest = if (candidateUrl == url) {
                request
            } else {
                request.newBuilder().url(candidateUrl).build()
            }
            try {
                val response = chain.proceed(candidateRequest)
                if (response.isSuccessful) {
                    return response
                }
                val isMissingTier = response.code == 404 || response.code == 410
                if (isMissingTier && YouTubeThumbnailCache.isMaxResUrl(candidateUrl)) {
                    YouTubeThumbnailCache.markMaxResMissingForUrl(candidateUrl)
                }
                // Keep non-404/410 responses or the final candidate's response open for the caller.
                if (!isMissingTier || index == candidates.lastIndex) {
                    return response
                }
                // OkHttp requires closing the previous response BEFORE calling chain.proceed() again.
                response.close()
            } catch (e: IOException) {
                lastException = e
                if (index == candidates.lastIndex) {
                    throw e
                }
            }
        }
        throw (lastException ?: IOException("Failed to fetch thumbnail: $url"))
    }
}
