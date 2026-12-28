package com.unshoo.pixelmusic.presentation.screens

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import androidx.navigation.NavController
import com.unshoo.pixelmusic.R
import com.unshoo.pixelmusic.data.model.Song
import com.unshoo.pixelmusic.presentation.components.MiniPlayerHeight
import com.unshoo.pixelmusic.presentation.components.SmartImage
import com.unshoo.pixelmusic.presentation.components.explore.ExploreCategoryChips
import com.unshoo.pixelmusic.presentation.components.subcomps.EnhancedSongListItem
import com.unshoo.pixelmusic.presentation.components.threeShapeSwitch
import com.unshoo.pixelmusic.presentation.viewmodel.PlayerViewModel
import com.unshoo.pixelmusic.presentation.viewmodel.QuickPicksViewModel
import com.unshoo.pixelmusic.utils.formatDuration
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

@androidx.annotation.OptIn(UnstableApi::class)
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun QuickPicksAllScreen(
    playerViewModel: PlayerViewModel,
    navController: NavController,
    quickPicksViewModel: QuickPicksViewModel = hiltViewModel()
) {
    val songs by quickPicksViewModel.quickPicks.collectAsStateWithLifecycle()
    val isLoading by quickPicksViewModel.isLoading.collectAsStateWithLifecycle()
    val selectedCategory by quickPicksViewModel.selectedCategory.collectAsStateWithLifecycle()
    val categories by quickPicksViewModel.categories.collectAsStateWithLifecycle()

    val currentSongId by remember(playerViewModel.stablePlayerState) {
        playerViewModel.stablePlayerState.map { it.currentSong?.id }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = null)
    val isPlaying by remember(playerViewModel.stablePlayerState) {
        playerViewModel.stablePlayerState.map { it.isPlaying }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = false)

    val listState = rememberLazyListState()
    val surface = MaterialTheme.colorScheme.surface
    val primary = MaterialTheme.colorScheme.primary
    val backgroundBrush = remember(surface, primary) {
        Brush.verticalGradient(
            colors = listOf(
                primary.copy(alpha = 0.22f),
                surface.copy(alpha = 0.55f),
                surface
            ),
            endY = 1100f
        )
    }
    val navBarPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val playAllLabel = stringResource(R.string.action_play_all)
    val shuffleLabel = stringResource(R.string.shortcut_shuffle_short)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(backgroundBrush)
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                bottom = MiniPlayerHeight + navBarPadding + 24.dp
            ),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            item(key = "qp_header") {
                QuickPicksHeroHeader(
                    songs = songs,
                    isLoading = isLoading,
                    scrollState = listState,
                    onRefresh = { quickPicksViewModel.refresh(force = true) }
                )
            }

            if (songs.isNotEmpty()) {
                item(key = "qp_actions") {
                    QuickPicksActions(
                        playAllLabel = playAllLabel,
                        shuffleLabel = shuffleLabel,
                        onPlay = {
                            val first = songs.firstOrNull() ?: return@QuickPicksActions
                            playerViewModel.playSongs(songs, first, "Quick Picks")
                            if (selectedCategory == "All") playerViewModel.scheduleQuickPicksQueueFill(first)
                        },
                        onShuffle = {
                            playerViewModel.playSongsShuffled(
                                songsToPlay = songs,
                                queueName = "Quick Picks",
                                startAtZero = true
                            )
                        },
                        modifier = Modifier
                            .padding(horizontal = 16.dp)
                            .padding(top = 8.dp, bottom = 4.dp)
                    )
                }
            }

            if (categories.size > 1) {
                item(key = "qp_chips") {
                    ExploreCategoryChips(
                        categories = categories,
                        labelFor = { formatCategoryTitle(it) },
                        selected = selectedCategory,
                        onSelect = { quickPicksViewModel.setCategory(it) },
                        modifier = Modifier.padding(top = 4.dp, bottom = 6.dp)
                    )
                }
            }

            if (isLoading && songs.isEmpty()) {
                item(key = "qp_loading") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        ContainedLoadingIndicator()
                    }
                }
            } else if (songs.isEmpty()) {
                item(key = "qp_empty") {
                    Text(
                        text = stringResource(R.string.ui_label_no_songs_found),
                        modifier = Modifier.padding(24.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                itemsIndexed(songs, key = { index, song -> "${song.id}_$index" }) { _, song ->
                    EnhancedSongListItem(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        song = song,
                        isCurrentSong = currentSongId == song.id,
                        isPlaying = currentSongId == song.id && isPlaying,
                        onClick = {
                            playerViewModel.showAndPlaySong(song, songs, "Quick Picks")
                        },
                        onMoreOptionsClick = { clickedSong ->
                            playerViewModel.selectSongForInfo(clickedSong)
                        }
                    )
                }
            }
        }

        // Top status-bar scrim so scrolled songs tuck cleanly behind the back button.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .height(84.dp)
                .background(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            surface.copy(alpha = 0.72f),
                            surface.copy(alpha = 0.25f),
                            Color.Transparent,
                        )
                    )
                )
        )

        // Bottom scrim behind the floating mini player.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .height(72.dp)
                .background(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.5f),
                            MaterialTheme.colorScheme.surfaceContainerLowest
                        )
                    )
                )
        )

        // Floating back button.
        FilledIconButton(
            onClick = { navController.popBackStack() },
            colors = IconButtonDefaults.filledIconButtonColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f),
                contentColor = MaterialTheme.colorScheme.onSurface
            ),
            modifier = Modifier
                .statusBarsPadding()
                .padding(start = 12.dp, top = 8.dp)
                .clip(CircleShape)
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = stringResource(R.string.ui_label_back)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun QuickPicksHeroHeader(
    songs: List<Song>,
    isLoading: Boolean,
    scrollState: LazyListState,
    onRefresh: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val titleStyle = rememberQuickPicksTitleStyle()
    val albumArts = remember(songs) {
        songs.mapNotNull { it.albumArtUriString?.takeIf(String::isNotBlank) }
            .distinct()
            .take(3)
    }
    val totalDuration = remember(songs) { songs.sumOf { it.duration } }
    val parallaxOffset by remember {
        derivedStateOf {
            if (scrollState.firstVisibleItemIndex == 0) scrollState.firstVisibleItemScrollOffset * 0.45f else 0f
        }
    }
    val headerAlpha by remember {
        derivedStateOf {
            (1f - (scrollState.firstVisibleItemScrollOffset / 560f)).coerceIn(0f, 1f)
        }
    }
    val refreshLabel = stringResource(R.string.home_empty_placeholder_refresh)
    val subtitleText = when {
        isLoading -> stringResource(R.string.quick_picks_fetching_from_yt)
        songs.isNotEmpty() && totalDuration > 0L ->
            "${stringResource(R.string.quick_picks_songs_from_yt, songs.size)} · ${formatDuration(totalDuration)}"
        songs.isNotEmpty() -> stringResource(R.string.quick_picks_songs_from_yt, songs.size)
        else -> null
    }
    val refreshShape = MaterialShapes.Cookie9Sided.toShape()

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(292.dp)
            .graphicsLayer {
                translationY = parallaxOffset
                alpha = headerAlpha
            }
    ) {
        if (albumArts.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy((-72).dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    albumArts.forEachIndexed { index, artUrl ->
                        val size = if (index == 1) 196.dp else 160.dp
                        val rotation = when (index) {
                            0 -> -14f
                            2 -> 14f
                            else -> 0f
                        }
                        val shape = threeShapeSwitch(index, thirdShapeCornerRadius = 28.dp)
                        if (index == 2) {
                            Box(
                                modifier = Modifier.layout { measurable, constraints ->
                                    val placeable = measurable.measure(
                                        Constraints.fixed(width = size.roundToPx(), height = size.roundToPx())
                                    )
                                    layout(constraints.maxWidth, placeable.height) {
                                        placeable.placeRelative((constraints.maxWidth - placeable.width) / 2, 0)
                                    }
                                }
                            ) {
                                Box(
                                    modifier = Modifier
                                        .graphicsLayer { rotationZ = rotation }
                                        .clip(shape)
                                ) {
                                    SmartImage(
                                        model = artUrl,
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(size)
                                    .graphicsLayer { rotationZ = rotation }
                                    .clip(shape)
                            ) {
                                SmartImage(
                                    model = artUrl,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                    }
                }
            }
        }

        // Smooth fade from collage into the screen surface behind title and controls.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            colors.surface.copy(alpha = 0.08f),
                            Color.Transparent,
                            colors.surface.copy(alpha = 0.52f),
                            colors.surface.copy(alpha = 0.90f),
                            colors.surface
                        ),
                        startY = 0f,
                        endY = 820f
                    )
                )
        )

        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 12.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = stringResource(R.string.quick_picks_title),
                    style = titleStyle,
                    color = colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                subtitleText?.let { subtitle ->
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Surface(
                onClick = onRefresh,
                enabled = !isLoading,
                shape = refreshShape,
                color = colors.primaryContainer,
                contentColor = colors.onPrimaryContainer,
                modifier = Modifier
                    .size(56.dp)
                    .semantics {
                        contentDescription = refreshLabel
                        role = Role.Button
                    }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    val rotation = if (isLoading) {
                        val spin = rememberInfiniteTransition(label = "qp_refresh_spin")
                        val angle by spin.animateFloat(
                            initialValue = 0f,
                            targetValue = 360f,
                            animationSpec = infiniteRepeatable(
                                animation = tween(900, easing = LinearEasing),
                                repeatMode = RepeatMode.Restart
                            ),
                            label = "qp_refresh_angle"
                        )
                        angle
                    } else 0f
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        modifier = Modifier
                            .size(24.dp)
                            .graphicsLayer { rotationZ = rotation }
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickPicksActions(
    playAllLabel: String,
    shuffleLabel: String,
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(58.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Button(
            onClick = onPlay,
            modifier = Modifier
                .weight(1f)
                .height(58.dp),
            shape = RoundedCornerShape(
                topStart = 29.dp,
                topEnd = 12.dp,
                bottomStart = 29.dp,
                bottomEnd = 12.dp
            )
        ) {
            Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = null,
                modifier = Modifier.size(ButtonDefaults.IconSize)
            )
            Spacer(Modifier.width(ButtonDefaults.IconSpacing))
            Text(playAllLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        FilledTonalButton(
            onClick = onShuffle,
            modifier = Modifier
                .weight(1f)
                .height(58.dp),
            shape = RoundedCornerShape(
                topStart = 12.dp,
                topEnd = 29.dp,
                bottomStart = 12.dp,
                bottomEnd = 29.dp
            )
        ) {
            Icon(
                imageVector = Icons.Rounded.Shuffle,
                contentDescription = null,
                modifier = Modifier.size(ButtonDefaults.IconSize)
            )
            Spacer(Modifier.width(ButtonDefaults.IconSpacing))
            Text(shuffleLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@OptIn(ExperimentalTextApi::class)
@Composable
private fun rememberQuickPicksTitleStyle(): TextStyle = remember {
    TextStyle(
        fontFamily = FontFamily(
            Font(
                resId = R.font.gflex_variable,
                variationSettings = FontVariation.Settings(
                    FontVariation.weight(436),
                    FontVariation.width(102f),
                    FontVariation.Setting("ROND", 100f),
                    FontVariation.Setting("XTRA", 520f),
                    FontVariation.Setting("YOPQ", 90f),
                    FontVariation.Setting("YTLC", 505f)
                )
            )
        ),
        fontWeight = FontWeight(760),
        fontSize = 38.sp,
        lineHeight = 42.sp,
    )
}
