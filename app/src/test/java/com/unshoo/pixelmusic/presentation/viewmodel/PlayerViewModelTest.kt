package com.unshoo.pixelmusic.presentation.viewmodel

import android.content.Context
import app.cash.turbine.test
import com.unshoo.pixelmusic.data.database.AlbumArtThemeDao
import com.google.common.util.concurrent.ListenableFuture
import com.unshoo.pixelmusic.data.model.SearchFilterType
import com.unshoo.pixelmusic.data.model.SearchHistoryItem
import com.unshoo.pixelmusic.data.model.SearchResultItem
import com.unshoo.pixelmusic.data.model.Album
import com.unshoo.pixelmusic.data.model.Artist
import com.unshoo.pixelmusic.data.model.Song
import com.unshoo.pixelmusic.data.model.SortOption
import com.unshoo.pixelmusic.data.model.StorageFilter
import com.unshoo.pixelmusic.data.preferences.ThemePreferencesRepository
import com.unshoo.pixelmusic.data.preferences.UserPreferencesRepository
import com.unshoo.pixelmusic.data.preferences.AiPreferencesRepository
import com.unshoo.pixelmusic.data.repository.MusicRepository
import com.unshoo.pixelmusic.data.repository.ArtistImageRepository
import io.mockk.*
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import dagger.Lazy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.job
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import com.unshoo.pixelmusic.data.service.player.DualPlayerEngine
import com.unshoo.pixelmusic.data.telegram.TelegramCacheManager
import com.unshoo.pixelmusic.data.worker.SyncManager
import com.unshoo.pixelmusic.data.worker.YouTubeLibrarySyncManager
import com.unshoo.pixelmusic.utils.AppShortcutManager
import com.unshoo.pixelmusic.utils.MediaItemBuilder
import com.unshoo.pixelmusic.presentation.viewmodel.*
import app.cash.turbine.Turbine

import androidx.core.content.ContextCompat

@ExperimentalCoroutinesApi
class PlayerViewModelTest {

    private lateinit var playerViewModel: PlayerViewModel
    private val mockMusicRepository: MusicRepository = mockk()
    private val mockArtistImageRepository: ArtistImageRepository = mockk(relaxed = true)
    private val mockUserPreferencesRepository: UserPreferencesRepository = mockk(relaxed = true)
    private val mockYoutubeDatastoreRepository: com.unshoo.pixelmusic.data.remote.youtube.DatastoreRepository = mockk(relaxed = true)
    private val mockAiPreferencesRepository: AiPreferencesRepository = mockk(relaxed = true)
    private val mockThemePreferencesRepository: ThemePreferencesRepository = mockk(relaxed = true)
    private val mockAlbumArtThemeDao: AlbumArtThemeDao = mockk(relaxed = true)
    private val mockContext: Context = mockk(relaxed = true)

    // New Mocks
    private val mockSyncManager: SyncManager = mockk(relaxed = true)
    private val mockMusicDao: com.unshoo.pixelmusic.data.database.MusicDao = mockk(relaxed = true)
    private val mockDualPlayerEngine: DualPlayerEngine = mockk(relaxed = true)
    private val mockAppShortcutManager: AppShortcutManager = mockk(relaxed = true)
    private val mockTelegramCacheManager: TelegramCacheManager = mockk(relaxed = true)
    private val mockTelegramCacheManagerProvider: Lazy<TelegramCacheManager> = mockk()
    private val mockTelegramRepository: com.unshoo.pixelmusic.data.telegram.TelegramRepository = mockk(relaxed = true)
    private val mockTelegramRepositoryProvider: dagger.Lazy<com.unshoo.pixelmusic.data.telegram.TelegramRepository> = mockk()
    private val mockListeningStatsTracker: ListeningStatsTracker = mockk(relaxed = true)
    private val mockDailyMixStateHolder: DailyMixStateHolder = mockk(relaxed = true)
    private val mockLyricsStateHolder: LyricsStateHolder = mockk(relaxed = true)
    private val mockCastStateHolder: CastStateHolder = mockk(relaxed = true)
    private val mockQueueStateHolder: QueueStateHolder = mockk(relaxed = true)
    private val mockQueueUndoStateHolder: QueueUndoStateHolder = mockk(relaxed = true)
    private val mockPlaylistDismissUndoStateHolder: PlaylistDismissUndoStateHolder = mockk(relaxed = true)
    private val mockPlaybackStateHolder: PlaybackStateHolder = mockk(relaxed = true)
    private val mockConnectivityStateHolder: ConnectivityStateHolder = mockk(relaxed = true)
    private val mockSleepTimerStateHolder: SleepTimerStateHolder = mockk(relaxed = true)
    private val mockSearchStateHolder: SearchStateHolder = mockk(relaxed = true)
    private val mockAiStateHolder: AiStateHolder = mockk(relaxed = true)
    private val mockLibraryStateHolder: LibraryStateHolder = mockk(relaxed = true)
    private val mockFolderNavigationStateHolder: FolderNavigationStateHolder = mockk(relaxed = true)
    private val mockLibraryTabsStateHolder: LibraryTabsStateHolder = mockk(relaxed = true)
    private val mockMetadataEditStateHolder: MetadataEditStateHolder = mockk(relaxed = true)
    private val mockSongRemovalStateHolder: SongRemovalStateHolder = mockk(relaxed = true)
    private val mockExternalMediaStateHolder: ExternalMediaStateHolder = mockk(relaxed = true)
    private val mockThemeStateHolder: ThemeStateHolder = mockk(relaxed = true)
    private val mockMultiSelectionStateHolder: MultiSelectionStateHolder = mockk(relaxed = true)
    private val mockPlaylistSelectionStateHolder: PlaylistSelectionStateHolder = mockk(relaxed = true)
    private val mockYouTubeLibrarySyncManager: YouTubeLibrarySyncManager = mockk(relaxed = true)
    private lateinit var mockMediaControllerFactory: com.unshoo.pixelmusic.data.media.MediaControllerFactory

