package com.unshoo.pixelmusic.presentation.viewmodel

import android.content.Context
import com.unshoo.pixelmusic.data.model.SearchFilterType
import com.unshoo.pixelmusic.data.model.SearchResultItem
import com.unshoo.pixelmusic.data.preferences.SearchSource
import com.unshoo.pixelmusic.data.preferences.UserPreferencesRepository
import com.unshoo.pixelmusic.data.model.Song
import com.unshoo.pixelmusic.data.remote.saavn.SaavnSong
import com.unshoo.pixelmusic.data.remote.youtube.YouTubeMusicSearch
import com.unshoo.pixelmusic.data.remote.youtube.YouTubeMusicSearch.ContentRules
import com.unshoo.pixelmusic.data.repository.MusicRepository
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import unshoo.ianshulyadav.pixelmusic.innertube.models.Artist as YtArtist
import unshoo.ianshulyadav.pixelmusic.innertube.models.ArtistItem as YtArtistItem
import unshoo.ianshulyadav.pixelmusic.innertube.models.PlaylistItem as YtPlaylistItem
import unshoo.ianshulyadav.pixelmusic.innertube.models.SearchSuggestions
import unshoo.ianshulyadav.pixelmusic.innertube.models.YTItem
import unshoo.ianshulyadav.pixelmusic.innertube.pages.PlaylistPage
import unshoo.ianshulyadav.pixelmusic.innertube.models.SongItem as YtSongItem

@OptIn(ExperimentalCoroutinesApi::class)
class SearchStateHolderTest {

    private lateinit var appContext: Context
    private lateinit var prefs: UserPreferencesRepository
    private lateinit var musicRepository: MusicRepository
    private lateinit var localModeFlow: MutableStateFlow<Boolean>
    private lateinit var searchSourceFlow: MutableStateFlow<SearchSource>
    private lateinit var pureYtMusicFlow: MutableStateFlow<Boolean>
    private lateinit var hideVideoFlow: MutableStateFlow<Boolean>
    private lateinit var blockedWords: MutableStateFlow<List<String>>

    @BeforeEach
    fun setup() {
        appContext = mockk(relaxed = true)
        prefs = mockk(relaxed = true)
        musicRepository = mockk(relaxed = true)

        localModeFlow = MutableStateFlow(false)
        searchSourceFlow = MutableStateFlow(SearchSource.ONLINE)
        pureYtMusicFlow = MutableStateFlow(false)
        hideVideoFlow = MutableStateFlow(false)
        blockedWords = MutableStateFlow(emptyList())

        every { prefs.localModeEnabledFlow } returns localModeFlow
        every { prefs.searchSourceFlow } returns searchSourceFlow
        every { prefs.pureYtMusicOnlyFlow } returns pureYtMusicFlow
        every { prefs.hideVideoFlow } returns hideVideoFlow
        every { prefs.hideExplicitFlow } returns flowOf(false)
        every { prefs.filterKeywordsFlow } returns blockedWords
        coEvery { musicRepository.searchAllOnce(any(), any()) } returns emptyList()
    }

    private fun song(id: String, title: String, artist: String) = YtSongItem(
        id = id,
        title = title,
        artists = listOf(YtArtist(artist, "UC_$id")),
        thumbnail = "https://example.com/$id.jpg",
    )

    private fun page(vararg items: YTItem) = YouTubeMusicSearch.Page(items.toList(), emptyList())

    @Test
    fun `active All search refreshes when Pure YT Music and blocked words change`() {
        val dispatcher = StandardTestDispatcher()
        val scope = TestScope(dispatcher)
        val remote = FakeRemoteDataSource(firstPageHandler = { _, _ ->
            Result.success(
                page(
                    song("video", "Official Music Video", "Artist"),
                    song("blocked_artist", "Original", "Studio Tribute"),
                    song("clean", "Studio version", "Artist"),
                )
            )
        })
        val holder = SearchStateHolder(appContext, prefs, musicRepository, remote, ioDispatcher = dispatcher)
        holder.initialize(scope)
        holder.performSearch("studio")
        scope.advanceUntilIdle()
        assertEquals(3, holder.searchResults.value.size)

        pureYtMusicFlow.value = true
        blockedWords.value = listOf("TRIBUTE")
        scope.advanceUntilIdle()
        assertEquals(listOf("Studio version"), holder.searchResults.value.map { (it as SearchResultItem.SongItem).song.title })
    }

