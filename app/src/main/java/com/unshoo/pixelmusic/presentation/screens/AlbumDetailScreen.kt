@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.unshoo.pixelmusic.presentation.screens

import com.unshoo.pixelmusic.presentation.navigation.navigateSafely
import com.unshoo.pixelmusic.presentation.navigation.navigateSafelyReplacing

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LargeExtendedFloatingActionButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import racra.compose.smooth_corner_rect_library.AbsoluteSmoothCornerShape
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Deselect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextGeometricTransform
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.unshoo.pixelmusic.ui.theme.LocalPixelMusicDarkTheme
import com.unshoo.pixelmusic.ui.theme.GoogleSansRounded
import com.unshoo.pixelmusic.ui.theme.PixelMusicStatusBarStyle
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.media3.common.util.UnstableApi
import androidx.navigation.NavController
import coil.compose.AsyncImagePainter
import coil.size.Size
import com.unshoo.pixelmusic.R
import com.unshoo.pixelmusic.data.model.Album
import com.unshoo.pixelmusic.data.model.Song
import com.unshoo.pixelmusic.presentation.components.CollapsibleCommonTopBar
import com.unshoo.pixelmusic.presentation.components.ExpressiveScrollBar
import com.unshoo.pixelmusic.presentation.components.LocalShowScrollbar
import com.unshoo.pixelmusic.presentation.components.MiniPlayerHeight
import com.unshoo.pixelmusic.presentation.components.PlaylistBottomSheet
import com.unshoo.pixelmusic.presentation.components.SmartImage
import com.unshoo.pixelmusic.presentation.components.SongInfoBottomSheet
import com.unshoo.pixelmusic.presentation.components.resolveNavBarOccupiedHeight
import com.unshoo.pixelmusic.presentation.components.subcomps.EnhancedSongListItem
import com.unshoo.pixelmusic.presentation.navigation.Screen
import com.unshoo.pixelmusic.presentation.viewmodel.AlbumDetailViewModel
import com.unshoo.pixelmusic.presentation.viewmodel.PlayerViewModel
import com.unshoo.pixelmusic.presentation.viewmodel.PlaylistViewModel
import com.unshoo.pixelmusic.utils.formatSongCount
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.ui.res.painterResource
import com.unshoo.pixelmusic.data.database.SourceType
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import androidx.compose.ui.res.stringResource
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Queue
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.unshoo.pixelmusic.utils.shapes.RoundedStarShape
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.material3.IconButton
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.zIndex
import com.unshoo.pixelmusic.presentation.components.MultiSelectionBottomSheet
import com.unshoo.pixelmusic.presentation.components.subcomps.SelectionActionRow
import androidx.compose.foundation.layout.Row



