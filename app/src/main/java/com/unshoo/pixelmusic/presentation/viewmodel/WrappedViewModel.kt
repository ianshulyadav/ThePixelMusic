package com.unshoo.pixelmusic.presentation.viewmodel

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.unshoo.pixelmusic.data.database.MusicDao
import com.unshoo.pixelmusic.data.database.toSongs
import com.unshoo.pixelmusic.data.model.Song
import com.unshoo.pixelmusic.data.preferences.PlaylistPreferencesRepository
import com.unshoo.pixelmusic.data.repository.ArtistImageRepository
import com.unshoo.pixelmusic.data.stats.PlaybackStatsRepository
import com.unshoo.pixelmusic.data.stats.PlaybackStatsRepository.PlaybackStatsSummary
import com.unshoo.pixelmusic.data.stats.PlaybackStatsRepository.SongPlaybackSummary
import com.unshoo.pixelmusic.data.stats.StatsTimeRange
import com.unshoo.pixelmusic.data.stats.WrappedGenreResolver
import com.unshoo.pixelmusic.utils.YouTubeIdUtils
import unshoo.ianshulyadav.pixelmusic.innertube.YouTube as InnerTubeYouTube
import unshoo.ianshulyadav.pixelmusic.innertube.models.ArtistItem
import unshoo.ianshulyadav.pixelmusic.innertube.models.SongItem
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import com.unshoo.pixelmusic.data.preferences.*
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.*
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.Preferences
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.time.DayOfWeek
import java.util.Locale
import javax.inject.Inject

/** The story pages of Pixel Wrapped, in the order they are shown. */
enum class WrappedSlide {
    INTRO, MINUTES, TOP_SONG, TOP_SONGS, TOP_ARTIST, TOP_ALBUMS, GENRES, CLOCK, HABITS, DISCOVERY, REPEAT, PERSONALITY, SUMMARY
}

enum class WrappedPersonality {
    LOYALIST, NIGHT_OWL, EARLY_BIRD, EXPLORER, GENRE_HOPPER, ON_REPEAT, ALL_ROUNDER
}

@Immutable
data class WrappedSong(
    val id: String,
    val title: String,
    val artist: String,
    val artUri: String?,
    val minutes: Long,
    val plays: Int,
)

@Immutable
data class WrappedArtist(
    val name: String,
    val imageUrl: String?,
    val minutes: Long,
    val plays: Int,
    val uniqueSongs: Int,
    /** Share of all listening time, 0..100. */
    val sharePercent: Float,
)

@Immutable
data class WrappedAlbum(
    val name: String,
    val artUri: String?,
    val minutes: Long,
    val plays: Int,
)

@Immutable
data class WrappedGenre(
    val name: String,
    /** Share of genre-tagged listening, 0..100. */
    val percent: Float,
)

@Immutable
data class WrappedData(
    val period: WrappedPeriod,
    val discoveries: Int,
    val repeatDays: Int,
    val totalMinutes: Long,
    val totalPlays: Int,
    val uniqueSongs: Int,
    val uniqueArtists: Int,
    /** Minutes per month (or per timeline bucket), for the small bar chart. */
    val timeline: List<Pair<String, Long>>,
    val peakTimelineLabel: String?,
    val topSongs: List<WrappedSong>,
    val topArtists: List<WrappedArtist>,
    val topAlbums: List<WrappedAlbum>,
    val topGenres: List<WrappedGenre>,
    /** Listening minutes per hour of the day, 24 entries. */
    val hourly: List<Long>,
    val peakHour: Int?,
    val loudestDay: DayOfWeek?,
    val activeDays: Int,
    val daysInRange: Int,
    val longestStreakDays: Int,
    val longestSessionMinutes: Long,
    val totalSessions: Int,
    val personality: WrappedPersonality,
) {
    val slides: List<WrappedSlide>
        get() = WrappedSlide.entries.filter { slide ->
            when (slide) {
                WrappedSlide.TOP_SONG, WrappedSlide.TOP_SONGS, WrappedSlide.REPEAT -> topSongs.isNotEmpty()
                WrappedSlide.TOP_ARTIST -> topArtists.isNotEmpty()
                WrappedSlide.TOP_ALBUMS -> topAlbums.isNotEmpty()
                WrappedSlide.GENRES -> topGenres.isNotEmpty()
                WrappedSlide.CLOCK -> peakHour != null
                else -> true
            }
        }
}