    // The player schedules a permanent health check. Run Main work eagerly
    // without advancing virtual time through every future health check.
    private val testDispatcher = UnconfinedTestDispatcher()

    // Test Flows
    private val _allSongsFlow = MutableStateFlow<ImmutableList<Song>>(persistentListOf())
    // Fix: Use ImmutableList for Search Flows as per SearchStateHolder definition
    private val _searchHistoryFlow = MutableStateFlow<ImmutableList<SearchHistoryItem>>(persistentListOf())
    private val _searchResultsFlow = MutableStateFlow<ImmutableList<SearchResultItem>>(persistentListOf())
    private val _selectedSearchFilterFlow = MutableStateFlow(SearchFilterType.ALL)
    private val _castSessionFlow = MutableStateFlow<com.google.android.gms.cast.framework.CastSession?>(null)
    private val _repeatModeFlow = MutableStateFlow(Player.REPEAT_MODE_OFF)
    private val _stablePlayerStateFlow = MutableStateFlow(StablePlayerState(currentSong = null))
    private lateinit var mockController: MediaController
    private val controllerRepeatModeWrites = mutableListOf<Int>()
    private var controllerRepeatMode = Player.REPEAT_MODE_OFF

    @BeforeEach
    fun setUp(@org.junit.jupiter.api.io.TempDir cache: java.io.File) {
        Dispatchers.setMain(testDispatcher)
        MockKAnnotations.init(this)

        every { mockContext.applicationContext } returns mockContext
        every { mockContext.cacheDir } returns cache
        every { mockContext.getSystemService(Context.AUDIO_SERVICE) } returns mockk<android.media.AudioManager>(relaxed = true)
        mockkStatic(ContextCompat::class)
        val directExecutor = java.util.concurrent.Executor { it.run() }
        every { ContextCompat.getMainExecutor(any()) } returns directExecutor
        every { mockTelegramCacheManager.embeddedArtUpdated } returns kotlinx.coroutines.flow.MutableSharedFlow()
        every { mockTelegramCacheManagerProvider.get() } returns mockTelegramCacheManager
        every { mockTelegramRepositoryProvider.get() } returns mockTelegramRepository

        mockkStatic(android.net.Uri::class)
        every { android.net.Uri.parse(any()) } answers {
            val str = firstArg<String>()
            val mockUri = mockk<android.net.Uri>(relaxed = true)
            every { mockUri.toString() } returns str
            every { mockUri.scheme } returns str.substringBefore("://", "")
            every { mockUri.authority } returns str.substringAfter("://", "").substringBefore("/", "")
            mockUri
        }

        // Mock UserPreferences
        coEvery { mockUserPreferencesRepository.favoriteSongIdsFlow } returns flowOf(emptySet())
        coEvery { mockUserPreferencesRepository.songsSortOptionFlow } returns flowOf("SongTitleAZ")
        coEvery { mockUserPreferencesRepository.albumsSortOptionFlow } returns flowOf("AlbumTitleAZ")
        coEvery { mockUserPreferencesRepository.artistsSortOptionFlow } returns flowOf("ArtistNameAZ")
        coEvery { mockUserPreferencesRepository.likedSongsSortOptionFlow } returns flowOf("LikedSongTitleAZ")
        coEvery { mockUserPreferencesRepository.navBarCornerRadiusFlow } returns flowOf(32)
        coEvery { mockUserPreferencesRepository.navBarStyleFlow } returns flowOf("Default")
        coEvery { mockUserPreferencesRepository.libraryNavigationModeFlow } returns flowOf("TabRow")
        coEvery { mockUserPreferencesRepository.carouselStyleFlow } returns flowOf("NoPeek")
        coEvery { mockUserPreferencesRepository.fullPlayerLoadingTweaksFlow } returns flowOf(com.unshoo.pixelmusic.data.preferences.FullPlayerLoadingTweaks())
        coEvery { mockUserPreferencesRepository.tapBackgroundClosesPlayerFlow } returns flowOf(true)
        coEvery { mockUserPreferencesRepository.hapticsEnabledFlow } returns flowOf(true)
        coEvery { mockUserPreferencesRepository.foldersSortOptionFlow } returns flowOf("FolderNameAZ") // Added missing mock
        coEvery { mockUserPreferencesRepository.persistentShuffleEnabledFlow } returns flowOf(false) // Added missing mock
        every { mockUserPreferencesRepository.preferTelegramAlternativeFlow } returns flowOf(false)
        coEvery { mockUserPreferencesRepository.isShuffleOnFlow } returns flowOf(false) // Added missing mock
        every { mockUserPreferencesRepository.repeatModeFlow } returns _repeatModeFlow
        coEvery { mockThemePreferencesRepository.playerThemePreferenceFlow } returns flowOf("Global")
        coEvery { mockAiPreferencesRepository.aiProvider } returns flowOf("GEMINI")
        coEvery { mockAiPreferencesRepository.geminiApiKey } returns flowOf("")
        coEvery { mockAiPreferencesRepository.deepseekApiKey } returns flowOf("")
        every { mockYoutubeDatastoreRepository.settings } returns flowOf(com.unshoo.pixelmusic.data.model.youtube.PixelMusicSettings())

        // Mock StateHolders Flows
        every { mockLibraryStateHolder.allSongs } returns _allSongsFlow
        every { mockLibraryStateHolder.allSongsById } returns MutableStateFlow(emptyMap())
        every { mockLibraryStateHolder.isLoadingLibrary } returns MutableStateFlow(false)
        every { mockLibraryStateHolder.isLoadingCategories } returns MutableStateFlow(false)
        every { mockLibraryStateHolder.genres } returns MutableStateFlow(persistentListOf())
        every { mockLibraryStateHolder.albums } returns MutableStateFlow(persistentListOf())
        every { mockLibraryStateHolder.artists } returns MutableStateFlow(persistentListOf())
        every { mockLibraryStateHolder.musicFolders } returns MutableStateFlow(persistentListOf())
        every { mockLibraryStateHolder.effectiveStorageFilter } returns flowOf(StorageFilter.ALL)
        every { mockLibraryStateHolder.currentSongSortOption } returns MutableStateFlow<SortOption>(SortOption.SongTitleAZ)
        every { mockLibraryStateHolder.currentAlbumSortOption } returns MutableStateFlow<SortOption>(SortOption.AlbumTitleAZ)
        every { mockLibraryStateHolder.currentArtistSortOption } returns MutableStateFlow<SortOption>(SortOption.ArtistNameAZ)
        every { mockLibraryStateHolder.currentFolderSortOption } returns MutableStateFlow<SortOption>(SortOption.FolderNameAZ)
        every { mockLibraryStateHolder.currentFavoriteSortOption } returns MutableStateFlow<SortOption>(SortOption.LikedSongTitleAZ)
        every { mockLibraryStateHolder.currentStorageFilter } returns MutableStateFlow(StorageFilter.ALL)

        every { mockSearchStateHolder.searchHistory } returns _searchHistoryFlow
        every { mockSearchStateHolder.searchResults } returns _searchResultsFlow
        every { mockSearchStateHolder.isSearching } returns MutableStateFlow(false)
        every { mockSearchStateHolder.selectedSearchFilter } returns _selectedSearchFilterFlow
        every { mockSearchStateHolder.loadSearchHistory(any()) } just runs
        every { mockSearchStateHolder.clearSearchHistory() } just runs
        every { mockSearchStateHolder.deleteSearchHistoryItem(any()) } just runs
        every { mockSearchStateHolder.updateSearchFilter(any()) } just runs
        every { mockSearchStateHolder.initialize(any()) } just runs // Added missing initialize mock

        every { mockAiStateHolder.showAiPlaylistSheet } returns MutableStateFlow(false)
        every { mockAiStateHolder.isGeneratingAiPlaylist } returns MutableStateFlow(false)
        every { mockAiStateHolder.aiError } returns MutableStateFlow<String?>(null)
        every { mockAiStateHolder.isGeneratingMetadata } returns MutableStateFlow(false)
        every { mockAiStateHolder.initialize(any(), any(), any(), any(), any(), any()) } just runs
 
        every { mockCastStateHolder.castSession } returns _castSessionFlow
        every { mockCastStateHolder.startDiscovery() } just runs // Added missing mock

        // Connectivity mocks removed as properties differ from expectations
        every { mockConnectivityStateHolder.isOnline } returns MutableStateFlow(true)
        every { mockConnectivityStateHolder.initialize() } just runs
        every { mockConnectivityStateHolder.offlinePlaybackBlocked } returns MutableSharedFlow()

        every { mockPlaybackStateHolder.stablePlayerState } returns _stablePlayerStateFlow
        every { mockPlaybackStateHolder.setMediaController(any()) } just runs // Added missing mock

        every { mockSleepTimerStateHolder.initialize(any(), any(), any(), any(), any()) } just runs // Added missing mock
        every { mockLibraryStateHolder.initialize(any()) } just runs // Added missing mock
        
        // Mock MusicRepository Basic Returns
        every { mockMusicRepository.getSong(any()) } returns flowOf(null)
        every { mockMusicRepository.getPaginatedSongs(any(), any()) } returns flowOf(androidx.paging.PagingData.empty())
        every { mockMusicRepository.getPaginatedFavoriteSongs(any(), any()) } returns flowOf(androidx.paging.PagingData.empty())
        every { mockMusicRepository.getAudioFiles() } returns flowOf(emptyList())
        every { mockMusicRepository.getDistinctAlbumArtSongs() } returns flowOf(emptyList())
        every { mockMusicRepository.getHomeMixPreviewSongs(any()) } returns flowOf(emptyList())
        every { mockMusicRepository.getRecentlyAddedSongs(any()) } returns flowOf(emptyList())
        every { mockMusicRepository.getSongCountFlow() } returns flowOf(0)
        every { mockMusicRepository.getCloudSongCountFlow() } returns flowOf(0)
        every { mockMusicRepository.searchSongs(any(), any()) } returns flowOf(emptyList())
        every { mockMusicRepository.getMusicByGenre(any()) } returns flowOf(emptyList())
        coEvery { mockMusicRepository.getFavoriteSongIdsOnce() } returns emptySet()
        every { mockMusicRepository.getFavoriteSongIdsFlow() } returns flowOf(emptySet())
        coEvery { mockMusicRepository.getAllSongsOnce() } returns emptyList()
        coEvery { mockMusicRepository.getFavoriteSongsOnce(any()) } returns emptyList()
        coEvery { mockMusicRepository.getFirstPlayableSong() } returns null
        coEvery { mockMusicRepository.getRandomSongs(any()) } returns emptyList()
        coEvery { mockMusicRepository.getSongIdsSorted(any(), any()) } returns emptyList()
        coEvery { mockMusicRepository.getFavoriteSongIdsSorted(any(), any()) } returns emptyList()
        coEvery { mockMusicRepository.getSongsByIdsOnce(any()) } returns emptyList()

        every { mockMusicRepository.telegramRepository } returns mockTelegramRepository
        every { mockTelegramRepository.downloadCompleted } returns MutableSharedFlow<Int>()
        every { mockLyricsStateHolder.songUpdates } returns MutableSharedFlow()

        // Initialize PlayerViewModel
        val sessionToken = mockk<SessionToken>(relaxed = true)
        mockMediaControllerFactory = mockk(relaxed = true)
        
        // Mock ListenableFuture for MediaController creation
        mockController = mockk(relaxed = true)
        every { mockController.isConnected } returns true
        every { mockController.currentMediaItem } returns null
        every { mockDualPlayerEngine.masterPlayer.currentMediaItem } returns null
        every { mockController.repeatMode } answers { controllerRepeatMode }
        every { mockController.repeatMode = any() } answers {
            controllerRepeatMode = firstArg()
            controllerRepeatModeWrites += controllerRepeatMode
        }
        val mockFuture = mockk<ListenableFuture<MediaController>>(relaxed = true)
        every { mockFuture.get() } returns mockController
        every { mockFuture.addListener(any(), any()) } answers {
            val runnable = firstArg<Runnable>()
            runnable.run()
        }
        every { mockMediaControllerFactory.create(any(), any(), any()) } returns mockFuture
        
        // Ensure manual executor for main thread to prevent RejectedExecutionException
        // We already mocked ContextCompat.getMainExecutor above.
        
        playerViewModel = PlayerViewModel(
            mockContext,
            mockMusicRepository,
            mockk(relaxed = true), // SpotifyAccountRepository
            mockk(relaxed = true), // SpotifyQueueSeedManager
            mockArtistImageRepository,
            mockUserPreferencesRepository,
            mockYoutubeDatastoreRepository,
            mockAiPreferencesRepository,
            mockThemePreferencesRepository,
            mockAlbumArtThemeDao,
            mockSyncManager,
            mockMusicDao,
            mockYouTubeLibrarySyncManager,
            mockDualPlayerEngine,
            mockAppShortcutManager,
            mockTelegramCacheManagerProvider,
            mockTelegramRepositoryProvider,
            mockListeningStatsTracker,
            mockDailyMixStateHolder,
            mockLyricsStateHolder,
            mockCastStateHolder,
            mockQueueStateHolder,
            mockQueueUndoStateHolder,
            mockPlaylistDismissUndoStateHolder,
            mockPlaybackStateHolder,
            mockConnectivityStateHolder,
            mockSleepTimerStateHolder,
            mockSearchStateHolder,
            mockAiStateHolder,
            mockLibraryStateHolder,
            mockFolderNavigationStateHolder,
            mockLibraryTabsStateHolder,
            mockMetadataEditStateHolder,
            mockSongRemovalStateHolder,
            mockExternalMediaStateHolder,
            mockThemeStateHolder,
            mockMultiSelectionStateHolder,
            mockPlaylistSelectionStateHolder,
            sessionToken,
            mockMediaControllerFactory
        )
    }

