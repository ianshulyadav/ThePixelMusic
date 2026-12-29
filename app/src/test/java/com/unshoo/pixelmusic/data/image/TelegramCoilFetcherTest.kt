package com.unshoo.pixelmusic.data.image

import android.content.Context
import android.net.Uri
import coil.fetch.SourceResult
import com.google.common.truth.Truth.assertThat
import com.unshoo.pixelmusic.data.network.deezer.DeezerApiService
import com.unshoo.pixelmusic.data.telegram.TelegramCacheManager
import com.unshoo.pixelmusic.data.telegram.TelegramRepository
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.coVerify
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test

class TelegramCoilFetcherTest {
    @Test
    fun `web cache is ignored for the original cover and the thumbnail when disabled`() = runTest {
        val cache = createTempDirectory("telegram-art").toFile()
        try {
            val uri = mockk<Uri>()
            every { uri.host } returns "-100"
            every { uri.pathSegments } returns listOf("23")
            every { uri.getQueryParameter("quality") } returns null
            every { uri.getQueryParameter("priority") } returns null
            val manager = mockk<TelegramCacheManager>()
            val thumb = File(cache, "tdlib.jpg").apply { writeText("telegram") }
            every { manager.getPersistentArtFile(-100L, 23L) } returns thumb
            val repo = mockk<TelegramRepository>()
            coEvery { repo.downloadedAudioPath(-100L, 23L) } returns null
            coEvery { repo.getMessage(-100L, 23L) } returns null
            val deezer = mockk<DeezerApiService>()
            val context = mockk<Context>()
            suspend fun load(online: Boolean): String {
                val result = TelegramCoilFetcher(context, uri, repo, cache, manager, deezer, online)
                    .fetch() as SourceResult
                return result.source.use { it.source().readUtf8() }
            }
            File(cache, "telegram_ytm_art_-100_23.jpg").writeText("ytm")
            val saavn = File(cache, "telegram_saavn_art_-100_23.jpg").apply { writeText("saavn") }
            val deezerFile = File(cache, "telegram_deezer_art_-100_23.jpg").apply { writeText("deezer") }
            val embedded = File(cache, "telegram_embedded_art_-100_23.jpg").apply { writeText("embedded") }
            assertThat(load(true)).isEqualTo("deezer")
            deezerFile.delete()
            assertThat(load(true)).isEqualTo("saavn")
            saavn.delete()
            assertThat(load(true)).isEqualTo("ytm")
            assertThat(load(false)).isEqualTo("embedded")
            embedded.delete()
            assertThat(load(false)).isEqualTo("telegram")
            every { uri.getQueryParameter("quality") } returns "thumb"
            assertThat(load(false)).isEqualTo("telegram")
            assertThat(load(true)).isEqualTo("ytm")
            coVerify(exactly = 0) { deezer.searchTrack(any(), any()) }
        } finally {
            cache.deleteRecursively()
        }
    }
}
