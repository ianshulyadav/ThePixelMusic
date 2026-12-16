package com.unshoo.pixelmusic.data.lossless

import android.content.Context
import android.net.Uri
import androidx.media3.common.C
import androidx.media3.datasource.DataSpec
import com.unshoo.pixelmusic.data.lossless.cache.LosslessCachingDataSource
import com.unshoo.pixelmusic.data.lossless.cache.LosslessFileCache
import androidx.media3.datasource.DataSource
import com.unshoo.pixelmusic.data.addons.UnifiedSourceId
import com.unshoo.pixelmusic.data.lossless.MonochromeProbe.Stage
import com.unshoo.pixelmusic.data.lossless.cache.MonochromeReadAhead
import com.unshoo.pixelmusic.data.service.player.MonochromeStalls
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Timeout
import org.junit.jupiter.api.io.TempDir
import java.io.ByteArrayInputStream
import java.io.EOFException
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

@Timeout(10)
class MonochromePlaybackTest {
    private val audio = ByteArray(420_000) { (it % 251).toByte() }
    private val source = mockk<DataSource>(relaxed = true)

    private fun stream(bytes: ByteArray = audio) {
        val input = ByteArrayInputStream(bytes)
        every { source.read(any(), any(), any()) } answers {
            input.read(firstArg(), secondArg(), thirdArg())
        }
    }

    @Test
    fun fillsDiskBeforePlayerAsksAndSurvivesTheNetworkDisappearing(@TempDir dir: File) {
        stream()
        val committed = CountDownLatch(1)
        val complete = File(dir, "complete")
        MonochromeReadAhead(source, File.createTempFile("mono-", ".part", dir), audio.size.toLong(), { 1_000_000L }) { file, _ ->
            if (file.renameTo(complete)) committed.countDown()
        }.use {
            assertTrue(committed.await(3, TimeUnit.SECONDS))
            every { source.read(any(), any(), any()) } throws java.io.IOException("offline")
            val result = ByteArray(audio.size)
            var cursor = 0
            while (cursor < result.size) {
                val n = it.read(result, cursor, minOf(8192, result.size - cursor))
                assertTrue(n > 0)
                cursor += n
            }
            assertEquals(C.RESULT_END_OF_INPUT, it.read(result, 0, result.size))
            assertArrayEquals(audio, result)
        }
        assertArrayEquals(audio, complete.readBytes())
        verify(exactly = 1) { source.close() }
    }

    @Test
    fun preloadReadsOnDemandThenContinuesOnTheSameStreamWhenPromoted(@TempDir dir: File) {
        stream()
        val limit = AtomicLong(0L)
        val complete = CountDownLatch(1)
        MonochromeReadAhead(source, File.createTempFile("mono-", ".part", dir), audio.size.toLong(), limit::get) { _, _ ->
            complete.countDown()
        }.use {
            val buffer = ByteArray(1234)
            assertEquals(0, it.read(buffer, 0, 0))
            assertEquals(buffer.size, it.read(buffer, 0, buffer.size))
            assertArrayEquals(audio.copyOf(buffer.size), buffer)
            verify(exactly = 1) { source.read(any(), any(), any()) }
            limit.set(1_000_000L)
            assertTrue(complete.await(3, TimeUnit.SECONDS))
            assertEquals(buffer.size, it.read(buffer, 0, buffer.size))
            assertArrayEquals(audio.copyOfRange(buffer.size, 2 * buffer.size), buffer)
        }
    }

    @Test
    fun drainsGoodBytesThenSignalsTruncationForRetry(@TempDir dir: File) {
        stream()
        var committed = false
        MonochromeReadAhead(source, File.createTempFile("mono-", ".part", dir), audio.size + 1L, { 1_000_000L }) { _, _ ->
            committed = true
        }.use { reader ->
            var total = 0
            val buffer = ByteArray(8192)
            assertThrows(EOFException::class.java) {
                while (true) {
                    val n = reader.read(buffer, 0, buffer.size)
                    if (n < 0) break
                    total += n
                }
            }
            assertEquals(audio.size, total)
        }
        assertFalse(committed)
        assertTrue(dir.listFiles().orEmpty().isEmpty())
    }

