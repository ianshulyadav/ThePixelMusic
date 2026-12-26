package com.unshoo.pixelmusic.data.remote.youtube

import android.content.Context
import com.unshoo.pixelmusic.data.addons.ManifestSegmentAssembler
import com.unshoo.pixelmusic.data.lossless.cache.LosslessFileCache
import io.mockk.every
import io.mockk.mockk
import com.unshoo.pixelmusic.data.model.youtube.Song
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.io.IOException
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class AudioDownloadTest {
    @TempDir lateinit var dir: File
    private val request = Request.Builder().url("https://example.test/song").header("X-Test", "value").build()
    private val file get() = File(dir, "audio.tmp")
    private val firstSize = 2 * 1024 * 1024
    private val ranges = CopyOnWriteArrayList<String?>()

    private fun client(reply: (Request) -> Response): OkHttpClient =
        OkHttpClient.Builder().addInterceptor {
            val req = it.request()
            ranges.add(req.header("Range"))
            reply(req)
        }.build()

    private fun Request.respond(
        bytes: ByteArray,
        range: String? = null,
        type: String = "audio/mp4",
    ) = Response.Builder().request(this).protocol(Protocol.HTTP_1_1)
        .code(if (range == null) 200 else 206).message("OK")
        .apply { if (range != null) header("Content-Range", "bytes $range") }
        .body(bytes.toResponseBody(type.toMediaType())).build()

    @Test fun smallFileUsesOneUsefulRequest() = runBlocking {
        val audio = ByteArray(4096) { it.toByte() }
        val http = client { it.respond(audio, "0-4095/4096") }
        AudioDownloadTransfer.download(http, request, file, 4)
        assertEquals(listOf("bytes=0-${firstSize - 1}"), ranges)
        assertArrayEquals(audio, file.readBytes())
    }

    @Test fun singleConnectionAndServerIgnoringRangesNeedNoProbe() = runBlocking {
        for (connections in listOf(1, 4)) {
            ranges.clear()
            file.writeBytes(ByteArray(50))
            val audio = byteArrayOf(5, 4, 3, 2, 1)
            AudioDownloadTransfer.download(client { it.respond(audio) }, request, file, connections)
            assertEquals(1, ranges.size)
            assertArrayEquals(audio, file.readBytes())
        }
    }

    @Test fun interruptedRangeOnlyRequestsMissingBytesAndKeepsHeaders() = runBlocking {
        val audio = ByteArray(7 * 1024 * 1024 + 17) { (it % 237).toByte() }
        val http = client { req ->
            assertEquals("value", req.header("X-Test"))
            val (start, end) = req.header("Range")!!.removePrefix("bytes=").split("-").map(String::toInt)
            val actualEnd = if (start == firstSize) start + 1000 else end
            req.respond(audio.copyOfRange(start, actualEnd + 1), "$start-$end/${audio.size}")
        }
        val meter = PlaylistTransfers(1).start("a", "A", 1)
        AudioDownloadTransfer.download(http, request, file, 3, meter)
        assertEquals(audio.size.toLong(), meter.bytes.get())
        assertEquals(audio.size.toLong(), meter.total)
        assertTrue(ranges.any { it?.startsWith("bytes=${firstSize + 1001}-") == true })
        assertArrayEquals(audio, file.readBytes())
    }

    @Test fun cappedSingleConnectionContinuesFromServerEnd() = runBlocking {
        val http = client { req ->
            if (req.header("Range") == "bytes=0-") req.respond(byteArrayOf(1, 2), "0-1/4")
            else req.respond(byteArrayOf(3, 4), "2-3/4")
        }
        AudioDownloadTransfer.download(http, request, file, 1)
        assertEquals(listOf("bytes=0-", "bytes=2-3"), ranges)
        assertArrayEquals(byteArrayOf(1, 2, 3, 4), file.readBytes())
    }

    @Test fun cappedParallelResponsesPreserveEveryByteAndCountItOnce() = runBlocking {
        val audio = ByteArray(firstSize * 3 + 43) { (it % 239).toByte() }
        val http = client { req ->
            val (start, requestedEnd) = req.header("Range")!!.removePrefix("bytes=").split("-").map(String::toInt)
            val end = minOf(start + 137_123, requestedEnd, audio.lastIndex)
            req.respond(audio.copyOfRange(start, end + 1), "$start-$end/${audio.size}")
        }
        val meter = PlaylistTransfers(1).start("a", "A", 1)
        AudioDownloadTransfer.download(http, request, file, 3, meter)
        assertTrue(ranges.size > 30)
        assertEquals(audio.size.toLong(), meter.bytes.get())
        assertArrayEquals(audio, file.readBytes())
    }

    @Test fun incorrectRangeIsNeverSplicedIntoFile() = runBlocking {
        val http = client { req ->
            if (req.header("Range") == null) req.respond(byteArrayOf(9, 8, 7))
            else req.respond(byteArrayOf(1, 2), "0-1/4")
        }
        val meter = PlaylistTransfers(1).start("a", "A", 1)
        AudioDownloadTransfer.download(http, request, file, 2, meter)
        assertEquals(3L, meter.bytes.get())
        assertEquals(listOf("bytes=0-${firstSize - 1}", "bytes=2-3", null), ranges)
        assertArrayEquals(byteArrayOf(9, 8, 7), file.readBytes())
    }

    @Test fun truncatedAndNonAudioResponsesFail() {
        for (http in listOf(
            client { it.respond(byteArrayOf(1), "0-2/3") },
            client { it.respond("challenge".toByteArray(), type = "text/html") },
            client { it.respond(byteArrayOf()) },
        )) {
            assertThrows(IOException::class.java) {
                runBlocking { AudioDownloadTransfer.download(http, request, file, 1) }
            }
        }
    }

    @Test fun cancellationAbortsTheNetworkCall() = runBlocking {
        val started = CompletableDeferred<Unit>()
        val aborted = CountDownLatch(1)
        val http = OkHttpClient.Builder().addInterceptor {
            started.complete(Unit)
            val limit = System.nanoTime() + TimeUnit.SECONDS.toNanos(4)
            while (!it.call().isCanceled() && System.nanoTime() < limit) Thread.sleep(5)
            if (it.call().isCanceled()) aborted.countDown()
            throw IOException("closed")
        }.build()
        val job = async { AudioDownloadTransfer.download(http, request, file, 1) }
        withTimeout(5000L) { started.await() }
        job.cancelAndJoin()
        assertEquals(0L, aborted.count)
    }

    @Test fun manifestFetchesOverlapButOutputIsOrdered() = runBlocking {
        val simultaneous = CountDownLatch(2)
        val active = AtomicInteger()
        val peak = AtomicInteger()
        fun box(value: Int) = byteArrayOf(0, 0, 0, 9) + "mdat".toByteArray() + value.toByte()
        val manifest = "#EXTM3U\n#EXT-X-MAP:URI=\"init\"\none\ntwo\nthree"
        val http = client { req ->
            val count = active.incrementAndGet()
            peak.updateAndGet { maxOf(it, count) }
            try {
                val data = when (req.url.encodedPath) {
                    "/playlist.m3u8" -> manifest.toByteArray()
                    "/init" -> byteArrayOf(0)
                    "/one" -> {
                        simultaneous.countDown()
                        assertTrue(simultaneous.await(3, TimeUnit.SECONDS))
                        box(1)
                    }
                    "/two" -> {
                        simultaneous.countDown()
                        assertTrue(simultaneous.await(3, TimeUnit.SECONDS))
                        box(2)
                    }
                    "/three" -> box(3)
                    else -> error("Unexpected request")
                }
                req.respond(data)
            } finally {
                active.decrementAndGet()
            }
        }
        ManifestSegmentAssembler.downloadToFile(
            http, dir, "https://example.test/playlist.m3u8", emptyMap(), "m4a", file, connections = 2,
        )
        assertEquals(2, peak.get())
        assertArrayEquals(byteArrayOf(0) + box(1) + box(2) + box(3), file.readBytes())
    }

    @Test fun playlistStartsFirstTrackBeforeSlowChecksAndCountsDuplicates() = runBlocking {
        val songs = listOf("a", "b", "b", "c", "d").map { Song(youtubeId = it) }
        val started = CompletableDeferred<Unit>()
        val seen = mutableListOf<String>()
        val progress = mutableListOf<Int>()
        val complete = withTimeout(5000L) {
            downloadPlaylistTracks(songs, 2, { progress.add(it) }) {
                seen += it.youtubeId
                if (it.youtubeId == "a") started.await()
                if (it.youtubeId == "b") started.complete(Unit)
                it.youtubeId != "c"
            }
        }
        assertFalse(complete)
        assertEquals(listOf("a", "b", "c", "d"), seen.sorted())
        assertEquals(progress.sorted(), progress)
        assertEquals(5, progress.last())
    }

    @Test fun largeTwoConnectionDownloadDoesNotLeaveOneSocketWithTheEntireTail() = runBlocking {
        val size = 10 * 1024 * 1024 + 1
        val audio = ByteArray(size) { (it % 237).toByte() }
        val http = client { req ->
            val (start, end) = req.header("Range")!!.removePrefix("bytes=").split("-").map(String::toInt)
            req.respond(audio.copyOfRange(start, end + 1), "$start-$end/$size")
        }
        AudioDownloadTransfer.download(http, request, file, 2)
        assertTrue(ranges.size >= 3)
        assertTrue(ranges.all {
            val (start, end) = it!!.removePrefix("bytes=").split("-").map(String::toInt)
            end - start + 1 <= (size - firstSize + 1) / 2
        })
        assertArrayEquals(audio, file.readBytes())
    }

    @Test fun adaptiveRangeSizeBalancesRequestCostAgainstSlowWriters() {
        val mib = 1024L * 1024
        assertEquals(2 * mib, AudioDownloadTransfer.chunkSize(16 * mib, 2, 10, 100))
        assertEquals(8 * mib, AudioDownloadTransfer.chunkSize(16 * mib, 2, 50, 40))
        assertEquals(4 * mib, AudioDownloadTransfer.chunkSize(16 * mib, 4, 50, 40))
        assertEquals(12 * mib, AudioDownloadTransfer.chunkSize(128 * mib, 2, 50, 40))
    }

    @Test fun pauseOnlyStopsTheSelectedPlaylistAndCanBeCancelled() = runBlocking {
        val batch = PlaylistTransfers(2)
        val first = batch.start("a", "First", 1)
        val second = batch.start("b", "Second", 2)
        batch.setPaused(true)
        val blocked = async(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) { first.awaitRunning() }
        val cancelled = async(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) { second.awaitRunning() }
        assertFalse(blocked.isCompleted)
        assertTrue(batch.snapshot()!!.paused)
        withTimeout(1000) {
            PlaylistTransfers(1).start("a", "First", 1).awaitRunning()
            cancelled.cancelAndJoin()
            batch.setPaused(false)
            blocked.await()
        }
        assertTrue(cancelled.isCancelled)
    }

    @Test fun pausedRangeWritersYieldOneSlotAndReacquireItOnce() = runBlocking {
        val slots = kotlinx.coroutines.sync.Semaphore(1)
        val batch = PlaylistTransfers(1)
        val meter = batch.start("a", "A", 1)
        withTimeout(3000) {
            slots.withDownloadSlot(meter) {
                batch.setPaused(true)
                kotlinx.coroutines.coroutineScope {
                    val readers = List(3) {
                        async(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) { meter.awaitRunning() }
                    }
                    assertEquals(1, slots.availablePermits)
                    slots.withDownloadSlot(null) { assertEquals(0, slots.availablePermits) }
                    batch.setPaused(false)
                    readers.forEach { it.await() }
                    assertEquals(0, slots.availablePermits)
                }
            }
            assertEquals(1, slots.availablePermits)
        }
    }

    @Test fun parallelProgressKeepsTitleAndBytesTogetherAndCountsFailures() {
        val batch = PlaylistTransfers(4)
        val first = batch.start("a", "First", 1)
        val second = batch.start("b", "Second", 3)
        first.reset(8000)
        first.bytes.set(2000)
        second.bytes.set(1000)
        assertEquals(PlaylistProgress("First", 1, 4, 0, 2000, 8000, false), batch.snapshot())
        assertEquals(25, batch.snapshot()?.percent)
        batch.finish("a", 2, false)
        assertEquals(2, batch.failures())
        assertEquals(PlaylistProgress("Second", 3, 4, 2, 1000, -1, false), batch.snapshot())
        assertNull(batch.snapshot()?.percent)
    }

    @Test fun completeCaptureMustMatchBothSongAndResolvedUrl() {
        val context = mockk<Context> {
            every { cacheDir } returns dir
            every { applicationContext } returns this@mockk
        }
        val audio = ByteArray(128 * 1024) { it.toByte() }
        val url = request.url.toString()
        file.writeBytes(audio)
        LosslessFileCache.commitFile(context, "download-example", file, audio.size.toLong(), url)
        assertNull(LosslessFileCache.openMatchingCapture(context, "other", url))
        assertNull(LosslessFileCache.openMatchingCapture(context, "download-example", "$url?alternate"))
        assertArrayEquals(audio, LosslessFileCache.openMatchingCapture(context, "download-example", url)?.use {
            it.readBytes()
        })
    }

    @Test fun playlistWithOnlyCachedSongsFinishesAndCountsAllOccurrences() = runBlocking {
        val songs = List(12) { Song(youtubeId = (it % 3).toString()) }
        var visited = 0
        var processed = 0
        assertTrue(downloadPlaylistTracks(songs, 1, { processed = it }) {
            visited++
            true
        })
        assertEquals(3, visited)
        assertEquals(12, processed)
    }

    @Test fun metadataOnlyFillsMissingFieldsForTheSameRecording() {
        val saved = Song(youtubeId = "a", title = "Saved", artist = "Artist")
        val fresh = Song(youtubeId = "a", title = "Other", album = "Album", duration = "3:00")
        assertEquals(saved.copy(album = "Album", duration = "3:00"), saved.fillMissing(fresh))
        assertEquals(saved, saved.fillMissing(fresh.copy(youtubeId = "b")))
        assertEquals(saved, saved.fillMissing(null))
    }
}
