package com.unshoo.pixelmusic.data.stats

import android.content.Context
import android.util.AtomicFile
import com.google.gson.Gson
import com.google.gson.JsonElement
import com.unshoo.pixelmusic.data.model.Song
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.FileNotFoundException
import java.io.FileOutputStream
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.Year
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import timber.log.Timber

@Singleton
class PlaybackStatsRepository @Inject constructor(
    @ApplicationContext private val context: Context
) {

    private val gson = Gson()
    private val historyFile = File(context.filesDir, "playback_history.json")
    private val atomicHistoryFile = AtomicFile(historyFile)
    private val fileLock = Any()
    private val _refreshVersion = MutableStateFlow(0L)
    val refreshFlow: StateFlow<Long> = _refreshVersion.asStateFlow()

    private val sessionGapThresholdMs = TimeUnit.MINUTES.toMillis(30)

    data class PlaybackEvent(
        val songId: String,
        val timestamp: Long,
        val durationMs: Long,
        val startTimestamp: Long? = null,
        val endTimestamp: Long? = null,
        val title: String? = null,
        val artist: String? = null,
        val thumbnail: String? = null,
        // Rich metadata stored so stats work even if the song is later removed from library
        val genre: String? = null,
        val album: String? = null
    )

    data class PlaybackHistoryEntry(
        val songId: String,
        val timestamp: Long,
        val title: String? = null,
        val artist: String? = null,
        val thumbnail: String? = null
    )

    data class SongPlaybackSummary(
        val songId: String,
        val title: String,
        val artist: String,
        val albumArtUri: String?,
        val totalDurationMs: Long,
        val playCount: Int
    )

    data class ArtistPlaybackSummary(
        val artist: String,
        val totalDurationMs: Long,
        val playCount: Int,
        val uniqueSongs: Int,
        /** Ids of the artist's songs played in the range, most played first. */
        val songIds: List<String> = emptyList()
    )

    data class GenrePlaybackSummary(
        val genre: String,
        val totalDurationMs: Long,
        val playCount: Int,
        val uniqueArtists: Int
    )

    data class AlbumPlaybackSummary(
        val album: String,
        val albumArtUri: String?,
        val totalDurationMs: Long,
        val playCount: Int,
        val uniqueSongs: Int,
        /** The album's artist (album artist, else the most common track artist), if known. */
        val artist: String? = null,
        /** Id of one played song from the album, to find the album page from. */
        val songId: String? = null,
        /** Ids of the album's songs played in the range, most played first. */
        val songIds: List<String> = emptyList()
    )

    data class TimelineEntry(
        val label: String,
        val totalDurationMs: Long,
        val playCount: Int
    )

    data class PlaybackSegment(
        val songId: String,
        val startMillis: Long,
        val endMillis: Long
    ) {
        val durationMs: Long
            get() = (endMillis - startMillis).coerceAtLeast(0L)
    }

    data class PlaybackSpan(
        val startMillis: Long,
        val endMillis: Long
    ) {
        val durationMs: Long
            get() = (endMillis - startMillis).coerceAtLeast(0L)
    }

    data class DayListeningDistribution(
        val bucketSizeMinutes: Int,
        val buckets: List<DailyListeningBucket>,
        val maxBucketDurationMs: Long,
        val days: List<DailyListeningDay>
    )

    data class DailyListeningBucket(
        val startMinute: Int,
        val endMinuteExclusive: Int,
        val totalDurationMs: Long
    )

    data class DailyListeningDay(
        val date: LocalDate,
        val buckets: List<DailyListeningBucket>,
        val totalDurationMs: Long
    )

    data class PlaybackStatsSummary(
        val range: StatsTimeRange,
        val startTimestamp: Long?,
        val endTimestamp: Long,
        val totalDurationMs: Long,
        val totalPlayCount: Int,
        val uniqueSongs: Int,
        val averageDailyDurationMs: Long,
        val songs: List<SongPlaybackSummary> = emptyList(),
        val topSongs: List<SongPlaybackSummary> = emptyList(),
        val topGenres: List<GenrePlaybackSummary> = emptyList(),
        val timeline: List<TimelineEntry>,
        val topArtists: List<ArtistPlaybackSummary>,
        val topAlbums: List<AlbumPlaybackSummary>,
        val activeDays: Int,
        val longestStreakDays: Int,
        val totalSessions: Int,
        val averageSessionDurationMs: Long,
        val longestSessionDurationMs: Long,
        val averageSessionsPerDay: Double,
        val dayListeningDistribution: DayListeningDistribution?,
        val peakTimeline: TimelineEntry?,
        val peakDayLabel: String?,
        val peakDayDurationMs: Long
    )

    suspend fun recordPlayback(
        songId: String,
        durationMs: Long,
        timestamp: Long = System.currentTimeMillis(),
        title: String? = null,
        artist: String? = null,
        thumbnail: String? = null,
        genre: String? = null,
        album: String? = null
    ) = withContext(Dispatchers.IO) {
        if (songId.isBlank()) return@withContext
        val coercedTimestamp = timestamp.coerceAtLeast(0L)
        val coercedDuration = durationMs.coerceAtLeast(0L)
        val start = (coercedTimestamp - coercedDuration).coerceAtLeast(0L)
        val safeGenre = genre?.takeIf { it.isNotBlank() && it !in UNKNOWN_GENRE_KEYS }
        val safeAlbum = album?.takeIf { it.isNotBlank() && it !in UNKNOWN_ALBUM_KEYS }
        val sanitizedEvent = PlaybackEvent(
            songId = songId,
            timestamp = coercedTimestamp,
            durationMs = coercedDuration,
            startTimestamp = start,
            endTimestamp = coercedTimestamp,
            title = title,
            artist = artist,
            thumbnail = thumbnail,
            genre = safeGenre,
            album = safeAlbum
        )
        val writeSucceeded = updateEventsAtomically { events ->
            val cutoff = sanitizedEvent.endMillis() - MAX_HISTORY_AGE_MS
            if (cutoff > 0) {
                events.removeAll { it.endMillis() < cutoff }
            }
            events += sanitizedEvent
            events
        }
        if (writeSucceeded) {
            notifyStatsChanged()
        }
    }

    suspend fun recordPlaybackSegment(
        songId: String,
        durationMs: Long,
        startTimestamp: Long,
        endTimestamp: Long,
        title: String? = null,
        artist: String? = null,
        thumbnail: String? = null,
        genre: String? = null,
        album: String? = null
    ) = withContext(Dispatchers.IO) {
        if (songId.isBlank()) return@withContext
        val coercedEnd = endTimestamp.coerceAtLeast(0L)
        val coercedDuration = durationMs.coerceAtLeast(0L)
        val providedStart = startTimestamp.coerceAtLeast(0L).coerceAtMost(coercedEnd)
        // BUGFIX (listening-stats accuracy): every downstream aggregate (PlaybackSegment,
        // PlaybackSpan, day/session bucketing) recomputes duration as (endMillis - startMillis)
        // rather than trusting the durationMs field. durationMs is the *actual* accumulated
        // listening time in this flush window (pauses/buffering already excluded by the
        // caller), but startTimestamp/endTimestamp are the wall-clock boundaries of that
        // window, which can be much wider than durationMs if playback was paused or stalled
        // partway through (e.g. a 20s flush window that contains a 1-hour pause). Previously
        // this took max(durationMs, endMillis-startMillis), which actively preferred the
        // inflated wall-clock span. Only fall back to synthesizing start=end-duration when the
        // provided window is actually wider than the real duration; keep the real start
        // otherwise so back-to-back segments still merge/chain exactly as before.
        val coercedStart = if (coercedEnd - providedStart > coercedDuration) {
            (coercedEnd - coercedDuration).coerceAtLeast(0L)
        } else {
            providedStart
        }
        val safeGenre = genre?.takeIf { it.isNotBlank() && it !in UNKNOWN_GENRE_KEYS }
        val safeAlbum = album?.takeIf { it.isNotBlank() && it !in UNKNOWN_ALBUM_KEYS }
        val sanitizedEvent = PlaybackEvent(
            songId = songId,
            timestamp = coercedEnd,
            durationMs = coercedDuration,
            startTimestamp = coercedStart,
            endTimestamp = coercedEnd,
            title = title,
            artist = artist,
            thumbnail = thumbnail,
            genre = safeGenre,
            album = safeAlbum
        )
        val writeSucceeded = updateEventsAtomically { events ->
            val cutoff = sanitizedEvent.endMillis() - MAX_HISTORY_AGE_MS
            if (cutoff > 0) {
                events.removeAll { it.endMillis() < cutoff }
            }
            events += sanitizedEvent
            events
        }
        if (writeSucceeded) {
            notifyStatsChanged()
        }
    }
    suspend fun recordPlaybackBatch(batch: List<PlaybackEvent>) = withContext(Dispatchers.IO) {
        if (batch.isEmpty()) return@withContext
        val writeSucceeded = updateEventsAtomically { events ->
            val maxCutoff = batch.maxOf { it.endMillis() } - MAX_HISTORY_AGE_MS
            if (maxCutoff > 0) {
                events.removeAll { it.endMillis() < maxCutoff }
            }
            events += batch
            events
        }
        if (writeSucceeded) {
            notifyStatsChanged()
        }
    }

    suspend fun loadSummary(
        range: StatsTimeRange,
        songs: List<Song>,
        nowMillis: Long = System.currentTimeMillis()
    ): PlaybackStatsSummary = withContext(Dispatchers.IO) {
        val zoneId = ZoneId.systemDefault()
        val allEvents = readEvents()
        buildSummaryFromEvents(
            range = range,
            songs = songs,
            nowMillis = nowMillis,
            allEvents = allEvents,
            zoneId = zoneId
        )
    }

    /** Every recorded playback event, already sanitised. */
    suspend fun loadEventsSnapshot(): List<PlaybackEvent> = withContext(Dispatchers.IO) {
        readEvents()
    }

    /** Start and end of [range] as [loadSummary] would use them. */
    fun rangeBounds(
        range: StatsTimeRange,
        events: List<PlaybackEvent>,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Pair<Long?, Long> = range.resolveBounds(events, nowMillis, zoneId)

    /**
     * Summary over an explicit window. [range] only decides how the timeline is
     * bucketed (DAY gives six four-hour buckets for the day that holds [endMillis]).
     */
    fun summaryBetween(
        range: StatsTimeRange,
        songs: List<Song>,
        events: List<PlaybackEvent>,
        startMillis: Long?,
        endMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): PlaybackStatsSummary = buildSummaryFromEvents(
        range = range,
        songs = songs,
        nowMillis = endMillis,
        allEvents = events,
        zoneId = zoneId,
        boundsOverride = startMillis to endMillis
    )

    /** Per-song playback segments clipped to [startMillis, endMillis]. */
    fun segmentsBetween(
        events: List<PlaybackEvent>,
        startMillis: Long?,
        endMillis: Long
    ): List<PlaybackSegment> {
        val lower = startMillis ?: Long.MIN_VALUE
        return events
            .mapNotNull { event ->
                val start = max(event.startMillis(), lower)
                val end = min(event.endMillis(), endMillis)
                if (end <= start) null else event.copy(
                    timestamp = end,
                    durationMs = end - start,
                    startTimestamp = start,
                    endTimestamp = end
                )
            }
            .groupBy { it.songId }
            .flatMap { (_, songEvents) -> mergeSongEvents(songEvents) }
            .sortedBy { it.startMillis }
    }

    /** Overlap-free listening spans for [segments]. */
    fun mergedSpans(segments: List<PlaybackSegment>): List<PlaybackSpan> =
        mergeSpans(segments.map { PlaybackSpan(it.startMillis, it.endMillis) })

    internal fun buildSummaryFromEvents(
        range: StatsTimeRange,
        songs: List<Song>,
        nowMillis: Long,
        allEvents: List<PlaybackEvent>,
        zoneId: ZoneId = ZoneId.systemDefault(),
        boundsOverride: Pair<Long?, Long>? = null
    ): PlaybackStatsSummary {
        val (startBound, endBound) = boundsOverride ?: range.resolveBounds(allEvents, nowMillis, zoneId)
        val filteredEvents = allEvents.mapNotNull { event ->
            val start = event.startMillis()
            val end = event.endMillis()
            val lowerBound = startBound ?: Long.MIN_VALUE
            if (end < lowerBound || start > endBound) {
                return@mapNotNull null
            }

            val clippedStart = max(start, lowerBound)
            val clippedEnd = min(end, endBound)
            val clippedDuration = (clippedEnd - clippedStart).coerceAtLeast(0L)
            if (clippedDuration <= 0L) {
                return@mapNotNull null
            }

            event.copy(
                timestamp = clippedEnd,
                durationMs = clippedDuration,
                startTimestamp = clippedStart,
                endTimestamp = clippedEnd
            )
        }

        val songMap = songs.associateBy { it.id }
        val normalizedEvents = filteredEvents

        val segmentsBySong = normalizedEvents
            .groupBy { it.songId }
            .mapValues { (_, eventsForSong) -> mergeSongEvents(eventsForSong) }

        val overallSpans = mergeSpans(segmentsBySong.values.flatten().map { PlaybackSpan(it.startMillis, it.endMillis) })

        val effectiveStart = startBound
            ?: overallSpans.minOfOrNull { it.startMillis }
            ?: normalizedEvents.minOfOrNull { it.startMillis() }
            ?: allEvents.minOfOrNull { it.startMillis() }
        val effectiveEnd = overallSpans.maxOfOrNull { it.endMillis } ?: endBound

        val totalDuration = overallSpans.sumOf { it.durationMs }
        val totalPlays = segmentsBySong.values.sumOf { it.size }
        val uniqueSongs = segmentsBySong.keys.size

        val allSongs = segmentsBySong
            .mapNotNull { (songId, segmentsForSong) ->
                val song = songMap[songId]
                val lastEvent = normalizedEvents.lastOrNull { it.songId == songId }
                val title = song?.title?.takeIf { it.isNotBlank() }
                    ?: song?.path?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
                    ?: lastEvent?.title?.takeIf { it.isNotBlank() }
                    ?: return@mapNotNull null
                val artist = song?.displayArtist?.takeIf { it.isNotBlank() }
                    ?: lastEvent?.artist?.takeIf { it.isNotBlank() }
                    ?: "Unknown Artist"
                val thumbnail = song?.albumArtUriString
                    ?: lastEvent?.thumbnail
                SongPlaybackSummary(
                    songId = songId,
                    title = title,
                    artist = artist,
                    albumArtUri = thumbnail,
                    totalDurationMs = segmentsForSong.sumOf { it.durationMs },
                    playCount = segmentsForSong.size
                )
            }
            .sortedWith(
                compareByDescending<SongPlaybackSummary> { it.playCount }
                    .thenByDescending { it.totalDurationMs }
            )
        val topSongs = allSongs.take(5)

        val topGenres = segmentsBySong.entries
            .groupBy { (songId, _) ->
                // The song's own tag when it is a real genre (not a source such as "YouTube"),
                // then the genre stored with its plays, then the genre looked up for it before
                // (the same lookup the song info sheet uses).
                songMap[songId]?.genre?.let(WrappedGenreResolver::normalize)
                    ?: normalizedEvents.lastOrNull { it.songId == songId }?.genre?.let(WrappedGenreResolver::normalize)
                    ?: WrappedGenreResolver.cachedGenre(context, songId)
            }
            .filterKeys { it != null }
            .map { (genre, groupedSongs) ->
                val flattened = groupedSongs.flatMap { it.value }
                val uniqueArtists = groupedSongs
                    .flatMap { (songId, _) ->
                        val fallbackArtist = normalizedEvents.lastOrNull { it.songId == songId }?.artist
                        statsArtistNames(songMap[songId], fallbackArtist)
                    }
                    .distinctBy { it.normalizedArtistKey() }
                    .size
                GenrePlaybackSummary(
                    genre = genre!!,
                    totalDurationMs = flattened.sumOf { it.durationMs },
                    playCount = flattened.size,
                    uniqueArtists = uniqueArtists
                )
            }
            .sortedWith(
                compareByDescending<GenrePlaybackSummary> { it.totalDurationMs }
                    .thenByDescending { it.playCount }
            )
            .take(5)

        var daySpan = 1L
        val averageDailyDuration = if (effectiveStart != null) {
            val startInstant = Instant.ofEpochMilli(effectiveStart)
            val endInstant = Instant.ofEpochMilli(effectiveEnd)
            val startDate = startInstant.atZone(zoneId).toLocalDate()
            val endDate = endInstant.atZone(zoneId).toLocalDate()
            daySpan = max(1L, java.time.temporal.ChronoUnit.DAYS.between(startDate, endDate) + 1)
            if (daySpan > 0) totalDuration / daySpan else totalDuration
        } else {
            totalDuration
        }

        val daySlices = overallSpans.flatMap { sliceSpanByDay(it, zoneId) }
        val eventsByDay = daySlices.groupBy { it.date }
        val activeDays = eventsByDay.size
        val sortedDays = eventsByDay.keys.sorted()
        var longestStreak = 0
        var currentStreak = 0
        var lastDay: java.time.LocalDate? = null
        sortedDays.forEach { day ->
            if (lastDay == null || day == lastDay.plusDays(1)) {
                currentStreak += 1
            } else {
                currentStreak = 1
            }
            if (currentStreak > longestStreak) {
                longestStreak = currentStreak
            }
            lastDay = day
        }

        val sessions = computeListeningSessions(overallSpans)
        val totalSessions = sessions.size
        val totalSessionDuration = sessions.sumOf { it.totalDuration }
        val averageSessionDuration = if (totalSessions > 0) totalSessionDuration / totalSessions else 0L
        val longestSessionDuration = sessions.maxOfOrNull { it.totalDuration } ?: 0L
        val averageSessionsPerDay = if (daySpan > 0) totalSessions.toDouble() / daySpan else 0.0

        val bucketAnchorMillis = if (startBound != null && endBound > startBound) {
            endBound - 1L
        } else {
            endBound
        }
        val timelineBuckets = createTimelineBuckets(
            range = range,
            zoneId = zoneId,
            now = Instant.ofEpochMilli(bucketAnchorMillis),
            spans = overallSpans,
            fallbackStart = effectiveStart ?: endBound
        )
        val timelineEntries = accumulateTimelineEntries(timelineBuckets, overallSpans)

        val topArtists = segmentsBySong.entries
            .flatMap { (songId, segmentsForSong) ->
                val fallbackArtist = normalizedEvents.lastOrNull { it.songId == songId }?.artist
                statsArtistNames(songMap[songId], fallbackArtist).map { artist ->
                    ArtistSongPlayback(
                        artist = artist,
                        songId = songId,
                        segments = segmentsForSong
                    )
                }
            }
            // Filter out unknown/placeholder artist entries — they clutter the top list
            .filter { it.artist != UNKNOWN_ARTIST && it.artist.normalizedArtistKey() != "unknown artist" }
            .groupBy { it.artist }
            .map { (artist, artistSongs) ->
                val flattened = artistSongs.flatMap { it.segments }
                val uniqueSongCount = artistSongs
                    .map { it.songId }
                    .toSet()
                    .size
                ArtistPlaybackSummary(
                    artist = artist,
                    totalDurationMs = flattened.sumOf { it.durationMs },
                    playCount = flattened.size,
                    uniqueSongs = uniqueSongCount,
                    songIds = artistSongs
                        .sortedByDescending { it.segments.size }
                        .map { it.songId }
                        .distinct()
                )
            }
            .sortedWith(
                compareByDescending<ArtistPlaybackSummary> { it.playCount }
                    .thenByDescending { it.totalDurationMs }
            )
            .take(5)

        val topAlbums = segmentsBySong.entries
            .groupBy { (songId, _) ->
                val song = songMap[songId]
                // Use event-stored album as fallback; filter out known placeholder values
                val lastEvent = normalizedEvents.lastOrNull { it.songId == songId }
                val rawAlbum = song?.album?.takeIf { it.isNotBlank() && it !in UNKNOWN_ALBUM_KEYS }
                    ?: lastEvent?.album?.takeIf { it.isNotBlank() && it !in UNKNOWN_ALBUM_KEYS }
                // Streaming singles usually carry no album name: treat the single as its album.
                rawAlbum
                    ?: song?.title?.takeIf { it.isNotBlank() }
                    ?: lastEvent?.title?.takeIf { it.isNotBlank() }
            }
            .filterKeys { it != null }
            .map { (album, groupedSongs) ->
                val flattened = groupedSongs.flatMap { it.value }
                val uniqueSongCount = groupedSongs.size
                val firstSong = groupedSongs
                    .asSequence()
                    .mapNotNull { songMap[it.key] }
                    .firstOrNull()
                val fallbackArt = groupedSongs.asSequence()
                    .mapNotNull { entry -> normalizedEvents.lastOrNull { it.songId == entry.key }?.thumbnail }
                    .firstOrNull()
                val albumArtist = groupedSongs
                    .mapNotNull { entry ->
                        val song = songMap[entry.key]
                        song?.albumArtist?.takeIf { it.isNotBlank() }
                            ?: song?.artist?.takeIf { it.isNotBlank() }
                            ?: normalizedEvents.lastOrNull { it.songId == entry.key }?.artist?.takeIf { it.isNotBlank() }
                    }
                    .groupingBy { it }
                    .eachCount()
                    .maxByOrNull { it.value }
                    ?.key
                AlbumPlaybackSummary(
                    album = album!!,
                    albumArtUri = firstSong?.albumArtUriString ?: fallbackArt,
                    totalDurationMs = flattened.sumOf { it.durationMs },
                    playCount = flattened.size,
                    uniqueSongs = uniqueSongCount,
                    artist = albumArtist,
                    songId = groupedSongs.maxByOrNull { it.value.size }?.key,
                    songIds = groupedSongs.sortedByDescending { it.value.size }.map { it.key }
                )
            }
            .sortedWith(
                compareByDescending<AlbumPlaybackSummary> { it.totalDurationMs }
                    .thenByDescending { it.playCount }
            )
            .take(5)

        val peakTimeline = timelineEntries
            .filter { it.totalDurationMs > 0L }
            .maxByOrNull { it.totalDurationMs }

        val durationsByDayOfWeek = daySlices.groupBy { slice ->
            slice.date.dayOfWeek
        }
        val peakDay = durationsByDayOfWeek.maxByOrNull { entry ->
            entry.value.sumOf { it.durationMs }
        }
        val peakDayLabel = peakDay?.key?.getDisplayName(TextStyle.FULL, Locale.US)
        val peakDayDuration = peakDay?.value?.sumOf { it.durationMs } ?: 0L
        val dayListeningDistribution = computeDayListeningDistribution(
            spans = overallSpans,
            zoneId = zoneId,
            range = range,
            startBound = startBound,
            endBound = endBound
        )

        return PlaybackStatsSummary(
            range = range,
            startTimestamp = startBound,
            endTimestamp = endBound,
            totalDurationMs = totalDuration,
            totalPlayCount = totalPlays,
            uniqueSongs = uniqueSongs,
            averageDailyDurationMs = averageDailyDuration,
            songs = allSongs,
            topSongs = topSongs,
            timeline = timelineEntries,
            topGenres = topGenres,
            topArtists = topArtists,
            topAlbums = topAlbums,
            activeDays = activeDays,
            longestStreakDays = longestStreak,
            totalSessions = totalSessions,
            averageSessionDurationMs = averageSessionDuration,
            longestSessionDurationMs = longestSessionDuration,
            averageSessionsPerDay = averageSessionsPerDay,
            dayListeningDistribution = dayListeningDistribution,
            peakTimeline = peakTimeline,
            peakDayLabel = peakDayLabel,
            peakDayDurationMs = peakDayDuration
        )
    }

    suspend fun exportEventsForBackup(): List<PlaybackEvent> = withContext(Dispatchers.IO) {
        readEvents().map { event -> sanitizeEvent(event) }
    }

    suspend fun loadPlaybackHistory(limit: Int = DEFAULT_PLAYBACK_HISTORY_LIMIT): List<PlaybackHistoryEntry> = withContext(Dispatchers.IO) {
        if (limit <= 0) return@withContext emptyList()
        val safeLimit = limit.coerceAtMost(MAX_PLAYBACK_HISTORY_LIMIT)
        readEvents()
            .asSequence()
            .sortedByDescending { event -> event.timestamp }
            .distinctBy { event -> event.songId }
            .take(safeLimit)
            .map { event ->
                PlaybackHistoryEntry(
                    songId = event.songId,
                    timestamp = event.timestamp.coerceAtLeast(0L),
                    title = event.title,
                    artist = event.artist,
                    thumbnail = event.thumbnail
                )
            }
            .toList()
    }

    data class SongPlayCountEntry(
        val songId: String,
        val playCount: Int,
        val lastPlayedMs: Long
    )

    suspend fun loadSongPlayCounts(limit: Int = 50): List<SongPlayCountEntry> = withContext(Dispatchers.IO) {
        if (limit <= 0) return@withContext emptyList()
        readEvents()
            .groupBy { it.songId }
            .map { (songId, events) ->
                SongPlayCountEntry(
                    songId = songId,
                    playCount = events.size,
                    lastPlayedMs = events.maxOfOrNull { it.timestamp } ?: 0L
                )
            }
            .sortedByDescending { it.playCount }
            .take(limit)
    }

    suspend fun importEventsFromBackup(
        events: List<PlaybackEvent>,
        clearExisting: Boolean = true
    ) = withContext(Dispatchers.IO) {
        val writeSucceeded = updateEventsAtomically(
            allowOverwriteOnCorrupt = clearExisting
        ) { existingEvents ->
            val base = if (clearExisting) {
                emptyList()
            } else {
                existingEvents
            }
            val merged = (base + events)
                .map { event -> sanitizeEvent(event) }
                .distinctBy { event ->
                    "${event.songId}:${event.startMillis()}:${event.endMillis()}:${event.durationMs}"
                }
                .sortedBy { event -> event.timestamp }
                .toMutableList()
            merged
        }
        if (writeSucceeded) {
            notifyStatsChanged()
        }
    }

    fun requestRefresh() {
        notifyStatsChanged()
    }

    private sealed interface ReadHistoryResult {
        data class Events(val events: MutableList<PlaybackEvent>) : ReadHistoryResult
        data object CorruptOrUnreadable : ReadHistoryResult
    }

    private fun readEvents(): List<PlaybackEvent> {
        return synchronized(fileLock) {
            when (val result = readHistoryStateLocked()) {
                is ReadHistoryResult.Events -> result.events
                ReadHistoryResult.CorruptOrUnreadable -> emptyList()
            }
        }
    }

    private fun backupHistoryFile(): File? =
        historyFile.parentFile?.let { File(it, "${historyFile.name}.bak") }

    private fun readFileTextSafely(file: File): Pair<String?, Boolean> {
        if (!file.exists()) return null to false
        return runCatching {
            file.bufferedReader(Charsets.UTF_8).use { it.readText() } to false
        }.getOrElse { throwable ->
            if (throwable !is FileNotFoundException) {
                Timber.e(throwable, "Failed reading playback history file: %s", file.name)
            }
            null to (throwable !is FileNotFoundException)
        }
    }

    private fun readHistoryStateLocked(): ReadHistoryResult {
        val backupFile = backupHistoryFile()
        val (primaryText, primaryReadFailed) = if (historyFile.exists()) {
            readFileTextSafely(historyFile)
        } else {
            null to false
        }

        if (!primaryText.isNullOrBlank()) {
            val parsed = parseEventsStrict(primaryText)
            if (parsed != null) {
                return ReadHistoryResult.Events(parsed)
            }
        }

        if (backupFile != null && backupFile.exists() && backupFile.length() > 0L) {
            val (backupText, backupReadFailed) = readFileTextSafely(backupFile)
            if (!backupText.isNullOrBlank()) {
                val parsedBackup = parseEventsStrict(backupText)
                if (parsedBackup != null) {
                    Timber.w("Recovered playback history from AtomicFile backup")
                    return ReadHistoryResult.Events(parsedBackup)
                }
                return ReadHistoryResult.CorruptOrUnreadable
            }
            if (backupReadFailed) {
                return ReadHistoryResult.CorruptOrUnreadable
            }
        }

        if (primaryReadFailed) {
            return ReadHistoryResult.CorruptOrUnreadable
        }
        if (!primaryText.isNullOrBlank()) {
            // Non-blank primary content existed and could not be parsed cleanly.
            return ReadHistoryResult.CorruptOrUnreadable
        }
        if (historyFile.exists() && historyFile.length() > 0L && primaryText == null) {
            return ReadHistoryResult.CorruptOrUnreadable
        }
        return ReadHistoryResult.Events(mutableListOf())
    }

    private fun parseEventsStrict(raw: String): MutableList<PlaybackEvent>? {
        return runCatching {
            val element = gson.fromJson(raw, JsonElement::class.java)
            parseElementStrict(element)
        }.getOrElse { throwable ->
            Timber.e(throwable, "Failed parsing playback history")
            null
        }
    }

    private fun parseElementStrict(element: JsonElement?): MutableList<PlaybackEvent>? {
        if (element == null || element.isJsonNull) return null
        if (!element.isJsonArray) return null
        val jsonArray = element.asJsonArray
        val events = ArrayList<PlaybackEvent>(jsonArray.size())
        var skippedInvalid = 0
        for (item in jsonArray) {
            if (item == null || !item.isJsonObject) {
                skippedInvalid++
                continue
            }
            val songIdPrimitive = item.asJsonObject.get("songId")
            if (songIdPrimitive == null || !songIdPrimitive.isJsonPrimitive || songIdPrimitive.asString.isBlank()) {
                skippedInvalid++
                continue
            }
            val parsedItem = runCatching { gson.fromJson(item, PlaybackEvent::class.java) }.getOrNull()
            if (parsedItem == null) {
                skippedInvalid++
                continue
            }
            events.add(sanitizeEvent(parsedItem))
        }
        if (jsonArray.size() > 0 && events.isEmpty() && skippedInvalid > 0) {
            return null
        }
        return events.toMutableList()
    }

    private fun sanitizeEvent(event: PlaybackEvent): PlaybackEvent {
        val safeDuration = event.durationMs.coerceAtLeast(0L)
        val safeEnd = (event.endTimestamp ?: event.timestamp).coerceAtLeast(0L)
        val safeStart = when {
            event.startTimestamp != null -> event.startTimestamp.coerceIn(0L, safeEnd)
            safeDuration > 0L -> (safeEnd - safeDuration).coerceAtLeast(0L)
            else -> safeEnd
        }
        val normalizedDuration = (safeEnd - safeStart).coerceAtLeast(0L)
        val finalDuration = when {
            event.startTimestamp == null && safeDuration in 1 until normalizedDuration -> safeDuration
            else -> normalizedDuration
        }
        val finalStart = (safeEnd - finalDuration).coerceAtLeast(0L)
        return event.copy(
            songId = event.songId,
            timestamp = safeEnd,
            durationMs = finalDuration,
            startTimestamp = finalStart,
            endTimestamp = safeEnd
        )
    }

    private fun mergeSongEvents(events: List<PlaybackEvent>): List<PlaybackSegment> {
        if (events.isEmpty()) return emptyList()
        val sorted = events.sortedBy { it.startMillis() }
        val songId = sorted.first().songId
        val segments = mutableListOf<PlaybackSegment>()
        var currentStart = sorted.first().startMillis()
        var currentEnd = sorted.first().endMillis()
        for (index in 1 until sorted.size) {
            val event = sorted[index]
            val start = event.startMillis()
            val end = event.endMillis()
            if (start <= currentEnd + SEGMENT_JOIN_TOLERANCE_MS) {
                currentEnd = max(currentEnd, end)
            } else {
                segments += PlaybackSegment(songId, currentStart, currentEnd)
                currentStart = start
                currentEnd = end
            }
        }
        segments += PlaybackSegment(songId, currentStart, currentEnd)
        return segments
    }

    private fun mergeSpans(spans: List<PlaybackSpan>): List<PlaybackSpan> {
        if (spans.isEmpty()) return emptyList()
        val sorted = spans.sortedBy { it.startMillis }
        val merged = mutableListOf<PlaybackSpan>()
        var currentStart = sorted.first().startMillis
        var currentEnd = sorted.first().endMillis
        for (index in 1 until sorted.size) {
            val span = sorted[index]
            val start = span.startMillis
            val end = span.endMillis
            if (start <= currentEnd + SEGMENT_JOIN_TOLERANCE_MS) {
                currentEnd = max(currentEnd, end)
            } else {
                merged += PlaybackSpan(currentStart, currentEnd)
                currentStart = start
                currentEnd = end
            }
        }
        merged += PlaybackSpan(currentStart, currentEnd)
        return merged
    }

    private data class DaySlice(
        val date: LocalDate,
        val durationMs: Long
    )

    private data class ArtistSongPlayback(
        val artist: String,
        val songId: String,
        val segments: List<PlaybackSegment>
    )

    private fun statsArtistNames(song: Song?, fallbackArtist: String? = null): List<String> {
        val rawArtists = if (song != null) {
            val separatedArtists = song.artists
                .sortedByDescending { it.isPrimary }
                .map { it.name.trim() }
                .filter { it.isNotBlank() }
            if (separatedArtists.isNotEmpty()) {
                separatedArtists
            } else {
                val fallback = song.displayArtist.trim()
                if (fallback.isNotBlank()) listOf(fallback) else emptyList()
            }
        } else if (!fallbackArtist.isNullOrBlank()) {
            fallbackArtist.split(",", "&", " feat. ", " feat ", " ft. ", " ft ")
                .map { it.trim() }
                .filter { it.isNotBlank() }
        } else {
            emptyList()
        }

        val cleaned = rawArtists
            .map { it.replace(Regex("""(?i)\s*-\s*topic$"""), "").trim() }
            .filter { name ->
                name.isNotBlank() &&
                name.lowercase(Locale.ROOT) !in UNKNOWN_ARTIST_KEYS
            }
            .distinctBy { it.normalizedArtistKey() }

        return cleaned.ifEmpty { listOf(UNKNOWN_ARTIST) }
    }

    private fun String.normalizedArtistKey(): String = trim().lowercase(Locale.ROOT)

    private fun sliceSpanByDay(span: PlaybackSpan, zoneId: ZoneId): List<DaySlice> {
        if (span.durationMs <= 0L) return emptyList()
        val slices = mutableListOf<DaySlice>()
        var cursor = span.startMillis
        val end = span.endMillis
        while (cursor < end) {
            val zoned = Instant.ofEpochMilli(cursor).atZone(zoneId)
            val dayStart = zoned.toLocalDate().atStartOfDay(zoneId).toInstant().toEpochMilli()
            val nextDayStart = zoned.toLocalDate().plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
            val sliceEnd = min(end, nextDayStart)
            val sliceDuration = (sliceEnd - cursor).coerceAtLeast(0L)
            if (sliceDuration > 0L) {
                slices += DaySlice(zoned.toLocalDate(), sliceDuration)
            }
            cursor = sliceEnd
        }
        return slices
    }

    private fun computeDayListeningDistribution(
        spans: List<PlaybackSpan>,
        zoneId: ZoneId,
        range: StatsTimeRange,
        startBound: Long?,
        endBound: Long,
        bucketSizeMinutes: Int = 5
    ): DayListeningDistribution? {
        if (spans.isEmpty()) return null
        val bucketDurationMs = TimeUnit.MINUTES.toMillis(bucketSizeMinutes.toLong())
        val minutesPerDay = TimeUnit.DAYS.toMinutes(1)
        val bucketCount = (minutesPerDay / bucketSizeMinutes).toInt().coerceAtLeast(1)
        val totals = LongArray(bucketCount)
        val totalsByDay = mutableMapOf<LocalDate, LongArray>()
        spans.forEach { span ->
            var cursor = span.startMillis
            val end = span.endMillis
            while (cursor < end) {
                val zoned = Instant.ofEpochMilli(cursor).atZone(zoneId)
                val day = zoned.toLocalDate()
                val dayStart = day.atStartOfDay(zoneId).toInstant().toEpochMilli()
                var bucketIndex = ((cursor - dayStart) / bucketDurationMs).toInt()
                if (bucketIndex >= bucketCount) {
                    bucketIndex = bucketCount - 1
                } else if (bucketIndex < 0) {
                    bucketIndex = 0
                }
                val bucketStart = dayStart + bucketIndex * bucketDurationMs
                val bucketEnd = min(end, bucketStart + bucketDurationMs)
                val contribution = (bucketEnd - cursor).coerceAtLeast(0L)
                if (contribution > 0L) {
                    totals[bucketIndex] += contribution
                    val dayTotals = totalsByDay.getOrPut(day) { LongArray(bucketCount) }
                    dayTotals[bucketIndex] += contribution
                }
                cursor = if (bucketEnd > cursor) bucketEnd else end
            }
        }
        val buckets = buildList {
            for (index in 0 until bucketCount) {
                val durationMs = totals[index]
                if (durationMs > 0L) {
                    add(
                        DailyListeningBucket(
                            startMinute = index * bucketSizeMinutes,
                            endMinuteExclusive = (index + 1) * bucketSizeMinutes,
                            totalDurationMs = durationMs
                        )
                    )
                }
            }
        }
        if (buckets.isEmpty()) return null
        val maxBucketDuration = buckets.maxOf { it.totalDurationMs }.coerceAtLeast(0L)

        val daySequence: List<LocalDate> = when (range) {
            StatsTimeRange.DAY -> {
                val anchor = startBound?.let { Instant.ofEpochMilli(it) }
                    ?: spans.minOfOrNull { Instant.ofEpochMilli(it.startMillis) }
                    ?: Instant.ofEpochMilli(endBound)
                listOf(anchor.atZone(zoneId).toLocalDate())
            }
            StatsTimeRange.WEEK -> {
                val anchor = startBound?.let { Instant.ofEpochMilli(it) }
                    ?: spans.minOfOrNull { Instant.ofEpochMilli(it.startMillis) }
                    ?: Instant.ofEpochMilli(endBound)
                val startDate = anchor.atZone(zoneId).toLocalDate()
                (0 until 7).map { offset -> startDate.plusDays(offset.toLong()) }
            }
            else -> totalsByDay.keys.sorted()
        }

        val days = daySequence.map { date ->
            val bucketTotals = totalsByDay[date]
            val dayBuckets = buildList {
                if (bucketTotals != null) {
                    for (index in 0 until bucketCount) {
                        val duration = bucketTotals[index]
                        if (duration > 0L) {
                            add(
                                DailyListeningBucket(
                                    startMinute = index * bucketSizeMinutes,
                                    endMinuteExclusive = (index + 1) * bucketSizeMinutes,
                                    totalDurationMs = duration
                                )
                            )
                        }
                    }
                }
            }
            val totalDuration = bucketTotals?.sumOf { it } ?: 0L
            DailyListeningDay(
                date = date,
                buckets = dayBuckets,
                totalDurationMs = totalDuration
            )
        }

        return DayListeningDistribution(
            bucketSizeMinutes = bucketSizeMinutes,
            buckets = buckets,
            maxBucketDurationMs = maxBucketDuration,
            days = days
        )
    }

    private data class ListeningSessionAggregate(
        var start: Long,
        var end: Long,
        var totalDuration: Long,
        var playCount: Int
    )

    private fun computeListeningSessions(spans: List<PlaybackSpan>): List<ListeningSessionAggregate> {
        if (spans.isEmpty()) return emptyList()
        val sorted = spans.sortedBy { it.startMillis }
        val sessions = mutableListOf<ListeningSessionAggregate>()

        var current = ListeningSessionAggregate(
            start = sorted.first().startMillis,
            end = sorted.first().endMillis,
            totalDuration = sorted.first().durationMs,
            playCount = 1
        )

        for (index in 1 until sorted.size) {
            val span = sorted[index]
            val spanStart = span.startMillis
            val spanEnd = span.endMillis
            val gap = spanStart - current.end
            if (gap <= sessionGapThresholdMs) {
                current.end = max(current.end, spanEnd)
                current.totalDuration += span.durationMs
                current.playCount += 1
            } else {
                sessions += current
                current = ListeningSessionAggregate(
                    start = spanStart,
                    end = spanEnd,
                    totalDuration = span.durationMs,
                    playCount = 1
                )
            }
        }

        sessions += current
        return sessions
    }

    private fun updateEventsAtomically(
        allowOverwriteOnCorrupt: Boolean = false,
        transform: (MutableList<PlaybackEvent>) -> MutableList<PlaybackEvent>
    ): Boolean {
        return synchronized(fileLock) {
            val existing = when (val result = readHistoryStateLocked()) {
                is ReadHistoryResult.Events -> result.events
                ReadHistoryResult.CorruptOrUnreadable -> {
                    if (!allowOverwriteOnCorrupt) {
                        Timber.e("Aborting playback history update to prevent overwriting unreadable/corrupt history")
                        return@synchronized false
                    }
                    mutableListOf()
                }
            }
            val updatedEvents = transform(existing)
            val payload = serializeEvents(updatedEvents)
            writePayloadLocked(payload)
        }
    }

    private fun serializeEvents(events: List<PlaybackEvent>): ByteArray {
        val sanitized = events.map { sanitizeEvent(it) }
        return gson.toJson(sanitized).toByteArray(Charsets.UTF_8)
    }

    private fun writePayloadLocked(payload: ByteArray): Boolean {
        var outputStream: FileOutputStream? = null
        return runCatching {
            val parent = historyFile.parentFile
            if (parent != null && !parent.exists() && !parent.mkdirs()) {
                Timber.w("Unable to ensure playback history directory: ${parent.absolutePath}")
            }
            outputStream = atomicHistoryFile.startWrite()
            outputStream?.write(payload)
            outputStream?.fd?.sync()
            outputStream?.let { atomicHistoryFile.finishWrite(it) }
            outputStream = null
            true
        }.onFailure { throwable ->
            outputStream?.let { stream -> atomicHistoryFile.failWrite(stream) }
            Timber.e(throwable, "Failed to persist playback history")
        }.getOrDefault(false)
    }

    private fun accumulateTimelineEntries(
        buckets: List<TimelineBucket>,
        spans: List<PlaybackSpan>
    ): List<TimelineEntry> {
        if (buckets.isEmpty()) return emptyList()
        val durationByBucket = LongArray(buckets.size)
        val playCountByBucket = DoubleArray(buckets.size)
        spans.forEach { span ->
            val spanStart = span.startMillis
            val spanEnd = span.endMillis
            val spanDuration = span.durationMs
            if (spanDuration <= 0L) return@forEach
            buckets.forEachIndexed { index, bucket ->
                val bucketEndExclusive = if (bucket.inclusiveEnd) bucket.endMillis + 1 else bucket.endMillis
                val overlapStart = max(spanStart, bucket.startMillis)
                val overlapEnd = min(spanEnd, bucketEndExclusive)
                val overlap = (overlapEnd - overlapStart).coerceAtLeast(0L)
                if (overlap > 0) {
                    durationByBucket[index] += overlap
                    playCountByBucket[index] += overlap.toDouble() / spanDuration.toDouble()
                }
            }
        }
        return buckets.mapIndexed { index, bucket ->
            TimelineEntry(
                label = bucket.label,
                totalDurationMs = durationByBucket[index],
                playCount = playCountByBucket[index].roundToInt()
            )
        }
    }

    private fun createTimelineBuckets(
        range: StatsTimeRange,
        zoneId: ZoneId,
        now: Instant,
        spans: List<PlaybackSpan>,
        fallbackStart: Long
    ): List<TimelineBucket> {
        return when (range) {
            StatsTimeRange.DAY -> createDayBuckets(zoneId, now)
            StatsTimeRange.WEEK -> createWeekBuckets(zoneId, now)
            StatsTimeRange.MONTH -> createMonthBuckets(zoneId, now)
            StatsTimeRange.YEAR -> createYearBuckets(zoneId, now)
            StatsTimeRange.ALL -> createAllTimeBuckets(zoneId, spans, fallbackStart, now)
        }
    }

    private fun createDayBuckets(zoneId: ZoneId, now: Instant): List<TimelineBucket> {
        val dayStartZoned = now.atZone(zoneId).toLocalDate().atStartOfDay(zoneId)
        val formatter = DateTimeFormatter.ofPattern("ha", Locale.US)
        return (0 until 6).map { index ->
            val bucketStartZoned = dayStartZoned.plusHours((index * 4).toLong())
            val bucketEndZoned = bucketStartZoned.plusHours(4)
            val label = formatter.format(bucketStartZoned).lowercase(Locale.US)
            TimelineBucket(
                label = label,
                startMillis = bucketStartZoned.toInstant().toEpochMilli(),
                endMillis = bucketEndZoned.toInstant().toEpochMilli(),
                inclusiveEnd = false
            )
        }
    }

    private fun createWeekBuckets(zoneId: ZoneId, now: Instant): List<TimelineBucket> {
        val startOfWeek = now.atZone(zoneId)
            .toLocalDate()
            .with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        return (0 until 7).map { index ->
            val day = startOfWeek.plusDays(index.toLong())
            val start = day.atStartOfDay(zoneId).toInstant()
            val end = day.plusDays(1).atStartOfDay(zoneId).toInstant()
            TimelineBucket(
                label = day.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.US),
                startMillis = start.toEpochMilli(),
                endMillis = end.toEpochMilli(),
                inclusiveEnd = false
            )
        }
    }

    private fun createMonthBuckets(zoneId: ZoneId, now: Instant): List<TimelineBucket> {
        val yearMonth = YearMonth.from(now.atZone(zoneId))
        val daysInMonth = yearMonth.lengthOfMonth()
        val bucketCount = 4
        return buildList {
            repeat(bucketCount) { index ->
                val startDay = index * 7 + 1
                if (startDay > daysInMonth) {
                    return@repeat
                }
                val endDay = if (index == bucketCount - 1) {
                    daysInMonth
                } else {
                    minOf(startDay + 6, daysInMonth)
                }
                val start = yearMonth.atDay(startDay).atStartOfDay(zoneId).toInstant()
                val end = yearMonth.atDay(endDay).plusDays(1).atStartOfDay(zoneId).toInstant()
                add(
                    TimelineBucket(
                        label = "Week ${index + 1}",
                        startMillis = start.toEpochMilli(),
                        endMillis = end.toEpochMilli(),
                        inclusiveEnd = false
                    )
                )
            }
        }
    }

    private fun createYearBuckets(zoneId: ZoneId, now: Instant): List<TimelineBucket> {
        val year = Year.from(now.atZone(zoneId))
        return (1..12).map { monthIndex ->
            val start = year.atMonth(monthIndex).atDay(1).atStartOfDay(zoneId).toInstant()
            val end = year.atMonth(monthIndex).atEndOfMonth().plusDays(1).atStartOfDay(zoneId).toInstant()
            TimelineBucket(
                label = year.atMonth(monthIndex).month.getDisplayName(TextStyle.SHORT, Locale.US),
                startMillis = start.toEpochMilli(),
                endMillis = end.toEpochMilli(),
                inclusiveEnd = false
            )
        }
    }

    private fun createAllTimeBuckets(
        zoneId: ZoneId,
        spans: List<PlaybackSpan>,
        fallbackStart: Long,
        now: Instant
    ): List<TimelineBucket> {
        val allSpans = if (spans.isEmpty()) listOf(PlaybackSpan(fallbackStart, fallbackStart)) else spans
        val minTimestamp = allSpans.minOfOrNull { it.startMillis } ?: fallbackStart
        val maxTimestamp = allSpans.maxOfOrNull { it.endMillis } ?: now.toEpochMilli()
        val startYear = Instant.ofEpochMilli(minTimestamp).atZone(zoneId).year
        val endYear = Instant.ofEpochMilli(maxTimestamp).atZone(zoneId).year
        if (startYear > endYear) return emptyList()
        return (startYear..endYear).map { yearValue ->
            val year = Year.of(yearValue)
            val start = year.atDay(1).atStartOfDay(zoneId).toInstant()
            val end = year.plusYears(1).atDay(1).atStartOfDay(zoneId).toInstant()
            TimelineBucket(
                label = yearValue.toString(),
                startMillis = start.toEpochMilli(),
                endMillis = end.toEpochMilli(),
                inclusiveEnd = false
            )
        }
    }

    private fun StatsTimeRange.resolveBounds(
        events: List<PlaybackEvent>,
        nowMillis: Long,
        zoneId: ZoneId
    ): Pair<Long?, Long> {
        val nowInstant = Instant.ofEpochMilli(nowMillis)
        return when (this) {
            StatsTimeRange.DAY -> {
                val start = nowInstant.atZone(zoneId).toLocalDate().atStartOfDay(zoneId).toInstant().toEpochMilli()
                start to nowMillis
            }
            StatsTimeRange.WEEK -> {
                val start = nowInstant.atZone(zoneId)
                    .toLocalDate()
                    .with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                    .atStartOfDay(zoneId)
                    .toInstant()
                    .toEpochMilli()
                start to nowMillis
            }
            StatsTimeRange.MONTH -> {
                val start = YearMonth.from(nowInstant.atZone(zoneId))
                    .atDay(1)
                    .atStartOfDay(zoneId)
                    .toInstant()
                    .toEpochMilli()
                start to nowMillis
            }
            StatsTimeRange.YEAR -> {
                val start = nowInstant.atZone(zoneId)
                    .toLocalDate()
                    .withDayOfYear(1)
                    .atStartOfDay(zoneId)
                    .toInstant()
                    .toEpochMilli()
                start to nowMillis
            }
            StatsTimeRange.ALL -> {
                val start = events.minOfOrNull { it.startMillis() }
                start to nowMillis
            }
        }
    }

    private data class TimelineBucket(
        val label: String,
        val startMillis: Long,
        val endMillis: Long,
        val inclusiveEnd: Boolean
    )

    private fun PlaybackEvent.startMillis(): Long {
        val end = (endTimestamp ?: timestamp).coerceAtLeast(0L)
        val inferredStart = (startTimestamp ?: (end - durationMs)).coerceAtLeast(0L)
        return min(inferredStart, end)
    }

    private fun PlaybackEvent.endMillis(): Long {
        val end = (endTimestamp ?: timestamp).coerceAtLeast(0L)
        val start = startMillis()
        return max(end, start)
    }

    private fun notifyStatsChanged() {
        _refreshVersion.update { current ->
            if (current == Long.MAX_VALUE) {
                1L
            } else {
                current + 1L
            }
        }
    }

    companion object {
        private const val DEFAULT_PLAYBACK_HISTORY_LIMIT = 500
        private const val MAX_PLAYBACK_HISTORY_LIMIT = 5_000
        const val UNKNOWN_ARTIST = "Unknown Artist"
        private val MAX_HISTORY_AGE_MS = TimeUnit.DAYS.toMillis(730) // Keep roughly two years of history
        private const val SEGMENT_JOIN_TOLERANCE_MS = 0L
        /** Genre values that are placeholder/fallback and should not appear in top-genre stats. */
        val UNKNOWN_GENRE_KEYS: Set<String> = setOf(
            "Unknown Genre", "unknown genre", "YouTube Music", "youtube music"
        )
        /** Album values that are placeholder/fallback and should not appear in top-album stats. */
        val UNKNOWN_ALBUM_KEYS: Set<String> = setOf(
            "Unknown Album", "unknown album", "YouTube Music", "youtube music"
        )
        /** Artist values that are placeholder/fallback and should not appear in top-artist stats. */
        val UNKNOWN_ARTIST_KEYS: Set<String> = setOf(
            "unknown", "unknown artist", "<unknown>", "various artists", "various", "unknown artists"
        )
    }
}

enum class StatsTimeRange(val displayName: String) {
    DAY("Today"),
    WEEK("Week to Date"),
    MONTH("Month to Date"),
    YEAR("Year to Date"),
    ALL("All Time")
}