    @Test
    fun skipCancelsAnIdlePreloadAndCleansUp(@TempDir dir: File) {
        stream()
        val closed = CountDownLatch(1)
        every { source.close() } answers { closed.countDown() }
        val reader = MonochromeReadAhead(source, File.createTempFile("mono-", ".part", dir), audio.size.toLong(), { 0L }) { _, _ ->
            error("Incomplete song committed")
        }
        assertEquals(1, reader.read(ByteArray(1), 0, 1))
        reader.close()
        assertTrue(closed.await(3, TimeUnit.SECONDS))
        assertTrue(dir.listFiles().orEmpty().isEmpty())
    }

    @Test
    fun signedStreamCommitsOnlyAnEntireResponse(@TempDir dir: File) {
        val context = mockk<Context> { every { cacheDir } returns dir }
        val link = "https://cdn.example.org/listen?signature=abc"
        val uri = mockk<Uri> {
            every { scheme } returns "https"
            every { host } returns "cdn.example.org"
        }
        every { uri.toString() } returns link
        val spec = DataSpec.Builder().setUri(uri).setKey("monochrome_123456789").build()
        every { source.open(any()) } returns audio.size.toLong()
        fun readAll() {
            stream()
            val cache = LosslessCachingDataSource(context, source, readAheadLimit = { 1_000_000L })
            cache.open(spec)
            try {
                val buffer = ByteArray(16384)
                while (cache.read(buffer, 0, buffer.size) > 0) { /* Drain the response. */ }
            } finally {
                cache.close()
            }
        }
        every { source.responseHeaders } returns mapOf("Content-Range" to listOf("bytes 0-419999/800000"))
        assertThrows(EOFException::class.java) { readAll() }
        assertNull(LosslessFileCache.getCompleteFile(context, "123456789"))
        every { source.responseHeaders } returns emptyMap()
        readAll()
        assertArrayEquals(audio, LosslessFileCache.getCompleteFile(context, "123456789")?.readBytes())
        assertTrue(LosslessFileCache.capturedFrom("123456789", link))
        assertFalse(LosslessFileCache.capturedFrom("123456789", "https://cdn.example.org/other"))
    }

    @Test
    fun probeStartsEarlyAndRequiresRealProgress() {
        fun check(buffer: Long, position: Long, duration: Long = 180_000, expected: Long? = duration,
                  ended: Boolean = false, buffering: Boolean = false) =
            MonochromeProbe.evaluate(expected, duration, buffer, position, position > 0, ended, buffering).stage
        assertEquals(Stage.PREFETCH, check(1_249, 0))
        assertEquals(Stage.PLAY, check(1_250, 0))
        assertEquals(Stage.PLAY, check(30_000, 2_000))
        assertEquals(Stage.PASSED, check(30_000, 20_000))
        assertEquals(Stage.PASSED, check(8_000, 8_000, 8_000, ended = true))
        assertEquals(Stage.TRUNCATED, check(2_000, 2_000, ended = true))
        assertEquals(Stage.WRONG_DURATION, check(5_000, 0, expected = 130_000))
        assertEquals(Stage.STALLED, check(5_000, 5_000, buffering = true))
        assertEquals(Stage.PLAY, check(3_000, 0, C.TIME_UNSET, null))
    }

    @Test
    fun repeatedStallsStepDownSoonerAndOnlyTheFailedSourceCoolsDown() {
        val stalls = MonochromeStalls()
        val id = "monoFailure"
        assertEquals(6000L, stalls.timeout(id, 0, 1_000))
        assertEquals(4000L, stalls.timeout(id, 4_000, 6_000))
        assertEquals(2000L, stalls.timeout(id, 9_000, 13_000))
        assertEquals(4000L, stalls.timeout(id, 55_000, 60_000))
        stalls.reset()
        assertEquals(4000L, stalls.timeout(id, 55_000, 61_000))
        try {
            assertTrue(LosslessStreamResolver.markCurrentSourceFailedForTrack(
                id, "Playback stall", "https://tracks.monochrome.st/track/123",
            ))
            assertFalse(LosslessStreamResolver.isFailedForTrack(id))
            assertEquals(setOf(UnifiedSourceId.MONOCHROME), LosslessStreamResolver.failedSources("youtube_$id"))
            assertTrue(LosslessStreamResolver.failedSources(id, System.currentTimeMillis() + 181_000).isEmpty())
        } finally {
            LosslessStreamResolver.clearFailedForTrack(id)
        }
    }
}
