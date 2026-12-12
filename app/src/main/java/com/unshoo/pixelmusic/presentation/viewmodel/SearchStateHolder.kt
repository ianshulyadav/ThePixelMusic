package com.unshoo.pixelmusic.presentation.viewmodel

import androidx.collection.LruCache
import com.unshoo.pixelmusic.data.model.Album
import com.unshoo.pixelmusic.data.model.Artist
import com.unshoo.pixelmusic.data.model.Playlist
import com.unshoo.pixelmusic.data.model.SearchFilterType
import com.unshoo.pixelmusic.data.model.SearchHistoryItem
import com.unshoo.pixelmusic.data.model.Song
import com.unshoo.pixelmusic.data.preferences.RecentSearchPicks
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import com.unshoo.pixelmusic.data.model.SearchResultItem
import com.unshoo.pixelmusic.data.remote.youtube.YouTubeMusicSearch
import unshoo.ianshulyadav.pixelmusic.innertube.search.SearchContentRules
import unshoo.ianshulyadav.pixelmusic.innertube.search.SearchPage
import unshoo.ianshulyadav.pixelmusic.innertube.search.SearchSection
import com.unshoo.pixelmusic.data.remote.youtube.toNativeSong
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import timber.log.Timber
import unshoo.ianshulyadav.pixelmusic.innertube.YouTube
import unshoo.ianshulyadav.pixelmusic.innertube.models.AlbumItem
import unshoo.ianshulyadav.pixelmusic.innertube.models.ArtistItem
import unshoo.ianshulyadav.pixelmusic.innertube.models.PlaylistItem
import unshoo.ianshulyadav.pixelmusic.innertube.models.SearchSuggestions
import unshoo.ianshulyadav.pixelmusic.innertube.models.SongItem
import unshoo.ianshulyadav.pixelmusic.innertube.models.YTItem
import unshoo.ianshulyadav.pixelmusic.innertube.pages.PageHelper
import unshoo.ianshulyadav.pixelmusic.innertube.pages.PlaylistPage
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.FlowPreview

import com.unshoo.pixelmusic.data.preferences.UserPreferencesRepository
import com.unshoo.pixelmusic.data.preferences.SearchSource
import com.unshoo.pixelmusic.data.remote.saavn.SaavnService
import com.unshoo.pixelmusic.data.remote.saavn.SaavnSong
import com.unshoo.pixelmusic.utils.ContentFilterUtils
import com.unshoo.pixelmusic.data.repository.MusicRepository
import kotlinx.coroutines.flow.first

/** Remote calls behind search, so the state machine can be unit tested without the network. */
internal interface SearchRemoteDataSource {
    val accountKeys: Flow<String?>
    fun currentAccountKey(): String?
    fun localeTag(): String
    suspend fun firstPage(
        query: String,
        filter: SearchFilterType,
        rules: SearchContentRules,
        accountKey: String?,
    ): SearchPage
    suspend fun nextPage(
        tokens: List<String>,
        filter: SearchFilterType,
        rules: SearchContentRules,
        accountKey: String?,
    ): SearchPage
    suspend fun searchYouTubeSuggestions(query: String): Result<SearchSuggestions>
    suspend fun fetchPlaylistPage(playlistId: String): Result<PlaylistPage>
    suspend fun searchSaavnSongs(query: String, limit: Int): Result<List<SaavnSong>>
}

private object DefaultSearchRemoteDataSource : SearchRemoteDataSource {
    override val accountKeys: Flow<String?> = YouTube.authStateFlow.map { YouTube.searchAccountKey(it) }
    override fun currentAccountKey(): String? = YouTube.searchAccountKey()
    override fun localeTag(): String = YouTube.locale.toString()

    override suspend fun firstPage(
        query: String,
        filter: SearchFilterType,
        rules: SearchContentRules,
        accountKey: String?,
    ) = YouTubeMusicSearch.firstPage(query, filter, rules, accountKey)

