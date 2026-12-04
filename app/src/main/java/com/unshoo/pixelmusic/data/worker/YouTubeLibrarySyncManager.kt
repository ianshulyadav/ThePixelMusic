package com.unshoo.pixelmusic.data.worker

import android.content.Context
import com.unshoo.pixelmusic.data.database.AlbumEntity
import com.unshoo.pixelmusic.data.database.ArtistEntity
import com.unshoo.pixelmusic.data.database.FavoritesDao
import com.unshoo.pixelmusic.data.database.FavoritesEntity
import com.unshoo.pixelmusic.data.database.MusicDao
import com.unshoo.pixelmusic.data.remote.youtube.toNativeSong
import com.unshoo.pixelmusic.data.repository.MusicRepository
import com.unshoo.pixelmusic.data.preferences.UserPreferencesRepository
import com.unshoo.pixelmusic.data.stats.PlaybackStatsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import unshoo.ianshulyadav.pixelmusic.innertube.YouTube
import unshoo.ianshulyadav.pixelmusic.innertube.models.AlbumItem
import unshoo.ianshulyadav.pixelmusic.innertube.models.ArtistItem
import unshoo.ianshulyadav.pixelmusic.innertube.models.SongItem
import unshoo.ianshulyadav.pixelmusic.innertube.models.PlaylistItem
import com.unshoo.pixelmusic.data.model.youtube.PlaylistInfo
import com.unshoo.pixelmusic.data.remote.youtube.toYoutubeSong
import com.unshoo.pixelmusic.data.remote.youtube.YouTubeItemFilter
import com.unshoo.pixelmusic.data.repository.YouTubeLibraryPersistenceManager
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.absoluteValue
import com.unshoo.pixelmusic.utils.YouTubeIdUtils

import com.unshoo.pixelmusic.data.database.EngagementDao
import com.unshoo.pixelmusic.data.database.LibraryMembershipEntity

