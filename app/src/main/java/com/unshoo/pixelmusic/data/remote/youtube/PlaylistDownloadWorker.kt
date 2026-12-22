package com.unshoo.pixelmusic.data.remote.youtube

import android.content.Context
import android.content.pm.ServiceInfo
import androidx.work.ForegroundInfo
import com.unshoo.pixelmusic.data.database.LocalPlaylistDao
import com.unshoo.pixelmusic.data.model.youtube.Playlist
import com.unshoo.pixelmusic.data.model.youtube.PlaylistInfo
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import java.io.File
import java.util.concurrent.ConcurrentHashMap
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
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface WorkerEntryPoint {
        fun musicDao(): com.unshoo.pixelmusic.data.database.MusicDao
        fun localPlaylistDao(): LocalPlaylistDao
        fun cloudOfflineRepository(): CloudOfflineRepository
    }

    private val songRepository = AppDatabase.getInstance(appContext).songRepository()
    private val playlistRepository = AppDatabase.getInstance(appContext).playlistRepository()
    private val entryPoint = EntryPointAccessors.fromApplication(
        appContext,
        WorkerEntryPoint::class.java
    )
    private val musicDao = entryPoint.musicDao()
    private val pipeline = SongDownloadPipeline(appContext, musicDao, entryPoint.cloudOfflineRepository())

    private suspend fun loadPlaylist(playlistId: String): Pair<Playlist, List<Song>>? {
        val catalog = playlistRepository.getPlaylistById(playlistId)
            ?: playlistRepository.getPlaylistById(
                if (playlistId.startsWith("VL")) playlistId.removePrefix("VL") else "VL$playlistId"
            )
        if (catalog != null && catalog.crossRefs.isNotEmpty()) {
            return catalog to catalog.songs
        }

        val dao = entryPoint.localPlaylistDao()
        val local = dao.getPlaylistById(playlistId)
        val snapshot = snapshotFile(appContext, id.toString())
        val ids = when {
            local != null -> dao.getSongIdsForPlaylist(playlistId)
            snapshot.isFile -> snapshot.readLines()
            catalog != null -> return catalog to catalog.songs
            else -> return null
        }
        val name = local?.name ?: inputData.getString(PLAYLIST_TITLE).orEmpty()
        val display = Playlist(PlaylistInfo(id = playlistId, title = name))
        // Local playlists can mix device tracks, unified numeric IDs and youtube_ IDs.
        val videos = ids.mapNotNull { it.toLongOrNull() }.distinct().chunked(800)
            .flatMap { musicDao.getSongsByIdsListSimple(it) }
            .associate { it.id.toString() to it.contentUriString }
        val tracks = ids.mapNotNull { key ->
            val video = when {
                key.startsWith("youtube_") -> key.removePrefix("youtube_")
                else -> videos[key]?.takeIf { it.startsWith("youtube://") }?.removePrefix("youtube://")
            }
            video?.takeIf { it.isNotBlank() }?.let { Song(youtubeId = it) }
        }
        return display to tracks
    }

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val playlistId = inputData.getString(PLAYLIST_KEY) ?: return@withContext Result.failure()
        val (playlist, songs) = loadPlaylist(playlistId) ?: return@withContext Result.failure()
        val workId = id.toString()
        val transfers = PlaylistTransfers(songs.size)
        val notifications = PixelMusicNotificationManager
        val title = playlist.info.title
        active[workId] = transfers
        try {
            if (songs.isEmpty()) return@withContext Result.success()
            val initial = PlaylistProgress(songs.first().title, 1, songs.size, 0, 0, -1, false)
            val notification = notifications.playlistProgress(appContext, title, initial, workId)
            try {
                setForeground(ForegroundInfo(notifications.progressId(workId), notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC))
            } catch (e: CancellationException) {
                throw e
            } catch (e: IllegalStateException) {
                // A constrained job can start after Android's foreground-start window closes.
                Timber.w(e, "Playlist continuing as background work")
                notifications.publishProgress(workId, notification)
            }

            val concurrency = if (DevicePerformanceUtils.isLowEndDevice(appContext)) 1 else 3
            val localLibrary by lazy { async { musicDao.getLocalAudioCandidates() } }
            val catalog = playlist.crossRefs.isNotEmpty()
            if (catalog) launch { pipeline.saveCover(playlist.info) }

            var lastUpdate = 0L
            suspend fun report(processed: Int) {
                val now = android.os.SystemClock.elapsedRealtime()
                if (processed in 1 until songs.size && now - lastUpdate < 250L) return
                lastUpdate = now
                setProgress(workDataOf(PROGRESS_CURRENT to processed, PROGRESS_TOTAL to songs.size,
                    PLAYLIST_TITLE to title.take(200)))
            }
            report(0)
            val reporter = launch {
                var previous = initial
                while (isActive) {
                    val current = transfers.snapshot()
                    if (current != null && current != previous) {
                        notifications.publishProgress(workId,
                            notifications.playlistProgress(appContext, title, current, workId))
                        previous = current
                    }
                    delay(400)
                }
            }
            val positions = HashMap<String, Int>()
            songs.forEachIndexed { index, song -> positions.putIfAbsent(song.youtubeId, index + 1) }
            val complete = try {
                downloadPlaylistTracks(songs, concurrency, ::report, transfers) { song ->
                    val key = song.youtubeId
                    val meter = transfers.start(key, song.title, positions.getValue(key))
                    try {
                        meter.awaitRunning()
                        val stored = if (catalog) song else songRepository.getSong(key)
                        pipeline.download(key, stored, single = false, meter = meter) { localLibrary.await() }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (e: Exception) {
                        Timber.w(e, "Playlist song download failed for %s", key)
                        false
                    }
                }
            } finally {
                reporter.cancelAndJoin()
            }
            if (complete) {
                notifications.showPlaylistDownloadSuccess(appContext, playlist)
                Result.success()
            } else {
                notifications.showPlaylistDownloadFailure(appContext, playlist, transfers.failures(), songs.size)
                Result.failure()
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            Timber.w(e, "Playlist download failed")
            notifications.showPlaylistDownloadFailure(appContext, playlist)
            Result.failure()
        } finally {
            active.remove(workId, transfers)
            notifications.dismissProgress(workId)
            if (isActive) snapshotFile(appContext, workId).delete()
        }
    }

    companion object {
        const val PLAYLIST_KEY = "playlist"
        const val PLAYLIST_TITLE = "playlist_title"
        const val PROGRESS_CURRENT = "progress_current"
        const val PROGRESS_TOTAL = "progress_total"
        private val active = ConcurrentHashMap<String, PlaylistTransfers>()

        internal fun setPaused(workId: String, paused: Boolean) {
            active[workId]?.setPaused(paused)
        }

        internal fun tag(playlistId: String) = "playlist_dl_$playlistId"

        internal fun snapshotFile(context: Context, workId: String) =
            File(context.cacheDir, "playlist-download-$workId.ids")
    }
}

/** Check and transfer one song at a time per worker, counting repeated playlist entries once each. */
internal suspend fun downloadPlaylistTracks(
    songs: List<Song>,
    concurrency: Int,
    report: suspend (Int) -> Unit,
    transfers: PlaylistTransfers? = null,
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
                    transfers?.finish(song.youtubeId, count, success)
                    if (success) succeeded += count
                    processed += count
                    report(processed)
                }
            }
        }
    }.awaitAll()
    succeeded == songs.size
}