    @Test
    fun `Songs pagination uses the first page content rules`() {
        val dispatcher = StandardTestDispatcher()
        val scope = TestScope(dispatcher)
        pureYtMusicFlow.value = true
        blockedWords.value = listOf("tribute")
        val remote = FakeRemoteDataSource(
            firstPageHandler = { _, _ ->
                Result.success(YouTubeMusicSearch.Page(listOf(song("first", "Track one", "Artist")), listOf("next")))
            },
            nextPageHandler = {
                page(
                    song("video", "Official Music Video", "Artist"),
                    song("blocked", "Tribute", "Artist"),
                    song("next", "Track two", "Artist"),
                )
            },
        )
        val holder = SearchStateHolder(appContext, prefs, musicRepository, remote, ioDispatcher = dispatcher)
        holder.initialize(scope)
        holder.updateSearchFilter(SearchFilterType.SONGS)
        holder.performSearch("track")
        scope.advanceUntilIdle()
        holder.loadMoreSearch()
        scope.advanceUntilIdle()

        assertEquals(listOf("Track one", "Track two"), holder.searchResults.value.map { (it as SearchResultItem.SongItem).song.title })
    }

    @Test
    fun `ALL search shows artists and songs from the YouTube Music page`() {
        val dispatcher = StandardTestDispatcher()
        val scope = TestScope(dispatcher)
        val fakeRemote = FakeRemoteDataSource(
            firstPageHandler = { _, _ ->
                Result.success(
                    page(
                        YtArtistItem(
                            id = "UC_arijit",
                            title = "Arijit Singh",
                            thumbnail = "https://example.com/arijit.jpg",
                            shuffleEndpoint = null,
                            radioEndpoint = null,
                        ),
                        song("vid_tum_hi_ho", "Tum Hi Ho", "Arijit Singh"),
                    )
                )
            }
        )

        val holder = SearchStateHolder(appContext, prefs, musicRepository, fakeRemote, debounceMs = 300L, ioDispatcher = dispatcher)
        holder.initialize(scope)

        holder.performSearch("Arijit Singh")
        scope.advanceUntilIdle()

        val results = holder.searchResults.value
        assertFalse(holder.isSearching.value)
        assertTrue(results.any { it is SearchResultItem.ArtistItem && it.artist.name == "Arijit Singh" })
        assertTrue(results.any { it is SearchResultItem.SongItem && it.song.title == "Tum Hi Ho" })
    }

    @Test
    fun `failed YouTube Music search does not substitute library matches`() {
        val dispatcher = StandardTestDispatcher()
        val scope = TestScope(dispatcher)
        val librarySong = Song.emptySong().copy(id = "local_1", title = "Tum Hi Ho", artist = "Arijit Singh")
        coEvery { musicRepository.searchAllOnce("tum hi ho", any()) } returns listOf(SearchResultItem.SongItem(librarySong))
        val fakeRemote = FakeRemoteDataSource(
            firstPageHandler = { _, _ -> Result.failure(IllegalStateException("offline")) },
            suggestionsHandler = { Result.failure(IllegalStateException("offline")) },
        )

        val holder = SearchStateHolder(appContext, prefs, musicRepository, fakeRemote, debounceMs = 300L, ioDispatcher = dispatcher)
        holder.initialize(scope)

        holder.performSearch("tum hi ho")
        scope.advanceUntilIdle()

        assertFalse(holder.isSearching.value)
        assertTrue(holder.searchResults.value.isEmpty())
    }

    @Test
    fun `empty YouTube Music search does not submit or display autocomplete suggestions`() {
        val dispatcher = StandardTestDispatcher()
        val scope = TestScope(dispatcher)
        val fakeRemote = FakeRemoteDataSource(
            firstPageHandler = { query, _ ->
                if (query.equals("Blinding Lights", ignoreCase = true)) {
                    Result.success(page(song("vid_blinding", "Blinding Lights", "The Weeknd")))
                } else {
                    Result.success(page())
                }
            },
            suggestionsHandler = {
                Result.success(
                    SearchSuggestions(
                        queries = listOf("Blinding Lights"),
                        recommendedItems = listOf(song("recommended", "Blinding Lights", "The Weeknd")),
                    )
                )
            }
        )

        val holder = SearchStateHolder(appContext, prefs, musicRepository, fakeRemote, debounceMs = 300L, ioDispatcher = dispatcher)
        holder.initialize(scope)

        holder.performSearch("blnding lihgts")
        scope.advanceUntilIdle()

        assertTrue(holder.searchResults.value.isEmpty())
        assertEquals(1, fakeRemote.firstPageCalls)
    }

