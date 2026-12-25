package com.unshoo.pixelmusic.data.remote.youtube

import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.documentfile.provider.DocumentFile
import com.kyant.taglib.Picture
import com.kyant.taglib.TagLib
import com.unshoo.pixelmusic.data.database.LocalAudioCandidate
import com.unshoo.pixelmusic.data.database.MusicDao
import com.unshoo.pixelmusic.data.database.youtube.AppDatabase
import com.unshoo.pixelmusic.data.model.youtube.PlaylistInfo
import com.unshoo.pixelmusic.data.model.youtube.Song
import com.unshoo.pixelmusic.data.offline.CloudOfflineRepository
import com.unshoo.pixelmusic.data.storage.AutoSongCache
import com.unshoo.pixelmusic.utils.DevicePerformanceUtils
import com.unshoo.pixelmusic.utils.LocalAudioDuplicateMatcher
import com.unshoo.pixelmusic.utils.OfflineAudioResolver
import com.unshoo.pixelmusic.utils.YouTubeIdUtils
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.withTimeoutOrNull
import timber.log.Timber
import java.io.File
import kotlin.coroutines.cancellation.CancellationException

internal class SongDownloadPipeline(
    private val appContext: Context,
    private val musicDao: MusicDao,
    private val cloudOfflineRepository: CloudOfflineRepository,
) {
    private val playlistRepository = AppDatabase.getInstance(appContext).playlistRepository()
    private val localSongRepository = AppDatabase.getInstance(appContext).songRepository()
    private val folder = DownloadHelper.DownloadFolderIndex()
    private val lowEnd = DevicePerformanceUtils.isLowEndDevice(appContext)

    companion object {
        // Albums can also enqueue individual WorkManager jobs.
        // Share the limit across those jobs and any simultaneous playlist workers.
        private val slots = Semaphore(3)
        private val lowEndSlots = Semaphore(1)
    }

    suspend fun saveCover(playlist: PlaylistInfo) {
        val image = DownloadHelper.downloadImage(appContext, playlist.coverHref, playlist.id) ?: return
        if (image.path == playlist.coverPath) return
        try {
            playlistRepository.updateDownloadCover(playlist.id, image.path)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.w(e, "Could not update playlist cover")
        }
    }

    suspend fun download(
        id: String,
        stored: Song?,
        single: Boolean,
        cacheOnly: Boolean = false,
        meter: DownloadMeter? = null,
        candidates: suspend () -> List<LocalAudioCandidate>,
    ): Boolean = (if (lowEnd) lowEndSlots else slots).withDownloadSlot(meter) {
        val downloads = Constants.Downloads.DOWNLOADED_PLAYLIST_ID
        if (cacheOnly && AutoSongCache.find(appContext, id) != null) return@withDownloadSlot true
        if (cloudOfflineRepository.resolveLocalUri("youtube://$id") != null) return@withDownloadSlot true
        val mp3Only = if (cacheOnly) {
            false
        } else {
            runCatching {
                EntryPointAccessors.fromApplication(
                    appContext.applicationContext,
                    DownloadHelper.DownloadHelperEntryPoint::class.java
                ).userPreferencesRepository().downloadMp3OnlyFlow.first()
            }.getOrDefault(false)
        }
        fun isMp3AudioPath(candidate: String): Boolean {
            if (candidate.endsWith(".mp3", ignoreCase = true)) return true
            if (candidate.startsWith("content://")) {
                return runCatching {
                    DocumentFile.fromSingleUri(appContext, Uri.parse(candidate))?.name?.endsWith(".mp3", ignoreCase = true) == true
                }.getOrDefault(false)
            }
            return false
        }
        // Single-song jobs from albums and local playlists may only carry an ID.
        // Reuse the same library row for the path check and the recording metadata.
        val known = OfflineAudioResolver.readableAudioPath(appContext, stored?.audioFilePath)
            ?: OfflineAudioResolver.readableAudioPath(
                appContext, OfflineAudioResolver.getDownloadedAudioUri(appContext, id)?.toString()
            )
        val library = if (known == null) musicDao.getSongByIdOnce(toUnifiedYoutubeSongId(id)) else null
        val existing = known ?: library?.let {
            OfflineAudioResolver.readableAudioPath(appContext, it.filePath)
                ?: OfflineAudioResolver.readableAudioPath(appContext, it.contentUriString)
        }
        if (existing != null && (!mp3Only || isMp3AudioPath(existing))) {
            if (cacheOnly) return@withDownloadSlot true
            if (stored == null) {
                localSongRepository.create(Song(youtubeId = id, audioFilePath = existing,
                    isPermanentlyDownloaded = true, downloadTimestamp = System.currentTimeMillis()))
            } else if (existing != stored.audioFilePath || !stored.isPermanentlyDownloaded) {
                localSongRepository.saveDownloadPath(id, existing)
            }
            playlistRepository.appendSongIfMissing(downloads, id)
            OfflineAudioResolver.recordDownload(id, existing)
            return@withDownloadSlot true
        }

        // Only wait for metadata required to match the recording. Album and cover can
        // be fetched while audio is in flight, and a complete row needs no lookup.
        val cached = if (library?.contentUriString != "youtube://$id") stored else {
            val seconds = library.duration / 1000
            val metadata = Song(
                youtubeId = id,
                title = library.title,
                artist = library.artistName,
                duration = if (seconds > 0) "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}" else "",
                album = library.albumName.takeUnless { it == "YouTube Music" },
                albumBrowseId = library.albumBrowseId,
                thumbnailHref = library.albumArtUriString?.takeIf { it.startsWith("http") }.orEmpty(),
            )
            stored?.fillMissing(metadata) ?: metadata
        }
        val needsIdentity = cached == null || cached.title.isBlank() ||
            cached.artist.isBlank() || cached.duration.isBlank()
        val song = if (needsIdentity) {
            val fresh = withTimeoutOrNull(4_000L) { fetchInfo(id) }
            currentCoroutineContext().ensureActive()
            cached?.fillMissing(fresh) ?: fresh ?: return@withDownloadSlot false
        } else {
            requireNotNull(cached)
        }
        meter?.title = song.title
        // Automatic cache jobs must never create a download entry or write to a
        // public music folder. A later manual download still uses the normal path.
        if (cacheOnly) {
            return@withDownloadSlot DownloadHelper.downloadAudio(
                appContext, song, connections = 1, folder = folder, cacheOnly = true
            ) != null
        }
        val match = LocalAudioDuplicateMatcher.findMatchingLocalSong(candidates(), song, context = appContext)
        val path = match?.let { LocalAudioDuplicateMatcher.resolveLocalSongPath(appContext, it) }
            ?.takeIf { !mp3Only || isMp3AudioPath(it) }
        val ready = if (path != null) {
            song.copy(audioFilePath = path, thumbnailPath = song.thumbnailPath ?: match.albumArtUriString)
        } else {
            val connections = when {
                lowEnd -> 1
                single && slots.availablePermits == 2 -> 4
                else -> 2
            }
            transfer(song, connections, lookupTags = !needsIdentity, meter = meter) ?: return@withDownloadSlot false
        }
        currentCoroutineContext().ensureActive()
        val complete = ready.copy(isPermanentlyDownloaded = true, downloadTimestamp = System.currentTimeMillis())
        val filePath = requireNotNull(complete.audioFilePath)
        val parent = when {
            path != null -> "/Cloud/YouTube"
            filePath.startsWith("content://") -> "Music/PixelMusic"
            else -> File(filePath).parent.orEmpty()
        }
        ensureYoutubeSongInLibrary(complete, parent)
        localSongRepository.create(complete)
        playlistRepository.appendSongIfMissing(downloads, id)
        OfflineAudioResolver.recordDownload(id, filePath)
        if (single) PixelMusicNotificationManager.showSongDownloadSuccess(appContext, complete)
        true
    }

    private suspend fun fetchInfo(id: String): Song? = try {
        SongDataSource().getSongInfo(id).takeIf { it.youtubeId == id }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Timber.w(e, "Metadata unavailable for %s", id)
        null
    }

    private suspend fun transfer(song: Song, connections: Int, lookupTags: Boolean, meter: DownloadMeter?): Song? = coroutineScope {
        val details = async {
            if (lookupTags && (song.album.isNullOrBlank() || song.thumbnailHref.isBlank())) {
                song.fillMissing(withTimeoutOrNull(4_000L) { fetchInfo(song.youtubeId) })
            } else song
        }
        val cover = async {
            val url = song.thumbnailHref.ifBlank { details.await().thumbnailHref }
            DownloadHelper.downloadImage(appContext, url, song.youtubeId)
        }
        var metadata = song
        var image: File? = null
        val audioPath = DownloadHelper.downloadAudio(
            appContext, song, connections, folder, meter = meter,
        ) { file ->
            // Optional artwork should not keep the next song waiting on a slow image host.
            withTimeoutOrNull(1_200L) {
                metadata = details.await()
                image = cover.await()
            }
            DownloadHelper.withLowPriorityPostProcessing {
                embedAudioMetadata(file.absolutePath, metadata.title, metadata.artist,
                    metadata.album?.takeIf { it.isNotBlank() } ?: "YouTube Music", image)
            }
        }
        cover.cancel()
        details.cancel()
        audioPath?.let { metadata.copy(thumbnailPath = image?.path ?: song.thumbnailPath, audioFilePath = it) }
    }

    private fun embedAudioMetadata(
        audioPath: String,
        title: String,
        artist: String,
        album: String,
        thumbnailFile: File?
    ) {
        try {
            ParcelFileDescriptor.open(File(audioPath), ParcelFileDescriptor.MODE_READ_WRITE).use { fd ->
                val metadata = TagLib.getMetadata(fd.dup().detachFd(), readPictures = false)
                val propertyMap = HashMap(metadata?.propertyMap ?: emptyMap())
                if (title.isNotBlank()) propertyMap["TITLE"] = arrayOf(title)
                if (artist.isNotBlank()) propertyMap["ARTIST"] = arrayOf(artist)
                if (album.isNotBlank()) propertyMap["ALBUM"] = arrayOf(album)

                TagLib.savePropertyMap(fd.dup().detachFd(), propertyMap)

                if (thumbnailFile != null && thumbnailFile.exists()) {
                    val bytes = thumbnailFile.readBytes()
                    if (bytes.isNotEmpty()) {
                        val pic = Picture(
                            data = bytes,
                            description = "Front Cover",
                            pictureType = "Front Cover",
                            mimeType = "image/jpeg"
                        )
                        TagLib.savePictures(fd.dup().detachFd(), arrayOf(pic))
                    }
                }
            }
        } catch (e: Exception) {
            Timber.w(e, "Failed to embed TagLib metadata for %s", audioPath)
        }
    }

    private fun toUnifiedYoutubeSongId(youtubeId: String): Long =
        YouTubeIdUtils.toUnifiedYoutubeSongId(youtubeId)

    private fun toUnifiedYoutubeAlbumId(albumName: String): Long =
        YouTubeIdUtils.toUnifiedYoutubeAlbumId(albumName)

    private fun toUnifiedYoutubeArtistId(artistName: String): Long =
        YouTubeIdUtils.toUnifiedYoutubeArtistId(artistName)

    private fun parseYoutubeArtistNames(artistStr: String): List<String> {
        if (artistStr.isBlank()) return listOf("Unknown Artist")
        val parsed = artistStr
            .split(Regex("\\s*[,/&;+、•]\\s*|\\s+(?:feat\\.|ft\\.|vs)\\s+|\\s+and\\s+", RegexOption.IGNORE_CASE))
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
        return if (parsed.isEmpty()) listOf("Unknown Artist") else parsed
    }

    private suspend fun ensureYoutubeSongInLibrary(song: Song, parent: String) {
        val songId = toUnifiedYoutubeSongId(song.youtubeId)
        val title = song.title.ifBlank { "Downloaded Song" }
        val artist = song.artist.ifBlank { "Unknown Artist" }
        val artistNames = parseYoutubeArtistNames(artist)
        val primaryArtistName = artistNames.firstOrNull() ?: "Unknown Artist"
        val primaryArtistId = toUnifiedYoutubeArtistId(primaryArtistName)

        val artistsToInsert = artistNames.map { name ->
            com.unshoo.pixelmusic.data.database.ArtistEntity(
                id = toUnifiedYoutubeArtistId(name),
                name = name,
                trackCount = 0,
                imageUrl = null
            )
        }

        val crossRefsToInsert = artistNames.mapIndexed { index, name ->
            val artistId = toUnifiedYoutubeArtistId(name)
            com.unshoo.pixelmusic.data.database.SongArtistCrossRef(
                songId = songId,
                artistId = artistId,
                isPrimary = index == 0
            )
        }

        val albumName = song.album?.takeIf { it.isNotBlank() } ?: "YouTube Music"
        val albumId = toUnifiedYoutubeAlbumId(albumName)
        val albumToInsert = com.unshoo.pixelmusic.data.database.AlbumEntity(
            id = albumId,
            title = albumName,
            artistName = primaryArtistName,
            artistId = primaryArtistId,
            songCount = 0,
            dateAdded = System.currentTimeMillis(),
            year = 0,
            albumArtUriString = song.thumbnailPath ?: song.thumbnailHref
        )

        val artistsJson = try {
            val arr = org.json.JSONArray()
            artistNames.forEachIndexed { idx, name ->
                val obj = org.json.JSONObject()
                obj.put("id", toUnifiedYoutubeArtistId(name))
                obj.put("name", name)
                obj.put("primary", idx == 0)
                arr.put(obj)
            }
            arr.toString()
        } catch (e: Exception) {
            null
        }

        val durationMs = try {
            if (song.duration.contains(":")) {
                val parts = song.duration.split(":")
                when (parts.size) {
                    1 -> parts[0].toLong() * 1000L
                    2 -> (parts[0].toLong() * 60L + parts[1].toLong()) * 1000L
                    3 -> ((parts[0].toLong() * 3600L + parts[1].toLong() * 60L + parts[2].toLong())) * 1000L
                    else -> 0L
                }
            } else {
                (song.duration.toLongOrNull() ?: 0L) * 1000L
            }
        } catch (e: Exception) {
            0L
        }

        val songEntity = com.unshoo.pixelmusic.data.database.SongEntity(
            id = songId,
            title = title,
            artistName = artist,
            artistId = primaryArtistId,
            albumArtist = null,
            albumName = albumName,
            albumId = albumId,
            contentUriString = "youtube://${song.youtubeId}",
            albumArtUriString = song.thumbnailPath ?: song.thumbnailHref,
            duration = durationMs,
            genre = song.genre?.takeIf { it.isNotBlank() } ?: "YouTube Music",
            filePath = requireNotNull(song.audioFilePath),
            parentDirectoryPath = parent,
            isFavorite = false,
            lyrics = null,
            trackNumber = 0,
            year = 0,
            dateAdded = System.currentTimeMillis(),
            mimeType = when (song.audioFilePath.substringAfterLast('.', "").lowercase()) {
                "m4a", "mp4" -> "audio/mp4"
                "flac" -> "audio/flac"
                "mp3" -> "audio/mpeg"
                "ogg", "opus" -> "audio/ogg"
                else -> "audio/webm"
            },
            bitrate = null,
            sampleRate = null,
            telegramChatId = null,
            telegramFileId = null,
            artistsJson = artistsJson,
            sourceType = com.unshoo.pixelmusic.data.database.SourceType.YOUTUBE,
            albumBrowseId = song.albumBrowseId
        )

        musicDao.saveDownloadedSong(songEntity, albumToInsert, artistsToInsert, crossRefsToInsert)
    }
}

internal fun Song.fillMissing(fresh: Song?): Song {
    if (fresh == null || fresh.youtubeId != youtubeId) return this
    return copy(
        title = title.ifBlank { fresh.title },
        artist = artist.ifBlank { fresh.artist },
        duration = duration.ifBlank { fresh.duration },
        album = album?.takeIf { it.isNotBlank() } ?: fresh.album,
        albumBrowseId = albumBrowseId ?: fresh.albumBrowseId,
        thumbnailHref = thumbnailHref.ifBlank { fresh.thumbnailHref },
    )
}
