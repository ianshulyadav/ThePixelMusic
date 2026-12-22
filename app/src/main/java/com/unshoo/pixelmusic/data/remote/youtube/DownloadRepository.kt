package com.unshoo.pixelmusic.data.remote.youtube

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.unshoo.pixelmusic.data.database.MusicDao
import com.unshoo.pixelmusic.data.database.youtube.AppDatabase
import com.unshoo.pixelmusic.data.model.youtube.Playlist
import com.unshoo.pixelmusic.data.model.youtube.Song
import com.unshoo.pixelmusic.utils.YouTubeIdUtils
import kotlinx.coroutines.flow.Flow
import java.io.File

class DownloadRepository(appContext: Context) {
    private val _appContext = appContext
    private val workManager: WorkManager = WorkManager.getInstance(_appContext)
    private val localPlaylistRepository = AppDatabase.getInstance(_appContext).playlistRepository()
    private val localSongRepository = AppDatabase.getInstance(_appContext).songRepository()

    suspend fun downloadPlaylist(playlist: Playlist) {
        val existingWork = getExistingJobs(PlaylistDownloadWorker.tag(playlist.info.id))
        if (existingWork.isNotEmpty()) {
            PixelMusicHelper.printd("Download is already ongoing for playlist ${playlist.info.title}")
            return
        }
        localPlaylistRepository.insertPlaylistWithSongs(playlist)
        enqueuePlaylist(playlist.info.id, playlist.info.title)
    }

    /** All entry points share one work name, cancellation tag and playlist progress stream. */
    internal suspend fun enqueuePlaylist(id: String, title: String, fallbackIds: List<String> = emptyList()) {
        val tag = PlaylistDownloadWorker.tag(id)
        if (fallbackIds.isNotEmpty() && getExistingJobs(tag).isNotEmpty()) return
        val request = OneTimeWorkRequestBuilder<PlaylistDownloadWorker>()
            .setInputData(workDataOf(
                PlaylistDownloadWorker.PLAYLIST_KEY to id,
                PlaylistDownloadWorker.PLAYLIST_TITLE to title.take(200),
            ))
            .addTag(tag)
            .setConstraints(Constraints(requiredNetworkType = NetworkType.CONNECTED, requiresStorageNotLow = true))
            .build()

        // Unsaved playlist screens have no durable membership. Keep their ordered IDs out
        // of WorkManager's 10 KiB input and keep the snapshot across constraint retries.
        if (fallbackIds.isNotEmpty() && localPlaylistRepository.getPlaylistInfo(id) == null) {
            val local = dagger.hilt.android.EntryPointAccessors.fromApplication(
                _appContext, PlaylistDownloadWorker.WorkerEntryPoint::class.java
            ).localPlaylistDao()
            if (local.getPlaylistById(id) == null) {
                val snapshot = PlaylistDownloadWorker.snapshotFile(_appContext, request.id.toString())
                try {
                    snapshot.bufferedWriter().use { out ->
                        fallbackIds.forEach { key ->
                            if (key.toLongOrNull() != null || key.startsWith("youtube_")) out.appendLine(key)
                        }
                    }
                } catch (e: java.io.IOException) {
                    snapshot.delete()
                    timber.log.Timber.w(e, "Could not save temporary playlist download")
                    return
                }
            }
        }
        workManager.enqueueUniqueWork(tag, ExistingWorkPolicy.KEEP, request)
    }

    suspend fun deletePlaylist(playlist: Playlist) {
        localPlaylistRepository.deleteFullPlaylist(playlist.info.id)
        val audioDir =
            PixelMusicHelper.getDownloadDirectory(
                _appContext,
                Constants.Downloads.AUDIO_FILES_FOLDER
            )
        val imageDir =
            PixelMusicHelper.getDownloadDirectory(_appContext, Constants.Downloads.THUMBNAILS_FOLDER)

        File(imageDir, "${playlist.info.id}.jpg").takeIf { it.exists() }?.delete()

        val songIds = playlist.songs.map { it.youtubeId }
        val stillLinked = localPlaylistRepository.getSongIdsWithPlaylist(songIds).toSet()
        val songsToClear = mutableListOf<String>()
        playlist.songs.forEach { song ->
            if (song.youtubeId in stillLinked) return@forEach
            songsToClear.add(song.youtubeId)
            File(audioDir, "${song.youtubeId}.webm").takeIf { it.exists() }?.delete()
            File(imageDir, "${song.youtubeId}.jpg").takeIf { it.exists() }?.delete()
        }
        localSongRepository.deleteByIds(songsToClear)
    }

