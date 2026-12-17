package com.unshoo.pixelmusic.data.remote.youtube

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.unshoo.pixelmusic.data.database.youtube.AppDatabase
import com.unshoo.pixelmusic.data.model.youtube.Song
import com.unshoo.pixelmusic.data.offline.CloudOfflineRepository
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import kotlin.coroutines.cancellation.CancellationException

class SongDownloadWorker(
    private val appContext: Context,
    private val params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface WorkerEntryPoint {
        fun musicDao(): com.unshoo.pixelmusic.data.database.MusicDao
        fun cloudOfflineRepository(): CloudOfflineRepository
    }

    private val playlistRepository = AppDatabase.getInstance(appContext).playlistRepository()
    private val localSongRepository = AppDatabase.getInstance(appContext).songRepository()
    private val entryPoint = EntryPointAccessors.fromApplication(
        appContext,
        WorkerEntryPoint::class.java
    )
    private val musicDao = entryPoint.musicDao()
    private val pipeline = SongDownloadPipeline(appContext, musicDao, entryPoint.cloudOfflineRepository())

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val id = params.inputData.getString(SONG_KEY) ?: return@withContext Result.failure()
        val cacheOnly = AUTO_CACHE_TAG in tags
        val song = localSongRepository.getSong(id)
        try {
            params.inputData.getString(PLAYLIST_KEY)?.let { playlistId ->
                launch {
                    playlistRepository.getPlaylistInfo(playlistId)?.let { pipeline.saveCover(it) }
                }
            }
            if (pipeline.download(id, song, single = true, cacheOnly = cacheOnly) { musicDao.getLocalAudioCandidates() }) {
                return@withContext Result.success()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.w(e, "Song download failed for %s", id)
        }
        if (!cacheOnly) PixelMusicNotificationManager.showSongDownloadFailed(appContext, song ?: Song(youtubeId = id))
        Result.failure()
    }

    companion object {
        const val AUTO_CACHE_TAG = "auto_cache"
        const val PLAYLIST_KEY = "playlist"
        const val SONG_KEY = "song"
    }
}
