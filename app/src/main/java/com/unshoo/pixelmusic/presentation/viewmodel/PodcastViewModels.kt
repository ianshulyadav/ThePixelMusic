package com.unshoo.pixelmusic.presentation.viewmodel

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.unshoo.pixelmusic.data.feed.PodcastEpisode
import com.unshoo.pixelmusic.data.feed.PodcastRepository
import com.unshoo.pixelmusic.data.feed.PodcastSection
import com.unshoo.pixelmusic.data.feed.PodcastShow
import com.unshoo.pixelmusic.data.feed.PodcastShowPage
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * YouTube Music's podcast categories, used for suggestions until the live list has loaded
 * (the live list comes from the shelves of YouTube Music's Podcasts feed).
 */
val PodcastTopics = listOf(
    "History", "Spirituality", "Fiction", "Films", "Motivation", "Government", "News",
    "Business", "Education", "Astrology", "Politics", "Finances", "Lifestyle", "Sports", "Comedy",
)

// ---------------- Home ----------------

@Immutable
data class PodcastHomeUiState(
    val isLoading: Boolean = true,
    /** YouTube Music's own shelves, in its order: "Shows for you", History, Films, News... */
    val sections: List<PodcastSection> = emptyList(),
    val similarSeed: PodcastShow? = null,
    val similarShows: List<PodcastShow> = emptyList(),
    val error: String? = null,
)

@HiltViewModel
class PodcastHomeViewModel @Inject constructor(
    private val repository: PodcastRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(PodcastHomeUiState())
    val uiState: StateFlow<PodcastHomeUiState> = _uiState.asStateFlow()
    val recentShows: StateFlow<List<PodcastShow>> = repository.recentShows

    private var loadJob: Job? = null
    private var similarJob: Job? = null

    init {
        refresh()
    }

    fun refresh(force: Boolean = false) {
        loadJob?.cancel()
        val cached = if (force) null else repository.cachedHomeSections()
        _uiState.update { it.copy(isLoading = cached == null, sections = cached ?: it.sections, error = null) }
        loadJob = viewModelScope.launch {
            val sections = runCatching {
                repository.fetchHomeSections(force) { page ->
                    // Each page of categories shows as soon as it arrives.
                    _uiState.update { it.copy(sections = page, isLoading = false) }
                }
            }.getOrDefault(emptyList())
            _uiState.update {
                it.copy(
                    isLoading = false,
                    sections = sections.ifEmpty { it.sections },
                    error = if (sections.isEmpty() && it.sections.isEmpty()) "Couldn't load podcasts." else null,
                )
            }
        }
        // Recommendations load on their own so they never hold up the main shelves.
        similarJob?.cancel()
        val seed = repository.recentShows.value.firstOrNull()
        _uiState.update { it.copy(similarSeed = seed) }
        if (seed != null) {
            similarJob = viewModelScope.launch {
                val similar = repository.fetchSimilarShows(seed)
                _uiState.update { it.copy(similarShows = similar) }
            }
        }
    }
}

// ---------------- Category ----------------

@Immutable
data class PodcastCategoryUiState(
    val title: String = "",
    val isLoading: Boolean = true,
    val shows: List<PodcastShow> = emptyList(),
    val episodes: List<PodcastEpisode> = emptyList(),
    /** Next page of the topic search that extends YouTube's shelf; null when there's no more. */
    val moreToken: String? = null,
    val isLoadingMore: Boolean = false,
    val error: String? = null,
) {
    /** Shelves of shows (e.g. "Popular shows") grow with shows; every other category with episodes. */
    val isShowCategory: Boolean get() = episodes.isEmpty() && shows.isNotEmpty()
}

@HiltViewModel
class PodcastCategoryViewModel @Inject constructor(
    private val repository: PodcastRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(PodcastCategoryUiState())
    val uiState: StateFlow<PodcastCategoryUiState> = _uiState.asStateFlow()
    private var loadedTitle: String? = null
    private var moreJob: Job? = null

    private val searchQuery: String get() = "${_uiState.value.title} podcast"

    fun load(title: String) {
        if (title == loadedTitle) return
        loadedTitle = title
        val shelf = repository.findSection(title)
        _uiState.value = PodcastCategoryUiState(
            title = title,
            isLoading = true,
            shows = shelf?.shows.orEmpty(),
            episodes = shelf?.episodes.orEmpty(),
        )
        viewModelScope.launch {
            val full = shelf?.let { runCatching { repository.fetchCategory(it) }.getOrDefault(it) }
            val base = _uiState.value.copy(
                shows = full?.shows.orEmpty(),
                episodes = full?.episodes.orEmpty(),
            )
            // Extend with a topic search so the page keeps going past YouTube's shelf.
            val showsOnly = base.isShowCategory
            val firstPage = runCatching {
                if (showsOnly) repository.searchShowsPage(searchQuery).let { it.items.map { s -> s as Any } to it.continuation }
                else repository.searchEpisodesPage(searchQuery).let { it.items.map { e -> e as Any } to it.continuation }
            }.getOrNull()
            _uiState.value = merge(base, firstPage?.first.orEmpty(), firstPage?.second).copy(
                isLoading = false,
            ).let { if (it.shows.isEmpty() && it.episodes.isEmpty()) it.copy(error = "Nothing found in $title.") else it }
        }
    }

    fun loadMore() {
        val s = _uiState.value
        val token = s.moreToken ?: return
        if (s.isLoading || s.isLoadingMore || moreJob?.isActive == true) return
        _uiState.update { it.copy(isLoadingMore = true) }
        moreJob = viewModelScope.launch {
            val page = runCatching {
                if (s.isShowCategory) repository.searchShowsPage(searchQuery, token).let { it.items.map { x -> x as Any } to it.continuation }
                else repository.searchEpisodesPage(searchQuery, token).let { it.items.map { x -> x as Any } to it.continuation }
            }.getOrNull()
            _uiState.update { cur -> merge(cur, page?.first.orEmpty(), page?.second).copy(isLoadingMore = false) }
        }
    }

    private fun merge(state: PodcastCategoryUiState, items: List<Any>, token: String?): PodcastCategoryUiState {
        val knownShows = state.shows.map { it.browseId }.toSet()
        val knownEpisodes = state.episodes.map { it.videoId }.toSet()
        val newShows = items.filterIsInstance<PodcastShow>().filter { it.browseId !in knownShows }
        val newEpisodes = items.filterIsInstance<PodcastEpisode>().filter { it.videoId !in knownEpisodes }
        val added = newShows.size + newEpisodes.size
        return state.copy(
            shows = state.shows + newShows,
            episodes = state.episodes + newEpisodes,
            moreToken = token?.takeIf { added > 0 },
        )
    }
}

// ---------------- Search ----------------

enum class PodcastSearchTab(val label: String) { ALL("All"), SHOWS("Shows"), EPISODES("Episodes") }

@Immutable
data class PodcastSearchUiState(
    val query: String = "",
    val submittedQuery: String = "",
    val tab: PodcastSearchTab = PodcastSearchTab.ALL,
    val isLoading: Boolean = false,
    val shows: List<PodcastShow> = emptyList(),
    val episodes: List<PodcastEpisode> = emptyList(),
    val showsToken: String? = null,
    val episodesToken: String? = null,
    val isLoadingMoreShows: Boolean = false,
    val isLoadingMoreEpisodes: Boolean = false,
    val error: String? = null,
)

@HiltViewModel
class PodcastSearchViewModel @Inject constructor(
    private val repository: PodcastRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(PodcastSearchUiState())
    val uiState: StateFlow<PodcastSearchUiState> = _uiState.asStateFlow()
    val recentQueries: StateFlow<List<String>> = repository.recentQueries

    private var searchJob: Job? = null
    private var initialApplied = false

    fun applyInitialQuery(query: String?) {
        if (initialApplied) return
        initialApplied = true
        if (!query.isNullOrBlank()) submit(query)
    }

    fun onQueryChange(query: String) {
        _uiState.update { it.copy(query = query) }
        searchJob?.cancel()
        if (query.isBlank()) {
            _uiState.update { PodcastSearchUiState(tab = it.tab) }
            return
        }
        searchJob = viewModelScope.launch {
            delay(450)
            runSearch(query, remember = false)
        }
    }

    fun submit(query: String = _uiState.value.query) {
        if (query.isBlank()) return
        _uiState.update { it.copy(query = query) }
        searchJob?.cancel()
        searchJob = viewModelScope.launch { runSearch(query, remember = true) }
    }

    fun selectTab(tab: PodcastSearchTab) = _uiState.update { it.copy(tab = tab) }

    fun clearRecentQueries() = repository.clearQueries()

    private suspend fun runSearch(query: String, remember: Boolean) {
        val q = query.trim()
        if (remember) repository.rememberQuery(q)
        if (q == _uiState.value.submittedQuery && _uiState.value.error == null &&
            (_uiState.value.shows.isNotEmpty() || _uiState.value.episodes.isNotEmpty())
        ) return
        moreShowsJob?.cancel()
        moreEpisodesJob?.cancel()
        _uiState.update {
            it.copy(
                isLoading = true, error = null, submittedQuery = q,
                shows = emptyList(), episodes = emptyList(), showsToken = null, episodesToken = null,
                isLoadingMoreShows = false, isLoadingMoreEpisodes = false,
            )
        }
        try {
            val (showsPage, episodesPage) = coroutineScope {
                val shows = async { runCatching { repository.searchShowsPage(q) }.getOrNull() }
                val episodes = async { runCatching { repository.searchEpisodesPage(q) }.getOrNull() }
                shows.await() to episodes.await()
            }
            // If the podcast filter finds no shows, fall back to a broader podcast search.
            val shows = showsPage?.items?.takeIf { it.isNotEmpty() }
                ?: runCatching { repository.searchShows(q) }.getOrDefault(emptyList())
            val episodes = episodesPage?.items.orEmpty()
            _uiState.update {
                it.copy(
                    isLoading = false,
                    shows = shows.distinctBy { s -> s.browseId },
                    episodes = episodes.distinctBy { e -> e.videoId },
                    showsToken = showsPage?.continuation?.takeIf { showsPage.items.isNotEmpty() },
                    episodesToken = episodesPage?.continuation?.takeIf { episodes.isNotEmpty() },
                    error = if (shows.isEmpty() && episodes.isEmpty()) {
                        if (showsPage == null && episodesPage == null) "Search failed. Check your connection."
                        else "No podcasts found for \"$q\"."
                    } else null,
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _uiState.update { it.copy(isLoading = false, error = "Search failed. Check your connection.") }
        }
    }

    private var moreShowsJob: Job? = null
    private var moreEpisodesJob: Job? = null

    /** Next page of shows; called as the list nears its end, until YouTube has no more. */
    fun loadMoreShows() {
        val s = _uiState.value
        val token = s.showsToken ?: return
        if (s.isLoadingMoreShows || s.isLoading || moreShowsJob?.isActive == true) return
        val query = s.submittedQuery
        _uiState.update { it.copy(isLoadingMoreShows = true) }
        moreShowsJob = viewModelScope.launch {
            val page = runCatching { repository.searchShowsPage(query, token) }.getOrNull()
            _uiState.update { cur ->
                if (cur.submittedQuery != query) return@update cur
                val known = cur.shows.map { it.browseId }.toSet()
                val added = page?.items.orEmpty().filter { it.browseId !in known }
                cur.copy(
                    shows = cur.shows + added,
                    showsToken = page?.continuation?.takeIf { added.isNotEmpty() },
                    isLoadingMoreShows = false,
                )
            }
        }
    }

    fun loadMoreEpisodes() {
        val s = _uiState.value
        val token = s.episodesToken ?: return
        if (s.isLoadingMoreEpisodes || s.isLoading || moreEpisodesJob?.isActive == true) return
        val query = s.submittedQuery
        _uiState.update { it.copy(isLoadingMoreEpisodes = true) }
        moreEpisodesJob = viewModelScope.launch {
            val page = runCatching { repository.searchEpisodesPage(query, token) }.getOrNull()
            _uiState.update { cur ->
                if (cur.submittedQuery != query) return@update cur
                val known = cur.episodes.map { it.videoId }.toSet()
                val added = page?.items.orEmpty().filter { it.videoId !in known }
                cur.copy(
                    episodes = cur.episodes + added,
                    episodesToken = page?.continuation?.takeIf { added.isNotEmpty() },
                    isLoadingMoreEpisodes = false,
                )
            }
        }
    }
}

// ---------------- Show ----------------

sealed interface PodcastShowUiState {
    data object Loading : PodcastShowUiState
    data class Success(
        val page: PodcastShowPage,
        val newestFirst: Boolean = true,
        val isLoadingMore: Boolean = false,
    ) : PodcastShowUiState
    data class Error(val message: String) : PodcastShowUiState
}

@HiltViewModel
class PodcastShowViewModel @Inject constructor(
    private val repository: PodcastRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow<PodcastShowUiState>(PodcastShowUiState.Loading)
    val uiState: StateFlow<PodcastShowUiState> = _uiState.asStateFlow()
    private var browseId: String? = null

    fun load(id: String, force: Boolean = false) {
        if (!force && id == browseId && _uiState.value !is PodcastShowUiState.Error) return
        browseId = id
        _uiState.value = PodcastShowUiState.Loading
        viewModelScope.launch {
            val fallback = repository.recentShows.value.firstOrNull { it.browseId == id || it.playlistId == id }
            val page = runCatching { repository.fetchShow(id, fallback) }.getOrNull()
            _uiState.value = if (page == null) {
                PodcastShowUiState.Error("Couldn't load this podcast.")
            } else {
                repository.rememberShow(page.show)
                PodcastShowUiState.Success(page)
            }
        }
    }

    fun retry() = browseId?.let { load(it, force = true) }

    private var moreJob: Job? = null

    fun loadMore() {
        val s = _uiState.value as? PodcastShowUiState.Success ?: return
        if (s.isLoadingMore || s.page.continuation == null || moreJob?.isActive == true) return
        _uiState.value = s.copy(isLoadingMore = true)
        moreJob = viewModelScope.launch {
            val next = runCatching { repository.fetchMoreEpisodes(s.page) }.getOrDefault(s.page.copy(continuation = null))
            _uiState.update { cur ->
                if (cur is PodcastShowUiState.Success && cur.page.show.browseId == next.show.browseId) {
                    cur.copy(page = next, isLoadingMore = false)
                } else cur
            }
        }
    }

    fun toggleOrder() = _uiState.update { s ->
        if (s is PodcastShowUiState.Success) s.copy(newestFirst = !s.newestFirst) else s
    }
}