    @AfterEach
    fun tearDown() {
        try {
            // Queue preparation can still be returning from IO when a verification succeeds.
            if (::playerViewModel.isInitialized) runBlocking {
                withTimeout(5_000) { playerViewModel.viewModelScope.coroutineContext.job.cancelAndJoin() }
            }
        } finally {
            Dispatchers.resetMain()
            unmockkAll()
        }
    }

    @Nested
    @DisplayName("GetSongUrisForGenre Tests")
    inner class GetSongUrisForGenreTests {

        private val song1 = Song(id = "1", title = "Song 1", artist = "Artist A", genre = "Rock", albumArtUriString = "rock_cover1.png", artistId = 1L, albumId = 1L, contentUriString = "content://dummy/1", duration = 180000L, bitrate = null, sampleRate = null, album = "Album", path = "path", mimeType = "audio/mpeg")
        private val song2 = Song(id = "2", title = "Song 2", artist = "Artist B", genre = "Pop", albumArtUriString = "pop_cover1.png", artistId = 2L, albumId = 2L, contentUriString = "content://dummy/2", duration = 200000L, bitrate = null, sampleRate = null, album = "Album", path = "path", mimeType = "audio/mpeg")
        private val song3 = Song(id = "3", title = "Song 3", artist = "Artist A", genre = "Rock", albumArtUriString = "rock_cover2.png", artistId = 3L, albumId = 3L, contentUriString = "content://dummy/3", duration = 190000L, bitrate = null, sampleRate = null, album = "Album", path = "path", mimeType = "audio/mpeg")
        private val song4 = Song(id = "4", title = "Song 4", artist = "Artist C", genre = "Jazz", albumArtUriString = "jazz_cover1.png", artistId = 4L, albumId = 4L, contentUriString = "content://dummy/4", duration = 210000L, bitrate = null, sampleRate = null, album = "Album", path = "path", mimeType = "audio/mpeg")
        private val song5 = Song(id = "5", title = "Song 5", artist = "Artist A", genre = "Rock", albumArtUriString = "rock_cover3.png", artistId = 5L, albumId = 5L, contentUriString = "content://dummy/5", duration = 220000L, bitrate = null, sampleRate = null, album = "Album", path = "path", mimeType = "audio/mpeg")
        private val song6 = Song(id = "6", title = "Song 6", artist = "Artist A", genre = "Rock", albumArtUriString = "rock_cover4.png", artistId = 6L, albumId = 6L, contentUriString = "content://dummy/6", duration = 230000L, bitrate = null, sampleRate = null, album = "Album", path = "path", mimeType = "audio/mpeg")
        private val song7 = Song(id = "7", title = "Song 7", artist = "Artist A", genre = "Rock", albumArtUriString = "rock_cover5.png", artistId = 7L, albumId = 7L, contentUriString = "content://dummy/7", duration = 240000L, bitrate = null, sampleRate = null, album = "Album", path = "path", mimeType = "audio/mpeg")
        private val song8 = Song(id = "8", title = "Song 8", artist = "Artist A", genre = "Rock", albumArtUriString = "", artistId = 8L, albumId = 8L, contentUriString = "content://dummy/8", duration = 250000L, bitrate = null, sampleRate = null, album = "Album", path = "path", mimeType = "audio/mpeg") // Empty cover
        private val song9 = Song(id = "9", title = "Song 9", artist = "Artist D", genre = null, albumArtUriString = "null_genre_cover.png", artistId = 9L, albumId = 9L, contentUriString = "content://dummy/9", duration = 260000L, bitrate = null, sampleRate = null, album = "Album", path = "path", mimeType = "audio/mpeg") // Null genre

        private fun setupViewModelWithSongs(songs: List<Song>) {
            _allSongsFlow.value = songs.toImmutableList()
            
            // Still mock repository for getMusicByGenre calls
            val genreSlot = slot<String>()
            every { mockMusicRepository.getMusicByGenre(capture(genreSlot)) } answers {
                val genre = genreSlot.captured
                val filtered = songs.filter { it.genre.equals(genre, ignoreCase = true) }
                flowOf(filtered)
            }
        }

        @Test
        fun `single song with genre returns its cover`() = runBlocking {
            val testSongs = listOf(song1)
            setupViewModelWithSongs(testSongs)

            val uris = playerViewModel.getSongUrisForGenre("Rock").first()
            assertEquals(listOf("rock_cover1.png"), uris)
        }

        @Test
        fun `multiple songs with same genre return all covers`() = runBlocking {
            val testSongs = listOf(song1, song3)
            setupViewModelWithSongs(testSongs)

            val uris = playerViewModel.getSongUrisForGenre("Rock").first()
            assertEquals(listOf("rock_cover1.png", "rock_cover2.png"), uris)
        }

        @Test
        fun `no songs with genre returns empty list`() = runBlocking {
            val testSongs = listOf(song2, song4) // Pop and Jazz
            setupViewModelWithSongs(testSongs)

            val uris = playerViewModel.getSongUrisForGenre("Rock").first()
            assertTrue(uris.isEmpty())
        }
        
        @Test
        fun `genre with more than 3 songs returns first 4 valid covers`() = runBlocking {
             // song1, song3, song5, song6, song7 are all Rock (5 songs)
            val testSongs = listOf(song1, song3, song5, song6, song7)
            setupViewModelWithSongs(testSongs)

            val uris = playerViewModel.getSongUrisForGenre("Rock").first()
            assertEquals(4, uris.size)
            assertEquals(listOf("rock_cover1.png", "rock_cover2.png", "rock_cover3.png", "rock_cover4.png"), uris)
        }

        @Test
        fun `songs with blank album art are ignored`() = runBlocking {
            val testSongs = listOf(song1, song8) // song8 has empty cover
            setupViewModelWithSongs(testSongs)

            val uris = playerViewModel.getSongUrisForGenre("Rock").first()
            assertEquals(listOf("rock_cover1.png"), uris) // Only song1's cover
        }

        @Test
        fun `empty allSongs list returns empty list for any genre`() = runBlocking {
            setupViewModelWithSongs(emptyList())

            val uris = playerViewModel.getSongUrisForGenre("Rock").first()
            assertTrue(uris.isEmpty())
        }

        @Test
        fun `case insensitive genre matching`() = runBlocking {
            val testSongs = listOf(song1, song3)
            setupViewModelWithSongs(testSongs)

            val uris = playerViewModel.getSongUrisForGenre("rOcK").first()
            assertEquals(listOf("rock_cover1.png", "rock_cover2.png"), uris)
        }

        @Test
        fun `genre not found among songs with null genres`() = runBlocking {
            val testSongs = listOf(song9) // song9 has null genre
            setupViewModelWithSongs(testSongs)

            val uris = playerViewModel.getSongUrisForGenre("Rock").first()
            assertTrue(uris.isEmpty())
        }
         @Test
        fun `songs with null genre do not match specific genre query`() = runBlocking {
            val testSongs = listOf(song1, song9)
            setupViewModelWithSongs(testSongs)

            val uris = playerViewModel.getSongUrisForGenre("Rock").first()
            assertEquals(listOf("rock_cover1.png"), uris)
        }
    }