@androidx.annotation.OptIn(UnstableApi::class)
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AlbumDetailScreen(
    albumId: String,
    editions: String,
    navController: NavController,
    playerViewModel: PlayerViewModel,
    viewModel: AlbumDetailViewModel = hiltViewModel(),
    playlistViewModel: PlaylistViewModel = hiltViewModel()
) {
    val sources = remember(editions) {
        editions.split(',').mapNotNull { entry ->
            val id = entry.substringBefore(':').toLongOrNull() ?: return@mapNotNull null
            val source = entry.substringAfter(':', "").toIntOrNull() ?: return@mapNotNull null
            id to source
        }
    }
    val index = sources.indexOfFirst { it.first.toString() == albumId }
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val stablePlayerState by playerViewModel.stablePlayerState.collectAsStateWithLifecycle()
    val favoriteIds by playerViewModel.favoriteSongIds.collectAsStateWithLifecycle()
    val navBarCompactMode by playerViewModel.navBarCompactMode.collectAsStateWithLifecycle()

    var showSongInfoBottomSheet by remember { mutableStateOf(false) }
    val selectedSongForInfo by playerViewModel.selectedSongForInfo.collectAsStateWithLifecycle()
    val systemNavBarInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bottomBarHeightDp = resolveNavBarOccupiedHeight(systemNavBarInset, navBarCompactMode)
    var showPlaylistBottomSheet by remember { mutableStateOf(false) }
    var playlistSheetSongs by remember { mutableStateOf<List<Song>>(emptyList()) }

    // Multi-selection state
    val multiSelectionState = playerViewModel.multiSelectionStateHolder
    val selectedSongs by multiSelectionState.selectedSongs.collectAsStateWithLifecycle()
    val isSelectionMode by multiSelectionState.isSelectionMode.collectAsStateWithLifecycle()
    val selectedSongIds by multiSelectionState.selectedSongIds.collectAsStateWithLifecycle()
    var showMultiSelectionSheet by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current
    val onSongLongPress: (Song) -> Unit = remember(multiSelectionState, haptic) {
        { song ->
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            multiSelectionState.toggleSelection(song)
        }
    }
    val isDarkTheme = LocalPixelMusicDarkTheme.current
    val baseColorScheme = MaterialTheme.colorScheme
    val albumArtUri = uiState.album?.albumArtUriString?.takeIf { it.isNotBlank() }
    val albumColorSchemeFlow = remember(albumArtUri) {
        albumArtUri?.let { playerViewModel.themeStateHolder.getAlbumColorSchemeFlow(it, eager = false) }
    }
    val albumColorSchemePair = albumColorSchemeFlow?.collectAsStateWithLifecycle()?.value
    val albumColorScheme = remember(albumColorSchemePair, isDarkTheme, baseColorScheme) {
        albumColorSchemePair?.let { pair -> if (isDarkTheme) pair.dark else pair.light }
            ?: baseColorScheme
    }
    var headerArtworkLoaded by remember(albumArtUri) { mutableStateOf(albumArtUri == null) }
    var themeRequestIssued by remember(albumArtUri) { mutableStateOf(albumArtUri == null) }
    LaunchedEffect(albumArtUri, headerArtworkLoaded, themeRequestIssued) {
        if (!themeRequestIssued && headerArtworkLoaded && albumArtUri != null) {
            themeRequestIssued = true
            playerViewModel.themeStateHolder.ensureAlbumColorScheme(albumArtUri)
        }
    }
    androidx.compose.runtime.DisposableEffect(albumId) {
        onDispose {
            multiSelectionState.clearSelection()
        }
    }
    val configuration = LocalConfiguration.current
    val density = LocalDensity.current
    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current
    val activity = context as? android.app.Activity

    MaterialTheme(
        colorScheme = albumColorScheme,
        typography = MaterialTheme.typography,
        shapes = MaterialTheme.shapes
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            val isMiniPlayerVisible = stablePlayerState.currentSong != null
        val fabBottomPadding by animateDpAsState(
            targetValue = if (isMiniPlayerVisible) MiniPlayerHeight + 16.dp else 16.dp,
            label = "fabPadding"
        )

        when {
            uiState.isLoading && uiState.album == null -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding(),
                    contentAlignment = Alignment.Center
                ) {
                    ContainedLoadingIndicator()
                }
            }

            uiState.error != null && uiState.album == null -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .padding(24.dp)
                ) {
                    IconButton(
                        onClick = { navController.popBackStack() },
                        modifier = Modifier.align(Alignment.TopStart)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.ui_label_back)
                        )
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Album,
                            contentDescription = null,
                            modifier = Modifier.size(56.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                        )
                        Text(
                            text = uiState.error!!,
                            color = MaterialTheme.colorScheme.onSurface,
                            style = MaterialTheme.typography.bodyLarge,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                        FilledTonalButton(
                            onClick = { viewModel.retry() },
                            shape = CircleShape
                        ) {
                            Text(stringResource(R.string.library_retry))
                        }
                    }
                }
            }

            uiState.album != null -> {
                val album = uiState.album!!
                val songs = uiState.songs
                val songsByDisc = remember(songs) {
                    songs.groupBy { it.discNumber ?: 1 }
                }
                val lazyListState = rememberLazyListState()

                val statusBarHeight = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
                val minTopBarHeight = 64.dp + statusBarHeight
                val maxTopBarHeight = com.unshoo.pixelmusic.presentation.components.rememberDetailHeaderMaxHeight(300.dp)

                val minTopBarHeightPx = with(density) { minTopBarHeight.toPx() }
                val maxTopBarHeightPx = with(density) { maxTopBarHeight.toPx() }
                val headerImageRequestSize = remember(
                    configuration.screenWidthDp,
                    density.density,
                    maxTopBarHeightPx
                ) {
                    Size(
                        width = with(density) { configuration.screenWidthDp.dp.roundToPx() },
                        height = maxTopBarHeightPx.roundToInt()
                    )
                }

                var topBarHeightPx by remember { mutableFloatStateOf(maxTopBarHeightPx) }
                val collapseFraction by remember(minTopBarHeightPx, maxTopBarHeightPx) {
                    derivedStateOf {
                        1f - ((topBarHeightPx - minTopBarHeightPx) / (maxTopBarHeightPx - minTopBarHeightPx)).coerceIn(
                            0f,
                            1f
                        )
                    }
                }

                var topBarSettleJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
                val nestedScrollConnection = remember {
                    object : NestedScrollConnection {
                        override fun onPreScroll(
                            available: Offset,
                            source: NestedScrollSource
                        ): Offset {
                            val delta = available.y
                            val isScrollingDown = delta < 0

                            if (!isScrollingDown && (lazyListState.firstVisibleItemIndex > 0 || lazyListState.firstVisibleItemScrollOffset > 0)) {
                                return Offset.Zero
                            }

                            topBarSettleJob?.cancel()
                            val previousHeight = topBarHeightPx
                            val newHeight =
                                (previousHeight + delta).coerceIn(minTopBarHeightPx, maxTopBarHeightPx)
                            val consumed = newHeight - previousHeight
                            topBarHeightPx = newHeight

                            val canConsumeScroll = !(isScrollingDown && newHeight == minTopBarHeightPx)
                            return if (canConsumeScroll) Offset(0f, consumed) else Offset.Zero
                        }

                        override suspend fun onPostFling(
                            consumed: Velocity,
                            available: Velocity
                        ): Velocity {
                            return super.onPostFling(consumed, available)
                        }
                    }
                }

                LaunchedEffect(lazyListState.isScrollInProgress) {
                    if (!lazyListState.isScrollInProgress) {
                        val shouldExpand =
                            topBarHeightPx > (minTopBarHeightPx + maxTopBarHeightPx) / 2
                        val canExpand =
                            lazyListState.firstVisibleItemIndex == 0 && lazyListState.firstVisibleItemScrollOffset == 0

                        val targetValue = if (shouldExpand && canExpand) {
                            maxTopBarHeightPx
                        } else {
                            minTopBarHeightPx
                        }

                        if (topBarHeightPx != targetValue) {
                            topBarSettleJob?.cancel()
                            topBarSettleJob = coroutineScope.launch {
                                androidx.compose.animation.core.animate(
                                    initialValue = topBarHeightPx,
                                    targetValue = targetValue,
                                    animationSpec = spring(stiffness = Spring.StiffnessMedium)
                                ) { value, _ ->
                                    topBarHeightPx = value
                                }
                            }
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            color = MaterialTheme.colorScheme.surface
                        )
                        .nestedScroll(nestedScrollConnection)
                ) {
                    val currentTopBarHeightDp = with(density) { topBarHeightPx.toDp() }
                    val showScrollBar =
                        LocalShowScrollbar.current &&
                            collapseFraction > 0.95f &&
                            (lazyListState.canScrollForward || lazyListState.canScrollBackward)

                    LazyColumn(
                        state = lazyListState,
                        modifier = Modifier
                            .fillMaxSize()
                            .offset {
                                val extraHeight =
                                    (topBarHeightPx - minTopBarHeightPx).roundToInt()
                                IntOffset(0, extraHeight)
                            },
                        contentPadding = PaddingValues(
                            top = minTopBarHeight + 8.dp,
                            start = 16.dp,
                            end = if (showScrollBar) 24.dp else 16.dp,
                            bottom = fabBottomPadding + 80.dp // To account for FAB
                        ),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        songsByDisc.forEach { (discNumber, discSongs) ->
                            if (songsByDisc.size > 1) {
                                item(key = "disc_header_$discNumber") {
                                    Text(
                                        text = stringResource(R.string.disc_number_header, discNumber),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier
                                            .padding(top = 16.dp, bottom = 8.dp, start = 8.dp)
                                    )
                                }
                            }
                            itemsIndexed(
                                items = discSongs,
                                key = { index, song -> "album_song_${song.id}_$index" },
                                contentType = { _, _ -> "album_song" }
                            ) { _, song ->
                                val isSelected = selectedSongIds.contains(song.id)
                                EnhancedSongListItem(
                                    song = song,
                                    isCurrentSong = stablePlayerState.currentSong?.id == song.id,
                                    isPlaying = stablePlayerState.isPlaying,
                                    showAlbumArt = false,
                                    onMoreOptionsClick = {
                                        if (isSelectionMode) {
                                            multiSelectionState.toggleSelection(song)
                                        } else {
                                            playerViewModel.selectSongForInfo(song)
                                            showSongInfoBottomSheet = true
                                        }
                                    },
                                    onClick = {
                                        if (isSelectionMode) {
                                            multiSelectionState.toggleSelection(song)
                                        } else {
                                            playerViewModel.showAndPlaySong(song, songs)
                                        }
                                    },
                                    onLongPress = { onSongLongPress(song) },
                                    isSelected = isSelected,
                                    isSelectionMode = isSelectionMode
                                )
                            }
                        }
                    }

                    if (showScrollBar) {
                        ExpressiveScrollBar(
                            listState = lazyListState,
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .padding(
                                    top = minTopBarHeight + 12.dp,
                                    bottom = fabBottomPadding + 80.dp
                                )
                        )
                    }


                    val isAlbumLiked by viewModel.isAlbumLiked.collectAsStateWithLifecycle()
                    var showActionsMenu by remember { mutableStateOf(false) }
                    var confirmAlbumRemoval by remember { mutableStateOf(false) }
                    if (confirmAlbumRemoval) {
                        androidx.compose.material3.AlertDialog(
                            onDismissRequest = { confirmAlbumRemoval = false },
                            title = { Text(stringResource(R.string.ui_label_remove_saved_album)) },
                            text = { Text(stringResource(R.string.ui_label_the_album_will_be_unsaved_from_your_youtube_music_library)) },
                            confirmButton = {
                                androidx.compose.material3.TextButton(onClick = {
                                    confirmAlbumRemoval = false
                                    viewModel.deleteSavedAlbum { navController.popBackStack() }
                                }) { Text(stringResource(R.string.ui_label_remove)) }
                            },
                            dismissButton = {
                                androidx.compose.material3.TextButton(onClick = { confirmAlbumRemoval = false }) { Text(stringResource(R.string.ui_label_cancel)) }
                            }
                        )
                    }

                    if (showActionsMenu && !isSelectionMode) {
                        val sheetColors = MaterialTheme.colorScheme
                        val isSheetDark = LocalPixelMusicDarkTheme.current
                        val hasDownloadableSongs = remember(songs) {
                            songs.any { !it.youtubeId.isNullOrBlank() || it.id.startsWith("youtube_") }
                        }
                        val albumArtistTarget = remember(songs, album) {
                            val firstSong = songs.firstOrNull()
                            val isStreamedSong = firstSong?.id?.toLongOrNull() == null
                            firstSong?.artists?.firstOrNull()?.channelId?.takeIf { it.isNotBlank() }
                                ?: firstSong?.artists?.firstOrNull()?.name?.takeIf { isStreamedSong && it.isNotBlank() }
                                ?: firstSong?.artists?.firstOrNull()?.id?.takeIf { it != 0L && it != -1L }?.toString()
                                ?: firstSong?.artists?.firstOrNull()?.name?.takeIf { it.isNotBlank() }
                                ?: album.artist.takeIf { it.isNotBlank() && !it.equals("Unknown Artist", ignoreCase = true) }
                        }
                        val canRemoveSavedAlbum = isAlbumLiked && viewModel.remoteBrowseId() != null

                        data class AlbumOptionEntry(
                            val icon: Painter,
                            val label: String,
                            val enabled: Boolean = true,
                            val isDestructive: Boolean = false,
                            val onClick: () -> Unit
                        )

                        val primaryGroup = listOf(
                            AlbumOptionEntry(
                                icon = rememberVectorPainter(if (isAlbumLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder),
                                label = if (isAlbumLiked) stringResource(R.string.unlike_album) else stringResource(R.string.like_album),
                                onClick = {
                                    showActionsMenu = false
                                    viewModel.toggleAlbumLikeStatus(album)
                                }
                            ),
                            AlbumOptionEntry(
                                icon = rememberVectorPainter(Icons.AutoMirrored.Filled.QueueMusic),
                                label = stringResource(R.string.add_all_to_queue),
                                enabled = songs.isNotEmpty(),
                                onClick = {
                                    showActionsMenu = false
                                    playerViewModel.addSongsToQueue(songs)
                                }
                            ),
                            AlbumOptionEntry(
                                icon = rememberVectorPainter(Icons.Rounded.SkipNext),
                                label = stringResource(R.string.play_next_in_queue),
                                enabled = songs.isNotEmpty(),
                                onClick = {
                                    showActionsMenu = false
                                    playerViewModel.addSongsNextToQueue(songs)
                                }
                            )
                        ) + if (hasDownloadableSongs) {
                            listOf(
                                AlbumOptionEntry(
                                    icon = rememberVectorPainter(Icons.Rounded.Download),
                                    label = stringResource(R.string.download_album),
                                    onClick = {
                                        showActionsMenu = false
                                        viewModel.downloadAlbumSongs(album, songs)
                                    }
                                )
                            )
                        } else {
                            emptyList()
                        }

                        val secondaryGroup = buildList {
                            if (albumArtistTarget != null) {
                                add(
                                    AlbumOptionEntry(
                                        icon = rememberVectorPainter(Icons.Rounded.Person),
                                        label = stringResource(R.string.player_go_to_artist),
                                        onClick = {
                                            showActionsMenu = false
                                            navController.navigateSafelyReplacing(
                                                route = Screen.ArtistDetail.createRoute(albumArtistTarget),
                                                patternToPop = Screen.ArtistDetail.route
                                            )
                                        }
                                    )
                                )
                            }
                            if (canRemoveSavedAlbum) {
                                add(
                                    AlbumOptionEntry(
                                        icon = rememberVectorPainter(Icons.Rounded.DeleteForever),
                                        label = stringResource(R.string.album_remove_saved),
                                        isDestructive = true,
                                        onClick = {
                                            showActionsMenu = false
                                            confirmAlbumRemoval = true
                                        }
                                    )
                                )
                            }
                        }

                        ModalBottomSheet(
                            onDismissRequest = { showActionsMenu = false },
                            sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true),
                            containerColor = sheetColors.surfaceContainerLow,
                            tonalElevation = 4.dp,
                            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .verticalScroll(rememberScrollState())
                                    .navigationBarsPadding()
                                    .padding(bottom = 18.dp),
                                verticalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 24.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = stringResource(R.string.album_options_label),
                                        style = MaterialTheme.typography.headlineSmall,
                                        fontFamily = GoogleSansRounded,
                                        fontWeight = FontWeight.Bold,
                                        color = sheetColors.onSurface
                                    )
                                    Text(
                                        text = "${album.title} • ${album.artist} • ${formatSongCount(songs.size)}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontFamily = GoogleSansRounded,
                                        color = sheetColors.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    AlbumOptionsQuickAction(
                                        modifier = Modifier.weight(1f),
                                        icon = rememberVectorPainter(Icons.Rounded.PlayArrow),
                                        label = stringResource(R.string.play_playback),
                                        containerColor = sheetColors.primary,
                                        contentColor = sheetColors.onPrimary,
                                        enabled = songs.isNotEmpty(),
                                        onClick = {
                                            showActionsMenu = false
                                            playerViewModel.showAndPlaySong(songs.first(), songs)
                                        }
                                    )
                                    AlbumOptionsQuickAction(
                                        modifier = Modifier.weight(1f),
                                        icon = rememberVectorPainter(Icons.Rounded.Shuffle),
                                        label = stringResource(R.string.shortcut_shuffle_short),
                                        containerColor = sheetColors.surfaceContainerHigh,
                                        contentColor = sheetColors.onSurface,
                                        enabled = songs.isNotEmpty(),
                                        onClick = {
                                            showActionsMenu = false
                                            playerViewModel.playSongsShuffled(songs, album.title)
                                        }
                                    )
                                    AlbumOptionsQuickAction(
                                        modifier = Modifier.weight(1f),
                                        icon = rememberVectorPainter(Icons.AutoMirrored.Rounded.PlaylistAdd),
                                        label = stringResource(R.string.shortcut_playlist_short),
                                        containerColor = sheetColors.surfaceContainerHigh,
                                        contentColor = sheetColors.onSurface,
                                        enabled = songs.isNotEmpty(),
                                        onClick = {
                                            showActionsMenu = false
                                            playlistSheetSongs = songs
                                            showPlaylistBottomSheet = true
                                        }
                                    )
                                }

                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    primaryGroup.forEachIndexed { entryIndex, entry ->
                                        AlbumActionItem(
                                            icon = entry.icon,
                                            label = entry.label,
                                            shape = albumGroupedRowShape(entryIndex, primaryGroup.size),
                                            enabled = entry.enabled,
                                            isDark = isSheetDark,
                                            onClick = entry.onClick
                                        )
                                    }
                                }

                                if (secondaryGroup.isNotEmpty()) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        secondaryGroup.forEachIndexed { entryIndex, entry ->
                                            AlbumActionItem(
                                                icon = entry.icon,
                                                label = entry.label,
                                                shape = albumGroupedRowShape(entryIndex, secondaryGroup.size),
                                                isDestructive = entry.isDestructive,
                                                isDark = isSheetDark,
                                                onClick = entry.onClick
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    val grouped = index >= 0 && sources.size > 1 && !isSelectionMode
                    AlbumTopBar(
                        album = album,
                        songsCount = songs.size,
                        collapseFraction = collapseFraction,
                        headerHeight = currentTopBarHeightDp,
                        headerImageRequestSize = headerImageRequestSize,
                        onHeaderArtworkState = { state ->
                            if (state is AsyncImagePainter.State.Success) {
                                headerArtworkLoaded = true
                            }
                        },
                        onBackPressed = {
                            if (isSelectionMode) {
                                multiSelectionState.clearSelection()
                            } else {
                                navController.popBackStack()
                            }
                        },
                        onPlayClick = {
                            if (songs.isNotEmpty()) {
                                playerViewModel.playSongsShuffled(songs, album.title, startAtZero = true)
                            }
                        },
                        grouped = grouped,
                        actions = {
                            if (grouped) {
                                val source = sources[index].second
                                val icon = when (source) {
                                    SourceType.YOUTUBE -> R.drawable.ic_youtube
                                    SourceType.TELEGRAM -> R.drawable.telegram
                                    else -> R.drawable.rounded_folder_24
                                }
                                AlbumHeaderButton(leading = true, onClick = {
                                    val next = sources[(index + 1) % sources.size].first
                                    navController.navigateSafelyReplacing(
                                        Screen.AlbumDetail.createRoute(next, editions), Screen.AlbumDetail.route
                                    )
                                }) {
                                    Icon(
                                        painterResource(icon), stringResource(R.string.switch_album_edition),
                                        modifier = Modifier.size(20.dp),
                                        tint = when (source) {
                                            SourceType.YOUTUBE -> Color.Unspecified
                                            SourceType.TELEGRAM -> Color(0xFF29A9EB)
                                            else -> MaterialTheme.colorScheme.onSurface
                                        }
                                    )
                                }
                            }
                            Box {
                                val open = {
                                    if (isSelectionMode) showMultiSelectionSheet = true else showActionsMenu = true
                                }
                                val menu: @Composable () -> Unit = {
                                    Icon(Icons.Rounded.MoreVert, stringResource(R.string.album_options_label), Modifier.size(20.dp))
                                }
                                if (grouped) AlbumHeaderButton(leading = false, onClick = open, content = menu)
                                else IconButton(onClick = open) { menu() }
                            }
                        }
                    )
                }
            }
        }
        if (showSongInfoBottomSheet && selectedSongForInfo != null) {
            val currentSong = selectedSongForInfo
            val isFavorite = remember(currentSong?.id, favoriteIds) {
                derivedStateOf { currentSong?.let { favoriteIds.contains(it.id) } }
            }.value ?: false

            if (currentSong != null) {
                val removeFromListTrigger = remember(uiState.songs) {
                    {
                        viewModel.update(uiState.songs.filterNot { it.id == currentSong.id })
                    }
                }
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
                        navController.navigateSafelyReplacing(
                            route = Screen.AlbumDetail.createRoute(currentSong.albumId),
                            patternToPop = Screen.AlbumDetail.route
                        )
                        showSongInfoBottomSheet = false
                    },
                    onNavigateToArtist = {
                        navController.navigateSafelyReplacing(
                            route = Screen.ArtistDetail.createRoute(
                                currentSong.artists.firstOrNull()?.id?.takeIf { it != 0L && it != -1L }?.toString()
                                    ?: currentSong.artists.firstOrNull()?.name
                                    ?: currentSong.artist
                            ),
                            patternToPop = Screen.ArtistDetail.route
                        )
                        showSongInfoBottomSheet = false
                    },
                    onNavigateToArtistById = { artistId ->
                        navController.navigateSafelyReplacing(
                            route = Screen.ArtistDetail.createRoute(artistId),
                            patternToPop = Screen.ArtistDetail.route
                        )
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
                    },
                    generateAiMetadata = { fields ->
                        playerViewModel.generateAiMetadata(currentSong, fields)
                    },
                    removeFromListTrigger = removeFromListTrigger
                )
            }
        }

        if (showPlaylistBottomSheet) {
            val playlistUiState by playlistViewModel.uiState.collectAsStateWithLifecycle()

            PlaylistBottomSheet(
                playlistUiState = playlistUiState,
                songs = playlistSheetSongs,
                onDismiss = { showPlaylistBottomSheet = false },
                bottomBarHeight = bottomBarHeightDp,
                playerViewModel = playerViewModel
            )
        }

        // Multi-selection bottom sheet
        if (showMultiSelectionSheet && selectedSongs.isNotEmpty()) {
            MultiSelectionBottomSheet(
                selectedSongs = selectedSongs,
                favoriteSongIds = favoriteIds,
                onDismiss = { showMultiSelectionSheet = false },
                onPlayAll = {
                    if (selectedSongs.isNotEmpty()) {
                        playerViewModel.showAndPlaySong(selectedSongs.first(), selectedSongs)
                    }
                    showMultiSelectionSheet = false
                },
                onAddToQueue = {
                    selectedSongs.forEach { playerViewModel.addSongToQueue(it) }
                    showMultiSelectionSheet = false
                },
                onPlayNext = {
                    selectedSongs.reversed().forEach { playerViewModel.addSongNextToQueue(it) }
                    showMultiSelectionSheet = false
                },
                onAddToPlaylist = {
                    playlistSheetSongs = selectedSongs
                    showMultiSelectionSheet = false
                    showPlaylistBottomSheet = true
                },
                onToggleLikeAll = { _ ->
                    selectedSongs.forEach { playerViewModel.toggleFavoriteSpecificSong(it) }
                    showMultiSelectionSheet = false
                },
                onShareAll = {
                    showMultiSelectionSheet = false
                },
                onDeleteAll = { _, onComplete ->
                    if (activity != null && selectedSongs.isNotEmpty()) {
                        var completed = 0
                        selectedSongs.forEach { song ->
                            playerViewModel.deleteFromDevice(activity, song) { success ->
                                completed++
                                if (completed == selectedSongs.size) {
                                    showMultiSelectionSheet = false
                                    onComplete(true)
                                }
                            }
                        }
                    }
                },
                onDownloadAll = {
                    selectedSongs.forEach { song ->
                        val ytId = song.youtubeId
                            ?: if (song.id.startsWith("youtube_")) song.id.removePrefix("youtube_") else null
                        if (ytId != null) {
                            val req = androidx.work.OneTimeWorkRequestBuilder<com.unshoo.pixelmusic.data.remote.youtube.SongDownloadWorker>()
                                .setInputData(androidx.work.workDataOf(com.unshoo.pixelmusic.data.remote.youtube.SongDownloadWorker.SONG_KEY to ytId))
                                .addTag("multi_dl")
                                .build()
                            androidx.work.WorkManager.getInstance(context)
                                .enqueueUniqueWork("dl_$ytId", androidx.work.ExistingWorkPolicy.KEEP, req)
                        }
                    }
                    android.widget.Toast.makeText(context, context.getString(R.string.ui_message_downloading_1_s_songs, selectedSongs.size), android.widget.Toast.LENGTH_SHORT).show()
                    showMultiSelectionSheet = false
                }
            )
        }

        // Selection action bar overlay (moved next to the back arrow)
        AnimatedVisibility(
            visible = isSelectionMode,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .zIndex(10f)
                .align(Alignment.TopStart)
                .statusBarsPadding()
                .padding(start = 64.dp, top = 4.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val leftSegmentShape = AbsoluteSmoothCornerShape(
                    cornerRadiusTL = 26.dp,
                    cornerRadiusBL = 26.dp,
                    cornerRadiusTR = 8.dp,
                    cornerRadiusBR = 8.dp,
                    smoothnessAsPercentTL = 60,
                    smoothnessAsPercentBL = 60,
                    smoothnessAsPercentTR = 60,
                    smoothnessAsPercentBR = 60
                )
                val rightSegmentShape = AbsoluteSmoothCornerShape(
                    cornerRadiusTL = 8.dp,
                    cornerRadiusBL = 8.dp,
                    cornerRadiusTR = 26.dp,
                    cornerRadiusBR = 26.dp,
                    smoothnessAsPercentTL = 60,
                    smoothnessAsPercentBL = 60,
                    smoothnessAsPercentTR = 60,
                    smoothnessAsPercentBR = 60
                )

                FilledTonalButton(
                    onClick = { multiSelectionState.selectAll(uiState.songs) },
                    shape = leftSegmentShape,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    modifier = Modifier.height(40.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SelectAll,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.presentation_batch_g_selection_all),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium,
                        fontFamily = GoogleSansRounded
                    )
                }

                FilledTonalButton(
                    onClick = { multiSelectionState.clearSelection() },
                    shape = rightSegmentShape,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.secondary,
                        contentColor = MaterialTheme.colorScheme.onSecondary
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    modifier = Modifier.height(40.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Deselect,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.presentation_batch_g_selection_deselect),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium,
                        fontFamily = GoogleSansRounded
                    )
                }
            }
        }
        }
    }
}

