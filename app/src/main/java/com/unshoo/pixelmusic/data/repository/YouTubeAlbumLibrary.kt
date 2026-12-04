package com.unshoo.pixelmusic.data.repository

import android.content.Context
import com.unshoo.pixelmusic.data.database.AlbumEntity
import com.unshoo.pixelmusic.data.database.EngagementDao
import com.unshoo.pixelmusic.data.database.LibraryMembershipEntity
import com.unshoo.pixelmusic.data.database.MusicDao
import com.unshoo.pixelmusic.data.database.toAlbum
import com.unshoo.pixelmusic.data.model.Album
import com.unshoo.pixelmusic.data.preferences.UserPreferencesRepository
import com.unshoo.pixelmusic.data.remote.youtube.toNativeSong
import com.unshoo.pixelmusic.presentation.viewmodel.AlbumIdMapper
import com.unshoo.pixelmusic.utils.YouTubeIdUtils
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import timber.log.Timber
import unshoo.ianshulyadav.pixelmusic.innertube.YouTube
import unshoo.ianshulyadav.pixelmusic.innertube.models.AlbumItem
import unshoo.ianshulyadav.pixelmusic.innertube.pages.AlbumPage
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class YouTubeAlbumLibrary @Inject constructor(
    @ApplicationContext private val context: Context,
    private val musicRepository: MusicRepository,
    private val musicDao: MusicDao,
    private val engagementDao: EngagementDao,
    private val preferences: UserPreferencesRepository
) {
    private val mutex = Mutex()
    private val changes = context.getSharedPreferences("youtube_album_membership_changes", Context.MODE_PRIVATE)

    suspend fun toggleSaved(browseId: String) = withContext(Dispatchers.IO) {
        mutex.withLock { saveLocked(browseId, browseId !in preferences.likedAlbumIdsFlow.first()) }
    }

    suspend fun setSaved(browseId: String, saved: Boolean) = withContext(Dispatchers.IO) {
        mutex.withLock { saveLocked(browseId, saved) }
    }

    private suspend fun saveLocked(browseId: String, saved: Boolean) {
        val account = accountKey()
        val existingPlaylistId = AlbumIdMapper.getPlaylistId(context, browseId)
        val page = if (saved || existingPlaylistId == null) {
            YouTube.album(browseId, withSongs = saved, requireComplete = true).getOrThrow()
        } else null
        check(account == accountKey()) { "YouTube account changed" }
        if (YouTube.hasLoginCookie()) {
            val playlistId = (page?.album?.playlistId ?: requireNotNull(existingPlaylistId)).removePrefix("VL")
            YouTube.likePlaylist(playlistId, saved).getOrThrow()
            val deadline = System.currentTimeMillis() + 15 * 60_000L
            changes.edit().putLong("$account:$browseId", if (saved) deadline else -deadline).apply()
        }
        if (saved) persist(requireNotNull(page)) else removeMembership(browseId)
        preferences.setLikedAlbum(browseId, saved)
    }

    suspend fun sync(forceFull: Boolean = false) = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (!YouTube.hasLoginCookie()) return@withLock
            val account = accountKey()
            val first = YouTube.library("FEmusic_library_corpus_albums").getOrNull()?.takeIf { it.recognized } ?: return@withLock
            val albums = first.items.filterIsInstance<AlbumItem>().toMutableList()
            val seen = hashSetOf<String>()
            var next = first.continuation
            while (next != null && seen.size < 50 && seen.add(next)) {
                val page = YouTube.libraryContinuation(next).getOrNull()?.takeIf { it.recognized } ?: break
                albums += page.items.filterIsInstance<AlbumItem>()
                next = page.continuation
            }
            if (account != accountKey()) return@withLock

            val oldLikes = preferences.likedAlbumIdsFlow.first()
            val now = System.currentTimeMillis()
            val remoteIds = albums.mapTo(hashSetOf()) { it.browseId }
            val accepted = albums.distinctBy { it.browseId }.filter { changes.getLong("$account:${it.browseId}", 0L) >= -now }
            val knownAlbums = musicDao.getAllAlbumsList().associateBy { it.id }
            for (album in accepted) {
                if (account != accountKey()) return@withLock
                val known = knownAlbums[albumId(album.browseId)]
                if (!forceFull && album.browseId in oldLikes && known != null && known.songCount > 0 &&
                    AlbumIdMapper.getPlaylistId(context, album.browseId) != null
                ) continue
                try {
                    val details = YouTube.album(album.browseId, requireComplete = true).getOrThrow()
                    if (account != accountKey()) return@withLock
                    persist(details)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Timber.w(e, "Could not sync YouTube Music album %s", album.browseId)
                }
            }
            val removed = if (next == null) oldLikes.filter {
                it.toLongOrNull() == null && it !in remoteIds && changes.getLong("$account:$it", 0L) <= now
            }.toSet() else emptySet()
            removed.forEach { removeMembership(it) }
            preferences.setLikedAlbumIds((oldLikes - removed) + accepted.map { it.browseId })
        }
    }

    internal suspend fun recommendations(): List<Album> = coroutineScope {
        if (!YouTube.hasLoginCookie()) return@coroutineScope emptyList()
        val account = accountKey()
        val liked = preferences.likedAlbumIdsFlow.first()
        val candidates = YouTube.home().getOrNull()?.sections.orEmpty().flatMap { it.items }
            .filterIsInstance<AlbumItem>().distinctBy { it.browseId }
            .filterNot { it.browseId in liked }.take(16)
        candidates.chunked(4).flatMap { batch ->
            batch.map { candidate -> async {
                val result = YouTube.album(candidate.browseId, requireComplete = true)
                result.exceptionOrNull()?.let { if (it is CancellationException) throw it }
                val page = result.getOrNull() ?: return@async null
                if (account != accountKey()) return@async null
                val card = buildAlbum(page)
                AlbumIdMapper.putMapping(context, card.id, page.album.browseId, page.album.playlistId)
                card.toAlbum()
            } }.mapNotNull { it.await() }
        }.distinctBy { it.id }
    }

    private fun accountKey(): String = YouTube.currentPlaybackAuthState().let { it.dataSyncId ?: it.fingerprint }

    private fun albumId(browseId: String): Long = YouTubeIdUtils.toCatalogYoutubeAlbumId(browseId)

    private fun buildAlbum(page: AlbumPage): AlbumEntity {
        val item = page.album
        val artist = item.artists?.joinToString { it.name }.orEmpty().ifBlank { "Unknown Artist" }
        return AlbumEntity(
            id = albumId(item.browseId), title = item.title, artistName = artist,
            artistId = YouTubeIdUtils.toUnifiedYoutubeArtistId(item.artists?.firstOrNull()?.name ?: artist),
            albumArtUriString = item.thumbnail, songCount = page.songs.size,
            dateAdded = System.currentTimeMillis(), year = item.year ?: 0
        )
    }

    private suspend fun persist(page: AlbumPage) {
        val album = buildAlbum(page)
        val browseId = page.album.browseId
        val songs = page.songs.mapIndexed { index, song ->
            song.toNativeSong().copy(albumId = album.id, album = album.title, albumBrowseId = browseId, trackNumber = index + 1)
        }
        musicRepository.insertYoutubeSongs(songs)
        musicDao.insertAlbums(listOf(album))
        val legacyAlbumId = YouTubeIdUtils.toUnifiedYoutubeAlbumId(album.title)
        if (legacyAlbumId != album.id && AlbumIdMapper.getBrowseId(context, legacyAlbumId) == browseId) {
            engagementDao.deleteLibraryMembershipByKey("album_$legacyAlbumId")
        }
        AlbumIdMapper.putMapping(context, album.id, browseId, page.album.playlistId)
        val timestamp = System.currentTimeMillis()
        engagementDao.insertLibraryMemberships(listOf(
            LibraryMembershipEntity("album_${album.id}", timestamp),
            LibraryMembershipEntity("saved_album_$browseId", timestamp)
        ))
    }

    private suspend fun removeMembership(browseId: String) {
        engagementDao.deleteLibraryMembershipByKey("saved_album_$browseId")
        val id = AlbumIdMapper.getAlbumId(context, browseId) ?: return
        engagementDao.deleteLibraryMembershipByKey("album_$id")
    }
}
