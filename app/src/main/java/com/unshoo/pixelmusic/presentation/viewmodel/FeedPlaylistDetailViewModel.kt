package com.unshoo.pixelmusic.presentation.viewmodel

import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.unshoo.pixelmusic.data.feed.FeedInnerTubeApi
import com.unshoo.pixelmusic.data.feed.FeedRepository
import com.unshoo.pixelmusic.data.feed.YouTubeMusicTrack
import com.unshoo.pixelmusic.data.feed.YouTubePlaylistResult
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import unshoo.ianshulyadav.pixelmusic.innertube.YouTube
import unshoo.ianshulyadav.pixelmusic.innertube.models.AlbumItem
import javax.inject.Inject

import com.unshoo.pixelmusic.data.preferences.UserPreferencesRepository
import com.unshoo.pixelmusic.data.remote.youtube.toNativeSong
import com.unshoo.pixelmusic.utils.ContentFilterUtils
import kotlinx.coroutines.flow.first

sealed interface FeedPlaylistDetailUiState {
    data object Loading : FeedPlaylistDetailUiState

    @Immutable
    data class Success(
        val playlist: YouTubePlaylistResult,
        val isSaving: Boolean = false,
        val savedToLibrary: Boolean = false,
        val saveError: String? = null,
        val isLoadingMore: Boolean = false,
        val loadError: String? = null,
        val chartsPage: unshoo.ianshulyadav.pixelmusic.innertube.pages.ChartsPage? = null,
        val newReleaseAlbums: List<AlbumItem> = emptyList(),
        val albumSongs: List<com.unshoo.pixelmusic.data.model.Song> = emptyList(),
        val selectedCountryCode: String = "IN",
        val albumArtQuality: com.unshoo.pixelmusic.data.preferences.AlbumArtQuality = com.unshoo.pixelmusic.data.preferences.AlbumArtQuality.ORIGINAL,
        val filterKeywords: List<String> = emptyList(),
    ) : FeedPlaylistDetailUiState

    data class Error(val message: String) : FeedPlaylistDetailUiState
}