    @Test
    fun `performSearch sets isSearching immediately during debounce so empty state does not flash`() {
        val dispatcher = StandardTestDispatcher()
        val scope = TestScope(dispatcher)
        val fakeRemote = FakeRemoteDataSource(
            firstPageHandler = { _, _ -> Result.success(page(song("vid_1", "Starboy", "The Weeknd"))) }
        )

        val holder = SearchStateHolder(appContext, prefs, musicRepository, fakeRemote, debounceMs = 300L, ioDispatcher = dispatcher)
        holder.initialize(scope)

        holder.performSearch("starboy")
        assertTrue(holder.isSearching.value)

        scope.advanceTimeBy(150L)
        scope.runCurrent()
        assertTrue(holder.isSearching.value)
        assertEquals(0, fakeRemote.firstPageCalls)

        scope.advanceUntilIdle()
        assertFalse(holder.isSearching.value)
        assertEquals(1, fakeRemote.firstPageCalls)
        assertEquals(1, holder.searchResults.value.size)
    }

    @Test
    fun `cached search result is preserved without wiping results on subsequent query return`() {
        val dispatcher = StandardTestDispatcher()
        val scope = TestScope(dispatcher)
        var shouldFail = false
        val fakeRemote = FakeRemoteDataSource(
            firstPageHandler = { _, _ ->
                if (shouldFail) {
                    Result.failure(RuntimeException("network down"))
                } else {
                    Result.success(page(song("vid_1", "Creepin", "Metro Boomin")))
                }
            }
        )

        val holder = SearchStateHolder(appContext, prefs, musicRepository, fakeRemote, debounceMs = 300L, ioDispatcher = dispatcher)
        holder.initialize(scope)

        holder.performSearch("creepin")
        scope.advanceUntilIdle()
        assertEquals(1, holder.searchResults.value.size)

        holder.performSearch("")
        scope.advanceUntilIdle()
        assertEquals(0, holder.searchResults.value.size)

        shouldFail = true
        holder.performSearch("creepin")
        scope.advanceUntilIdle()
        assertEquals(1, holder.searchResults.value.size)
        assertFalse(holder.isSearching.value)
    }

    private fun ytPlaylist(id: String, title: String, author: String, songCountText: String?) = YtPlaylistItem(
        id = id,
        title = title,
        author = YtArtist(author, null),
        songCountText = songCountText,
        thumbnail = "https://example.com/$id.jpg",
        playEndpoint = null,
        shuffleEndpoint = null,
        radioEndpoint = null,
    )

    @Test
    fun `All shows playlist results without extra playlist requests`() {
        val dispatcher = StandardTestDispatcher()
        val scope = TestScope(dispatcher)
        val remote = FakeRemoteDataSource(firstPageHandler = { _, _ ->
            Result.success(page(
                ytPlaylist("PL_inline", "With count", "Creator", "37 songs"),
                ytPlaylist("PL_missing", "Without count", "Creator", null),
            ))
        })
        val holder = SearchStateHolder(appContext, prefs, musicRepository, remote, ioDispatcher = dispatcher)
        holder.initialize(scope)

        holder.performSearch("playlist")
        scope.advanceUntilIdle()

        val playlists = holder.searchResults.value.filterIsInstance<SearchResultItem.PlaylistItem>()
        assertEquals(listOf(37, null), playlists.map { it.playlist.displaySongCount })
        assertEquals(1, remote.firstPageCalls)
        assertTrue(remote.fetchedPlaylistIds.isEmpty())
    }

