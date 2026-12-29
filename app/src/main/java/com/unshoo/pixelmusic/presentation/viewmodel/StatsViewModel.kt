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
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import com.unshoo.pixelmusic.data.preferences.WrappedStore
import com.unshoo.pixelmusic.data.preferences.RecapCard
import com.unshoo.pixelmusic.data.preferences.WrappedPeriod
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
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

    data class WrappedPreview(
        val period: WrappedPeriod,
        val minutes: Long,
        val days: Int,
        val songs: Int,
        val artist: String?,
        val art: String?,
    )

    // The card needs only local totals and the first cover, never a story player or network lookup.
    fun wrappedCard(context: android.content.Context, home: Boolean) =
        combine(WrappedStore.observe(context), playbackStatsRepository.refreshFlow) { prefs, _ ->
            val today = LocalDate.now()
            if (!prefs.visible(home, today)) return@combine null
            val period = WrappedPeriod.latest(prefs.monthly, today)
            val zone = ZoneId.systemDefault()
            val summary = playbackStatsRepository.summaryBetween(
                if (period.monthly) StatsTimeRange.MONTH else StatsTimeRange.YEAR,
                loadSongs(), playbackStatsRepository.loadEventsSnapshot(),
                period.start.atStartOfDay(zone).toInstant().toEpochMilli(),
                minOf(System.currentTimeMillis(), period.next.atStartOfDay(zone).toInstant().toEpochMilli() - 1), zone
            )
            if (summary.totalDurationMs < com.unshoo.pixelmusic.data.preferences.RECAP_MIN_MS) {
                if ((if (home) prefs.home else prefs.stats) != RecapCard.ALWAYS) return@combine null
                return@combine WrappedPreview(period, 0L, 0, 0, null, null)
            }
            WrappedPreview(period, summary.totalDurationMs / 60_000, summary.activeDays,
                summary.uniqueSongs, summary.topArtists.firstOrNull()?.artist, summary.topSongs.firstOrNull()?.albumArtUri)
        }.flowOn(Dispatchers.IO)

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
    private var hasUserSelectedRange = false
    @Volatile
    private var lastLoadedDate: LocalDate = LocalDate.now()
    private var rangeJob: Job? = null
    private var weeklyOverviewJob: Job? = null
    private var homeOverviewJob: Job? = null

    init {
        observeStatsRefreshFlow()
        scheduleMidnightRollover()
        viewModelScope.launch {
            AppReadinessSignal.awaitReady()
            refreshHomeOverview()
        }
    }

    fun onRangeSelected(range: StatsTimeRange) {
        hasUserSelectedRange = true
        if (range == _uiState.value.selectedRange && !_uiState.value.isLoading) {
            return
        }
        refreshRange(
            range = range,
            showLoading = true,
            updateWeeklyOverview = range == StatsTimeRange.WEEK,
            allowFallbackToNonEmpty = false
        )
    }

    fun refreshWeeklyOverview() {
        weeklyOverviewJob?.cancel()
        weeklyOverviewJob = viewModelScope.launch {
            try {
                val summary = withContext(Dispatchers.IO) {
                    val songs = loadSongs()
                    playbackStatsRepository.loadSummary(StatsTimeRange.WEEK, songs)
                }
                _weeklyOverview.value = summary
            } catch (ce: CancellationException) {
                throw ce
            } catch (throwable: Throwable) {
                Timber.e(throwable, "Failed to load weekly stats overview")
            }
        }
    }

    /** Summary used by the Home "Most listened" card, for the range picked in Customize Home. */
    private val _mostListenedOverview = MutableStateFlow<PlaybackStatsSummary?>(null)
    val mostListenedOverview: StateFlow<PlaybackStatsSummary?> = _mostListenedOverview.asStateFlow()
    private var mostListenedRange: StatsTimeRange? = null
    private var mostListenedLoadedDate: LocalDate? = null
    private var mostListenedJob: Job? = null

    fun loadMostListened(range: StatsTimeRange, force: Boolean = false) {
        val today = LocalDate.now()
        if (!force && range == mostListenedRange && mostListenedLoadedDate == today && _mostListenedOverview.value != null) {
            return
        }
        mostListenedRange = range
        mostListenedJob?.cancel()
        mostListenedJob = viewModelScope.launch {
            AppReadinessSignal.awaitReady()
            try {
                val summary = withContext(Dispatchers.IO) {
                    playbackStatsRepository.loadSummary(range, loadSongs())
                }
                mostListenedLoadedDate = LocalDate.now()
                _mostListenedOverview.value = summary
                loadArtistImages(summary)
            } catch (ce: CancellationException) {
                throw ce
            } catch (throwable: Throwable) {
                Timber.e(throwable, "Failed to load most listened overview")
            }
        }
    }

    fun refreshHomeOverview() {
        homeOverviewJob?.cancel()
        homeOverviewJob = viewModelScope.launch {
            try {
                val summary = withContext(Dispatchers.IO) {
                    val songs = loadSongs()
                    for (range in HomeOverviewRanges) {
                        val candidate = playbackStatsRepository.loadSummary(range, songs)
                        if (candidate.hasListeningActivity()) {
                            return@withContext candidate
                        }
                    }
                    null
                }
                lastLoadedDate = LocalDate.now()
                _homeOverview.value = summary
                loadArtistImages(summary)
            } catch (ce: CancellationException) {
                throw ce
            } catch (throwable: Throwable) {
                Timber.e(throwable, "Failed to load home stats overview")
            }
        }
    }

    fun refreshIfDateChanged() {
        val today = LocalDate.now()
        val mostListenedStale = mostListenedRange != null && mostListenedLoadedDate != today
        if (today == lastLoadedDate && !mostListenedStale) return
        lastLoadedDate = today
        refreshHomeOverview()
        mostListenedRange?.let { loadMostListened(it, force = true) }
        val currentState = _uiState.value
        if (currentState.summary != null || !currentState.isLoading) {
            refreshRange(
                range = currentState.selectedRange,
                showLoading = false,
                updateWeeklyOverview = currentState.selectedRange == StatsTimeRange.WEEK,
                allowFallbackToNonEmpty = !hasUserSelectedRange
            )
            if (currentState.selectedRange != StatsTimeRange.WEEK) {
                refreshWeeklyOverview()
            }
        }
    }

    private fun scheduleMidnightRollover() {
        viewModelScope.launch {
            while (isActive) {
                val zoneId = ZoneId.systemDefault()
                val now = ZonedDateTime.now(zoneId)
                val nextMidnight = now.toLocalDate().plusDays(1).atStartOfDay(zoneId)
                val waitMs = Duration.between(now, nextMidnight).toMillis().coerceAtLeast(1_000L) + 250L
                delay(waitMs)
                refreshIfDateChanged()
            }
        }
    }

    private fun refreshRange(
        range: StatsTimeRange,
        showLoading: Boolean = true,
        updateWeeklyOverview: Boolean = false,
        allowFallbackToNonEmpty: Boolean = false
    ) {
        rangeJob?.cancel()
        rangeJob = viewModelScope.launch {
            if (showLoading) {
                _uiState.update { it.copy(isLoading = true, isRefreshing = false, selectedRange = range) }
            } else {
                _uiState.update { it.copy(isRefreshing = true, selectedRange = range) }
            }
            var loaded: PlaybackStatsSummary? = null
            var resolvedRange = range
            try {
                val result = withContext(Dispatchers.IO) {
                    val songs = loadSongs()
                    val primary = playbackStatsRepository.loadSummary(range, songs)
                    if (allowFallbackToNonEmpty && range == StatsTimeRange.WEEK && !primary.hasListeningActivity()) {
                        for (candidateRange in HomeOverviewRanges.drop(1)) {
                            val candidate = playbackStatsRepository.loadSummary(candidateRange, songs)
                            if (candidate.hasListeningActivity()) {
                                return@withContext candidate
                            }
                        }
                    }
                    primary
                }
                loaded = result
                resolvedRange = result.range
                lastLoadedDate = LocalDate.now()
                loadArtistImages(result)
                if (updateWeeklyOverview && resolvedRange == StatsTimeRange.WEEK) {
                    _weeklyOverview.value = result
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (throwable: Throwable) {
                Timber.e(throwable, "Failed to load stats for range %s", range)
            }
            _uiState.update { current ->
                current.copy(
                    isLoading = false,
                    isRefreshing = false,
                    summary = loaded ?: current.summary,
                    selectedRange = resolvedRange
                )
            }
            loaded?.let { resolveMissingGenres(resolvedRange, it) }
        }
    }

    private var genreJob: Job? = null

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
                    lastLoadedDate = LocalDate.now()
                    val selectedRange = _uiState.value.selectedRange
                    refreshRange(
                        range = selectedRange,
                        showLoading = false,
                        updateWeeklyOverview = selectedRange == StatsTimeRange.WEEK,
                        allowFallbackToNonEmpty = !hasUserSelectedRange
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
