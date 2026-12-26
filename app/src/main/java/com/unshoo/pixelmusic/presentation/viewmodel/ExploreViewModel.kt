package com.unshoo.pixelmusic.presentation.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import coil.imageLoader
import coil.request.ImageRequest
import com.unshoo.pixelmusic.utils.ContentFilterUtils
import com.unshoo.pixelmusic.data.feed.HomeShelfClassifier
import com.unshoo.pixelmusic.data.feed.ArtistImageResolver
import com.unshoo.pixelmusic.data.database.MusicDao
import com.unshoo.pixelmusic.data.model.Playlist
import com.unshoo.pixelmusic.data.model.Song
import com.unshoo.pixelmusic.data.preferences.PlaylistPreferencesRepository
import com.unshoo.pixelmusic.data.preferences.UserPreferencesRepository
import com.unshoo.pixelmusic.data.remote.youtube.DatastoreRepository
import com.unshoo.pixelmusic.data.remote.youtube.toNativeSong
import com.unshoo.pixelmusic.data.stats.PlaybackStatsRepository
import com.unshoo.pixelmusic.presentation.model.ExploreAlbumItemUiModel
import com.unshoo.pixelmusic.presentation.model.ExploreArtistItemUiModel
import com.unshoo.pixelmusic.presentation.model.ExploreChartsUiModel
import com.unshoo.pixelmusic.presentation.model.ExploreChipUiModel
import com.unshoo.pixelmusic.presentation.model.ExploreHeroItemUiModel
import com.unshoo.pixelmusic.presentation.model.ExploreItemUiModel
import com.unshoo.pixelmusic.presentation.model.ExplorePlaylistItemUiModel
import com.unshoo.pixelmusic.presentation.model.ExploreScreenUiState
import com.unshoo.pixelmusic.presentation.model.ExploreSectionUiModel
import com.unshoo.pixelmusic.presentation.model.ExploreSongItemUiModel
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectIndexed
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import unshoo.ianshulyadav.pixelmusic.innertube.YouTube
import unshoo.ianshulyadav.pixelmusic.innertube.models.AlbumItem
import unshoo.ianshulyadav.pixelmusic.innertube.models.ArtistItem
import unshoo.ianshulyadav.pixelmusic.innertube.models.PlaylistItem
import unshoo.ianshulyadav.pixelmusic.innertube.models.SongItem
import unshoo.ianshulyadav.pixelmusic.innertube.models.YTItem
import unshoo.ianshulyadav.pixelmusic.innertube.models.filterVideo
import unshoo.ianshulyadav.pixelmusic.innertube.pages.ChartsPage
import unshoo.ianshulyadav.pixelmusic.innertube.pages.HomePage
import com.unshoo.pixelmusic.data.database.toSong
import com.unshoo.pixelmusic.data.feed.FeedRepository
import com.unshoo.pixelmusic.data.feed.FeedAlbum
import com.unshoo.pixelmusic.data.feed.FeedArtist
import com.unshoo.pixelmusic.data.feed.FeedData
import com.unshoo.pixelmusic.data.feed.FeedInnerTubeApi
import com.unshoo.pixelmusic.data.feed.FeedMix
import com.unshoo.pixelmusic.data.feed.FeedSpotlight
import com.unshoo.pixelmusic.data.feed.GeneratedTrack
import com.unshoo.pixelmusic.data.feed.ImageDto
import com.unshoo.pixelmusic.data.feed.RecentTrack
import com.unshoo.pixelmusic.data.feed.RecentTrackArtistRef
import com.unshoo.pixelmusic.data.feed.YouTubeMusicTrack
import com.unshoo.pixelmusic.data.feed.YouTubePlaylistSummary
import com.unshoo.pixelmusic.data.feed.toSong
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

data class ExploreUiState(
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val isContinuationLoading: Boolean = false,
    val isChartsLoading: Boolean = false,
    val isSettled: Boolean = false,
    val homePageSections: List<HomePage.Section> = emptyList(),
    val homePageContinuation: String? = null,
    val newReleaseAlbums: List<AlbumItem> = emptyList(),
    val albumsForYou: List<AlbumItem> = emptyList(),
    val chartsPage: unshoo.ianshulyadav.pixelmusic.innertube.pages.ChartsPage? = null,
    val error: String? = null,
    val selectedFilter: String = "All",
    val recentMixes: List<Playlist> = emptyList(),
    val libraryPlaylists: List<Playlist> = emptyList(),
    val moodChips: List<HomePage.Chip> = emptyList(),
    val explorePageSections: List<HomePage.Section> = emptyList(),
    val activeMoodChip: HomePage.Chip? = null,
    val localSongs: Map<String, Song> = emptyMap(),
    val localTopArtists: List<FeedArtist> = emptyList(),
    val localHighlyRotatoryTracks: List<RecentTrack> = emptyList(),
    val localRecentlyAddedSongs: List<Song> = emptyList(),
    val isAdvancedExploreEnabled: Boolean = true,
    val preparedArtistsForYou: List<FeedArtist> = emptyList(),
    val preparedNewReleases: List<YouTubePlaylistSummary> = emptyList(),
    val preparedAlbumsForYou: List<FeedAlbum> = emptyList(),
    val preparedSpotlight: FeedSpotlight? = null,
    val preparedOtherHomeSections: List<HomePage.Section> = emptyList(),
    val preparedYtHomeQuickPicks: List<Song> = emptyList(),
    val preparedSpeedDialItems: List<YTItem> = emptyList(),
    val preparedDiscoverSongs: List<Song> = emptyList(),
    val preparedChartTracks: List<YouTubeMusicTrack> = emptyList(),
    val preparedChartPlaylistsAndAlbums: List<YouTubePlaylistSummary> = emptyList(),
)