    @Test
    fun `repeat preference changes after startup are not pushed back into controller`() = runBlocking {
        controllerRepeatModeWrites.clear()

        _repeatModeFlow.value = Player.REPEAT_MODE_ONE

        assertTrue(controllerRepeatModeWrites.isEmpty())
        assertEquals(Player.REPEAT_MODE_OFF, controllerRepeatMode)
    }

    @Test
    fun `album navigation from player accepts synthetic negative album ids`() = runBlocking {
        playerViewModel.albumNavigationRequests.test {
            playerViewModel.triggerAlbumNavigationFromPlayer(-42L)

            assertEquals("-42", awaitItem())
            cancelAndConsumeRemainingEvents()
        }
    }

    @Test
    fun `album navigation from player still ignores sentinel album id`() = runBlocking {
        playerViewModel.albumNavigationRequests.test {
            playerViewModel.triggerAlbumNavigationFromPlayer(-1L)

            expectNoEvents()
        }
    }

    @Nested
    @DisplayName("Shuffle Functionality")
    inner class ShuffleFunctionalityTests {

        private val song1 = Song(id = "1", title = "Song 1", artist = "Artist A", genre = "Rock", albumArtUriString = "cover1.png", artistId = 1L, albumId = 1L, contentUriString = "content://dummy/1", duration = 180000L, bitrate = null, sampleRate = null, album = "Album", path = "path", mimeType = "audio/mpeg")
        private val song2 = Song(id = "2", title = "Song 2", artist = "Artist B", genre = "Pop", albumArtUriString = "cover2.png", artistId = 2L, albumId = 2L, contentUriString = "content://dummy/2", duration = 200000L, bitrate = null, sampleRate = null, album = "Album", path = "path", mimeType = "audio/mpeg")
        private val song3 = Song(id = "3", title = "Song 3", artist = "Artist C", genre = "Jazz", albumArtUriString = "cover3.png", artistId = 3L, albumId = 3L, contentUriString = "content://dummy/3", duration = 210000L, bitrate = null, sampleRate = null, album = "Album", path = "path", mimeType = "audio/mpeg")

        private fun stubShuffledPlayback(
            songs: List<Song>,
            queueName: String,
            startSong: Song = songs.first()
        ) {
            coEvery {
                mockQueueStateHolder.prepareShuffledQueueSuspending(songs, true)
            } returns Pair(songs, startSong)

            mockkObject(MediaItemBuilder)
            every { MediaItemBuilder.build(any()) } returns MediaItem.Builder()
                .setMediaId("test")
                .setUri("file:///tmp/test.mp3")
                .build()
            val mockedPlaybackUri = mockk<android.net.Uri>(relaxed = true)
            every { mockedPlaybackUri.scheme } returns "file"
            every { MediaItemBuilder.playbackUri(any<Song>()) } returns mockedPlaybackUri
        }

        private fun stubLibrarySelection(songs: List<Song>) {
            coEvery { mockMusicRepository.getSongIdsSorted(SortOption.SongTitleAZ, StorageFilter.ALL) } returns
                songs.map { it.id.toLong() }
            every { mockLibraryStateHolder.allSongsById } returns MutableStateFlow(songs.associateBy { it.id })
        }

        @Test
        fun librarySelectionUsesOnlyFilteredIdsInOrder() = runBlocking {
            // The shared lookup also contains history, and may lack some library rows.
            stubLibrarySelection(listOf(song3, song1))
            every { mockLibraryStateHolder.allSongsById } returns
                MutableStateFlow(listOf(song1, song2).associateBy { it.id })
            coEvery { mockMusicRepository.getSongsByIdsOnce(listOf(song3.id)) } returns listOf(song3)

            assertEquals(listOf(song3, song1), playerViewModel.getSongsForCurrentLibrarySelection())
            stubLibrarySelection(emptyList())
            assertTrue(playerViewModel.getSongsForCurrentLibrarySelection().isEmpty())
        }

        @Test
        fun `shuffleAllSongs uses the full sorted library at index zero`() = runBlocking {
            val randomSongs = List(640) { index -> song2.copy(id = (index + 1).toString()) }
            stubLibrarySelection(randomSongs)
            stubShuffledPlayback(randomSongs, "All Songs (Shuffled)", startSong = randomSongs.first())

            playerViewModel.shuffleAllSongs()

            coVerify(timeout = 5_000) { mockMusicRepository.getSongIdsSorted(SortOption.SongTitleAZ, StorageFilter.ALL) }
            coVerify(timeout = 5_000) {
                mockQueueStateHolder.prepareShuffledQueueSuspending(
                    randomSongs,
                    true
                )
            }
        }

        @Test
        fun `playRandomSong calls prepareShuffledQueue with startAtZero`() = runBlocking {
            val randomSongs = listOf(song3, song1, song2)
            stubLibrarySelection(randomSongs)
            stubShuffledPlayback(randomSongs, "All Songs (Shuffled)", startSong = song3)

            playerViewModel.playRandomSong()

            coVerify(timeout = 5_000) {
                mockQueueStateHolder.prepareShuffledQueueSuspending(
                    randomSongs,
                    true
                )
            }
        }

        @Test
        fun `shuffleFavoriteSongs calls prepareShuffledQueue with startAtZero`() = runBlocking {
            val favoriteSongs = listOf(song1, song3)
            coEvery { mockMusicRepository.getFavoriteSongIdsSorted(SortOption.LikedSongTitleAZ, StorageFilter.ALL) } returns listOf(1L, 3L)
            every { mockLibraryStateHolder.allSongsById } returns MutableStateFlow(favoriteSongs.associateBy { it.id })
            stubShuffledPlayback(favoriteSongs, "Liked Songs (Shuffled)", startSong = song1)

            playerViewModel.shuffleFavoriteSongs()

            coVerify(timeout = 5_000) { mockMusicRepository.getFavoriteSongIdsSorted(SortOption.LikedSongTitleAZ, StorageFilter.ALL) }
            coVerify(timeout = 5_000) {
                mockQueueStateHolder.prepareShuffledQueueSuspending(
                    favoriteSongs,
                    true
                )
            }
        }

        @Test
        fun `shuffleRandomAlbum calls prepareShuffledQueue with startAtZero`() = runBlocking {
            val album = Album(
                id = 77L,
                title = "Album Roulette",
                artist = "Artist A",
                year = 2024,
                dateAdded = 0L,
                albumArtUriString = null,
                songCount = 3
            )
            every { mockLibraryStateHolder.albums } returns MutableStateFlow(persistentListOf(album))
            every { mockMusicRepository.getSongsForAlbum(album.id) } returns flowOf(listOf(song1, song2, song3))
            stubShuffledPlayback(listOf(song1, song2, song3), album.title, startSong = song2)

            playerViewModel.shuffleRandomAlbum()

            coVerify(timeout = 5_000) {
                mockQueueStateHolder.prepareShuffledQueueSuspending(
                    listOf(song1, song2, song3),
                    true
                )
            }
        }

        @Test
        fun `shuffleRandomArtist calls prepareShuffledQueue with startAtZero`() = runBlocking {
            val artist = Artist(id = 88L, name = "Artist Roulette", songCount = 3)
            every { mockLibraryStateHolder.artists } returns MutableStateFlow(persistentListOf(artist))
            every { mockMusicRepository.getSongsForArtist(artist.id) } returns flowOf(listOf(song3, song2, song1))
            stubShuffledPlayback(listOf(song3, song2, song1), artist.name, startSong = song3)

            playerViewModel.shuffleRandomArtist()

            coVerify(timeout = 5_000) {
                mockQueueStateHolder.prepareShuffledQueueSuspending(
                    listOf(song3, song2, song1),
                    true
                )
            }
        }

        @Test
        fun `triggerShuffleAllFromTile uses startAtZero when library is already loaded`() = runBlocking {
            val songs = listOf(song1, song2, song3)
            _allSongsFlow.value = songs.toImmutableList()
            stubLibrarySelection(songs)
            stubShuffledPlayback(songs, "All Songs (Shuffled)", startSong = song1)

            playerViewModel.triggerShuffleAllFromTile()

            coVerify(timeout = 5_000) {
                mockQueueStateHolder.prepareShuffledQueueSuspending(
                    songs,
                    true
                )
            }
        }
    }

