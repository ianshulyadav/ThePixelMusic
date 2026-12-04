package com.unshoo.pixelmusic.presentation.viewmodel

import android.util.LruCache
import com.unshoo.pixelmusic.data.model.Album
import com.unshoo.pixelmusic.data.model.Artist
import com.unshoo.pixelmusic.data.model.Playlist
import com.unshoo.pixelmusic.data.model.SearchFilterType
import com.unshoo.pixelmusic.data.model.SearchHistoryItem
import com.unshoo.pixelmusic.data.model.SearchResultItem
import com.unshoo.pixelmusic.data.remote.youtube.YouTubeMusicSearch
import unshoo.ianshulyadav.pixelmusic.innertube.models.SearchEndpoint
import com.unshoo.pixelmusic.data.remote.youtube.toNativeSong
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import unshoo.ianshulyadav.pixelmusic.innertube.YouTube
import unshoo.ianshulyadav.pixelmusic.innertube.models.AlbumItem
import unshoo.ianshulyadav.pixelmusic.innertube.models.ArtistItem
import unshoo.ianshulyadav.pixelmusic.innertube.models.PlaylistItem
import unshoo.ianshulyadav.pixelmusic.innertube.models.SongItem
import unshoo.ianshulyadav.pixelmusic.innertube.models.YTItem
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.FlowPreview

import com.unshoo.pixelmusic.data.preferences.UserPreferencesRepository
import com.unshoo.pixelmusic.data.preferences.SearchSource
import com.unshoo.pixelmusic.utils.ContentFilterUtils
import com.unshoo.pixelmusic.data.repository.MusicRepository
import kotlinx.coroutines.flow.first