@HiltViewModel
class FeedPlaylistDetailViewModel @Inject constructor(
    private val innerTube: FeedInnerTubeApi,
    private val feedRepository: FeedRepository,
    private val userPreferencesRepository: UserPreferencesRepository,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {
    private val _uiState = MutableStateFlow<FeedPlaylistDetailUiState>(FeedPlaylistDetailUiState.Loading)
    val uiState: StateFlow<FeedPlaylistDetailUiState> = _uiState.asStateFlow()

    private val releaseBrowseId = savedStateHandle.get<String>("browseId")
        ?.takeIf { it.startsWith("FEmusic_new_releases") }
    private val releaseBrowseParams = savedStateHandle.get<String>("browseParams")
    private var currentPlaylistId: String? = null
    private var loadJob: Job? = null
    private var selectedChartsCountry: String = "IN"
    private val tempChartsCache = mutableMapOf<String, unshoo.ianshulyadav.pixelmusic.innertube.pages.ChartsPage>()

    init {
        viewModelScope.launch {
            userPreferencesRepository.albumArtQualityFlow.collect { quality ->
                val current = _uiState.value as? FeedPlaylistDetailUiState.Success ?: return@collect
                _uiState.value = current.copy(albumArtQuality = quality)
            }
        }
        viewModelScope.launch {
            userPreferencesRepository.filterKeywordsFlow.collect { keywords ->
                val current = _uiState.value as? FeedPlaylistDetailUiState.Success ?: return@collect
                _uiState.value = current.copy(filterKeywords = keywords)
            }
        }
    }

    fun blockRelease(id: String) {
        viewModelScope.launch {
            userPreferencesRepository.blockRelease(id, true)
            val state = _uiState.value as? FeedPlaylistDetailUiState.Success ?: return@launch
            val remainingTracks = state.playlist.tracks.filter { it.videoId != id && it.album != id }
            _uiState.value = state.copy(
                playlist = state.playlist.copy(
                    tracks = remainingTracks,
                    trackCount = remainingTracks.size
                )
            )
        }
    }

    fun playFirst15Albums(playerViewModel: PlayerViewModel) {
        val state = _uiState.value as? FeedPlaylistDetailUiState.Success ?: return
        val songsToPlay = state.albumSongs.ifEmpty {
            val albums = state.newReleaseAlbums.take(15)
            val albumBrowseIds = albums.map { it.browseId }.toSet()
            val albumTitles = albums.map { it.title.lowercase().trim() }.toSet()
            val matching = state.playlist.tracks.filter { track ->
                val albumName = track.album?.lowercase()?.trim()
                (albumName != null && albumTitles.any { it.contains(albumName) || albumName.contains(it) }) ||
                track.videoId in albumBrowseIds
            }
            if (matching.isNotEmpty()) matching.map { it.toSong() } else state.playlist.tracks.map { it.toSong() }
        }

        if (songsToPlay.isNotEmpty()) {
            playerViewModel.playSongs(songsToPlay, songsToPlay.first(), queueName = "Albums & singles")
        }
    }

    fun shuffleFirst15Albums(playerViewModel: PlayerViewModel) {
        val state = _uiState.value as? FeedPlaylistDetailUiState.Success ?: return
        val songsToPlay = state.albumSongs.ifEmpty {
            val albums = state.newReleaseAlbums.take(15)
            val albumBrowseIds = albums.map { it.browseId }.toSet()
            val albumTitles = albums.map { it.title.lowercase().trim() }.toSet()
            val matching = state.playlist.tracks.filter { track ->
                val albumName = track.album?.lowercase()?.trim()
                (albumName != null && albumTitles.any { it.contains(albumName) || albumName.contains(it) }) ||
                track.videoId in albumBrowseIds
            }
            if (matching.isNotEmpty()) matching.map { it.toSong() } else state.playlist.tracks.map { it.toSong() }
        }

        if (songsToPlay.isNotEmpty()) {
            playerViewModel.playSongsShuffled(songsToPlay, queueName = "Albums & singles")
        }
    }

    fun load(playlistId: String, force: Boolean = false) {
        if (playlistId.isBlank()) {
            _uiState.value = FeedPlaylistDetailUiState.Error("This playlist is unavailable.")
            return
        }
        if (!force && playlistId == currentPlaylistId && _uiState.value !is FeedPlaylistDetailUiState.Error) return
        loadJob?.cancel()
        val previous = if (playlistId == currentPlaylistId) _uiState.value as? FeedPlaylistDetailUiState.Success else null
        currentPlaylistId = playlistId
        _uiState.value = previous?.copy(isLoadingMore = true, loadError = null) ?: FeedPlaylistDetailUiState.Loading
        loadJob = viewModelScope.launch {
            var fetchedChartsPage: unshoo.ianshulyadav.pixelmusic.innertube.pages.ChartsPage? = null
            var fetchedNewReleaseAlbums = emptyList<AlbumItem>()
            var fetchedAlbumSongs = emptyList<com.unshoo.pixelmusic.data.model.Song>()
            val liked = playlistId == "yt_liked"
            val recent = playlistId == "yt_recent"
            val isNewReleases = playlistId == "new_releases"
            val isCharts = playlistId == "charts"
            val isPodcasts = playlistId == "podcasts"
            val title = when {
                liked -> "Liked on YouTube"
                recent -> "Recently played"
                isNewReleases -> "New Releases"
                isCharts -> "Top Charts"
                isPodcasts -> "Podcasts"
                else -> "Playlist"
            }
            val author = when {
                liked -> "Your favorites"
                recent -> "Recently played tracks"
                isNewReleases -> "Latest releases"
                isCharts -> "Top trending tracks"
                isPodcasts -> "Shows & episodes"
                else -> "YouTube Music"
            }

            val pureYtMusic = runCatching { userPreferencesRepository.pureYtMusicOnlyFlow.first() }.getOrDefault(false)
            val filterCoverAndLofi = runCatching { userPreferencesRepository.filterCoverAndLofiFlow.first() }.getOrDefault(true)
            val filterKeywords = runCatching { userPreferencesRepository.filterKeywordsFlow.first() }.getOrDefault(ContentFilterUtils.DEFAULT_FILTER_KEYWORDS)
            val blockedReleaseIds = runCatching { userPreferencesRepository.blockedReleaseIdsFlow.first() }.getOrDefault(emptySet())
            fun filterTrack(t: YouTubeMusicTrack): Boolean =
                (!pureYtMusic || !t.isVideo) &&
                (t.videoId !in blockedReleaseIds) &&
                !ContentFilterUtils.matchesFilterKeywords(t, filterKeywords) &&
                (!filterCoverAndLofi || !ContentFilterUtils.isCoverOrLofi(t, filterKeywords))

            fun showTracks(tracks: List<YouTubeMusicTrack>, customArt: String? = null) {
                coroutineContext.ensureActive()
                val filtered = tracks.filter(::filterTrack)
                if (filtered.isEmpty()) return
                val state = _uiState.value as? FeedPlaylistDetailUiState.Success
                if (state != null && state.playlist.tracks.size > filtered.size) return
                _uiState.value = FeedPlaylistDetailUiState.Success(
                    YouTubePlaylistResult(
                        id = playlistId,
                        title = title,
                        author = author,
                        artworkUrl = customArt ?: filtered.firstOrNull()?.artworkUrl,
                        trackCount = filtered.size,
                        tracks = filtered
                    ),
                    isLoadingMore = true,
                    filterKeywords = filterKeywords
                )
            }

            if (liked) showTracks(feedRepository.getCachedFeed()?.ytLikedSongs.orEmpty())
            if (recent) showTracks(feedRepository.getCachedFeed()?.ytRecentSongs.orEmpty())
            if (isCharts) {
                tempChartsCache[selectedChartsCountry]?.let { cachedPage ->
                    val tracks = extractChartTracks(cachedPage)
                    if (tracks.isNotEmpty()) showTracks(tracks)
                }
            }

            try {
                val result = when {
                    recent -> {
                        val taste = innerTube.fetchTasteSignals(recentLimit = 50, likedLimit = 0, feedLimit = 0)
                        taste.recentTracks.takeIf { it.isNotEmpty() }?.let { tracks ->
                            val filtered = tracks.filter(::filterTrack)
                            YouTubePlaylistResult(
                                id = playlistId,
                                title = title,
                                author = author,
                                artworkUrl = filtered.firstOrNull()?.artworkUrl,
                                trackCount = filtered.size,
                                tracks = filtered
                            )
                        }
                    }
                    isNewReleases -> {
                        val endpointAlbums = releaseBrowseId?.let { browseId ->
                            withTimeoutOrNull(8_000) {
                                YouTube.newReleaseAlbums(browseId, releaseBrowseParams).getOrNull()
                            }
                        }.orEmpty()
                        val albums = endpointAlbums.ifEmpty {
                            if (releaseBrowseId == "FEmusic_new_releases_albums" && releaseBrowseParams == null) {
                                emptyList()
                            } else {
                                withTimeoutOrNull(8_000) {
                                    YouTube.newReleaseAlbums().getOrNull()
                                }.orEmpty()
                            }
                        }
                        fetchedNewReleaseAlbums = albums.distinctBy { it.browseId }.filter { album ->
                            val artist = album.artists?.joinToString { it.name }
                            album.browseId !in blockedReleaseIds &&
                                !ContentFilterUtils.matchesFilterKeywords(album.title, artist, null, filterKeywords) &&
                                (!filterCoverAndLofi || !ContentFilterUtils.isCoverOrLofi(album.title, artist, null, filterKeywords))
                        }
                        if (fetchedNewReleaseAlbums.isEmpty()) {
                            throw java.io.IOException("Couldn't load new releases. Tap Retry.")
                        }

                        val artworkUrl = fetchedNewReleaseAlbums.first().thumbnail
                        val albumPlaylist = YouTubePlaylistResult(
                            id = playlistId,
                            title = title,
                            author = author,
                            artworkUrl = artworkUrl,
                            trackCount = 0,
                            tracks = emptyList()
                        )
                        _uiState.value = FeedPlaylistDetailUiState.Success(
                            playlist = albumPlaylist,
                            newReleaseAlbums = fetchedNewReleaseAlbums,
                            isLoadingMore = true,
                            albumArtQuality = userPreferencesRepository.albumArtQualityFlow.first(),
                            filterKeywords = filterKeywords
                        )

                        val albumTracks = kotlinx.coroutines.coroutineScope {
                            fetchedNewReleaseAlbums.take(15).map { album ->
                                async {
                                    val page = withTimeoutOrNull(8_000) {
                                        innerTube.fetchAlbumPage(album.browseId)
                                    }
                                    page?.songs.orEmpty().take(3).map { track ->
                                        track.copy(
                                            album = track.album ?: album.title,
                                            artworkUrl = track.artworkUrl ?: album.thumbnail
                                        )
                                    }.filter(::filterTrack)
                                }
                            }.map { it.await() }
                        }
                        val mixedTracks = (0 until 3).flatMap { index ->
                            albumTracks.mapNotNull { it.getOrNull(index) }
                        }.distinctBy { it.videoId }
                        fetchedAlbumSongs = mixedTracks.map { it.toSong() }
                        albumPlaylist.copy(tracks = mixedTracks, trackCount = mixedTracks.size)
                    }
                    isCharts -> {
                        val chartsPage = tempChartsCache[selectedChartsCountry] ?: withContext(Dispatchers.IO) {
                            runCatching {
                                unshoo.ianshulyadav.pixelmusic.innertube.YouTube.getChartsPage(selectedChartsCountry.takeIf { it != "GLOBAL" }).getOrNull()
                            }.getOrNull()
                        }?.also {
                            tempChartsCache[selectedChartsCountry] = it
                        }
                        fetchedChartsPage = chartsPage
                        val pageTracks = chartsPage?.let(::extractChartTracks).orEmpty()
                        val charts = if (pageTracks.isNotEmpty()) {
                            pageTracks
                        } else {
                            val innerCharts = innerTube.fetchCharts()
                            if (innerCharts.isNotEmpty()) innerCharts
                            else innerTube.searchSongs("top 50 trending songs")
                        }
                        val filtered = charts.filter(::filterTrack).ifEmpty { charts }
                        if (filtered.isEmpty()) {
                            throw java.io.IOException("No chart tracks found.")
                        }
                        YouTubePlaylistResult(
                            id = playlistId,
                            title = title,
                            author = author,
                            artworkUrl = filtered.firstOrNull()?.artworkUrl,
                            trackCount = filtered.size,
                            tracks = filtered
                        )
                    }
                    isPodcasts -> {
                        val podcastSections = withContext(Dispatchers.IO) {
                            runCatching {
                                innerTube.fetchPlaylist("VLSE", progressive = false)?.tracks.orEmpty()
                            }.getOrDefault(emptyList())
                        }
                        val finalPodcasts = if (podcastSections.isNotEmpty()) {
                            podcastSections
                        } else {
                            innerTube.searchSongs("podcast")
                        }
                        val filtered = finalPodcasts.filter(::filterTrack)
                        if (filtered.isEmpty()) {
                            throw java.io.IOException("No podcasts found.")
                        }
                        YouTubePlaylistResult(
                            id = playlistId,
                            title = title,
                            author = author,
                            artworkUrl = filtered.firstOrNull()?.artworkUrl,
                            trackCount = filtered.size,
                            tracks = filtered
                        )
                    }
                    else -> {
                        val pl = innerTube.fetchPlaylist(if (liked) "LM" else playlistId, progressive = true, onPageLoaded = ::showTracks)
                        if (pl != null) {
                            val filteredTracks = pl.tracks.filter(::filterTrack)
                            pl.copy(tracks = filteredTracks, trackCount = filteredTracks.size)
                        } else {
                            // 1. Fallback to fetchAlbumPage for album/single browse IDs
                            innerTube.fetchAlbumPage(playlistId)?.let { album ->
                                val songs = album.songs.filter(::filterTrack)
                                YouTubePlaylistResult(
                                    id = playlistId,
                                    title = album.title,
                                    author = album.artist,
                                    artworkUrl = album.artworkUrl,
                                    trackCount = songs.size,
                                    tracks = songs
                                )
                            } ?: run {
                                // 2. Fallback to YouTube.playlist
                                val ytPlaylistResult = runCatching { unshoo.ianshulyadav.pixelmusic.innertube.YouTube.playlist(playlistId).getOrNull() }.getOrNull()
                                if (ytPlaylistResult != null && ytPlaylistResult.songs.isNotEmpty()) {
                                    val tracks = ytPlaylistResult.songs.map { songItem ->
                                        YouTubeMusicTrack(
                                            videoId = songItem.id,
                                            title = songItem.title,
                                            artist = songItem.artists.firstOrNull()?.name ?: "Unknown artist",
                                            album = songItem.album?.name,
                                            artworkUrl = songItem.thumbnail
                                        )
                                    }.filter(::filterTrack)
                                    YouTubePlaylistResult(
                                        id = playlistId,
                                        title = ytPlaylistResult.playlist.title,
                                        author = ytPlaylistResult.playlist.author?.name ?: "YouTube Music",
                                        artworkUrl = ytPlaylistResult.playlist.thumbnail,
                                        trackCount = tracks.size,
                                        tracks = tracks
                                    )
                                } else {
                                    // 3. Fallback to YouTube.album
                                    val ytAlbum = runCatching { unshoo.ianshulyadav.pixelmusic.innertube.YouTube.album(playlistId).getOrNull() }.getOrNull()
                                    if (ytAlbum != null && ytAlbum.songs.isNotEmpty()) {
                                        val albumArtist = ytAlbum.album.artists?.firstOrNull()?.name ?: "Artist"
                                        val songs = ytAlbum.songs.map { s ->
                                            YouTubeMusicTrack(
                                                videoId = s.id,
                                                title = s.title,
                                                artist = s.artists.firstOrNull()?.name ?: albumArtist,
                                                album = ytAlbum.album.title,
                                                artworkUrl = ytAlbum.album.thumbnail
                                            )
                                        }.filter(::filterTrack)
                                        YouTubePlaylistResult(
                                            id = playlistId,
                                            title = ytAlbum.album.title,
                                            author = albumArtist,
                                            artworkUrl = ytAlbum.album.thumbnail,
                                            trackCount = songs.size,
                                            tracks = songs
                                        )
                                    } else null
                                }
                            }
                        }
                    }
                } ?: throw java.io.IOException("Couldn't finish loading this playlist. Tap Retry.")

                coroutineContext.ensureActive()
                val finalTracks = result.tracks.filter(::filterTrack)
                _uiState.value = FeedPlaylistDetailUiState.Success(
                    playlist = result.copy(
                        id = playlistId,
                        title = if (liked || recent || isNewReleases || isCharts || isPodcasts) title else result.title.ifBlank { title },
                        author = result.author?.takeIf(String::isNotBlank) ?: author,
                        tracks = finalTracks,
                        trackCount = finalTracks.size
                    ),
                    chartsPage = fetchedChartsPage,
                    newReleaseAlbums = fetchedNewReleaseAlbums,
                    albumSongs = fetchedAlbumSongs,
                    selectedCountryCode = selectedChartsCountry,
                    albumArtQuality = userPreferencesRepository.albumArtQualityFlow.first(),
                    filterKeywords = filterKeywords
                )
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                val state = _uiState.value as? FeedPlaylistDetailUiState.Success
                val message = error.message ?: "Couldn't finish loading. Tap Retry."
                _uiState.value = state?.copy(isLoadingMore = false, loadError = message)
                    ?: FeedPlaylistDetailUiState.Error(message)
            }
        }
    }

    private fun extractChartTracks(chartsPage: unshoo.ianshulyadav.pixelmusic.innertube.pages.ChartsPage): List<YouTubeMusicTrack> {
        val pageTracks = chartsPage.sections
            .filter {
                it.chartType == unshoo.ianshulyadav.pixelmusic.innertube.pages.ChartsPage.ChartType.TRENDING ||
                it.chartType == unshoo.ianshulyadav.pixelmusic.innertube.pages.ChartsPage.ChartType.TOP ||
                it.title.contains("trending", ignoreCase = true) ||
                it.title.contains("top", ignoreCase = true) ||
                it.title.contains("charts", ignoreCase = true) ||
                it.title.contains("songs", ignoreCase = true)
            }
            .flatMap { it.items }
            .filterIsInstance<unshoo.ianshulyadav.pixelmusic.innertube.models.SongItem>()
            .map {
                val s = it.toNativeSong()
                YouTubeMusicTrack(
                    videoId = it.id,
                    title = s.title,
                    artist = s.artist,
                    album = s.album,
                    durationSeconds = (s.duration / 1000).toInt(),
                    artworkUrl = s.albumArtUriString
                )
            }
        return if (pageTracks.isNotEmpty()) {
            pageTracks
        } else {
            chartsPage.sections.flatMap { it.items }
                .filterIsInstance<unshoo.ianshulyadav.pixelmusic.innertube.models.SongItem>()
                .map {
                    val s = it.toNativeSong()
                    YouTubeMusicTrack(
                        videoId = it.id,
                        title = s.title,
                        artist = s.artist,
                        album = s.album,
                        durationSeconds = (s.duration / 1000).toInt(),
                        artworkUrl = s.albumArtUriString
                    )
                }
        }
    }

    fun setChartsCountry(countryCode: String) {
        selectedChartsCountry = countryCode
        val current = _uiState.value as? FeedPlaylistDetailUiState.Success ?: return
        viewModelScope.launch {
            _uiState.value = current.copy(selectedCountryCode = countryCode, isLoadingMore = true)
            val chartsPage = tempChartsCache[countryCode] ?: withContext(Dispatchers.IO) {
                runCatching {
                    unshoo.ianshulyadav.pixelmusic.innertube.YouTube.getChartsPage(countryCode.takeIf { it != "GLOBAL" }).getOrNull()
                }.getOrNull()
            }?.also {
                tempChartsCache[countryCode] = it
            }
            val trendingSongs = chartsPage?.let(::extractChartTracks).orEmpty()
            val finalTracks = if (trendingSongs.isNotEmpty()) trendingSongs else current.playlist.tracks
            _uiState.value = current.copy(
                selectedCountryCode = countryCode,
                isLoadingMore = false,
                chartsPage = chartsPage ?: current.chartsPage,
                playlist = current.playlist.copy(tracks = finalTracks, trackCount = finalTracks.size)
            )
        }
    }

    fun retry() {
        currentPlaylistId?.let { load(it, force = true) }
    }
}
