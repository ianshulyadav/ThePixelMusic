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
import com.unshoo.pixelmusic.data.remote.youtube.upgradeThumbnailUrlToHighQuality
import com.unshoo.pixelmusic.presentation.viewmodel.AlbumIdMapper
import com.unshoo.pixelmusic.utils.YouTubeIdUtils
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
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
            val listed = YouTube.library("FEmusic_liked_albums").getOrThrowIfCancelled()?.takeIf { it.recognized }
            val first = listed?.takeIf { it.items.any { item -> item is AlbumItem } || it.continuation != null }
                ?: YouTube.library("FEmusic_library_corpus_albums").getOrThrowIfCancelled()?.takeIf { it.recognized }
                ?: listed ?: return@withLock
            val albums = first.items.filterIsInstance<AlbumItem>().toMutableList()
            val seen = hashSetOf<String>()
            var next = first.continuation
            while (next != null && seen.size < 50 && seen.add(next)) {
                val page = YouTube.libraryContinuation(next).getOrThrowIfCancelled()?.takeIf { it.recognized } ?: break
                albums += page.items.filterIsInstance<AlbumItem>()
                next = page.continuation
            }
            if (account != accountKey()) return@withLock

            val oldLikes = preferences.likedAlbumIdsFlow.first()
            val now = System.currentTimeMillis()
            val remoteIds = albums.mapTo(hashSetOf()) { it.browseId }
            val accepted = albums.distinctBy { it.browseId }.filter { changes.getLong("$account:${it.browseId}", 0L) >= -now }
            val knownAlbums = musicDao.getAllAlbumsList().associateBy { it.id }
            val missingCards = accepted.filter { albumId(it.browseId) !in knownAlbums }
            accepted.forEach { item ->
                val playlistId = AlbumIdMapper.getPlaylistId(context, item.browseId) ?: item.playlistId
                AlbumIdMapper.putMapping(context, albumId(item.browseId), item.browseId, playlistId)
            }
            if (accepted.isNotEmpty()) {
                engagementDao.insertLibraryMemberships(accepted.flatMap { item -> albumMemberships(item.browseId, now) })
            }
            if (missingCards.isNotEmpty()) musicDao.insertAlbums(missingCards.map { buildAlbum(it) })
            val removed = if (next == null) oldLikes.filter {
                it.toLongOrNull() == null && it !in remoteIds && changes.getLong("$account:$it", 0L) <= now
            }.toSet() else emptySet()
            removed.forEach { removeMembership(it) }
            preferences.setLikedAlbumIds((oldLikes - removed) + accepted.map { it.browseId })
            for (album in accepted) {
                if (account != accountKey()) return@withLock
                val known = knownAlbums[albumId(album.browseId)]
                if (!forceFull && album.browseId in oldLikes && known != null && known.songCount > 0 &&
                    AlbumIdMapper.getPlaylistId(context, album.browseId) != null
                ) continue
                try {
                    val details = YouTube.album(album.browseId, requireComplete = true, listing = album).getOrThrow()
                    if (account != accountKey()) return@withLock
                    if (details.songs.isNotEmpty()) persist(details)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Timber.w(e, "Could not sync YouTube Music album %s", album.browseId)
                }
            }
        }
    }

    internal fun recommendations(forceRefresh: Boolean) = flow<List<Album>> {
        if (!YouTube.hasLoginCookie()) return@flow
        val account = accountKey()
        val liked = preferences.likedAlbumIdsFlow.first()
        val candidates = linkedMapOf<String, AlbumItem>()
        var home = YouTube.home(forceRefresh = forceRefresh).getOrThrowIfCancelled()
        for (index in 0 until 3) {
            home?.sections.orEmpty().flatMap { it.items }.filterIsInstance<AlbumItem>()
                .filterNot { it.browseId in liked }.forEach { candidates.putIfAbsent(it.browseId, it) }
            if (candidates.size >= 12 || index == 2) break
            val next = home?.continuation ?: break
            home = YouTube.home(continuation = next).getOrThrowIfCancelled()
        }
        if (candidates.isEmpty()) {
            YouTube.newReleaseAlbums().getOrThrowIfCancelled().orEmpty()
                .filterNot { it.browseId in liked }.forEach { candidates.putIfAbsent(it.browseId, it) }
        }
        if (account != accountKey()) return@flow
        val cards = candidates.values.take(16).associateTo(linkedMapOf()) { item ->
            val card = buildAlbum(item).toAlbum()
            AlbumIdMapper.putMapping(context, card.id, item.browseId, item.playlistId)
            item.browseId to card
        }
        emit(cards.values.toList())
        for (batch in candidates.values.take(16).chunked(4)) {
            val details = coroutineScope {
                batch.map { item -> async {
                    YouTube.album(item.browseId, requireComplete = true, listing = item).getOrThrowIfCancelled()
                } }.mapNotNull { it.await() }
            }
            if (account != accountKey()) return@flow
            details.forEach { page ->
                val card = buildAlbum(page.album, page.songs.size).toAlbum()
                AlbumIdMapper.putMapping(context, card.id, page.album.browseId, page.album.playlistId)
                cards[page.album.browseId] = card
            }
            if (details.isNotEmpty()) emit(cards.values.toList())
        }
    }

    private fun <T> Result<T>.getOrThrowIfCancelled(): T? {
        exceptionOrNull()?.let { if (it is CancellationException) throw it }
        return getOrNull()
    }

    private fun accountKey(): String = YouTube.currentPlaybackAuthState().let { it.dataSyncId ?: it.fingerprint }

    private fun albumId(browseId: String): Long = YouTubeIdUtils.toCatalogYoutubeAlbumId(browseId)

    private fun buildAlbum(item: AlbumItem, songCount: Int = 0): AlbumEntity {
        val artist = item.artists?.joinToString { it.name }.orEmpty().ifBlank { "Unknown Artist" }
        return AlbumEntity(
            id = albumId(item.browseId), title = item.title, artistName = artist,
            artistId = YouTubeIdUtils.toUnifiedYoutubeArtistId(item.artists?.firstOrNull()?.name ?: artist),
            albumArtUriString = upgradeThumbnailUrlToHighQuality(item.thumbnail), songCount = songCount,
            dateAdded = System.currentTimeMillis(), year = item.year ?: 0
        )
    }

    private suspend fun persist(page: AlbumPage) {
        val album = buildAlbum(page.album, page.songs.size)
        val browseId = page.album.browseId
        val songs = page.songs.mapIndexed { index, song ->
            song.toNativeSong().copy(albumId = album.id, album = album.title, albumBrowseId = browseId, trackNumber = index + 1)
        }
        AlbumIdMapper.putMapping(context, album.id, browseId, page.album.playlistId)
        engagementDao.insertLibraryMemberships(albumMemberships(browseId, System.currentTimeMillis()))
        musicRepository.insertYoutubeSongs(songs)
        musicDao.insertAlbums(listOf(album))
        val legacyAlbumId = YouTubeIdUtils.toUnifiedYoutubeAlbumId(album.title)
        if (legacyAlbumId != album.id && AlbumIdMapper.getBrowseId(context, legacyAlbumId) == browseId) {
            engagementDao.deleteLibraryMembershipByKey("album_$legacyAlbumId")
        }
    }

    private fun albumMemberships(browseId: String, timestamp: Long) = listOf(
        LibraryMembershipEntity("album_${albumId(browseId)}", timestamp),
        LibraryMembershipEntity("saved_album_$browseId", timestamp),
    )

    private suspend fun removeMembership(browseId: String) {
        engagementDao.deleteLibraryMembershipByKey("saved_album_$browseId")
        val id = AlbumIdMapper.getAlbumId(context, browseId) ?: return
        engagementDao.deleteLibraryMembershipByKey("album_$id")
    }
}