@Singleton
class SearchStateHolder @Inject constructor(
    @param:dagger.hilt.android.qualifiers.ApplicationContext private val appContext: android.content.Context,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val musicRepository: MusicRepository
) {
    companion object {
        const val SEARCH_DEBOUNCE_MS = 150L
        const val SEARCH_CACHE_SIZE = 150
        val albumIdMap = java.util.concurrent.ConcurrentHashMap<Long, String>()
    }

    private val searchResultCache = LruCache<String, ImmutableList<SearchResultItem>>(SEARCH_CACHE_SIZE)
    private val youtubePageCache = LruCache<String, CachedYoutubePage>(SEARCH_CACHE_SIZE)

    private data class CachedYoutubePage(
        val items: ImmutableList<SearchResultItem>,
        val continuations: List<String>,
        val moreSearches: List<SearchEndpoint>,
    )

    private data class SearchRequest(val query: String, val requestId: Long)

    private val _searchResults = MutableStateFlow<ImmutableList<SearchResultItem>>(persistentListOf())
    val searchResults = _searchResults.asStateFlow()

    private val _selectedSearchFilter = MutableStateFlow(SearchFilterType.ALL)
    val selectedSearchFilter = _selectedSearchFilter.asStateFlow()

    private val _searchHistory = MutableStateFlow<ImmutableList<SearchHistoryItem>>(persistentListOf())
    val searchHistory = _searchHistory.asStateFlow()

    private val searchRequests = MutableSharedFlow<SearchRequest>(
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    private val latestSearchRequestId = AtomicLong(0L)

    private val _isSearching = MutableStateFlow(false)
    val isSearching = _isSearching.asStateFlow()

    private var scope: CoroutineScope? = null
    private var searchJob: Job? = null
    private var accountJob: Job? = null

    private data class SearchCursor(
        val requestId: Long,
        val filter: SearchFilterType,
        val hideVideos: Boolean,
        val tokens: List<String>,
        val moreSearches: List<SearchEndpoint>,
        val accountKey: String?,
    ) {
        val hasMore: Boolean get() = tokens.isNotEmpty() || moreSearches.isNotEmpty()
    }

    private var activeSearchQuery: String? = null
    private var cursor: SearchCursor? = null
    private var loadMoreJob: Job? = null

    private fun cacheKey(
        query: String,
        filter: SearchFilterType,
        source: SearchSource,
        pureYtMusic: Boolean,
        hideVideo: Boolean,
        accountKey: String?,
    ): String =
        "${source.name}:${YouTube.locale}:${filter.name}:${pureYtMusic}:${hideVideo}:${accountKey.orEmpty()}:${query.lowercase().trim()}"

    fun initialize(scope: CoroutineScope) {
        this.scope = scope
        observeSearchRequests()
        accountJob?.cancel()
        accountJob = scope.launch {
            YouTube.authStateFlow.map { YouTube.searchAccountKey(it) }.distinctUntilChanged().drop(1).collect {
                if (_selectedSearchFilter.value == SearchFilterType.ALL &&
                    !userPreferencesRepository.localModeEnabledFlow.first() &&
                    userPreferencesRepository.searchSourceFlow.first() == SearchSource.ONLINE
                ) {
                    activeSearchQuery?.takeIf { it.isNotBlank() }?.let { query ->
                        _searchResults.value = persistentListOf()
                        performSearch(query)
                    }
                }
            }
        }
    }

    @OptIn(FlowPreview::class)
    private fun observeSearchRequests() {
        searchJob?.cancel()
        searchJob = scope?.launch {
            searchRequests
                .debounce(SEARCH_DEBOUNCE_MS)
                .collectLatest { request ->
                    val query = request.query
                    val currentFilter = _selectedSearchFilter.value
                    if (query.isBlank()) {
                        _searchResults.value = persistentListOf()
                        _isSearching.value = false
                        return@collectLatest
                    }

                    val isLocalMode = userPreferencesRepository.localModeEnabledFlow.first()
                    val source = if (isLocalMode) SearchSource.LOCAL else userPreferencesRepository.searchSourceFlow.first()
                    val pureYtMusic = userPreferencesRepository.pureYtMusicOnlyFlow.first()
                    val hideVideo = userPreferencesRepository.hideVideoFlow.first()
                    val isOnlineAll = source == SearchSource.ONLINE && currentFilter == SearchFilterType.ALL
                    val accountKey = if (isOnlineAll) YouTube.searchAccountKey() else null
                    val key = cacheKey(query, currentFilter, source, pureYtMusic, hideVideo, accountKey)
                    if (request.requestId != latestSearchRequestId.get()) return@collectLatest
                    val cached = searchResultCache.get(key)
                    if (cached != null && cached.isNotEmpty()) {
                        _searchResults.value = cached
                        _isSearching.value = false
                    } else {
                        _searchResults.value = persistentListOf()
                        _isSearching.value = true
                    }
                    if (source == SearchSource.JIOSAAVN) {
                        try {
                            val songs = com.unshoo.pixelmusic.data.remote.saavn.SaavnService
                                .searchSongs(query, limit = 30)
                                .getOrDefault(emptyList())
                                .mapNotNull { it.toPlayableSong() }
                            if (request.requestId == latestSearchRequestId.get()) {
                                val immutable = songs.map { SearchResultItem.SongItem(it) }.toImmutableList()
                                _searchResults.value = immutable
                                _isSearching.value = false
                                if (immutable.isNotEmpty()) searchResultCache.put(key, immutable)
                            }
                        } catch (_: CancellationException) {
                        } catch (e: Exception) {
                            if (request.requestId == latestSearchRequestId.get()) {
                                Timber.e(e, "JioSaavn search error: $query")
                                _isSearching.value = false
                            }
                        }
                        return@collectLatest
                    }
                    if (source == SearchSource.LOCAL) {
                        try {
                            val libraryResults = musicRepository.searchAllOnce(query, currentFilter)
                            // Local mode: only what plays without internet (device files + downloads).
                            val results = if (isLocalMode) {
                                withContext(Dispatchers.IO) {
                                    libraryResults.filter { item ->
                                        item !is SearchResultItem.SongItem ||
                                            item.song.isLocal ||
                                            com.unshoo.pixelmusic.utils.OfflineAudioResolver.hasOfflineAudio(appContext, item.song)
                                    }
                                }
                            } else libraryResults
                            val shouldFilterVideos = if (currentFilter == SearchFilterType.VIDEOS) false else (pureYtMusic || hideVideo)
                            val finalResults = if (shouldFilterVideos) {
                                results.filterNot { it is SearchResultItem.SongItem && ContentFilterUtils.isVideoSong(it.song) }
                            } else {
                                results
                            }
                            if (request.requestId == latestSearchRequestId.get()) {
                                val immutable = finalResults.toImmutableList()
                                _searchResults.value = immutable
                                _isSearching.value = false
                                searchResultCache.put(key, immutable)
                            }
                        } catch (_: CancellationException) {
                        } catch (e: Exception) {
                            if (request.requestId == latestSearchRequestId.get()) {
                                Timber.e(e, "Local search error: $query")
                                _isSearching.value = false
                            }
                        }
                        return@collectLatest
                    }

                    val shouldHideVideos = currentFilter != SearchFilterType.VIDEOS && (pureYtMusic || hideVideo)
                    try {
                        val page = youtubePageCache.get(key).takeIf { accountKey == null } ?: withContext(Dispatchers.IO) {
                            val result = YouTubeMusicSearch.firstPage(query, currentFilter, shouldHideVideos, accountKey)
                            CachedYoutubePage(
                                result.items.mapNotNull { it.toSearchResultItem(shouldHideVideos) }.toImmutableList(),
                                result.continuations,
                                result.moreSearches,
                            )
                        }
                        if (request.requestId != latestSearchRequestId.get()) return@collectLatest
                        if (isOnlineAll && accountKey != YouTube.searchAccountKey()) return@collectLatest
                        if (accountKey == null && page.items.isNotEmpty()) youtubePageCache.put(key, page)
                        cursor = SearchCursor(request.requestId, currentFilter, shouldHideVideos, page.continuations, page.moreSearches, accountKey)
                        _searchResults.value = page.items
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Timber.w(e, "YouTube Music search failed")
                    } finally {
                        if (request.requestId == latestSearchRequestId.get()) _isSearching.value = false
                    }
                }
        }
    }

    private fun YTItem.toSearchResultItem(filterVideos: Boolean): SearchResultItem? =
        // One odd item (missing ids/artists) must not throw away the whole result page.
        runCatching { toSearchResultItemUnsafe(filterVideos) }
            .onFailure { Timber.w(it, "Skipping unmappable search item ${this.id}") }
            .getOrNull()

    private fun YTItem.toSearchResultItemUnsafe(filterVideos: Boolean): SearchResultItem? =
        when (this) {
            is SongItem -> {
                val nativeSong = toNativeSong()
                val isMusicVideo = this.isMusicVideo ||
                    com.unshoo.pixelmusic.utils.ContentFilterUtils.isVideoSong(nativeSong)
                if (!filterVideos || !isMusicVideo) {
                    SearchResultItem.SongItem(nativeSong)
                } else {
                    null
                }
            }
            is ArtistItem -> SearchResultItem.ArtistItem(
                Artist(id = ytArtistId(title), name = title, songCount = 0, imageUrl = thumbnail, channelId = id)
            )
            is AlbumItem -> {
                val longId = browseId.hashCode().toLong()
                albumIdMap[longId] = browseId
                AlbumIdMapper.putMapping(appContext, longId, browseId)
                SearchResultItem.AlbumItem(
                    Album(id = longId, title = title,
                        artist = artists?.joinToString { it.name }.orEmpty(),
                        year = year ?: 0, dateAdded = System.currentTimeMillis(),
                        albumArtUriString = thumbnail, songCount = 0)
                )
            }
            is PlaylistItem -> SearchResultItem.PlaylistItem(
                Playlist(id = id, name = title, songIds = emptyList(), coverImageUri = thumbnail, source = "YOUTUBE")
            )
            else -> null
        }

    fun loadMoreSearch() {
        val page = cursor ?: return
        if (!page.hasMore || loadMoreJob?.isActive == true) return
        loadMoreJob = scope?.launch {
            try {
                if (page.filter == SearchFilterType.ALL && page.accountKey != YouTube.searchAccountKey()) return@launch
                if (userPreferencesRepository.localModeEnabledFlow.first() ||
                    userPreferencesRepository.searchSourceFlow.first() != SearchSource.ONLINE
                ) return@launch

                var paging = page
                val visited = hashSetOf<SearchCursor>()
                while (paging.hasMore && visited.add(paging)) {
                    val (next, items) = withContext(Dispatchers.IO) {
                        val next = YouTubeMusicSearch.nextPage(paging.tokens, paging.moreSearches, paging.filter, paging.hideVideos, paging.accountKey)
                        next to next.items.mapNotNull { it.toSearchResultItem(paging.hideVideos) }
                    }
                    if (page.requestId != latestSearchRequestId.get() || cursor !== paging) return@launch
                    if (paging.filter == SearchFilterType.ALL && paging.accountKey != YouTube.searchAccountKey()) return@launch
                    val currentResults = _searchResults.value
                    val updated = (currentResults + items).distinctBy { it.searchKey() }
                    paging = paging.copy(tokens = next.continuations, moreSearches = next.moreSearches)
                    cursor = paging
                    if (updated.size > currentResults.size) {
                        _searchResults.value = updated.toImmutableList()
                        break
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.w(e, "YouTube Music search pagination failed")
            }
        }
    }

    private fun SearchResultItem.searchKey(): Pair<String, Any> = when (this) {
        is SearchResultItem.SongItem -> "song" to song.id
        is SearchResultItem.ArtistItem -> "artist" to (artist.channelId ?: artist.id)
        is SearchResultItem.AlbumItem -> "album" to album.id
        is SearchResultItem.PlaylistItem -> "playlist" to playlist.id
    }

    fun updateSearchFilter(filterType: SearchFilterType) {
        _selectedSearchFilter.value = filterType
        activeSearchQuery?.let { query ->
            if (query.isNotBlank()) {
                performSearch(query)
            }
        }
    }

    fun performSearch(query: String) {
        activeSearchQuery = query.trim()
        val requestId = latestSearchRequestId.incrementAndGet()
        cursor = null
        loadMoreJob?.cancel()
        if (query.trim().isBlank()) {
            _isSearching.value = false
            _searchResults.value = persistentListOf()
        }
        searchRequests.tryEmit(SearchRequest(query.trim(), requestId))
    }

    fun loadSearchHistory(limit: Int = 15) {
        scope?.launch {
            val history = musicRepository.getRecentSearchHistory(limit)
            _searchHistory.value = history.toImmutableList()
        }
    }

    fun onSearchQuerySubmitted(query: String) {
        scope?.launch {
            if (query.isNotBlank()) {
                musicRepository.addSearchHistoryItem(query)
                loadSearchHistory()
            }
        }
    }

    fun deleteSearchHistoryItem(query: String) {
        scope?.launch {
            musicRepository.deleteSearchHistoryItemByQuery(query)
            loadSearchHistory()
        }
    }

    fun clearSearchHistory() {
        scope?.launch {
            musicRepository.clearSearchHistory()
            _searchHistory.value = persistentListOf()
        }
    }

    fun onCleared() {
        searchJob?.cancel()
        loadMoreJob?.cancel()
        cursor = null
        scope = null
    }

    private fun ytArtistId(name: String): Long =
        -(17_000_000_000_000L + kotlin.math.abs(name.lowercase().hashCode().toLong()))

}

/**
 * JioSaavn search hit -> playable [com.unshoo.pixelmusic.data.model.Song]. The song streams
 * straight from JioSaavn's CDN (320 kbps when available); its art uses the largest image.
 */
private fun com.unshoo.pixelmusic.data.remote.saavn.SaavnSong.toPlayableSong(): com.unshoo.pixelmusic.data.model.Song? {
    val streamUrl = com.unshoo.pixelmusic.data.remote.saavn.SaavnService.selectBestUrl(downloadUrl, "320kbps")
        ?: return null
    fun clean(text: String?): String = androidx.core.text.HtmlCompat
        .fromHtml(text.orEmpty(), androidx.core.text.HtmlCompat.FROM_HTML_MODE_LEGACY)
        .toString()
        .trim()
    val primary = artists.primary.ifEmpty { artists.all }
    val artistName = clean(primary.joinToString(", ") { it.name }).ifBlank { "Unknown Artist" }
    val art = image.lastOrNull { it.url.isNotBlank() }?.url
        ?.replace("150x150", "500x500")?.replace("50x50", "500x500")
    return com.unshoo.pixelmusic.data.model.Song.emptySong().copy(
        id = "saavn_$id",
        title = clean(name),
        artist = artistName,
        album = clean(album?.name),
        contentUriString = streamUrl,
        albumArtUriString = art,
        duration = (duration ?: 0) * 1000L,
        mimeType = "audio/mp4"
    )
}
