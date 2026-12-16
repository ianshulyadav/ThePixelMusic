package com.unshoo.pixelmusic.data.stats

import com.google.common.truth.Truth.assertThat
import com.google.gson.Gson
import com.unshoo.pixelmusic.data.backup.module.PlaybackHistoryModuleHandler
import com.unshoo.pixelmusic.data.model.ArtistRef
import com.unshoo.pixelmusic.data.model.Song
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.TimeUnit
import io.mockk.every
import io.mockk.mockk
import kotlin.io.path.createTempDirectory
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test

class PlaybackStatsRepositoryTest {

    @Test
    fun `release history survives upgrade new plays restart and backup restore`() = runTest {
        val dir = createTempDirectory("release-stats").toFile()
        val file = File(dir, "playback_history.json")
        file.writeText("""[
            {"a":"old","b":1600000000000,"c":30000,"d":1599999970000,"e":1600000000000,
             "f":"Old track","g":"Singer","h":"cover","i":"Rock","j":"Record"},
            {"songId":"named","timestamp":1600000050000,"durationMs":20000}
        ]""")
        val repository = createRepository(dir)
        repository.recordPlayback("new", 45_000, 1_800_000_000_000)
        val reopened = createRepository(dir)
        val history = reopened.loadEventsSnapshot()
        assertThat(history.map { it.songId }).containsExactly("old", "named", "new").inOrder()
        assertThat(history.first().title).isEqualTo("Old track")
        assertThat(history.first().artist).isEqualTo("Singer")
        assertThat(history.first().durationMs).isEqualTo(30_000)
        assertThat(history.first().album).isEqualTo("Record")
        assertThat(file.readText()).contains("\"songId\":\"old\"")
        val backup = PlaybackHistoryModuleHandler(reopened, Gson()).export()
        val restored = createRepository()
        PlaybackHistoryModuleHandler(restored, Gson()).restore(backup)
        assertThat(restored.loadEventsSnapshot()).isEqualTo(history)
    }

    @Test
    fun `last verified history survives a damaged primary and further writes`() = runTest {
        val dir = createTempDirectory("stats-recovery").toFile()
        val repository = createRepository(dir)
        repository.recordPlayback("old", 45_000, 1_700_000_000_000)
        repository.recordPlayback("latest", 20_000, 1_700_000_040_000)
        File(dir, "playback_history.json").writeText("[{")
        val recovered = createRepository(dir)
        recovered.recordPlayback("new", 30_000, 1_700_000_100_000)
        assertThat(recovered.loadEventsSnapshot().map { it.songId }).containsExactly("old", "new")
    }

    @Test
    fun `unknown rows cannot be silently lost during recording or export`() = runTest {
        val dir = createTempDirectory("stats-invalid").toFile()
        val file = File(dir, "playback_history.json")
        val original = """[{"songId":"valid","timestamp":50000,"durationMs":5000},{"unknown":true}]"""
        file.writeText(original)
        val repository = createRepository(dir)
        repository.recordPlayback("new", 30_000, 100_000)
        assertThat(file.readText()).isEqualTo(original)
        assertThat(runCatching { repository.exportEventsForBackup() }.isFailure).isTrue()
    }

    @Test
    fun `loadSummary excludes event that only touches the start boundary`() = runTest {
        val repository = createRepository()
        val zoneId = ZoneId.systemDefault()
        val now = LocalDate.of(2026, 4, 10)
            .atStartOfDay(zoneId)
            .toInstant()
            .toEpochMilli()

        val boundaryTouchingEvent = PlaybackStatsRepository.PlaybackEvent(
            songId = "song-1",
            timestamp = now,
            durationMs = 10_000L,
            startTimestamp = now - 10_000L,
            endTimestamp = now
        )

        val summary = repository.buildSummaryFromEvents(
            range = StatsTimeRange.DAY,
            songs = listOf(song("song-1")),
            allEvents = listOf(boundaryTouchingEvent),
            nowMillis = now
        )

        assertThat(summary.totalDurationMs).isEqualTo(0L)
        assertThat(summary.totalPlayCount).isEqualTo(0)
    }

