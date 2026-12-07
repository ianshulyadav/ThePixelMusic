package com.unshoo.pixelmusic.data.stats

import com.unshoo.pixelmusic.data.stats.PlaybackStatsRepository.PlaybackSegment
import com.unshoo.pixelmusic.data.stats.PlaybackStatsRepository.PlaybackSpan
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit
import kotlin.math.max
import kotlin.math.min

/** Pure helpers behind the Listening Insights screen. Everything works on local dates. */
object ListeningInsights {

    /** Six four-hour windows: 12 AM, 4 AM, 8 AM, 12 PM, 4 PM, 8 PM. */
    const val WINDOW_COUNT = 6
    private const val WINDOW_HOURS = 4
    private val SESSION_GAP_MS = TimeUnit.MINUTES.toMillis(30)

    data class ListeningSession(
        val startMillis: Long,
        val endMillis: Long,
        val durationMs: Long,
        val trackCount: Int
    )

    /** Listening time per local date, across [spans]. */
    fun dayTotals(spans: List<PlaybackSpan>, zoneId: ZoneId): Map<LocalDate, Long> {
        val totals = HashMap<LocalDate, Long>()
        spans.forEach { span ->
            var cursor = span.startMillis
            while (cursor < span.endMillis) {
                val date = Instant.ofEpochMilli(cursor).atZone(zoneId).toLocalDate()
                val nextDay = date.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
                val sliceEnd = min(span.endMillis, nextDay)
                totals[date] = (totals[date] ?: 0L) + (sliceEnd - cursor)
                cursor = sliceEnd
            }
        }
        return totals
    }

    /** Listening time in each four-hour window of the day, summed over [spans]. */
    fun windowTotals(spans: List<PlaybackSpan>, zoneId: ZoneId): LongArray {
        val totals = LongArray(WINDOW_COUNT)
        forEachWindowSlice(spans, zoneId) { _, window, duration -> totals[window] += duration }
        return totals
    }

    /** Listening time by weekday (rows, Monday first) and four-hour window (columns). */
    fun weekdayWindowGrid(spans: List<PlaybackSpan>, zoneId: ZoneId): Array<LongArray> {
        val grid = Array(7) { LongArray(WINDOW_COUNT) }
        forEachWindowSlice(spans, zoneId) { dateTime, window, duration ->
            grid[dateTime.dayOfWeek.value - 1][window] += duration
        }
        return grid
    }

    private inline fun forEachWindowSlice(
        spans: List<PlaybackSpan>,
        zoneId: ZoneId,
        action: (ZonedDateTime, Int, Long) -> Unit
    ) {
        spans.forEach { span ->
            var cursor = span.startMillis
            while (cursor < span.endMillis) {
                val dateTime = Instant.ofEpochMilli(cursor).atZone(zoneId)
                val window = (dateTime.hour / WINDOW_HOURS).coerceIn(0, WINDOW_COUNT - 1)
                val windowEnd = dateTime.toLocalDate()
                    .atStartOfDay(zoneId)
                    .plusHours(((window + 1) * WINDOW_HOURS).toLong())
                    .toInstant()
                    .toEpochMilli()
                val sliceEnd = min(span.endMillis, max(windowEnd, cursor + 1))
                action(dateTime, window, sliceEnd - cursor)
                cursor = sliceEnd
            }
        }
    }

    /** Groups [segments] into sessions; a new one starts after a 30-minute break. */
    fun sessions(
        segments: List<PlaybackSegment>,
        mergeSpans: (List<PlaybackSegment>) -> List<PlaybackSpan>
    ): List<ListeningSession> {
        if (segments.isEmpty()) return emptyList()
        val sorted = segments.sortedBy { it.startMillis }
        val groups = mutableListOf<MutableList<PlaybackSegment>>()
        var groupEnd = Long.MIN_VALUE
        sorted.forEach { segment ->
            if (groups.isEmpty() || segment.startMillis - groupEnd > SESSION_GAP_MS) {
                groups += mutableListOf(segment)
            } else {
                groups.last() += segment
            }
            groupEnd = max(groupEnd, segment.endMillis)
        }
        return groups.map { group ->
            ListeningSession(
                startMillis = group.minOf { it.startMillis },
                endMillis = group.maxOf { it.endMillis },
                durationMs = mergeSpans(group).sumOf { it.durationMs },
                trackCount = group.map { it.songId }.distinct().size
            )
        }
    }

    /** Start of the same stretch one period earlier, e.g. last Monday to this time last week. */
    fun previousPeriod(
        range: StatsTimeRange,
        startMillis: Long?,
        endMillis: Long,
        zoneId: ZoneId
    ): Pair<Long, Long>? {
        if (startMillis == null || range == StatsTimeRange.ALL) return null
        val start = Instant.ofEpochMilli(startMillis).atZone(zoneId)
        val end = Instant.ofEpochMilli(endMillis).atZone(zoneId)
        val shift: (ZonedDateTime) -> ZonedDateTime = when (range) {
            StatsTimeRange.DAY -> { t -> t.minusDays(1) }
            StatsTimeRange.WEEK -> { t -> t.minusWeeks(1) }
            StatsTimeRange.MONTH -> { t -> t.minusMonths(1) }
            StatsTimeRange.YEAR -> { t -> t.minusYears(1) }
            StatsTimeRange.ALL -> return null
        }
        val previousStart = shift(start).toInstant().toEpochMilli()
        val previousEnd = min(shift(end).toInstant().toEpochMilli(), startMillis)
        return previousStart to max(previousStart, previousEnd)
    }

    /** First time each song was ever played. */
    fun firstPlayBySong(events: List<PlaybackStatsRepository.PlaybackEvent>): Map<String, Long> {
        val firsts = HashMap<String, Long>()
        events.forEach { event ->
            val start = event.startTimestamp ?: (event.timestamp - event.durationMs)
            val current = firsts[event.songId]
            if (current == null || start < current) firsts[event.songId] = start
        }
        return firsts
    }

    /** Length of the longest run of consecutive [dates]. */
    fun longestStreak(dates: Collection<LocalDate>): Int {
        var longest = 0
        var current = 0
        var previous: LocalDate? = null
        dates.sorted().forEach { date ->
            current = if (previous != null && date == previous!!.plusDays(1)) current + 1 else 1
            longest = max(longest, current)
            previous = date
        }
        return longest
    }
}
