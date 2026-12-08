@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class
)
package com.unshoo.pixelmusic.presentation.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.saveable.rememberSaveable
import com.unshoo.pixelmusic.ui.theme.ExpressiveSprings
import com.unshoo.pixelmusic.ui.theme.fastSpatial
import com.unshoo.pixelmusic.ui.theme.defaultEffects
import com.unshoo.pixelmusic.presentation.screens.expressive.ScallopFlowerShape
import com.unshoo.pixelmusic.utils.ContentFilterUtils
import androidx.compose.foundation.background
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForwardIos
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.TextButton
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import androidx.navigation.NavController
import coil.compose.AsyncImage
import com.unshoo.pixelmusic.R
import com.unshoo.pixelmusic.data.feed.FeedAlbum
import com.unshoo.pixelmusic.data.feed.FeedArtist
import com.unshoo.pixelmusic.data.feed.FeedMix
import com.unshoo.pixelmusic.data.feed.FeedQuickTile
import com.unshoo.pixelmusic.data.feed.FeedSpotlight
import com.unshoo.pixelmusic.data.feed.FriendEntry
import com.unshoo.pixelmusic.data.feed.GeneratedTrack
import com.unshoo.pixelmusic.data.feed.ImageDto
import com.unshoo.pixelmusic.data.feed.RecentTrack
import com.unshoo.pixelmusic.data.feed.RecentTrackArtistRef
import com.unshoo.pixelmusic.data.feed.YouTubeMusicTrack
import com.unshoo.pixelmusic.data.feed.YouTubePlaylistSummary
import com.unshoo.pixelmusic.data.feed.toSong
import com.unshoo.pixelmusic.data.model.Playlist
import com.unshoo.pixelmusic.data.model.Song
import com.unshoo.pixelmusic.presentation.components.MiniPlayerHeight
import com.unshoo.pixelmusic.presentation.components.PlayingWaveBars
import com.unshoo.pixelmusic.presentation.components.PlaylistCover
import com.unshoo.pixelmusic.presentation.components.PlaylistBottomSheet
import com.unshoo.pixelmusic.presentation.components.QuickPicksSection
import com.unshoo.pixelmusic.presentation.components.SmartImage
import com.unshoo.pixelmusic.presentation.components.SmartImageCardTargetSize
import com.unshoo.pixelmusic.presentation.components.SmartImageListTargetSize
import com.unshoo.pixelmusic.presentation.components.SmartImageCompactListTargetSize
import com.unshoo.pixelmusic.presentation.components.SmartImageIntermediateTargetSize
import com.unshoo.pixelmusic.presentation.components.SmartImageExploreCardTargetSize
import com.unshoo.pixelmusic.presentation.components.SmartImageLargeCardTargetSize
import com.unshoo.pixelmusic.presentation.components.bounceClick
import com.unshoo.pixelmusic.presentation.components.explore.ExploreCardItem
import com.unshoo.pixelmusic.presentation.components.explore.ExploreArtistCircleRail
import com.unshoo.pixelmusic.presentation.components.explore.ExploreCategoryChips
import com.unshoo.pixelmusic.presentation.components.explore.ExploreCommunityCard
import com.unshoo.pixelmusic.presentation.components.explore.ExploreCommunityRail
import com.unshoo.pixelmusic.presentation.components.explore.ExploreHeaderAction
import com.unshoo.pixelmusic.presentation.components.explore.ExploreListSheet
import com.unshoo.pixelmusic.presentation.components.explore.ExploreShelfHeader
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import com.unshoo.pixelmusic.presentation.components.explore.ExploreSpeedDial
import com.unshoo.pixelmusic.presentation.components.explore.ExploreTintedTileRail
import com.unshoo.pixelmusic.presentation.components.explore.ExploreTrackStackRail
import com.unshoo.pixelmusic.presentation.components.explore.ExploreSquareCardRail
import com.unshoo.pixelmusic.presentation.components.explore.ExploreVideoCardRail
import com.unshoo.pixelmusic.presentation.components.explore.ExploreVinylMixRail
import com.unshoo.pixelmusic.presentation.components.SongInfoBottomSheet
import com.unshoo.pixelmusic.presentation.navigation.Screen
import com.unshoo.pixelmusic.presentation.navigation.navigateSafely
import com.unshoo.pixelmusic.presentation.navigation.navigateToTopLevelSafely
import com.unshoo.pixelmusic.presentation.utils.itemsUnique
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import com.unshoo.pixelmusic.presentation.viewmodel.ExploreViewModel
import com.unshoo.pixelmusic.presentation.viewmodel.FeedUiState
import com.unshoo.pixelmusic.presentation.viewmodel.PlayerSheetState
import com.unshoo.pixelmusic.presentation.viewmodel.PlayerViewModel
import com.unshoo.pixelmusic.presentation.viewmodel.PlaylistViewModel
import com.unshoo.pixelmusic.presentation.viewmodel.QuickPicksViewModel
import com.unshoo.pixelmusic.ui.theme.GoogleSansRounded
import com.unshoo.pixelmusic.ui.theme.ShapeCache
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import racra.compose.smooth_corner_rect_library.AbsoluteSmoothCornerShape
import unshoo.ianshulyadav.pixelmusic.innertube.models.AlbumItem
import unshoo.ianshulyadav.pixelmusic.innertube.models.ArtistItem
import unshoo.ianshulyadav.pixelmusic.innertube.models.PlaylistItem
import unshoo.ianshulyadav.pixelmusic.innertube.models.SongItem
import unshoo.ianshulyadav.pixelmusic.innertube.models.YTItem
import unshoo.ianshulyadav.pixelmusic.innertube.models.filterVideo
import unshoo.ianshulyadav.pixelmusic.innertube.pages.HomePage
import com.unshoo.pixelmusic.data.remote.youtube.toNativeSong
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@UnstableApi
@Composable
fun ExploreScreen(
    navController: NavController,
    playerViewModel: PlayerViewModel,
    paddingValuesParent: PaddingValues,
    quickPicksViewModel: QuickPicksViewModel = hiltViewModel(),
    exploreViewModel: ExploreViewModel = hiltViewModel(),
) {
    com.unshoo.pixelmusic.presentation.components.PlayerSheetAwareBackHandler(
        coordinator = playerViewModel.playerSheetBackCoordinator,
        enabled = true
    ) {
        navController.navigateToTopLevelSafely(Screen.Home.route)
    }

    val context = androidx.compose.ui.platform.LocalContext.current
    val isOnline by playerViewModel.isOnline.collectAsStateWithLifecycle()
    val isLocalMode by playerViewModel.localModeEnabled.collectAsStateWithLifecycle()
    val isEffectivelyOnline = isOnline && !isLocalMode
    val feedData by exploreViewModel.feedData.collectAsStateWithLifecycle()
    val exploreUiState by exploreViewModel.uiState.collectAsStateWithLifecycle()
    val sectionsState by exploreViewModel.sectionsState.collectAsStateWithLifecycle()
    val quickPicksRaw by quickPicksViewModel.quickPicks.collectAsStateWithLifecycle()
    val ytHomeQuickPicks = exploreUiState.preparedYtHomeQuickPicks
    val isYtConnected = feedData.isYtConnected
    val effectiveQuickPicks = if (ytHomeQuickPicks.isNotEmpty()) ytHomeQuickPicks else quickPicksRaw
    val quickPicks by produceState(
        initialValue = if (!isEffectivelyOnline && ytHomeQuickPicks.isNotEmpty()) ytHomeQuickPicks else effectiveQuickPicks,
        effectiveQuickPicks,
        isEffectivelyOnline
    ) {
        value = if (!isEffectivelyOnline) {
            exploreViewModel.filterOfflineSongs(effectiveQuickPicks)
        } else {
            effectiveQuickPicks
        }
    }
    val categories by quickPicksViewModel.categories.collectAsStateWithLifecycle()
    val defaultYouTubeCategories = remember {
        listOf(
            "All",
            "Relax",
            "Workout",
            "Focus",
            "Energize",
            "Commute",
            "Party",
            "Romance",
            "Feel good",
            "Podcasts",
            "Sleep",
            "Local"
        )
    }
    val effectiveCategories = remember(categories, exploreUiState.moodChips, isLocalMode, isEffectivelyOnline) {
        val fetchedTitles = exploreUiState.moodChips.map { it.title }
        (listOf("All") + fetchedTitles + defaultYouTubeCategories + categories)
            .distinct()
            .filterNot { com.unshoo.pixelmusic.utils.ContentFilterUtils.isBlockedExploreCategory(it) }
    }
    val selectedCategory = exploreUiState.selectedFilter
    val isLocalSelected = isLocalMode || selectedCategory.equals("Local", ignoreCase = true)
    val quickPicksDisplayMode by playerViewModel.quickPicksDisplayMode.collectAsStateWithLifecycle()
    val localAlbums = if (isEffectivelyOnline) {
        emptyList()
    } else {
        playerViewModel.albumsFlow.collectAsStateWithLifecycle().value
    }
    val localArtists = if (isEffectivelyOnline) {
        emptyList()
    } else {
        playerViewModel.artistsFlow.collectAsStateWithLifecycle().value
    }

    val isPlaying by remember(playerViewModel) {
        playerViewModel.stablePlayerState.map { it.isPlaying }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = playerViewModel.stablePlayerState.value.isPlaying)
    val currentSongId by remember(playerViewModel) {
        playerViewModel.stablePlayerState.map { it.currentSong?.id }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = playerViewModel.stablePlayerState.value.currentSong?.id)

    val selectedSongForInfo by playerViewModel.selectedSongForInfo.collectAsStateWithLifecycle()
    var showSongInfoBottomSheet by remember { mutableStateOf(false) }
    var showPlaylistBottomSheet by remember { mutableStateOf(false) }
    var playlistSheetSongs by remember { mutableStateOf<List<Song>>(emptyList()) }
    val favoriteSongIds by playerViewModel.favoriteSongIds.collectAsStateWithLifecycle()
    val playlistViewModel: PlaylistViewModel = hiltViewModel()

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, exploreViewModel, quickPicksViewModel, isLocalMode) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_START) {
                if (isLocalMode) {
                    quickPicksViewModel.setCategory("Local")
                    exploreViewModel.setSelectedFilter("Local")
                } else {
                    exploreViewModel.refreshOnEntry(force = false)
                    quickPicksViewModel.refreshIfStale()
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val pullRefreshState = rememberPullToRefreshState()
    val scope = rememberCoroutineScope()
    var isManualRefreshing by remember { mutableStateOf(false) }
    val isRefreshing = exploreUiState.isRefreshing || isManualRefreshing

    val listState = rememberLazyListState()

    val density = androidx.compose.ui.platform.LocalDensity.current
    val scrollThresholdPx = remember(density) { with(density) { 16.dp.toPx() } }
    val isScrolled by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > scrollThresholdPx }
    }

    val bottomPadding = if (currentSongId != null) MiniPlayerHeight + 16.dp else 16.dp

    val currentSections = remember(exploreUiState.activeMoodChip, exploreUiState.explorePageSections, exploreUiState.homePageSections) {
        if (exploreUiState.activeMoodChip != null) {
            exploreUiState.explorePageSections
        } else {
            exploreUiState.homePageSections
        }
    }
    LaunchedEffect(listState, selectedCategory, isLocalSelected, isEffectivelyOnline) {
        if (isLocalSelected || !isEffectivelyOnline) return@LaunchedEffect
        snapshotFlow {
            val layout = listState.layoutInfo
            val lastVisibleIndex = layout.visibleItemsInfo.lastOrNull()?.index ?: -1
            val nearEnd = lastVisibleIndex >= (layout.totalItemsCount - 3).coerceAtLeast(0)
            val feed = exploreUiState.legacyState
            if (nearEnd && feed != null && feed.isAdvancedExploreEnabled && !feed.isLoading && !feed.isRefreshing) {
                feed.homePageContinuation
            } else {
                null
            }
        }.collect { continuation ->
            if (continuation != null) exploreViewModel.loadMore(continuation)
        }
    }

    var lastSelectedCategory by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(selectedCategory) {
        if (lastSelectedCategory != null && lastSelectedCategory != selectedCategory) {
            listState.scrollToItem(0, 0)
        }
        lastSelectedCategory = selectedCategory
    }

    val isAdvancedExplore = exploreUiState.isAdvancedExploreEnabled

    // Artists for you: Pre-computed online artists -> Local topArtists / library artists strictly when offline
    val artistsForYou = remember(
        isEffectivelyOnline, exploreUiState.preparedArtistsForYou,
        feedData.topArtists, exploreUiState.localTopArtists, localArtists
    ) {
        if (isEffectivelyOnline) {
            exploreUiState.preparedArtistsForYou.ifEmpty { feedData.topArtists }
        } else {
            if (exploreUiState.localTopArtists.isNotEmpty()) {
                exploreUiState.localTopArtists
            } else if (localArtists.isNotEmpty()) {
                localArtists.sortedByDescending { it.songCount }.take(10).map { artist ->
                    FeedArtist(
                        name = artist.name,
                        browseId = null,
                        artworkUrl = artist.customImageUri ?: artist.imageUrl
                    )
                }
            } else {
                emptyList()
            }
        }
    }

    val blockedReleaseIds by exploreViewModel.blockedReleaseIds.collectAsStateWithLifecycle(initialValue = emptySet())
    val pureYtMusicOnly by exploreViewModel.pureYtMusicOnly.collectAsStateWithLifecycle(initialValue = false)
    val filterKeywords by exploreViewModel.filterKeywords.collectAsStateWithLifecycle(initialValue = emptyList())
    var releaseToBlock by remember { mutableStateOf<YouTubePlaylistSummary?>(null) }

    val freshFindsToDisplay = remember(feedData.freshFinds, pureYtMusicOnly, filterKeywords) {
        feedData.freshFinds.filter { track ->
            (!pureYtMusicOnly || (!track.isVideo && !ContentFilterUtils.isVideoTitle(track.title))) &&
            !ContentFilterUtils.matchesFilterKeywords(track, filterKeywords)
        }
    }

    val chartTracks = exploreUiState.preparedChartTracks.ifEmpty { feedData.charts }

    val chartPlaylistsAndAlbums = exploreUiState.preparedChartPlaylistsAndAlbums

    val chartVideoIds = remember(chartTracks) {
        chartTracks.mapNotNull { it.videoId.takeIf(String::isNotBlank) }.toSet()
    }

    val recentlyAddedToDisplay = remember(exploreUiState.localRecentlyAddedSongs, pureYtMusicOnly, filterKeywords, chartVideoIds, isEffectivelyOnline) {
        if (isEffectivelyOnline) {
            emptyList()
        } else {
            exploreUiState.localRecentlyAddedSongs.filter { song ->
                val ytId = song.youtubeId ?: song.id.removePrefix("youtube_")
                ytId !in chartVideoIds &&
                (!pureYtMusicOnly || !ContentFilterUtils.isVideoSong(song)) &&
                !ContentFilterUtils.matchesFilterKeywords(song, filterKeywords)
            }
        }
    }

    // Jump back in: Remote jumpBackIn when online -> Local rotatory history strictly when offline
    val jumpBackInTracks = if (isEffectivelyOnline) {
        feedData.jumpBackIn.filter { it.url !in chartVideoIds && it.name !in chartVideoIds }
    } else {
        if (exploreUiState.localHighlyRotatoryTracks.isNotEmpty()) {
            exploreUiState.localHighlyRotatoryTracks.filter { it.url !in chartVideoIds && it.name !in chartVideoIds }
        } else if (recentlyAddedToDisplay.isNotEmpty()) {
            recentlyAddedToDisplay.take(15).map { song ->
                RecentTrack(
                    name = song.title,
                    artist = RecentTrackArtistRef(name = song.displayArtist),
                    album = RecentTrackArtistRef(name = song.album),
                    image = song.albumArtUriString?.let { listOf(com.unshoo.pixelmusic.data.feed.ImageDto(it, "extralarge")) }.orEmpty(),
                    url = song.id
                )
            }
        } else emptyList()
    }.let { tracks ->
        if (pureYtMusicOnly) {
            tracks.filterNot { ContentFilterUtils.isVideoTitle(it.name) }
        } else {
            tracks
        }
    }

    val spotlight = exploreUiState.preparedSpotlight ?: feedData.spotlight ?: artistsForYou.firstOrNull()?.let { artist ->
        val trackTitle = quickPicks.firstOrNull { it.artist.contains(artist.name, ignoreCase = true) }?.title
        FeedSpotlight(
            artistName = artist.name,
            artworkUrl = artist.artworkUrl,
            browseId = artist.browseId,
            description = "Spotlight Artist",
            topTrackTitle = trackTitle
        )
    }

    val newReleases = (exploreUiState.preparedNewReleases.ifEmpty { feedData.newReleases }).let { rawList ->
        if (blockedReleaseIds.isEmpty()) rawList else rawList.filter { it.id !in blockedReleaseIds }
    }

    val albumsForYou = remember(exploreUiState.preparedAlbumsForYou, localAlbums, isLocalMode, isEffectivelyOnline) {
        if (isLocalMode || !isEffectivelyOnline) {
            localAlbums.take(20).map { local ->
                FeedAlbum(
                    title = local.title,
                    artist = local.artist,
                    artworkUrl = local.albumArtUriString,
                    browseId = local.id.toString()
                )
            }.distinctBy { it.browseId ?: it.title }
        } else {
            exploreUiState.preparedAlbumsForYou
        }
    }

    val mixesToDisplay = remember(feedData.mixes, quickPicks) {
        feedData.mixes.ifEmpty {
            quickPicks.take(6).map { song ->
                FeedMix(
                    title = "${song.artist} Mix",
                    seed = com.unshoo.pixelmusic.data.feed.YouTubeMusicTrack(
                        videoId = song.youtubeId ?: if (song.id.startsWith("youtube_")) song.id.removePrefix("youtube_") else song.id,
                        title = song.title,
                        artist = song.artist,
                        artworkUrl = song.albumArtUriString
                    )
                )
            }.filter { it.seed.videoId.isNotBlank() }
        }.distinctBy { it.seed.videoId }
    }

    val heavyToDisplay = remember(feedData.heavyRotation, quickPicks) {
        feedData.heavyRotation.ifEmpty {
            if (quickPicks.size > 8) {
                quickPicks.subList(8, minOf(18, quickPicks.size)).map { song ->
                    com.unshoo.pixelmusic.data.feed.GeneratedTrack(
                        name = song.title,
                        artist = song.artist,
                        artworkUrl = song.albumArtUriString,
                        url = "https://www.youtube.com/watch?v=${song.youtubeId ?: song.id.removePrefix("youtube_")}",
                        album = song.album
                    )
                }
            } else emptyList()
        }
    }

    val otherHomeSections = remember(exploreUiState.preparedOtherHomeSections) {
        exploreUiState.preparedOtherHomeSections.filterNot { com.unshoo.pixelmusic.utils.ContentFilterUtils.isBlockedExploreSection(it.title) }
    }

    // Card for one track, marked when it is the player's current song.
    fun trackCard(
        key: String,
        title: String,
        subtitle: String,
        artworkUrl: String?,
        songId: String,
        badge: String? = null
    ): ExploreCardItem {
        val current = currentSongId != null && currentSongId == songId
        // Feeds (listening history especially) often have no cover: fall back to the song as
        // the app knows it, then to the YouTube thumbnail for the song id.
        val art = artworkUrl?.takeIf { it.isNotBlank() }
            ?: playerViewModel.findSongById(songId)?.albumArtUriString?.takeIf { it.isNotBlank() }
            ?: com.unshoo.pixelmusic.utils.MediaItemBuilder.resolveArtworkUri(null, songId, null)
        return ExploreCardItem(
            key = key,
            title = title,
            subtitle = subtitle,
            artworkUrl = art,
            badge = badge,
            isCurrent = current,
            isPlaying = current && isPlaying
        )
    }

    // Opens an album or playlist release, or plays it when it is a single video.
    val openRelease: (YouTubePlaylistSummary) -> Unit = { release ->
        when {
            release.id.startsWith("MPRE") || release.id.startsWith("FEmusic_album") ->
                navController.navigateSafely(Screen.AlbumDetail.createRoute(release.id))
            release.id.startsWith("VL") || release.id.startsWith("PL") || release.id.startsWith("RD") ->
                navController.navigateSafely(Screen.PlaylistDetail.createRoute(release.id))
            else -> {
                val song = YouTubeMusicTrack(
                    videoId = release.id,
                    title = release.title,
                    artist = release.author ?: "Artist",
                    artworkUrl = release.artworkUrl
                ).toSong()
                playerViewModel.showAndPlaySong(song, listOf(song), "New Releases")
            }
        }
    }

    // The "All" feed shows each song once: sections are filled top to bottom and a song
    // already shown higher up (same video, or same title and artist) is skipped further down.
    val allFeed = remember(
        jumpBackInTracks, quickPicks, heavyToDisplay, freshFindsToDisplay,
        feedData.becauseYouListenTo, exploreUiState.localSongs
    ) {
        val seen = SeenSongs()
        val hasId: (Song) -> Boolean = { !it.id.startsWith("youtube_") || it.id.length > "youtube_".length }

        // 1. Speed Dial: your history and rotation first (songs with artwork), then Quick Picks.
        val historySongs = jumpBackInTracks.mapNotNull { track ->
            exploreUiState.localSongs[track.url]
                ?: track.toSong().takeIf { it.id.startsWith("youtube_") && hasId(it) }
        }
        val rotationSongs = heavyToDisplay.map { it.toSong() }.filter { it.id.startsWith("youtube_") && hasId(it) }
        val speedDialSongs = mutableListOf<Song>()
        for (song in historySongs + rotationSongs + quickPicks) {
            if (speedDialSongs.size >= 9) break
            if (hasId(song) && !song.albumArtUriString.isNullOrBlank() && seen.add(song.id, song.title, song.artist)) {
                speedDialSongs += song
            }
        }

        // 2. Everything below skips what is already on screen.
        val because = feedData.becauseYouListenTo?.items.orEmpty()
            .filter { seen.add(it.videoId, it.title, it.artist) }
        val picks = quickPicks.filter { seen.add(it.id, it.title, it.artist) }
        val fresh = freshFindsToDisplay.filter { seen.add(it.videoId, it.title, it.artist) }
        val jump = jumpBackInTracks.filter { track ->
            val id = exploreUiState.localSongs[track.url]?.id ?: track.toSong().id
            seen.add(id, track.name, track.artist.displayName)
        }
        val heavy = heavyToDisplay.filter { seen.add(it.toSong().id, it.name, it.artist) }
        AllFeedLists(speedDialSongs, because, picks, fresh, jump, heavy)
    }
    val speedDialSongs = allFeed.speedDial

    // Warm the tinted cards' colours in page order, so cards are already coloured when they
    // scroll in (no per-card colour work while scrolling).
    val cardArtworkUrls = remember(allFeed, mixesToDisplay, albumsForYou, newReleases, chartPlaylistsAndAlbums, recentlyAddedToDisplay) {
        buildList {
            allFeed.speedDial.forEach { add(it.albumArtUriString) }
            mixesToDisplay.forEach { add(it.seed.artworkUrl) }
            allFeed.because.forEach { add(it.artworkUrl) }
            allFeed.freshFinds.forEach { add(it.artworkUrl) }
            recentlyAddedToDisplay.forEach { add(it.albumArtUriString) }
            allFeed.jumpBackIn.forEach { add(it.artworkUrl) }
            albumsForYou.forEach { add(it.artworkUrl) }
            chartPlaylistsAndAlbums.take(10).forEach { add(it.artworkUrl) }
            newReleases.forEach { add(it.artworkUrl) }
            allFeed.heavyRotation.forEach { add(it.artworkUrl) }
        }.filterNotNull().filter { it.isNotBlank() }
    }
    LaunchedEffect(cardArtworkUrls) {
        com.unshoo.pixelmusic.presentation.components.explore.prefetchExploreCardColors(context, cardArtworkUrls)
    }
    val speedDialAlbums = remember(albumsForYou) {
        albumsForYou.filter { !it.browseId.isNullOrBlank() }.take(2)
    }
    val speedDialEntries: List<SpeedDialEntry> = run {
        val songEntries = speedDialSongs.map { song ->
            SpeedDialEntry.SongEntry(
                song,
                trackCard(song.id, song.title, song.displayArtist, song.albumArtUriString, song.id, null)
            )
        }
        val albumEntries = speedDialAlbums.map { album ->
            SpeedDialEntry.AlbumEntry(
                album,
                ExploreCardItem(
                    key = "album_${album.browseId}",
                    title = album.title,
                    subtitle = listOf("Album", album.artist).filter { it.isNotBlank() }.joinToString(" · "),
                    artworkUrl = album.artworkUrl
                )
            )
        }
        // Albums sit at the 4th and 8th slots, as in the reference layout.
        val merged = songEntries.toMutableList<SpeedDialEntry>()
        albumEntries.forEachIndexed { i, entry -> merged.add(minOf(3 + i * 4, merged.size), entry) }
        merged
    }

    // "See all" sheet currently open, if any.
    var sheetSpec by remember { mutableStateOf<ExploreSheetSpec?>(null) }

    // Opens a YouTube Music browse id (artist, playlist or album page).
    val openBrowseId: (String) -> Unit = { browseId ->
        when {
            // YouTube's own "New releases" page: show the app's New releases page, the same
            // one the first New releases shelf opens (it is not a playlist).
            browseId.contains("new_releases", ignoreCase = true) ->
                navController.navigateSafely(Screen.FeedPlaylistDetail.createRoute("new_releases"))
            browseId.startsWith("UC") || browseId.startsWith("FEmusic_artist") ->
                navController.navigateSafely(Screen.ArtistDetail.createRoute(browseId))
            browseId.startsWith("MPRE") || browseId.startsWith("FEmusic_album") ->
                navController.navigateSafely(Screen.AlbumDetail.createRoute(browseId))
            else -> navController.navigateSafely(Screen.PlaylistDetail.createRoute(browseId.removePrefix("VL")))
        }
    }

    // Plays a song (queueing the shelf's songs), opens an album, artist or playlist, or plays a mix.
    val openYtItem: (YTItem, List<YTItem>, String, Boolean) -> Unit = { item, shelf, title, playMixes ->
        when (item) {
            is SongItem -> {
                val tracks = shelf.filterIsInstance<SongItem>().map { it.toFeedTrack() }
                val index = tracks.indexOfFirst { it.videoId == item.id }.coerceAtLeast(0)
                exploreViewModel.playTracksQueue(tracks, index, playerViewModel, title)
            }
            is AlbumItem -> navController.navigateSafely(Screen.AlbumDetail.createRoute(item.browseId))
            is ArtistItem -> navController.navigateSafely(Screen.ArtistDetail.createRoute(item.id))
            is PlaylistItem -> if (playMixes) {
                playerViewModel.playRadio(
                    item.playEndpoint ?: unshoo.ianshulyadav.pixelmusic.innertube.models.WatchEndpoint(playlistId = item.id),
                    item.title
                )
            } else {
                navController.navigateSafely(Screen.PlaylistDetail.createRoute(item.id))
            }
        }
    }

    fun ytCard(item: YTItem): ExploreCardItem = when (item) {
        is SongItem -> trackCard(item.id, item.title, item.artists.joinToString { it.name }, item.thumbnail, "youtube_${item.id}")
        is AlbumItem -> ExploreCardItem(item.browseId, item.title, item.artists?.firstOrNull()?.name ?: "Album", item.thumbnail)
        is PlaylistItem -> ExploreCardItem(item.id, item.title, item.author?.name ?: item.songCountText ?: "Playlist", item.thumbnail)
        is ArtistItem -> ExploreCardItem(item.id, item.title, "Artist", item.thumbnail)
    }

    // "From your library": your playlists as tiles (cover, or the first song's artwork).
    // A cover that was removed or is blank does not count; Telegram and local playlists
    // usually have none, so their songs are loaded (not just looked up in memory, which is
    // empty until the library has loaded) and the first song with artwork is used.
    val libraryCards by produceState(
        initialValue = exploreUiState.libraryPlaylists.map { playlist ->
            val count = playlist.displaySongCount ?: playlist.songIds.size
            ExploreCardItem(playlist.id, playlist.name, "$count songs", playlist.validCoverUri())
        },
        exploreUiState.libraryPlaylists,
    ) {
        value = exploreUiState.libraryPlaylists.map { playlist ->
            val art = playlist.validCoverUri() ?: runCatching {
                playerViewModel.getSongs(playlist.songIds.take(8))
                    .firstNotNullOfOrNull { song -> song.albumArtUriString?.takeIf { it.isNotBlank() } }
            }.getOrNull()
            val count = playlist.displaySongCount ?: playlist.songIds.size
            ExploreCardItem(playlist.id, playlist.name, "$count songs", art)
        }
    }

    // "From the community": YouTube Music's community playlists with their first tracks.
    val communitySection = remember(otherHomeSections) {
        otherHomeSections.firstOrNull { section ->
            section.title.contains("community", ignoreCase = true) && section.items.any { it is PlaylistItem }
        }
    }
    val ytShelves = remember(otherHomeSections, communitySection) {
        otherHomeSections.filterNot { it === communitySection }
    }
    val communityCards by produceState(initialValue = emptyList<CommunityData>(), communitySection) {
        val playlists = communitySection?.items?.filterIsInstance<PlaylistItem>()?.take(4).orEmpty()
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            kotlinx.coroutines.coroutineScope {
                playlists.map { playlist ->
                    async {
                        val songs = unshoo.ianshulyadav.pixelmusic.innertube.YouTube.playlist(playlist.id)
                            .getOrNull()?.songs.orEmpty()
                            .filterNot { it.isVideo }
                            .take(30)
                            .map { it.toFeedTrack() }
                        CommunityData(playlist, songs)
                    }
                }.awaitAll().filter { it.tracks.isNotEmpty() }
            }
        }
    }

    // Section titles, read here because the list builder below is not composable.
    val strQuickPicks = stringResource(R.string.explore_section_quick_picks)
    val strAlbumsForYou = stringResource(R.string.explore_section_albums_for_you)
    val strArtistsForYou = stringResource(R.string.explore_section_artists_for_you)
    val strRecentlyAdded = stringResource(R.string.explore_section_recently_added)
    val strFromYourLibrary = stringResource(R.string.explore_section_from_your_library)
    val strSpeedDial = stringResource(R.string.explore_section_speed_dial)
    val strArtistRadio = stringResource(R.string.explore_subtitle_artist_radio_station)
    val strMixes = stringResource(R.string.explore_section_mixes_to_explore)
    val strCommunity = stringResource(R.string.explore_section_from_the_community)
    val strFreshFinds = stringResource(R.string.explore_section_fresh_finds)
    val strJumpBackIn = stringResource(R.string.explore_section_jump_back_in)
    val strNewReleases = stringResource(R.string.explore_section_new_releases)
    val strFavorites = stringResource(R.string.explore_section_favorites_to_revisit)

    val paletteStyle by playerViewModel.albumArtPaletteStyle.collectAsStateWithLifecycle()
    // Explore cards take their colours the way the player does (Settings › palette style).
    androidx.compose.runtime.CompositionLocalProvider(
        com.unshoo.pixelmusic.presentation.components.explore.LocalExplorePaletteStyle provides paletteStyle
    ) {
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            ExploreTopBar(
                onSettingsClick = { navController.navigateSafely(Screen.Settings.route) },
                onCreateClick = { navController.navigateSafely(Screen.SmartMix.route) },
                isScrolled = isScrolled
            )
        }
    ) { innerPadding ->
        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = {
                scope.launch {
                    isManualRefreshing = true
                    unshoo.ianshulyadav.pixelmusic.innertube.YouTube.invalidateHomeCache()
                    val exploreJob = launch { exploreViewModel.refreshOnEntry(force = true) }
                    val quickPicksJob = launch { quickPicksViewModel.refresh(force = true) }
                    joinAll(exploreJob, quickPicksJob)
                    isManualRefreshing = false
                }
            },
            state = pullRefreshState,
            modifier = Modifier.fillMaxSize(),
            indicator = {
                PullToRefreshDefaults.LoadingIndicator(
                    state = pullRefreshState,
                    isRefreshing = isRefreshing,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = innerPadding.calculateTopPadding() + 8.dp),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        ) {
            val isMoodFilter = !isLocalSelected && !selectedCategory.equals("All", ignoreCase = true)
            val hasSections = sectionsState.isNotEmpty() || currentSections.isNotEmpty() || exploreUiState.homePageSections.isNotEmpty()
            val hasExploreContent = remember(
                isLocalSelected,
                isMoodFilter,
                hasSections,
                exploreUiState.isSettled,
                exploreUiState.moodChips,
                currentSections,
                quickPicks,
                albumsForYou,
                artistsForYou,
                recentlyAddedToDisplay,
                exploreUiState.libraryPlaylists,
                newReleases,
                heavyToDisplay,
                isEffectivelyOnline
            ) {
                if (isLocalSelected) {
                    quickPicks.isNotEmpty() ||
                    albumsForYou.isNotEmpty() ||
                    artistsForYou.isNotEmpty() ||
                    recentlyAddedToDisplay.isNotEmpty() ||
                    exploreUiState.libraryPlaylists.isNotEmpty()
                } else if (isMoodFilter) {
                    currentSections.isNotEmpty()
                } else {
                    hasSections || quickPicks.isNotEmpty() || newReleases.isNotEmpty() || albumsForYou.isNotEmpty()
                }
            }

            val isInitialFetchFinished by com.unshoo.pixelmusic.utils.AppReadinessSignal.isInitialFetchFinished.collectAsStateWithLifecycle()

            LaunchedEffect(isEffectivelyOnline, exploreUiState.isSettled, exploreUiState.error) {
                if (!isEffectivelyOnline) {
                    com.unshoo.pixelmusic.utils.AppReadinessSignal.markInitialFetchFinished()
                    return@LaunchedEffect
                }
                if (exploreUiState.isSettled || exploreUiState.error != null) {
                    com.unshoo.pixelmusic.utils.AppReadinessSignal.markInitialFetchFinished()
                }
            }
            LaunchedEffect(Unit) {
                kotlinx.coroutines.delay(4500L)
                com.unshoo.pixelmusic.utils.AppReadinessSignal.markInitialFetchFinished()
            }

            // Show full screen loader until network fetch is fully finished on cold start
            val showExploreLoading = if (isEffectivelyOnline) {
                (!isInitialFetchFinished || !exploreUiState.isSettled) && exploreUiState.error == null
            } else {
                !hasExploreContent && exploreUiState.error == null
            }

            if (showExploreLoading) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(
                            top = innerPadding.calculateTopPadding() + 32.dp,
                            bottom = bottomPadding + paddingValuesParent.calculateBottomPadding()
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    ContainedLoadingIndicator()
                }
            } else if (exploreUiState.error != null && !hasExploreContent) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 24.dp)
                        .padding(
                            top = innerPadding.calculateTopPadding(),
                            bottom = paddingValuesParent.calculateBottomPadding() + bottomPadding
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = exploreUiState.error ?: "Unable to load content",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontFamily = GoogleSansRounded,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        FilledTonalButton(
                            onClick = {
                                scope.launch {
                                    if (isMoodFilter) {
                                        exploreViewModel.setSelectedFilter(selectedCategory)
                                    } else {
                                        exploreViewModel.loadData(forceRefresh = true)
                                        quickPicksViewModel.refresh(force = true)
                                    }
                                }
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(text = "Retry", fontFamily = GoogleSansRounded)
                        }
                    }
                }
            } else {
                        LazyColumn(
                            state = listState,
                            // No background: the Scaffold behind already paints it (overdraw).
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(
                                top = innerPadding.calculateTopPadding() + 8.dp,
                                bottom = paddingValuesParent.calculateBottomPadding() + bottomPadding + 24.dp
                            ),
                            verticalArrangement = Arrangement.spacedBy(26.dp)
                        ) {
                        // Category chips
                        if (effectiveCategories.size > 1) {
                            item(key = "explore_category_chips", contentType = "category_chips") {
                                ExploreCategoryChips(
                                    categories = effectiveCategories,
                                    labelFor = { formatCategoryTitle(it) },
                                    selected = selectedCategory,
                                    onSelect = { category ->
                                        quickPicksViewModel.setCategory(category)
                                        exploreViewModel.setSelectedFilter(category)
                                    }
                                )
                            }
                        }

                        // Shared shelf builders: every shelf on the page is one of the reference
                        // layouts (Quick Picks cards, stacked tracks, vinyl mixes, tiles, circles).
                        fun songCards(songs: List<Song>) = songs.map { song ->
                            trackCard(song.id, song.title, song.displayArtist, song.albumArtUriString, song.id)
                        }

                        fun pickShelf(key: String, title: String, songs: List<Song>, queueName: String) {
                            if (songs.isEmpty()) return
                            item(key = key, contentType = "pick_shelf") {
                                ExploreShelfHeader(
                                    title = title,
                                    action = ExploreHeaderAction.SeeAll { navController.navigateSafely(Screen.QuickPicksAll.route) }
                                )
                                QuickPicksSection(
                                    songs = songs,
                                    onSongClick = { song -> playerViewModel.showAndPlaySong(song, songs, queueName) },
                                    currentSongId = currentSongId,
                                    displayMode = quickPicksDisplayMode,
                                    playerViewModel = playerViewModel,
                                    showHeader = false,
                                )
                            }
                        }

                        fun albumShelf(key: String, title: String, cards: List<ExploreCardItem>, onSeeAll: (() -> Unit)?, onClick: (Int) -> Unit, onLongClick: ((Int) -> Unit)? = null) {
                            if (cards.isEmpty()) return
                            item(key = key, contentType = "tile_shelf") {
                                ExploreShelfHeader(
                                    title = title,
                                    action = ExploreHeaderAction.SeeAll(onSeeAll ?: { sheetSpec = ExploreSheetSpec(title, cards, false, onClick = onClick) })
                                )
                                ExploreTintedTileRail(items = cards, onItemClick = onClick, onItemLongClick = onLongClick)
                            }
                        }

                        fun mixShelf(key: String, title: String, cards: List<ExploreCardItem>, onSeeAll: (() -> Unit)?, onClick: (Int) -> Unit) {
                            if (cards.isEmpty()) return
                            item(key = key, contentType = "mix_shelf") {
                                ExploreShelfHeader(
                                    title = title,
                                    action = ExploreHeaderAction.SeeAll(onSeeAll ?: { sheetSpec = ExploreSheetSpec(title, cards, false, onClick = onClick) })
                                )
                                ExploreVinylMixRail(items = cards, onItemClick = onClick)
                            }
                        }

                        var songShelfCount = 0

                        fun stackShelf(
                            key: String, title: String, subtitle: String?, cards: List<ExploreCardItem>,
                            onPlayAll: () -> Unit, onClick: (Int) -> Unit, onLongClick: ((Int) -> Unit)?,
                            style: SongShelfStyle? = null,
                        ) {
                            if (cards.isEmpty()) return
                            // Song shelves alternate: a list, then cards, then a list… so the page
                            // mixes both instead of being all one kind.
                            val shelfStyle = style ?: if (songShelfCount++ % 2 == 0) SongShelfStyle.LIST else SongShelfStyle.SQUARE
                            item(key = key, contentType = "stack_shelf_${shelfStyle.name}") {
                                ExploreShelfHeader(title = title, subtitle = subtitle, action = ExploreHeaderAction.PlayAll(onPlayAll))
                                when (shelfStyle) {
                                    SongShelfStyle.LIST -> ExploreTrackStackRail(items = cards, onItemClick = onClick, onItemLongClick = onLongClick)
                                    SongShelfStyle.SQUARE -> ExploreSquareCardRail(items = cards, onItemClick = onClick, onItemLongClick = onLongClick)
                                    SongShelfStyle.VIDEO -> ExploreVideoCardRail(items = cards, onItemClick = onClick, onItemLongClick = onLongClick)
                                }
                            }
                        }

                        fun artistShelf(key: String, title: String, cards: List<ExploreCardItem>, onClick: (Int) -> Unit) {
                            if (cards.isEmpty()) return
                            item(key = key, contentType = "artist_shelf") {
                                ExploreShelfHeader(
                                    title = title,
                                    action = ExploreHeaderAction.SeeAll { sheetSpec = ExploreSheetSpec(title, cards, true, onClick = onClick) }
                                )
                                ExploreArtistCircleRail(items = cards, onItemClick = onClick)
                            }
                        }

                        // A YouTube Music shelf in the reference layout that fits its content.
                        fun ytShelf(section: HomePage.Section) {
                            val items = if (section.title.contains("video", ignoreCase = true) && !pureYtMusicOnly) {
                                section.items
                            } else {
                                section.items.filterVideo(true)
                            }
                            if (items.isEmpty()) return
                            val key = "yt_${section.title}"
                            val seeAll: (() -> Unit)? = if (section.title.contains("new release", ignoreCase = true)) {
                                { navController.navigateSafely(Screen.FeedPlaylistDetail.createRoute("new_releases")) }
                            } else {
                                section.endpoint?.browseId?.let { browseId -> { openBrowseId(browseId) } }
                            }
                            when (ytShelfKind(section.title, items)) {
                                YtShelfKind.STACK -> {
                                    val tracks = items.filterIsInstance<SongItem>().map { it.toFeedTrack() }
                                    val style = when {
                                        section.title.contains("video", ignoreCase = true) -> SongShelfStyle.VIDEO
                                        else -> null
                                    }
                                    stackShelf(
                                        key, section.title, section.label,
                                        tracks.map { trackCard(it.videoId, it.title, it.artist, it.artworkUrl, "youtube_${it.videoId}") },
                                        onPlayAll = { exploreViewModel.playTracksQueue(tracks, 0, playerViewModel, section.title) },
                                        onClick = { i -> exploreViewModel.playTracksQueue(tracks, i, playerViewModel, section.title) },
                                        onLongClick = { i ->
                                            playerViewModel.selectSongForInfo(tracks[i].toSong())
                                            showSongInfoBottomSheet = true
                                        },
                                        style = style
                                    )
                                }
                                YtShelfKind.ARTISTS -> {
                                    val artists = items.filterIsInstance<ArtistItem>()
                                    artistShelf(key, section.title, artists.map { ExploreCardItem(it.id, it.title, "Artist", it.thumbnail) }) { i ->
                                        navController.navigateSafely(Screen.ArtistDetail.createRoute(artists[i].id))
                                    }
                                }
                                YtShelfKind.MIX -> mixShelf(key, section.title, items.map { ytCard(it) }, seeAll) { i ->
                                    openYtItem(items[i], items, section.title, true)
                                }
                                YtShelfKind.TILES -> albumShelf(key, section.title, items.map { ytCard(it) }, seeAll, { i ->
                                    openYtItem(items[i], items, section.title, false)
                                })
                            }
                        }

                        if (isLocalSelected) {
                            pickShelf("local_quick_picks", strQuickPicks, quickPicks, "Quick Picks")
                            albumShelf(
                                "local_albums", strAlbumsForYou,
                                albumsForYou.map { ExploreCardItem(it.browseId ?: it.title, it.title, it.artist, it.artworkUrl) },
                                null, { i -> albumsForYou[i].browseId?.takeIf { it.isNotBlank() }?.let { navController.navigateSafely(Screen.AlbumDetail.createRoute(it)) } }
                            )
                            artistShelf(
                                "local_artists", strArtistsForYou,
                                artistsForYou.map { ExploreCardItem(it.browseId ?: it.name, it.name, "Artist", it.artworkUrl) }
                            ) { i -> navController.navigateSafely(Screen.ArtistDetail.createRoute(artistsForYou[i].browseId ?: artistsForYou[i].name)) }
                            val recentSongs = recentlyAddedToDisplay
                            albumShelf(
                                "local_recently_added", strRecentlyAdded,
                                songCards(recentSongs), null,
                                { i -> playerViewModel.showAndPlaySong(recentSongs[i], recentSongs, "Recently Added") },
                                { i ->
                                    playerViewModel.selectSongForInfo(recentSongs[i])
                                    showSongInfoBottomSheet = true
                                }
                            )
                            albumShelf(
                                "local_library_playlists", strFromYourLibrary,
                                libraryCards, { navController.navigateToTopLevelSafely(Screen.Library.route) },
                                { i -> navController.navigateSafely(Screen.PlaylistDetail.createRoute(exploreUiState.libraryPlaylists[i].id)) }
                            )
                        } else if (!selectedCategory.equals("All", ignoreCase = true)) {
                            // Mood / category feed: Quick Picks, then that category's shelves.
                            pickShelf("mood_quick_picks", strQuickPicks, quickPicks, "$selectedCategory Quick Picks")
                            currentSections.forEach { ytShelf(it) }
                            if (exploreUiState.isContinuationLoading) {
                                item(key = "home_continuation_loader_mood", contentType = "loader") {
                                    Box(Modifier.fillMaxWidth().padding(vertical = 20.dp), contentAlignment = Alignment.Center) {
                                        ContainedLoadingIndicator()
                                    }
                                }
                            }
                        } else {
                            // "All": the reference Explore page, in its order.
                            // Quick Picks lead the page, above Speed Dial.
                            pickShelf("quick_picks_section", strQuickPicks, allFeed.quickPicks, "Quick Picks")

                            // 1. Speed Dial
                            if (speedDialEntries.size >= 3) {
                                item(key = "feed_speed_dial", contentType = "speed_dial") {
                                    val title = strSpeedDial
                                    val onEntryClick: (Int) -> Unit = { index ->
                                        when (val entry = speedDialEntries[index]) {
                                            is SpeedDialEntry.SongEntry ->
                                                if (currentSongId == entry.song.id) playerViewModel.playPause()
                                                else playerViewModel.showAndPlaySong(entry.song, speedDialSongs, "Speed Dial")
                                            is SpeedDialEntry.AlbumEntry ->
                                                entry.album.browseId?.takeIf { it.isNotBlank() }?.let {
                                                    navController.navigateSafely(Screen.AlbumDetail.createRoute(it))
                                                }
                                        }
                                    }
                                    ExploreShelfHeader(
                                        title = title,
                                        action = ExploreHeaderAction.SeeAll {
                                            sheetSpec = ExploreSheetSpec(title, speedDialEntries.map { it.card }, false, onClick = onEntryClick)
                                        }
                                    )
                                    ExploreSpeedDial(
                                        items = speedDialEntries.map { it.card },
                                        onItemClick = onEntryClick,
                                        onShuffleClick = { playerViewModel.playSongsShuffled(speedDialSongs, queueName = "Speed Dial") }
                                    )
                                }
                            }

                            // 2. Mixes to explore
                            mixShelf(
                                "feed_mixes", strMixes,
                                mixesToDisplay.map { mix ->
                                    trackCard(mix.seed.videoId, mix.title, strArtistRadio, mix.seed.artworkUrl, "youtube_${mix.seed.videoId}")
                                },
                                null
                            ) { i -> exploreViewModel.playMix(mixesToDisplay[i], playerViewModel) }

                            // 3. Because you listened
                            feedData.becauseYouListenTo?.takeIf { allFeed.because.isNotEmpty() }?.let { section ->
                                val tracks = allFeed.because
                                stackShelf(
                                    "because_you_listen_to", section.title, section.subtitle,
                                    tracks.map { trackCard(it.videoId, it.title, it.artist, it.artworkUrl, "youtube_${it.videoId}") },
                                    onPlayAll = { exploreViewModel.playTracksQueue(tracks, 0, playerViewModel, section.title) },
                                    onClick = { i -> exploreViewModel.playTracksQueue(tracks, i, playerViewModel, section.title) },
                                    onLongClick = { i ->
                                        playerViewModel.selectSongForInfo(tracks[i].toSong())
                                        showSongInfoBottomSheet = true
                                    }
                                )
                            }

                            // 4. From the community
                            if (communityCards.isNotEmpty()) {
                                item(key = "feed_community", contentType = "community") {
                                    val title = communitySection?.title ?: strCommunity
                                    val allTracks = communityCards.flatMap { it.tracks }
                                    ExploreShelfHeader(
                                        title = title,
                                        action = ExploreHeaderAction.SeeAll {
                                            sheetSpec = ExploreSheetSpec(
                                                title,
                                                allTracks.map { trackCard(it.videoId, it.title, it.artist, it.artworkUrl, "youtube_${it.videoId}") },
                                                false,
                                                onLongClick = { i ->
                                                    playerViewModel.selectSongForInfo(allTracks[i].toSong())
                                                    showSongInfoBottomSheet = true
                                                },
                                            ) { i -> exploreViewModel.playTracksQueue(allTracks, i, playerViewModel, title) }
                                        }
                                    )
                                    ExploreCommunityRail(
                                        cards = communityCards.map { c ->
                                            ExploreCommunityCard(
                                                header = ExploreCardItem(c.playlist.id, c.playlist.title, c.playlist.author?.name ?: "Community playlist", c.playlist.thumbnail),
                                                tracks = c.tracks.take(3).map { trackCard(it.videoId, it.title, it.artist, it.artworkUrl, "youtube_${it.videoId}") }
                                            )
                                        },
                                        onPlayClick = { ci ->
                                            val c = communityCards[ci]
                                            exploreViewModel.playTracksQueue(c.tracks, 0, playerViewModel, c.playlist.title)
                                        },
                                        onCardClick = { ci ->
                                            navController.navigateSafely(Screen.PlaylistDetail.createRoute(communityCards[ci].playlist.id.removePrefix("VL")))
                                        },
                                        onTrackClick = { ci, ti ->
                                            val c = communityCards[ci]
                                            exploreViewModel.playTracksQueue(c.tracks, ti, playerViewModel, c.playlist.title)
                                        },
                                        onTrackMoreClick = { ci, ti ->
                                            communityCards[ci].tracks.getOrNull(ti)?.let { track ->
                                                playerViewModel.selectSongForInfo(track.toSong())
                                                showSongInfoBottomSheet = true
                                            }
                                        }
                                    )
                                }
                            }

                            // 5. Artists for you
                            artistShelf(
                                "feed_top_artists", strArtistsForYou,
                                artistsForYou.map { ExploreCardItem(it.browseId ?: it.name, it.name, "Artist", it.artworkUrl) }
                            ) { i -> navController.navigateSafely(Screen.ArtistDetail.createRoute(artistsForYou[i].browseId ?: artistsForYou[i].name)) }

                            // 7. Fresh finds
                            // Fresh finds use the Square Carousel cards.
                            val fresh = allFeed.freshFinds
                            if (fresh.isNotEmpty()) {
                                item(key = "feed_fresh_finds", contentType = "square_shelf") {
                                    val cards = fresh.map { trackCard(it.videoId, it.title, it.artist, it.artworkUrl, "youtube_${it.videoId}") }
                                    val onClick: (Int) -> Unit = { i -> exploreViewModel.playTracksQueue(fresh, i, playerViewModel, "Fresh Finds") }
                                    ExploreShelfHeader(
                                        title = strFreshFinds,
                                        action = ExploreHeaderAction.SeeAll { sheetSpec = ExploreSheetSpec(strFreshFinds, cards, false, onClick = onClick) }
                                    )
                                    ExploreSquareCardRail(
                                        items = cards,
                                        onItemClick = onClick,
                                        onItemLongClick = { i ->
                                            playerViewModel.selectSongForInfo(fresh[i].toSong())
                                            showSongInfoBottomSheet = true
                                        }
                                    )
                                }
                            }

                            // 8. Jump back in
                            val jump = allFeed.jumpBackIn
                            val resolveJump: () -> List<Song> = {
                                jump.mapNotNull { exploreUiState.localSongs[it.url] ?: playerViewModel.findSongById(it.url) }
                            }
                            stackShelf(
                                "feed_jump_back_in", strJumpBackIn, null,
                                jump.map { track ->
                                    val local = exploreUiState.localSongs[track.url]
                                    trackCard(track.url.ifBlank { track.name }, track.name, track.artist.displayName, track.artworkUrl ?: local?.albumArtUriString, local?.id ?: track.toSong().id)
                                },
                                onPlayAll = {
                                    val allLocal = resolveJump()
                                    if (allLocal.isNotEmpty()) playerViewModel.playSongs(allLocal, allLocal.first(), queueName = "Jump Back In")
                                    else exploreViewModel.playRecentQueue(jump, 0, playerViewModel)
                                },
                                onClick = { i ->
                                    val localSong = exploreUiState.localSongs[jump[i].url] ?: playerViewModel.findSongById(jump[i].url)
                                    if (localSong != null) playerViewModel.playSongs(resolveJump(), localSong, queueName = "Jump Back In")
                                    else exploreViewModel.playRecentQueue(jump, i, playerViewModel)
                                },
                                onLongClick = { i ->
                                    val track = jump[i]
                                    playerViewModel.selectSongForInfo(
                                        exploreUiState.localSongs[track.url] ?: playerViewModel.findSongById(track.url) ?: track.toSong()
                                    )
                                    showSongInfoBottomSheet = true
                                }
                            )

                            // 9. Albums for you
                            albumShelf(
                                "feed_albums", strAlbumsForYou,
                                albumsForYou.map { ExploreCardItem(it.browseId ?: it.title, it.title, it.artist, it.artworkUrl) },
                                null,
                                { i -> albumsForYou[i].browseId?.takeIf { it.isNotBlank() }?.let { navController.navigateSafely(Screen.AlbumDetail.createRoute(it)) } }
                            )

                            // 10. New releases (long-press hides a release)
                            albumShelf(
                                "feed_new_releases", strNewReleases,
                                newReleases.map { r ->
                                    val current = currentSongId == "youtube_${r.id}"
                                    ExploreCardItem(r.id, r.title, r.author ?: "Artist", r.artworkUrl, isCurrent = current, isPlaying = current && isPlaying)
                                },
                                { navController.navigateSafely(Screen.FeedPlaylistDetail.createRoute("new_releases")) },
                                { i -> openRelease(newReleases[i]) },
                                { i -> releaseToBlock = newReleases[i] }
                            )

                            // 11. Favorites to revisit
                            val heavy = allFeed.heavyRotation
                            stackShelf(
                                "feed_heavy_rotation", strFavorites, null,
                                heavy.map { trackCard(it.key, it.name, it.artist, it.artworkUrl, it.toSong().id) },
                                onPlayAll = { exploreViewModel.playGeneratedQueue(heavy, 0, playerViewModel, "Heavy Rotation") },
                                onClick = { i -> exploreViewModel.playGeneratedQueue(heavy, i, playerViewModel, "Heavy Rotation") },
                                onLongClick = { i ->
                                    playerViewModel.selectSongForInfo(heavy[i].toSong())
                                    showSongInfoBottomSheet = true
                                }
                            )

                            // 12. YouTube Music shelves, with "From your library" after the first one.
                            ytShelves.forEachIndexed { index, section ->
                                ytShelf(section)
                                if (index == 0) {
                                    albumShelf(
                                        "feed_your_library", strFromYourLibrary,
                                        libraryCards, { navController.navigateToTopLevelSafely(Screen.Library.route) },
                                        { i -> navController.navigateSafely(Screen.PlaylistDetail.createRoute(exploreUiState.libraryPlaylists[i].id)) }
                                    )
                                }
                            }
                            if (ytShelves.isEmpty()) {
                                albumShelf(
                                    "feed_your_library", strFromYourLibrary,
                                    libraryCards, { navController.navigateToTopLevelSafely(Screen.Library.route) },
                                    { i -> navController.navigateSafely(Screen.PlaylistDetail.createRoute(exploreUiState.libraryPlaylists[i].id)) }
                                )
                            }

                            if (exploreUiState.isContinuationLoading) {
                                item(key = "home_continuation_loader", contentType = "loader") {
                                    Box(Modifier.fillMaxWidth().padding(vertical = 20.dp), contentAlignment = Alignment.Center) {
                                        ContainedLoadingIndicator()
                                    }
                                }
                            }
                        }
            }
        }
    }
    }
}

    if (showSongInfoBottomSheet && selectedSongForInfo != null) {
        val currentSong = selectedSongForInfo
        val isFavorite = remember(currentSong?.id, favoriteSongIds) {
            derivedStateOf {
                currentSong?.let { favoriteSongIds.contains(it.id) }
            }
        }.value ?: false

        if (currentSong != null) {
            SongInfoBottomSheet(
                song = currentSong,
                playerViewModel = playerViewModel,
                isFavorite = isFavorite,
                onToggleFavorite = {
                    playerViewModel.toggleFavoriteSpecificSong(currentSong)
                },
                onDismiss = { showSongInfoBottomSheet = false },
                onPlaySong = {
                    playerViewModel.showAndPlaySong(currentSong)
                    showSongInfoBottomSheet = false
                },
                onAddToQueue = {
                    playerViewModel.addSongToQueue(currentSong)
                    showSongInfoBottomSheet = false
                },
                onAddNextToQueue = {
                    playerViewModel.addSongNextToQueue(currentSong)
                    showSongInfoBottomSheet = false
                },
                onAddToPlayList = {
                    playlistSheetSongs = listOf(currentSong)
                    showSongInfoBottomSheet = false
                    showPlaylistBottomSheet = true
                },
                onDeleteFromDevice = playerViewModel::deleteFromDevice,
                onNavigateToAlbum = {
                    if (currentSong.albumId != 0L) {
                        navController.navigateSafely(Screen.AlbumDetail.createRoute(currentSong.albumId))
                    }
                    showSongInfoBottomSheet = false
                },
                onNavigateToArtist = {
                    val target = currentSong.artists.firstOrNull()?.id?.takeIf { it != 0L && it != -1L }?.toString()
                        ?: currentSong.artists.firstOrNull()?.name
                        ?: currentSong.artist
                    navController.navigateSafely(Screen.ArtistDetail.createRoute(target))
                    showSongInfoBottomSheet = false
                },
                onNavigateToArtistById = { artistId ->
                    if (artistId.isNotBlank()) {
                        navController.navigateSafely(Screen.ArtistDetail.createRoute(artistId))
                    }
                    showSongInfoBottomSheet = false
                },
                onNavigateToGenre = {},
                onEditSong = { newTitle, newArtist, newAlbum, newAlbumArtist, newComposer, newGenre, newLyrics, newTrackNumber, newDiscNumber, replayGainTrackGainDb, replayGainAlbumGainDb, coverArtUpdate ->
                    playerViewModel.editSongMetadata(
                        currentSong,
                        newTitle,
                        newArtist,
                        newAlbum,
                        newAlbumArtist,
                        newComposer,
                        newGenre,
                        newLyrics,
                        newTrackNumber,
                        newDiscNumber,
                        replayGainTrackGainDb,
                        replayGainAlbumGainDb,
                        coverArtUpdate
                    )
                    showSongInfoBottomSheet = false
                },
                generateAiMetadata = { fields ->
                    playerViewModel.generateAiMetadata(currentSong, fields)
                },
                removeFromListTrigger = {}
            )
        }
    }

    sheetSpec?.let { spec ->
        ExploreListSheet(
            title = spec.title,
            items = spec.items,
            roundArt = spec.roundArt,
            onItemClick = { index ->
                sheetSpec = null
                spec.onClick(index)
            },
            onDismiss = { sheetSpec = null },
            onItemMoreClick = spec.onLongClick?.let { more ->
                { index: Int ->
                    sheetSpec = null
                    more(index)
                }
            },
        )
    }

    if (showPlaylistBottomSheet) {
        val playlistUiState by playlistViewModel.uiState.collectAsStateWithLifecycle()
        PlaylistBottomSheet(
            playlistUiState = playlistUiState,
            songs = playlistSheetSongs,
            onDismiss = { showPlaylistBottomSheet = false },
            bottomBarHeight = 0.dp,
            playerViewModel = playerViewModel,
        )
    }

    if (releaseToBlock != null) {
        val rel = releaseToBlock!!
        AlertDialog(
            onDismissRequest = { releaseToBlock = null },
            icon = {
                Icon(
                    imageVector = Icons.Rounded.Block,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
            },
            title = {
                Text(
                    text = "Not Interested",
                    fontFamily = GoogleSansRounded,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = "Permanently hide \"${rel.title}\" by ${rel.author ?: "this artist"} from your new releases?",
                    fontFamily = GoogleSansRounded
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val title = rel.title
                        exploreViewModel.blockRelease(rel.id)
                        releaseToBlock = null
                        android.widget.Toast.makeText(context, "\"$title\" blocked from new releases", android.widget.Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text("Block", fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { releaseToBlock = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

/** An open "See all" sheet: the shelf's items as rows, and what tapping row i does. */
private class ExploreSheetSpec(
    val title: String,
    val items: List<ExploreCardItem>,
    val roundArt: Boolean,
    val onLongClick: ((Int) -> Unit)? = null,
    val onClick: (Int) -> Unit,
)

/** A community playlist and its tracks. */
private data class CommunityData(val playlist: PlaylistItem, val tracks: List<YouTubeMusicTrack>)

/** Which reference layout a YouTube Music shelf uses. */
private enum class YtShelfKind { STACK, ARTISTS, MIX, TILES }

private enum class SongShelfStyle { LIST, SQUARE, VIDEO }

/** The playlist's own cover, when it has one that still exists. */
private fun com.unshoo.pixelmusic.data.model.Playlist.validCoverUri(): String? =
    coverImageUri?.takeIf { uri ->
        uri.isNotBlank() && uri != "__REMOVED__" &&
            (!uri.startsWith("/") || java.io.File(uri).let { it.exists() && it.length() > 0L })
    }

private fun ytShelfKind(title: String, items: List<YTItem>): YtShelfKind {
    val songs = items.count { it is SongItem }
    val artists = items.count { it is ArtistItem }
    val mixLike = items.count { item ->
        val name = (item as? PlaylistItem)?.title ?: return@count false
        name.contains("mix", ignoreCase = true) || name.contains("radio", ignoreCase = true)
    }
    val t = title.lowercase(Locale.ROOT)
    return when {
        artists == items.size -> YtShelfKind.ARTISTS
        songs * 2 >= items.size -> YtShelfKind.STACK
        t.contains("mix") || t.contains("radio") || mixLike * 2 >= items.size -> YtShelfKind.MIX
        else -> YtShelfKind.TILES
    }
}

private fun SongItem.toFeedTrack() = YouTubeMusicTrack(
    videoId = id,
    title = title,
    artist = artists.joinToString { it.name }.ifBlank { "Unknown artist" },
    album = album?.name,
    artworkUrl = thumbnail
)

/** The "All" feed's song lists after removing songs already shown higher up the page. */
private data class AllFeedLists(
    val speedDial: List<Song>,
    val because: List<YouTubeMusicTrack>,
    val quickPicks: List<Song>,
    val freshFinds: List<YouTubeMusicTrack>,
    val jumpBackIn: List<RecentTrack>,
    val heavyRotation: List<GeneratedTrack>,
)

/**
 * Songs already placed on the page. A song counts as seen if its video/song id or its
 * normalised "title|first artist" matches, so the same track from two feeds is caught too.
 */
private class SeenSongs {
    private val ids = HashSet<String>()
    private val titles = HashSet<String>()

    /** Records the song and returns true when it had not been seen before. */
    fun add(id: String?, title: String, artist: String): Boolean {
        val idKey = id?.removePrefix("youtube_")?.takeIf { it.isNotBlank() }
        val titleKey = titleKey(title, artist)
        val isNew = (idKey == null || idKey !in ids) && (titleKey == null || titleKey !in titles)
        if (isNew) {
            idKey?.let(ids::add)
            titleKey?.let(titles::add)
        }
        return isNew
    }

    private fun titleKey(title: String, artist: String): String? {
        val cleanTitle = title.lowercase()
            .replace(BRACKETS, " ")
            .replace(NON_WORD, " ")
            .trim()
            .replace(SPACES, " ")
        if (cleanTitle.isBlank()) return null
        val firstArtist = artist.lowercase()
            .split(',', '&', '•', '·', '/')
            .firstOrNull()
            ?.replace(NON_WORD, "")
            .orEmpty()
        return "$cleanTitle|$firstArtist"
    }

    private companion object {
        val BRACKETS = Regex("\\(.*?\\)|\\[.*?]")
        val NON_WORD = Regex("[^\\p{L}\\p{N}]+")
        val SPACES = Regex("\\s+")
    }
}

/** One Speed Dial slot: a song to play or an album to open. */
private sealed interface SpeedDialEntry {
    val card: ExploreCardItem

    data class SongEntry(val song: Song, override val card: ExploreCardItem) : SpeedDialEntry
    data class AlbumEntry(val album: FeedAlbum, override val card: ExploreCardItem) : SpeedDialEntry
}

@Composable
fun ExploreTopBar(
    onSettingsClick: () -> Unit,
    onCreateClick: () -> Unit,
    isScrolled: Boolean = false,
) {
    val baseContainerColor = MaterialTheme.colorScheme.primaryContainer
    val surfaceColor = MaterialTheme.colorScheme.surface
    val targetTintedColor = remember(baseContainerColor, surfaceColor, isScrolled) {
        if (isScrolled) {
            Color(
                red = (baseContainerColor.red * 0.45f) + (surfaceColor.red * 0.55f),
                green = (baseContainerColor.green * 0.45f) + (surfaceColor.green * 0.55f),
                blue = (baseContainerColor.blue * 0.45f) + (surfaceColor.blue * 0.55f),
                alpha = 1f
            )
        } else {
            surfaceColor
        }
    }
    val animatedBarColor by animateColorAsState(
        targetValue = targetTintedColor,
        animationSpec = spring(
            dampingRatio = ExpressiveSprings.DefaultEffectsDampingRatio,
            stiffness = ExpressiveSprings.DefaultEffectsStiffness
        ),
        label = "explore_top_bar_color"
    )

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp),
        color = animatedBarColor,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shadowElevation = 0.dp,
        tonalElevation = if (isScrolled) 3.dp else 0.dp
    ) {
        TopAppBar(
            title = {
                val exploreTitle = stringResource(R.string.tab_explore)
                val titleFontSize = remember(exploreTitle) {
                    when {
                        exploreTitle.length > 9 -> 28.sp
                        exploreTitle.length > 7 -> 32.sp
                        else -> 38.sp
                    }
                }
                Text(
                    modifier = Modifier.padding(start = 8.dp),
                    text = exploreTitle,
                    fontFamily = GoogleSansRounded,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.primary,
                    fontSize = titleFontSize,
                    letterSpacing = 0.5.sp,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            },
            actions = {
                FilledIconButton(
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                    ),
                    onClick = onCreateClick
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = "Smart Mix Studio"
                    )
                }
                FilledIconButton(
                    modifier = Modifier.padding(end = 14.dp),
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ),
                    onClick = onSettingsClick
                ) {
                    Icon(
                        painter = painterResource(R.drawable.rounded_settings_24),
                        contentDescription = stringResource(R.string.presentation_batch_d_open_settings_cd)
                    )
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = Color.Transparent,
                scrolledContainerColor = Color.Transparent
            )
        )
    }
}

@Composable
private fun QuickTilesGrid(
    tiles: List<FeedQuickTile>,
    onTileClick: (FeedQuickTile) -> Unit
) {
    val rows = remember(tiles) { tiles.take(4).chunked(2) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        rows.forEach { rowTiles ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                rowTiles.forEach { tile ->
                    QuickTileCard(
                        tile = tile,
                        modifier = Modifier.weight(1f),
                        onClick = { onTileClick(tile) }
                    )
                }
                if (rowTiles.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun QuickTileCard(
    tile: FeedQuickTile,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val shape = ShapeCache.smooth16
    Card(
        modifier = modifier
            .height(64.dp)
            .bounceClick(scaleDown = 0.96f) { onClick() },
        shape = shape,
        colors = CardDefaults.cardColors(
            containerColor = if (tile.isLiked) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
            else MaterialTheme.colorScheme.surfaceContainerHigh
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .aspectRatio(1f)
                    .background(
                        if (tile.isLiked) MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
                        else MaterialTheme.colorScheme.surfaceContainerHighest
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (tile.isLiked) {
                    Icon(
                        Icons.Filled.Favorite,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                } else if (!tile.artworkUrl.isNullOrBlank()) {
                    SmartImage(
                        model = tile.artworkUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        targetSize = SmartImageListTargetSize,
                        modifier = Modifier.fillMaxSize()
                    )
                } else if (tile.collection == "new_releases") {
                    Icon(
                        Icons.Filled.NewReleases,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                } else {
                    Icon(
                        Icons.Filled.MusicNote,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 10.dp),
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = tile.title,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = tile.subtitle ?: "Mix",
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun TasteStrip(
    tags: List<String>,
    onTagClick: (String) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        FeedSectionHeader(
            title = "Your sound",
            subtitle = "Tap a vibe to explore"
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(top = 10.dp)
        ) {
            itemsUnique(tags, key = { it }, contentType = { "taste_tag" }) { tag ->
                Surface(
                    onClick = { onTagClick(tag) },
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                        )
                        Text(
                            text = tag.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.ROOT) else it.toString() },
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FeedSectionHeader(
    title: String,
    subtitle: String? = null,
    kicker: String? = null,
    avatarUrl: String? = null,
    actionText: String? = null,
    actionIcon: ImageVector? = null,
    onActionClick: (() -> Unit)? = null,
    onShuffleClick: (() -> Unit)? = null,
    onAvatarClick: (() -> Unit)? = null,
) {
    val haptics = LocalHapticFeedback.current
    val effectiveKicker = remember(kicker, subtitle) {
        if (!kicker.isNullOrBlank()) {
            kicker
        } else if (!subtitle.isNullOrBlank() && (
            subtitle.equals("SIMILAR TO", ignoreCase = true) ||
            subtitle.startsWith("SIMILAR TO", ignoreCase = true) ||
            subtitle.equals("FOR YOU", ignoreCase = true) ||
            subtitle.equals("RECOMMENDED", ignoreCase = true) ||
            subtitle.equals("LISTEN AGAIN", ignoreCase = true)
        )) {
            subtitle
        } else {
            null
        }
    }
    val effectiveSubtitle = remember(subtitle, effectiveKicker) {
        if (effectiveKicker != null && subtitle == effectiveKicker) null else subtitle
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (!avatarUrl.isNullOrBlank()) {
            val clickModifier = if (onAvatarClick != null) {
                Modifier.clickable {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onAvatarClick()
                }
            } else if (onActionClick != null && actionText == null) {
                Modifier.clickable {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onActionClick()
                }
            } else Modifier

            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = androidx.compose.foundation.BorderStroke(
                    1.5.dp,
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                ),
                modifier = Modifier
                    .size(44.dp)
                    .then(clickModifier)
            ) {
                SmartImage(
                    model = avatarUrl,
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    shape = CircleShape,
                    targetSize = SmartImageCompactListTargetSize,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .then(
                    if (onActionClick != null && actionText == null) {
                        Modifier.clickable {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onActionClick()
                        }
                    } else Modifier
                ),
            verticalArrangement = Arrangement.Center
        ) {
            if (!effectiveKicker.isNullOrBlank()) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.9f),
                    modifier = Modifier.padding(bottom = 3.dp)
                ) {
                    Text(
                        text = effectiveKicker.uppercase(),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 1.1.sp
                        ),
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }

            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = GoogleSansRounded,
                    letterSpacing = (-0.3).sp
                ),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            if (!effectiveSubtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = effectiveSubtitle,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (onShuffleClick != null) {
            FilledIconButton(
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onShuffleClick()
                },
                modifier = Modifier.size(36.dp),
                shape = CircleShape,
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                )
            ) {
                Icon(Icons.Filled.Shuffle, contentDescription = "Shuffle", modifier = Modifier.size(17.dp))
            }
        }

        if (actionText != null && onActionClick != null) {
            val isSeeAll = actionText.equals("See all", ignoreCase = true) || actionText.equals("See All", ignoreCase = true)
            if (isSeeAll) {
                androidx.compose.material3.TextButton(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onActionClick()
                    },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    modifier = Modifier.height(34.dp)
                ) {
                    Text(
                        actionText,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.Bold,
                            fontFamily = GoogleSansRounded
                        ),
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (actionIcon != null) {
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            actionIcon,
                            contentDescription = null,
                            modifier = Modifier.size(13.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            } else {
                FilledTonalButton(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onActionClick()
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.height(34.dp)
                ) {
                    if (actionIcon != null) {
                        Icon(actionIcon, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                    }
                    Text(actionText, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
                }
            }
        } else if (onActionClick != null && actionText == null) {
            IconButton(
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onActionClick()
                },
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowForwardIos,
                    contentDescription = "Navigate to $title",
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}


@Composable
private fun FeedMediaRow(content: LazyListScope.() -> Unit) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.padding(top = 10.dp),
        content = content
    )
}

@Composable
private fun FeedTrackCard(
    title: String,
    subtitle: String,
    artworkUrl: String?,
    isCurrentPlaying: Boolean = false,
    badgeText: String? = null,
    onClick: () -> Unit,
    onPlayClick: (() -> Unit)? = null,
    onMoreClick: () -> Unit
) {
    val haptics = LocalHapticFeedback.current
    val cardShape = ShapeCache.smooth20

    Column(
        modifier = Modifier
            .width(156.dp)
            .bounceClick(scaleDown = 0.96f) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
    ) {
        Box(modifier = Modifier.size(156.dp)) {
            Surface(
                shape = cardShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = if (isCurrentPlaying) androidx.compose.foundation.BorderStroke(
                    2.dp,
                    MaterialTheme.colorScheme.primary
                ) else null,
                modifier = Modifier.fillMaxSize()
            ) {
                Box(Modifier.fillMaxSize()) {
                    SmartImage(
                        model = artworkUrl,
                        contentDescription = title,
                        contentScale = ContentScale.Crop,
                        shape = cardShape,
                        targetSize = SmartImageExploreCardTargetSize,
                        placeholderResId = 0,
                        errorResId = 0,
                        modifier = Modifier.fillMaxSize()
                    )

                    if (badgeText != null) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(8.dp)
                        ) {
                            Text(
                                badgeText,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.Black),
                                color = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }

                    if (isCurrentPlaying) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.45f)),
                            contentAlignment = Alignment.Center
                        ) {
                            PlayingWaveBars(waveColor = Color.White, containerColor = Color.Transparent)
                        }
                    }
                }
            }

            Surface(
                onClick = onMoreClick,
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.55f),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(28.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Rounded.MoreVert,
                        contentDescription = "More",
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }


        }

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
            color = if (isCurrentPlaying) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun FeedPlaylistCard(
    title: String,
    subtitle: String,
    artworkUrl: String?,
    badgeText: String? = null,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    onPlayClick: (() -> Unit)? = null,
    onMoreClick: (() -> Unit)? = null
) {
    val haptics = LocalHapticFeedback.current
    val cardShape = ShapeCache.smooth20

    Column(
        modifier = Modifier
            .width(156.dp)
            .bounceClick(
                scaleDown = 0.96f,
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                },
                onLongClick = onLongClick?.let { action ->
                    {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        action()
                    }
                }
            )
    ) {
        Box(modifier = Modifier.size(156.dp)) {
            Surface(
                shape = cardShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxSize()
            ) {
                Box(Modifier.fillMaxSize()) {
                    if (!artworkUrl.isNullOrBlank()) {
                        SmartImage(
                            model = artworkUrl,
                            contentDescription = title,
                            contentScale = ContentScale.Crop,
                            shape = cardShape,
                            targetSize = SmartImageExploreCardTargetSize,
                            placeholderResId = 0,
                            errorResId = 0,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Filled.Album,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(44.dp)
                            )
                        }
                    }

                    if (badgeText != null) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(8.dp)
                        ) {
                            Text(
                                badgeText,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.Black),
                                color = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }

            if (onMoreClick != null) {
                Surface(
                    onClick = onMoreClick,
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.55f),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(28.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Rounded.MoreVert,
                            contentDescription = "More",
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }


        }

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ShelfArtistCard(
    artist: FeedArtist,
    onClick: () -> Unit,
    onRadioClick: (() -> Unit)? = null
) {
    val haptics = LocalHapticFeedback.current
    val cardShape = ShapeCache.smooth20

    Column(
        modifier = Modifier
            .width(156.dp)
            .bounceClick(scaleDown = 0.96f) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
    ) {
        Box(
            modifier = Modifier
                .size(156.dp)
                .clip(cardShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center
        ) {
            val artistAvatarShape = CircleShape
            Surface(
                shape = artistAvatarShape,
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                border = androidx.compose.foundation.BorderStroke(
                    1.5.dp,
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                ),
                modifier = Modifier.size(116.dp)
            ) {
                if (!artist.artworkUrl.isNullOrBlank()) {
                    SmartImage(
                        model = artist.artworkUrl,
                        contentDescription = artist.name,
                        contentScale = ContentScale.Crop,
                        shape = artistAvatarShape,
                        targetSize = SmartImageExploreCardTargetSize,
                        placeholderResId = 0,
                        errorResId = 0,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = artist.name.take(1).uppercase(),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.ExtraBold,
                            fontFamily = GoogleSansRounded,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp)
            ) {
                Text(
                    text = "ARTIST",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 0.8.sp
                    ),
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                )
            }

            if (onRadioClick != null) {
                Surface(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onRadioClick()
                    },
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    tonalElevation = 4.dp,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                        .size(36.dp)
                ) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Filled.PlayArrow,
                            contentDescription = "Play radio for ${artist.name}",
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = artist.name,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = "Artist",
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ChartTrackCard(
    rank: Int,
    track: YouTubeMusicTrack,
    isCurrentPlaying: Boolean = false,
    onClick: () -> Unit,
    onMoreClick: (() -> Unit)? = null
) {
    val isTop3 = rank <= 3
    val haptics = LocalHapticFeedback.current

    Surface(
        shape = ShapeCache.smooth16,
        color = if (isTop3) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
        else MaterialTheme.colorScheme.surfaceContainerHigh,
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            if (isTop3) MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)
        ),
        modifier = Modifier
            .width(280.dp)
            .height(72.dp)
            .bounceClick(scaleDown = 0.97f) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 14.dp, end = 10.dp, top = 8.dp, bottom = 8.dp)
        ) {
            Text(
                text = String.format(Locale.getDefault(), "%02d", rank),
                style = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp),
                fontWeight = FontWeight.Black,
                color = if (isTop3) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.width(36.dp)
            )

            Box(modifier = Modifier.size(52.dp)) {
                Surface(
                    shape = ShapeCache.smooth12,
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    modifier = Modifier.fillMaxSize()
                ) {
                    if (!track.artworkUrl.isNullOrBlank()) {
                        SmartImage(
                            model = track.artworkUrl,
                            contentDescription = track.title,
                            contentScale = ContentScale.Crop,
                            shape = ShapeCache.smooth12,
                            targetSize = SmartImageListTargetSize,
                            placeholderResId = 0,
                            errorResId = 0,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
                if (isCurrentPlaying) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.45f), shape = RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        PlayingWaveBars(waveColor = Color.White, containerColor = Color.Transparent)
                    }
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                    color = if (isCurrentPlaying) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = track.artist,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (onMoreClick != null) {
                IconButton(
                    onClick = onMoreClick,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        Icons.Rounded.MoreVert,
                        contentDescription = "More",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SpotlightHeroCard(
    spotlight: FeedSpotlight,
    onPlayRadio: () -> Unit,
    onOpenArtist: () -> Unit
) {
    val heroAvatarShape = CircleShape
    Card(
        shape = ShapeCache.smooth28,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        elevation = CardDefaults.cardElevation(defaultElevation = if (isSystemInDarkTheme()) 2.dp else 0.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            if (!spotlight.artworkUrl.isNullOrBlank()) {
                SmartImage(
                    model = spotlight.artworkUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    targetSize = SmartImageLargeCardTargetSize,
                    placeholderResId = 0,
                    errorResId = 0,
                    modifier = Modifier
                        .matchParentSize()
                        .alpha(0.22f)
                )
            }
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                                MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.75f),
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            )
                        )
                    )
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                Icons.Filled.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                stringResource(R.string.explore_artist_spotlight_badge),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.2.sp
                                ),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Surface(
                            onClick = onOpenArtist,
                            shape = heroAvatarShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHighest,
                            modifier = Modifier.size(72.dp)
                        ) {
                            if (!spotlight.artworkUrl.isNullOrBlank()) {
                                SmartImage(
                                    model = spotlight.artworkUrl,
                                    contentDescription = spotlight.artistName,
                                    contentScale = ContentScale.Crop,
                                    shape = heroAvatarShape,
                                    targetSize = SmartImageExploreCardTargetSize,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = spotlight.artistName,
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = GoogleSansRounded
                                ),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            spotlight.topTrackTitle?.takeIf(String::isNotBlank)?.let { title ->
                                Text(
                                    text = stringResource(R.string.explore_top_track_prefix, title),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onPlayRadio,
                            shape = ShapeCache.smoothPill,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier.weight(1f).height(42.dp)
                        ) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.explore_btn_artist_radio), fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }

                        FilledTonalButton(
                            onClick = onOpenArtist,
                            shape = ShapeCache.smoothPill,
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                contentColor = MaterialTheme.colorScheme.onSurface
                            ),
                            modifier = Modifier.weight(1f).height(42.dp)
                        ) {
                            Text(stringResource(R.string.explore_btn_view_artist), fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ArtistAvatarCard(
    artist: FeedArtist,
    isTop: Boolean = false,
    onClick: () -> Unit
) {
    val haptics = LocalHapticFeedback.current
    val avatarShape = CircleShape
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(96.dp)
            .bounceClick(scaleDown = 0.94f) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
    ) {
        Box(modifier = Modifier.size(88.dp), contentAlignment = Alignment.Center) {
            Surface(
                shape = avatarShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = if (isTop) androidx.compose.foundation.BorderStroke(
                    2.dp,
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.75f)
                ) else androidx.compose.foundation.BorderStroke(
                    1.dp,
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                ),
                modifier = Modifier.size(84.dp)
            ) {
                if (!artist.artworkUrl.isNullOrBlank()) {
                    SmartImage(
                        model = artist.artworkUrl,
                        contentDescription = artist.name,
                        contentScale = ContentScale.Crop,
                        shape = avatarShape,
                        targetSize = SmartImageIntermediateTargetSize,
                        placeholderResId = 0,
                        errorResId = 0,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = artist.name.take(1).uppercase(),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            if (isTop) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.align(Alignment.BottomEnd)
                ) {
                    Icon(
                        Icons.Filled.Whatshot,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.padding(4.dp).size(12.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = artist.name,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp, fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 2.dp)
        )
    }
}

@Composable
private fun FriendAvatarCard(friend: FriendEntry) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.width(80.dp)
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.size(60.dp)
        ) {
            if (!friend.avatarUrl.isNullOrBlank()) {
                SmartImage(
                    model = friend.avatarUrl,
                    contentDescription = friend.displayName,
                    contentScale = ContentScale.Crop,
                    shape = CircleShape,
                    targetSize = SmartImageCompactListTargetSize,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = friend.displayName.take(1).uppercase(),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = friend.displayName,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun FeedFooter(lastUpdatedMillis: Long) {
    val updatedText = remember(lastUpdatedMillis) {
        if (lastUpdatedMillis <= 0L) "Updated recently"
        else {
            val diffMinutes = (System.currentTimeMillis() - lastUpdatedMillis) / 60000L
            when {
                diffMinutes < 1 -> "Updated just now"
                diffMinutes < 60 -> "Updated $diffMinutes mins ago"
                else -> "Updated today"
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 24.dp, horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = "PixelMusic • Powered by LastWave Feed Engine",
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
            textAlign = TextAlign.Center
        )
        Text(
            text = updatedText,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
            textAlign = TextAlign.Center
        )
    }
}


@Composable
fun AnimatedSparklesIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    FilledIconButton(
        onClick = onClick,
        modifier = modifier.size(40.dp),
        shape = CircleShape,
        colors = IconButtonDefaults.filledIconButtonColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
        )
    ) {
        Icon(
            imageVector = Icons.Filled.AutoAwesome,
            contentDescription = "Smart Mix",
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
fun LibraryPlaylistCard(
    playlist: Playlist,
    playerViewModel: PlayerViewModel,
    onClick: () -> Unit
) {
    val previewSongIds = remember(playlist.songIds) {
        playlist.songIds.take(4)
    }
    var playlistSongs by remember(previewSongIds) {
        mutableStateOf<List<Song>?>(if (previewSongIds.isEmpty()) emptyList() else null)
    }
    LaunchedEffect(previewSongIds) {
        if (previewSongIds.isNotEmpty()) {
            playlistSongs = playerViewModel.getSongs(previewSongIds)
        }
    }

    val dominantColor = playlist.coverColorArgb?.let { Color(it) } ?: MaterialTheme.colorScheme.secondaryContainer
    val cardBgColor = MaterialTheme.colorScheme.surfaceContainerHigh
    val isDarkTheme = isSystemInDarkTheme()
    val blendedBgColor = remember(dominantColor, cardBgColor, isDarkTheme) {
        val blendFraction = if (isDarkTheme) 0.18f else 0.35f
        androidx.compose.ui.graphics.lerp(cardBgColor, dominantColor, blendFraction)
    }

    val cardShape = ShapeCache.smooth20
    val thumbShape = ShapeCache.smooth14

    Card(
        modifier = Modifier
            .width(260.dp)
            .height(120.dp)
            .bounceClick(scaleDown = 0.96f) { onClick() },
        shape = cardShape,
        colors = CardDefaults.cardColors(containerColor = blendedBgColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                dominantColor.copy(alpha = 0.22f),
                                Color.Transparent
                            )
                        )
                    )
            )

            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(96.dp)
                        .clip(thumbShape)
                ) {
                    PlaylistCover(
                        playlist = playlist,
                        playlistSongs = playlistSongs ?: emptyList(),
                        modifier = Modifier.fillMaxSize(),
                        size = 96.dp
                    )

                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(4.dp)
                            .size(28.dp)
                            .background(
                                color = MaterialTheme.colorScheme.primary,
                                shape = CircleShape
                            )
                            .clickable {
                                playlistSongs?.let { songs ->
                                    if (songs.isNotEmpty()) {
                                        playerViewModel.playSongs(songs, songs.first(), playlist.name)
                                    }
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = "Play",
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(
                    modifier = Modifier.fillMaxHeight(),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = playlist.name,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = (-0.2).sp
                            ),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        val countText = if (playlist.displaySongCount != null) {
                            "${playlist.displaySongCount} songs"
                        } else {
                            "${playlist.songIds.size} songs"
                        }
                        Text(
                            text = countText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                        )
                    }

                    val sourceLabel = if (playlist.source == "YOUTUBE") "YouTube" else "Library"
                    val badgeBg = if (playlist.source == "YOUTUBE") {
                        MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.6f)
                    } else {
                        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f)
                    }
                    val badgeText = if (playlist.source == "YOUTUBE") {
                        MaterialTheme.colorScheme.onTertiaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    }

                    Box(
                        modifier = Modifier
                            .background(badgeBg, shape = RoundedCornerShape(8.dp))
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = sourceLabel,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = badgeText
                        )
                    }
                }
            }
        }
    }
}

private fun isBentoSection(title: String, itemSize: Int): Boolean {
    val t = title.lowercase()
    return itemSize >= 4 && (
        t.contains("featured") ||
        t.contains("supermix") ||
        t.contains("curated") ||
        t.contains("mixed for you")
    )
}

@Composable
private fun SimilarArtistsCarousel(
    section: HomePage.Section,
    navController: NavController
) {
    val artists = remember(section.items) { section.items.filterIsInstance<ArtistItem>() }
    if (artists.isEmpty()) return

    FeedSectionHeader(
        title = section.title,
        subtitle = section.label ?: "Similar artists & recommendations"
    )
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.padding(top = 8.dp)
    ) {
        items(artists, key = { artist -> "sim_${section.title}_${artist.id}" }, contentType = { "artist_avatar" }) { artist ->
            ArtistAvatarCard(
                artist = FeedArtist(
                    name = artist.title,
                    browseId = artist.id,
                    artworkUrl = artist.thumbnail
                ),
                isTop = false,
                onClick = {
                    navController.navigateSafely(Screen.ArtistDetail.createRoute(artist.id))
                }
            )
        }
    }
}

@Composable
private fun LibrarySwipeableCarousel(
    section: HomePage.Section,
    navController: NavController,
    playerViewModel: PlayerViewModel,
    exploreViewModel: ExploreViewModel,
    currentSongId: String? = null,
    isPlaying: Boolean = false
) {
    val items = remember(section.items) { section.items.take(6) }
    if (items.isEmpty()) return
    val pagerState = rememberPagerState(pageCount = { items.size })
    val scope = rememberCoroutineScope()
    val songItems = remember(items) { items.filterIsInstance<SongItem>() }
    val songTracks = remember(songItems) {
        songItems.map { s ->
            YouTubeMusicTrack(
                videoId = s.id,
                title = s.title,
                artist = s.artists.firstOrNull()?.name ?: "Unknown artist",
                album = s.album?.name,
                artworkUrl = s.thumbnail
            )
        }
    }

    val playItemAction = remember(songTracks, section.title) {
        { item: YTItem ->
            when (item) {
                is SongItem -> {
                    val track = songTracks.firstOrNull { it.videoId == item.id } ?: YouTubeMusicTrack(
                        videoId = item.id,
                        title = item.title,
                        artist = item.artists.firstOrNull()?.name ?: "Unknown artist",
                        album = item.album?.name,
                        artworkUrl = item.thumbnail
                    )
                    val idx = songTracks.indexOfFirst { it.videoId == item.id }
                    if (idx >= 0) {
                        exploreViewModel.playTracksQueue(songTracks, idx, playerViewModel, section.title)
                    } else {
                        playerViewModel.showAndPlaySong(track.toSong(), listOf(track.toSong()), section.title)
                    }
                }
                is AlbumItem -> navController.navigateSafely(Screen.AlbumDetail.createRoute(item.browseId))
                is ArtistItem -> navController.navigateSafely(Screen.ArtistDetail.createRoute(item.id))
                is PlaylistItem -> navController.navigateSafely(Screen.PlaylistDetail.createRoute(item.id))
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        FeedSectionHeader(
            title = section.title,
            subtitle = section.label ?: "Curated mix for your taste",
            actionText = if (songTracks.isNotEmpty()) "Play all" else null,
            actionIcon = if (songTracks.isNotEmpty()) Icons.Filled.PlayArrow else null,
            onActionClick = if (songTracks.isNotEmpty()) {
                { exploreViewModel.playTracksQueue(songTracks, 0, playerViewModel, section.title) }
            } else null
        )

        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
            pageSpacing = 12.dp,
            beyondViewportPageCount = 1
        ) { page ->
            val item = items[page]
            val isItemPlaying = remember(item, currentSongId, isPlaying) {
                isPlaying && when (item) {
                    is SongItem -> currentSongId == item.id || currentSongId == "youtube_${item.id}"
                    else -> false
                }
            }
            LibraryCarouselCard(
                item = item,
                isCurrentPlaying = isItemPlaying,
                onClick = { playItemAction(item) },
                onActionClick = {
                    if (isItemPlaying) {
                        playerViewModel.playPause()
                    } else {
                        playItemAction(item)
                    }
                }
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            repeat(items.size) { page ->
                val isSelected = pagerState.currentPage == page
                val animatedWidth by animateDpAsState(
                    targetValue = if (isSelected) 22.dp else 6.dp,
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                    label = "carousel_dot_w"
                )
                val animatedColor by animateColorAsState(
                    targetValue = if (isSelected) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.surfaceContainerHighest,
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                    label = "carousel_dot_c"
                )
                Box(
                    modifier = Modifier
                        .padding(horizontal = 3.dp)
                        .height(6.dp)
                        .width(animatedWidth)
                        .clip(CircleShape)
                        .background(animatedColor)
                        .clickable { scope.launch { pagerState.animateScrollToPage(page) } }
                )
            }
        }
    }
}

@Composable
private fun LibraryCarouselCard(
    item: YTItem,
    isCurrentPlaying: Boolean,
    onClick: () -> Unit,
    onActionClick: () -> Unit
) {
    val title = when (item) {
        is SongItem -> item.title
        is AlbumItem -> item.title
        is ArtistItem -> item.title
        is PlaylistItem -> item.title
    }
    val subtitle = when (item) {
        is SongItem -> item.artists.joinToString { it.name }
        is AlbumItem -> item.artists?.joinToString { it.name } ?: "Album"
        is ArtistItem -> "Artist"
        is PlaylistItem -> item.songCountText ?: "Mix"
    }
    val thumbnail: String? = when (item) {
        is SongItem -> item.thumbnail
        is AlbumItem -> item.thumbnail
        is ArtistItem -> item.thumbnail
        is PlaylistItem -> item.thumbnail
    }
    val (badgeText, badgeIcon) = when {
        isCurrentPlaying -> "PLAYING" to Icons.Rounded.GraphicEq
        item is PlaylistItem -> {
            if (item.shuffleEndpoint != null) "MIX" to Icons.AutoMirrored.Rounded.QueueMusic
            else "PLAYLIST" to Icons.AutoMirrored.Rounded.QueueMusic
        }
        item is AlbumItem -> "ALBUM" to Icons.Rounded.Album
        item is ArtistItem -> "ARTIST" to Icons.Rounded.Person
        else -> "FOR YOU" to Icons.Rounded.AutoAwesome
    }

    val actionLabel = when {
        isCurrentPlaying -> "Playing"
        item is SongItem -> "Play"
        item is AlbumItem -> "Album"
        item is ArtistItem -> "Artist"
        else -> "Listen"
    }
    val actionIcon = if (isCurrentPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow

    val isArtist = item is ArtistItem
    val artShape = remember(isArtist) {
        if (isArtist) CircleShape else ShapeCache.smooth20
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .height(168.dp)
            .bounceClick(scaleDown = 0.98f) { onClick() },
        shape = ShapeCache.smooth24,
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Surface(
                    shape = CircleShape,
                    color = if (isCurrentPlaying) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.75f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = badgeIcon,
                            contentDescription = null,
                            modifier = Modifier.size(12.dp),
                            tint = if (isCurrentPlaying) MaterialTheme.colorScheme.onPrimaryContainer
                            else MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 0.8.sp,
                                fontSize = 10.5.sp
                            ),
                            color = if (isCurrentPlaying) MaterialTheme.colorScheme.onPrimaryContainer
                            else MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }

                Column(
                    modifier = Modifier.padding(vertical = 4.dp),
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontFamily = GoogleSansRounded,
                            letterSpacing = (-0.2).sp,
                            lineHeight = 21.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (subtitle.isNotBlank()) {
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = 12.5.sp
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Surface(
                    shape = CircleShape,
                    color = if (isCurrentPlaying) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.primary,
                    onClick = onActionClick,
                    modifier = Modifier.height(34.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = actionIcon,
                            contentDescription = actionLabel,
                            modifier = Modifier.size(15.dp),
                            tint = if (isCurrentPlaying) MaterialTheme.colorScheme.onPrimaryContainer
                            else MaterialTheme.colorScheme.onPrimary
                        )
                        Text(
                            text = actionLabel,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.Bold
                            ),
                            color = if (isCurrentPlaying) MaterialTheme.colorScheme.onPrimaryContainer
                            else MaterialTheme.colorScheme.onPrimary
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .size(132.dp)
                    .clip(artShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            ) {
                if (!thumbnail.isNullOrBlank()) {
                    SmartImage(
                        model = thumbnail,
                        contentDescription = title,
                        targetSize = SmartImageExploreCardTargetSize,
                        modifier = Modifier.fillMaxSize(),
                        placeholderResId = 0,
                        errorResId = 0,
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (item is ArtistItem) Icons.Rounded.Person else Icons.AutoMirrored.Rounded.QueueMusic,
                            contentDescription = null,
                            modifier = Modifier.size(36.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                        )
                    }
                }

                if (isCurrentPlaying) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.42f)),
                        contentAlignment = Alignment.Center
                    ) {
                        PlayingWaveBars(waveColor = Color.White, containerColor = Color.Transparent)
                    }
                }
            }
        }
    }
}

@Composable
private fun RegionalExploreSection(
    section: HomePage.Section,
    navController: NavController,
    playerViewModel: PlayerViewModel,
    exploreViewModel: ExploreViewModel,
    currentSongId: String?,
    isPlaying: Boolean,
    pureYtMusicOnly: Boolean,
    onSongMoreClick: (Song) -> Unit = {}
) {
    val songs = remember(section.items) { section.items.filterIsInstance<SongItem>() }
    val songTracks = remember(songs) {
        songs.map { s ->
            YouTubeMusicTrack(
                videoId = s.id,
                title = s.title,
                artist = s.artists.firstOrNull()?.name ?: "Unknown artist",
                album = s.album?.name,
                artworkUrl = s.thumbnail
            )
        }
    }
    val songTracksMap = remember(songTracks) {
        songTracks.associateBy { it.videoId }
    }
    val songTrackIndexMap = remember(songTracks) {
        songTracks.mapIndexed { idx, track -> track.videoId to idx }.toMap()
    }

    val subtitle = remember(section.title, section.label) {
        if (!section.label.isNullOrBlank()) {
            section.label
        } else {
            val t = section.title.lowercase()
            when {
                t.contains("listen again") -> "Pick up where you left off"
                t.contains("forgotten") -> "Rediscover previous favorites"
                t.contains("mixed for you") || t.contains("mix") -> "Personalized mixes tailored for you"
                t.contains("quick") -> "Fast picks based on your recent activity"
                else -> null
            }
        }
    }

    val navigationAction: (() -> Unit)? = remember(section.endpoint) {
        section.endpoint?.browseId?.let { browseId ->
            {
                when {
                    browseId.startsWith("UC") || browseId.startsWith("FEmusic_artist") -> {
                        navController.navigateSafely(Screen.ArtistDetail.createRoute(browseId))
                    }
                    browseId.startsWith("VL") || browseId.startsWith("PL") || browseId.startsWith("RD") || browseId.startsWith("FEmusic_playlist") -> {
                        navController.navigateSafely(Screen.PlaylistDetail.createRoute(browseId.removePrefix("VL")))
                    }
                    browseId.startsWith("MPRE") || browseId.startsWith("FEmusic_album") -> {
                        navController.navigateSafely(Screen.AlbumDetail.createRoute(browseId))
                    }
                    else -> {
                        navController.navigateSafely(Screen.PlaylistDetail.createRoute(browseId))
                    }
                }
            }
        }
    }

    val hasSongs = songTracks.isNotEmpty()
    val isKicker = !section.label.isNullOrBlank() && (
        section.label.equals("SIMILAR TO", ignoreCase = true) ||
        section.label.startsWith("SIMILAR TO", ignoreCase = true) ||
        section.label.equals("FOR YOU", ignoreCase = true) ||
        section.label.equals("RECOMMENDED", ignoreCase = true) ||
        section.label.contains("Similar", ignoreCase = true)
    )
    FeedSectionHeader(
        title = section.title,
        subtitle = if (isKicker) null else subtitle,
        kicker = if (isKicker) section.label else null,
        avatarUrl = section.thumbnail,
        actionText = if (hasSongs) "Play all" else null,
        actionIcon = if (hasSongs) Icons.Filled.PlayArrow else null,
        onActionClick = if (hasSongs) {
            { exploreViewModel.playTracksQueue(songTracks, 0, playerViewModel, section.title) }
        } else {
            navigationAction
        },
        onShuffleClick = if (hasSongs && songTracks.size > 1) {
            { exploreViewModel.shuffleTracksQueue(songTracks, playerViewModel, section.title) }
        } else null,
        onAvatarClick = navigationAction
    )

    val isVideoSection = remember(section.title) {
        section.title.contains("video", ignoreCase = true)
    }
    val filteredItems = remember(section.items, isVideoSection, pureYtMusicOnly) {
        if (pureYtMusicOnly) {
            section.items.filterVideo(true)
        } else if (isVideoSection) {
            section.items
        } else {
            section.items.filterVideo(true)
        }
    }

    FeedMediaRow {
        itemsIndexed(
            filteredItems,
            key = { _, item -> "regional_${section.title}_${item.id}" },
            contentType = { _, item ->
                when (item) {
                    is SongItem -> "regional_song"
                    is AlbumItem -> "regional_album"
                    is PlaylistItem -> "regional_playlist"
                    is ArtistItem -> "regional_artist"
                }
            }
        ) { index, item ->
            when (item) {
                is SongItem -> {
                    val track = songTracksMap[item.id] ?: YouTubeMusicTrack(
                        videoId = item.id,
                        title = item.title,
                        artist = item.artists.firstOrNull()?.name ?: "Unknown artist",
                        album = item.album?.name,
                        artworkUrl = item.thumbnail
                    )
                    val songIdx = songTrackIndexMap[item.id] ?: -1
                    FeedTrackCard(
                        title = track.title,
                        subtitle = track.artist,
                        artworkUrl = track.artworkUrl,
                        isCurrentPlaying = isPlaying && currentSongId == "youtube_${track.videoId}",
                        onClick = {
                            if (songIdx >= 0) {
                                exploreViewModel.playTracksQueue(songTracks, songIdx, playerViewModel, section.title)
                            } else {
                                playerViewModel.showAndPlaySong(track.toSong(), listOf(track.toSong()), section.title)
                            }
                        },
                        onPlayClick = {
                            if (songIdx >= 0) {
                                exploreViewModel.playTracksQueue(songTracks, songIdx, playerViewModel, section.title)
                            } else {
                                playerViewModel.showAndPlaySong(track.toSong(), listOf(track.toSong()), section.title)
                            }
                        },
                        onMoreClick = {
                            onSongMoreClick(track.toSong())
                        }
                    )
                }
                is AlbumItem -> {
                    FeedPlaylistCard(
                        title = item.title,
                        subtitle = item.artists?.firstOrNull()?.name ?: "Album",
                        artworkUrl = item.thumbnail,
                        badgeText = "ALBUM",
                        onClick = {
                            navController.navigateSafely(Screen.AlbumDetail.createRoute(item.browseId))
                        },
                        onPlayClick = {
                            if (item.playlistId.isNotBlank()) {
                                playerViewModel.playRadio(
                                    unshoo.ianshulyadav.pixelmusic.innertube.models.WatchEndpoint(playlistId = item.playlistId),
                                    item.title
                                )
                            } else {
                                navController.navigateSafely(Screen.AlbumDetail.createRoute(item.browseId))
                            }
                        }
                    )
                }
                is PlaylistItem -> {
                    FeedPlaylistCard(
                        title = item.title,
                        subtitle = item.author?.name ?: "Playlist",
                        artworkUrl = item.thumbnail,
                        badgeText = if (item.shuffleEndpoint != null) "MIX" else "PLAYLIST",
                        onClick = {
                            navController.navigateSafely(Screen.PlaylistDetail.createRoute(item.id))
                        },
                        onPlayClick = {
                            item.playEndpoint?.let { ep ->
                                playerViewModel.playRadio(ep, item.title)
                            } ?: playerViewModel.playRadio(
                                unshoo.ianshulyadav.pixelmusic.innertube.models.WatchEndpoint(playlistId = item.id),
                                item.title
                            )
                        }
                    )
                }
                is ArtistItem -> {
                    ShelfArtistCard(
                        artist = FeedArtist(item.title, item.id, item.thumbnail),
                        onClick = {
                            navController.navigateSafely(Screen.ArtistDetail.createRoute(item.id))
                        },
                        onRadioClick = {
                            exploreViewModel.playArtistRadio(FeedArtist(item.title, item.id, item.thumbnail), playerViewModel)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun ExploreCategoryChipsRow(
    categories: List<String>,
    selectedCategory: String,
    onCategorySelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    if (categories.isEmpty()) return
    val haptics = LocalHapticFeedback.current
    val motionScheme = MaterialTheme.motionScheme
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(categories, key = { it }, contentType = { "category_chip" }) { category ->
            val isSelected = category.equals(selectedCategory, ignoreCase = true)
            val containerColor by animateColorAsState(
                targetValue = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                animationSpec = motionScheme.defaultEffects(),
                label = "cat_container"
            )
            val contentColor by animateColorAsState(
                targetValue = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                animationSpec = motionScheme.defaultEffects(),
                label = "cat_content"
            )
            val pillScale by animateFloatAsState(
                targetValue = if (isSelected) 1.04f else 1.0f,
                animationSpec = motionScheme.fastSpatial<Float>(),
                label = "cat_scale"
            )

            Surface(
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onCategorySelect(category)
                },
                shape = ShapeCache.smoothPill,
                color = containerColor,
                contentColor = contentColor,
                shadowElevation = 0.dp,
                tonalElevation = if (isSelected) 3.dp else 0.dp,
                modifier = Modifier
                    .defaultMinSize(minHeight = 38.dp)
                    .graphicsLayer {
                        scaleX = pillScale
                        scaleY = pillScale
                    }
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = formatCategoryTitle(category),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
internal fun formatCategoryTitle(category: String): String {
    return when (category.lowercase(java.util.Locale.ROOT).trim()) {
        "all" -> stringResource(R.string.explore_chip_all)
        "local" -> stringResource(R.string.explore_chip_local)
        "podcasts" -> stringResource(R.string.explore_chip_podcasts)
        "feel good", "feelgood" -> stringResource(R.string.explore_chip_feel_good)
        "energize" -> stringResource(R.string.explore_chip_energize)
        "relax" -> stringResource(R.string.explore_chip_relax)
        "workout" -> stringResource(R.string.explore_chip_workout)
        "commute" -> stringResource(R.string.explore_chip_commute)
        "focus" -> stringResource(R.string.explore_chip_focus)
        "romance" -> "Romance"
        "party" -> "Party"
        else -> category.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.ROOT) else it.toString() }
    }
}