    @Test
    fun `loadSummary preserves playback longer than track duration`() = runTest {
        val repository = createRepository()
        val zoneId = ZoneId.systemDefault()
        val start = LocalDate.of(2026, 4, 10)
            .atTime(10, 0)
            .atZone(zoneId)
            .toInstant()
            .toEpochMilli()
        val listenedMs = TimeUnit.MINUTES.toMillis(15)
        val event = PlaybackStatsRepository.PlaybackEvent(
            songId = "song-1",
            timestamp = start + listenedMs,
            durationMs = listenedMs,
            startTimestamp = start,
            endTimestamp = start + listenedMs
        )

        val summary = repository.buildSummaryFromEvents(
            range = StatsTimeRange.DAY,
            songs = listOf(song("song-1", durationMs = TimeUnit.MINUTES.toMillis(3))),
            allEvents = listOf(event),
            nowMillis = start + listenedMs + 1_000L
        )

        assertThat(summary.totalDurationMs).isEqualTo(listenedMs)
        assertThat(summary.totalPlayCount).isEqualTo(1)
        assertThat(summary.songs.single().totalDurationMs).isEqualTo(listenedMs)
    }

    @Test
    fun `loadSummary does not count short gaps between spans as listened time`() = runTest {
        val repository = createRepository()
        val zoneId = ZoneId.systemDefault()
        val start = LocalDate.of(2026, 4, 10)
            .atTime(12, 0)
            .atZone(zoneId)
            .toInstant()
            .toEpochMilli()
        val firstDurationMs = 10_000L
        val secondDurationMs = 10_000L
        val gapMs = 1_000L
        val events = listOf(
            PlaybackStatsRepository.PlaybackEvent(
                songId = "song-1",
                timestamp = start + firstDurationMs,
                durationMs = firstDurationMs,
                startTimestamp = start,
                endTimestamp = start + firstDurationMs
            ),
            PlaybackStatsRepository.PlaybackEvent(
                songId = "song-2",
                timestamp = start + firstDurationMs + gapMs + secondDurationMs,
                durationMs = secondDurationMs,
                startTimestamp = start + firstDurationMs + gapMs,
                endTimestamp = start + firstDurationMs + gapMs + secondDurationMs
            )
        )

        val summary = repository.buildSummaryFromEvents(
            range = StatsTimeRange.DAY,
            songs = listOf(song("song-1"), song("song-2")),
            allEvents = events,
            nowMillis = start + firstDurationMs + gapMs + secondDurationMs + 1_000L
        )

        assertThat(summary.totalDurationMs).isEqualTo(firstDurationMs + secondDurationMs)
        assertThat(summary.totalPlayCount).isEqualTo(2)
    }