@HiltViewModel
class ExploreViewModel @Inject constructor(
    private val playbackStatsRepository: PlaybackStatsRepository,
    private val playlistPreferencesRepository: PlaylistPreferencesRepository,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val musicDao: MusicDao,
    private val listeningStatsTracker: ListeningStatsTracker,
    private val datastoreRepository: DatastoreRepository,
    private val connectivityStateHolder: ConnectivityStateHolder,
    private val feedInnerTube: FeedInnerTubeApi,
    private val feedRepository: FeedRepository,
    @ApplicationContext private val context: Context
) : ViewModel() {

    var ioDispatcher: CoroutineDispatcher = Dispatchers.IO
    var defaultDispatcher: CoroutineDispatcher = Dispatchers.Default

    constructor(
        playbackStatsRepository: PlaybackStatsRepository,
        playlistPreferencesRepository: PlaylistPreferencesRepository,
        userPreferencesRepository: UserPreferencesRepository,
        musicDao: MusicDao,
        listeningStatsTracker: ListeningStatsTracker,
        datastoreRepository: DatastoreRepository,
        connectivityStateHolder: ConnectivityStateHolder,
        context: Context,
        ioDispatcher: CoroutineDispatcher,
        defaultDispatcher: CoroutineDispatcher = ioDispatcher
    ) : this(
        playbackStatsRepository,
        playlistPreferencesRepository,
        userPreferencesRepository,
        musicDao,
        listeningStatsTracker,
        datastoreRepository,
        connectivityStateHolder,
        feedInnerTube = FeedInnerTubeApi(
            okhttp3.OkHttpClient(),
            com.unshoo.pixelmusic.data.feed.FeedYtAuthBridge(datastoreRepository)
        ),
        context = context,
        ioDispatcher = ioDispatcher,
        defaultDispatcher = defaultDispatcher
    )

    constructor(
        playbackStatsRepository: PlaybackStatsRepository,
        playlistPreferencesRepository: PlaylistPreferencesRepository,
        userPreferencesRepository: UserPreferencesRepository,
        musicDao: MusicDao,
        listeningStatsTracker: ListeningStatsTracker,
        datastoreRepository: DatastoreRepository,
        connectivityStateHolder: ConnectivityStateHolder,
        feedInnerTube: FeedInnerTubeApi,
        context: Context,
        ioDispatcher: CoroutineDispatcher,
        defaultDispatcher: CoroutineDispatcher = ioDispatcher
    ) : this(
        playbackStatsRepository,
        playlistPreferencesRepository,
        userPreferencesRepository,
        musicDao,
        listeningStatsTracker,
        datastoreRepository,
        connectivityStateHolder,
        feedInnerTube,
        FeedRepository(
            feedInnerTube,
            com.unshoo.pixelmusic.data.feed.FeedTasteProfileProvider(
                userPreferencesRepository,
                feedInnerTube,
                datastoreRepository,
                playbackStatsRepository
            ),
            datastoreRepository,
            userPreferencesRepository
        ),
        context
    ) {
        this.ioDispatcher = ioDispatcher
        this.defaultDispatcher = defaultDispatcher
    }

    // --- Fine-grained decoupled StateFlows for high reactivity ---
    private val _sectionsState = MutableStateFlow<List<ExploreSectionUiModel>>(emptyList())
    val sectionsState: StateFlow<List<ExploreSectionUiModel>> = _sectionsState.asStateFlow()

    private val _moodChipsState = MutableStateFlow<List<ExploreChipUiModel>>(emptyList())
    val moodChipsState: StateFlow<List<ExploreChipUiModel>> = _moodChipsState.asStateFlow()

    private val _activeChipState = MutableStateFlow<ExploreChipUiModel?>(null)
    val activeChipState: StateFlow<ExploreChipUiModel?> = _activeChipState.asStateFlow()

    private val _isLoadingState = MutableStateFlow(true)
    val isLoadingState: StateFlow<Boolean> = _isLoadingState.asStateFlow()

    private val _isRefreshingState = MutableStateFlow(false)
    val isRefreshingState: StateFlow<Boolean> = _isRefreshingState.asStateFlow()

    private val _isSettledState = MutableStateFlow(false)
    val isSettledState: StateFlow<Boolean> = _isSettledState.asStateFlow()

    private val _errorState = MutableStateFlow<String?>(null)
    val errorState: StateFlow<String?> = _errorState.asStateFlow()

    // --- Material 3 Expressive UI State Machine ---
    private val _screenUiState = MutableStateFlow<ExploreScreenUiState>(ExploreScreenUiState.Loading)
    val uiState: StateFlow<ExploreScreenUiState> = _screenUiState.asStateFlow()

    // Backward-compatible monolithic state
    private val _uiState = MutableStateFlow(ExploreUiState())
    val exploreUiState: StateFlow<ExploreUiState> = _uiState.asStateFlow()
    val legacyUiState: StateFlow<ExploreUiState> = _uiState.asStateFlow()

    // --- Unified FeedData StateFlow ---
    private val _feedDataState = MutableStateFlow(FeedData())
    val feedData: StateFlow<FeedData> = _feedDataState.asStateFlow()

    // --- Absorbed Preferences Flows from FeedViewModel ---
    val blockedReleaseIds = userPreferencesRepository.blockedReleaseIdsFlow
    val pureYtMusicOnly = userPreferencesRepository.pureYtMusicOnlyFlow
    val filterKeywords = userPreferencesRepository.filterKeywordsFlow

    // --- Radio Launching State ---
    private val _launchingRadio = MutableStateFlow<String?>(null)
    val launchingRadio: StateFlow<String?> = _launchingRadio.asStateFlow()

    // --- FeedUiState for backward compatibility with FeedViewModel ---
    val feedUiState: StateFlow<FeedUiState> = combine(
        isLoadingState,
        isRefreshingState,
        _launchingRadio,
        errorState,
        feedData
    ) { loading, refreshing, launching, err, data ->
        FeedUiState(
            isLoading = loading,
            isRefreshing = refreshing,
            launchingRadio = launching,
            error = err,
            feedData = data
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, FeedUiState())

    fun blockRelease(id: String) {
        viewModelScope.launch {
            userPreferencesRepository.blockRelease(id, true)
            _feedDataState.update { current ->
                current.copy(
                    newReleases = current.newReleases.filter { it.id != id }
                )
            }
            _uiState.update { current ->
                current.copy(
                    preparedNewReleases = current.preparedNewReleases.filter { it.id != id },
                    newReleaseAlbums = current.newReleaseAlbums.filter { it.browseId != id }
                )
            }
            val content = _screenUiState.value as? ExploreScreenUiState.Content
            if (content != null) {
                _screenUiState.value = content.copy(
                    newReleases = content.newReleases.filter { it.id != id && it.browseId != id }
                )
            }
        }
    }

    fun playTrack(track: YouTubeMusicTrack, playerViewModel: PlayerViewModel, sourceLabel: String = "Feed") {
        val song = track.toSong()
        playerViewModel.showAndPlaySong(song, listOf(song), queueName = sourceLabel)
    }

    fun shuffleTracksQueue(tracks: List<YouTubeMusicTrack>, playerViewModel: PlayerViewModel, sourceLabel: String = "Feed") {
        if (tracks.isEmpty()) return
        val songs = tracks.map { it.toSong() }
        playerViewModel.playSongsShuffled(songs, queueName = "$sourceLabel Shuffle")
    }

    fun playTracksQueue(tracks: List<YouTubeMusicTrack>, startIndex: Int = 0, playerViewModel: PlayerViewModel, sourceLabel: String = "Feed") {
        if (tracks.isEmpty()) return
        val songs = tracks.map { it.toSong() }
        val startSong = songs.getOrElse(startIndex) { songs.first() }
        playerViewModel.playSongs(songs, startSong, queueName = sourceLabel)
    }

    fun playRecentQueue(tracks: List<RecentTrack>, startIndex: Int = 0, playerViewModel: PlayerViewModel) {
        if (tracks.isEmpty()) return
        val songs = tracks.map { it.toSong() }
        val startSong = songs.getOrElse(startIndex) { songs.first() }
        playerViewModel.playSongs(songs, startSong, queueName = "Jump Back In")
    }

    fun playGeneratedQueue(tracks: List<GeneratedTrack>, startIndex: Int = 0, playerViewModel: PlayerViewModel, sourceLabel: String = "Heavy Rotation") {
        if (tracks.isEmpty()) return
        val songs = tracks.map { it.toSong() }
        val startSong = songs.getOrElse(startIndex) { songs.first() }
        playerViewModel.playSongs(songs, startSong, queueName = sourceLabel)
    }

    private val MIX_SUFFIX_REGEX = Regex("""(?i)\s+(mix|radio|essentials|station)$""")
    private val GENERIC_MIX_NAMES = setOf(
        "my", "daily", "chill", "focus", "workout", "relax", "party", "sleep", "romance",
        "feel good", "commute", "energize", "discover", "super", "replay", "archive", "happy",
        "sad", "lofi", "lo-fi", "ambient", "indie", "pop", "rock", "hip hop", "hip-hop", "rap",
        "bollywood", "punjabi", "hits", "favorites", "favourites", "new", "fresh", "throwback"
    )

    private suspend fun resolveArtistChannel(artist: FeedArtist): Pair<String?, String> {
        val cleanName = artist.name.replace(Regex("""(?i)\s*-\s*topic$"""), "").trim()
        val normTarget = ArtistImageResolver.normalizeName(cleanName)
        val explicitId = artist.browseId?.takeIf { it.startsWith("UC") }
        if (explicitId != null) return explicitId to cleanName

        val cached = ArtistImageResolver.cached(artist.copy(name = cleanName)).browseId?.takeIf { it.startsWith("UC") }
        if (cached != null) return cached to cleanName

        val searchHits = runCatching { feedInnerTube.searchArtists(cleanName, limit = 5) }.getOrDefault(emptyList())
        val exactMatch = searchHits.firstOrNull { ArtistImageResolver.normalizeName(it.name) == normTarget }
            ?: searchHits.firstOrNull { ArtistImageResolver.normalizeName(it.name).contains(normTarget) && normTarget.length >= 4 }
        return (exactMatch?.browseId?.takeIf { it.startsWith("UC") }) to (exactMatch?.name ?: cleanName)
    }

    /**
     * "Mixes to explore" cards are artist radio stations: for artist-named mixes (e.g.
     * "Asees Kaur Mix") resolve the exact artist channel ID so duets never launch the wrong
     * artist; for generic mood/genre mixes (e.g. "Chill Mix") launch RDAMVM radio from the seed.
     */
    fun playMix(mix: FeedMix, playerViewModel: PlayerViewModel) {
        val videoId = mix.seed.videoId.removePrefix("youtube_")
        if (videoId.isBlank()) {
            playTrack(mix.seed, playerViewModel, mix.title)
            return
        }
        val titleArtist = mix.title.trim().replace(MIX_SUFFIX_REGEX, "").trim()
            .takeIf { candidate ->
                candidate.isNotBlank() &&
                    !candidate.matches(Regex("""(?i)^(my|daily|mix)\s*\d*$""")) &&
                    candidate.lowercase(java.util.Locale.ROOT) !in GENERIC_MIX_NAMES
            }
        if (titleArtist != null) {
            playArtistRadio(
                artist = FeedArtist(name = titleArtist, browseId = null, artworkUrl = mix.seed.artworkUrl),
                playerViewModel = playerViewModel,
                fallbackSeed = mix.seed,
            )
            return
        }
        val artist = mix.seed.artist.split(",", "&", " feat", " ft.").first().trim()
            .takeIf { it.isNotBlank() && !it.equals("Unknown artist", ignoreCase = true) }
        playerViewModel.playRadio(
            endpoint = unshoo.ianshulyadav.pixelmusic.innertube.models.WatchEndpoint(
                videoId = videoId,
                playlistId = "RDAMVM$videoId",
            ),
            title = artist?.let { "$it Radio" } ?: mix.title,
            artistName = artist,
            artistSongs = listOf(mix.seed.toSong()),
        )
    }

    fun playInfiniteRadio(playerViewModel: PlayerViewModel) {
        val feed = _feedDataState.value
        val candidate = (feed.quickPicks + feed.ytLikedSongs + feed.freshFinds).randomOrNull()
        if (candidate != null) {
            playTrack(candidate, playerViewModel, "Infinite Radio")
        }
    }

    /**
     * Starts real YouTube Music artist radio using the artist's exact channel ID (`UC...`) so
     * no wrong artist is selected and the queue is a true radio mix rather than a single song.
     */
    fun playArtistRadio(
        artist: FeedArtist,
        playerViewModel: PlayerViewModel,
        fallbackSeed: YouTubeMusicTrack? = null,
        explicitRadioEndpoint: unshoo.ianshulyadav.pixelmusic.innertube.models.WatchEndpoint? = null,
    ) {
        viewModelScope.launch {
            _launchingRadio.value = artist.name
            try {
                val (channelId, resolvedName) = withContext(ioDispatcher) { resolveArtistChannel(artist) }
                val artistPage = channelId?.let { id ->
                    withContext(ioDispatcher) { runCatching { YouTube.artist(id).getOrNull() }.getOrNull() }
                }
                val topSongs = artistPage?.sections.orEmpty()
                    .let { sections ->
                        sections.firstOrNull { it.isTrackList }?.items.orEmpty() +
                            sections.filterNot { it.isTrackList }.flatMap { it.items }
                    }
                    .filterIsInstance<SongItem>()
                    .filterNot { it.isMusicVideo }
                    .distinctBy { it.id }
                    .take(12)
                    .map { it.toNativeSong() }

                val radioEndpoint = explicitRadioEndpoint
                    ?: artistPage?.artist?.radioEndpoint
                    ?: topSongs.firstOrNull()?.let { song ->
                        val vid = song.youtubeId ?: song.id.removePrefix("youtube_")
                        unshoo.ianshulyadav.pixelmusic.innertube.models.WatchEndpoint(
                            videoId = vid,
                            playlistId = "RDAMVM$vid",
                        )
                    }

                if (radioEndpoint != null) {
                    playerViewModel.playRadio(
                        endpoint = radioEndpoint,
                        title = "$resolvedName Radio",
                        artistName = resolvedName,
                        artistSongs = topSongs,
                    )
                    return@launch
                }

                val normTarget = ArtistImageResolver.normalizeName(resolvedName)
                val searched = withContext(ioDispatcher) {
                    runCatching { feedInnerTube.searchSongs("$resolvedName songs", limit = 10) }.getOrDefault(emptyList())
                }
                val matching = searched.filter { track ->
                    com.unshoo.pixelmusic.data.feed.ArtistHelper.splitArtists(track.artist)
                        .any { ArtistImageResolver.normalizeName(it) == normTarget }
                }.ifEmpty { listOfNotNull(fallbackSeed) }
                val seed = matching.firstOrNull { it.videoId.isNotBlank() } ?: fallbackSeed?.takeIf { it.videoId.isNotBlank() }
                if (seed != null) {
                    val vid = seed.videoId.removePrefix("youtube_")
                    playerViewModel.playRadio(
                        endpoint = unshoo.ianshulyadav.pixelmusic.innertube.models.WatchEndpoint(
                            videoId = vid,
                            playlistId = "RDAMVM$vid",
                        ),
                        title = "$resolvedName Radio",
                        artistName = resolvedName,
                        artistSongs = matching.map { it.toSong() },
                    )
                } else {
                    playerViewModel.startArtistMixRadio(resolvedName, emptyList(), null)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.w(e, "Failed to launch artist radio for %s", artist.name)
                playerViewModel.startArtistMixRadio(artist.name, emptyList(), null)
            } finally {
                _launchingRadio.value = null
            }
        }
    }

    /**
     * Fetches the exact artist's songs using their channel ID (`UC...`) and launches a shuffled
     * artist playback queue (with a few related tracks mixed in).
     */
    fun playArtistShuffle(
        artist: FeedArtist,
        playerViewModel: PlayerViewModel,
        isOnline: Boolean = true,
    ) {
        viewModelScope.launch {
            _launchingRadio.value = artist.name
            try {
                val (channelId, resolvedName) = withContext(ioDispatcher) {
                    if (isOnline) resolveArtistChannel(artist) else (artist.browseId to artist.name)
                }
                val artistPage = if (isOnline && channelId != null) {
                    withContext(ioDispatcher) { runCatching { YouTube.artist(channelId).getOrNull() }.getOrNull() }
                } else null
                val trackSection = artistPage?.sections.orEmpty().firstOrNull { it.isTrackList }
                val pageSongs = (trackSection?.items.orEmpty() +
                    artistPage?.sections.orEmpty().filterNot { it === trackSection }.flatMap { it.items })
                    .filterIsInstance<SongItem>()
                    .filterNot { it.isMusicVideo }
                    .distinctBy { it.id }
                    .map { it.toNativeSong() }

                val songs = if (pageSongs.size >= 5 || !isOnline) {
                    pageSongs
                } else {
                    val normTarget = ArtistImageResolver.normalizeName(resolvedName)
                    val searched = withContext(ioDispatcher) {
                        runCatching { feedInnerTube.searchSongs(resolvedName, limit = 20) }.getOrDefault(emptyList())
                    }.filter { track ->
                        com.unshoo.pixelmusic.data.feed.ArtistHelper.splitArtists(track.artist)
                            .any { ArtistImageResolver.normalizeName(it) == normTarget }
                    }.map { it.toSong() }
                    (pageSongs + searched).distinctBy { it.youtubeId ?: it.id }
                }

                playerViewModel.playArtistSongsShuffledWithRelated(
                    artistName = resolvedName,
                    initialArtistSongs = songs,
                    songsMoreEndpoint = trackSection?.moreEndpoint,
                    isOnline = isOnline,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.w(e, "Failed to shuffle artist %s", artist.name)
                playerViewModel.playArtistSongsShuffledWithRelated(artist.name, emptyList(), isOnline = isOnline)
            } finally {
                _launchingRadio.value = null
            }
        }
    }

    fun refresh(force: Boolean = true): Job? = refreshOnEntry(force = force)
    fun retry(): Job? = refresh(force = true)
    fun selectCategory(categoryTitle: String) = setSelectedFilter(categoryTitle)

    private var stage2Job: Job? = null
    private var refreshCoordinatorJob: Job? = null
    private var moodJob: Job? = null
    @Volatile
    private var currentRefreshGeneration: Long = 0L
    @Volatile
    private var currentMoodGeneration: Long = 0L

    @Volatile
    private var hasFetchedFromNetwork = false
    @Volatile
    private var lastFetchTimestamp: Long = 0L
    @Volatile
    private var isLocalModeCached: Boolean = false
    private var initialHomeContinuation: String? = null

    companion object {
        internal const val EXPLORE_CACHE_FILE = "explore_cache_v4.json"
        private const val FRESH_IN_MEMORY_TTL_MS = 5 * 60 * 1000L      // 5 min: In-memory fresh window to prevent network requests on frequent visits
        private const val CACHE_TIER_FRESH_MS = 30 * 60 * 1000L        // 0–30 min: Fresh
        private const val CACHE_TIER_STALE_MS = 4 * 60 * 60 * 1000L    // 30 min–4 hours: Stale
        private const val CACHE_TIER_EXPIRED_MS = 24 * 60 * 60 * 1000L  // 4–24 hours: Old; > 24 hours: Expired
    }

    private val gson by lazy {
        com.google.gson.GsonBuilder()
            .registerTypeAdapter(YTItem::class.java, YTItemTypeAdapter())
            .create()
    }

    private val cacheFile by lazy {
        // Older caches may contain mismatched account data or obfuscated Gson field names.
        runCatching { java.io.File(context.cacheDir, "explore_cache.json").delete() }
        runCatching { java.io.File(context.cacheDir, "explore_cache_v2.json").delete() }
        runCatching { java.io.File(context.cacheDir, "explore_cache_v3.json").delete() }
        java.io.File(context.cacheDir, EXPLORE_CACHE_FILE)
    }

    init {
        // Observers only in init per Explore Refresh Contract.
        // Online data is fetched fresh upon Explore entry/re-entry through refreshOnEntry().
        viewModelScope.launch {
            userPreferencesRepository.localModeEnabledFlow.collect { isLocal ->
                isLocalModeCached = isLocal
            }
        }
        refreshOnEntry(force = false)
        viewModelScope.launch {
            playlistPreferencesRepository.userPlaylistsFlow.collect { playlists ->
                val mixes = playlists.filter {
                    (it.source == "LASTFM_MIX" || it.source == "AI" || it.isAiGenerated) &&
                            it.songIds.isNotEmpty() &&
                            !it.name.contains("deleted", ignoreCase = true)
                }.sortedByDescending { it.lastModified }
                val libPlaylists = playlists.filter { !it.isQueueGenerated && it.id != "_downloaded_" && it.source != "LASTFM_MIX" && it.source != "AI" && !it.isAiGenerated }
                    .sortedByDescending { it.lastModified }
                _uiState.update { it.copy(recentMixes = mixes, libraryPlaylists = libPlaylists) }
            }
        }
        viewModelScope.launch {
            userPreferencesRepository.advancedExplorePageFlow
                .distinctUntilChanged()
                .collectIndexed { index, enabled ->
                    _uiState.update { it.copy(isAdvancedExploreEnabled = enabled) }
                    if (index > 0) {
                        loadData(forceRefresh = true)
                    }
                }
        }
        viewModelScope.launch {
            YouTube.personalizedExploreEnabled = runCatching {
                userPreferencesRepository.youtubePersonalizedExploreFlow.first()
            }.getOrDefault(true)

            userPreferencesRepository.youtubePersonalizedExploreFlow
                .distinctUntilChanged()
                .drop(1)
                .collect { enabled ->
                    YouTube.personalizedExploreEnabled = enabled
                    if (cacheFile.exists()) {
                        cacheFile.delete()
                    }
                    loadData(forceRefresh = true)
                }
        }
        // Content rules changed (Pure YT Music, filtered words, cover/lo-fi, blocked releases):
        // rebuild Explore so hidden items disappear everywhere without waiting for the next refresh.
        viewModelScope.launch {
            combine(
                userPreferencesRepository.pureYtMusicOnlyFlow,
                userPreferencesRepository.filterCoverAndLofiFlow,
                userPreferencesRepository.filterKeywordsFlow,
            ) { pure, cover, words -> Triple(pure, cover, words) }
                .distinctUntilChanged()
                .drop(1)
                .collect {
                    runCatching { cacheFile.delete() }
                    loadData(forceRefresh = true)
                }
        }
        viewModelScope.launch {
            userPreferencesRepository.youtubePersonalizedQueueFlow
                .distinctUntilChanged()
                .collect { enabled ->
                    YouTube.personalizedQueueEnabled = enabled
                }
        }
        viewModelScope.launch(ioDispatcher) {
            try {
                val downloadedSongs: List<Song> = runCatching {
                    com.unshoo.pixelmusic.data.database.youtube.AppDatabase.getInstance(context)
                        .songRepository().getDownloadedSongs().map { it.toNativeSong() }
                }.getOrDefault(emptyList())

                musicDao.getHomeMixPreviewSongs(
                    limit = 30,
                    allowedParentDirs = emptyList(),
                    applyDirectoryFilter = false
                ).collect { localEntities ->
                    val pureYtMusic = runCatching { userPreferencesRepository.pureYtMusicOnlyFlow.first() }.getOrDefault(false)
                    val localSongsList = localEntities.map { it.toSong() }
                    val rawRecent = (downloadedSongs + localSongsList)
                        .distinctBy { it.id }
                        .sortedByDescending { it.dateAdded }
                    val combinedRecent = (if (pureYtMusic) rawRecent.filterNot(com.unshoo.pixelmusic.utils.ContentFilterUtils::isVideoSong) else rawRecent)
                        .take(20)

                    val localMap = combinedRecent.associateBy { it.id }

                    _uiState.update { current ->
                        current.copy(
                            localRecentlyAddedSongs = combinedRecent,
                            localSongs = current.localSongs + localMap
                        )
                    }
                }
            } catch (e: Exception) {
                Timber.e(e, "Failed to observe recently added songs")
            }
        }
        viewModelScope.launch(ioDispatcher) {
            try {
                val history = playbackStatsRepository.loadPlaybackHistory(limit = 60)
                if (history.isNotEmpty()) {
                    val rotatoryFrequency = history.groupingBy { it.songId }.eachCount()
                    val highlyRotatoryEntries = history
                        .distinctBy { it.songId }
                        .sortedByDescending { rotatoryFrequency[it.songId] ?: 1 }
                        .take(15)

                    val rotatoryTracks = highlyRotatoryEntries.map { entry ->
                        RecentTrack(
                            name = entry.title ?: "Unknown",
                            artist = RecentTrackArtistRef(name = entry.artist ?: "Unknown artist"),
                            album = RecentTrackArtistRef(name = ""),
                            image = entry.thumbnail?.let { listOf(ImageDto(it, "extralarge")) }.orEmpty(),
                            url = entry.songId
                        )
                    }

                    val artistFrequency = history
                        .mapNotNull { it.artist?.takeIf(String::isNotBlank) }
                        .map { it.replace(Regex("""(?i)\s*-\s*topic$"""), "").trim() }
                        .filter {
                            val lower = it.lowercase(java.util.Locale.ROOT)
                            lower !in setOf("unknown", "unknown artist", "<unknown>", "various artists", "various")
                        }
                        .groupingBy { it.lowercase(java.util.Locale.ROOT) }
                        .eachCount()
                        .entries
                        .sortedByDescending { it.value }
                        .take(10)

                    val topLocalArtists = artistFrequency.map { entry ->
                        val matchingEntry = history.firstOrNull {
                            it.artist?.replace(Regex("""(?i)\s*-\s*topic$"""), "")?.trim()?.equals(entry.key, ignoreCase = true) == true
                        }
                        val displayName = matchingEntry?.artist?.replace(Regex("""(?i)\s*-\s*topic$"""), "")?.trim()
                            ?: entry.key.replaceFirstChar { if (it.isLowerCase()) it.titlecase(java.util.Locale.ROOT) else it.toString() }
                        FeedArtist(
                            name = displayName,
                            browseId = null,
                            artworkUrl = null // a played song's cover is not the artist's photo
                        )
                    }.let { list ->
                        ArtistImageResolver.resolveAll(list) { q, limit -> feedInnerTube.searchArtists(q, limit) }
                    }

                    _uiState.update { current ->
                        current.copy(
                            localHighlyRotatoryTracks = rotatoryTracks,
                            localTopArtists = topLocalArtists
                        )
                    }
                }
            } catch (e: Exception) {
                Timber.e(e, "Failed to load local rotatory history and top artists")
            }
        }
    }

    private suspend fun restoreFromCache(forceSilent: Boolean? = null): Boolean {
        return try {
            if (cacheFile.exists()) {
                if (userPreferencesRepository.localModeEnabledFlow.first() || !connectivityStateHolder.isOnline.value) {
                    loadOfflineExploreData()
                    _isSettledState.value = true
                    _uiState.update { it.copy(isSettled = true) }
                    return true
                }
                val fileAge = System.currentTimeMillis() - cacheFile.lastModified()
                if (fileAge >= CACHE_TIER_EXPIRED_MS) {
                    // > 24 hours: Cache is expired. Invalidate completely.
                    try { cacheFile.delete() } catch (_: Exception) {}
                    _sectionsState.value = emptyList()
                    _moodChipsState.value = emptyList()
                    _isLoadingState.value = true
                    _isRefreshingState.value = false
                    _isSettledState.value = false
                    _uiState.update {
                        it.copy(
                            isLoading = true,
                            isRefreshing = false,
                            isSettled = false,
                            homePageSections = emptyList(),
                            moodChips = emptyList()
                        )
                    }
                    return false
                }
                // BUGFIX (jank): the up-to-500KB cache read + Gson parse ran on the main thread
                // (viewModelScope) on every Explore entry, dropping frames during the enter transition.
                val parsedCache = withContext(ioDispatcher) {
                    gson.fromJson(cacheFile.readText(), ExploreCacheModel::class.java)
                }
                // Never flash content fetched for a different account state (e.g. signed-out home
                // that is then replaced by the personalised one): fetch fresh instead.
                val currentAuthKey = syncYouTubeAuth()
                if (parsedCache != null && parsedCache.authKey != currentAuthKey) {
                    Timber.d("Explore cache belongs to %s, current is %s; skipping restore", parsedCache.authKey, currentAuthKey)
                    return false
                }
                val activeFilter = loadContentFilter()
                val cache = parsedCache?.let { c ->
                    c.copy(
                        newReleaseAlbums = c.newReleaseAlbums.filter(activeFilter::allowsAlbum),
                        albumsForYou = c.albumsForYou.filter(activeFilter::allowsAlbum),
                    )
                }
                // Only restore when the cache also holds the compiled feed that was on screen. Rebuilding
                // the feed from raw shelves showed unrelated artists/picks until a forced refresh.
                if (cache != null && cache.sections.isNotEmpty() && cache.feedData != null) {
                    val age = System.currentTimeMillis() - cache.timestamp
                    if (age >= CACHE_TIER_EXPIRED_MS) {
                        // > 24 hours: Cache is expired. Invalidate completely.
                        try { cacheFile.delete() } catch (_: Exception) {}
                        _sectionsState.value = emptyList()
                        _moodChipsState.value = emptyList()
                        _isLoadingState.value = true
                        _isRefreshingState.value = false
                        _isSettledState.value = false
                        _uiState.update {
                            it.copy(
                                isLoading = true,
                                isRefreshing = false,
                                isSettled = false,
                                homePageSections = emptyList(),
                                moodChips = emptyList()
                            )
                        }
                        return false
                    }

                    val cachedShelves = classifyHomeShelves(cache.sections)
                    val uiSections = cachedShelves.sections.map { it.toUiModel() }
                    val filteredCachedChips = cache.moodChips.filterNot { ContentFilterUtils.isBlockedExploreCategory(it.title) }
                    val uiChips = (listOf(ExploreChipUiModel(id = "All", title = "All", isSelected = true)) +
                            filteredCachedChips.map { ExploreChipUiModel(it.title, it.endpoint?.browseId, it.endpoint?.params) })
                        .distinctBy { it.title }
                    _sectionsState.value = uiSections
                    _moodChipsState.value = uiChips
                    lastFetchTimestamp = cache.timestamp
                    hasFetchedFromNetwork = true

                    val cachedNewReleases = cache.newReleaseAlbums.map { album ->
                        YouTubePlaylistSummary(
                            id = album.browseId,
                            title = album.title,
                            author = album.artists?.firstOrNull()?.name ?: "Album",
                            artworkUrl = album.thumbnail
                        )
                    }
                    val cachedAlbums = cache.albumsForYou.map { album ->
                        FeedAlbum(
                            title = album.title,
                            artist = album.artists?.firstOrNull()?.name ?: "Album",
                            artworkUrl = album.thumbnail,
                            browseId = album.browseId.takeIf { it.isNotBlank() } ?: album.playlistId
                        )
                    }.distinctBy { it.browseId ?: it.title }
                    // Personalised artists from the cached compiled feed, never every artist found on
                    // every shelf (that produced an unrelated "Artists for you" list on cached opens).
                    val cachedArtists = cache.feedData?.topArtists.orEmpty()
                    // Same structural classification as the network path so a cache restore and the
                    // following refresh never disagree on which shelf is which.
                    val cachedHomeByYtId = cachedShelves.quickPickSongs.associateBy {
                        it.youtubeId ?: it.id.removePrefix("youtube_")
                    }
                    val cachedFeedQuickPicks = cache.feedData.quickPicks
                        .filter { it.videoId.isNotBlank() }
                        .map { track -> cachedHomeByYtId[track.videoId] ?: track.toSong() }
                    val cachedYtQuickPicks = if (cachedFeedQuickPicks.isNotEmpty()) {
                        (cachedFeedQuickPicks + cachedShelves.quickPickSongs)
                            .distinctBy { it.youtubeId ?: it.id.removePrefix("youtube_") }
                            .take(20)
                    } else {
                        cachedShelves.quickPickSongs
                    }
                    val cachedOtherSections = cachedShelves.otherSections(
                        hasAlbums = cachedAlbums.isNotEmpty()
                    )
                    val cachedDiscoverSongs = cachedShelves.discoverSongs

                    val (cachedChartTracks, cachedChartSummaries) = parseChartData(cache.charts)

                    val isRefreshing = when {
                        forceSilent != null -> !forceSilent
                        age < CACHE_TIER_STALE_MS -> false
                        else -> true
                    }

                    _isLoadingState.value = false
                    _isRefreshingState.value = isRefreshing
                    _isSettledState.value = true
                    initialHomeContinuation = cache.continuation

                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isRefreshing = isRefreshing,
                            isSettled = true,
                            isContinuationLoading = false,
                            homePageSections = cachedShelves.sections,
                            homePageContinuation = cache.continuation,
                            moodChips = cache.moodChips,
                            newReleaseAlbums = cache.newReleaseAlbums,
                            albumsForYou = cache.albumsForYou,
                            preparedArtistsForYou = cachedArtists,
                            preparedNewReleases = cachedNewReleases,
                            preparedAlbumsForYou = cachedAlbums,
                            preparedOtherHomeSections = cachedOtherSections,
                            preparedYtHomeQuickPicks = cachedYtQuickPicks,
                            preparedSpeedDialItems = cachedShelves.speedDialItems,
                            preparedDiscoverSongs = cachedDiscoverSongs,
                            preparedChartTracks = cachedChartTracks,
                            preparedChartPlaylistsAndAlbums = cachedChartSummaries
                        )
                    }

                    _screenUiState.value = ExploreScreenUiState.Content(
                        isRefreshing = isRefreshing,
                        isContinuationLoading = false,
                        selectedCategory = "All",
                        categories = uiChips,
                        heroItems = emptyList(),
                        quickPicks = cachedYtQuickPicks.map { it.toSongUiModel() },
                        newReleases = cache.newReleaseAlbums.map { it.toAlbumUiModel() },
                        albumsForYou = cache.albumsForYou.map { it.toAlbumUiModel() },
                        charts = if (cachedChartTracks.isNotEmpty()) ExploreChartsUiModel(tracks = cachedChartTracks.map { it.toSongUiModel() }) else null,
                        artistsForYou = cachedArtists.map { it.toArtistUiModel() },
                        dynamicShelves = uiSections,
                        hasMoreContent = cache.continuation != null,
                        legacyState = _uiState.value
                    )
                    val cachedFeedPicks = cachedYtQuickPicks.map {
                        YouTubeMusicTrack(
                            videoId = it.youtubeId ?: if (it.id.startsWith("youtube_")) it.id.removePrefix("youtube_") else it.id,
                            title = it.title,
                            artist = it.artist,
                            album = it.album,
                            artworkUrl = it.albumArtUriString
                        )
                    }
                    @Suppress("UNUSED_VARIABLE") val unusedRebuiltPicks = cachedFeedPicks
                    _feedDataState.value = cache.feedData
                    true
                } else {
                    _isLoadingState.value = true
                    _isRefreshingState.value = false
                    _isSettledState.value = false
                    _uiState.update { it.copy(isLoading = true, isRefreshing = false, isSettled = false) }
                    false
                }
            } else {
                _isLoadingState.value = true
                _isRefreshingState.value = false
                _isSettledState.value = false
                _uiState.update { it.copy(isLoading = true, isRefreshing = false, isSettled = false) }
                false
            }
        } catch (e: Exception) {
            Timber.e(e, "Failed to restore explore data from cache")
            try { cacheFile.delete() } catch (_: Exception) {}
            _isLoadingState.value = true
            _isRefreshingState.value = false
            _isSettledState.value = false
            _uiState.update { it.copy(isLoading = true, isRefreshing = false, isSettled = false) }
            false
        }
    }

    /** Result of classifying one `FEmusic_home` response; shared by the network and cache paths. */
    private class HomeShelves(
        val sections: List<HomePage.Section>,
        val kindByTitle: Map<String, HomeShelfClassifier.Kind>,
        val quickPickSongs: List<Song>,
        val speedDialItems: List<YTItem>,
        val discoverSongs: List<Song>,
    ) {
        fun otherSections(hasAlbums: Boolean): List<HomePage.Section> =
            sections.filter { section ->
                when (kindByTitle[section.title]) {
                    HomeShelfClassifier.Kind.QUICK_PICKS,
                    HomeShelfClassifier.Kind.SPEED_DIAL,
                    HomeShelfClassifier.Kind.MUSIC_VIDEOS -> false
                    HomeShelfClassifier.Kind.ALBUMS -> !hasAlbums
                    else -> true
                }
            }
    }

    /** User content rules applied to every Explore shelf (same rules FeedRepository applies). */
    private data class ExploreContentFilter(
        val pureYtMusicOnly: Boolean = false,
        val filterCoverAndLofi: Boolean = false,
        val keywords: List<String> = emptyList(),
        val blockedReleaseIds: Set<String> = emptySet(),
    ) {
        fun rejects(title: String?, artist: String?, album: String?): Boolean =
            ContentFilterUtils.matchesFilterKeywords(title, artist, album, keywords) ||
                (filterCoverAndLofi && ContentFilterUtils.isCoverOrLofi(title, artist, album, keywords))

        fun allows(item: YTItem): Boolean = when (item) {
            is SongItem -> !(pureYtMusicOnly && (item.isMusicVideo || ContentFilterUtils.isVideoTitle(item.title))) &&
                !ContentFilterUtils.isLivePerformance(item.title) &&
                !rejects(item.title, item.artists.joinToString(", ") { it.name }, item.album?.name)
            is AlbumItem -> item.browseId !in blockedReleaseIds &&
                !ContentFilterUtils.isLivePerformance(item.title) &&
                !rejects(item.title, item.artists?.joinToString(", ") { it.name }, null)
            is PlaylistItem -> !ContentFilterUtils.isBlockedExploreSection(item.title) &&
                !ContentFilterUtils.isLivePerformance(item.title) &&
                !rejects(item.title, item.author?.name, null)
            else -> true
        }

        fun allowsAlbum(album: AlbumItem): Boolean = allows(album)
    }

    @Volatile private var contentFilter = ExploreContentFilter()

    private suspend fun loadContentFilter(): ExploreContentFilter = ExploreContentFilter(
        pureYtMusicOnly = runCatching { userPreferencesRepository.pureYtMusicOnlyFlow.first() }.getOrDefault(false),
        filterCoverAndLofi = runCatching { userPreferencesRepository.filterCoverAndLofiFlow.first() }.getOrDefault(true),
        keywords = runCatching { userPreferencesRepository.filterKeywordsFlow.first() }
            .getOrDefault(ContentFilterUtils.DEFAULT_FILTER_KEYWORDS.toList()),
        blockedReleaseIds = runCatching { userPreferencesRepository.blockedReleaseIdsFlow.first() }.getOrDefault(emptySet()),
    ).also { contentFilter = it }

    /**
     * Makes sure the signed-in cookie is on the InnerTube client BEFORE the first home request.
     * PixelMusicApplication copies it asynchronously, so on a cold start Explore used to fetch the
     * anonymous home first and then swap in the personalised one a moment later.
     * Returns the account key used to tag/validate the disk cache.
     */
    private suspend fun syncYouTubeAuth(): String {
        val raw = runCatching { datastoreRepository.cookies.first().toRawCookie() }.getOrDefault("")
        val hasAuth = raw.contains("SAPISID=") || raw.contains("__Secure-3PAPISID=") || raw.contains("__Secure-1PAPISID=")
        val dataSyncId = runCatching { datastoreRepository.dataSyncId.first() }.getOrNull()
        if (!dataSyncId.isNullOrBlank() && YouTube.dataSyncId != dataSyncId) {
            YouTube.dataSyncId = dataSyncId
        }
        if (hasAuth) {
            if (YouTube.cookie != raw) {
                YouTube.cookie = raw
                YouTube.invalidateHomeCache()
            }
            YouTube.useLoginForBrowse = true
        }
        if (!hasAuth) return "anon"
        val account = runCatching { datastoreRepository.ytUsername.first() }.getOrDefault("")
        return "auth:" + account.ifBlank { "account" }
    }

    private fun classifyHomeShelves(input: List<HomePage.Section>): HomeShelves {
        val filter = contentFilter
        val filteredInput = input.filterNot { ContentFilterUtils.isBlockedExploreSection(it.title) }
        val classified = HomeShelfClassifier.classifyAll(
            filteredInput.map { it.copy(items = it.items.filter(filter::allows)) }.filter { it.items.isNotEmpty() }
        )
        val kinds = LinkedHashMap<String, HomeShelfClassifier.Kind>()
        val sections = ArrayList<HomePage.Section>(classified.size)
        for ((section, kind) in classified) {
            if (kind == HomeShelfClassifier.Kind.TRENDING) continue
            // Pure YT Music mode hides videos everywhere, including the dedicated video shelves.
            if (kind == HomeShelfClassifier.Kind.MUSIC_VIDEOS && filter.pureYtMusicOnly) continue
            if (kinds.containsKey(section.title)) continue
            if (ContentFilterUtils.isBlockedExploreSection(section.title)) continue
            val cleaned = if (kind == HomeShelfClassifier.Kind.MUSIC_VIDEOS) {
                section
            } else {
                section.copy(items = section.items.filterVideo(true))
            }
            if (cleaned.items.isEmpty()) continue
            kinds[section.title] = kind
            sections.add(cleaned)
        }

        val quickShelf = sections.firstOrNull { kinds[it.title] == HomeShelfClassifier.Kind.QUICK_PICKS }
        // BUGFIX: without a recognised Quick picks shelf (every non-English locale before the
        // classifier) this fell back to every song on the whole page, mixing "Listen again",
        // new-release singles and mood shelves into Quick picks. Fall back to the songs of the
        // first audio song shelf only.
        val quickSource = quickShelf ?: sections.firstOrNull { section ->
            val kind = kinds[section.title]
            kind != HomeShelfClassifier.Kind.MUSIC_VIDEOS && kind != HomeShelfClassifier.Kind.NEW_RELEASES &&
                section.items.count { it is SongItem } * 2 >= section.items.size
        }
        val quickPicks = quickSource?.items.orEmpty()
            .filterIsInstance<SongItem>()
            .filterNot { it.isMusicVideo }
            .distinctBy { it.id }
            .map { it.toNativeSong() }
            .take(20)

        val speedDialItems = sections
            .firstOrNull { kinds[it.title] == HomeShelfClassifier.Kind.SPEED_DIAL }
            ?.items
            .orEmpty()

        val discover = sections
            .filter { kinds[it.title] == HomeShelfClassifier.Kind.DAILY_DISCOVER }
            .flatMap { section -> section.items.filterIsInstance<SongItem>().map { it.toNativeSong() } }
            .distinctBy { it.id }

        return HomeShelves(sections, kinds, quickPicks, speedDialItems, discover)
    }

    private data class PreparedExploreData(
        val rawSections: List<HomePage.Section>,
        val resolvedNewReleases: List<AlbumItem>,
        val personalizedAlbums: List<AlbumItem>,
        val uiSections: List<ExploreSectionUiModel>,
        val rawChips: List<HomePage.Chip>,
        val uiChips: List<ExploreChipUiModel>,
        val currentContinuation: String?,
        val artistsForYou: List<FeedArtist>,
        val newReleasesSummaries: List<YouTubePlaylistSummary>,
        val preparedAlbums: List<FeedAlbum>,
        val spotlight: FeedSpotlight?,
        val otherSections: List<HomePage.Section>,
        val ytHomeQuickPicks: List<Song>,
        val speedDialItems: List<YTItem>,
        val discoverSongs: List<Song>,
        val heroItems: List<ExploreHeroItemUiModel> = emptyList(),
        val uiQuickPicks: List<ExploreSongItemUiModel> = emptyList(),
        val uiNewReleases: List<ExploreAlbumItemUiModel> = emptyList(),
        val uiAlbumsForYou: List<ExploreAlbumItemUiModel> = emptyList(),
        val uiCharts: ExploreChartsUiModel? = null,
        val uiArtistsForYou: List<ExploreArtistItemUiModel> = emptyList(),
        val compiledFeedData: FeedData = FeedData()
    )

    private fun persistToCacheAtomic(
        sections: List<HomePage.Section>,
        moodChips: List<HomePage.Chip> = emptyList(),
        newReleases: List<AlbumItem> = emptyList(),
        albums: List<AlbumItem> = emptyList(),
        continuation: String? = null,
        authKey: String? = null
    ) {
        viewModelScope.launch(ioDispatcher) {
            try {
                val cache = ExploreCacheModel(
                    sections = sections,
                    moodChips = moodChips,
                    newReleaseAlbums = newReleases.take(20),
                    albumsForYou = albums.take(20),
                    albums = albums.take(20),
                    charts = null,
                    continuation = continuation,
                    timestamp = System.currentTimeMillis(),
                    authKey = authKey,
                    feedData = _feedDataState.value.takeIf { it.lastUpdatedMillis > 0L || it.quickPicks.isNotEmpty() || it.topArtists.isNotEmpty() }
                )
                val json = gson.toJson(cache)
                if (json.length < 500 * 1024) {
                    val tempFile = java.io.File(cacheFile.parentFile, "${cacheFile.name}.tmp")
                    tempFile.writeText(json)
                    if (tempFile.exists()) {
                        tempFile.renameTo(cacheFile)
                    }
                }
            } catch (e: Exception) {
                Timber.e(e, "Failed to persist explore data to cache")
            }
        }
    }

    /**
     * Synchronously puts the UI into loading state when leaving or entering Explore
     * ONLY if there is no content already present.
     */
    fun prepareForOnlineEntry() {
        val hasContent = _uiState.value.homePageSections.isNotEmpty()
        if (!hasContent && !isLocalModeCached && connectivityStateHolder.isOnline.value) {
            _isLoadingState.value = true
            _isSettledState.value = false
            _uiState.update { it.copy(isLoading = true, isSettled = false) }
        }
    }

    /**
     * Entry, re-entry and manual refresh coordinator.
     * Guarantees atomic replacement, cancellation of stale jobs, and rejection of out-of-order commits.
     * Throttles network requests when data is already fresh, preventing redundant calls on frequent visits.
     */
    fun refreshOnEntry(force: Boolean = false): Job? {
        val now = System.currentTimeMillis()
        val hasContent = _uiState.value.homePageSections.isNotEmpty()
        val isFresh = hasFetchedFromNetwork && (now - lastFetchTimestamp < FRESH_IN_MEMORY_TTL_MS)

        // Frequent visit protection: If data is already fresh in memory, do not trigger network or show loader
        if (!force && hasContent && isFresh) {
            return null
        }

        val activeJob = refreshCoordinatorJob
        if (!force && activeJob != null && activeJob.isActive) {
            return activeJob
        }

        // Only show blocking loading state if there is NO content to display.
        // If content already exists, perform a smooth background refresh without blanking the screen.
        if (!isLocalModeCached && connectivityStateHolder.isOnline.value) {
            if (!hasContent) {
                _isLoadingState.value = true
                _isSettledState.value = false
                _uiState.update { it.copy(isLoading = true, isSettled = false) }
            } else {
                _isRefreshingState.value = true
                _uiState.update { it.copy(isRefreshing = true) }
            }
        }

        val generation = ++currentRefreshGeneration
        activeJob?.cancel()

        val job = viewModelScope.launch {
            val isLocalMode = isLocalModeCached || runCatching { userPreferencesRepository.localModeEnabledFlow.first() }.getOrDefault(false)
            if (isLocalMode || !connectivityStateHolder.isOnline.value) {
                loadOfflineExploreData()
                _isSettledState.value = true
                _uiState.update { it.copy(isSettled = true, isLoading = false, isRefreshing = false, error = null) }
                return@launch
            }

            // Only a fresh disk cache may be shown, and then as the final content (no later swap).
            // BUGFIX: older caches used to be rendered first and replaced by the network result a
            // few seconds later, so Explore opened on outdated/irrelevant shelves. Anything older
            // than the fresh tier now goes straight to the loader -> fetch -> atomic commit path.
            if (!force && !hasContent && cacheFile.exists()) {
                val fileAge = now - cacheFile.lastModified()
                if (fileAge < CACHE_TIER_FRESH_MS) {
                    val restored = restoreFromCache(forceSilent = true)
                    if (restored) {
                        return@launch
                    }
                } else if (fileAge >= CACHE_TIER_EXPIRED_MS) {
                    try { cacheFile.delete() } catch (_: Exception) {}
                }
                // A rejected/stale restore may have flipped state flags; make sure the loader shows.
                _isLoadingState.value = true
                _isSettledState.value = false
                _uiState.update { it.copy(isLoading = true, isRefreshing = false, isSettled = false) }
            }

            if (force) {
                YouTube.invalidateHomeCache()
            }
            executeOnlineRefresh(generation, isSilent = false, forceRefresh = force)
        }
        refreshCoordinatorJob = job
        return job
    }

    /**
     * BUGFIX: a failed background refresh (stale-cache silent refresh, pull-to-refresh, flaky
     * network) replaced the visible Content with the full-screen Error state, so users lost the
     * shelves they were looking at. When content is on screen keep it, stop the refresh indicator
     * and only expose the error message. Returns true when content was kept.
     */
    private fun keepContentOnRefreshFailure(message: String): Boolean {
        val content = _screenUiState.value as? ExploreScreenUiState.Content ?: return false
        _errorState.value = message
        _isLoadingState.value = false
        _isRefreshingState.value = false
        _isSettledState.value = true
        _uiState.update { it.copy(isLoading = false, isRefreshing = false, isSettled = true, error = message) }
        _screenUiState.value = content.copy(isRefreshing = false, legacyState = _uiState.value)
        return true
    }

    fun loadData(forceRefresh: Boolean = false) {
        refreshOnEntry(force = forceRefresh)
    }

    private data class OnlinePayload(
        val initialHome: HomePage?,
        val ytNewReleases: List<AlbumItem>,
        val authAccountAlbums: List<AlbumItem>,
        val feedDataResult: FeedData?
    )

    private suspend fun executeOnlineRefresh(
        generation: Long,
        isSilent: Boolean = false,
        forceRefresh: Boolean = !isSilent
    ) {
        val currentContent = _screenUiState.value as? ExploreScreenUiState.Content
        val hasContent = currentContent != null || _uiState.value.homePageSections.isNotEmpty()
        if (!hasContent) {
            _isLoadingState.value = true
            _isRefreshingState.value = false
            _isSettledState.value = false
            _screenUiState.value = ExploreScreenUiState.Loading
        } else if (!isSilent) {
            _isRefreshingState.value = true
        }
        _errorState.value = null
        _uiState.update {
            it.copy(
                isLoading = !hasContent,
                isRefreshing = hasContent && !isSilent,
                isContinuationLoading = false,
                isSettled = hasContent,
                error = null
            )
        }
        if (currentContent != null) {
            _screenUiState.value = currentContent.copy(
                isRefreshing = hasContent && !isSilent,
                isContinuationLoading = false,
                legacyState = _uiState.value
            )
        }

        stage2Job?.cancel()

        try {
            // BUGFIX (race): init launched refreshOnEntry() before the coroutine that copies the
            // "personalized explore" preference into YouTube.personalizedExploreEnabled, so the first
            // home request of a session could ignore the user's choice. Apply it before any request.
            YouTube.personalizedExploreEnabled = runCatching {
                userPreferencesRepository.youtubePersonalizedExploreFlow.first()
            }.getOrDefault(YouTube.personalizedExploreEnabled)
            val isAdvancedExploreEnabled = userPreferencesRepository.advancedExplorePageFlow.first()
            _uiState.update { it.copy(isAdvancedExploreEnabled = isAdvancedExploreEnabled) }

            val authKey = syncYouTubeAuth()
            val isYtConnected = authKey != "anon"
            val filter = loadContentFilter()

            // Stage 1: Fetch source payloads on IO dispatcher
            val onlinePayload = withContext(ioDispatcher) {
                val homeDeferred = async {
                    YouTube.home().getOrNull()?.takeIf { it.sections.isNotEmpty() }
                        ?: YouTube.explore().getOrNull()?.let { HomePage(it.chips, it.sections) }
                }
                val newReleasesDeferred = async { runCatching { YouTube.newReleaseAlbums().getOrNull().orEmpty() }.getOrDefault(emptyList()) }
                val authAlbumsDeferred = async {
                    if (isYtConnected) {
                        runCatching {
                            YouTube.library("FEmusic_liked_albums").getOrNull()?.items
                                ?.filterIsInstance<AlbumItem>()
                                .orEmpty()
                        }.getOrDefault(emptyList())
                    } else emptyList()
                }
                val feedDeferred = async {
                    runCatching {
                        val exploreListenBrainz = userPreferencesRepository.exploreListenBrainzEnabledFlow.first()
                        val username = if (exploreListenBrainz) userPreferencesRepository.listenBrainzUsernameFlow.first().takeIf(String::isNotBlank) else null
                        feedRepository.loadFeed(username = username, forceRefresh = forceRefresh || !isSilent)
                    }.getOrNull()
                }
                OnlinePayload(
                    initialHome = homeDeferred.await(),
                    ytNewReleases = newReleasesDeferred.await(),
                    authAccountAlbums = authAlbumsDeferred.await(),
                    feedDataResult = feedDeferred.await()
                )
            }

            val initialHome = onlinePayload.initialHome
            val ytNewReleases = onlinePayload.ytNewReleases.filter(filter::allowsAlbum)
            val authAccountAlbums = onlinePayload.authAccountAlbums.filter(filter::allowsAlbum)
            val feedDataResult = onlinePayload.feedDataResult

            if (generation != currentRefreshGeneration) return

            // 2. Validate primary Home response
            if (initialHome != null && initialHome.sections.isNotEmpty()) {
                val previousQuickPickIds = _uiState.value.preparedYtHomeQuickPicks
                    .mapTo(mutableSetOf()) { it.youtubeId ?: it.id.removePrefix("youtube_") }
                val prepared = withContext(defaultDispatcher) {
                    val combinedSections = ArrayList<HomePage.Section>()
                    combinedSections.addAll(initialHome.sections)
                    val continuation = initialHome.continuation

                    // Classify shelves structurally (locale independent, see HomeShelfClassifier)
                    // and keep pure audio everywhere except dedicated music-video shelves.
                    val shelves = classifyHomeShelves(combinedSections)
                    val rawSections = shelves.sections
                    val kindOf = shelves.kindByTitle

                    // Extract personalized new releases directly from user's YouTube Home feed
                    val personalizedNewReleases = rawSections.filter { section ->
                        kindOf[section.title] == HomeShelfClassifier.Kind.NEW_RELEASES
                    }.flatMap { it.items }.mapNotNull { item ->
                        when (item) {
                            is AlbumItem -> item
                            is SongItem -> AlbumItem(
                                browseId = item.id,
                                playlistId = "",
                                title = item.title,
                                artists = item.artists,
                                year = null,
                                thumbnail = item.thumbnail,
                                explicit = item.explicit
                            )
                            else -> null
                        }
                    }.distinctBy { it.browseId }

                    val resolvedNewReleases = (personalizedNewReleases + ytNewReleases).distinctBy { it.browseId }

                    // Extract dedicated YouTube homepage albums
                    val dedicatedAlbumSections = rawSections.filter { section ->
                        kindOf[section.title] == HomeShelfClassifier.Kind.ALBUMS
                    }

                    val dedicatedAlbums = dedicatedAlbumSections.flatMap { it.items }.mapNotNull { item ->
                        when (item) {
                            is AlbumItem -> item
                            is PlaylistItem -> if (item.title.contains("album", ignoreCase = true) || item.id.startsWith("MPRE")) {
                                AlbumItem(
                                    browseId = item.id,
                                    playlistId = item.id,
                                    title = item.title,
                                    artists = listOfNotNull(item.author),
                                    year = null,
                                    thumbnail = item.thumbnail ?: "",
                                    explicit = false
                                )
                            } else null
                            else -> null
                        }
                    }

                    val otherHomeAlbums = rawSections.filterNot { dedicatedAlbumSections.contains(it) }
                        .filter {
                            val kind = kindOf[it.title]
                            kind != HomeShelfClassifier.Kind.MUSIC_VIDEOS && kind != HomeShelfClassifier.Kind.NEW_RELEASES
                        }
                        .flatMap { it.items }
                        .filterIsInstance<AlbumItem>()

                    val personalizedAlbums = (dedicatedAlbums + otherHomeAlbums + authAccountAlbums)
                        .distinctBy { it.browseId }

                    val rawChips = (initialHome.chips ?: emptyList())
                        .filterNot { ContentFilterUtils.isBlockedExploreCategory(it.title) }
                    val uiChips = rawChips.map { ExploreChipUiModel(it.title, it.endpoint?.browseId, it.endpoint?.params) }

                    // Prefer FeedRepository's refreshed, diversified Quick Picks (anti-repeat + jitter)
                    // and top up from the Home shelf so manual refreshes visibly update Quick Picks.
                    val homeQuickPicksByYtId = shelves.quickPickSongs.associateBy {
                        it.youtubeId ?: it.id.removePrefix("youtube_")
                    }
                    val feedQuickPicks = feedDataResult?.quickPicks
                        ?.filter { it.videoId.isNotBlank() }
                        ?.map { track -> homeQuickPicksByYtId[track.videoId] ?: track.toSong() }
                        .orEmpty()
                    val fallbackHomePicks = if (forceRefresh) {
                        shelves.quickPickSongs
                            .shuffled()
                            .sortedBy { (it.youtubeId ?: it.id.removePrefix("youtube_")) in previousQuickPickIds }
                    } else {
                        shelves.quickPickSongs
                    }
                    val ytHomeQuickPicks = if (feedQuickPicks.isNotEmpty()) {
                        (feedQuickPicks + fallbackHomePicks)
                            .distinctBy { it.youtubeId ?: it.id.removePrefix("youtube_") }
                            .take(20)
                    } else {
                        fallbackHomePicks
                    }

                    val knownArtistAvatars = rawSections.flatMap { it.items }
                        .filterIsInstance<ArtistItem>()
                        .associate { it.title.trim().lowercase() to it.thumbnail }

                    // Artists for you: prioritize authentic top artists from feedRepository.
                    // Avatars come only from ArtistItems or the artist's own channel, never a song cover
                    // (that made every artist of one single share its art).
                    val artistsForYouRaw = if (feedDataResult?.topArtists?.isNotEmpty() == true) {
                        feedDataResult.topArtists
                    } else {
                        rawSections.flatMap { it.items }
                            .flatMap { item ->
                                when (item) {
                                    is ArtistItem -> listOf(FeedArtist(item.title, item.id, item.thumbnail))
                                    is SongItem -> item.artists.map { artistRef ->
                                        val realAvatar = knownArtistAvatars[artistRef.name.trim().lowercase()]
                                        FeedArtist(artistRef.name, artistRef.id, realAvatar)
                                    }
                                    is AlbumItem -> item.artists.orEmpty().map { artistRef ->
                                        val realAvatar = knownArtistAvatars[artistRef.name.trim().lowercase()]
                                        FeedArtist(artistRef.name, artistRef.id, realAvatar)
                                    }
                                    else -> emptyList()
                                }
                            }
                            .filter { it.name.isNotBlank() && !it.name.equals("Unknown artist", ignoreCase = true) }
                            .distinctBy { it.name.trim().lowercase() }
                            .take(10)
                    }

                    // Real channel photos for artists without one (bounded so Explore never waits long;
                    // anything unresolved shows the placeholder and is cached for the next refresh).
                    val artistsForYou = kotlinx.coroutines.withTimeoutOrNull(2_500L) {
                        ArtistImageResolver.resolveAll(artistsForYouRaw) { q, limit ->
                            feedInnerTube.searchArtists(q, limit)
                        }
                    } ?: artistsForYouRaw.map(ArtistImageResolver::cached)

                    // New Releases mapped to YouTubePlaylistSummary
                    val newReleasesSummaries = resolvedNewReleases.map { album ->
                        YouTubePlaylistSummary(
                            id = album.browseId,
                            title = album.title,
                            author = album.artists?.firstOrNull()?.name ?: "Album",
                            artworkUrl = album.thumbnail
                        )
                    }

                    // Albums for you mapped to FeedAlbum
                    val preparedAlbums = personalizedAlbums.map { album ->
                        FeedAlbum(
                            title = album.title,
                            artist = album.artists?.firstOrNull()?.name ?: "Album",
                            artworkUrl = album.thumbnail,
                            browseId = album.browseId.takeIf { it.isNotBlank() } ?: album.playlistId
                        )
                    }.distinctBy { it.browseId ?: it.title }

                    // Spotlight artist derived from top artist and top quick pick
                    val topArtist = artistsForYou.firstOrNull()
                    val spotlight = feedDataResult?.spotlight ?: topArtist?.let { artist ->
                        val trackTitle = ytHomeQuickPicks.firstOrNull { it.artist.contains(artist.name, ignoreCase = true) }?.title
                        FeedSpotlight(
                            artistName = artist.name,
                            artworkUrl = artist.artworkUrl,
                            browseId = artist.browseId,
                            description = "Spotlight Artist",
                            topTrackTitle = trackTitle
                        )
                    }

                    // Other home sections
                    val otherSections = shelves.otherSections(
                        hasAlbums = preparedAlbums.isNotEmpty()
                    )
                    val uiSections = rawSections.map { it.toUiModel() }

                    // Discover songs for HomeScreen
                    val discoverSongs = shelves.discoverSongs

                    val uiQuickPicks = ytHomeQuickPicks.map { it.toSongUiModel() }
                    val uiNewReleases = resolvedNewReleases.map { it.toAlbumUiModel() }
                    val uiAlbumsForYou = personalizedAlbums.map { it.toAlbumUiModel() }
                    val uiArtistsForYou = artistsForYou.map { it.toArtistUiModel() }
                    val heroItems = mutableListOf<ExploreHeroItemUiModel>()
                    if (spotlight != null) {
                        heroItems.add(
                            ExploreHeroItemUiModel(
                                id = spotlight.browseId ?: spotlight.artistName,
                                title = spotlight.artistName,
                                subtitle = spotlight.topTrackTitle ?: spotlight.description,
                                artworkUrl = spotlight.artworkUrl,
                                badgeText = "Spotlight",
                                clickPayload = spotlight
                            )
                        )
                    } else if (uiNewReleases.isNotEmpty()) {
                        val first = uiNewReleases.first()
                        heroItems.add(
                            ExploreHeroItemUiModel(
                                id = first.id,
                                title = first.title,
                                subtitle = first.subtitle,
                                artworkUrl = first.artworkUrl,
                                badgeText = "New Release",
                                clickPayload = first
                            )
                        )
                    }

                    val quickPicksTracks = ytHomeQuickPicks.map { song ->
                        YouTubeMusicTrack(
                            videoId = song.youtubeId ?: if (song.id.startsWith("youtube_")) song.id.removePrefix("youtube_") else song.id,
                            title = song.title,
                            artist = song.artist,
                            album = song.album,
                            artworkUrl = song.albumArtUriString
                        )
                    }

                    val homeMixes = if (feedDataResult?.mixes?.isNotEmpty() == true) {
                        feedDataResult.mixes
                    } else {
                        val mixesFromQuickPicks = ytHomeQuickPicks
                            .filter { it.youtubeId?.isNotBlank() == true || it.id.isNotBlank() }
                            .distinctBy { it.displayArtist.trim().lowercase() }
                            .take(8)
                            .map { song ->
                                FeedMix(
                                    title = "${song.displayArtist} Mix",
                                    seed = YouTubeMusicTrack(
                                        videoId = song.youtubeId ?: if (song.id.startsWith("youtube_")) song.id.removePrefix("youtube_") else song.id,
                                        title = song.title,
                                        artist = song.artist,
                                        album = song.album,
                                        artworkUrl = song.albumArtUriString
                                    )
                                )
                            }
                        mixesFromQuickPicks.ifEmpty {
                            rawSections.flatMap { it.items }
                                .filterIsInstance<PlaylistItem>()
                                .filter { HomeShelfClassifier.isRadioMixId(it.id) || it.title.contains("mix", ignoreCase = true) }
                                .map { item ->
                                    FeedMix(
                                        title = item.title,
                                        seed = YouTubeMusicTrack(
                                            videoId = item.id,
                                            title = item.title,
                                            artist = item.author?.name ?: "Mix",
                                            album = null,
                                            artworkUrl = item.thumbnail
                                        )
                                    )
                                }
                        }
                    }

                    val compiledFeedData = feedDataResult?.copy(
                        quickPicks = if (feedDataResult.quickPicks.isNotEmpty()) feedDataResult.quickPicks else quickPicksTracks,
                        mixes = homeMixes,
                        topArtists = artistsForYou,
                        spotlight = spotlight
                    ) ?: FeedData(
                        isYtConnected = isYtConnected,
                        hasYtRecommendations = ytHomeQuickPicks.isNotEmpty(),
                        hasPersonalContent = isYtConnected || ytHomeQuickPicks.isNotEmpty(),
                        tasteTags = uiChips.map { it.title }.filter { !it.equals("All", ignoreCase = true) && !it.equals("Local", ignoreCase = true) },
                        spotlight = spotlight,
                        quickPicks = quickPicksTracks,
                        newReleases = newReleasesSummaries,
                        charts = emptyList(),
                        mixes = homeMixes,
                        jumpBackIn = _uiState.value.localHighlyRotatoryTracks,
                        recentAlbums = preparedAlbums,
                        topArtists = artistsForYou,
                        heavyRotation = emptyList(),
                        freshFinds = discoverSongs.map {
                            YouTubeMusicTrack(
                                videoId = it.youtubeId ?: if (it.id.startsWith("youtube_")) it.id.removePrefix("youtube_") else it.id,
                                title = it.title,
                                artist = it.artist,
                                album = it.album,
                                artworkUrl = it.albumArtUriString
                            )
                        },
                        lastUpdatedMillis = System.currentTimeMillis()
                    )

                    PreparedExploreData(
                        rawSections = rawSections,
                        resolvedNewReleases = resolvedNewReleases,
                        personalizedAlbums = personalizedAlbums,
                        uiSections = uiSections,
                        rawChips = rawChips,
                        uiChips = uiChips,
                        currentContinuation = continuation,
                        artistsForYou = artistsForYou,
                        newReleasesSummaries = newReleasesSummaries,
                        preparedAlbums = preparedAlbums,
                        spotlight = spotlight,
                        otherSections = otherSections,
                        ytHomeQuickPicks = ytHomeQuickPicks,
                        speedDialItems = shelves.speedDialItems,
                        discoverSongs = discoverSongs,
                        heroItems = heroItems,
                        uiQuickPicks = uiQuickPicks,
                        uiNewReleases = uiNewReleases,
                        uiAlbumsForYou = uiAlbumsForYou,
                        uiCharts = null,
                        uiArtistsForYou = uiArtistsForYou,
                        compiledFeedData = compiledFeedData
                    )
                }

                if (generation != currentRefreshGeneration) return

                val currentScreenContent = _screenUiState.value as? ExploreScreenUiState.Content
                val currentCategory = currentScreenContent?.selectedCategory ?: _uiState.value.selectedFilter
                val isCategoryActive = !currentCategory.equals("All", ignoreCase = true)

                // 3. Commit exactly once atomically to observable state
                _feedDataState.value = prepared.compiledFeedData
                if (!isCategoryActive) {
                    _sectionsState.value = prepared.uiSections
                }
                val updatedChips = prepared.uiChips.map {
                    it.copy(isSelected = it.title.equals(currentCategory, ignoreCase = true))
                }
                _moodChipsState.value = updatedChips

                val isMoodInProgress = isCategoryActive && moodJob?.isActive == true
                _isLoadingState.value = isMoodInProgress
                _isRefreshingState.value = false
                _isSettledState.value = true
                _errorState.value = null

                _uiState.update {
                    it.copy(
                        isLoading = if (isMoodInProgress) it.isLoading else false,
                        isRefreshing = false,
                        isSettled = true,
                        isContinuationLoading = false,
                        error = null,
                        homePageSections = prepared.rawSections,
                        homePageContinuation = if (isCategoryActive) it.homePageContinuation else prepared.currentContinuation,
                        newReleaseAlbums = prepared.resolvedNewReleases,
                        albumsForYou = prepared.personalizedAlbums,
                        moodChips = prepared.rawChips,
                        preparedArtistsForYou = prepared.artistsForYou,
                        preparedNewReleases = prepared.newReleasesSummaries,
                        preparedAlbumsForYou = prepared.preparedAlbums,
                        preparedSpotlight = prepared.spotlight,
                        preparedOtherHomeSections = prepared.otherSections,
                        preparedYtHomeQuickPicks = prepared.ytHomeQuickPicks,
                        preparedSpeedDialItems = prepared.speedDialItems,
                        preparedDiscoverSongs = prepared.discoverSongs,
                        isAdvancedExploreEnabled = isAdvancedExploreEnabled
                    )
                }

                if (isCategoryActive && currentScreenContent != null) {
                    // Preserve active user category and shelves while updating background feeds & chips
                    _screenUiState.value = currentScreenContent.copy(
                        isRefreshing = false,
                        categories = updatedChips,
                        heroItems = prepared.heroItems,
                        quickPicks = prepared.uiQuickPicks,
                        newReleases = prepared.uiNewReleases,
                        albumsForYou = prepared.uiAlbumsForYou,
                        artistsForYou = prepared.uiArtistsForYou,
                        selectedCategory = currentScreenContent.selectedCategory,
                        dynamicShelves = currentScreenContent.dynamicShelves,
                        hasMoreContent = currentScreenContent.hasMoreContent,
                        legacyState = _uiState.value
                    )
                } else if (isCategoryActive && currentScreenContent == null) {
                    val activeShelves = _uiState.value.explorePageSections.map { it.toUiModel() }
                    _screenUiState.value = ExploreScreenUiState.Content(
                        isRefreshing = false,
                        isContinuationLoading = false,
                        selectedCategory = currentCategory,
                        categories = updatedChips,
                        heroItems = prepared.heroItems,
                        quickPicks = prepared.uiQuickPicks,
                        newReleases = prepared.uiNewReleases,
                        albumsForYou = prepared.uiAlbumsForYou,
                        charts = null,
                        artistsForYou = prepared.uiArtistsForYou,
                        dynamicShelves = activeShelves,
                        hasMoreContent = _uiState.value.homePageContinuation != null && activeShelves.isNotEmpty(),
                        legacyState = _uiState.value
                    )
                } else {
                    _screenUiState.value = ExploreScreenUiState.Content(
                        isRefreshing = false,
                        isContinuationLoading = false,
                        selectedCategory = "All",
                        categories = updatedChips,
                        heroItems = prepared.heroItems,
                        quickPicks = prepared.uiQuickPicks,
                        newReleases = prepared.uiNewReleases,
                        albumsForYou = prepared.uiAlbumsForYou,
                        charts = null,
                        artistsForYou = prepared.uiArtistsForYou,
                        dynamicShelves = prepared.uiSections,
                        hasMoreContent = prepared.currentContinuation != null,
                        legacyState = _uiState.value
                    )
                }

                initialHomeContinuation = prepared.currentContinuation
                lastFetchTimestamp = System.currentTimeMillis()
                hasFetchedFromNetwork = true

                // 4. Atomically write cache
                persistToCacheAtomic(
                    sections = prepared.rawSections,
                    moodChips = prepared.rawChips,
                    newReleases = prepared.resolvedNewReleases,
                    albums = prepared.personalizedAlbums,
                    continuation = prepared.currentContinuation,
                    authKey = authKey
                )
            } else {
                // If primary data failed or was empty, surface error per contract (do NOT silently show stale cache)
                if (generation != currentRefreshGeneration) return
                val msg = "Failed to fetch explore data. Check connection."
                if (keepContentOnRefreshFailure(msg)) return
                _errorState.value = msg
                _isLoadingState.value = false
                _isRefreshingState.value = false
                _isSettledState.value = true
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isRefreshing = false,
                        isSettled = true,
                        error = msg
                    )
                }
                val currentContent = _screenUiState.value as? ExploreScreenUiState.Content
                _screenUiState.value = ExploreScreenUiState.Error(
                    message = msg,
                    cachedContent = currentContent
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.e(e, "Error loading Explore screen data")
            if (generation != currentRefreshGeneration) return
            val msg = e.localizedMessage ?: "Unknown error occurred"
            if (keepContentOnRefreshFailure(msg)) return
            _errorState.value = msg
            _isLoadingState.value = false
            _isRefreshingState.value = false
            _isSettledState.value = true
            _uiState.update {
                it.copy(
                    isLoading = false,
                    isRefreshing = false,
                    isSettled = true,
                    error = msg
                )
            }
            val currentContent = _screenUiState.value as? ExploreScreenUiState.Content
            _screenUiState.value = ExploreScreenUiState.Error(
                message = msg,
                cachedContent = currentContent
            )
        }
    }


    private fun parseChartData(charts: ChartsPage?): Pair<List<YouTubeMusicTrack>, List<YouTubePlaylistSummary>> {
        if (charts == null) return emptyList<YouTubeMusicTrack>() to emptyList<YouTubePlaylistSummary>()
        val tracks = charts.sections.flatMap { it.items }
            .filterIsInstance<SongItem>()
            .map { songItem ->
                YouTubeMusicTrack(
                    videoId = songItem.id,
                    title = songItem.title,
                    artist = songItem.artists.firstOrNull()?.name ?: "Unknown artist",
                    album = songItem.album?.name,
                    artworkUrl = songItem.thumbnail
                )
            }
        val summaries = mutableListOf<YouTubePlaylistSummary>()
        for (section in charts.sections) {
            for (item in section.items) {
                when (item) {
                    is PlaylistItem -> summaries.add(
                        YouTubePlaylistSummary(
                            id = item.id,
                            title = item.title,
                            author = item.author?.name ?: "Top Chart",
                            artworkUrl = item.thumbnail
                        )
                    )
                    is AlbumItem -> summaries.add(
                        YouTubePlaylistSummary(
                            id = item.browseId,
                            title = item.title,
                            author = item.artists?.firstOrNull()?.name ?: "Chart Album",
                            artworkUrl = item.thumbnail
                        )
                    )
                    else -> {}
                }
            }
        }
        return tracks to summaries.distinctBy { it.id }
    }

    fun loadChartsIfNeeded(forceRefresh: Boolean = false) {
        if (!forceRefresh && (_uiState.value.chartsPage != null || _uiState.value.isChartsLoading)) return
        viewModelScope.launch(ioDispatcher) {
            _uiState.update { it.copy(isChartsLoading = true) }
            val charts = runCatching { YouTube.getChartsPage().getOrNull() }.getOrNull()
            if (charts != null) {
                val (preparedTracks, preparedSummaries) = withContext(defaultDispatcher) {
                    parseChartData(charts)
                }
                _uiState.update {
                    it.copy(
                        isChartsLoading = false,
                        chartsPage = charts,
                        preparedChartTracks = preparedTracks,
                        preparedChartPlaylistsAndAlbums = preparedSummaries
                    )
                }
                val current = _screenUiState.value as? ExploreScreenUiState.Content
                if (current != null) {
                    _screenUiState.value = current.copy(
                        charts = ExploreChartsUiModel(
                            tracks = preparedTracks.map { it.toSongUiModel() },
                            collections = preparedSummaries.map { it.toAlbumUiModel() }
                        )
                    )
                }
            } else {
                _uiState.update { it.copy(isChartsLoading = false) }
            }
        }
    }

    fun loadMore(expectedContinuation: String? = null) {
        val state = _uiState.value
        val continuation = state.homePageContinuation ?: return
        if (expectedContinuation != null && expectedContinuation != continuation) return
        if (state.selectedFilter.equals("Local", ignoreCase = true) || !state.isAdvancedExploreEnabled) return
        if (state.isContinuationLoading || state.isLoading || state.isRefreshing) return

        val refreshGeneration = currentRefreshGeneration
        val moodGeneration = currentMoodGeneration
        val isCategory = !state.selectedFilter.equals("All", ignoreCase = true)

        fun isCurrentRequest(): Boolean =
            currentRefreshGeneration == refreshGeneration &&
                currentMoodGeneration == moodGeneration &&
                _uiState.value.selectedFilter == state.selectedFilter

        viewModelScope.launch {
            _uiState.update { it.copy(isContinuationLoading = true) }
            updateContinuationContent()

            try {
                val page = withContext(ioDispatcher) {
                    YouTube.home(continuation = continuation).getOrThrow()
                }
                val newShelves = withContext(defaultDispatcher) { classifyHomeShelves(page.sections) }
                if (!isCurrentRequest()) return@launch

                val current = _uiState.value
                val previousSections = if (isCategory) current.explorePageSections else current.homePageSections
                val mergedSections = (previousSections + newShelves.sections).distinctBy { it.title }
                val nextContinuation = page.continuation?.takeIf { it != continuation }
                val uiSections = mergedSections.map { it.toUiModel() }
                _sectionsState.value = uiSections

                _uiState.update {
                    if (isCategory) {
                        it.copy(
                            isContinuationLoading = false,
                            explorePageSections = mergedSections,
                            homePageContinuation = nextContinuation
                        )
                    } else {
                        // Later pages can have their own song and album shelves, even after the featured rows.
                        val addedSections = mergedSections.drop(previousSections.size)
                        it.copy(
                            isContinuationLoading = false,
                            homePageSections = mergedSections,
                            preparedOtherHomeSections = it.preparedOtherHomeSections + addedSections,
                            homePageContinuation = nextContinuation
                        )
                    }
                }
                if (!isCategory) initialHomeContinuation = nextContinuation
                updateContinuationContent(uiSections)
                // Disk keeps the initial feed paired with its continuation and account key.
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (isCurrentRequest()) {
                    Timber.w(e, "Failed to load more Explore shelves")
                    _uiState.update { it.copy(isContinuationLoading = false) }
                    updateContinuationContent()
                }
            }
        }
    }

    private fun updateContinuationContent(shelves: List<ExploreSectionUiModel>? = null) {
        val content = (_screenUiState.value as? ExploreScreenUiState.Content)
            ?: (_screenUiState.value as? ExploreScreenUiState.Error)?.cachedContent ?: return
        val state = _uiState.value
        _screenUiState.value = content.copy(
            isContinuationLoading = state.isContinuationLoading,
            dynamicShelves = shelves ?: content.dynamicShelves,
            hasMoreContent = state.homePageContinuation != null,
            legacyState = state
        )
    }

    fun setSelectedFilter(filter: String) {
        if (filter.equals("All", ignoreCase = true)) {
            selectMoodChip(null)
        } else if (filter.equals("Local", ignoreCase = true)) {
            moodJob?.cancel()
            moodJob = null
            ++currentMoodGeneration
            _activeChipState.value = null
            _isLoadingState.value = false
            _errorState.value = null
            _uiState.update {
                it.copy(
                    selectedFilter = "Local",
                    activeMoodChip = null,
                    explorePageSections = emptyList(),
                    homePageContinuation = null,
                    isContinuationLoading = false,
                    isLoading = false,
                    error = null
                )
            }
            viewModelScope.launch {
                loadOfflineExploreData()
            }
        } else {
            _uiState.update { it.copy(selectedFilter = filter) }
            val matchingChip = _uiState.value.moodChips.firstOrNull {
                it.title.equals(filter, ignoreCase = true) ||
                it.title.replace(" ", "").equals(filter.replace(" ", ""), ignoreCase = true)
            }
            selectMoodChipByName(filter, matchingChip)
        }
    }

    fun selectMoodChip(chip: HomePage.Chip?) {
        if (chip == null) {
            moodJob?.cancel()
            moodJob = null
            ++currentMoodGeneration

            _activeChipState.value = null
            _isLoadingState.value = false
            _errorState.value = null
            _uiState.update {
                it.copy(
                    activeMoodChip = null,
                    explorePageSections = emptyList(),
                    selectedFilter = "All",
                    isLoading = false,
                    error = null,
                    isContinuationLoading = false,
                    homePageContinuation = initialHomeContinuation
                )
            }
            val restoredShelves = _uiState.value.homePageSections.map { it.toUiModel() }
            _sectionsState.value = restoredShelves

            val currentContent = (_screenUiState.value as? ExploreScreenUiState.Content)
                ?: (_screenUiState.value as? ExploreScreenUiState.Error)?.cachedContent
            if (currentContent != null) {
                _screenUiState.value = currentContent.copy(
                    selectedCategory = "All",
                    categories = currentContent.categories.map { it.copy(isSelected = it.title.equals("All", ignoreCase = true)) },
                    dynamicShelves = restoredShelves,
                    isContinuationLoading = false,
                    hasMoreContent = initialHomeContinuation != null,
                    legacyState = _uiState.value
                )
            }

            if (_uiState.value.homePageSections.isEmpty()) {
                refreshOnEntry(force = false)
            }
        } else {
            selectMoodChipByName(chip.title, chip)
        }
    }

    fun selectMoodChipByName(name: String, chip: HomePage.Chip? = null) {
        moodJob?.cancel()
        val moodGen = ++currentMoodGeneration
        val effectiveChip = chip ?: _uiState.value.moodChips.firstOrNull {
            it.title.equals(name, ignoreCase = true) ||
            it.title.replace(" ", "").equals(name.replace(" ", ""), ignoreCase = true)
        } ?: HomePage.Chip(
            title = name,
            endpoint = null,
            deselectEndPoint = null
        )
        _activeChipState.value = ExploreChipUiModel(
            title = effectiveChip.title,
            isSelected = true,
            browseId = effectiveChip.endpoint?.browseId,
            params = effectiveChip.endpoint?.params
        )
        _uiState.update {
            it.copy(
                activeMoodChip = effectiveChip,
                selectedFilter = effectiveChip.title,
                isLoading = true,
                isContinuationLoading = false,
                homePageContinuation = null,
                error = null
            )
        }
        _isLoadingState.value = true

        val current = (_screenUiState.value as? ExploreScreenUiState.Content)
            ?: (_screenUiState.value as? ExploreScreenUiState.Error)?.cachedContent
        if (current != null) {
            _screenUiState.value = current.copy(
                selectedCategory = name,
                isContinuationLoading = false,
                hasMoreContent = false,
                categories = current.categories.map { it.copy(isSelected = it.title.equals(name, ignoreCase = true)) },
                legacyState = _uiState.value
            )
        }

        moodJob = viewModelScope.launch {

            try {
                withContext(ioDispatcher) {
                    val params = effectiveChip.endpoint?.params
                    if (params != null) {
                        val result = runCatching {
                            YouTube.home(params = params).getOrThrow()
                        }
                        if (result.isSuccess && result.getOrNull()?.sections?.isNotEmpty() == true) {
                            val homeResult = result.getOrThrow()
                            val rawSections = homeResult.sections
                                .filterNot { ContentFilterUtils.isBlockedExploreSection(it.title) }
                                .map { it.copy(items = it.items.filter(contentFilter::allows)) }
                                .filter { it.items.isNotEmpty() }
                            val uiSections = rawSections.map { it.toUiModel() }
                            if (moodGen != currentMoodGeneration) return@withContext
                            _sectionsState.value = uiSections
                            _isLoadingState.value = false
                            _uiState.update {
                                it.copy(
                                    isLoading = false,
                                    explorePageSections = rawSections,
                                    homePageContinuation = homeResult.continuation
                                )
                            }
                            val updated = (_screenUiState.value as? ExploreScreenUiState.Content)
                                ?: (_screenUiState.value as? ExploreScreenUiState.Error)?.cachedContent
                            if (updated != null) {
                                _screenUiState.value = updated.copy(
                                    dynamicShelves = uiSections,
                                    hasMoreContent = homeResult.continuation != null,
                                    legacyState = _uiState.value
                                )
                            }
                            return@withContext
                        }
                    }
                    val endpoint = effectiveChip.endpoint
                    if (endpoint != null && endpoint.browseId.isNotBlank()) {
                        // The innertube client exposes generic browse(); map its shelves to
                        // HomePage sections so the rest of the explore pipeline is unchanged.
                        val result = runCatching {
                            YouTube.browse(browseId = endpoint.browseId, params = endpoint.params)
                                .getOrThrow()
                                .items
                                .filter { it.items.isNotEmpty() }
                                .map { shelf ->
                                    HomePage.Section(
                                        title = shelf.title.orEmpty(),
                                        label = null,
                                        thumbnail = null,
                                        endpoint = null,
                                        items = shelf.items
                                    )
                                }
                        }
                        if (result.isSuccess && result.getOrNull()?.isNotEmpty() == true) {
                            val rawSections = result.getOrThrow()
                                .filterNot { ContentFilterUtils.isBlockedExploreSection(it.title) }
                                .map { it.copy(items = it.items.filter(contentFilter::allows)) }
                                .filter { it.items.isNotEmpty() }
                            val uiSections = rawSections.map { it.toUiModel() }
                            if (moodGen != currentMoodGeneration) return@withContext
                            _sectionsState.value = uiSections
                            _isLoadingState.value = false
                            _uiState.update {
                                it.copy(
                                    isLoading = false,
                                    explorePageSections = rawSections,
                                    homePageContinuation = null
                                )
                            }
                            val updated = (_screenUiState.value as? ExploreScreenUiState.Content)
                                ?: (_screenUiState.value as? ExploreScreenUiState.Error)?.cachedContent
                            if (updated != null) {
                                _screenUiState.value = updated.copy(
                                    dynamicShelves = uiSections,
                                    hasMoreContent = false,
                                    legacyState = _uiState.value
                                )
                            }
                            return@withContext
                        }
                    }
                    fetchMoodFallbackSections(name, moodGen)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (moodGen == currentMoodGeneration) {
                    val errorMessage = e.localizedMessage ?: "Failed to load category $name"
                    _isLoadingState.value = false
                    _isSettledState.value = true
                    _errorState.value = errorMessage
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isSettled = true,
                            error = errorMessage
                        )
                    }
                    val currentContent = (_screenUiState.value as? ExploreScreenUiState.Content)
                        ?: (_screenUiState.value as? ExploreScreenUiState.Error)?.cachedContent
                    _screenUiState.value = ExploreScreenUiState.Error(
                        message = errorMessage,
                        cachedContent = currentContent?.copy(legacyState = _uiState.value)
                    )
                }
            }
        }
    }

    private suspend fun fetchMoodFallbackSections(moodName: String, moodGen: Long) {
        val playlistsResult = runCatching {
            YouTube.search(moodName, YouTube.SearchFilter.FILTER_FEATURED_PLAYLIST).getOrNull()
                ?: YouTube.search(moodName, YouTube.SearchFilter.FILTER_COMMUNITY_PLAYLIST).getOrNull()
        }.getOrNull()

        val songsResult = runCatching {
            YouTube.search(moodName, YouTube.SearchFilter.FILTER_SONG).getOrNull()
        }.getOrNull()

        if (moodGen != currentMoodGeneration) return

        val sections = mutableListOf<HomePage.Section>()
        val playlistItems = playlistsResult?.items?.filterIsInstance<PlaylistItem>().orEmpty()
        if (playlistItems.isNotEmpty()) {
            sections.add(
                HomePage.Section(
                    title = "$moodName Mixes & Playlists",
                    label = "Playlists",
                    thumbnail = playlistItems.firstOrNull()?.thumbnail,
                    endpoint = null,
                    items = playlistItems.take(20)
                )
            )
        }
        val songItems = songsResult?.items?.filterIsInstance<SongItem>()?.filterVideo(true).orEmpty()
        if (songItems.isNotEmpty()) {
            sections.add(
                HomePage.Section(
                    title = "Popular in $moodName",
                    label = "Songs",
                    thumbnail = songItems.firstOrNull()?.thumbnail,
                    endpoint = null,
                    items = songItems.take(20)
                )
            )
        }

        if (moodGen != currentMoodGeneration) return

        if (sections.isEmpty()) {
            val errorMessage = "Unable to load content for $moodName"
            _isLoadingState.value = false
            _isSettledState.value = true
            _errorState.value = errorMessage
            _uiState.update {
                it.copy(
                    isLoading = false,
                    isSettled = true,
                    error = errorMessage,
                    explorePageSections = emptyList()
                )
            }
            val currentContent = (_screenUiState.value as? ExploreScreenUiState.Content)
                ?: (_screenUiState.value as? ExploreScreenUiState.Error)?.cachedContent
            _screenUiState.value = ExploreScreenUiState.Error(
                message = errorMessage,
                cachedContent = currentContent?.copy(legacyState = _uiState.value)
            )
            return
        }

        val uiSections = sections.map { it.toUiModel() }
        _sectionsState.value = uiSections
        _isLoadingState.value = false
        _isSettledState.value = true
        _errorState.value = null
        _uiState.update {
            it.copy(
                isLoading = false,
                isSettled = true,
                error = null,
                explorePageSections = sections
            )
        }
        val updated = (_screenUiState.value as? ExploreScreenUiState.Content)
            ?: (_screenUiState.value as? ExploreScreenUiState.Error)?.cachedContent
        if (updated != null) {
            _screenUiState.value = updated.copy(
                dynamicShelves = uiSections,
                hasMoreContent = false,
                legacyState = _uiState.value
            )
        }
    }

    private suspend fun loadOfflineExploreData() = withContext(ioDispatcher) {
        try {
            _isLoadingState.value = false
            _isRefreshingState.value = false
            _errorState.value = null

            val downloadedSongs = runCatching {
                com.unshoo.pixelmusic.data.database.youtube.AppDatabase.getInstance(context)
                    .songRepository().getDownloadedSongs().map { it.toNativeSong() }
            }.getOrDefault(emptyList()).filter {
                com.unshoo.pixelmusic.utils.OfflineAudioResolver.hasOfflineAudio(context, it)
            }

            val localEntities = musicDao.getSongsBySourceType(0) // SourceType.LOCAL
            val localSongs = localEntities.map { it.toSong() }.filter {
                com.unshoo.pixelmusic.utils.OfflineAudioResolver.hasOfflineAudio(context, it)
            }

            val pureYtMusic = runCatching { userPreferencesRepository.pureYtMusicOnlyFlow.first() }.getOrDefault(false)
            val rawOfflineSongs = com.unshoo.pixelmusic.utils.OfflineAudioResolver.deduplicateQueue(downloadedSongs + localSongs).first
            val allOfflineSongs = if (pureYtMusic) rawOfflineSongs.filterNot(com.unshoo.pixelmusic.utils.ContentFilterUtils::isVideoSong) else rawOfflineSongs
            val localMap = allOfflineSongs.associateBy { it.id }

            val offlineSongItems = allOfflineSongs.take(30).map { song ->
                SongItem(
                    id = song.id,
                    title = song.title,
                    artists = listOf(unshoo.ianshulyadav.pixelmusic.innertube.models.Artist(name = song.artist, id = null)),
                    album = song.album.takeIf { it.isNotBlank() }?.let { unshoo.ianshulyadav.pixelmusic.innertube.models.Album(name = it, id = null) },
                    duration = (song.duration / 1000).toInt(),
                    thumbnail = song.albumArtUriString.orEmpty(),
                    explicit = false,
                    endpoint = null
                )
            }

            val offlineSection = if (offlineSongItems.isNotEmpty()) {
                HomePage.Section(
                    title = "Offline Tracks",
                    label = "Downloaded & Local Music",
                    thumbnail = null,
                    endpoint = null,
                    items = offlineSongItems
                )
            } else null

            val rawSections = listOfNotNull(offlineSection)
            val uiSections = rawSections.map { it.toUiModel() }

            _sectionsState.value = uiSections
            _moodChipsState.value = emptyList()
            _isSettledState.value = true
            _uiState.update {
                it.copy(
                    isLoading = false,
                    isRefreshing = false,
                    isSettled = true,
                    homePageSections = rawSections,
                    explorePageSections = emptyList(),
                    newReleaseAlbums = emptyList(),
                    albumsForYou = emptyList(),
                    moodChips = emptyList(),
                    localSongs = localMap,
                    localRecentlyAddedSongs = allOfflineSongs.take(20),
                    preparedArtistsForYou = it.localTopArtists,
                    preparedNewReleases = emptyList(),
                    preparedAlbumsForYou = emptyList(),
                    preparedSpotlight = null,
                    preparedOtherHomeSections = rawSections,
                    preparedYtHomeQuickPicks = allOfflineSongs.take(15),
                    preparedDiscoverSongs = emptyList()
                )
            }

            val uiQuickPicks = allOfflineSongs.take(15).map { it.toSongUiModel() }
            _screenUiState.value = ExploreScreenUiState.Content(
                isRefreshing = false,
                isContinuationLoading = false,
                selectedCategory = "Local",
                categories = listOf(ExploreChipUiModel(id = "Local", title = "Local", isSelected = true)),
                heroItems = emptyList(),
                quickPicks = uiQuickPicks,
                newReleases = emptyList(),
                albumsForYou = emptyList(),
                charts = null,
                artistsForYou = emptyList(),
                dynamicShelves = uiSections,
                hasMoreContent = false,
                legacyState = _uiState.value
            )
            val offlineFeedPicks = allOfflineSongs.take(15).map { song ->
                YouTubeMusicTrack(
                    videoId = song.youtubeId ?: if (song.id.startsWith("youtube_")) song.id.removePrefix("youtube_") else song.id,
                    title = song.title,
                    artist = song.artist,
                    album = song.album,
                    artworkUrl = song.albumArtUriString
                )
            }
            _feedDataState.value = FeedData(
                isYtConnected = false,
                quickPicks = offlineFeedPicks,
                lastUpdatedMillis = System.currentTimeMillis()
            )
        } catch (e: Exception) {
            Timber.e(e, "Error loading offline explore data")
            _errorState.value = e.localizedMessage
        }
    }

    private fun HomePage.Section.toUiModel(): ExploreSectionUiModel {
        val uiItems = items.mapNotNull { item ->
            when (item) {
                is SongItem -> ExploreSongItemUiModel(
                    id = item.id,
                    title = item.title,
                    subtitle = item.artists.joinToString(", ") { it.name }.takeIf { it.isNotBlank() },
                    artworkUrl = item.thumbnail,
                    durationText = item.duration?.let { formatDuration(it) },
                    explicit = item.explicit,
                    nativeSong = item.toNativeSong()
                )
                is AlbumItem -> ExploreAlbumItemUiModel(
                    id = item.browseId.takeIf { it.isNotBlank() } ?: item.playlistId,
                    title = item.title,
                    subtitle = item.artists?.firstOrNull()?.name ?: "Album",
                    artworkUrl = item.thumbnail,
                    year = item.year?.toString(),
                    explicit = item.explicit,
                    browseId = item.browseId.takeIf { it.isNotBlank() } ?: item.playlistId
                )
                is PlaylistItem -> ExplorePlaylistItemUiModel(
                    id = item.id,
                    title = item.title,
                    subtitle = item.author?.name ?: "Playlist",
                    artworkUrl = item.thumbnail,
                    songCountText = item.songCountText
                )
                is ArtistItem -> ExploreArtistItemUiModel(
                    id = item.id,
                    name = item.title,
                    artworkUrl = item.thumbnail,
                    browseId = item.id
                )
                else -> null
            }
        }
        return ExploreSectionUiModel(
            id = title,
            title = title,
            label = label,
            items = uiItems
        )
    }

    private fun Song.toSongUiModel(): ExploreSongItemUiModel = ExploreSongItemUiModel(
        id = id,
        title = title,
        subtitle = artist.takeIf { it.isNotBlank() },
        artworkUrl = albumArtUriString,
        durationText = (duration / 1000).takeIf { it > 0 }?.let { formatDuration(it.toInt()) },
        explicit = false,
        nativeSong = this
    )

    private fun AlbumItem.toAlbumUiModel(): ExploreAlbumItemUiModel = ExploreAlbumItemUiModel(
        id = browseId.takeIf { it.isNotBlank() } ?: playlistId,
        title = title,
        subtitle = artists?.firstOrNull()?.name ?: "Album",
        artworkUrl = thumbnail,
        year = year?.toString(),
        explicit = explicit,
        browseId = browseId.takeIf { it.isNotBlank() } ?: playlistId
    )

    private fun YouTubePlaylistSummary.toAlbumUiModel(): ExploreAlbumItemUiModel = ExploreAlbumItemUiModel(
        id = id,
        title = title,
        subtitle = author ?: trackCountText,
        artworkUrl = artworkUrl,
        year = null,
        explicit = false,
        browseId = id
    )

    private fun FeedArtist.toArtistUiModel(): ExploreArtistItemUiModel = ExploreArtistItemUiModel(
        id = browseId ?: name,
        name = name,
        artworkUrl = artworkUrl,
        browseId = browseId
    )

    private fun YouTubeMusicTrack.toSongUiModel(): ExploreSongItemUiModel = ExploreSongItemUiModel(
        id = videoId,
        title = title,
        subtitle = artist,
        artworkUrl = artworkUrl,
        durationText = durationSeconds?.let { formatDuration(it) },
        explicit = false,
        nativeSong = toSong()
    )

    private fun formatDuration(seconds: Int): String {
        val m = seconds / 60
        val s = seconds % 60
        return "%d:%02d".format(m, s)
    }

    suspend fun filterOfflineSongs(songs: List<Song>): List<Song> = withContext(ioDispatcher) {
        songs.filter { com.unshoo.pixelmusic.utils.OfflineAudioResolver.hasOfflineAudio(context, it) }
    }

    private val artistTopTracksCache = ConcurrentHashMap<String, List<YouTubeMusicTrack>>()
    private val artistTopTracksPermits = Semaphore(3)
    private val similarShelfCache = ConcurrentHashMap<String, SimilarShelfEnrichment>()
    private val similarShelfPermits = Semaphore(3)

    /** Seed artist profile (with radio/shuffle endpoints) and related artists for a "Similar to" shelf. */
    data class SimilarShelfEnrichment(
        val seedArtist: ArtistItem? = null,
        val similarArtists: List<ArtistItem> = emptyList(),
    )

    /**
     * Enriches a YouTube Music "Similar to {artist}" shelf with the seed artist's radio/shuffle
     * endpoints and related artist profiles ("Fans might also like") when the shelf itself only
     * returned playlists/albums.
     */
    suspend fun loadSimilarArtistsForShelf(section: HomePage.Section): SimilarShelfEnrichment = withContext(ioDispatcher) {
        if (!HomeShelfClassifier.isSimilarToShelf(section)) return@withContext SimilarShelfEnrichment()
        val cacheKey = "${section.endpoint?.browseId.orEmpty()}|${ArtistImageResolver.normalizeName(section.title)}"
        similarShelfCache[cacheKey]?.let { return@withContext it }

        val existingArtists = section.items.filterIsInstance<ArtistItem>()
        val result = similarShelfPermits.withPermit {
            val normTitle = ArtistImageResolver.normalizeName(section.title)
            val resolvedBrowseId = section.endpoint?.browseId?.takeIf { it.startsWith("UC") }
                ?: ArtistImageResolver.cached(FeedArtist(section.title)).browseId?.takeIf { it.startsWith("UC") }
                ?: runCatching { feedInnerTube.searchArtists(section.title, limit = 3) }
                    .getOrDefault(emptyList())
                    .firstOrNull { ArtistImageResolver.normalizeName(it.name) == normTitle }
                    ?.browseId
                    ?.takeIf { it.startsWith("UC") }

            val artistPage = resolvedBrowseId?.let { browseId ->
                runCatching { YouTube.artist(browseId).getOrNull() }.getOrNull()
            }

            val pageSimilarArtists = artistPage?.sections.orEmpty()
                .flatMap { it.items }
                .filterIsInstance<ArtistItem>()
                .distinctBy { it.id }
                .take(8)

            SimilarShelfEnrichment(
                seedArtist = artistPage?.artist,
                similarArtists = (existingArtists + pageSimilarArtists).distinctBy { it.id }.take(10),
            )
        }
        if (result.seedArtist != null || result.similarArtists.isNotEmpty()) {
            similarShelfCache[cacheKey] = result
        }
        result
    }

    /**
     * Resolves up to 3 top tracks per artist for the Explore "Artists for You" showcase cards.
     * Seeds immediately from [seedSongs] already in memory, then fetches missing slots online
     * with bounded concurrency and in-memory caching so scrolling never triggers repeated calls.
     */
    suspend fun loadArtistTopTracks(
        artists: List<FeedArtist>,
        seedSongs: List<Song>,
        online: Boolean,
        pureYtMusicOnly: Boolean,
    ): Map<String, List<YouTubeMusicTrack>> = withContext(ioDispatcher) {
        if (artists.isEmpty()) return@withContext emptyMap()
        val seededByArtist = buildMap<String, List<YouTubeMusicTrack>> {
            for (artist in artists.take(10)) {
                val key = artist.browseId ?: artist.name
                val normTarget = ArtistImageResolver.normalizeName(artist.name)
                if (normTarget.isBlank()) {
                    put(key, emptyList())
                    continue
                }
                val cached = artistTopTracksCache[key]
                if (!cached.isNullOrEmpty()) {
                    put(key, cached.take(3))
                    continue
                }
                val matches = seedSongs.asSequence()
                    .filter { song ->
                        val artistCandidates = com.unshoo.pixelmusic.data.feed.ArtistHelper.splitArtists(song.artist) +
                            song.displayArtist
                        artistCandidates.any { candidate ->
                            ArtistImageResolver.normalizeName(candidate) == normTarget
                        }
                    }
                    .map { song ->
                        YouTubeMusicTrack(
                            videoId = song.youtubeId ?: song.id.removePrefix("youtube_"),
                            title = song.title,
                            artist = song.displayArtist.ifBlank { artist.name },
                            album = song.album,
                            artworkUrl = song.albumArtUriString,
                            isVideo = ContentFilterUtils.isVideoSong(song),
                        )
                    }
                    .filter { it.videoId.isNotBlank() && (!pureYtMusicOnly || !it.isVideo) }
                    .distinctBy { it.videoId }
                    .take(3)
                    .toList()
                put(key, matches)
            }
        }
        if (!online) return@withContext seededByArtist

        val resolved = LinkedHashMap<String, List<YouTubeMusicTrack>>(seededByArtist)
        coroutineScope {
            artists.take(10).mapNotNull { artist ->
                val key = artist.browseId ?: artist.name
                val existing = seededByArtist[key].orEmpty()
                if (existing.size >= 3) return@mapNotNull null
                async {
                    val fetched = artistTopTracksPermits.withPermit {
                        val fromArtistPage = artist.browseId
                            ?.takeIf { it.startsWith("UC") }
                            ?.let { browseId ->
                                runCatching { YouTube.artist(browseId).getOrNull() }.getOrNull()
                                    ?.sections
                                    ?.let { sections ->
                                        sections.firstOrNull { it.isTrackList }?.items.orEmpty() +
                                            sections.filterNot { it.isTrackList }.flatMap { it.items }
                                    }
                                    ?.filterIsInstance<SongItem>()
                                    ?.filter { !pureYtMusicOnly || (!it.isMusicVideo && !ContentFilterUtils.isVideoTitle(it.title)) }
                                    ?.map { item ->
                                        YouTubeMusicTrack(
                                            videoId = item.id,
                                            title = item.title,
                                            artist = item.artists.joinToString { it.name }.ifBlank { artist.name },
                                            album = item.album?.name,
                                            artworkUrl = item.thumbnail,
                                            isVideo = item.isMusicVideo,
                                        )
                                    }
                                    .orEmpty()
                            }
                            .orEmpty()

                        val candidateList = if (fromArtistPage.size >= 3) {
                            fromArtistPage
                        } else {
                            val normTarget = ArtistImageResolver.normalizeName(artist.name)
                            val searched = runCatching {
                                feedInnerTube.searchSongs("${artist.name} songs", limit = 6)
                            }.getOrDefault(emptyList())
                                .filter { !pureYtMusicOnly || (!it.isVideo && !ContentFilterUtils.isVideoTitle(it.title)) }
                            val matching = searched.filter { track ->
                                com.unshoo.pixelmusic.data.feed.ArtistHelper.splitArtists(track.artist)
                                    .any { ArtistImageResolver.normalizeName(it) == normTarget }
                            }
                            fromArtistPage + matching.ifEmpty { searched }
                        }

                        (existing + candidateList)
                            .filter { it.videoId.isNotBlank() }
                            .distinctBy { it.videoId }
                            .take(3)
                    }
                    if (fetched.isNotEmpty()) {
                        artistTopTracksCache[key] = fetched
                    }
                    key to fetched
                }
            }.awaitAll().forEach { (key, tracks) ->
                resolved[key] = tracks
            }
        }
        resolved
    }
}