private fun albumGroupedRowShape(index: Int, count: Int): RoundedCornerShape {
    val outer = 22.dp
    val inner = 4.dp
    return when {
        count <= 1 -> RoundedCornerShape(outer)
        index == 0 -> RoundedCornerShape(
            topStart = outer, topEnd = outer,
            bottomStart = inner, bottomEnd = inner
        )
        index == count - 1 -> RoundedCornerShape(
            topStart = inner, topEnd = inner,
            bottomStart = outer, bottomEnd = outer
        )
        else -> RoundedCornerShape(inner)
    }
}

@Composable
private fun AlbumOptionsQuickAction(
    modifier: Modifier = Modifier,
    icon: Painter,
    label: String,
    containerColor: Color,
    contentColor: Color,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val alpha = if (enabled) 1f else 0.45f
    Row(
        modifier = modifier
            .height(52.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(containerColor.copy(alpha = if (enabled) 1f else 0.5f))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(
            painter = icon,
            contentDescription = label,
            tint = contentColor.copy(alpha = alpha),
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontFamily = GoogleSansRounded,
            fontWeight = FontWeight.SemiBold,
            color = contentColor.copy(alpha = alpha),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun AlbumActionItem(
    icon: Painter,
    label: String,
    shape: RoundedCornerShape = RoundedCornerShape(18.dp),
    enabled: Boolean = true,
    isDestructive: Boolean = false,
    isDark: Boolean = false,
    onClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val rowBackground = if (isDestructive) {
        if (isDark) lerpColor(colors.errorContainer, Color.Black, 0.34f)
        else colors.errorContainer
    } else {
        colors.surfaceContainerHigh
    }
    val badgeBackground = if (isDestructive) {
        colors.error.copy(alpha = if (isDark) 0.28f else 0.16f)
    } else {
        colors.primary.copy(alpha = if (enabled) 0.88f else 0.38f)
    }
    val iconTint = if (isDestructive) {
        if (isDark) Color(0xFFFFB4AB) else colors.error
    } else {
        colors.onPrimary.copy(alpha = if (enabled) 1f else 0.6f)
    }
    val labelColor = if (isDestructive) {
        if (isDark) Color(0xFFFFDAD6) else colors.onErrorContainer
    } else {
        colors.onSurface.copy(alpha = if (enabled) 1f else 0.45f)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 66.dp)
            .clip(shape)
            .background(rowBackground)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(badgeBackground),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = icon,
                contentDescription = label,
                tint = iconTint,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(modifier = Modifier.width(16.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            fontFamily = GoogleSansRounded,
            fontWeight = FontWeight.Medium,
            color = labelColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun AlbumHeaderButton(
    leading: Boolean,
    onClick: () -> Unit,
    content: @Composable () -> Unit
) {
    val start = if (leading) 24.dp else 6.dp
    val end = if (leading) 6.dp else 24.dp
    Surface(
        onClick = onClick,
        modifier = Modifier.padding(vertical = 4.dp).size(40.dp),
        shape = RoundedCornerShape(topStart = start, bottomStart = start, topEnd = end, bottomEnd = end),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { content() }
    }
}

@Composable
private fun AlbumTopBar(
    album: Album,
    songsCount: Int,
    collapseFraction: Float,
    headerHeight: Dp,
    headerImageRequestSize: Size,
    onHeaderArtworkState: ((AsyncImagePainter.State) -> Unit)? = null,
    onBackPressed: () -> Unit,
    onPlayClick: () -> Unit,
    grouped: Boolean,
    actions: @Composable RowScope.() -> Unit = {}
) {
    val surfaceColor = MaterialTheme.colorScheme.surface
    val statusBarColor =
        if (LocalPixelMusicDarkTheme.current) Color.Black.copy(alpha = 0.6f)
        else Color.White.copy(alpha = 0.4f)
    val solidAlpha = (collapseFraction * 2f).coerceIn(0f, 1f)
    val expandedContentAlpha = 1f - solidAlpha
    val headerOverlayBrush = remember(surfaceColor, expandedContentAlpha) {
        Brush.verticalGradient(
            colors = listOf(
                Color.Transparent,
                surfaceColor.copy(alpha = 0.22f * expandedContentAlpha),
                surfaceColor.copy(alpha = 0.82f * expandedContentAlpha),
                surfaceColor
            )
        )
    }
    val statusBarBrush = remember(statusBarColor) {
        Brush.verticalGradient(colors = listOf(statusBarColor, Color.Transparent))
    }
    val expandedStatusBarFallback = remember(statusBarColor, surfaceColor) {
        statusBarColor.compositeOver(surfaceColor)
    }
    val fallbackStatusBarColor = remember(expandedStatusBarFallback, surfaceColor, solidAlpha) {
        lerpColor(expandedStatusBarFallback, surfaceColor, solidAlpha)
    }
    val titleVerticalBias = lerp(1f, -1f, collapseFraction)
    val shuffleAlignment = BiasAlignment(horizontalBias = 1f, verticalBias = titleVerticalBias)

    PixelMusicStatusBarStyle(color = fallbackStatusBarColor)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(headerHeight)
            .clipToBounds()
    ) {
        if (expandedContentAlpha > 0.01f) {
            SmartImage(
                model = album.albumArtUriString,
                contentDescription = stringResource(R.string.album_cover_for, album.title),
                contentScale = ContentScale.Crop,
                targetSize = headerImageRequestSize,
                allowHardware = true,
                crossfadeDurationMillis = 0,
                alpha = expandedContentAlpha,
                onState = onHeaderArtworkState,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(headerOverlayBrush)
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(80.dp)
                .background(statusBarBrush)
                .align(Alignment.TopCenter)
        )

        CollapsibleCommonTopBar(
            title = album.title,
            subtitle = "${album.artist} • ${formatSongCount(songsCount)}",
            collapseFraction = collapseFraction,
            headerHeight = headerHeight,
            onBackClick = onBackPressed,
            containerColor = surfaceColor.copy(alpha = solidAlpha),
            collapsedTitleStartPadding = 68.dp,
            expandedTitleStartPadding = 24.dp,
            collapsedTitleEndPadding = if (grouped) 92.dp else 56.dp,
            expandedTitleEndPadding = 136.dp,
            containerHeightRange = 112.dp to 56.dp,
            titleStyle = MaterialTheme.typography.headlineMedium.copy(
                fontFamily = GoogleSansRounded,
                fontWeight = FontWeight.SemiBold,
                textGeometricTransform = TextGeometricTransform(scaleX = 1.08f)
            ),
            titleScaleRange = 1f to 1f,
            titleFontSizeRange = 30.sp to 18.sp,
            maxLines = if (collapseFraction < 0.5f) 2 else 1,
            collapsedSubtitleMaxLines = 1,
            expandedSubtitleMaxLines = 2,
            contentColor = MaterialTheme.colorScheme.onSurface,
            subtitleColor = MaterialTheme.colorScheme.onSurfaceVariant,
            fadeSubtitleOnCollapse = false,
            syncStatusBarWithContainer = false
        )

        LargeExtendedFloatingActionButton(
            onClick = onPlayClick,
            shape = RoundedStarShape(sides = 8, curve = 0.05, rotation = 0f),
            modifier = Modifier
                .align(shuffleAlignment)
                .statusBarsPadding()
                .padding(end = 16.dp)
                .graphicsLayer {
                    scaleX = expandedContentAlpha
                    scaleY = expandedContentAlpha
                    alpha = expandedContentAlpha
                }
        ) {
            Icon(Icons.Rounded.Shuffle, contentDescription = stringResource(R.string.cd_shuffle_play_album))
        }

        Row(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(end = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            content = actions
        )
    }
}
