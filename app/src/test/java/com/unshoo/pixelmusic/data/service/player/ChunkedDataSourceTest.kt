package com.unshoo.pixelmusic.data.service.player

import android.content.Context
import android.net.Uri
import com.unshoo.pixelmusic.data.lossless.cache.LosslessCachingDataSource
import com.unshoo.pixelmusic.data.lossless.cache.LosslessFileCache
import org.junit.jupiter.api.io.TempDir
import java.io.File
import androidx.media3.common.C
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import java.io.EOFException

class ChunkedDataSourceTest {
    private val uri = mockk<Uri> {
        every { scheme } returns "https"
        every { host } returns "cdn.googlevideo.com"
        every { getQueryParameter("clen") } returns "10"
    }
    private val upstream = mockk<DataSource>(relaxed = true)
    private val source = ChunkedDataSource(upstream, 4)
    private val ranges = mutableListOf<Pair<Long, Long>>()

    private fun open(): Long {
        every { upstream.open(any()) } answers {
            val spec = firstArg<DataSpec>()
            ranges.add(spec.position to spec.length)
            spec.length
        }
        return source.open(DataSpec.Builder().setUri(uri).build())
    }

    @Test
    fun shortReadResumesAtExactOffset() {
        every { upstream.read(any(), any(), any()) } returnsMany listOf(2, C.RESULT_END_OF_INPUT, 4, 4)
        assertEquals(10L, open())
        val buffer = ByteArray(4)
        assertEquals(0, source.read(buffer, 0, 0))
        assertEquals(2, source.read(buffer, 0, 4))
        assertEquals(4, source.read(buffer, 0, 4))
        assertEquals(4, source.read(buffer, 0, 4))
        assertEquals(C.RESULT_END_OF_INPUT, source.read(buffer, 0, 4))
        assertEquals(listOf(0L to 4L, 2L to 4L, 6L to 4L), ranges)
        source.close()
    }

    @Test
    fun exhaustedRangesCannotBeCachedAsEndOfTrack() {
        every { upstream.read(any(), any(), any()) } returns C.RESULT_END_OF_INPUT
        open()
        assertThrows(EOFException::class.java) { source.read(ByteArray(4), 0, 4) }
        assertEquals(3, ranges.size)
        source.close()
    }

    @Test
    fun truncatedLosslessReadIsRecoverableAndNeverCommitted(@TempDir dir: File) {
        val context = mockk<Context> { every { cacheDir } returns dir }
        every { uri.host } returns "audio.example.org"
        every { uri.toString() } returns "https://audio.example.org/song.flac"
        val cache = LosslessCachingDataSource(context, upstream)
        every { upstream.open(any()) } returns 100_000L
        every { upstream.read(any(), any(), any()) } returnsMany listOf(70_000, C.RESULT_END_OF_INPUT)
        val buffer = ByteArray(70_000)
        cache.open(DataSpec.Builder().setUri(uri).setKey("song").build())
        assertEquals(buffer.size, cache.read(buffer, 0, buffer.size))
        assertThrows(EOFException::class.java) { cache.read(buffer, 0, buffer.size) }
        cache.close()
        assertNull(LosslessFileCache.getCompleteFile(context, "song"))
        assertTrue(LosslessFileCache.getCacheDir(context).listFiles().orEmpty().isEmpty())
    }

    @Test
    fun boundedLosslessReadCannotMasqueradeAsWholeFile(@TempDir dir: File) {
        val context = mockk<Context> { every { cacheDir } returns dir }
        every { uri.host } returns "audio.example.org"
        every { uri.toString() } returns "https://audio.example.org/song.flac"
        val cache = LosslessCachingDataSource(context, upstream)
        every { upstream.open(any()) } returns 70_000L
        every { upstream.read(any(), any(), any()) } returnsMany listOf(70_000, C.RESULT_END_OF_INPUT)
        val buffer = ByteArray(70_000)
        cache.open(DataSpec.Builder().setUri(uri).setKey("song").setLength(70_000L).build())
        assertEquals(buffer.size, cache.read(buffer, 0, buffer.size))
        assertEquals(C.RESULT_END_OF_INPUT, cache.read(buffer, 0, buffer.size))
        cache.close()
        assertNull(LosslessFileCache.getCompleteFile(context, "song"))
    }

    @Test
    fun moduleLinksUseOneContinuousReadEvenWithClen() {
        every { uri.host } returns "audio.example.org"
        open()
        assertEquals(listOf(0L to C.LENGTH_UNSET.toLong()), ranges)
        source.close()
    }
}