@androidx.annotation.Keep
data class ExploreCacheModel(
    val sections: List<HomePage.Section> = emptyList(),
    val moodChips: List<HomePage.Chip> = emptyList(),
    val newReleaseAlbums: List<AlbumItem> = emptyList(),
    val albumsForYou: List<AlbumItem> = emptyList(),
    val albums: List<AlbumItem> = emptyList(),
    val charts: ChartsPage? = null,
    val continuation: String? = null,
    val timestamp: Long = 0L,
    /** Account the payload was fetched for ("anon" or "auth:<account>"); null in old caches. */
    val authKey: String? = null,
    /** The exact feed that was on screen when cached. Null in caches written by older versions. */
    val feedData: FeedData? = null,
)

private class YTItemTypeAdapter : com.google.gson.JsonSerializer<YTItem>, com.google.gson.JsonDeserializer<YTItem> {
    override fun serialize(src: YTItem, typeOfSrc: java.lang.reflect.Type, context: com.google.gson.JsonSerializationContext): com.google.gson.JsonElement {
        val obj = com.google.gson.JsonObject()
        when (src) {
            is SongItem -> {
                obj.addProperty("type", "song")
                obj.add("data", context.serialize(src, SongItem::class.java))
            }
            is AlbumItem -> {
                obj.addProperty("type", "album")
                obj.add("data", context.serialize(src, AlbumItem::class.java))
            }
            is PlaylistItem -> {
                obj.addProperty("type", "playlist")
                obj.add("data", context.serialize(src, PlaylistItem::class.java))
            }
            is ArtistItem -> {
                obj.addProperty("type", "artist")
                obj.add("data", context.serialize(src, ArtistItem::class.java))
            }
        }
        return obj
    }

    override fun deserialize(json: com.google.gson.JsonElement, typeOfT: java.lang.reflect.Type, context: com.google.gson.JsonDeserializationContext): YTItem? {
        return try {
            val obj = json.asJsonObject
            val type = obj.get("type")?.asString ?: return null
            val targetClass = when (type) {
                "song", "SongItem" -> SongItem::class.java
                "album", "AlbumItem" -> AlbumItem::class.java
                "playlist", "PlaylistItem" -> PlaylistItem::class.java
                "artist", "ArtistItem" -> ArtistItem::class.java
                else -> null
            } ?: return null
            val data = obj.get("data") ?: obj
            context.deserialize(data, targetClass)
        } catch (_: Exception) {
            null
        }
    }
}