    override suspend fun nextPage(
        tokens: List<String>,
        filter: SearchFilterType,
        rules: SearchContentRules,
        accountKey: String?,
    ) = YouTubeMusicSearch.nextPage(tokens, filter, rules, accountKey)

    override suspend fun searchYouTubeSuggestions(query: String): Result<SearchSuggestions> =
        YouTube.searchSuggestions(query)

    override suspend fun fetchPlaylistPage(playlistId: String): Result<PlaylistPage> =
        YouTube.playlist(playlistId)

    override suspend fun searchSaavnSongs(query: String, limit: Int): Result<List<SaavnSong>> =
        SaavnService.searchSongs(query, limit = limit)
}

@Singleton
class SearchStateHolder internal constructor(
    private val appContext: android.content.Context,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val musicRepository: MusicRepository,
    private val remoteDataSource: SearchRemoteDataSource,
    private val debounceMs: Long = SEARCH_DEBOUNCE_MS,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    @Inject
    constructor(
        @dagger.hilt.android.qualifiers.ApplicationContext appContext: android.content.Context,
        userPreferencesRepository: UserPreferencesRepository,
        musicRepository: MusicRepository,
    ) : this(
        appContext = appContext,
        userPreferencesRepository = userPreferencesRepository,
        musicRepository = musicRepository,
        remoteDataSource = DefaultSearchRemoteDataSource,
    )

    companion object {
        const val SEARCH_DEBOUNCE_MS = 150L
        const val SEARCH_CACHE_SIZE = 150
        const val PLAYLIST_COUNT_CACHE_SIZE = 200
        const val MAX_PLAYLIST_COUNT_HYDRATIONS = 15
        val albumIdMap = java.util.concurrent.ConcurrentHashMap<Long, String>()
    }

    private val searchResultCache = LruCache<String, ImmutableList<SearchResultItem>>(SEARCH_CACHE_SIZE)
    private val youtubePageCache = LruCache<YoutubeCacheKey, CachedYoutubePage>(SEARCH_CACHE_SIZE)

    private val youtubeContentRules = combine(
        userPreferencesRepository.pureYtMusicOnlyFlow,
        userPreferencesRepository.hideVideoFlow,
        userPreferencesRepository.hideExplicitFlow,
        userPreferencesRepository.filterKeywordsFlow,
    ) { pureMusic, hideVideo, hideExplicit, blockedWords ->
        // Both settings remove videos, but only AFTER the results arrive (SearchContentRules).
        SearchContentRules(pureMusic || hideVideo, hideExplicit, blockedWords)
    }.distinctUntilChanged()

    private data class YoutubeCacheKey(
        val query: String,
        val filter: SearchFilterType,
        val locale: String,
        val accountKey: String?,
        val rules: SearchContentRules,
    )

    private val playlistSongCountCache = java.util.Collections.synchronizedMap(
        object : LinkedHashMap<String, Int>(PLAYLIST_COUNT_CACHE_SIZE, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Int>?): Boolean =
                size > PLAYLIST_COUNT_CACHE_SIZE
        }
    )

    private data class CachedYoutubePage(
        val items: ImmutableList<SearchResultItem>,
        val continuations: List<String>,
        val featuredSongId: String?,
        /** Shelves as YouTube ranked them, kept so the grouped All tab survives navigation. */
        val sections: List<SearchSection> = emptyList(),
    )

    private data class SearchRequest(
        val query: String,
        val filter: SearchFilterType,
        val requestId: Long,
        val immediate: Boolean = false,
        val bypassCache: Boolean = false,
    )

    internal data class LiveSuggestions(
        val queries: List<String>,
        val items: List<SearchResultItem>,
    )

    private val _featuredSearchSongId = MutableStateFlow<String?>(null)
    private val _searchSections = MutableStateFlow<List<SearchSection>>(emptyList())
    internal val featuredSearchSongId = _featuredSearchSongId.asStateFlow()

    /** Shelves exactly as YouTube ranked them (the "All" tab groups by these). */
    internal val searchSections = _searchSections.asStateFlow()

    internal suspend fun liveSuggestions(query: String): LiveSuggestions = withContext(ioDispatcher) {
        val rules = youtubeContentRules.first()
        val result = remoteDataSource.searchYouTubeSuggestions(query).getOrNull()
        LiveSuggestions(
            queries = result?.queries.orEmpty().filterNot { suggestion ->
                ContentFilterUtils.matchesFilterKeywords(suggestion, null, filterKeywords = rules.blockedWords)
            },
            items = result?.recommendedItems.orEmpty()
                .filter { rules.allows(it) }
                .mapNotNull { it.toSearchResultItem() },
        )
    }

    private val _searchResults = MutableStateFlow<ImmutableList<SearchResultItem>>(persistentListOf())
    val searchResults = _searchResults.asStateFlow()

    private val _selectedSearchFilter = MutableStateFlow(SearchFilterType.ALL)
    val selectedSearchFilter = _selectedSearchFilter.asStateFlow()

    private val _searchHistory = MutableStateFlow<ImmutableList<SearchHistoryItem>>(persistentListOf())
    val searchHistory = _searchHistory.asStateFlow()

    private val searchRequests = MutableStateFlow<SearchRequest?>(null)
    private val latestSearchRequestId = AtomicLong(0L)

    private val _isSearching = MutableStateFlow(false)
    val isSearching = _isSearching.asStateFlow()

    private var scope: CoroutineScope? = null
    private var searchJob: Job? = null
    private var youtubeSettingsJob: Job? = null

    private data class SearchCursor(
        val requestId: Long,
        val filter: SearchFilterType,
        val tokens: List<String>,
        val rules: SearchContentRules,
        val accountKey: String?,
    ) {
        val hasMore: Boolean get() = tokens.isNotEmpty()
    }

    private var activeSearchQuery: String? = null
    private var lastDispatchedQuery: String? = null
    private var lastDispatchedFilter: SearchFilterType? = null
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
        // The account is part of the key: a guest page must not be served after login.
        "${source.name}:${remoteDataSource.localeTag()}:${accountKey.orEmpty()}:${filter.name}:$pureYtMusic:$hideVideo:$query"

    fun initialize(scope: CoroutineScope) {
        this.scope = scope
        observeSearchRequests()
        youtubeSettingsJob?.cancel()
        youtubeSettingsJob = scope.launch {
            combine(remoteDataSource.accountKeys, youtubeContentRules, ::Pair).distinctUntilChanged().drop(1).collect {
                if (!userPreferencesRepository.localModeEnabledFlow.first() &&
                    userPreferencesRepository.searchSourceFlow.first() == SearchSource.ONLINE
                ) {
                    activeSearchQuery?.takeIf { it.isNotBlank() }?.let { query ->
                        _searchResults.value = persistentListOf()
                        performSearch(query, immediate = true, force = true)
                    }
                }
            }
        }
    }

    @OptIn(FlowPreview::class)
    private fun observeSearchRequests() {
        searchJob?.cancel()
        searchJob = scope?.launch(start = CoroutineStart.UNDISPATCHED) {
            searchRequests
                .filterNotNull()
                .debounce { request -> if (request.immediate || request.query.isBlank()) 0L else debounceMs }
                .collectLatest { request ->
                    val query = request.query
                    val currentFilter = request.filter
                    if (query.isBlank()) {
                        _searchResults.value = persistentListOf()
                        _isSearching.value = false
                        return@collectLatest
                    }

                    val isLocalMode = userPreferencesRepository.localModeEnabledFlow.first()
                    val source = if (isLocalMode) SearchSource.LOCAL else userPreferencesRepository.searchSourceFlow.first()
                    val pureYtMusic = userPreferencesRepository.pureYtMusicOnlyFlow.first()
                    val hideVideo = userPreferencesRepository.hideVideoFlow.first()
                    val isOnlineSearch = source == SearchSource.ONLINE
                    val accountKey = if (isOnlineSearch) remoteDataSource.currentAccountKey() else null
                    val key = cacheKey(query, currentFilter, source, pureYtMusic, hideVideo, accountKey)
                    if (request.requestId != latestSearchRequestId.get()) return@collectLatest
                    val cached = if (!request.bypassCache && source != SearchSource.LOCAL) searchResultCache.get(key) else null
                    if (cached != null && cached.isNotEmpty()) {
                        _searchResults.value = cached
                        _isSearching.value = false
                        if (source == SearchSource.JIOSAAVN) return@collectLatest
                    } else {
                        _searchResults.value = persistentListOf()
                        _isSearching.value = true
                    }
                    if (source == SearchSource.JIOSAAVN) {
                        try {
                            val results = withContext(ioDispatcher) {
                                var saavnSongs = remoteDataSource.searchSaavnSongs(query, 30)
                                    .getOrDefault(emptyList())
                                    .mapNotNull { it.toPlayableSong() }
                                if (saavnSongs.isEmpty()) {
                                    // Typo recovery: retry with YouTube's closest suggested query.
                                    val suggestion = remoteDataSource.searchYouTubeSuggestions(query)
                                        .getOrNull()
                                        ?.queries
                                        ?.firstOrNull { !it.equals(query, ignoreCase = true) }
                                    if (!suggestion.isNullOrBlank()) {
                                        saavnSongs = remoteDataSource.searchSaavnSongs(suggestion, 30)
                                            .getOrDefault(emptyList())
                                            .mapNotNull { it.toPlayableSong() }
                                    }
                                }
                                if (saavnSongs.isNotEmpty()) {
                                    saavnSongs.map { SearchResultItem.SongItem(it) }
                                } else {
                                    searchLocalWithFilter(query, currentFilter, isLocalMode = false, pureYtMusic = pureYtMusic, hideVideo = hideVideo)
                                }
                            }
                            if (request.requestId == latestSearchRequestId.get()) {
                                val immutable = results.toImmutableList()
                                _searchResults.value = immutable
                                _isSearching.value = false
                                if (immutable.isNotEmpty()) searchResultCache.put(key, immutable)
                            }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            if (request.requestId == latestSearchRequestId.get()) {
                                Timber.e(e, "JioSaavn search error: $query")
                                if (cached.isNullOrEmpty()) _searchResults.value = persistentListOf()
                                _isSearching.value = false
                            }
                        }
                        return@collectLatest
                    }
                    if (source == SearchSource.LOCAL) {
                        try {
                            val finalResults = searchLocalWithFilter(
                                query = query,
                                filter = currentFilter,
                                isLocalMode = isLocalMode,
                                pureYtMusic = pureYtMusic,
                                hideVideo = hideVideo,
                            )
                            if (request.requestId == latestSearchRequestId.get()) {
                                _searchResults.value = finalResults.toImmutableList()
                                _isSearching.value = false
                            }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            if (request.requestId == latestSearchRequestId.get()) {
                                Timber.e(e, "Local search error: $query")
                                _searchResults.value = persistentListOf()
                                _isSearching.value = false
                            }
                        }
                        return@collectLatest
                    }

                    // Switching away from the online source must not leave shelves from the
                    // previous YouTube search on screen.
                    _featuredSearchSongId.value = null
                    _searchSections.value = emptyList()

                    try {
                        val rules = youtubeContentRules.first()
                        val pageKey = YoutubeCacheKey(query, currentFilter, remoteDataSource.localeTag(), accountKey, rules)
                        val cachedPage = youtubePageCache.get(pageKey).takeIf { accountKey == null && !request.bypassCache }
                        val page = cachedPage ?: withContext(ioDispatcher) {
                            val result = remoteDataSource.firstPage(query, currentFilter, rules, accountKey)
                            CachedYoutubePage(
                                result.items.mapNotNull { it.toSearchResultItem() }.toImmutableList(),
                                result.continuations,
                                result.featuredSongId,
                                result.sections,
                            )
                        }
                        if (request.requestId != latestSearchRequestId.get()) return@collectLatest
                        if (isOnlineSearch && accountKey != remoteDataSource.currentAccountKey()) return@collectLatest
                        val hydratedPage = page.copy(items = applyCachedPlaylistCounts(page.items))
                        if (accountKey == null && hydratedPage.items.isNotEmpty()) youtubePageCache.put(pageKey, hydratedPage)
                        cursor = SearchCursor(request.requestId, currentFilter, page.continuations, rules, accountKey)
                        _featuredSearchSongId.value = hydratedPage.featuredSongId
                        _searchSections.value = hydratedPage.sections
                        _searchResults.value = hydratedPage.items
                        if (currentFilter == SearchFilterType.PLAYLISTS) {
                            schedulePlaylistCountHydration(hydratedPage.items, request.requestId, pageKey.takeIf { accountKey == null })
                        }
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

    private suspend fun searchLocalWithFilter(
        query: String,
        filter: SearchFilterType,
        isLocalMode: Boolean,
        pureYtMusic: Boolean,
        hideVideo: Boolean,
    ): List<SearchResultItem> {
        val libraryResults = musicRepository.searchAllOnce(query, filter)
        // Local mode: only what plays without internet (device files + downloads).
        val results = if (isLocalMode) {
            withContext(ioDispatcher) {
                libraryResults.filter { item ->
                    item !is SearchResultItem.SongItem ||
                        item.song.isLocal ||
                        com.unshoo.pixelmusic.utils.OfflineAudioResolver.hasOfflineAudio(appContext, item.song)
                }
            }
        } else {
            libraryResults
        }
        val shouldFilterVideos = if (filter == SearchFilterType.VIDEOS) false else (pureYtMusic || hideVideo)
        return if (shouldFilterVideos) {
            results.filterNot { it is SearchResultItem.SongItem && ContentFilterUtils.isVideoSong(it.song) }
        } else {
            results
        }
    }

    private fun YTItem.toSearchResultItem(): SearchResultItem? =
        // One odd item (missing ids/artists) must not throw away the whole result page.
        runCatching { toSearchResultItemUnsafe() }
            .onFailure { Timber.w(it, "Skipping unmappable search item ${this.id}") }
            .getOrNull()

    private fun YTItem.toSearchResultItemUnsafe(): SearchResultItem? =
        when (this) {
            is SongItem -> SearchResultItem.SongItem(toNativeSong())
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
            is PlaylistItem -> {
                val normalizedId = id.removePrefix("VL")
                val parsedCount = PageHelper.parsePlaylistSongCount(songCountText)
                    ?: playlistSongCountCache[normalizedId]
                if (parsedCount != null) {
                    playlistSongCountCache[normalizedId] = parsedCount
                }
                SearchResultItem.PlaylistItem(
                    Playlist(
                        id = id,
                        name = title,
                        songIds = emptyList(),
                        coverImageUri = thumbnail,
                        source = "YOUTUBE",
                        displaySongCount = parsedCount,
                    )
                )
            }
            else -> null
        }

    fun loadMoreSearch() {
        val page = cursor ?: return
        if (!page.hasMore || loadMoreJob?.isActive == true) return
        loadMoreJob = scope?.launch {
            try {
                if (page.accountKey != remoteDataSource.currentAccountKey()) return@launch
                if (userPreferencesRepository.localModeEnabledFlow.first() ||
                    userPreferencesRepository.searchSourceFlow.first() != SearchSource.ONLINE
                ) return@launch

                var paging = page
                val visited = hashSetOf<SearchCursor>()
                // A page whose items are all filtered out (Pure YT Music on a video shelf) is not
                // the end of the results: keep following the continuation until something is
                // rendered or YouTube stops handing out tokens.
                var emptyPageHops = 0
                while ((paging.hasMore || emptyPageHops > 0) && visited.add(paging)) {
                    val (next, items) = withContext(ioDispatcher) {
                        val next = remoteDataSource.nextPage(paging.tokens, paging.filter, paging.rules, paging.accountKey)
                        next to next.items.mapNotNull { it.toSearchResultItem() }
                    }
                    if (page.requestId != latestSearchRequestId.get() || cursor !== paging) return@launch
                    if (paging.accountKey != remoteDataSource.currentAccountKey()) return@launch
                    val currentResults = _searchResults.value
                    val updated = (currentResults + items).distinctBy { it.searchKey() }
                    emptyPageHops = if (items.isEmpty() && next.continuations.isNotEmpty() && emptyPageHops < 2) {
                        emptyPageHops + 1
                    } else {
                        0
                    }
                    paging = paging.copy(tokens = next.continuations)
                    cursor = paging
                    if (updated.size > currentResults.size) {
                        _searchResults.value = updated.toImmutableList()
                        schedulePlaylistCountHydration(items, page.requestId)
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

    private fun applyCachedPlaylistCounts(items: ImmutableList<SearchResultItem>): ImmutableList<SearchResultItem> {
        var changed = false
        val updated = items.map { item ->
            if (item is SearchResultItem.PlaylistItem &&
                item.playlist.source.equals("YOUTUBE", ignoreCase = true) &&
                item.playlist.displaySongCount == null
            ) {
                val cachedCount = playlistSongCountCache[item.playlist.id.removePrefix("VL")]
                if (cachedCount != null && cachedCount > 0) {
                    changed = true
                    item.copy(playlist = item.playlist.copy(displaySongCount = cachedCount))
                } else {
                    item
                }
            } else {
                item
            }
        }
        return if (changed) updated.toImmutableList() else items
    }

    private fun resolvePlaylistSongCount(page: PlaylistPage): Int? {
        val fromHeader = PageHelper.parsePlaylistSongCount(page.playlist.songCountText, allowBareDigits = true)
        return when {
            fromHeader != null && fromHeader > 0 -> fromHeader
            page.songs.isNotEmpty() -> page.songs.size
            else -> null
        }
    }

    /** Search shelves often omit a playlist's song count: fetch it for the first few in the background. */
    private fun schedulePlaylistCountHydration(
        items: List<SearchResultItem>,
        requestId: Long,
        cacheKey: YoutubeCacheKey? = null,
    ) {
        val playlistsToResolve = items
            .asSequence()
            .filterIsInstance<SearchResultItem.PlaylistItem>()
            .map { it.playlist }
            .filter {
                it.source.equals("YOUTUBE", ignoreCase = true) &&
                    it.displaySongCount == null &&
                    it.songIds.isEmpty() &&
                    playlistSongCountCache[it.id.removePrefix("VL")] == null
            }
            .map { it.id }
            .distinctBy { it.removePrefix("VL") }
            .take(MAX_PLAYLIST_COUNT_HYDRATIONS)
            .toList()
        if (playlistsToResolve.isEmpty()) return

        scope?.launch(ioDispatcher) {
            try {
                val semaphore = Semaphore(4)
                val resolvedAny = AtomicBoolean(false)
                coroutineScope {
                    playlistsToResolve.map { playlistId ->
                        async {
                            semaphore.withPermit {
                                if (requestId != latestSearchRequestId.get()) return@async
                                val page = remoteDataSource.fetchPlaylistPage(playlistId).getOrNull() ?: return@async
                                val count = resolvePlaylistSongCount(page) ?: return@async
                                playlistSongCountCache[playlistId.removePrefix("VL")] = count
                                resolvedAny.set(true)
                            }
                        }
                    }.awaitAll()
                }
                if (!resolvedAny.get() || requestId != latestSearchRequestId.get()) return@launch
                _searchResults.update { current ->
                    if (requestId == latestSearchRequestId.get()) applyCachedPlaylistCounts(current) else current
                }
                if (cacheKey != null) {
                    youtubePageCache.get(cacheKey)?.let { entry ->
                        val updated = applyCachedPlaylistCounts(entry.items)
                        if (updated !== entry.items) youtubePageCache.put(cacheKey, entry.copy(items = updated))
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.d(e, "Playlist song count hydration skipped")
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
        if (_selectedSearchFilter.value == filterType) return
        _selectedSearchFilter.value = filterType
        activeSearchQuery?.let { query ->
            if (query.isNotBlank()) {
                performSearch(query, immediate = true, force = true)
            }
        }
    }

    fun performSearch(query: String) {
        performSearch(query, immediate = false, force = false)
    }

    fun performSearch(
        query: String,
        immediate: Boolean,
        force: Boolean,
        bypassCache: Boolean = false,
    ) {
        val normalized = query.trim()
        val filter = _selectedSearchFilter.value
        activeSearchQuery = normalized
        if (normalized.isBlank()) {
            val requestId = latestSearchRequestId.incrementAndGet()
            _featuredSearchSongId.value = null
            _searchSections.value = emptyList()
            lastDispatchedQuery = ""
            lastDispatchedFilter = filter
            cursor = null
            loadMoreJob?.cancel()
            _isSearching.value = false
            _searchResults.value = persistentListOf()
            searchRequests.value = SearchRequest("", filter, requestId, immediate = true)
            return
        }
        if (!force &&
            normalized == lastDispatchedQuery &&
            filter == lastDispatchedFilter &&
            (_isSearching.value || _searchResults.value.isNotEmpty())
        ) {
            return
        }
        _featuredSearchSongId.value = null
        lastDispatchedQuery = normalized
        lastDispatchedFilter = filter
        val requestId = latestSearchRequestId.incrementAndGet()
        cursor = null
        loadMoreJob?.cancel()
        // Show the loader right away so the empty state does not flash during the debounce.
        _isSearching.value = true
        searchRequests.value = SearchRequest(
            query = normalized,
            filter = filter,
            requestId = requestId,
            immediate = immediate,
            bypassCache = bypassCache,
        )
    }

    fun refreshCurrentSearch() {
        val current = activeSearchQuery?.trim().orEmpty()
        if (current.isNotBlank()) {
            performSearch(current, immediate = true, force = true, bypassCache = true)
        }
    }

    // Keep a slow submit or history reload from restoring a query after a song tap.
    private val historyMutex = Mutex()

    private fun updateHistory(limit: Int = 15, change: suspend () -> Unit = {}) {
        scope?.launch {
            historyMutex.withLock {
                change()
                _searchHistory.value = musicRepository.getRecentSearchHistory(limit).toImmutableList()
            }
        }
    }

    fun loadSearchHistory(limit: Int = 15) = updateHistory(limit)

    fun onSearchQuerySubmitted(query: String) {
        if (query.isNotBlank()) updateHistory { musicRepository.addSearchHistoryItem(query) }
    }

    fun recordSearchSong(query: String, song: Song) {
        if (song.title.isBlank()) return
        updateHistory {
            RecentSearchPicks.addSong(appContext, song)
            // Use the actual search text, which may be a partial or misspelled title.
            if (query.isNotBlank()) musicRepository.deleteSearchHistoryItemByQuery(query.trim())
        }
    }

    fun deleteSearchHistoryItem(query: String) {
        updateHistory { musicRepository.deleteSearchHistoryItemByQuery(query) }
    }

    fun clearSearchHistory() {
        updateHistory { musicRepository.clearSearchHistory() }
    }

    fun onCleared() {
        searchJob?.cancel()
        youtubeSettingsJob?.cancel()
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
    val streamUrl = SaavnService.selectBestUrl(downloadUrl, "320kbps")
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
