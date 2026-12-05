package com.unshoo.pixelmusic.data.service.player

import android.net.Uri
import android.os.SystemClock
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import timber.log.Timber
import java.io.IOException
import java.io.InterruptedIOException
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.TimeUnit
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

/**
 * Downloads one HTTP file over several parallel range connections and hands it to the player as
 * one continuous stream.
 *
 * Monochrome's track server (`tracks.monochrome.st`) is fast or slow per request, not per file:
 * one range request answers in under a second at ~700 kB/s while the next one on the same file
 * waits 5-12 s for headers, trickles at ~15 kB/s, or fails with 502. A lossless FLAC needs
 * ~115-180 kB/s. Waiting on whichever request happened to be issued is what made lossless
 * playback "keep loading".
 *
 * So requests are hedged: when the player is waiting on a range that is not arriving fast enough,
 * a second (and third) request for the missing bytes of that same range is started, and the bytes
 * of whichever connection is ahead are used. Opening the stream races two requests the same way.
 * The first range is small ([headChunkBytes]) so the decoder gets its first audio quickly; the
 * rest of the file is split into [chunkBytes] ranges, up to [parallelism] downloading at once and
 * at most [maxChunksAhead] ahead of the read position. The player can read a range while it is
 * still arriving.
 */
@UnstableApi
class ParallelRangeDataSource(
    private val client: OkHttpClient,
    private val chunkBytes: Int = DEFAULT_CHUNK_BYTES,
    private val parallelism: Int = DEFAULT_PARALLELISM,
    private val maxChunksAhead: Int = DEFAULT_MAX_CHUNKS_AHEAD,
    private val headChunkBytes: Int = DEFAULT_HEAD_CHUNK_BYTES,
) : BaseDataSource(/* isNetwork = */ true) {

    companion object {
        private const val TAG = "ParallelRange"
        const val DEFAULT_CHUNK_BYTES = 1024 * 1024

        /** First range: small, so it lands in about a second on a good connection. */
        const val DEFAULT_HEAD_CHUNK_BYTES = 256 * 1024
        const val DEFAULT_PARALLELISM = 5
        const val DEFAULT_MAX_CHUNKS_AHEAD = 12
        private const val MAX_ATTEMPTS_PER_CHUNK = 6
        private const val RETRY_BACKOFF_MS = 200L
        private const val READ_BUFFER_BYTES = 32 * 1024

        /** Requests raced when opening the stream; the first to answer is used. */
        private const val OPEN_RACE_REQUESTS = 2

        /** Connections that may fill the same range at once (the original plus hedges). */
        private const val MAX_WRITERS_PER_CHUNK = 3

        /** Hedge requests a single range may start in total. */
        private const val MAX_HEDGES_PER_CHUNK = 10

        /** Hedge when the range the player waits on got no byte for this long... */
        private const val HEDGE_NO_PROGRESS_NS = 1_500_000_000L

        /** ...or the player has been kept waiting this long while the range runs below [HEDGE_MIN_BYTES_PER_SEC]. */
        private const val HEDGE_BLOCKED_NS = 2_000_000_000L
        private const val HEDGE_MIN_BYTES_PER_SEC = 250_000L

        /** With all writer slots taken, a connection silent this long is dropped to free a slot. */
        private const val DEAD_ATTEMPT_NS = 6_000_000_000L

        /** URLs this source should handle: servers that throttle each connection. */
        fun handles(url: String): Boolean = url.contains("monochrome.st/track/", ignoreCase = true)

        private val CONTENT_RANGE = Regex("""bytes\s+(\d+)-(\d+)/(\d+|\*)""", RegexOption.IGNORE_CASE)
    }

    class Factory(
        private val client: OkHttpClient,
        private val chunkBytes: Int = DEFAULT_CHUNK_BYTES,
        private val parallelism: Int = DEFAULT_PARALLELISM,
        private val maxChunksAhead: Int = DEFAULT_MAX_CHUNKS_AHEAD,
        private val headChunkBytes: Int = DEFAULT_HEAD_CHUNK_BYTES,
    ) : DataSource.Factory {
        override fun createDataSource(): DataSource =
            ParallelRangeDataSource(client, chunkBytes, parallelism, maxChunksAhead, headChunkBytes)
    }

    /** One connection filling a chunk. */
    private class Attempt {
        @Volatile var call: Call? = null
        @Volatile var lastByteNs = System.nanoTime()
    }

    /** One byte range; filled by one or more writers while the reader may already be consuming it. */
    private class Chunk(val index: Long, val start: Long, val size: Int) {
        val data = ByteArray(size)
        val lock = ReentrantLock()
        val progress = lock.newCondition()
        val createdNs = System.nanoTime()

        /** Bytes [0, filled) are in [data]. Only grows; written under [lock]. */
        @Volatile var filled = 0
        @Volatile var error: IOException? = null
        @Volatile var lastError: IOException? = null
        @Volatile var lastProgressNs = System.nanoTime()
        val attempts = CopyOnWriteArrayList<Attempt>()

        // Guarded by [lock].
        var liveWriters = 0
        var hedges = 0
        var blockedNs = 0L
        var markNs = System.nanoTime()
        var markFilled = 0

        val complete: Boolean get() = filled >= size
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
    private var hedgeExecutor: ExecutorService? = null
    private val activeCalls = CopyOnWriteArrayList<Call>()
    private val chunks = HashMap<Long, Chunk>() // keyed by chunk index; guarded by `this`
    private var nextChunkToSchedule = 0L
    private var totalChunks = 0L
    @Volatile private var closed = false
    private var openedAtMs = 0L
    private var firstReadLogged = false

    /** Single-connection fallback when the server ignores ranges. */
    private var directResponse: Response? = null
    private var directRemaining = 0L

    override fun open(dataSpec: DataSpec): Long {
        this.dataSpec = dataSpec
        this.uri = dataSpec.uri
        closed = false
        firstReadLogged = false
        openedAtMs = SystemClock.elapsedRealtime()
        transferInitializing(dataSpec)

        requestHeaders = dataSpec.httpRequestHeaders
        rangeStart = dataSpec.position
        readPosition = rangeStart

        // The first range is requested here so the total length is known before open() returns:
        // the FLAC extractor needs it to seek. Several requests race; the first to answer wins.
        val firstEndInclusive = rangeStart + headChunkBytes - 1
        val race = OpenRace(firstEndInclusive)
        val (call, response) = race.awaitWinner()
        responseHeaders = response.headers.toMultimap()
        Timber.tag(TAG).d(
            "Opened at %d: HTTP %d after %d ms",
            rangeStart, response.code, SystemClock.elapsedRealtime() - openedAtMs,
        )

        when (response.code) {
            206 -> Unit
            200 -> {
                // No range support: stream the single response as-is.
                race.discardOthers()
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
                race.discardOthers()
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
            race.discardOthers()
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
            race.discardOthers()
            activeCalls -= call
            response.close()
            opened = true
            transferStarted(dataSpec)
            return 0L
        }

        val length = rangeEnd - rangeStart
        totalChunks = if (length <= headChunkBytes) 1L else 1L + (length - headChunkBytes + chunkBytes - 1) / chunkBytes
        nextChunkToSchedule = 0L
        executor = Executors.newFixedThreadPool(parallelism) { r ->
            Thread(r, "parallel-range").apply { isDaemon = true }
        }
        hedgeExecutor = Executors.newCachedThreadPool { r ->
            Thread(r, "parallel-range-hedge").apply { isDaemon = true }
        }

        // Chunk 0 continues on the winning response; a losing response that also answered
        // becomes a second writer for it instead of being thrown away.
        val first = newChunk(0L)
        first.liveWriters = 1
        synchronized(this) { chunks[0L] = first }
        nextChunkToSchedule = 1L
        val firstAttempt = Attempt().apply { this.call = call }
        startWriter(executor, first, firstAttempt, response, retries = true)
        race.adoptOthersInto(first)
        scheduleAhead()

        opened = true
        transferStarted(dataSpec)
        return rangeEnd - rangeStart
    }

    /** Races [OPEN_RACE_REQUESTS] requests for the first range. */
    private inner class OpenRace(private val endInclusive: Long) {
        private val calls = List(OPEN_RACE_REQUESTS) { client.newCall(buildRequest(rangeStart, endInclusive)) }
        private val results = LinkedBlockingQueue<Pair<Call, Any>>() // Response or IOException
        private val lock = Any()
        private var winner: Call? = null
        private var adoptInto: Chunk? = null
        private var discarding = false

        init {
            calls.forEach { c ->
                activeCalls += c
                c.enqueue(object : Callback {
                    override fun onFailure(call: Call, e: IOException) {
                        activeCalls -= call
                        results.put(call to e)
                    }

                    override fun onResponse(call: Call, response: Response) {
                        val handled = synchronized(lock) {
                            when {
                                winner == null -> false
                                discarding || closed || response.code != 206 -> {
                                    response.close(); activeCalls -= call; true
                                }
                                adoptInto != null -> {
                                    adopt(adoptInto!!, call, response); true
                                }
                                else -> false
                            }
                        }
                        if (!handled) results.put(call to response)
                    }
                })
            }
        }

        fun awaitWinner(): Pair<Call, Response> {
            var failures = 0
            var firstError: IOException? = null
            while (true) {
                val (call, result) = try {
                    results.take()
                } catch (e: InterruptedException) {
                    Thread.currentThread().interrupt()
                    calls.forEach { it.cancel() }
                    discardOthers()
                    throw InterruptedIOException()
                }
                when (result) {
                    is Response -> {
                        // An error answer (the server sends 502s) loses while another request is pending.
                        if (result.code != 200 && result.code != 206 && failures + 1 < calls.size) {
                            failures++
                            activeCalls -= call
                            result.close()
                            continue
                        }
                        synchronized(lock) { winner = call }
                        return call to result
                    }
                    is IOException -> {
                        failures++
                        if (firstError == null) firstError = result
                        if (failures >= calls.size) {
                            throw HttpDataSource.HttpDataSourceException.createForIOException(
                                firstError, dataSpec!!, HttpDataSource.HttpDataSourceException.TYPE_OPEN
                            )
                        }
                    }
                }
            }
        }

        /** Losing requests that answer (now or later) fill [chunk] alongside the winner. */
        fun adoptOthersInto(chunk: Chunk) {
            synchronized(lock) {
                adoptInto = chunk
                drain { call, response ->
                    if (response.code == 206 && !closed) adopt(chunk, call, response) else {
                        response.close(); activeCalls -= call
                    }
                }
            }
        }

        fun discardOthers() {
            synchronized(lock) {
                discarding = true
                drain { call, response -> response.close(); activeCalls -= call }
            }
            calls.filter { it !== winner }.forEach { it.cancel() }
        }

        private fun drain(onResponse: (Call, Response) -> Unit) {
            while (true) {
                val (call, result) = results.poll() ?: break
                if (result is Response) onResponse(call, result)
            }
        }

        private fun adopt(chunk: Chunk, call: Call, response: Response) {
            val ok = chunk.lock.withLock {
                if (chunk.complete || chunk.liveWriters >= MAX_WRITERS_PER_CHUNK) false
                else { chunk.liveWriters++; true }
            }
            if (!ok) {
                response.close(); activeCalls -= call; call.cancel(); return
            }
            startWriter(hedgeExecutor, chunk, Attempt().apply { this.call = call }, response, retries = false)
        }
    }

    private fun buildRequest(startInclusive: Long, endInclusive: Long): Request =
        Request.Builder()
            .url(dataSpec!!.uri.toString())
            .apply { requestHeaders.forEach { (k, v) -> header(k, v) } }
            .header("Range", "bytes=$startInclusive-$endInclusive")
            .header("Accept-Encoding", "identity")
            .build()

    private fun chunkOffset(index: Long): Long =
        if (index == 0L) 0L else headChunkBytes + (index - 1) * chunkBytes

    private fun chunkIndexFor(position: Long): Long {
        val relative = position - rangeStart
        return if (relative < headChunkBytes) 0L else 1L + (relative - headChunkBytes) / chunkBytes
    }

    private fun newChunk(index: Long): Chunk {
        val start = rangeStart + chunkOffset(index)
        val nominal = if (index == 0L) headChunkBytes else chunkBytes
        val size = minOf(nominal.toLong(), rangeEnd - start).toInt()
        return Chunk(index, start, size)
    }

    /** Keeps up to [maxChunksAhead] chunks in flight or buffered past the current read chunk. */
    private fun scheduleAhead() {
        val currentIndex = chunkIndexFor(readPosition)
        val toStart = mutableListOf<Chunk>()
        synchronized(this) {
            while (nextChunkToSchedule < totalChunks && nextChunkToSchedule <= currentIndex + maxChunksAhead) {
                val chunk = newChunk(nextChunkToSchedule)
                chunk.liveWriters = 1
                chunks[nextChunkToSchedule] = chunk
                toStart += chunk
                nextChunkToSchedule++
            }
        }
        toStart.forEach { chunk -> startWriter(executor, chunk, Attempt(), null, retries = true) }
    }

    private fun startWriter(pool: ExecutorService?, chunk: Chunk, attempt: Attempt, response: Response?, retries: Boolean) {
        chunk.attempts += attempt
        try {
            (pool ?: throw RejectedExecutionException()).execute { fillChunk(chunk, attempt, response, retries) }
        } catch (_: RejectedExecutionException) {
            // Closed meanwhile.
            response?.close()
            writerExited(chunk, attempt)
        }
    }

    /**
     * Runs [downloadChunk] on a worker thread. Nothing may escape it: an uncaught exception on a
     * pool thread kills the whole app (OkHttp throws a bare InterruptedException when close()
     * interrupts a connect in progress).
     */
    private fun fillChunk(chunk: Chunk, attempt: Attempt, firstResponse: Response?, retries: Boolean) {
        try {
            downloadChunk(chunk, attempt, firstResponse, retries)
        } catch (t: Throwable) {
            if (!closed && !chunk.complete) {
                Timber.tag(TAG).w(t, "Range worker failed at %d", chunk.start + chunk.filled)
                chunk.lastError = t as? IOException ?: IOException(t)
            }
        } finally {
            writerExited(chunk, attempt)
        }
    }

    private fun writerExited(chunk: Chunk, attempt: Attempt) {
        chunk.attempts -= attempt
        chunk.lock.withLock {
            chunk.liveWriters--
            if (chunk.liveWriters <= 0 && !chunk.complete && !closed && chunk.error == null) {
                chunk.error = chunk.lastError ?: IOException("Range download stopped")
            }
            chunk.progress.signalAll()
        }
    }

    /**
     * Downloads the missing bytes of [chunk], resuming from the bytes already received when a
     * connection drops. Several writers may fill one chunk; each keeps its own position and only
     * bytes past [Chunk.filled] are copied in, so whichever connection is ahead wins.
     */
    private fun downloadChunk(chunk: Chunk, attempt: Attempt, firstResponse: Response?, retries: Boolean) {
        var response = firstResponse
        var failures = 0
        val buffer = ByteArray(READ_BUFFER_BYTES)
        while (!closed && !chunk.complete) {
            var position: Int
            try {
                if (response == null) {
                    position = chunk.filled
                    val newCall = client.newCall(buildRequest(chunk.start + position, chunk.start + chunk.size - 1))
                    attempt.call = newCall
                    attempt.lastByteNs = System.nanoTime()
                    activeCalls += newCall
                    if (closed) newCall.cancel()
                    response = newCall.execute()
                    attempt.lastByteNs = System.nanoTime()
                    if (response.code != 206) {
                        throw IOException("Unexpected HTTP ${response.code} for range")
                    }
                } else {
                    // A response opened elsewhere always starts at the chunk's first byte.
                    position = 0
                }
                val input = response.body.byteStream()
                while (!closed && position < chunk.size && !chunk.complete) {
                    val n = input.read(buffer, 0, minOf(buffer.size, chunk.size - position))
                    if (n < 0) break
                    val now = System.nanoTime()
                    attempt.lastByteNs = now
                    val end = position + n
                    chunk.lock.withLock {
                        val from = chunk.filled
                        if (end > from && position <= from) {
                            System.arraycopy(buffer, from - position, chunk.data, from, end - from)
                            chunk.filled = end
                            chunk.lastProgressNs = now
                            chunk.progress.signalAll()
                        }
                    }
                    position = end
                }
                if (chunk.complete) {
                    // Whoever finished the chunk frees the other connections still on it.
                    chunk.attempts.forEach { other -> if (other !== attempt) other.call?.cancel() }
                    break
                }
                if (!closed) throw IOException("Connection closed early")
            } catch (e: InterruptedException) {
                // close() interrupts workers; nothing more to download.
                Thread.currentThread().interrupt()
                break
            } catch (e: IOException) {
                if (closed || chunk.complete || Thread.currentThread().isInterrupted) break
                chunk.lastError = e
                failures++
                Timber.tag(TAG).d("Range %d-%d dropped at %d (attempt %d%s): %s",
                    chunk.start, chunk.start + chunk.size - 1, chunk.filled, failures,
                    if (retries) "" else ", hedge", e.message)
                if (!retries || failures >= MAX_ATTEMPTS_PER_CHUNK) break
                try {
                    Thread.sleep(RETRY_BACKOFF_MS * failures)
                } catch (_: InterruptedException) {
                    break
                }
            } finally {
                response?.close()
                response = null
                attempt.call?.let { activeCalls -= it }
                attempt.call = null
            }
        }
    }

    /**
     * Called by the reader, holding [Chunk.lock], while it waits on [chunk]. Starts another
     * connection for the chunk's missing bytes when the existing ones are too slow.
     */
    private fun maybeHedge(chunk: Chunk, blockedNowNs: Long) {
        if (closed || chunk.complete || chunk.error != null) return
        val now = System.nanoTime()
        val silentNs = now - chunk.lastProgressNs
        val windowNs = (now - chunk.markNs).coerceAtLeast(1L)
        val bytesPerSec = (chunk.filled - chunk.markFilled) * 1_000_000_000L / windowNs
        val slow = silentNs > HEDGE_NO_PROGRESS_NS ||
            (blockedNowNs > HEDGE_BLOCKED_NS && bytesPerSec < HEDGE_MIN_BYTES_PER_SEC)
        if (!slow) return

        // Whatever happens below, measure the next window from here.
        chunk.markNs = now
        chunk.markFilled = chunk.filled
        chunk.blockedNs = 0L

        if (chunk.liveWriters >= MAX_WRITERS_PER_CHUNK || chunk.hedges >= MAX_HEDGES_PER_CHUNK) {
            // No slot for another connection: drop the one that has been silent longest.
            val victim = chunk.attempts.filter { it.call != null }.minByOrNull { it.lastByteNs }
            if (victim != null && now - victim.lastByteNs > DEAD_ATTEMPT_NS) {
                Timber.tag(TAG).d("Dropping silent connection on range at %d", chunk.start + chunk.filled)
                victim.lastByteNs = now
                victim.call?.cancel()
            }
            return
        }
        chunk.hedges++
        chunk.liveWriters++
        Timber.tag(TAG).d(
            "Hedging range %d-%d at %d (hedge %d, %d kB/s, silent %d ms)",
            chunk.start, chunk.start + chunk.size - 1, chunk.filled, chunk.hedges,
            bytesPerSec / 1000, silentNs / 1_000_000,
        )
        startWriter(hedgeExecutor, chunk, Attempt(), null, retries = false)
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
        val index = chunkIndexFor(readPosition)
        val chunk = synchronized(this) { chunks[index] } ?: run {
            scheduleAhead()
            synchronized(this) { chunks[index] }
        } ?: throw HttpDataSource.HttpDataSourceException(
            "Missing range chunk", dataSpec!!,
            PlaybackException.ERROR_CODE_IO_UNSPECIFIED, HttpDataSource.HttpDataSourceException.TYPE_READ
        )

        val offsetInChunk = (readPosition - chunk.start).toInt()
        chunk.lock.withLock {
            var waitStartNs = System.nanoTime()
            while (chunk.filled <= offsetInChunk && chunk.error == null && !closed) {
                try {
                    chunk.progress.await(250, TimeUnit.MILLISECONDS)
                } catch (e: InterruptedException) {
                    Thread.currentThread().interrupt()
                    throw InterruptedIOException()
                }
                val now = System.nanoTime()
                chunk.blockedNs += now - waitStartNs
                waitStartNs = now
                maybeHedge(chunk, chunk.blockedNs)
            }
            chunk.blockedNs += System.nanoTime() - waitStartNs
        }
        if (chunk.filled <= offsetInChunk) {
            val cause = chunk.error ?: IOException("Range download stopped")
            throw HttpDataSource.HttpDataSourceException.createForIOException(
                cause, dataSpec!!, HttpDataSource.HttpDataSourceException.TYPE_READ
            )
        }
        if (!firstReadLogged) {
            firstReadLogged = true
            Timber.tag(TAG).d("First bytes at %d after %d ms", readPosition, SystemClock.elapsedRealtime() - openedAtMs)
        }

        val available = chunk.filled - offsetInChunk
        val n = minOf(length, available)
        System.arraycopy(chunk.data, offsetInChunk, buffer, offset, n)
        readPosition += n
        bytesTransferred(n)

        if (offsetInChunk + n >= chunk.size) {
            if (chunk.index <= 1L) {
                Timber.tag(TAG).d(
                    "Range %d-%d read in %d ms (%d hedges)",
                    chunk.start, chunk.start + chunk.size - 1,
                    (System.nanoTime() - chunk.createdNs) / 1_000_000, chunk.hedges,
                )
            }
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
        hedgeExecutor?.shutdownNow()
        hedgeExecutor = null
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
