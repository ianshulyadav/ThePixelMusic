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
import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.coroutineContext

// Run on Dispatchers.IO. Keep the response and file handles inside the worker's lifetime,
// and interrupt a blocked network read immediately when WorkManager stops the worker.
internal suspend fun <T> Call.useForDownload(read: suspend (Response) -> T): T = coroutineScope {
    suspendCancellableCoroutine { continuation ->
        continuation.invokeOnCancellation { this@useForDownload.cancel() }
        // Keep cancellation attached during both execute() and a suspended body read.
        launch(Dispatchers.IO) {
            continuation.resumeWith(runCatching { execute().use { read(it) } })
        }
    }
}

internal object AudioDownloadTransfer {
    private const val BUFFER_BYTES = 128 * 1024
    private const val CHUNK_BYTES = 2L * 1024 * 1024
    private const val MAX_CHUNK_BYTES = 12L * 1024 * 1024

    // Larger requests amortize expensive round trips. Keep a short work queue on
    // bandwidth-limited links so a slow socket cannot own half of a large track.
    internal fun chunkSize(remaining: Long, connections: Int, headerNanos: Long, bodyNanos: Long): Long {
        if (headerNanos < bodyNanos / 2) return CHUNK_BYTES
        return ((remaining + connections - 1) / connections).coerceIn(CHUNK_BYTES, MAX_CHUNK_BYTES)
    }

    private val contentRange = Regex("""bytes (\d+)-(\d+)/(\d+)""", RegexOption.IGNORE_CASE)

    private class RangeUnsupported : IOException("Server did not honor byte range")
    private class HttpFailure(code: Int) : IOException("Audio download HTTP $code")

    suspend fun download(client: Call.Factory, request: Request, file: File, connections: Int, meter: DownloadMeter? = null) =
        withContext(Dispatchers.IO) {
            val parallelism = connections.coerceIn(1, 4)
            try {
                transfer(client, request, file, parallelism, meter)
            } catch (e: RangeUnsupported) {
                ensureActive()
                // Some CDNs accept the first range but return 200 for later offsets.
                // All range writers have exited before we truncate and start over.
                transfer(client, request, file, 1, meter, plain = true)
            }
        }

    private suspend fun transfer(
        client: Call.Factory,
        request: Request,
        file: File,
        connections: Int,
        meter: DownloadMeter?,
        plain: Boolean = false,
    ) = coroutineScope {
        meter?.awaitRunning()
        RandomAccessFile(file, "rw").use { it.setLength(0) }
        // This first response is audio, even for small files and servers that ignore Range.
        val first = request.newBuilder().apply {
            if (plain) removeHeader("Range")
            else header("Range", if (connections == 1) "bytes=0-" else "bytes=0-${CHUNK_BYTES - 1}")
        }.build()
        val requested = System.nanoTime()
        client.newCall(first).useForDownload { response ->
            val received = System.nanoTime()
            if (response.code == 416 && !plain) throw RangeUnsupported()
            checkResponse(response)
            val range = if (response.code == 206) parseRange(response, 0) else null
            val total = range?.total ?: response.body.contentLength()
            val firstEnd = range?.end ?: (total - 1)
            val validator = response.header("ETag")?.takeUnless { it.startsWith("W/") }
                ?: response.header("Last-Modified")
            meter?.reset(total)
            // Pull bounded work on demand. A fast socket can help a slow one instead of
            // waiting for a fixed half of a large recording to finish.
            val next = AtomicLong(firstEnd + 1)
            val chunk = AtomicLong(CHUNK_BYTES)
            // A writer handles ranges sequentially. Reuse its buffer across
            // capped responses and retries, keeping parallel writers isolated.
            suspend fun drain(buffer: ByteArray) {
                while (true) {
                    val size = chunk.get()
                    val start = next.getAndAdd(size)
                    if (start >= total) return
                    val end = minOf(total - 1, start + size - 1)
                    copyRange(client, request, file, start, end, total, validator, meter, buffer)
                }
            }
            if (total > firstEnd + 1) repeat(connections - 1) {
                launch { if (next.get() < total) drain(ByteArray(BUFFER_BYTES)) }
            }
            val buffer = ByteArray(BUFFER_BYTES)
            var offset = 0L
            try {
                copyBody(response, file, 0, firstEnd.takeIf { total >= 0 }, coroutineContext, meter, buffer) { offset += it }
            } catch (e: IOException) {
                ensureActive()
                if (range == null || e is RangeUnsupported || offset > firstEnd) throw e
                // Resume a broken first range without discarding completed parallel writes.
            }
            if (offset <= firstEnd) copyRange(client, request, file, offset, firstEnd, total, validator, meter, buffer)
            if (next.get() < total) {
                chunk.set(chunkSize(total - next.get(), connections, received - requested, System.nanoTime() - received))
                drain(buffer)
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
        meter: DownloadMeter?,
        buffer: ByteArray,
    ) {
        var offset = start
        var retried = false
        val context = coroutineContext
        while (offset <= end) {
            context.ensureActive()
            meter?.awaitRunning()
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
                    copyBody(response, file, offset, range.end, context, meter, buffer) { offset += it }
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

    private suspend fun copyBody(
        response: Response,
        file: File,
        start: Long,
        end: Long?,
        context: kotlin.coroutines.CoroutineContext,
        meter: DownloadMeter?,
        buffer: ByteArray,
        onWrite: (Int) -> Unit,
    ) {
        val input = response.body.byteStream()
        var position = start
        RandomAccessFile(file, "rw").use { output ->
            output.seek(start)
            while (true) {
                context.ensureActive()
                meter?.awaitRunning()
                val count = input.read(buffer)
                if (count < 0) break
                if (end != null && count > end - position + 1) throw RangeUnsupported()
                output.write(buffer, 0, count)
                position += count
                meter?.bytes?.addAndGet(count.toLong())
                onWrite(count)
            }
        }
        if (position == start || (end != null && position != end + 1)) {
            throw IOException("Incomplete audio response")
        }
    }
}