@Singleton
class YouTubeLibrarySyncManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val musicDao: MusicDao,
    private val favoritesDao: FavoritesDao,
    private val engagementDao: EngagementDao,
    private val musicRepository: MusicRepository,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val playbackStatsRepository: PlaybackStatsRepository,
    private val persistenceManager: YouTubeLibraryPersistenceManager,
    private val youtubeAlbumLibrary: com.unshoo.pixelmusic.data.repository.YouTubeAlbumLibrary
) {

    companion object {
        private const val LIKED_SONGS_PLAYLIST = "LM"
        private const val BROWSE_SUBSCRIPTIONS = "FEmusic_library_corpus_artists"
        private const val BROWSE_ALBUMS = "FEmusic_library_corpus_albums"
        private const val MIN_SYNC_INTERVAL_MS = 10 * 60 * 1000L
        // Maximum continuation pages per library category.
        // 50 pages × ~25 items/page ≈ 1250 items — covers virtually all libraries.
        private const val MAX_CONTINUATION_PAGES = 50
    }

    /** Outlives screens: a sync started from the sign-in screen must not die when it closes. */
    private val appScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.IO)

    /**
     * First sync right after signing in. BUGFIX (fresh install: no playlists after login): it ran
     * in the sign-in screen's viewModelScope, which is cancelled as soon as that screen closes,
     * so the playlist import was killed part-way. The first library request can also land before
     * the account identity (dataSyncId) is settled and come back empty; retry the playlists then.
     */
    fun syncAfterLogin() {
        val session = YouTube.currentPlaybackAuthState()
        appScope.launch {
            fun isCurrentSession(): Boolean {
                val current = YouTube.currentPlaybackAuthState()
                return current.cookie == session.cookie && current.dataSyncId == session.dataSyncId
            }
            if (!isCurrentSession()) return@launch
            syncNow(force = true)
            for (attempt in 1..3) {
                val count = runCatching { appDatabaseCountPlaylists() }.getOrDefault(0)
                if (count > 0) break
                delay(attempt * 3_000L)
                try {
                    syncMutex.withLock {
                        if (!isCurrentSession()) return@launch
                        syncLikedPlaylists(forceFull = true)
                    }
                } catch (e: Exception) {
                    if (e is kotlinx.coroutines.CancellationException) throw e
                    Timber.w(e, "YouTubeLibrarySyncManager: post-login playlist retry %d failed", attempt)
                }
            }
        }
    }

    private suspend fun appDatabaseCountPlaylists(): Int =
        com.unshoo.pixelmusic.data.database.youtube.AppDatabase.getInstance(context)
            .playlistRepository().getAllInfo()
            .count { !it.id.startsWith("LM") && !it.isDownloadedPlaylist }

    private val syncMutex = Mutex()
    @Volatile private var lastSuccessfulSyncAtMs: Long = 0L

    suspend fun syncNow(force: Boolean = false) = withContext(Dispatchers.IO) {
        val lastTimestamp = userPreferencesRepository.getLastSyncTimestamp()
        val now = System.currentTimeMillis()
        // BUGFIX: was 6 hours, so playlists edited in YouTube Music took hours to show up here.
        if (!force && now - lastTimestamp < MIN_SYNC_INTERVAL_MS) {
            return@withContext
        }

        syncMutex.withLock {
            val lockedNow = System.currentTimeMillis()
            if (!force && lockedNow - userPreferencesRepository.getLastSyncTimestamp() < MIN_SYNC_INTERVAL_MS) {
                return@withLock
            }
            if (!YouTube.hasLoginCookie()) {
                return@withLock
            }
            val syncPlaylistsAndLikes = userPreferencesRepository.youtubeSyncPlaylistsAndLikesFlow.first()
            if (!syncPlaylistsAndLikes && !force) {
                return@withLock
            }
            // Bug 7 fix: reduced from 2500ms to 150ms. The long delay was causing
            // unnecessary latency on every automatic sync when the app is in the foreground.
            if (!force) {
                delay(150L)
            }
            try {
                syncLikedAlbums()
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                Timber.w(e, "YouTubeLibrarySyncManager: syncLikedAlbums failed")
            }
            try {
                syncLikedSongs()
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                Timber.w(e, "YouTubeLibrarySyncManager: syncLikedSongs failed")
            }
            try {
                syncSubscribedArtists()
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                Timber.w(e, "YouTubeLibrarySyncManager: syncSubscribedArtists failed")
            }
            try {
                syncLikedPlaylists()
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                Timber.w(e, "YouTubeLibrarySyncManager: syncLikedPlaylists failed")
            }
            try {
                syncListeningHistory()
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                Timber.w(e, "YouTubeLibrarySyncManager: syncListeningHistory failed")
            }
            userPreferencesRepository.setLastSyncTimestamp(System.currentTimeMillis())
        }
    }

    suspend fun syncSubscribedArtists(forceFull: Boolean = false) {
        val allArtistItems = mutableListOf<ArtistItem>()

        val firstPage = YouTube.library(BROWSE_SUBSCRIPTIONS).getOrNull() ?: return
        allArtistItems += firstPage.items.filterIsInstance<ArtistItem>()

        val existingSubscribedIds = userPreferencesRepository.subscribedArtistIdsFlow.first()
        val firstPageIds = allArtistItems.map { ytArtistIdFromChannelId(it.id) }
        val existingInDb = musicDao.getArtistsByIds(firstPageIds).associateBy { it.id }
        val allFirstPageKnown = !forceFull && existingSubscribedIds.isNotEmpty() &&
            allArtistItems.isNotEmpty() &&
            allArtistItems.all { (it.id in existingSubscribedIds) || (ytArtistIdFromChannelId(it.id).toString() in existingSubscribedIds) } &&
            firstPageIds.all { it in existingInDb }

        if (!allFirstPageKnown) {
            var pages = 0
            var continuation = firstPage.continuation
            while (continuation != null && pages < MAX_CONTINUATION_PAGES) {
                yield()
                val next = YouTube.libraryContinuation(continuation).getOrNull() ?: break
                val newItems = next.items.filterIsInstance<ArtistItem>()
                allArtistItems += newItems
                continuation = next.continuation
                pages++
                delay(30L)
            }
        }

        if (allArtistItems.isEmpty()) return

        val memberships = mutableListOf<LibraryMembershipEntity>()
        val entities = allArtistItems.mapNotNull { item ->
            val id = ytArtistIdFromChannelId(item.id)
            memberships.add(LibraryMembershipEntity(songKey = "artist_$id", firstPlayedTimestamp = System.currentTimeMillis()))
            ArtistEntity(
                id = id,
                name = item.title,
                trackCount = 0,
                imageUrl = item.thumbnail,
                channelId = item.id
            )
        }
        musicDao.insertArtists(entities)
        engagementDao.insertLibraryMemberships(memberships)
        val subscribedIds = existingSubscribedIds + entities.mapNotNull { it.channelId }.toSet() + entities.map { it.id.toString() }
        userPreferencesRepository.setSubscribedArtistIds(subscribedIds)
    }

    suspend fun syncLikedAlbums(forceFull: Boolean = false) = youtubeAlbumLibrary.sync(forceFull)

    suspend fun syncLikedSongs(forceFull: Boolean = false) = withContext(Dispatchers.IO) {
        val firstPage = YouTube.playlist(LIKED_SONGS_PLAYLIST).getOrNull() ?: return@withContext
        val allSongItems = mutableListOf<SongItem>()
        allSongItems += firstPage.songs

        val existingFavorites = favoritesDao.getFavoriteSongIdsOnce().toSet()
        val firstPageIds = firstPage.songs.mapNotNull { it.id?.let(::ytSongId) }

        // Parse total count from header if present (e.g. "125 songs")
        val totalCount = firstPage.playlist.songCountText
            ?.split(" ")?.firstOrNull()
            ?.filter { it.isDigit() }?.toIntOrNull()

        // Unlikes check: if YouTube reported fewer liked songs than we have locally,
        // songs were removed/unliked -> full sync required to reconcile local DB.
        val unlikesDetected = totalCount != null && totalCount < existingFavorites.size
        val shouldDoFull = forceFull || unlikesDetected

        if (!shouldDoFull && existingFavorites.isNotEmpty() && firstPageIds.isNotEmpty()) {
            // If top items are already known and count didn't drop, nothing was added or unliked!
            if (firstPageIds.first() in existingFavorites && firstPageIds.take(5).all { it in existingFavorites }) {
                Timber.d("YouTubeLibrarySyncManager: Liked songs top boundary unchanged. Skipping sync.")
                return@withContext
            }

            // New items added: page until we hit the known boundary of existing favorite IDs
            var pages = 0
            var continuation = firstPage.songsContinuation
            var consecutiveHits = 0
            val boundaryThreshold = 3

            while (continuation != null && pages < MAX_CONTINUATION_PAGES) {
                yield()
                val next = YouTube.playlistContinuation(continuation).getOrNull() ?: break
                allSongItems += next.songs
                continuation = next.continuation
                pages++

                val nextIds = next.songs.mapNotNull { it.id?.let(::ytSongId) }
                for (id in nextIds) {
                    if (id in existingFavorites) {
                        consecutiveHits++
                        if (consecutiveHits >= boundaryThreshold) {
                            continuation = null // Stop pagination
                            break
                        }
                    } else {
                        consecutiveHits = 0
                    }
                }
                delay(30L)
            }
        } else {
            // Full sync: fetch all pages
            var pages = 0
            var continuation = firstPage.songsContinuation
            while (continuation != null && pages < MAX_CONTINUATION_PAGES) {
                yield()
                val next = YouTube.playlistContinuation(continuation).getOrNull() ?: break
                allSongItems += next.songs
                continuation = next.continuation
                pages++
                delay(30L)
            }
            if (continuation != null && shouldDoFull) return@withContext
        }

        if (allSongItems.isEmpty()) return@withContext
        val nativeSongs = allSongItems.map { it.toNativeSong() }
        persistenceManager.persistLikes(nativeSongs, isFullSync = shouldDoFull)
    }

    private suspend fun syncListeningHistory() {
        val historyPage = YouTube.musicHistory().getOrNull() ?: return
        val allSongs = mutableListOf<SongItem>()
        historyPage.sections?.forEach { section ->
            allSongs += section.songs
        }
        if (allSongs.isEmpty()) return

        val nativeSongs = allSongs.map { it.toNativeSong() }
        musicRepository.insertYoutubeSongs(nativeSongs)
    }

    private val playlistSyncMutex = Mutex()
    private val playlistMembershipMutex = Mutex()

    suspend fun <T> withPlaylistMembershipMutation(block: suspend () -> T): T =
        withContext(Dispatchers.IO) { playlistMembershipMutex.withLock { block() } }

    private val playlistMembershipChanges by lazy {
        context.getSharedPreferences("youtube_playlist_membership_changes", Context.MODE_PRIVATE)
    }

    private fun playlistMutationKey(id: String): String {
        return "${playlistAccountKey()}:${id.removePrefix("VL")}"
    }

    private fun playlistAccountKey(): String = YouTube.currentPlaybackAuthState().let { it.dataSyncId ?: it.fingerprint }

    fun recordPlaylistMembershipChange(id: String, saved: Boolean) {
        val expires = System.currentTimeMillis() + 15 * 60_000L
        playlistMembershipChanges.edit().putLong(playlistMutationKey(id), if (saved) expires else -expires).apply()
    }

    private fun pendingPlaylistMembership(id: String): Boolean? {
        val key = playlistMutationKey(id)
        val value = playlistMembershipChanges.getLong(key, 0L)
        if (value == 0L) return null
        val saved = value > 0
        if (kotlin.math.abs(value) <= System.currentTimeMillis()) {
            playlistMembershipChanges.edit().remove(key).apply()
            return null
        }
        return saved
    }

    /** Returns whether membership changed, or null when reconciliation could not finish. */
    suspend fun syncLikedPlaylists(forceFull: Boolean = false): Boolean? = withContext(Dispatchers.IO) {
        playlistSyncMutex.withLock { syncPlaylistMembership(forceFull) }
    }

    private suspend fun syncPlaylistMembership(forceFull: Boolean): Boolean? {
        val account = playlistAccountKey()
        val allPlaylists = mutableListOf<PlaylistItem>()

        val firstPage = YouTube.library("FEmusic_liked_playlists").getOrNull()?.takeIf { it.recognized } ?: return null
        allPlaylists += firstPage.items.filterIsInstance<PlaylistItem>().filter {
            YouTubeItemFilter.isMusicPlaylist(it.title, it.id)
        }

        val appDatabase = com.unshoo.pixelmusic.data.database.youtube.AppDatabase.getInstance(context)
        val playlistRepo = appDatabase.playlistRepository()

        val listingComplete = collectPlaylistPages(firstPage.continuation, MAX_CONTINUATION_PAGES) { token ->
            YouTube.libraryContinuation(token).mapCatching { next ->
                check(next.recognized)
                allPlaylists += next.items.filterIsInstance<PlaylistItem>().filter {
                    YouTubeItemFilter.isMusicPlaylist(it.title, it.id)
                }
                next.continuation
            }
        }
        val remoteIds = allPlaylists.mapTo(HashSet()) { it.id.removePrefix("VL") }
        val existingPlaylists = playlistRepo.getAllInfo().associateBy { it.id }
        var changed = false
        var complete = listingComplete
        for (existing in existingPlaylists.values) {
            val id = existing.id.removePrefix("VL")
            if (listingComplete && !existing.isDownloadedPlaylist && !id.startsWith("LM") && id != "liked_songs" && id !in remoteIds) {
                playlistMembershipMutex.withLock {
                    if (account != playlistAccountKey()) return null
                    if (pendingPlaylistMembership(id) != true) {
                        if (persistenceManager.deletePlaylist(existing.id)) changed = true else complete = false
                    }
                }
            }
        }

        for (item in allPlaylists.distinctBy { it.id.removePrefix("VL") }) {
            yield()
            if (account != playlistAccountKey()) return null
            val id = item.id.removePrefix("VL")
            if (pendingPlaylistMembership(id) == false) continue
            val existing = existingPlaylists[id] ?: existingPlaylists["VL$id"]

            // Fetch page 1 to check signature and grab latest metadata
            val page1Result = YouTube.playlist(item.id).getOrNull()
            if (page1Result == null) {
                complete = false
                continue
            }

            val page1Songs = page1Result.songs
            val firstContinuation = page1Result.songsContinuation ?: page1Result.continuation
            val reportedCount = sequenceOf(page1Result.playlist.songCountText, item.songCountText)
                .mapNotNull { it?.substringBefore(' ')?.filter(Char::isDigit)?.toIntOrNull() }
                .firstOrNull() ?: if (firstContinuation == null) page1Songs.size else 0
            val existingIds = existing?.let { playlistRepo.getOrderedSongIds(it.id) }.orEmpty()
            val page1Matches = existing != null && reportedCount == existingIds.size &&
                page1Songs.isNotEmpty() && page1Songs.size <= existingIds.size &&
                page1Songs.indices.all { page1Songs[it].id == existingIds[it] }

            // Prefer the playlist detail header thumbnail (freshest after edits on YouTube Music),
            // then the library card thumbnail, then the first track's artwork if self-made/coverless.
            val coverSource = page1Result.playlist.thumbnail?.takeIf { it.isNotBlank() }
                ?: item.thumbnail?.takeIf { it.isNotBlank() }
                ?: page1Songs.firstOrNull { !it.thumbnail.isNullOrBlank() }?.thumbnail
            val highQualityCover = com.unshoo.pixelmusic.data.remote.youtube.upgradeThumbnailUrlToHighQuality(
                coverSource
            )?.takeIf { it.isNotBlank() } ?: ""

            val info = PlaylistInfo(
                id = existing?.id ?: id,
                title = item.title,
                coverHref = highQualityCover,
                coverPath = existing?.coverPath,
                lastSyncSongCount = reportedCount.takeIf { it > 0 } ?: page1Songs.size,
                lastSyncTimestamp = System.currentTimeMillis()
            )

            if (!forceFull && page1Matches) {
                Timber.d("YouTubeLibrarySyncManager: Playlist '%s' unchanged (signature & count match). Skipping.", item.title)
                if (existing != info.copy(lastSyncTimestamp = existing.lastSyncTimestamp)) {
                    playlistMembershipMutex.withLock {
                        if (account != playlistAccountKey()) return null
                        if (pendingPlaylistMembership(id) != false) {
                            playlistRepo.insertPlaylist(info)
                            changed = true
                        }
                    }
                }
                continue
            }

            // Songs changed, added, removed, or reordered: page all songs
            val songs = page1Songs.mapTo(ArrayList()) { it.toYoutubeSong() }
            val tracksComplete = collectPlaylistPages(firstContinuation, MAX_CONTINUATION_PAGES) { token ->
                YouTube.playlistContinuation(token).map { next ->
                    next.songs.mapTo(songs) { it.toYoutubeSong() }
                    next.continuation
                }
            }
            if (!tracksComplete) {
                complete = false
                continue
            }
            if (!forceFull && existing != null && existingIds.size == songs.size &&
                songs.indices.all { songs[it].youtubeId == existingIds[it] }
            ) {
                val metadata = info.copy(lastSyncSongCount = songs.size, lastSyncTimestamp = existing.lastSyncTimestamp)
                if (metadata != existing) {
                    playlistMembershipMutex.withLock {
                        if (account != playlistAccountKey()) return null
                        if (pendingPlaylistMembership(id) != false) {
                            playlistRepo.insertPlaylist(metadata)
                            changed = true
                        }
                    }
                }
                continue
            }
            playlistMembershipMutex.withLock {
                if (account != playlistAccountKey()) return null
                if (pendingPlaylistMembership(id) != false) {
                    if (persistenceManager.persistPlaylist(info, songs)) changed = true else complete = false
                }
            }
            delay(50L)
        }
        return if (complete) changed else null
    }

    private fun ytSongId(youtubeId: String): Long =
        YouTubeIdUtils.toUnifiedYoutubeSongId(youtubeId)

    private fun ytAlbumId(name: String): Long =
        YouTubeIdUtils.toUnifiedYoutubeAlbumId(name)

    private fun ytArtistId(name: String): Long =
        YouTubeIdUtils.toUnifiedYoutubeArtistId(name)

    /**
     * Bug 1+8 fix: derives a stable Long ID from the YouTube channel ID string
     * rather than from the artist's display name. Prevents duplicate rows when a
     * channel is renamed and avoids collisions between differently-named artists
     * that happen to share the same hash.
     *
     * Falls back to the name-based hash only if the channelId is blank (should
     * not happen in practice but keeps the function total).
     */
    private fun ytArtistIdFromChannelId(channelId: String): Long {
        if (channelId.isBlank()) return ytArtistId(channelId)
        return -(17_000_000_000_000L + channelId.hashCode().toLong().absoluteValue)
    }
}

/** A partial traversal can add observations, but cannot establish that a playlist or track was removed. */
internal suspend fun collectPlaylistPages(
    firstToken: String?,
    limit: Int,
    fetchNext: suspend (String) -> Result<String?>,
): Boolean {
    var token = firstToken
    val seen = HashSet<String>()
    while (!token.isNullOrBlank()) {
        if (seen.size >= limit || !seen.add(token)) return false
        yield()
        token = fetchNext(token).getOrElse { error ->
            if (error is kotlinx.coroutines.CancellationException) throw error
            return false
        }
    }
    return true
}
