package com.unshoo.pixelmusic.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.unshoo.pixelmusic.data.model.Song
import com.unshoo.pixelmusic.data.repository.MusicRepository
import com.unshoo.pixelmusic.data.stats.PlaybackStatsRepository
import com.unshoo.pixelmusic.data.stats.PlaybackStatsRepository.PlaybackStatsSummary
import com.unshoo.pixelmusic.data.stats.StatsTimeRange
import com.unshoo.pixelmusic.utils.AppReadinessSignal
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber

@HiltViewModel
class StatsViewModel @Inject constructor(
    private val playbackStatsRepository: PlaybackStatsRepository,
    private val musicRepository: MusicRepository,
    private val artistImageRepository: com.unshoo.pixelmusic.data.repository.ArtistImageRepository,
    private val genreResolver: com.unshoo.pixelmusic.data.stats.WrappedGenreResolver,
) : ViewModel() {

    data class StatsUiState(
        val selectedRange: StatsTimeRange = StatsTimeRange.WEEK,
        val isLoading: Boolean = true,
        val isRefreshing: Boolean = false,
        val summary: PlaybackStatsSummary? = null,
        val availableRanges: List<StatsTimeRange> = StatsTimeRange.entries
    )

    private val _uiState = MutableStateFlow(StatsUiState())
    val uiState: StateFlow<StatsUiState> = _uiState.asStateFlow()

    private val _weeklyOverview = MutableStateFlow<PlaybackStatsSummary?>(null)
    val weeklyOverview: StateFlow<PlaybackStatsSummary?> = _weeklyOverview.asStateFlow()

    private val _homeOverview = MutableStateFlow<PlaybackStatsSummary?>(null)
    val homeOverview: StateFlow<PlaybackStatsSummary?> = _homeOverview.asStateFlow()

    /** Artist name (lowercased) -> photo URL for the home "Most played" artists tab. */
    private val _artistImages = MutableStateFlow<Map<String, String>>(emptyMap())
    val artistImages: StateFlow<Map<String, String>> = _artistImages.asStateFlow()

    private fun loadArtistImages(summary: PlaybackStatsSummary?) {
        val names = summary?.topArtists?.map { it.artist }.orEmpty()
        if (names.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            names.forEach { name ->
                val key = name.trim().lowercase()
                if (_artistImages.value.containsKey(key)) return@forEach
                val url = runCatching { artistImageRepository.getArtistImageUrl(name, -1L) }.getOrNull()
                if (!url.isNullOrBlank()) {
                    _artistImages.update { it + (key to url) }
                }
            }
        }
    }

    @Volatile
    private var cachedSongs: List<Song>? = null

    init {
        observeStatsRefreshFlow()
        viewModelScope.launch {
            AppReadinessSignal.awaitReady()
            refreshHomeOverview()
        }
    }

    fun onRangeSelected(range: StatsTimeRange) {
        if (range == _uiState.value.selectedRange && !_uiState.value.isLoading) {
            return
        }
        refreshRange(
            range = range,
            showLoading = true,
            updateWeeklyOverview = range == StatsTimeRange.WEEK
        )
    }

    fun refreshWeeklyOverview() {
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val songs = loadSongs()
                    playbackStatsRepository.loadSummary(StatsTimeRange.WEEK, songs)
                }
            }.onSuccess { summary ->
                _weeklyOverview.value = summary
            }.onFailure { throwable ->
                Timber.e(throwable, "Failed to load weekly stats overview")
                _weeklyOverview.value = null
            }
        }
    }

    /** Summary used by the Home "Most listened" card, for the range picked in Customize Home. */
    private val _mostListenedOverview = MutableStateFlow<PlaybackStatsSummary?>(null)
    val mostListenedOverview: StateFlow<PlaybackStatsSummary?> = _mostListenedOverview.asStateFlow()
    private var mostListenedRange: StatsTimeRange? = null
    private var mostListenedJob: kotlinx.coroutines.Job? = null

    fun loadMostListened(range: StatsTimeRange, force: Boolean = false) {
        if (!force && range == mostListenedRange && _mostListenedOverview.value != null) return
        mostListenedRange = range
        mostListenedJob?.cancel()
        mostListenedJob = viewModelScope.launch {
            AppReadinessSignal.awaitReady()
            runCatching {
                withContext(Dispatchers.IO) {
                    playbackStatsRepository.loadSummary(range, loadSongs())
                }
            }.onSuccess { summary ->
                _mostListenedOverview.value = summary
                loadArtistImages(summary)
            }.onFailure { throwable ->
                if (throwable is kotlinx.coroutines.CancellationException) throw throwable
                Timber.e(throwable, "Failed to load most listened overview")
            }
        }
    }

    fun refreshHomeOverview() {
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val songs = loadSongs()
                    for (range in HomeOverviewRanges) {
                        val summary = playbackStatsRepository.loadSummary(range, songs)
                        if (summary.hasListeningActivity()) {
                            return@withContext summary
                        }
                    }
                    null
                }
            }.onSuccess { summary ->
                _homeOverview.value = summary
                loadArtistImages(summary)
            }.onFailure { throwable ->
                Timber.e(throwable, "Failed to load home stats overview")
                _homeOverview.value = null
            }
        }
    }

    private fun refreshRange(
        range: StatsTimeRange,
        showLoading: Boolean = true,
        updateWeeklyOverview: Boolean = false
    ) {
        viewModelScope.launch {
            if (showLoading) {
                _uiState.update { it.copy(isLoading = true, isRefreshing = false, selectedRange = range) }
            } else {
                _uiState.update { it.copy(isRefreshing = true, selectedRange = range) }
            }
            val summary = runCatching {
                withContext(Dispatchers.IO) {
                    val songs = loadSongs()
                    playbackStatsRepository.loadSummary(range, songs)
                }
            }
            summary.getOrNull()?.let { loaded ->
                loadArtistImages(loaded)
                if (updateWeeklyOverview) {
                    _weeklyOverview.value = loaded
                }
            }
            _uiState.update { current ->
                current.copy(
                    isLoading = false,
                    isRefreshing = false,
                    summary = summary.getOrNull(),
                    selectedRange = range
                )
            }
            summary.exceptionOrNull()?.let { Timber.e(it, "Failed to load stats for range %s", range) }
            summary.getOrNull()?.let { resolveMissingGenres(range, it) }
        }
    }

    private var genreJob: kotlinx.coroutines.Job? = null

    /**
     * Streamed songs have no genre tag, so look up the most played ones (saved on the device,
     * shared with the song info sheet) and rebuild the summary once new genres are known.
     */
    private fun resolveMissingGenres(range: StatsTimeRange, summary: PlaybackStatsSummary) {
        if (summary.songs.isEmpty()) return
        genreJob?.cancel()
        genreJob = viewModelScope.launch(Dispatchers.IO) {
            val known = summary.topGenres.sumOf { it.playCount }
            runCatching {
                val library = loadSongs().associateBy { it.id }
                genreResolver.resolve(summary.songs, library)
            }
            val updated = runCatching { playbackStatsRepository.loadSummary(range, loadSongs()) }.getOrNull()
                ?: return@launch
            if (updated.topGenres.sumOf { it.playCount } != known && _uiState.value.selectedRange == range) {
                _uiState.update { it.copy(summary = updated) }
            }
        }
    }

    private fun observeStatsRefreshFlow() {
        viewModelScope.launch {
            playbackStatsRepository.refreshFlow
                .drop(1)
                .collectLatest {
                    val selectedRange = _uiState.value.selectedRange
                    refreshRange(
                        range = selectedRange,
                        showLoading = false,
                        updateWeeklyOverview = selectedRange == StatsTimeRange.WEEK
                    )
                    if (selectedRange != StatsTimeRange.WEEK) {
                        refreshWeeklyOverview()
                    }
                    refreshHomeOverview()
                    mostListenedRange?.let { loadMostListened(it, force = true) }
                }
        }
    }

    fun requestStatsRefresh() {
        playbackStatsRepository.requestRefresh()
    }

    fun forceRegenerateStats() {
        cachedSongs = null
        playbackStatsRepository.requestRefresh()
    }

    private suspend fun loadSongs(): List<Song> {
        cachedSongs?.let { existing ->
            if (existing.isNotEmpty()) return existing
        }
        val songs = musicRepository.getAllSongsOnce()
        cachedSongs = songs
        return songs
    }

    private fun PlaybackStatsSummary.hasListeningActivity(): Boolean {
        return totalDurationMs > 0L ||
            totalPlayCount > 0 ||
            uniqueSongs > 0 ||
            activeDays > 0 ||
            totalSessions > 0
    }

    private companion object {
        val HomeOverviewRanges = listOf(
            StatsTimeRange.WEEK,
            StatsTimeRange.MONTH,
            StatsTimeRange.YEAR,
            StatsTimeRange.ALL
        )
    }
}
