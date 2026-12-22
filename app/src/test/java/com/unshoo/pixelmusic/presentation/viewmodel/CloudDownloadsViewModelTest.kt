package com.unshoo.pixelmusic.presentation.viewmodel

import android.content.Context
import androidx.lifecycle.viewModelScope
import androidx.work.WorkManager
import com.google.common.truth.Truth.assertThat
import com.unshoo.pixelmusic.data.database.MusicDao
import com.unshoo.pixelmusic.data.database.youtube.AppDatabase
import com.unshoo.pixelmusic.data.database.youtube.LocalSongDataSource
import com.unshoo.pixelmusic.data.offline.CloudOfflineRepository
import com.unshoo.pixelmusic.data.offline.OfflineDownload
import com.unshoo.pixelmusic.data.offline.OfflineDownloadStatus
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class CloudDownloadsViewModelTest {
    @Test
    fun progressAndSelectionReuseCompletedFiles(@TempDir folder: File) = runBlocking {
        val audio = File(folder, "saved.mp3").apply { writeBytes(byteArrayOf(1, 2)) }
        val saved = OfflineDownload("saved", "cloud://saved", OfflineDownloadStatus.COMPLETE,
            2, 2, audio.absolutePath, null)
        val active = OfflineDownload("new", "cloud://new", OfflineDownloadStatus.DOWNLOADING,
            1, 10, null, null)
        val downloads = MutableStateFlow(listOf(saved, active))
        val repository = mockk<CloudOfflineRepository>()
        every { repository.observeAll() } returns downloads
        val context = mockk<Context>()
        every { context.filesDir } returns folder
        val manager = mockk<WorkManager>()
        every { manager.getWorkInfosByTagFlow(any()) } returns flowOf(emptyList())
        val database = mockk<AppDatabase>()
        val songs = mockk<LocalSongDataSource>()
        every { database.songRepository() } returns songs
        every { songs.observeDownloadedSongs() } returns flowOf(emptyList())
        val music = mockk<MusicDao>()
        coEvery { music.getSongByPath(any()) } returns null
        coEvery { music.getSongIdByContentUri(any()) } returns null

        Dispatchers.setMain(Dispatchers.Default)
        mockkObject(AppDatabase.Companion)
        mockkObject(WorkManager.Companion)
        try {
            every { AppDatabase.getInstance(context) } returns database
            every { WorkManager.getInstance(context) } returns manager
            val model = CloudDownloadsViewModel(context, repository, mockk(), music)
            try {
                withTimeout(10_000) {
                    val initial = model.uiState.first { !it.isLoading }
                    val id = initial.completedDownloads.single().song.id
                    model.toggleSelection(id)
                    val selected = model.uiState.first { id in it.selectedSongIds }
                    assertThat(selected.completedDownloads).isSameInstanceAs(initial.completedDownloads)

                    downloads.value = listOf(saved, active.copy(bytesDownloaded = 7))
                    val updated = model.uiState.first { it.activeDownloads.singleOrNull()?.progressPercent == 70 }
                    assertThat(updated.completedDownloads).isSameInstanceAs(initial.completedDownloads)
                    coVerify(exactly = 1) { music.getSongByPath(audio.absolutePath) }

                    downloads.value = listOf(active)
                    val removed = model.uiState.first { it.completedDownloads.isEmpty() }
                    assertThat(removed.selectedSongIds).isEmpty()
                }
            } finally {
                model.viewModelScope.cancel()
            }
        } finally {
            unmockkObject(WorkManager.Companion)
            unmockkObject(AppDatabase.Companion)
            Dispatchers.resetMain()
        }
    }
}