sealed interface WrappedUiState {
    data object Loading : WrappedUiState
    data object Empty : WrappedUiState
    data class Ready(val data: WrappedData) : WrappedUiState
    data class Error(val message: String) : WrappedUiState
}

@HiltViewModel
class WrappedViewModel @Inject constructor(
    private val playbackStatsRepository: PlaybackStatsRepository,
    private val musicDao: MusicDao,
    private val artistImageRepository: ArtistImageRepository,
    private val playlistPreferencesRepository: PlaylistPreferencesRepository,
    private val genreResolver: WrappedGenreResolver,
    @ApplicationContext private val appContext: Context,
) : ViewModel() {

    private val _uiState = MutableStateFlow<WrappedUiState>(WrappedUiState.Loading)
    val uiState: StateFlow<WrappedUiState> = _uiState.asStateFlow()

    /** Ordered playback candidates for each chapter. */
    private var soundtrack: Map<WrappedSlide, List<Song>> = emptyMap()
    private var playableById: Map<String, Song?> = emptyMap()
    private var allSongSummaries: List<SongPlaybackSummary> = emptyList()
    private var librarySongs: Map<String, Song> = emptyMap()

    val settings = WrappedStore.observe(appContext).stateIn(viewModelScope, SharingStarted.Eagerly, WrappedPreferences())
    private val chosen = MutableStateFlow<WrappedPeriod?>(null)
    val selection = chosen.asStateFlow()
    private val refresh = MutableStateFlow(0)
    private val availablePeriods = MutableStateFlow<List<WrappedPeriod>>(emptyList())
    val periods = availablePeriods.asStateFlow()

    fun <T> set(key: Preferences.Key<T>, value: T) {
        viewModelScope.launch { appContext.dataStore.edit { it[key] = value } }
    }

    fun toggleChapter(slide: WrappedSlide, enabled: Boolean) {
        viewModelScope.launch {
            appContext.dataStore.edit {
                val hidden = it[WrappedStore.hidden].orEmpty()
                it[WrappedStore.hidden] = if (enabled) hidden - slide.name else hidden + slide.name
            }
        }
    }

    fun select(period: WrappedPeriod) { chosen.value = period }
    fun retry() { refresh.value++ }

    init {
        viewModelScope.launch {
            combine(WrappedStore.observe(appContext).map { it.monthly }.distinctUntilChanged(), selection, refresh) { monthly, selected, token ->
                (selected?.takeIf { it.monthly == monthly } ?: WrappedPeriod.latest(monthly)) to token
            }.distinctUntilChanged().collectLatest { (period, _) ->
                _uiState.value = WrappedUiState.Loading
                try {
                    val result = withContext(Dispatchers.IO) { build(period) }
                    _uiState.value = result?.let { WrappedUiState.Ready(it) } ?: WrappedUiState.Empty
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    _uiState.value = WrappedUiState.Error(e.localizedMessage ?: e.javaClass.simpleName)
                }
            }
        }
    }

    private suspend fun build(period: WrappedPeriod): WrappedData? {
        val songs = musicDao.getAllSongsList().toSongs()
        librarySongs = songs.associateBy { it.id }
        val zone = ZoneId.systemDefault()
        val events = playbackStatsRepository.loadEventsSnapshot()
        fun LocalDate.millis() = atStartOfDay(zone).toInstant().toEpochMilli()
        val latest = WrappedPeriod.latest(period.monthly)
        availablePeriods.value = (listOf(latest) + events.map {
            val day = java.time.Instant.ofEpochMilli(it.timestamp).atZone(zone).toLocalDate()
            WrappedPeriod(if (period.monthly) day.withDayOfMonth(1) else day.withDayOfYear(1), period.monthly)
        }).distinct().filter { it.start <= latest.start }.sortedByDescending { it.start }
        val summary = playbackStatsRepository.summaryBetween(
            if (period.monthly) StatsTimeRange.MONTH else StatsTimeRange.YEAR, songs, events,
            period.start.millis(), minOf(System.currentTimeMillis(), period.next.millis() - 1), zone
        )
        if (summary.totalDurationMs < RECAP_MIN_MS) return null

        allSongSummaries = summary.songs.ifEmpty { summary.topSongs }
        val total = summary.totalDurationMs.coerceAtLeast(1L)

        val topSongSummaries = summary.topSongs.take(TOP_COUNT)
        val artistSummaries = summary.topArtists.take(TOP_COUNT)
        // Resolve independent artwork and genre data together, preserving listening rank.
        val (songArt, artistImages, genreShares) = coroutineScope {
            val covers = topSongSummaries.map { song -> async { songArtFor(song) } }
            val photos = artistSummaries.map { artist -> async { artistPhotoFor(artist.artist) } }
            val genres = try {
                genreResolver.resolve(allSongSummaries, librarySongs)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                emptyList()
            }
            Triple(covers.awaitAll(), photos.awaitAll(), genres)
        }
        val topSongs = topSongSummaries.mapIndexed { index, it ->
            WrappedSong(it.songId, it.title, it.artist, songArt[index], it.totalDurationMs.toMinutes(), it.playCount)
        }

        val topArtists = artistSummaries.mapIndexed { index, it ->
            WrappedArtist(
                name = it.artist,
                imageUrl = artistImages.getOrNull(index),
                minutes = it.totalDurationMs.toMinutes(),
                plays = it.playCount,
                uniqueSongs = it.uniqueSongs,
                sharePercent = it.totalDurationMs * 100f / total,
            )
        }

        val topAlbums = summary.topAlbums
            .filter { it.album.isNotBlank() && !it.album.equals("<unknown>", ignoreCase = true) }
            .take(TOP_COUNT)
            .map { WrappedAlbum(it.album, it.albumArtUri, it.totalDurationMs.toMinutes(), it.playCount) }

        // Library tags where present, iTunes genres for streamed songs; weighted by time.
        val topGenres = genreShares
            .take(TOP_COUNT)
            .map { WrappedGenre(it.genre, it.percent) }

        val hourly = LongArray(24)
        summary.dayListeningDistribution?.buckets?.forEach { bucket ->
            val hour = (bucket.startMinute / 60).coerceIn(0, 23)
            hourly[hour] += bucket.totalDurationMs
        }
        val peakHour = hourly.indices.maxByOrNull { hourly[it] }?.takeIf { hourly[it] > 0 }

        val days = summary.dayListeningDistribution?.days.orEmpty()
        val loudestDay = days
            .groupBy { it.date.dayOfWeek }
            .mapValues { (_, list) -> list.sumOf { it.totalDurationMs } }
            .maxByOrNull { it.value }
            ?.takeIf { it.value > 0 }
            ?.key

        val daysInRange = java.time.temporal.ChronoUnit.DAYS.between(
            period.start, minOf(LocalDate.now().plusDays(1), period.next)
        ).toInt()
        val data = WrappedData(
            period = period,
            discoveries = allSongSummaries.map { it.songId }.toSet().minus(
                events.asSequence().filter { it.timestamp < period.start.millis() }.map { it.songId }.toSet()
            ).size,
            repeatDays = events.asSequence()
                .filter { it.songId == topSongs.firstOrNull()?.id }
                .map { java.time.Instant.ofEpochMilli(it.timestamp).atZone(zone).toLocalDate() }
                .filter { it >= period.start && it < period.next }.distinct().count(),
            totalMinutes = summary.totalDurationMs.toMinutes(),
            totalPlays = summary.totalPlayCount,
            uniqueSongs = summary.uniqueSongs,
            uniqueArtists = summary.topArtists.size,
            timeline = summary.timeline.map { it.label to it.totalDurationMs.toMinutes() },
            peakTimelineLabel = summary.peakTimeline?.takeIf { it.totalDurationMs > 0 }?.label,
            topSongs = topSongs,
            topArtists = topArtists,
            topAlbums = topAlbums,
            topGenres = topGenres,
            hourly = hourly.map { it.toMinutes() },
            peakHour = peakHour,
            loudestDay = loudestDay,
            activeDays = summary.activeDays,
            daysInRange = daysInRange.coerceAtLeast(summary.activeDays),
            longestStreakDays = summary.longestStreakDays,
            longestSessionMinutes = summary.longestSessionDurationMs.toMinutes(),
            totalSessions = summary.totalSessions,
            personality = personalityOf(summary, hourly, topArtists, genreShares.map { it.percent }, peakHour),
        )
        soundtrack = buildSoundtrack(data)
        return data
    }

    /**
     * A cover that really loads: the song's own art when it opens, else the art of the
     * best YouTube Music match for its title and artist.
     */
    private suspend fun songArtFor(song: SongPlaybackSummary): String? {
        val own = song.albumArtUri?.takeIf { it.isNotBlank() }
        if (own != null && artOpens(own)) return own
        val videoId = YouTubeIdUtils.extractVideoId(song.songId)
        val fromSearch = runCatching {
            withTimeoutOrNull(ARTIST_IMAGE_TIMEOUT_MS) {
                InnerTubeYouTube.search("${song.title} ${song.artist}", InnerTubeYouTube.SearchFilter.FILTER_SONG)
                    .getOrNull()
                    ?.items
                    ?.filterIsInstance<SongItem>()
                    ?.let { items -> items.firstOrNull { it.id == videoId } ?: items.firstOrNull() }
                    ?.thumbnail
                    ?.replace(Regex("""=w\d+-h\d+"""), "=w544-h544")
            }
        }.getOrNull()
        if (!fromSearch.isNullOrBlank()) return fromSearch
        if (videoId.length == 11 && !song.songId.startsWith("-") && song.songId.any { it.isLetter() }) {
            return "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
        }
        return own
    }

    /** Local covers (content:// and file paths) exist only when the file has embedded art. */
    private fun artOpens(uri: String): Boolean {
        val parsed = Uri.parse(uri)
        return when (parsed.scheme) {
            "content", "file", "android.resource" -> runCatching {
                appContext.contentResolver.openInputStream(parsed)?.use { it.read() >= 0 } == true
            }.getOrDefault(false)
            null -> runCatching { java.io.File(uri).let { it.isFile && it.length() > 0 } }.getOrDefault(false)
            else -> true
        }
    }

    /** Keep custom artist images first, then try the library and an exact artist-channel match. */
    private suspend fun artistPhotoFor(name: String): String? {
        val fromLibrary = runCatching {
            withTimeoutOrNull(ARTIST_IMAGE_TIMEOUT_MS) {
                val id = musicDao.getArtistIdByNormalizedName(name) ?: 0L
                artistImageRepository.getEffectiveArtistImageUrl(id, name)
            }
        }.getOrNull()
        if (!fromLibrary.isNullOrBlank()) return wrappedArtistImageUrl(fromLibrary)
        return runCatching {
            withTimeoutOrNull(ARTIST_IMAGE_TIMEOUT_MS) {
                InnerTubeYouTube.search(name, InnerTubeYouTube.SearchFilter.FILTER_ARTIST).getOrNull()
                    ?.items
                    ?.filterIsInstance<ArtistItem>()
                    ?.firstOrNull { it.title.trim().equals(name.trim(), ignoreCase = true) }
                    ?.thumbnail
                    ?.replace(Regex("""=w\d+-h\d+"""), "=w544-h544")
            }
        }.getOrNull()
    }

    /**
     * Scores every listening type against what a typical listener looks like (a score of 1 means
     * "clearly more than usual") and picks the strongest. Time-of-day types also need the peak
     * hour to agree, so the personality never contradicts the listening clock.
     */
    private fun personalityOf(
        summary: PlaybackStatsSummary,
        hourly: LongArray,
        topArtists: List<WrappedArtist>,
        genrePercents: List<Float>,
        peakHour: Int?,
    ): WrappedPersonality {
        val total = summary.totalDurationMs.coerceAtLeast(1L).toFloat()
        val plays = summary.totalPlayCount.coerceAtLeast(1)

        // Night is 22:00-04:59 (7 hours, ~29% of the day); morning is 05:00-09:59.
        val nightShare = ((0..4) + (22..23)).sumOf { hourly[it] } / total
        val morningShare = (5..9).sumOf { hourly[it] } / total
        val peakIsNight = peakHour != null && (peakHour >= 22 || peakHour <= 4)
        val peakIsMorning = peakHour != null && peakHour in 5..9

        val topSongPlayShare = (summary.topSongs.firstOrNull()?.playCount ?: 0) / plays.toFloat()
        val playsPerSong = plays / summary.uniqueSongs.coerceAtLeast(1).toFloat()
        val topArtistShare = (topArtists.firstOrNull()?.sharePercent ?: 0f) / 100f
        val top3ArtistShare = topArtists.take(3).sumOf { it.sharePercent.toDouble() }.toFloat() / 100f
        val variety = summary.uniqueSongs / plays.toFloat()
        val artistCount = summary.topArtists.size

        val scores = mapOf(
            WrappedPersonality.NIGHT_OWL to if (peakIsNight) nightShare / 0.40f else 0f,
            WrappedPersonality.EARLY_BIRD to if (peakIsMorning) morningShare / 0.30f else 0f,
            WrappedPersonality.ON_REPEAT to maxOf(topSongPlayShare / 0.10f, playsPerSong / 5f),
            WrappedPersonality.LOYALIST to maxOf(topArtistShare / 0.25f, top3ArtistShare / 0.55f),
            WrappedPersonality.EXPLORER to (variety / 0.65f) * (if (artistCount >= 25) 1.1f else 0.9f),
            WrappedPersonality.GENRE_HOPPER to genreEvenness(genrePercents) / 0.75f,
        )
        val best = scores.maxByOrNull { it.value }
        return if (best == null || best.value < 1f) WrappedPersonality.ALL_ROUNDER else best.key
    }

    /** 0..1: how evenly listening is spread over genres (normalised entropy); 0 with under 4 genres. */
    private fun genreEvenness(percents: List<Float>): Float {
        val p = percents.filter { it > 0f }.map { it / 100f }
        if (p.size < 4) return 0f
        val entropy = -p.sumOf { (it * kotlin.math.ln(it)).toDouble() }
        return (entropy / kotlin.math.ln(p.size.toDouble())).toFloat() * (if (p.first() < 0.4f) 1f else 0.7f)
    }

    // ---------------------------------------------------------------- playback

    /**
     * Each slide plays its own song, picked from what the slide is about: your #1 song on the
     * intro, your top artist's most played song on the artist slide, a song from your top album
     * and top genre on theirs, and other favourites elsewhere. A song plays on one slide only:
     * when a slide's pick has already played, it takes the next one in its category, then the
     * next unused song from your overall top list. A song repeats only when none is left.
     */
    private fun buildSoundtrack(data: WrappedData): Map<WrappedSlide, List<Song>> {
        val ranked = allSongSummaries.sortedByDescending { it.totalDurationMs }
        val genres = genreResolver.songGenres
        val secondArtist = data.topArtists.getOrNull(1)?.name

        fun category(slide: WrappedSlide): List<SongPlaybackSummary> = when (slide) {
            WrappedSlide.INTRO, WrappedSlide.TOP_SONGS, WrappedSlide.DISCOVERY -> ranked
            WrappedSlide.TOP_SONG, WrappedSlide.REPEAT -> allSongSummaries
            WrappedSlide.MINUTES -> ranked.drop(1)
            WrappedSlide.TOP_ARTIST -> data.topArtists.firstOrNull()?.let { songsByArtist(it.name) }.orEmpty()
            WrappedSlide.TOP_ALBUMS -> data.topAlbums.firstOrNull()?.let { songsByAlbum(it.name, it.artUri) }.orEmpty()
            WrappedSlide.GENRES -> data.topGenres.firstOrNull()?.let { top ->
                ranked.filter { genres[it.songId] == top.name }
            }.orEmpty()
            WrappedSlide.CLOCK -> ranked.drop(2)
            WrappedSlide.HABITS -> ranked.drop(3)
            WrappedSlide.PERSONALITY -> secondArtist?.let { songsByArtist(it) }.orEmpty() + ranked.drop(4)
            WrappedSlide.SUMMARY -> ranked
        }

        val used = mutableSetOf<String>()
        return data.slides.associateWith { slide ->
            // The summary returns to your #1 song, to end where the story began.
            if (slide == WrappedSlide.SUMMARY) {
                return@associateWith ranked.mapNotNull(::toPlayable).take(SOUNDTRACK_TRIES)
            }
            val pool = category(slide) + ranked
            val fresh = if (slide == WrappedSlide.TOP_SONG || slide == WrappedSlide.REPEAT) emptyList()
                else pool.filter { it.songId !in used }
            val choices = (fresh + pool).distinctBy { it.songId }.mapNotNull(::toPlayable).take(SOUNDTRACK_TRIES)
            choices.firstOrNull()?.let { first ->
                pool.firstOrNull { toPlayable(it)?.id == first.id }?.let { used += it.songId }
            }
            choices
        }
    }

    /** The songs to try for [slide], best first. */
    fun soundtrackFor(slide: WrappedSlide): List<Song> = soundtrack[slide].orEmpty()

    fun songsByArtist(artist: String): List<SongPlaybackSummary> =
        allSongSummaries
            .filter { s ->
                s.artist.equals(artist, ignoreCase = true) ||
                    s.artist.split(',', '&', '/').any { it.trim().equals(artist, ignoreCase = true) } ||
                    librarySongs[s.songId]?.artists?.any { it.name.equals(artist, ignoreCase = true) } == true
            }
            .sortedByDescending { it.totalDurationMs }

    fun songsByAlbum(album: String, artUri: String? = null): List<SongPlaybackSummary> =
        allSongSummaries
            .filter {
                librarySongs[it.songId]?.album?.equals(album, ignoreCase = true) == true ||
                    (artUri != null && it.albumArtUri == artUri)
            }
            .sortedByDescending { it.totalDurationMs }

    /** A playable [Song] for a stats entry: the library copy, or a streaming one for YouTube ids. */
    fun toPlayable(entry: SongPlaybackSummary): Song? = playableById.getOrElse(entry.songId) {
        val song = librarySongs[entry.songId] ?: streamingSongFor(entry)
        playableById = playableById + (entry.songId to song)
        song
    }

    /** History entries for YouTube songs use ids like `youtube_<videoId>`; rebuild a streamable song. */
    private fun streamingSongFor(entry: SongPlaybackSummary): Song? {
        if (entry.songId.startsWith("-")) return null
        val videoId = YouTubeIdUtils.extractVideoId(entry.songId)
        if (videoId.length != 11) return null
        librarySongs["youtube_$videoId"]?.let { return it }
        return Song(
            id = "youtube_$videoId",
            title = entry.title,
            artist = entry.artist,
            artistId = 0L,
            album = "YouTube Music",
            albumId = 0L,
            path = "",
            contentUriString = "youtube://$videoId",
            albumArtUriString = entry.albumArtUri,
            duration = 0L,
            genre = "YouTube",
            mimeType = null,
            bitrate = null,
            sampleRate = null,
            youtubeId = videoId,
        )
    }

    fun playableById(songId: String): Song? =
        allSongSummaries.firstOrNull { it.songId == songId }?.let(::toPlayable)

    fun topSongsQueue(): List<Song> =
        allSongSummaries.sortedByDescending { it.totalDurationMs }.take(PLAYLIST_SIZE).mapNotNull(::toPlayable)

    fun artistQueue(artist: String): List<Song> = songsByArtist(artist).mapNotNull(::toPlayable)

    fun albumQueue(album: String, artUri: String?): List<Song> = songsByAlbum(album, artUri).mapNotNull(::toPlayable)

    fun saveTopSongsAsPlaylist(name: String, onComplete: (Boolean) -> Unit) {
        viewModelScope.launch {
            val ok = runCatching {
                val ids = topSongsQueue().map { it.id }
                if (ids.isEmpty()) return@runCatching false
                playlistPreferencesRepository.createPlaylist(name = name, songIds = ids)
                true
            }.getOrDefault(false)
            onComplete(ok)
        }
    }

    private fun Long.toMinutes(): Long = this / 60_000L

    companion object {

        private const val TOP_COUNT = 5
        private const val PLAYLIST_SIZE = 30
        private const val SOUNDTRACK_TRIES = 5
        private const val ARTIST_IMAGE_TIMEOUT_MS = 6_000L

        /** An hour as people say it, such as "11 AM" (or "11:00" where the 24-hour clock is used). */
        fun hourLabel(hour: Int): String {
            val pattern = android.text.format.DateFormat.getBestDateTimePattern(Locale.getDefault(), "h a")
            return java.time.LocalTime.of(hour.coerceIn(0, 23), 0)
                .format(java.time.format.DateTimeFormatter.ofPattern(pattern, Locale.getDefault()))
        }
    }
}

// Request the provider's medium artist image for recap cards. This keeps a stale
// full-size library placeholder out of the recap cache without clearing user artwork.
internal fun wrappedArtistImageUrl(url: String): String =
    if (url.startsWith("https://cdn-images.dzcdn.net/images/artist/")) {
        url.replace("/1000x1000-", "/500x500-")
    } else url
