package com.unshoo.pixelmusic.data.remote.youtube

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.unshoo.pixelmusic.data.database.youtube.AppDatabase
import com.unshoo.pixelmusic.data.model.youtube.Song
import com.unshoo.pixelmusic.data.offline.CloudOfflineRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import com.unshoo.pixelmusic.utils.DevicePerformanceUtils
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.cancellation.CancellationException

import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.hilt.android.EntryPointAccessors
import timber.log.Timber

class PlaylistDownloadWorker(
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
    private val entryPoint = EntryPointAccessors.fromApplication(
        appContext,
        WorkerEntryPoint::class.java
    )
    private val musicDao = entryPoint.musicDao()
    private val pipeline = SongDownloadPipeline(appContext, musicDao, entryPoint.cloudOfflineRepository())

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val playlistId = params.inputData.getString(PLAYLIST_KEY) ?: return@withContext Result.failure()
        val playlist = playlistRepository.getPlaylistById(playlistId) ?: return@withContext Result.failure()
        val songs = playlist.songs
        if (songs.isEmpty()) return@withContext Result.success()

        try {
            val concurrency = if (DevicePerformanceUtils.isLowEndDevice(appContext)) 1 else 3
            // All workers share one lazy read of the device library. Already-downloaded
            // playlists need no candidate scan at all.
            val localLibrary by lazy { async { musicDao.getLocalAudioCandidates() } }
            launch { pipeline.saveCover(playlist.info) }

            var lastUpdate = 0L
            suspend fun report(processed: Int) {
                val now = android.os.SystemClock.elapsedRealtime()
                if (processed in 1 until songs.size && now - lastUpdate < 250L) return
                lastUpdate = now
                PixelMusicNotificationManager.showPlaylistDownloadProgress(appContext, playlist, processed, songs.size)
                setProgress(workDataOf(PROGRESS_CURRENT to processed, PROGRESS_TOTAL to songs.size))
            }
            report(0)
            val complete = downloadPlaylistTracks(songs, concurrency, ::report) { song ->
                try {
                    pipeline.download(song.youtubeId, song, single = false) { localLibrary.await() }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (e: Exception) {
                    Timber.w(e, "Playlist song download failed for %s", song.youtubeId)
                    false
                }
            }
            if (complete) {
                PixelMusicNotificationManager.showPlaylistDownloadSuccess(appContext, playlist)
                Result.success()
            } else {
                PixelMusicNotificationManager.showPlaylistDownloadFailure(appContext, playlist)
                Result.failure()
            }
        } catch (cancelled: CancellationException) {
            PixelMusicNotificationManager.showPlaylistDownloadCanceled(appContext, playlist)
            throw cancelled
        } catch (e: Exception) {
            Timber.w(e, "Playlist download failed")
            PixelMusicNotificationManager.showPlaylistDownloadFailure(appContext, playlist)
            Result.failure()
        }
    }

    companion object {
        const val PLAYLIST_KEY = "playlist"
        const val PROGRESS_CURRENT = "progress_current"
        const val PROGRESS_TOTAL = "progress_total"
    }
}

/** Check and transfer one song at a time per worker, counting repeated playlist entries once each. */
internal suspend fun downloadPlaylistTracks(
    songs: List<Song>,
    concurrency: Int,
    report: suspend (Int) -> Unit,
    download: suspend (Song) -> Boolean,
): Boolean = coroutineScope {
    val tracks = songs.distinctBy { it.youtubeId }
    val occurrences = songs.groupingBy { it.youtubeId }.eachCount()
    val next = AtomicInteger()
    val progress = Mutex()
    var processed = 0
    var succeeded = 0
    List(minOf(concurrency, tracks.size)) {
        async {
            while (true) {
                ensureActive()
                val song = tracks.getOrNull(next.getAndIncrement()) ?: break
                val count = occurrences.getValue(song.youtubeId)
                val success = download(song)
                progress.withLock {
                    if (success) succeeded += count
                    processed += count
                    report(processed)
                }
            }
        }
    }.awaitAll()
    succeeded == songs.size
}