    @Nested
    @DisplayName("Search History")
    inner class SearchHistoryTests {

        @Test
        fun `test_loadSearchHistory_updatesUiState`() = runBlocking {
            val historyItems = listOf(SearchHistoryItem(query = "q1", timestamp = 1L))
             // Mock the SearchStateHolder's loadSearchHistory to update the flow
            every { mockSearchStateHolder.loadSearchHistory(any()) } answers {
                _searchHistoryFlow.value = historyItems.toImmutableList()
            }

            playerViewModel.playerUiState.test {
                // Skip initial state from init
                val initialState = awaitItem()
                if (initialState.searchHistory == historyItems) {
                    cancelAndConsumeRemainingEvents()
                    return@test
                }

                playerViewModel.loadSearchHistory()
                
                val currentItem = awaitItem()
                assertEquals(historyItems, currentItem.searchHistory)
                cancelAndConsumeRemainingEvents()
            }
        }


        @Test
        fun `test_clearSearchHistory_callsRepository_andUpdatesUiState`() = runBlocking {
            // Initialize with some history
            val initialHistory = listOf(SearchHistoryItem(query = "q1", timestamp = 1L))
            _searchHistoryFlow.value = initialHistory.toImmutableList()
            
            // Mock clear behavior
            every { mockSearchStateHolder.clearSearchHistory() } answers {
                _searchHistoryFlow.value = persistentListOf()
            }

            playerViewModel.playerUiState.test {
               // Await initial state with history
               var state = awaitItem()
               while (state.searchHistory != initialHistory) {
                   state = awaitItem()
               }

                playerViewModel.clearSearchHistory()

                var emitted = awaitItem()
                while (emitted.searchHistory.isNotEmpty()) {
                    emitted = awaitItem()
                }
                assertTrue(emitted.searchHistory.isEmpty())
                verify { mockSearchStateHolder.clearSearchHistory() }
                cancelAndConsumeRemainingEvents()
            }
        }

        @Test
        fun `test_deleteSearchHistoryItem_callsRepository_andRefreshesHistory`() = runBlocking {
            val queryToDelete = "delete me"
            val keepQuery = "keep me"
            val initialHistory = listOf(SearchHistoryItem(query = queryToDelete, timestamp = 1L), SearchHistoryItem(query = keepQuery, timestamp = 2L))
            val finalHistory = listOf(SearchHistoryItem(query = keepQuery, timestamp = 2L))

            // Initial state
            _searchHistoryFlow.value = initialHistory.toImmutableList()
            
            // Mock delete behavior
            every { mockSearchStateHolder.deleteSearchHistoryItem(queryToDelete) } answers {
                _searchHistoryFlow.value = finalHistory.toImmutableList()
            }

            playerViewModel.playerUiState.test {
                // Await initial state
               var state = awaitItem()
               while (state.searchHistory != initialHistory) {
                   state = awaitItem()
               }

                playerViewModel.deleteSearchHistoryItem(queryToDelete)

                var emitted = awaitItem()
                while (emitted.searchHistory != finalHistory) {
                    emitted = awaitItem()
                }
                assertEquals(finalHistory, emitted.searchHistory)
                
                cancelAndConsumeRemainingEvents()
            }
        }
        
        @Test
        fun `test_updateSearchFilter_updatesUiState`() = runBlocking {
             val newFilter = SearchFilterType.ARTISTS
             
             // Mock update behavior
             coEvery { mockSearchStateHolder.updateSearchFilter(newFilter) } answers {
                 _selectedSearchFilterFlow.value = newFilter
             }

            playerViewModel.playerUiState.test {
                skipItems(1) // Skip initial

                playerViewModel.updateSearchFilter(newFilter)
                
                val emittedItem = awaitItem()
                assertEquals(newFilter, emittedItem.selectedSearchFilter)
                cancelAndConsumeRemainingEvents()
            }
        }
    }

