package com.unshoo.pixelmusic.data.storage

import android.content.Context
import androidx.media3.common.util.UnstableApi
import com.google.common.truth.Truth.assertThat
import com.unshoo.pixelmusic.data.remote.youtube.ExoCache
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.util.concurrent.TimeUnit

class AutoSongCacheTest {
    @Test
    fun onlyCompletedAutomaticAudioIsListed(@TempDir directory: File) {
        val audio = requireNotNull(AutoSongCache.file(directory, "1234_6789-a"))
        audio.writeBytes(byteArrayOf(1))
        File(directory, "12345678901.audio").createNewFile()
        File(directory, "12345678902.tmp").writeBytes(byteArrayOf(1))
        File(directory, "12345678903.m4a").writeBytes(byteArrayOf(1))
        File(directory, "invalid.audio").writeBytes(byteArrayOf(1))
        assertThat(AutoSongCache.completeFiles(directory)).containsExactly(audio)
        assertThat(AutoSongCache.file(directory, "../12345678")).isNull()
        assertThat(AutoSongCache.file(directory, "")).isNull()
    }

    @Test
    @androidx.annotation.OptIn(UnstableApi::class)
    fun cacheLimitsAndClearLeaveDownloadsAlone(@TempDir root: File) = runBlocking {
        val context = mockk<Context>()
        every { context.cacheDir } returns File(root, "cache")
        val exo = mockk<ExoCache>(relaxed = true)
        every { exo.cache.keys } returns emptySet()
        every { exo.cache.cacheSpace } returns 0L
        val manager = StreamCacheManager(context, exo, mockk())
        val dir = AutoSongCache.directory(context).apply { mkdirs() }
        val download = File(root, "12345678901.m4a").apply { writeBytes(byteArrayOf(1)) }
        val old = requireNotNull(AutoSongCache.file(dir, "12345678901")).apply {
            writeBytes(ByteArray(1024 * 1024))
            setLastModified(System.currentTimeMillis() - TimeUnit.DAYS.toMillis(2))
        }
        val recent = requireNotNull(AutoSongCache.file(dir, "12345678902")).apply {
            writeBytes(byteArrayOf(2, 3))
        }
        assertThat(manager.getStreamCacheSizeBytes()).isEqualTo(old.length() + recent.length())
        assertThat(manager.getExpiredStreamCacheSizeBytes(1)).isEqualTo(old.length())
        assertThat(manager.enforceCacheCap(1)).isEqualTo(1024L * 1024L)
        assertThat(AutoSongCache.completeFiles(dir)).containsExactly(recent)
        assertThat(manager.clearAllStreamCache()).isEqualTo(2L)
        assertThat(AutoSongCache.completeFiles(dir)).isEmpty()
        assertThat(download.isFile).isTrue()
    }
}