    @Test
    fun `playlist search parses inline count and hydrates missing counts from playlist page`() {
        val dispatcher = StandardTestDispatcher()
        val scope = TestScope(dispatcher)
        val fakeRemote = FakeRemoteDataSource(
            firstPageHandler = { _, filter ->
                if (filter == SearchFilterType.PLAYLISTS) {
                    Result.success(
                        page(
                            ytPlaylist("RDCLAK5uy_hits", "Hits of 2026 (So Far)", "YouTube Music", null),
                            ytPlaylist("PL_inline", "Bairan Inline", "Creator", "37 songs"),
                            ytPlaylist("PL_offline_fail", "Unresolved Playlist", "Creator 2", null),
                        )
                    )
                } else {
                    Result.success(page())
                }
            },
            playlistHandler = { playlistId ->
                when (playlistId) {
                    "RDCLAK5uy_hits" -> Result.success(
                        PlaylistPage(
                            playlist = ytPlaylist("RDCLAK5uy_hits", "Hits of 2026 (So Far)", "YouTube Music", "50 songs"),
                            songs = emptyList(),
                            songsContinuation = null,
                            continuation = null,
                        )
                    )
                    else -> Result.failure(RuntimeException("not available"))
                }
            }
        )

        val holder = SearchStateHolder(appContext, prefs, musicRepository, fakeRemote, debounceMs = 300L, ioDispatcher = dispatcher)
        holder.initialize(scope)
        holder.updateSearchFilter(SearchFilterType.PLAYLISTS)
        holder.performSearch("bairan")
        scope.advanceUntilIdle()

        val playlists = holder.searchResults.value.filterIsInstance<SearchResultItem.PlaylistItem>()
        assertEquals(3, playlists.size)
        assertEquals(50, playlists.first { it.playlist.id == "RDCLAK5uy_hits" }.playlist.displaySongCount)
        assertEquals(37, playlists.first { it.playlist.id == "PL_inline" }.playlist.displaySongCount)
        assertNull(playlists.first { it.playlist.id == "PL_offline_fail" }.playlist.displaySongCount)
        // PL_inline already had songCountText, so it should not be fetched remotely.
        assertEquals(setOf("RDCLAK5uy_hits", "PL_offline_fail"), fakeRemote.fetchedPlaylistIds.toSet())
    }

    private class FakeRemoteDataSource(
        private val firstPageHandler: suspend (String, SearchFilterType) -> Result<YouTubeMusicSearch.Page> =
            { _, _ -> Result.success(YouTubeMusicSearch.Page(emptyList(), emptyList())) },
        private val suggestionsHandler: suspend (String) -> Result<SearchSuggestions> = { Result.success(SearchSuggestions(emptyList(), emptyList())) },
        private val playlistHandler: suspend (String) -> Result<PlaylistPage> = { Result.failure(IllegalStateException("unused")) },
        private val saavnHandler: suspend (String, Int) -> Result<List<SaavnSong>> = { _, _ -> Result.success(emptyList()) },
        private val nextPageHandler: (List<String>) -> YouTubeMusicSearch.Page = {
            YouTubeMusicSearch.Page(emptyList(), emptyList())
        },
    ) : SearchRemoteDataSource {
        var firstPageCalls = 0
            private set
        val fetchedPlaylistIds = mutableListOf<String>()

        override val accountKeys: Flow<String?> = flowOf(null)
        override fun currentAccountKey(): String? = null
        override fun localeTag(): String = "test"

        override suspend fun firstPage(
            query: String,
            filter: SearchFilterType,
            rules: ContentRules,
            accountKey: String?,
        ): YouTubeMusicSearch.Page {
            firstPageCalls++
            val page = firstPageHandler(query, filter).getOrThrow()
            return page.copy(items = YouTubeMusicSearch.visibleItems(page.items, filter, rules))
        }

        override suspend fun nextPage(
            tokens: List<String>,
            filter: SearchFilterType,
            rules: ContentRules,
            accountKey: String?,
        ): YouTubeMusicSearch.Page {
            val page = nextPageHandler(tokens)
            return page.copy(items = YouTubeMusicSearch.visibleItems(page.items, filter, rules))
        }

        override suspend fun searchYouTubeSuggestions(query: String): Result<SearchSuggestions> =
            suggestionsHandler(query)

        override suspend fun fetchPlaylistPage(playlistId: String): Result<PlaylistPage> {
            synchronized(fetchedPlaylistIds) { fetchedPlaylistIds.add(playlistId) }
            return playlistHandler(playlistId)
        }

        override suspend fun searchSaavnSongs(query: String, limit: Int): Result<List<SaavnSong>> =
            saavnHandler(query, limit)
    }
}