    suspend fun downloadSong(playlist: Playlist, song: Song) {
        val id = "${Constants.Downloads.DOWNLOADED_PLAYLIST_ID}${song.youtubeId}"
        val existingWork = getExistingJobs(id)
        if (existingWork.isNotEmpty()) {
            PixelMusicHelper.printd("Download is already ongoing for song ${playlist.info.title}")
            return
        }

        localPlaylistRepository.insertPlaylistWithSongs(playlist)
        val request = OneTimeWorkRequestBuilder<SongDownloadWorker>().setInputData(
            workDataOf(
                SongDownloadWorker.PLAYLIST_KEY to playlist.info.id,
                SongDownloadWorker.SONG_KEY to song.youtubeId
            )
        ).setConstraints(
            Constraints(
                requiredNetworkType = NetworkType.CONNECTED,
                requiresStorageNotLow = true
            )
        ).build()

        workManager.enqueueUniqueWork(
            id,
            ExistingWorkPolicy.KEEP,
            request
        )
    }

    fun cancelPlaylistDownload(playlist: Playlist) {
        PixelMusicHelper.printd("stopping work ${playlist.info.title}")
        workManager.cancelUniqueWork(PlaylistDownloadWorker.tag(playlist.info.id))
    }

    fun cancelSongDownload(youtubeId: String) {
        val id = "${Constants.Downloads.DOWNLOADED_PLAYLIST_ID}$youtubeId"
        PixelMusicHelper.printd("stopping song work $id")
        workManager.cancelUniqueWork(id)
    }

    fun cancelAllWorks() {
        workManager.cancelAllWork()
    }

    fun getExistingJobFlow(playlist: Playlist): Flow<List<WorkInfo>> {
        return workManager.getWorkInfosForUniqueWorkFlow(PlaylistDownloadWorker.tag(playlist.info.id))
    }

    fun getSongDownloadWorkInfoFlow(youtubeId: String): Flow<List<WorkInfo>> {
        val id = "${Constants.Downloads.DOWNLOADED_PLAYLIST_ID}$youtubeId"
        return workManager.getWorkInfosForUniqueWorkFlow(id)
    }

    suspend fun isSongDownloaded(youtubeId: String): Boolean {
        val song = localSongRepository.getSong(youtubeId)
        val resolver = com.unshoo.pixelmusic.utils.OfflineAudioResolver
        return resolver.readableAudioPath(_appContext, song?.audioFilePath) != null ||
            resolver.readableAudioPath(_appContext, resolver.getDownloadedAudioUri(_appContext, youtubeId)?.toString()) != null
    }

    suspend fun deleteSong(youtubeId: String, musicDao: MusicDao) {
        val audioDir =
            PixelMusicHelper.getDownloadDirectory(
                _appContext,
                Constants.Downloads.AUDIO_FILES_FOLDER
            )
        val imageDir =
            PixelMusicHelper.getDownloadDirectory(_appContext, Constants.Downloads.THUMBNAILS_FOLDER)

        File(audioDir, "$youtubeId.webm").takeIf { it.exists() }?.delete()
        File(imageDir, "$youtubeId.jpg").takeIf { it.exists() }?.delete()

        localPlaylistRepository.deleteCrossRef(Constants.Downloads.DOWNLOADED_PLAYLIST_ID, youtubeId)
        localSongRepository.clearDownloadPath(youtubeId)
        // Keep the unified record for likes, playlist entries, the cache and history.
        musicDao.updateSongFilePathAndParent(YouTubeIdUtils.toUnifiedSongId(youtubeId), "", "youtube://")

        val stillLinked = localPlaylistRepository.getSongIdsWithPlaylist(listOf(youtubeId)).isNotEmpty()
        if (!stillLinked) {
            localSongRepository.deleteByIds(listOf(youtubeId))
        }
        com.unshoo.pixelmusic.utils.OfflineAudioResolver.invalidateCache()
    }

    private fun getExistingJobs(id: String): List<WorkInfo> {
        return workManager.getWorkInfosForUniqueWork(id).get().filter {
            it.state == WorkInfo.State.ENQUEUED ||
                    it.state == WorkInfo.State.RUNNING ||
                    it.state == WorkInfo.State.BLOCKED
        }
    }
}
