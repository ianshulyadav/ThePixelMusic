package com.unshoo.pixelmusic.data.service.player

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import timber.log.Timber
import java.io.IOException
import java.io.InterruptedIOException
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

/**
 * Downloads one HTTP file over several parallel range connections and hands it to the player as
 * one continuous stream.
 *
 * Monochrome's track server (`tracks.monochrome.st`) throttles each connection: a single stream
 * swings between ~20 kB/s and ~350 kB/s and sometimes drops mid-file, while a lossless FLAC needs
 * ~115 kB/s. Played over one connection the song loads, runs dry, stalls, and repeats. Four ranged
 * connections together reach ~1 MB/s steadily, and a dropped connection resumes from the byte it
 * reached instead of failing the stream.
 *
 * The file is split into [chunkBytes] ranges; up to [parallelism] download at once, at most
 * [maxChunksAhead] ahead of the read position. The player can read a chunk while it is still
 * arriving, so playback starts as soon as the first bytes land.
 */
@UnstableApi
class ParallelRangeDataSource(
    private val client: OkHttpClient,
    private val chunkBytes: Int = DEFAULT_CHUNK_BYTES,
    private val parallelism: Int = DEFAULT_PARALLELISM,
    private val maxChunksAhead: Int = DEFAULT_MAX_CHUNKS_AHEAD,
) : BaseDataSource(/* isNetwork = */ true) {

    companion object {
        private const val TAG = "ParallelRange"
        // Each request waits 3-7 s for its first byte on a busy server, so pieces must be big
        // enough for that wait to be a small part of their download time.
        const val DEFAULT_CHUNK_BYTES = 1024 * 1024
        const val DEFAULT_PARALLELISM = 5
        const val DEFAULT_MAX_CHUNKS_AHEAD = 12
        private const val MAX_ATTEMPTS_PER_CHUNK = 6
        private const val RETRY_BACKOFF_MS = 200L

        /**
         * A piece the player is waiting on is restarted when its response sent headers and then
         * no data for this long: the server sometimes hangs a response forever.
         */
        private const val BODY_STALL_RESTART_NS = 5_000_000_000L

        /**
         * ...or when no headers arrived for this long. The server takes 3-7 s to answer when busy,
         * so this must be well above that or requests are cancelled just before they answer.
         */
        private const val HEADER_STALL_RESTART_NS = 15_000_000_000L

        /** URLs this source should handle: servers that throttle each connection. */
        fun handles(url: String): Boolean = url.contains("monochrome.st/track/", ignoreCase = true)

        private val CONTENT_RANGE = Regex("""bytes\s+(\d+)-(\d+)/(\d+|\*)""", RegexOption.IGNORE_CASE)
    }

    class Factory(
        private val client: OkHttpClient,
        private val chunkBytes: Int = DEFAULT_CHUNK_BYTES,
        private val parallelism: Int = DEFAULT_PARALLELISM,
        private val maxChunksAhead: Int = DEFAULT_MAX_CHUNKS_AHEAD,
    ) : DataSource.Factory {
        override fun createDataSource(): DataSource =
            ParallelRangeDataSource(client, chunkBytes, parallelism, maxChunksAhead)
    }

    /** One byte range; filled by a worker while the reader may already be consuming it. */
    private class Chunk(val start: Long, val size: Int) {
        val data = ByteArray(size)
        val lock = ReentrantLock()
        val progress = lock.newCondition()
        @Volatile var filled = 0
        @Volatile var error: IOException? = null
        @Volatile var done = false
        @Volatile var call: Call? = null
        @Volatile var lastProgressNs = System.nanoTime()
        @Volatile var headersReceived = false
    }

    private var dataSpec: DataSpec? = null
    private var uri: Uri? = null
    private var responseHeaders: Map<String, List<String>> = emptyMap()
    private var opened = false

    private var requestHeaders: Map<String, String> = emptyMap()
    private var rangeStart = 0L
    private var rangeEnd = 0L // exclusive
    private var readPosition = 0L

    private var executor: ExecutorService? = null
    private val activeCalls = CopyOnWriteArrayList<Call>()
    private val chunks = HashMap<Long, Chunk>() // keyed by chunk index; guarded by `this`
    private var nextChunkToSchedule = 0L
    private var totalChunks = 0L
    @Volatile private var closed = false

    /** Single-connection fallback when the server ignores ranges. */
    private var directResponse: Response? = null
    private var directRemaining = 0L

    override fun open(dataSpec: DataSpec): Long {
        this.dataSpec = dataSpec
        this.uri = dataSpec.uri
        closed = false
        transferInitializing(dataSpec)

        requestHeaders = dataSpec.httpRequestHeaders
        rangeStart = dataSpec.position
        readPosition = rangeStart

        // The first range is requested here so the total length is known before open() returns:
        // the FLAC extractor needs it to seek.
        val firstEndInclusive = rangeStart + chunkBytes - 1
        val call = client.newCall(buildRequest(rangeStart, firstEndInclusive))
        activeCalls += call
        val response = try {
            call.execute()
        } catch (e: IOException) {
            activeCalls -= call
            throw HttpDataSource.HttpDataSourceException.createForIOException(
                e, dataSpec, HttpDataSource.HttpDataSourceException.TYPE_OPEN
            )
        }
        responseHeaders = response.headers.toMultimap()

        when (response.code) {
            206 -> Unit
            200 -> {
                // No range support: stream the single response as-is.
                activeCalls -= call
                val length = response.body.contentLength()
                if (rangeStart > 0L) {
                    response.close()
                    throw HttpDataSource.InvalidResponseCodeException(
                        416, response.message, null, responseHeaders, dataSpec, ByteArray(0)
                    )
                }
                directResponse = response
                directRemaining = when {
                    dataSpec.length != C.LENGTH_UNSET.toLong() -> dataSpec.length
                    length >= 0 -> length
                    else -> C.LENGTH_UNSET.toLong()
                }
                opened = true
                transferStarted(dataSpec)
                return directRemaining
            }
            else -> {
                activeCalls -= call
                val code = response.code
                val message = response.message
                response.close()
                throw HttpDataSource.InvalidResponseCodeException(
                    code, message, null, responseHeaders, dataSpec, ByteArray(0)
                )
            }
        }

        val total = response.header("Content-Range")
            ?.let { CONTENT_RANGE.find(it) }
            ?.groupValues?.get(3)
            ?.toLongOrNull()
        val fileEnd = total ?: (rangeStart + response.body.contentLength()).takeIf { response.body.contentLength() >= 0 }
        if (fileEnd == null) {
            activeCalls -= call
            response.close()
            throw HttpDataSource.HttpDataSourceException(
                "Unknown content length", dataSpec,
                PlaybackException.ERROR_CODE_IO_UNSPECIFIED, HttpDataSource.HttpDataSourceException.TYPE_OPEN
            )
        }
        rangeEnd = if (dataSpec.length != C.LENGTH_UNSET.toLong()) {
            minOf(fileEnd, rangeStart + dataSpec.length)
        } else {
            fileEnd
        }
        if (rangeEnd <= rangeStart) {
            activeCalls -= call
            response.close()
            opened = true
            transferStarted(dataSpec)
            return 0L
        }

        totalChunks = (rangeEnd - rangeStart + chunkBytes - 1) / chunkBytes
        nextChunkToSchedule = 0L
        executor = Executors.newFixedThreadPool(parallelism) { r ->
            Thread(r, "parallel-range").apply { isDaemon = true }
        }

        // Chunk 0 continues on the response already open.
        val first = newChunk(0L)
        synchronized(this) { chunks[0L] = first }
        nextChunkToSchedule = 1L
        first.call = call
        first.headersReceived = true
        executor?.execute { fillChunk(first, call, response) }
        scheduleAhead()

        opened = true
        transferStarted(dataSpec)
        return rangeEnd - rangeStart
    }

    private fun buildRequest(startInclusive: Long, endInclusive: Long): Request =
        Request.Builder()
            .url(dataSpec!!.uri.toString())
            .apply { requestHeaders.forEach { (k, v) -> header(k, v) } }
            .header("Range", "bytes=$startInclusive-$endInclusive")
            .header("Accept-Encoding", "identity")
            .build()

    private fun newChunk(index: Long): Chunk {
        val start = rangeStart + index * chunkBytes
        val size = minOf(chunkBytes.toLong(), rangeEnd - start).toInt()
        return Chunk(start, size)
    }

    /** Keeps up to [maxChunksAhead] chunks in flight or buffered past the current read chunk. */
    private fun scheduleAhead() {
        val currentIndex = (readPosition - rangeStart) / chunkBytes
        val toStart = mutableListOf<Chunk>()
        synchronized(this) {
            while (nextChunkToSchedule < totalChunks && nextChunkToSchedule <= currentIndex + maxChunksAhead) {
                val chunk = newChunk(nextChunkToSchedule)
                chunks[nextChunkToSchedule] = chunk
                toStart += chunk
                nextChunkToSchedule++
            }
        }
        toStart.forEach { chunk ->
            try {
                executor?.execute { fillChunk(chunk, null, null) }
            } catch (_: java.util.concurrent.RejectedExecutionException) {
                // Closed meanwhile.
            }
        }
    }

    /**
     * Runs [downloadChunk] on a worker thread. Nothing may escape it: an uncaught exception on a
     * pool thread kills the whole app (OkHttp throws a bare InterruptedException when close()
     * interrupts a connect in progress).
     */
    private fun fillChunk(chunk: Chunk, firstCall: Call?, firstResponse: Response?) {
        try {
            downloadChunk(chunk, firstCall, firstResponse)
        } catch (t: Throwable) {
            if (!closed) {
                Timber.tag(TAG).w(t, "Range worker failed at %d", chunk.start + chunk.filled)
                chunk.lock.withLock {
                    chunk.error = t as? IOException ?: IOException(t)
                    chunk.progress.signalAll()
                }
            }
        } finally {
            chunk.lock.withLock {
                chunk.done = true
                chunk.progress.signalAll()
            }
        }
    }

    /** Downloads [chunk], resuming from the bytes already received when a connection drops. */
    private fun downloadChunk(chunk: Chunk, firstCall: Call?, firstResponse: Response?) {
        var call = firstCall
        var response = firstResponse
        var attempt = 0
        while (!closed && chunk.filled < chunk.size) {
            try {
                if (response == null) {
                    val newCall = client.newCall(
                        buildRequest(chunk.start + chunk.filled, chunk.start + chunk.size - 1)
                    )
                    call = newCall
                    chunk.call = newCall
                    chunk.headersReceived = false
                    chunk.lastProgressNs = System.nanoTime()
                    activeCalls += newCall
                    response = newCall.execute()
                    chunk.headersReceived = true
                    chunk.lastProgressNs = System.nanoTime()
                    if (response.code != 206) {
                        throw IOException("Unexpected HTTP ${response.code} for range")
                    }
                }
                val input = response.body.byteStream()
                while (!closed && chunk.filled < chunk.size) {
                    val n = input.read(chunk.data, chunk.filled, chunk.size - chunk.filled)
                    if (n < 0) break
                    chunk.lock.withLock {
                        chunk.filled += n
                        chunk.lastProgressNs = System.nanoTime()
                        chunk.progress.signalAll()
                    }
                }
                if (chunk.filled < chunk.size && !closed) throw IOException("Connection closed early")
            } catch (e: InterruptedException) {
                // close() interrupts workers; nothing more to download.
                Thread.currentThread().interrupt()
                break
            } catch (e: IOException) {
                if (closed || Thread.currentThread().isInterrupted) break
                attempt++
                Timber.tag(TAG).d("Range %d-%d dropped at %d (attempt %d): %s",
                    chunk.start, chunk.start + chunk.size - 1, chunk.filled, attempt, e.message)
                if (attempt >= MAX_ATTEMPTS_PER_CHUNK) {
                    chunk.lock.withLock {
                        chunk.error = e
                        chunk.progress.signalAll()
                    }
                    break
                }
                try {
                    Thread.sleep(RETRY_BACKOFF_MS * attempt)
                } catch (_: InterruptedException) {
                    break
                }
            } finally {
                response?.close()
                response = null
                call?.let { activeCalls -= it }
                call = null
                chunk.call = null
            }
        }
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        directResponse?.let { response ->
            if (directRemaining == 0L) return C.RESULT_END_OF_INPUT
            val toRead = if (directRemaining == C.LENGTH_UNSET.toLong()) length else minOf(length.toLong(), directRemaining).toInt()
            val n = try {
                response.body.byteStream().read(buffer, offset, toRead)
            } catch (e: IOException) {
                throw HttpDataSource.HttpDataSourceException.createForIOException(
                    e, dataSpec!!, HttpDataSource.HttpDataSourceException.TYPE_READ
                )
            }
            if (n < 0) return C.RESULT_END_OF_INPUT
            if (directRemaining != C.LENGTH_UNSET.toLong()) directRemaining -= n
            bytesTransferred(n)
            return n
        }

        if (readPosition >= rangeEnd) return C.RESULT_END_OF_INPUT
        val index = (readPosition - rangeStart) / chunkBytes
        val chunk = synchronized(this) { chunks[index] } ?: run {
            scheduleAhead()
            synchronized(this) { chunks[index] }
        } ?: throw HttpDataSource.HttpDataSourceException(
            "Missing range chunk", dataSpec!!,
            PlaybackException.ERROR_CODE_IO_UNSPECIFIED, HttpDataSource.HttpDataSourceException.TYPE_READ
        )

        val offsetInChunk = (readPosition - chunk.start).toInt()
        chunk.lock.withLock {
            while (chunk.filled <= offsetInChunk && chunk.error == null && !chunk.done && !closed) {
                try {
                    chunk.progress.await(250, TimeUnit.MILLISECONDS)
                } catch (e: InterruptedException) {
                    Thread.currentThread().interrupt()
                    throw InterruptedIOException()
                }
                val stallLimit = if (chunk.headersReceived) BODY_STALL_RESTART_NS else HEADER_STALL_RESTART_NS
                if (System.nanoTime() - chunk.lastProgressNs > stallLimit) {
                    chunk.call?.let { stalled ->
                        Timber.tag(TAG).d("Restarting stalled range at %d", chunk.start + chunk.filled)
                        chunk.lastProgressNs = System.nanoTime()
                        stalled.cancel()
                    }
                }
            }
        }
        if (chunk.filled <= offsetInChunk) {
            val cause = chunk.error ?: IOException("Range download stopped")
            throw HttpDataSource.HttpDataSourceException.createForIOException(
                cause, dataSpec!!, HttpDataSource.HttpDataSourceException.TYPE_READ
            )
        }

        val available = chunk.filled - offsetInChunk
        val n = minOf(length, available)
        System.arraycopy(chunk.data, offsetInChunk, buffer, offset, n)
        readPosition += n
        bytesTransferred(n)

        if (offsetInChunk + n >= chunk.size) {
            synchronized(this) { chunks.remove(index) }
            scheduleAhead()
        }
        return n
    }

    override fun getUri(): Uri? = uri

    override fun getResponseHeaders(): Map<String, List<String>> = responseHeaders

    override fun close() {
        closed = true
        activeCalls.forEach { runCatching { it.cancel() } }
        activeCalls.clear()
        executor?.shutdownNow()
        executor = null
        synchronized(this) {
            chunks.values.forEach { chunk -> chunk.lock.withLock { chunk.progress.signalAll() } }
            chunks.clear()
        }
        directResponse?.close()
        directResponse = null
        uri = null
        if (opened) {
            opened = false
            transferEnded()
        }
    }
}
