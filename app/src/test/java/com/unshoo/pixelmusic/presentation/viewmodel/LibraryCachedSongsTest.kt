package com.unshoo.pixelmusic.presentation.viewmodel

import android.content.Context
import android.net.Uri
import com.google.common.truth.Truth.assertThat
import com.unshoo.pixelmusic.MainCoroutineExtension
import com.unshoo.pixelmusic.data.model.Song
import com.unshoo.pixelmusic.data.repository.MusicRepository
import com.unshoo.pixelmusic.data.storage.AutoSongCache
import com.unshoo.pixelmusic.data.storage.StreamCacheManager
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import com.unshoo.pixelmusic.data.model.SortOption
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.junit.jupiter.api.io.TempDir
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
@ExtendWith(MainCoroutineExtension::class)
class LibraryCachedSongsTest {
    @Test
    fun spotifyMatchesRemainSeparateFromYouTubeAndDeviceLikes() = runBlocking<Unit> {
        val repository = mockk<MusicRepository>()
        val sort = SortOption.LikedSongDateLiked
        val online = mockk<Song>()
        val local = mockk<Song>()
        val spotify = mockk<Song>()
        every { online.isYouTube } returns true
        every { online.isLocal } returns false
        every { local.isYouTube } returns false
        every { local.isLocal } returns true
        every { repository.getSongsByIds(listOf("-3")) } returns flowOf(listOf(spotify))
        every { repository.getFavoriteSongCountFlow(any()) } returns flowOf(2)
        coEvery { repository.getFavoriteSongsPage(Int.MAX_VALUE, 0, sort, any()) } returns listOf(online, local)
        val vm = LibraryViewModel(mockk(relaxed = true), mockk(), repository, mockk())
        assertThat(vm.sourceFavorites("SPOTIFY", sort, listOf("-3")).first()).containsExactly(spotify)
        assertThat(vm.sourceFavorites("YOUTUBE", sort, emptyList()).first()).containsExactly(online)
        assertThat(vm.sourceFavorites("LOCAL", sort, emptyList()).first()).containsExactly(local)
    }

    @Test
    fun cachedTabLooksUpAutomaticAndStreamingAudioIndependentlyOfSongs(@TempDir cache: File) = runBlocking {
        val context = mockk<Context>()
        every { context.cacheDir } returns cache
        val directory = AutoSongCache.directory(context).apply { mkdirs() }
        val audio = requireNotNull(AutoSongCache.file(directory, "1234567890A"))
        audio.writeBytes(byteArrayOf(1))
        val streams = mockk<StreamCacheManager>()
        coEvery { streams.getCachedTrackKeys() } returns listOf("1234567890A", "1234567890B")

        val automatic = Song(
            id = "-1", title = "Automatic", artist = "Artist", artistId = 1L,
            album = "Album", albumId = 1L, path = "", contentUriString = "youtube://1234567890A",
            albumArtUriString = null, duration = 1000L, mimeType = null, bitrate = null,
            sampleRate = null, youtubeId = "1234567890A"
        )
        val streamed = automatic.copy(id = "-2", youtubeId = "1234567890B", contentUriString = "youtube://1234567890B")
        val repository = mockk<MusicRepository>()
        coEvery { repository.getSongsByIdsOnce(listOf("youtube_1234567890A", "youtube_1234567890B")) } returns
            listOf(automatic, streamed)
        val viewModel = LibraryViewModel(mockk(relaxed = true), streams, repository, context)

        mockkStatic(Uri::class)
        try {
            val uri = mockk<Uri>()
            every { uri.toString() } returns audio.toURI().toString()
            every { Uri.fromFile(audio) } returns uri
            val songs = viewModel.loadCachedSongs()
            assertThat(songs.map { it.id }).containsExactly("-1", "-2").inOrder()
            assertThat(songs.first().path).isEqualTo(audio.absolutePath)
            assertThat(songs.last()).isEqualTo(streamed)
        } finally {
            unmockkStatic(Uri::class)
        }
    }
}