    @Test
    fun `buildSummaryFromEvents uses event spans without filesystem persistence`() = runTest {
        val repository = createRepository()
        val start = LocalDate.of(2026, 4, 10)
            .atTime(9, 0)
            .atZone(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()
        val durationMs = 30_000L
        val events = listOf(
            PlaybackStatsRepository.PlaybackEvent(
                songId = "song-1",
                timestamp = start + durationMs,
                durationMs = durationMs,
                startTimestamp = start,
                endTimestamp = start + durationMs
            )
        )

        val summary = repository.buildSummaryFromEvents(
            range = StatsTimeRange.DAY,
            songs = listOf(song("song-1")),
            allEvents = events,
            nowMillis = start + durationMs + 1_000L
        )

        assertThat(summary.totalDurationMs).isEqualTo(durationMs)
        assertThat(summary.uniqueSongs).isEqualTo(1)
    }

    @Test
    fun `loadSummary separates multi artist playback in top artists`() = runTest {
        val repository = createRepository()
        val zoneId = ZoneId.systemDefault()
        val start = LocalDate.of(2026, 4, 10)
            .atTime(14, 0)
            .atZone(zoneId)
            .toInstant()
            .toEpochMilli()
        val durationMs = 60_000L
        val event = PlaybackStatsRepository.PlaybackEvent(
            songId = "song-1",
            timestamp = start + durationMs,
            durationMs = durationMs,
            startTimestamp = start,
            endTimestamp = start + durationMs
        )
        val collaboration = song(
            songId = "song-1",
            artist = "Artist A",
            artists = listOf(
                ArtistRef(id = 1L, name = "Artist A", isPrimary = true),
                ArtistRef(id = 2L, name = "Artist B", isPrimary = false)
            )
        )

        val summary = repository.buildSummaryFromEvents(
            range = StatsTimeRange.DAY,
            songs = listOf(collaboration),
            allEvents = listOf(event),
            nowMillis = start + durationMs + 1_000L
        )

        assertThat(summary.topArtists.map { it.artist })
            .containsExactly("Artist A", "Artist B")
            .inOrder()
        summary.topArtists.forEach { artist ->
            assertThat(artist.totalDurationMs).isEqualTo(durationMs)
            assertThat(artist.playCount).isEqualTo(1)
            assertThat(artist.uniqueSongs).isEqualTo(1)
        }
    }

    @Test
    fun `loadSummary counts separated artists in genre uniqueness`() = runTest {
        val repository = createRepository()
        val zoneId = ZoneId.systemDefault()
        val start = LocalDate.of(2026, 4, 10)
            .atTime(15, 0)
            .atZone(zoneId)
            .toInstant()
            .toEpochMilli()
        val durationMs = 30_000L
        val event = PlaybackStatsRepository.PlaybackEvent(
            songId = "song-1",
            timestamp = start + durationMs,
            durationMs = durationMs,
            startTimestamp = start,
            endTimestamp = start + durationMs
        )
        val collaboration = song(
            songId = "song-1",
            artist = "Artist A",
            artists = listOf(
                ArtistRef(id = 1L, name = "Artist A", isPrimary = true),
                ArtistRef(id = 2L, name = "Artist B", isPrimary = false)
            ),
            genre = "Pop"
        )

        val summary = repository.buildSummaryFromEvents(
            range = StatsTimeRange.DAY,
            songs = listOf(collaboration),
            allEvents = listOf(event),
            nowMillis = start + durationMs + 1_000L
        )

        assertThat(summary.topGenres.single().uniqueArtists).isEqualTo(2)
    }

    @Test
    fun `summaryBetween DAY ending at midnight buckets into the target day`() = runTest {
        val repository = createRepository()
        val zoneId = ZoneId.systemDefault()
        val day = LocalDate.of(2026, 4, 10)
        val dayStart = day.atStartOfDay(zoneId).toInstant().toEpochMilli()
        val nextDayStart = day.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
        val playStart = day.atTime(21, 0).atZone(zoneId).toInstant().toEpochMilli()
        val durationMs = TimeUnit.MINUTES.toMillis(10)
        val event = PlaybackStatsRepository.PlaybackEvent(
            songId = "song-1",
            timestamp = playStart + durationMs,
            durationMs = durationMs,
            startTimestamp = playStart,
            endTimestamp = playStart + durationMs,
            title = "Song 1"
        )

        val summary = repository.summaryBetween(
            range = StatsTimeRange.DAY,
            songs = listOf(song("song-1")),
            events = listOf(event),
            startMillis = dayStart,
            endMillis = nextDayStart,
            zoneId = zoneId
        )

        assertThat(summary.totalDurationMs).isEqualTo(durationMs)
        assertThat(summary.timeline.sumOf { it.totalDurationMs }).isEqualTo(durationMs)
        assertThat(summary.timeline.last().totalDurationMs).isEqualTo(durationMs)
    }

    @Test
    fun `recordPlayback across midnight preserves previous day history`() = runTest {
        val repository = createRepository()
        val zoneId = ZoneId.systemDefault()
        val day1 = LocalDate.of(2026, 4, 10)
        val day2 = LocalDate.of(2026, 4, 11)
        val day1PlayEnd = day1.atTime(23, 50).atZone(zoneId).toInstant().toEpochMilli()
        val day2PlayEnd = day2.atTime(0, 5).atZone(zoneId).toInstant().toEpochMilli()

        repository.recordPlayback(
            songId = "song-1",
            durationMs = TimeUnit.MINUTES.toMillis(5),
            timestamp = day1PlayEnd,
            title = "Song 1",
            artist = "Artist 1"
        )
        repository.recordPlayback(
            songId = "song-2",
            durationMs = TimeUnit.MINUTES.toMillis(3),
            timestamp = day2PlayEnd,
            title = "Song 2",
            artist = "Artist 2"
        )

        val allEvents = repository.loadEventsSnapshot()
        assertThat(allEvents).hasSize(2)
        val day1Summary = repository.summaryBetween(
            range = StatsTimeRange.DAY,
            songs = listOf(song("song-1"), song("song-2")),
            events = allEvents,
            startMillis = day1.atStartOfDay(zoneId).toInstant().toEpochMilli(),
            endMillis = day2.atStartOfDay(zoneId).toInstant().toEpochMilli(),
            zoneId = zoneId
        )
        assertThat(day1Summary.totalPlayCount).isEqualTo(1)
        assertThat(day1Summary.totalDurationMs).isEqualTo(TimeUnit.MINUTES.toMillis(5))

        val day2Summary = repository.loadSummary(
            range = StatsTimeRange.DAY,
            songs = listOf(song("song-1"), song("song-2")),
            nowMillis = day2PlayEnd + 1_000L
        )
        assertThat(day2Summary.totalPlayCount).isEqualTo(1)
        assertThat(day2Summary.totalDurationMs).isEqualTo(TimeUnit.MINUTES.toMillis(3))
    }

    @Test
    fun `recordPlayback does not overwrite corrupt non-empty history file`() = runTest {
        val dir = createTempDirectory("playback-stats-corrupt-").toFile()
        val historyFile = File(dir, "playback_history.json")
        val corruptPayload = "{not valid json"
        historyFile.writeText(corruptPayload, Charsets.UTF_8)
        val repository = createRepository(dir)

        repository.recordPlayback(
            songId = "song-new",
            durationMs = 30_000L,
            timestamp = 1_700_000_000_000L,
            title = "New Song"
        )

        assertThat(historyFile.readText(Charsets.UTF_8)).isEqualTo(corruptPayload)
    }

    @Test
    fun `recordPlayback recovers from backup file when primary file is blank`() = runTest {
        val dir = createTempDirectory("playback-stats-bak-").toFile()
        val repository = createRepository(dir)
        repository.recordPlayback(
            songId = "song-old",
            durationMs = 45_000L,
            timestamp = 1_700_000_000_000L,
            title = "Old Song"
        )
        val historyFile = File(dir, "playback_history.json")
        val backupFile = File(dir, "playback_history.json.bak")
        historyFile.copyTo(backupFile, overwrite = true)
        historyFile.writeText("", Charsets.UTF_8)

        repository.recordPlayback(
            songId = "song-new",
            durationMs = 30_000L,
            timestamp = 1_700_000_100_000L,
            title = "New Song"
        )

        val events = repository.loadEventsSnapshot()
        assertThat(events.map { it.songId }).containsExactly("song-old", "song-new").inOrder()
    }

    @Test
    fun `concurrent recordPlayback calls do not drop events`() = runTest {
        val repository = createRepository()
        val baseTime = 1_700_000_000_000L

        (1..20).map { index ->
            async {
                repository.recordPlayback(
                    songId = "song-$index",
                    durationMs = 20_000L,
                    timestamp = baseTime + index * 30_000L,
                    title = "Song $index"
                )
            }
        }.awaitAll()

        val events = repository.loadEventsSnapshot()
        assertThat(events).hasSize(20)
    }

    private fun createRepository(
        dir: File = createTempDirectory("playback-stats-test-${Instant.now().toEpochMilli()}-").toFile()
    ): PlaybackStatsRepository {
        val testContext = mockk<android.content.Context>(relaxed = true)
        every { testContext.filesDir } returns dir
        return PlaybackStatsRepository(testContext)
    }

    private fun song(
        songId: String,
        durationMs: Long = 5 * 60 * 1000L,
        artist: String = "Artist",
        artists: List<ArtistRef> = emptyList(),
        genre: String? = null
    ): Song = Song(
        id = songId,
        title = "Song $songId",
        artist = artist,
        artistId = 1L,
        artists = artists,
        album = "Album",
        albumId = 1L,
        path = "/music/$songId.mp3",
        contentUriString = "content://media/external/audio/media/$songId",
        albumArtUriString = null,
        duration = durationMs,
        genre = genre,
        mimeType = "audio/mpeg",
        bitrate = 320_000,
        sampleRate = 44_100
    )
}
