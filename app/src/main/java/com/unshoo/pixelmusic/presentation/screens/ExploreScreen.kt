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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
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
import com.unshoo.pixelmusic.data.feed.HomeShelfClassifier
import com.unshoo.pixelmusic.data.feed.toSong
import com.unshoo.pixelmusic.data.model.Playlist
import com.unshoo.pixelmusic.data.model.Song
import com.unshoo.pixelmusic.presentation.components.MiniPlayerHeight
import com.unshoo.pixelmusic.presentation.components.PlayingWaveBars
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
import com.unshoo.pixelmusic.presentation.components.explore.ExploreArtistFeatureRail
import com.unshoo.pixelmusic.presentation.components.explore.ExploreArtistShowcaseItem
import com.unshoo.pixelmusic.presentation.components.explore.ExploreArtistShowcaseRail
import com.unshoo.pixelmusic.presentation.components.explore.ExploreCategoryChips
import com.unshoo.pixelmusic.presentation.components.explore.ExploreCommunityCard
import com.unshoo.pixelmusic.presentation.components.explore.ExploreCommunityRail
import com.unshoo.pixelmusic.presentation.components.explore.ExploreHeaderAction
import com.unshoo.pixelmusic.presentation.components.explore.ExploreListSheet
import com.unshoo.pixelmusic.presentation.components.explore.ExploreMixedRail
import com.unshoo.pixelmusic.presentation.components.explore.ExploreShelfHeader
import com.unshoo.pixelmusic.presentation.components.explore.ExploreSimilarShelfHeader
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
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import unshoo.ianshulyadav.pixelmusic.innertube.models.AlbumItem
import unshoo.ianshulyadav.pixelmusic.innertube.models.ArtistItem
import unshoo.ianshulyadav.pixelmusic.innertube.models.PlaylistItem
import unshoo.ianshulyadav.pixelmusic.innertube.models.SongItem
import unshoo.ianshulyadav.pixelmusic.innertube.models.YTItem
import unshoo.ianshulyadav.pixelmusic.innertube.models.filterVideo
import unshoo.ianshulyadav.pixelmusic.innertube.pages.HomePage
import com.unshoo.pixelmusic.data.remote.youtube.toNativeSong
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
    val selectedCategory = exploreUiState.selectedFilter
    val quickPicksRaw by quickPicksViewModel.quickPicks.collectAsStateWithLifecycle()
    val ytHomeQuickPicks = exploreUiState.preparedYtHomeQuickPicks
    val effectiveQuickPicks = when {
        !isEffectivelyOnline -> ytHomeQuickPicks.ifEmpty { quickPicksRaw }
        !selectedCategory.equals("All", ignoreCase = true) -> quickPicksRaw.ifEmpty { ytHomeQuickPicks }
        ytHomeQuickPicks.isNotEmpty() -> ytHomeQuickPicks
        else -> quickPicksRaw
    }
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
    val queueName by remember(playerViewModel) {
        playerViewModel.playerUiState.map { it.currentQueueSourceName }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = playerViewModel.playerUiState.value.currentQueueSourceName)
    val currentSongId by remember(playerViewModel) {
        playerViewModel.stablePlayerState.map { it.currentSong?.id }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = playerViewModel.stablePlayerState.value.currentSong?.id)

    val selectedSongForInfo by playerViewModel.selectedSongForInfo.collectAsStateWithLifecycle()
    var showSongInfoBottomSheet by remember { mutableStateOf(false) }
    var showPlaylistBottomSheet by remember { mutableStateOf(false) }
    var playlistSheetSongs by remember { mutableStateOf<List<Song>>(emptyList()) }
    val favoriteSongIds by playerViewModel.favoriteSongIds.collectAsStateWithLifecycle()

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
    val currentExploreUiState by rememberUpdatedState(exploreUiState)
    LaunchedEffect(listState, selectedCategory, isLocalSelected, isEffectivelyOnline) {
        if (isLocalSelected || !isEffectivelyOnline) return@LaunchedEffect
        snapshotFlow {
            val layout = listState.layoutInfo
            val lastVisibleIndex = layout.visibleItemsInfo.lastOrNull()?.index ?: -1
            val nearEnd = lastVisibleIndex >= (layout.totalItemsCount - 3).coerceAtLeast(0)
            val feed = currentExploreUiState.legacyState
            if (nearEnd && feed != null && feed.isAdvancedExploreEnabled && !feed.isLoading && !feed.isRefreshing) {
                feed.homePageContinuation
            } else {
                null
            }
        }
            .distinctUntilChanged()
            .collect { continuation ->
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
    var releaseToBlock by remember { mutableStateOf<YTItem?>(null) }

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

    val ytSpeedDialItems = exploreUiState.preparedSpeedDialItems
    val paletteStyle by playerViewModel.albumArtPaletteStyle.collectAsStateWithLifecycle()
    val isDarkTheme = com.unshoo.pixelmusic.ui.theme.LocalPixelMusicDarkTheme.current
    // Warm both ARGB and Material card palettes off the main thread in page order (including the
    // first YouTube Music shelves) so cards render coloured immediately with zero scroll hitch.
    val cardArtworkUrls = remember(
        allFeed, ytSpeedDialItems, mixesToDisplay, artistsForYou, albumsForYou,
        chartPlaylistsAndAlbums, recentlyAddedToDisplay, otherHomeSections,
    ) {
        buildList {
            ytSpeedDialItems.forEach { add(it.thumbnail) }
            allFeed.speedDial.forEach { add(it.albumArtUriString) }
            mixesToDisplay.forEach { add(it.seed.artworkUrl) }
            allFeed.because.forEach { add(it.artworkUrl) }
            artistsForYou.forEach { add(it.artworkUrl) }
            allFeed.freshFinds.forEach { add(it.artworkUrl) }
            recentlyAddedToDisplay.forEach { add(it.albumArtUriString) }
            allFeed.jumpBackIn.forEach { add(it.artworkUrl) }
            albumsForYou.forEach { add(it.artworkUrl) }
            chartPlaylistsAndAlbums.take(10).forEach { add(it.artworkUrl) }
            allFeed.heavyRotation.forEach { add(it.artworkUrl) }
            otherHomeSections.take(6).forEach { section ->
                section.thumbnail?.let(this::add)
                section.items.take(8).forEach { item -> add(item.thumbnail) }
            }
        }.filterNotNull().filter { it.isNotBlank() }
    }
    LaunchedEffect(cardArtworkUrls, paletteStyle, isDarkTheme) {
        com.unshoo.pixelmusic.presentation.components.explore.prefetchExploreCardColors(
            context = context,
            artworkUrls = cardArtworkUrls,
            paletteStyle = paletteStyle,
            isDark = isDarkTheme,
        )
    }
    val speedDialAlbums = remember(albumsForYou) {
        albumsForYou.filter { !it.browseId.isNullOrBlank() }.take(2)
    }
    val baseSpeedDialEntries: List<SpeedDialEntry> = remember(speedDialSongs, speedDialAlbums) {
        val songEntries = speedDialSongs.map { song ->
            SpeedDialEntry.SongEntry(
                song,
                trackCard(song.id, song.title, song.displayArtist, song.albumArtUriString, song.id, null)
                    .copy(isCurrent = false, isPlaying = false)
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
    // Overlay playback flags separately so play/pause never re-runs artwork lookups.
    val speedDialEntries: List<SpeedDialEntry> = remember(baseSpeedDialEntries, currentSongId, isPlaying) {
        baseSpeedDialEntries.map { entry ->
            when (entry) {
                is SpeedDialEntry.SongEntry -> {
                    val current = currentSongId != null && currentSongId == entry.song.id
                    entry.copy(card = entry.card.copy(isCurrent = current, isPlaying = current && isPlaying))
                }
                is SpeedDialEntry.AlbumEntry -> entry
            }
        }
    }

    // "See all" sheet currently open, if any.
    var sheetSpec by remember { mutableStateOf<ExploreSheetSpec?>(null) }

    // Opens a YouTube Music browse id (artist, playlist or album page).
    val openBrowseId: (String) -> Unit = { browseId ->
        when {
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

    fun ytCard(item: YTItem, includeTypeLabel: Boolean = false): ExploreCardItem = when (item) {
        is SongItem -> {
            val artists = item.artists.joinToString { it.name }.takeIf { it.isNotBlank() }
            val subtitle = when {
                includeTypeLabel && artists != null -> "Song · $artists"
                includeTypeLabel -> "Song"
                else -> artists.orEmpty()
            }
            trackCard(item.id, item.title, subtitle, item.thumbnail, "youtube_${item.id}")
        }
        is AlbumItem -> {
            val artistName = item.artists?.firstOrNull()?.name?.takeIf { it.isNotBlank() }
            val subtitle = when {
                includeTypeLabel && artistName != null -> "Album · $artistName"
                artistName != null -> artistName
                else -> "Album"
            }
            ExploreCardItem(item.browseId, item.title, subtitle, item.thumbnail)
        }
        is PlaylistItem -> {
            val authorName = item.author?.name?.takeIf { it.isNotBlank() } ?: item.songCountText?.takeIf { it.isNotBlank() }
            val subtitle = when {
                includeTypeLabel && authorName != null -> "Playlist · $authorName"
                authorName != null -> authorName
                else -> "Playlist"
            }
            ExploreCardItem(item.id, item.title, subtitle, item.thumbnail)
        }
        is ArtistItem -> ExploreCardItem(item.id, item.title, "Artist", item.thumbnail, isArtist = true)
    }

    // Seed songs already in memory so "Artists for You" showcase cards render tracks immediately.
    val artistSeedSongs = remember(quickPicks, freshFindsToDisplay, heavyToDisplay, feedData.becauseYouListenTo, recentlyAddedToDisplay) {
        (quickPicks +
            freshFindsToDisplay.map { it.toSong() } +
            heavyToDisplay.map { it.toSong() } +
            feedData.becauseYouListenTo?.items.orEmpty().map { it.toSong() } +
            recentlyAddedToDisplay)
            .distinctBy { it.id }
    }
    val artistTracksState by produceState(
        initialValue = ArtistTracksUiState(tracksByKey = emptyMap(), isLoading = artistsForYou.isNotEmpty()),
        artistsForYou,
        artistSeedSongs,
        isEffectivelyOnline,
        pureYtMusicOnly,
    ) {
        if (artistsForYou.isEmpty()) {
            value = ArtistTracksUiState(tracksByKey = emptyMap(), isLoading = false)
            return@produceState
        }
        val seeded = exploreViewModel.loadArtistTopTracks(
            artists = artistsForYou,
            seedSongs = artistSeedSongs,
            online = false,
            pureYtMusicOnly = pureYtMusicOnly,
        )
        value = ArtistTracksUiState(tracksByKey = seeded, isLoading = isEffectivelyOnline)
        if (isEffectivelyOnline) {
            val fetched = exploreViewModel.loadArtistTopTracks(
                artists = artistsForYou,
                seedSongs = artistSeedSongs,
                online = true,
                pureYtMusicOnly = pureYtMusicOnly,
            )
            value = ArtistTracksUiState(tracksByKey = fetched, isLoading = false)
        }
    }

    // "From your library": your playlists as tiles (cover, or the first song's artwork).
    // A cover that was removed or is blank does not count; Telegram and local playlists
    // usually have none, so their songs are loaded (not just looked up in memory, which is
    // empty until the library has loaded) and the first song with artwork is used.
    val libraryCards by produceState(
        initialValue = exploreUiState.libraryPlaylists.map { playlist ->
            val count = playlist.displaySongCount ?: playlist.songIds.size
            val fastCover = playlist.coverImageUri?.takeIf { it.isNotBlank() && it != "__REMOVED__" }
            ExploreCardItem(playlist.id, playlist.name, "$count songs", fastCover)
        },
        exploreUiState.libraryPlaylists,
    ) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            exploreUiState.libraryPlaylists.map { playlist ->
                val art = playlist.validCoverUri() ?: runCatching {
                    playerViewModel.getSongs(playlist.songIds.take(8))
                        .firstNotNullOfOrNull { song -> song.albumArtUriString?.takeIf { it.isNotBlank() } }
                }.getOrNull()
                val count = playlist.displaySongCount ?: playlist.songIds.size
                ExploreCardItem(playlist.id, playlist.name, "$count songs", art)
            }
        }
    }

    // "From the community": YouTube Music's community playlists with their first tracks.
    val communitySection = remember(otherHomeSections) {
        otherHomeSections.firstOrNull { section ->
            section.title.contains("community", ignoreCase = true) && section.items.any { it is PlaylistItem }
        }
    }
    val ytShelves = remember(otherHomeSections, communitySection, libraryCards) {
        val hasLocalLibrary = libraryCards.isNotEmpty()
        otherHomeSections.filterNot { section ->
            section === communitySection ||
                (hasLocalLibrary && (
                    section.title.equals("from your library", ignoreCase = true) ||
                        section.title.equals("your library", ignoreCase = true)
                    ))
        }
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

    // Enrich "Similar to {artist}" shelves with seed artist radio/shuffle endpoints and related
    // artist profiles ("Fans might also like") when the home shelf only returned playlists/albums.
    val similarShelves = remember(ytShelves) {
        ytShelves.filter { HomeShelfClassifier.isSimilarToShelf(it) }
    }
    val similarEnrichments by produceState(
        initialValue = emptyMap<String, ExploreViewModel.SimilarShelfEnrichment>(),
        similarShelves,
        isEffectivelyOnline,
    ) {
        if (!isEffectivelyOnline || similarShelves.isEmpty()) {
            value = emptyMap()
            return@produceState
        }
        value = kotlinx.coroutines.coroutineScope {
            similarShelves.map { section ->
                async {
                    section.title to exploreViewModel.loadSimilarArtistsForShelf(section)
                }
            }.awaitAll().toMap()
        }
    }

    // Plays an artist's real YouTube Music radio using their exact channel ID (`UC...`).
    val playYtArtistRadio: (ArtistItem?, String, String?) -> Unit = { artist, name, thumb ->
        exploreViewModel.playArtistRadio(
            artist = FeedArtist(name = name, browseId = artist?.id, artworkUrl = thumb),
            playerViewModel = playerViewModel,
            explicitRadioEndpoint = artist?.radioEndpoint,
        )
    }

    // Fetches and shuffles the exact artist's real songs using their channel ID (`UC...`).
    val playYtArtistShuffle: (ArtistItem?, String) -> Unit = { artist, name ->
        exploreViewModel.playArtistShuffle(
            artist = FeedArtist(name = name, browseId = artist?.id, artworkUrl = artist?.thumbnail),
            playerViewModel = playerViewModel,
            isOnline = isEffectivelyOnline,
        )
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
    val strFavorites = stringResource(R.string.explore_section_favorites_to_revisit)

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
                    val exploreJob = exploreViewModel.refreshOnEntry(force = true)
                    val quickPicksJob = quickPicksViewModel.refresh(force = true)
                    val jobsToWait = if (selectedCategory.equals("All", ignoreCase = true)) {
                        listOfNotNull(exploreJob)
                    } else {
                        listOfNotNull(exploreJob, quickPicksJob)
                    }
                    jobsToWait.joinAll()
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
            val hasSections = currentSections.isNotEmpty() || exploreUiState.homePageSections.isNotEmpty()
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
                    hasSections || quickPicks.isNotEmpty() || albumsForYou.isNotEmpty()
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
                            verticalArrangement = Arrangement.spacedBy(24.dp)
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

                        fun mixShelf(
                            key: String,
                            title: String,
                            cards: List<ExploreCardItem>,
                            onSeeAll: (() -> Unit)?,
                            onClick: (Int) -> Unit,
                            onPlayClick: ((Int) -> Unit)? = null,
                        ) {
                            if (cards.isEmpty()) return
                            item(key = key, contentType = "mix_shelf") {
                                ExploreShelfHeader(
                                    title = title,
                                    action = ExploreHeaderAction.SeeAll(onSeeAll ?: { sheetSpec = ExploreSheetSpec(title, cards, false, onClick = onClick) })
                                )
                                ExploreVinylMixRail(items = cards, onItemClick = onClick, onItemPlayClick = onPlayClick)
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

                        fun artistShowcaseShelf(key: String, title: String, artists: List<FeedArtist>) {
                            if (artists.isEmpty()) return
                            item(key = key, contentType = "artist_showcase_shelf") {
                                val displayedArtists = remember(artists) { artists.take(10) }
                                val artistCards = remember(displayedArtists) {
                                    displayedArtists.map { ExploreCardItem(it.browseId ?: it.name, it.name, "Artist", it.artworkUrl, isArtist = true) }
                                }
                                val showcaseItems = remember(displayedArtists, artistCards, artistTracksState, currentSongId, isPlaying, queueName) {
                                    displayedArtists.mapIndexed { idx, artist ->
                                        val artistKey = artist.browseId ?: artist.name
                                        val tracks = artistTracksState.tracksByKey[artistKey].orEmpty()
                                        val isArtistCurrent = currentSongId != null && (
                                            queueName.equals("${artist.name} Radio", ignoreCase = true) ||
                                                queueName.equals(artist.name, ignoreCase = true) ||
                                                tracks.any { currentSongId == "youtube_${it.videoId}" || currentSongId == it.videoId }
                                            )
                                        ExploreArtistShowcaseItem(
                                            artist = artistCards[idx].copy(
                                                isCurrent = isArtistCurrent,
                                                isPlaying = isArtistCurrent && isPlaying,
                                            ),
                                            tracks = tracks.map { track ->
                                                trackCard(
                                                    key = track.videoId,
                                                    title = track.title,
                                                    subtitle = track.artist,
                                                    artworkUrl = track.artworkUrl,
                                                    songId = if (track.videoId.startsWith("youtube_")) track.videoId else "youtube_${track.videoId}",
                                                )
                                            },
                                            isLoadingTracks = artistTracksState.isLoading && tracks.isEmpty(),
                                        )
                                    }
                                }
                                val onArtistClick: (Int) -> Unit = { i ->
                                    val artist = displayedArtists[i]
                                    navController.navigateSafely(Screen.ArtistDetail.createRoute(artist.browseId ?: artist.name))
                                }
                                ExploreShelfHeader(
                                    title = title,
                                    action = ExploreHeaderAction.SeeAll {
                                        sheetSpec = ExploreSheetSpec(title, artistCards, true, onClick = onArtistClick)
                                    }
                                )
                                ExploreArtistShowcaseRail(
                                    items = showcaseItems,
                                    onArtistClick = onArtistClick,
                                    onArtistRadioClick = { idx ->
                                        val artist = displayedArtists[idx]
                                        exploreViewModel.playArtistRadio(artist, playerViewModel)
                                    },
                                    onArtistShuffleClick = { idx ->
                                        val artist = displayedArtists[idx]
                                        exploreViewModel.playArtistShuffle(artist, playerViewModel, isOnline = isEffectivelyOnline)
                                    },
                                    onTrackClick = { artistIndex, trackIndex ->
                                        val artist = displayedArtists[artistIndex]
                                        val artistKey = artist.browseId ?: artist.name
                                        val tracks = artistTracksState.tracksByKey[artistKey].orEmpty()
                                        if (tracks.isNotEmpty()) {
                                            exploreViewModel.playTracksQueue(tracks, trackIndex, playerViewModel, artist.name)
                                        }
                                    },
                                    onTrackLongClick = { artistIndex, trackIndex ->
                                        val artist = displayedArtists[artistIndex]
                                        val artistKey = artist.browseId ?: artist.name
                                        val track = artistTracksState.tracksByKey[artistKey]?.getOrNull(trackIndex)
                                        if (track != null) {
                                            playerViewModel.selectSongForInfo(track.toSong())
                                            showSongInfoBottomSheet = true
                                        }
                                    },
                                )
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
                            if (HomeShelfClassifier.classify(section) == HomeShelfClassifier.Kind.NEW_RELEASES) {
                                val releases = items.filterNot { it.id in blockedReleaseIds }
                                val endpoint = section.endpoint?.takeIf { it.browseId.startsWith("FEmusic_new_releases") }
                                albumShelf(
                                    key = key,
                                    title = section.title,
                                    cards = releases.map { ytCard(it) },
                                    onSeeAll = {
                                        navController.navigateSafely(
                                            Screen.FeedPlaylistDetail.createRoute(
                                                "new_releases",
                                                browseId = endpoint?.browseId,
                                                browseParams = endpoint?.params
                                            )
                                        )
                                    },
                                    onClick = { i -> openYtItem(releases[i], releases, section.title, false) },
                                    onLongClick = { i -> releaseToBlock = releases[i] }
                                )
                                return
                            }
                            val seeAll = section.endpoint?.browseId?.let { browseId -> { openBrowseId(browseId) } }
                            when (ytShelfKind(section, items)) {
                                YtShelfKind.STACK -> {
                                    val tracks = items.filterIsInstance<SongItem>().map { it.toFeedTrack() }
                                    val isDailyDiscover = section.title.contains("daily discover", ignoreCase = true) ||
                                        HomeShelfClassifier.classify(section) == HomeShelfClassifier.Kind.DAILY_DISCOVER
                                    val style = when {
                                        section.title.contains("video", ignoreCase = true) -> SongShelfStyle.VIDEO
                                        isDailyDiscover -> SongShelfStyle.SQUARE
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
                                    artistShelf(key, section.title, artists.map { ExploreCardItem(it.id, it.title, "Artist", it.thumbnail, isArtist = true) }) { i ->
                                        navController.navigateSafely(Screen.ArtistDetail.createRoute(artists[i].id))
                                    }
                                }
                                YtShelfKind.MIXED -> {
                                    val isSimilarTo = HomeShelfClassifier.isSimilarToShelf(section)
                                    val enrichment = if (isSimilarTo) similarEnrichments[section.title] else null
                                    val existingArtistIds = items.filterIsInstance<ArtistItem>().map { it.id }.toSet()
                                    val extraArtists = enrichment?.similarArtists.orEmpty().filterNot { it.id in existingArtistIds }
                                    // Put similar artist profiles and playlists/albums visibly together in the rail.
                                    val existingArtists = items.filterIsInstance<ArtistItem>()
                                    val nonArtists = items.filterNot { it is ArtistItem }
                                    val combinedItems = if (existingArtists.isNotEmpty() || extraArtists.isEmpty()) {
                                        (items + extraArtists).distinctBy { "${it::class.simpleName}:${it.id}" }
                                    } else {
                                        buildList {
                                            val max = maxOf(extraArtists.size, nonArtists.size)
                                            for (idx in 0 until max) {
                                                extraArtists.getOrNull(idx)?.let(this::add)
                                                nonArtists.getOrNull(idx)?.let(this::add)
                                            }
                                        }.distinctBy { "${it::class.simpleName}:${it.id}" }
                                    }
                                    val mixedCards = combinedItems.map { ytCard(it, includeTypeLabel = true) }
                                    val onMixedClick: (Int) -> Unit = { i ->
                                        val target = combinedItems[i]
                                        val playAsMix = target is PlaylistItem && (
                                            HomeShelfClassifier.isRadioMixId(target.id) ||
                                                target.title.contains("mix", ignoreCase = true) ||
                                                target.title.contains("radio", ignoreCase = true)
                                            )
                                        openYtItem(target, combinedItems, section.title, playAsMix)
                                    }
                                    val onMixedPlay: (Int) -> Unit = { i ->
                                        when (val target = combinedItems[i]) {
                                            is PlaylistItem -> playerViewModel.playRadio(
                                                target.playEndpoint ?: unshoo.ianshulyadav.pixelmusic.innertube.models.WatchEndpoint(playlistId = target.id),
                                                target.title,
                                            )
                                            is AlbumItem -> playerViewModel.playRadio(
                                                unshoo.ianshulyadav.pixelmusic.innertube.models.WatchEndpoint(playlistId = target.playlistId),
                                                target.title,
                                            )
                                            is ArtistItem -> playYtArtistRadio(target, target.title, target.thumbnail)
                                            is SongItem -> openYtItem(target, combinedItems, section.title, false)
                                        }
                                    }
                                    val onArtistRadio: (Int) -> Unit = { i ->
                                        val artist = combinedItems.getOrNull(i) as? ArtistItem
                                        if (artist != null) playYtArtistRadio(artist, artist.title, artist.thumbnail)
                                    }
                                    val onArtistShuffle: (Int) -> Unit = { i ->
                                        val artist = combinedItems.getOrNull(i) as? ArtistItem
                                        if (artist != null) playYtArtistShuffle(artist, artist.title)
                                    }
                                    item(key = key, contentType = "mixed_shelf") {
                                        if (isSimilarTo) {
                                            val seedArtist = enrichment?.seedArtist
                                            val seedThumb = seedArtist?.thumbnail ?: section.thumbnail
                                            val seedId = seedArtist?.id ?: section.endpoint?.browseId
                                            ExploreSimilarShelfHeader(
                                                strapline = section.label ?: "Similar to",
                                                title = section.title,
                                                artistThumbnailUrl = seedThumb,
                                                onArtistClick = {
                                                    if (!seedId.isNullOrBlank()) openBrowseId(seedId)
                                                    else sheetSpec = ExploreSheetSpec(section.title, mixedCards, false, onClick = onMixedClick)
                                                },
                                                onRadioClick = { playYtArtistRadio(seedArtist, section.title, seedThumb) },
                                                onShuffleClick = { playYtArtistShuffle(seedArtist, section.title) },
                                                onSeeAllClick = {
                                                    sheetSpec = ExploreSheetSpec(section.title, mixedCards, false, onClick = onMixedClick)
                                                },
                                            )
                                        } else {
                                            ExploreShelfHeader(
                                                title = section.title,
                                                subtitle = section.label,
                                                action = ExploreHeaderAction.SeeAll(
                                                    seeAll ?: { sheetSpec = ExploreSheetSpec(section.title, mixedCards, false, onClick = onMixedClick) }
                                                ),
                                            )
                                        }
                                        ExploreMixedRail(
                                            items = mixedCards,
                                            onItemClick = onMixedClick,
                                            onArtistRadioClick = onArtistRadio,
                                            onArtistShuffleClick = onArtistShuffle,
                                            onItemPlayClick = onMixedPlay,
                                        )
                                    }
                                }
                                YtShelfKind.ARTIST_SPOTLIGHT -> {
                                    item(key = key, contentType = "artist_spotlight_shelf") {
                                        val orderedItems = remember(items) {
                                            items.distinctBy { "${it::class.simpleName}:${it.id}" }
                                        }
                                        val songFeedTracks = remember(orderedItems) {
                                            orderedItems.filterIsInstance<SongItem>().map { it.toFeedTrack() }
                                        }
                                        val artistThumb = remember(section.title, section.endpoint?.browseId, section.thumbnail, songFeedTracks) {
                                            val cachedPhoto = com.unshoo.pixelmusic.data.feed.ArtistImageResolver.cached(
                                                FeedArtist(section.title, section.endpoint?.browseId, section.thumbnail)
                                            ).artworkUrl
                                            section.thumbnail ?: cachedPhoto ?: songFeedTracks.firstOrNull()?.artworkUrl
                                        }
                                        val artistId = remember(section.endpoint?.browseId) {
                                            section.endpoint?.browseId?.takeIf { it.startsWith("UC") }
                                        }
                                        val artistSeed = remember(artistId, section.title, artistThumb) {
                                            artistId?.let { id ->
                                                ArtistItem(id = id, title = section.title, thumbnail = artistThumb, shuffleEndpoint = null, radioEndpoint = null)
                                            }
                                        }
                                        val spotlightCards = remember(orderedItems, currentSongId, isPlaying, queueName) {
                                            orderedItems.map { item ->
                                                when (item) {
                                                    is AlbumItem, is PlaylistItem -> {
                                                        val active = currentSongId != null && (queueName == item.title || queueName == "${item.title} Radio")
                                                        ytCard(item, includeTypeLabel = true).copy(isCurrent = active, isPlaying = active && isPlaying)
                                                    }
                                                    else -> ytCard(item, includeTypeLabel = true)
                                                }
                                            }
                                        }
                                        val onShelfSeeAll: () -> Unit = {
                                            if (artistId != null) openBrowseId(artistId)
                                            else sheetSpec = ExploreSheetSpec(section.title, spotlightCards, false) { i ->
                                                openYtItem(orderedItems[i], orderedItems, section.title, false)
                                            }
                                        }
                                        val onSpotlightClick: (Int) -> Unit = { i ->
                                            val target = orderedItems[i]
                                            if (target is SongItem) {
                                                val trackIdx = songFeedTracks.indexOfFirst { it.videoId == target.id }.coerceAtLeast(0)
                                                exploreViewModel.playTracksQueue(songFeedTracks, trackIdx, playerViewModel, section.title)
                                            } else {
                                                openYtItem(target, orderedItems, section.title, false)
                                            }
                                        }
                                        ExploreSimilarShelfHeader(
                                            strapline = section.label ?: "You might like",
                                            title = section.title,
                                            artistThumbnailUrl = artistThumb,
                                            onArtistClick = onShelfSeeAll,
                                            onRadioClick = { playYtArtistRadio(artistSeed, section.title, artistThumb) },
                                            onShuffleClick = { playYtArtistShuffle(artistSeed, section.title) },
                                            onSeeAllClick = {
                                                sheetSpec = ExploreSheetSpec(section.title, spotlightCards, false, onClick = onSpotlightClick)
                                            },
                                        )
                                        ExploreArtistFeatureRail(
                                            items = spotlightCards,
                                            onItemClick = onSpotlightClick,
                                            onShuffleClick = if (songFeedTracks.isNotEmpty()) {
                                                { playerViewModel.playSongsShuffled(songFeedTracks.map { it.toSong() }, queueName = section.title) }
                                            } else null,
                                            isItemLongClickable = { i -> orderedItems.getOrNull(i) is SongItem },
                                            onItemLongClick = { i ->
                                                val target = orderedItems.getOrNull(i) as? SongItem
                                                val track = target?.let { song -> songFeedTracks.firstOrNull { it.videoId == song.id } }
                                                if (track != null) {
                                                    playerViewModel.selectSongForInfo(track.toSong())
                                                    showSongInfoBottomSheet = true
                                                }
                                            },
                                        )
                                    }
                                }
                                YtShelfKind.MIX -> {
                                    item(key = key, contentType = "mix_shelf") {
                                        val mixCards = remember(items, currentSongId, isPlaying, queueName) {
                                            items.map { item ->
                                                val base = ytCard(item)
                                                val active = currentSongId != null && (queueName == item.title || queueName == "${item.title} Radio")
                                                base.copy(isCurrent = active, isPlaying = active && isPlaying)
                                            }
                                        }
                                        val onMixClick: (Int) -> Unit = { i -> openYtItem(items[i], items, section.title, false) }
                                        ExploreShelfHeader(
                                            title = section.title,
                                            action = ExploreHeaderAction.SeeAll(
                                                seeAll ?: { sheetSpec = ExploreSheetSpec(section.title, mixCards, false, onClick = onMixClick) }
                                            ),
                                        )
                                        ExploreVinylMixRail(
                                            items = mixCards,
                                            onItemClick = onMixClick,
                                            onItemPlayClick = { i ->
                                                val target = items[i]
                                                val active = currentSongId != null && (queueName == target.title || queueName == "${target.title} Radio")
                                                if (active) playerViewModel.playPause()
                                                else openYtItem(target, items, section.title, true)
                                            },
                                        )
                                    }
                                }
                                YtShelfKind.TILES -> {
                                    item(key = key, contentType = "tile_shelf") {
                                        val tileCards = remember(items, currentSongId, isPlaying) { items.map { ytCard(it) } }
                                        val onTileClick: (Int) -> Unit = { i -> openYtItem(items[i], items, section.title, false) }
                                        ExploreShelfHeader(
                                            title = section.title,
                                            action = ExploreHeaderAction.SeeAll(
                                                seeAll ?: { sheetSpec = ExploreSheetSpec(section.title, tileCards, false, onClick = onTileClick) }
                                            ),
                                        )
                                        ExploreTintedTileRail(items = tileCards, onItemClick = onTileClick)
                                    }
                                }
                            }
                        }

                        if (isLocalSelected) {
                            pickShelf("local_quick_picks", strQuickPicks, quickPicks, "Quick Picks")
                            albumShelf(
                                "local_albums", strAlbumsForYou,
                                albumsForYou.map { ExploreCardItem(it.browseId ?: it.title, it.title, it.artist, it.artworkUrl) },
                                null, { i -> albumsForYou[i].browseId?.takeIf { it.isNotBlank() }?.let { navController.navigateSafely(Screen.AlbumDetail.createRoute(it)) } }
                            )
                            artistShowcaseShelf("local_artists", strArtistsForYou, artistsForYou)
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

                            // 1. Speed Dial (wired directly to YouTube Music home Speed Dial when available)
                            val useYtSpeedDial = isEffectivelyOnline && ytSpeedDialItems.isNotEmpty()
                            if (useYtSpeedDial || speedDialEntries.size >= 3) {
                                item(key = "feed_speed_dial", contentType = "speed_dial") {
                                    val title = strSpeedDial
                                    if (useYtSpeedDial) {
                                        val speedDialCards = remember(ytSpeedDialItems, currentSongId, isPlaying) {
                                            ytSpeedDialItems.map { ytCard(it, includeTypeLabel = true) }
                                        }
                                        val ytSpeedSongs = remember(ytSpeedDialItems) {
                                            ytSpeedDialItems.filterIsInstance<SongItem>().map { it.toNativeSong() }
                                        }
                                        val onYtSpeedClick: (Int) -> Unit = { index ->
                                            val target = ytSpeedDialItems[index]
                                            if (target is SongItem && currentSongId == "youtube_${target.id}") {
                                                playerViewModel.playPause()
                                            } else {
                                                val playAsMix = target is PlaylistItem && (
                                                    HomeShelfClassifier.isRadioMixId(target.id) ||
                                                        target.title.contains("mix", ignoreCase = true) ||
                                                        target.title.contains("radio", ignoreCase = true)
                                                    )
                                                openYtItem(target, ytSpeedDialItems, title, playAsMix)
                                            }
                                        }
                                        ExploreShelfHeader(
                                            title = title,
                                            action = ExploreHeaderAction.SeeAll {
                                                sheetSpec = ExploreSheetSpec(title, speedDialCards, false, onClick = onYtSpeedClick)
                                            }
                                        )
                                        ExploreSpeedDial(
                                            items = speedDialCards,
                                            onItemClick = onYtSpeedClick,
                                            onShuffleClick = if (ytSpeedSongs.isNotEmpty()) {
                                                { playerViewModel.playSongsShuffled(ytSpeedSongs, queueName = title) }
                                            } else null
                                        )
                                    } else {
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
                                        val speedDialCards = remember(speedDialEntries) { speedDialEntries.map { it.card } }
                                        ExploreShelfHeader(
                                            title = title,
                                            action = ExploreHeaderAction.SeeAll {
                                                sheetSpec = ExploreSheetSpec(title, speedDialCards, false, onClick = onEntryClick)
                                            }
                                        )
                                        ExploreSpeedDial(
                                            items = speedDialCards,
                                            onItemClick = onEntryClick,
                                            onShuffleClick = { playerViewModel.playSongsShuffled(speedDialSongs, queueName = "Speed Dial") }
                                        )
                                    }
                                }
                            }

                            // 2. Mixes to explore
                            mixShelf(
                                key = "feed_mixes",
                                title = strMixes,
                                cards = mixesToDisplay.map { mix ->
                                    val cleanArtist = mix.title.trim().replace(Regex("""(?i)\s+(mix|radio|essentials|station)$"""), "").trim()
                                    val active = currentSongId != null && (
                                        currentSongId == "youtube_${mix.seed.videoId}" ||
                                            queueName == mix.title ||
                                            (cleanArtist.isNotBlank() && queueName.equals("$cleanArtist Radio", ignoreCase = true))
                                        )
                                    trackCard(mix.seed.videoId, mix.title, strArtistRadio, mix.seed.artworkUrl, "youtube_${mix.seed.videoId}")
                                        .copy(isCurrent = active, isPlaying = active && isPlaying)
                                },
                                onSeeAll = null,
                                onClick = { i -> exploreViewModel.playMix(mixesToDisplay[i], playerViewModel) },
                                onPlayClick = { i ->
                                    val mix = mixesToDisplay[i]
                                    val cleanArtist = mix.title.trim().replace(Regex("""(?i)\s+(mix|radio|essentials|station)$"""), "").trim()
                                    val active = currentSongId != null && (
                                        currentSongId == "youtube_${mix.seed.videoId}" ||
                                            queueName == mix.title ||
                                            (cleanArtist.isNotBlank() && queueName.equals("$cleanArtist Radio", ignoreCase = true))
                                        )
                                    if (active) playerViewModel.playPause()
                                    else exploreViewModel.playMix(mix, playerViewModel)
                                },
                            )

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
                                    ExploreShelfHeader(
                                        title = title,
                                        action = ExploreHeaderAction.SeeAll {
                                            val allTracks = communityCards.flatMap { it.tracks }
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
                                    fun isActive(card: CommunityData) = queueName == card.playlist.title &&
                                        card.tracks.any { currentSongId == "youtube_${it.videoId}" }
                                    val communityUiCards = remember(communityCards, currentSongId, isPlaying, queueName) {
                                        communityCards.map { c ->
                                            ExploreCommunityCard(
                                                header = ExploreCardItem(
                                                    c.playlist.id,
                                                    c.playlist.title,
                                                    c.playlist.author?.name ?: "Community playlist",
                                                    c.playlist.thumbnail,
                                                    isPlaying = isPlaying && isActive(c)
                                                ),
                                                tracks = c.tracks.take(3).map { trackCard(it.videoId, it.title, it.artist, it.artworkUrl, "youtube_${it.videoId}") }
                                            )
                                        }
                                    }

                                    ExploreCommunityRail(
                                        cards = communityUiCards,
                                        onPlayClick = { ci ->
                                            val c = communityCards[ci]
                                            if (isActive(c)) playerViewModel.playPause()
                                            else exploreViewModel.playTracksQueue(c.tracks, 0, playerViewModel, c.playlist.title)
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
                            artistShowcaseShelf("feed_top_artists", strArtistsForYou, artistsForYou)

                            // 7. Fresh finds
                            // Fresh finds use the M3 Expressive Square Carousel cards.
                            val fresh = allFeed.freshFinds
                            if (fresh.isNotEmpty()) {
                                item(key = "feed_fresh_finds", contentType = "square_shelf") {
                                    val cards = remember(fresh, currentSongId, isPlaying) {
                                        fresh.map { trackCard(it.videoId, it.title, it.artist, it.artworkUrl, "youtube_${it.videoId}") }
                                    }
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
        val playlistViewModel: PlaylistViewModel = hiltViewModel()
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
                    text = "Permanently hide \"${rel.title}\" by ${ytCard(rel).subtitle} from your new releases?",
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

/** Loading state and top tracks keyed by artist browseId/name for "Artists for You". */
private data class ArtistTracksUiState(
    val tracksByKey: Map<String, List<YouTubeMusicTrack>>,
    val isLoading: Boolean,
)

/** Which reference layout a YouTube Music shelf uses. */
private enum class YtShelfKind { STACK, ARTISTS, MIXED, ARTIST_SPOTLIGHT, MIX, TILES }

private enum class SongShelfStyle { LIST, SQUARE, VIDEO }

/** The playlist's own cover, when it has one that still exists. */
private fun com.unshoo.pixelmusic.data.model.Playlist.validCoverUri(): String? =
    coverImageUri?.takeIf { uri ->
        uri.isNotBlank() && uri != "__REMOVED__" &&
            (!uri.startsWith("/") || java.io.File(uri).let { it.exists() && it.length() > 0L })
    }

private fun ytShelfKind(section: HomePage.Section, items: List<YTItem>): YtShelfKind {
    val songs = items.count { it is SongItem }
    val artists = items.count { it is ArtistItem }
    val mixLike = items.count { item ->
        val name = (item as? PlaylistItem)?.title ?: return@count false
        name.contains("mix", ignoreCase = true) || name.contains("radio", ignoreCase = true)
    }
    val t = section.title.lowercase(Locale.ROOT)
    return when {
        artists == items.size -> YtShelfKind.ARTISTS
        (t.contains("daily discover") || HomeShelfClassifier.classify(section) == HomeShelfClassifier.Kind.DAILY_DISCOVER) && songs > 0 ->
            YtShelfKind.STACK
        HomeShelfClassifier.isSimilarToShelf(section) || (artists > 0 && artists < items.size) -> YtShelfKind.MIXED
        HomeShelfClassifier.isArtistSpotlightShelf(section) -> YtShelfKind.ARTIST_SPOTLIGHT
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
    val targetTintedColor = if (isScrolled) {
        MaterialTheme.colorScheme.surfaceContainer
    } else {
        MaterialTheme.colorScheme.surface
    }
    val animatedBarColor by animateColorAsState(
        targetValue = targetTintedColor,
        animationSpec = tween(durationMillis = 180),
        label = "explore_top_bar_color"
    )

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp),
        color = animatedBarColor,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shadowElevation = 0.dp,
        tonalElevation = 0.dp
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