    private fun PlayerViewModel.updateAllSongs(songs: List<Song>) {
        // Correctly update the flow that PlayerViewModel collects
        _allSongsFlow.value = songs.toImmutableList()
    }

    @Nested
    @DisplayName("Lyrics Pre-caching Tests")
    inner class LyricsPreCachingTests {
        private val song1 = Song(id = "1", title = "Song 1", artist = "Artist A", genre = "Rock", albumArtUriString = "cover1.png", artistId = 1L, albumId = 1L, contentUriString = "content://dummy/1", duration = 180000L, bitrate = null, sampleRate = null, album = "Album", path = "path", mimeType = "audio/mpeg")
        private val song2 = Song(id = "2", title = "Song 2", artist = "Artist B", genre = "Pop", albumArtUriString = "cover2.png", artistId = 2L, albumId = 2L, contentUriString = "content://dummy/2", duration = 200000L, bitrate = null, sampleRate = null, album = "Album", path = "path", mimeType = "audio/mpeg")
        private val song3 = Song(id = "3", title = "Song 3", artist = "Artist C", genre = "Jazz", albumArtUriString = "cover3.png", artistId = 3L, albumId = 3L, contentUriString = "content://dummy/3", duration = 210000L, bitrate = null, sampleRate = null, album = "Album", path = "path", mimeType = "audio/mpeg")

        @Test
        fun `when queue is set, lyrics for next 2 songs are cached`() = runBlocking {
            mockkObject(MediaItemBuilder)
            every { MediaItemBuilder.build(any()) } returns MediaItem.Builder()
                .setMediaId("test")
                .setUri("file:///tmp/test.mp3")
                .build()
            val mockedPlaybackUri = mockk<android.net.Uri>(relaxed = true)
            every { mockedPlaybackUri.scheme } returns "file"
            every { MediaItemBuilder.playbackUri(any<Song>()) } returns mockedPlaybackUri

            coEvery { mockMusicRepository.getLyrics(any(), any(), any()) } returns null
            every { mockMusicRepository.getSong("1") } returns flowOf(song1)
            every { mockMusicRepository.getSong("2") } returns flowOf(song2)
            every { mockMusicRepository.getSong("3") } returns flowOf(song3)
            
            // Set current index in stable player state to 0
            _stablePlayerStateFlow.value = StablePlayerState(
                currentSong = song1,
                currentMediaItemIndex = 0
            )
            
            val testSongs = listOf(song1, song2, song3)
            playerViewModel.playSongs(testSongs, song1, "Test Queue")

            coVerify(atLeast = 1, timeout = 5_000) {
                mockMusicRepository.getLyrics(song2, any(), false) 
            }
            coVerify(atLeast = 1, timeout = 5_000) {
                mockMusicRepository.getLyrics(song3, any(), false) 
            }
        }
    }
}

