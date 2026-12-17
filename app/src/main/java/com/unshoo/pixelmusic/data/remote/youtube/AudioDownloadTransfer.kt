package com.unshoo.pixelmusic.data.remote.youtube

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import kotlin.coroutines.coroutineContext

// Run on Dispatchers.IO. Keep the response and file handles inside the worker's lifetime,
// and interrupt a blocked network read immediately when WorkManager stops the worker.
internal suspend fun <T> Call.useForDownload(read: (Response) -> T): T =
    suspendCancellableCoroutine { continuation ->
        continuation.invokeOnCancellation { cancel() }
        continuation.resumeWith(runCatching { execute().use(read) })
    }

internal object AudioDownloadTransfer {
    private const val FIRST_BYTES = 3L * 1024 * 1024
    private const val MIN_PART_BYTES = 1024L * 1024
    private val contentRange = Regex("""bytes (\d+)-(\d+)/(\d+)""", RegexOption.IGNORE_CASE)

    private class RangeUnsupported : IOException("Server did not honor byte range")
    private class HttpFailure(code: Int) : IOException("Audio download HTTP $code")

    suspend fun download(client: Call.Factory, request: Request, file: File, connections: Int) =
        withContext(Dispatchers.IO) {
            val parallelism = connections.coerceIn(1, 4)
            try {
                transfer(client, request, file, parallelism)
            } catch (e: RangeUnsupported) {
                ensureActive()
                // Some CDNs accept the first range but return 200 for later offsets.
                // All range writers have exited before we truncate and start over.
                transfer(client, request, file, 1, plain = true)
            }
        }

    private suspend fun transfer(
        client: Call.Factory,
        request: Request,
        file: File,
        connections: Int,
        plain: Boolean = false,
    ) = coroutineScope {
        RandomAccessFile(file, "rw").use { it.setLength(0) }
        // This first response is audio, even for small files and servers that ignore Range.
        val first = request.newBuilder().apply {
            if (plain) removeHeader("Range")
            else header("Range", if (connections == 1) "bytes=0-" else "bytes=0-${FIRST_BYTES - 1}")
        }.build()
        client.newCall(first).useForDownload { response ->
            if (response.code == 416 && !plain) throw RangeUnsupported()
            checkResponse(response)
            val range = if (response.code == 206) parseRange(response, 0) else null
            val total = range?.total ?: response.body.contentLength()
            val firstEnd = range?.end ?: (total - 1)
            val validator = response.header("ETag")?.takeUnless { it.startsWith("W/") }
                ?: response.header("Last-Modified")
            val remaining = total - firstEnd - 1
            // With large files, give the first connection a second piece once it finishes
            // the opening range, instead of leaving a single playlist socket to fetch most of a FLAC.
            val reserve = if (connections > 1 && total / connections > firstEnd + 1 + MIN_PART_BYTES) {
                total / connections - (firstEnd + 1)
            } else 0L
            if (remaining > 0 && connections > 1) {
                val parts = (remaining / MIN_PART_BYTES).coerceIn(1L, connections - 1L)
                val size = (remaining - reserve) / parts
                repeat(parts.toInt()) { index ->
                    val start = firstEnd + 1 + size * index
                    val end = if (index == parts.toInt() - 1) total - reserve - 1 else start + size - 1
                    launch { copyRange(client, request, file, start, end, total, validator) }
                }
            }
            var offset = 0L
            try {
                copyBody(response, file, 0, firstEnd.takeIf { total >= 0 }, coroutineContext) { offset += it }
            } catch (e: IOException) {
                ensureActive()
                if (range == null || e is RangeUnsupported || offset > firstEnd) throw e
                // Resume a broken first range without discarding completed parallel writes.
            }
            val end = if (connections == 1) total - 1 else firstEnd
            if (offset <= end || reserve > 0) {
                launch {
                    if (offset <= end) copyRange(client, request, file, offset, end, total, validator)
                    if (reserve > 0) copyRange(client, request, file, total - reserve, total - 1, total, validator)
                }
            }
            Unit
        }
    }

    private suspend fun copyRange(
        client: Call.Factory,
        request: Request,
        file: File,
        start: Long,
        end: Long,
        total: Long,
        validator: String?,
    ) {
        var offset = start
        var retried = false
        val context = coroutineContext
        while (offset <= end) {
            context.ensureActive()
            val part = request.newBuilder().header("Range", "bytes=$offset-$end").apply {
                if (validator != null) header("If-Range", validator)
            }.build()
            try {
                client.newCall(part).useForDownload { response ->
                    if (response.code == 200 || response.code == 416) throw RangeUnsupported()
                    checkResponse(response)
                    val range = parseRange(response, offset)
                    if (range.total != total || range.end > end) throw RangeUnsupported()
                    val etag = response.header("ETag")
                    if (validator?.startsWith('"') == true && etag != null && etag != validator) {
                        throw RangeUnsupported()
                    }
                    copyBody(response, file, offset, range.end, context) { offset += it }
                }
            } catch (e: IOException) {
                context.ensureActive()
                if (retried || e is RangeUnsupported || e is HttpFailure || offset > end) throw e
                retried = true
            }
        }
    }

    private fun checkResponse(response: Response) {
        if (response.code != 200 && response.code != 206) throw HttpFailure(response.code)
        val type = response.body.contentType()
        if (type?.type == "text" || type?.subtype == "json") throw IOException("Non-audio response")
    }

    private data class Range(val end: Long, val total: Long)

    private fun parseRange(response: Response, start: Long): Range {
        val fields = contentRange.matchEntire(response.header("Content-Range").orEmpty())?.groupValues
            ?: throw RangeUnsupported()
        val end = fields[2].toLongOrNull() ?: throw RangeUnsupported()
        val total = fields[3].toLongOrNull() ?: throw RangeUnsupported()
        if (fields[1].toLongOrNull() != start || end !in start until total) throw RangeUnsupported()
        return Range(end, total)
    }

    private fun copyBody(
        response: Response,
        file: File,
        start: Long,
        end: Long?,
        context: kotlin.coroutines.CoroutineContext,
        onWrite: (Int) -> Unit = {},
    ) {
        val input = response.body.byteStream()
        val buffer = ByteArray(128 * 1024)
        var position = start
        RandomAccessFile(file, "rw").use { output ->
            output.seek(start)
            while (true) {
                context.ensureActive()
                val count = input.read(buffer)
                if (count < 0) break
                if (end != null && count > end - position + 1) throw RangeUnsupported()
                output.write(buffer, 0, count)
                position += count
                onWrite(count)
            }
        }
        if (position == start || (end != null && position != end + 1)) {
            throw IOException("Incomplete audio response")
        }
    }
}
