package com.unshoo.pixelmusic.presentation.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.unshoo.pixelmusic.data.model.Song
import com.unshoo.pixelmusic.data.repository.ArtistImageRepository
import com.unshoo.pixelmusic.data.repository.MusicRepository
import com.unshoo.pixelmusic.data.stats.ListeningInsights
import com.unshoo.pixelmusic.data.stats.PlaybackStatsRepository
import com.unshoo.pixelmusic.data.stats.PlaybackStatsRepository.PlaybackEvent
import com.unshoo.pixelmusic.data.stats.PlaybackStatsRepository.PlaybackStatsSummary
import com.unshoo.pixelmusic.data.stats.PlaybackStatsRepository.SongPlaybackSummary
import com.unshoo.pixelmusic.data.stats.StatsTimeRange
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.TemporalAdjusters
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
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
class ListeningInsightsViewModel @Inject constructor(
    @ApplicationContext context: Context,
    private val statsRepository: PlaybackStatsRepository,
    private val musicRepository: MusicRepository,
    private val artistImageRepository: ArtistImageRepository
) : ViewModel() {

    enum class Archetype { Explorer, Repeater, NightOwl, EarlyRiser, Balanced }

    data class DayDetail(
        val date: LocalDate,
        val totalMs: Long,
        val plays: Int,
        val tracks: Int,
        val sessions: List<ListeningInsights.ListeningSession>,
        val windows: List<Long>,
        val topSongs: List<SongPlaybackSummary>
    )

    data class DailyLogState(
        val today: LocalDate = LocalDate.now(),
        val visibleMonth: YearMonth = YearMonth.now(),
        val selectedDate: LocalDate = LocalDate.now(),
        val dayTotals: Map<LocalDate, Long> = emptyMap(),
        val goalMinutes: Int = DEFAULT_GOAL_MINUTES,
        val monthListeningMs: Long = 0L,
        val monthActiveDays: Int = 0,
        val monthDayCount: Int = 0,
        val monthGoalMetDays: Int = 0,
        val bestDay: LocalDate? = null,
        val bestDayMs: Long = 0L,
        val day: DayDetail? = null
    ) {
        val goalMs: Long get() = TimeUnit.MINUTES.toMillis(goalMinutes.toLong())
    }

    data class InsightsState(
        val range: StatsTimeRange = StatsTimeRange.WEEK,
        val summary: PlaybackStatsSummary? = null,
        val previous: PlaybackStatsSummary? = null,
        val heatmap: List<List<Long>> = emptyList(),
        val newTracks: Int = 0,
        val bestNewFind: SongPlaybackSummary? = null,
        val archetype: Archetype? = null,
        val favoriteDay: DayOfWeek? = null,
        val peakWindow: Int? = null
    )

    data class UiState(
        val isLoading: Boolean = true,
        val daily: DailyLogState = DailyLogState(),
        val insights: InsightsState = InsightsState()
    )

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val zoneId: ZoneId get() = ZoneId.systemDefault()

    private val _uiState = MutableStateFlow(
        UiState(daily = DailyLogState(goalMinutes = prefs.getInt(KEY_GOAL_MINUTES, DEFAULT_GOAL_MINUTES)))
    )
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    private val _artistImages = MutableStateFlow<Map<String, String>>(emptyMap())
    val artistImages: StateFlow<Map<String, String>> = _artistImages.asStateFlow()

    private var events: List<PlaybackEvent> = emptyList()
    private var songs: List<Song> = emptyList()
    private var dayTotals: Map<LocalDate, Long> = emptyMap()
    private var firstPlays: Map<String, Long> = emptyMap()
    private var dayJob: Job? = null
    private var insightsJob: Job? = null
    private var reloadJob: Job? = null
    @Volatile
    private var lastToday: LocalDate = LocalDate.now()

    init {
        reload()
        scheduleMidnightRollover()
        viewModelScope.launch {
            statsRepository.refreshFlow.drop(1).collectLatest { reload() }
        }
    }

    fun refreshIfDateChanged() {
        val today = LocalDate.now()
        if (today == lastToday) return
        val previousToday = lastToday
        lastToday = today
        _uiState.update { state ->
            val advanceSelected = state.daily.selectedDate == previousToday
            val newSelected = if (advanceSelected) today else state.daily.selectedDate
            val newMonth = if (state.daily.visibleMonth == YearMonth.from(previousToday) && advanceSelected) {
                YearMonth.from(today)
            } else {
                state.daily.visibleMonth
            }
            state.copy(
                daily = state.daily.copy(
                    today = today,
                    selectedDate = newSelected,
                    visibleMonth = newMonth
                )
            )
        }
        reload()
    }

    private fun scheduleMidnightRollover() {
        viewModelScope.launch {
            while (isActive) {
                val zone = zoneId
                val now = ZonedDateTime.now(zone)
                val nextMidnight = now.toLocalDate().plusDays(1).atStartOfDay(zone)
                val waitMs = Duration.between(now, nextMidnight).toMillis().coerceAtLeast(1_000L) + 250L
                delay(waitMs)
                refreshIfDateChanged()
            }
        }
    }

    private fun reload() {
        reloadJob?.cancel()
        reloadJob = viewModelScope.launch {
            lastToday = LocalDate.now()
            runCatching {
                withContext(Dispatchers.IO) {
                    events = statsRepository.loadEventsSnapshot()
                    if (songs.isEmpty()) songs = musicRepository.getAllSongsOnce()
                }
                withContext(Dispatchers.Default) {
                    val spans = statsRepository.mergedSpans(
                        statsRepository.segmentsBetween(events, null, Long.MAX_VALUE)
                    )
                    dayTotals = ListeningInsights.dayTotals(spans, zoneId)
                    firstPlays = ListeningInsights.firstPlayBySong(events)
                }
            }.onFailure {
                if (it is CancellationException) throw it
                Timber.e(it, "Failed to load listening insights")
            }
            _uiState.update { it.copy(isLoading = false) }
            refreshDaily()
            refreshInsights()
        }
    }

    // ---- Daily log -------------------------------------------------------

    fun selectDate(date: LocalDate) {
        if (date.isAfter(LocalDate.now())) return
        _uiState.update {
            it.copy(daily = it.daily.copy(selectedDate = date, visibleMonth = YearMonth.from(date)))
        }
        refreshDaily()
    }

    fun showMonth(month: YearMonth) {
        if (month.isAfter(YearMonth.now())) return
        _uiState.update { it.copy(daily = it.daily.copy(visibleMonth = month)) }
        refreshDaily(dayChanged = false)
    }

    fun setGoalMinutes(minutes: Int) {
        prefs.edit().putInt(KEY_GOAL_MINUTES, minutes).apply()
        _uiState.update { it.copy(daily = it.daily.copy(goalMinutes = minutes)) }
        refreshDaily(dayChanged = false)
    }

    private fun refreshDaily(dayChanged: Boolean = true) {
        val current = _uiState.value.daily
        val today = LocalDate.now()
        val month = current.visibleMonth
        val goalMs = current.goalMs
        val lastCountedDay = when {
            month == YearMonth.from(today) -> today.dayOfMonth
            month.isBefore(YearMonth.from(today)) -> month.lengthOfMonth()
            else -> 0
        }
        val monthDays = (1..lastCountedDay).map { month.atDay(it) }
        val monthEntries = monthDays.mapNotNull { date -> dayTotals[date]?.takeIf { it > 0 }?.let { date to it } }
        val best = monthEntries.maxByOrNull { it.second }
        _uiState.update {
            it.copy(
                daily = it.daily.copy(
                    today = today,
                    dayTotals = dayTotals,
                    monthListeningMs = monthEntries.sumOf { entry -> entry.second },
                    monthActiveDays = monthEntries.size,
                    monthDayCount = lastCountedDay,
                    monthGoalMetDays = monthEntries.count { entry -> entry.second >= goalMs },
                    bestDay = best?.first,
                    bestDayMs = best?.second ?: 0L
                )
            )
        }
        if (!dayChanged && _uiState.value.daily.day?.date == current.selectedDate) return

        val date = current.selectedDate
        dayJob?.cancel()
        dayJob = viewModelScope.launch {
            val detail = withContext(Dispatchers.Default) { buildDayDetail(date) }
            _uiState.update { state ->
                if (state.daily.selectedDate != date) state
                else state.copy(daily = state.daily.copy(day = detail))
            }
        }
    }

    private fun buildDayDetail(date: LocalDate): DayDetail {
        val start = date.atStartOfDay(zoneId).toInstant().toEpochMilli()
        val end = minOf(
            date.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli(),
            System.currentTimeMillis()
        ).coerceAtLeast(start)
        val segments = statsRepository.segmentsBetween(events, start, end)
        val spans = statsRepository.mergedSpans(segments)
        val summary = statsRepository.summaryBetween(StatsTimeRange.DAY, songs, events, start, end, zoneId)
        return DayDetail(
            date = date,
            totalMs = spans.sumOf { it.durationMs },
            plays = segments.size,
            tracks = segments.map { it.songId }.distinct().size,
            sessions = ListeningInsights.sessions(segments, statsRepository::mergedSpans),
            windows = ListeningInsights.windowTotals(spans, zoneId).toList(),
            topSongs = summary.topSongs
        )
    }

    // ---- Insights --------------------------------------------------------

    fun selectInsightsRange(range: StatsTimeRange) {
        _uiState.update { it.copy(insights = it.insights.copy(range = range)) }
        refreshInsights()
    }

    private fun refreshInsights() {
        val range = _uiState.value.insights.range
        insightsJob?.cancel()
        insightsJob = viewModelScope.launch {
            val result = runCatching {
                withContext(Dispatchers.Default) { buildInsights(range) }
            }.onFailure {
                if (it is CancellationException) throw it
                Timber.e(it, "Failed to build insights for %s", range)
            }.getOrNull() ?: return@launch
            _uiState.update { it.copy(insights = result) }
            loadArtistImages(result.summary)
        }
    }

    private fun buildInsights(range: StatsTimeRange): InsightsState {
        val now = System.currentTimeMillis()
        val (start, end) = statsRepository.rangeBounds(range, events, now, zoneId)
        val summary = statsRepository.summaryBetween(range, songs, events, start, end, zoneId)
        val previous = ListeningInsights.previousPeriod(range, start, end, zoneId)?.let { (prevStart, prevEnd) ->
            statsRepository.summaryBetween(range, songs, events, prevStart, prevEnd, zoneId)
        }
        val spans = statsRepository.mergedSpans(statsRepository.segmentsBetween(events, start, end))
        val grid = ListeningInsights.weekdayWindowGrid(spans, zoneId)

        val newSongs = if (start == null) summary.songs else summary.songs.filter { song ->
            (firstPlays[song.songId] ?: Long.MIN_VALUE) >= start
        }
        val bestNewFind = newSongs.maxWithOrNull(
            compareBy<SongPlaybackSummary> { it.playCount }.thenBy { it.totalDurationMs }
        )

        val dayTotalsByWeekday = grid.map { it.sum() }
        val favoriteDay = dayTotalsByWeekday.withIndex()
            .filter { it.value > 0L }
            .maxByOrNull { it.value }
            ?.let { DayOfWeek.of(it.index + 1) }
        val windowTotals = (0 until ListeningInsights.WINDOW_COUNT).map { w -> grid.sumOf { it[w] } }
        val peakWindow = windowTotals.withIndex().filter { it.value > 0L }.maxByOrNull { it.value }?.index

        return InsightsState(
            range = range,
            summary = summary,
            previous = previous,
            heatmap = grid.map { it.toList() },
            newTracks = newSongs.size,
            bestNewFind = bestNewFind,
            archetype = archetypeFor(summary, peakWindow),
            favoriteDay = favoriteDay,
            peakWindow = peakWindow
        )
    }

    private fun archetypeFor(summary: PlaybackStatsSummary, peakWindow: Int?): Archetype? {
        if (summary.totalPlayCount == 0 || summary.totalDurationMs <= 0L) return null
        val playsPerTrack = summary.totalPlayCount.toDouble() / summary.uniqueSongs.coerceAtLeast(1)
        val topShare = (summary.songs.firstOrNull()?.totalDurationMs ?: 0L).toDouble() / summary.totalDurationMs
        return when {
            summary.uniqueSongs >= 4 && playsPerTrack <= 1.3 -> Archetype.Explorer
            summary.totalPlayCount >= 3 && topShare >= 0.4 -> Archetype.Repeater
            peakWindow == 0 || peakWindow == 5 -> Archetype.NightOwl
            peakWindow == 1 || peakWindow == 2 -> Archetype.EarlyRiser
            else -> Archetype.Balanced
        }
    }

    private fun loadArtistImages(summary: PlaybackStatsSummary?) {
        val names = summary?.topArtists?.map { it.artist }.orEmpty()
        if (names.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            names.forEach { name ->
                val key = name.trim().lowercase()
                if (_artistImages.value.containsKey(key)) return@forEach
                val url = runCatching { artistImageRepository.getArtistImageUrl(name, -1L) }.getOrNull()
                if (!url.isNullOrBlank()) _artistImages.update { it + (key to url) }
            }
        }
    }

    fun refresh() = statsRepository.requestRefresh()

    companion object {
        private const val PREFS_NAME = "listening_insights"
        private const val KEY_GOAL_MINUTES = "daily_goal_minutes"
        const val DEFAULT_GOAL_MINUTES = 30
        val GOAL_OPTIONS = listOf(15, 30, 45, 60, 90)

        fun weekOf(date: LocalDate): List<LocalDate> {
            val monday = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            return (0L until 7L).map { monday.plusDays(it) }
        }
    }
}
