package com.unshoo.pixelmusic.presentation.components

import androidx.annotation.OptIn
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import com.unshoo.pixelmusic.data.model.Song
import com.unshoo.pixelmusic.data.preferences.FullPlayerLoadingTweaks
import com.unshoo.pixelmusic.presentation.components.player.FullPlayerContent
import com.unshoo.pixelmusic.presentation.components.scoped.FullPlayerVisualState
import com.unshoo.pixelmusic.presentation.components.scoped.rememberFullPlayerRuntimePolicy
import com.unshoo.pixelmusic.presentation.viewmodel.PlayerSheetState
import com.unshoo.pixelmusic.presentation.viewmodel.PlayerViewModel
import com.unshoo.pixelmusic.presentation.viewmodel.StablePlayerState

internal val LocalInlineDockTransition = androidx.compose.runtime.compositionLocalOf { false }

@OptIn(UnstableApi::class)
@Composable
internal fun BoxScope.UnifiedPlayerMiniAndFullLayers(
    currentSong: Song?,
    miniPlayerScheme: ColorScheme?,
    overallSheetTopCornerRadiusProvider: () -> Dp,
    infrequentPlayerState: StablePlayerState,
    isCastConnecting: Boolean,
    isPreparingPlayback: Boolean,
    playerContentExpansionFraction: Animatable<Float, AnimationVector1D>,
    albumColorScheme: ColorScheme,
    bottomSheetOpenFraction: State<Float>,
    fullPlayerVisualState: FullPlayerVisualState,
    containerHeight: Dp,
    currentQueueSourceName: String,
    currentSheetContentState: PlayerSheetState,
    carouselStyle: String,
    fullPlayerLoadingTweaks: FullPlayerLoadingTweaks,
    isSheetDragGestureActive: Boolean = false,
    playerViewModel: PlayerViewModel,
    currentPositionProvider: () -> Long,
    isFavorite: Boolean,
    shouldRenderFullPlayer: Boolean = true,
    onShowQueueClicked: () -> Unit,
    onQueueDragStart: () -> Unit,
    onQueueDrag: (Float) -> Unit,
    onQueueRelease: (Float, Float) -> Unit,
    onShowCastClicked: () -> Unit
) {
    // Layer order only flips at the halfway point. Reading the fraction straight in
    // composition (for zIndex) recomposed the whole sheet on every animation frame.
    val miniOnTop by remember(playerContentExpansionFraction) {
        derivedStateOf { playerContentExpansionFraction.value < 0.5f }
    }
    val morphControlsEnabled by rememberBooleanPreference(
        context = androidx.compose.ui.platform.LocalContext.current,
        key = UiEffectPreferenceKeys.FULL_PLAYER_MORPH_CONTROLS,
        default = true
    )
    val inlineDockTransition = LocalInlineDockTransition.current
    val inlineDockMorphSource = com.unshoo.pixelmusic.presentation.components.player.LocalInlineDockMorphSource.current
    currentSong?.let { currentSongNonNull ->
        val miniMorphColors = remember(miniPlayerScheme, inlineDockTransition, inlineDockMorphSource) {
            if (inlineDockTransition && inlineDockMorphSource != null && inlineDockMorphSource.isActive) {
                com.unshoo.pixelmusic.presentation.components.player.MiniPlayerMorphColors(
                    playContainer = inlineDockMorphSource.playContainerColor.takeIf { it != androidx.compose.ui.graphics.Color.Unspecified }
                        ?: miniPlayerScheme?.primary ?: androidx.compose.ui.graphics.Color.Unspecified,
                    playContent = inlineDockMorphSource.playContentColor.takeIf { it != androidx.compose.ui.graphics.Color.Unspecified }
                        ?: miniPlayerScheme?.onPrimary ?: androidx.compose.ui.graphics.Color.Unspecified,
                    skipContainer = inlineDockMorphSource.skipContainerColor,
                    skipContent = inlineDockMorphSource.skipContentColor.takeIf { it != androidx.compose.ui.graphics.Color.Unspecified }
                        ?: miniPlayerScheme?.primary ?: androidx.compose.ui.graphics.Color.Unspecified,
                )
            } else {
                miniPlayerScheme?.let { scheme ->
                    com.unshoo.pixelmusic.presentation.components.player.MiniPlayerMorphColors(
                        playContainer = scheme.primary,
                        playContent = scheme.onPrimary,
                        skipContainer = scheme.onPrimary,
                        skipContent = scheme.primary
                    )
                }
            }
        }
        miniPlayerScheme?.let { readyScheme ->
            CompositionLocalProvider(
                LocalMaterialTheme provides readyScheme
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .height(MiniPlayerHeight)
                        .graphicsLayer {
                            val f = playerContentExpansionFraction.value
                            if (inlineDockTransition) {
                                // Never flash the stacked mini player when expanding/collapsing from inline dock.
                                translationY = 10000f
                                alpha = 0f
                                scaleX = 1f
                                scaleY = 1f
                            } else if (morphControlsEnabled) {
                                // Keep MiniPlayer off-screen during morph so its controls/art never
                                // double-render behind the flying shared elements in FullPlayer.
                                val hidden = f > 0.004f
                                translationY = if (hidden) 10000f else 0f
                                alpha = if (hidden) 0f else 1f
                                scaleX = 1f
                                scaleY = 1f
                            } else {
                                // Restore classic expansion fade + shrink when shared-element morph is off.
                                val rawAlpha = (1f - f * 3.5f).coerceIn(0f, 1f)
                                alpha = rawAlpha * rawAlpha
                                val s = lerp(1f, 0.85f, f)
                                scaleX = s
                                scaleY = s
                                translationY = if (f >= 0.30f) 10000f else 0f
                            }
                        }
                        .zIndex(if (miniOnTop) 1f else 0f)
                ) {
                    MiniPlayerContentInternal(
                        song = currentSongNonNull,
                        cornerRadiusAlb = 12.dp,
                        isPlaying = infrequentPlayerState.isPlaying,
                        isCastConnecting = isCastConnecting,
                        isPreparingPlayback = isPreparingPlayback,
                        isBuffering = infrequentPlayerState.isBuffering,
                        currentPositionProvider = currentPositionProvider,
                        onPlayPause = { playerViewModel.playPause() },
                        onPrevious = { playerViewModel.previousSong() },
                        onNext = { playerViewModel.nextSong() },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }

        if (shouldRenderFullPlayer) {
            CompositionLocalProvider(
                LocalMaterialTheme provides albumColorScheme,
                com.unshoo.pixelmusic.presentation.components.player.LocalMiniPlayerMorphColors provides miniMorphColors
            ) {
                val fullPlayerRuntimePolicy = rememberFullPlayerRuntimePolicy(
                    currentSheetState = currentSheetContentState,
                    expansionFraction = playerContentExpansionFraction,
                    bottomSheetOpenFraction = bottomSheetOpenFraction
                )

                val currentPlaybackQueue by playerViewModel.queueFlow
                    .collectAsStateWithLifecycle()

                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .wrapContentHeight(align = Alignment.Top, unbounded = true)
                        .height(containerHeight)
                        .graphicsLayer {
                            val f = playerContentExpansionFraction.value
                            if (inlineDockTransition) {
                                // Keep FullPlayer at 1:1 window scale/position so shared morph elements
                                // fly directly from/to the inline dock's exact measured coordinates.
                                if (f <= 0.004f) {
                                    translationY = 10000f
                                    alpha = 0f
                                } else {
                                    alpha = 1f
                                    translationY = 0f
                                    val cs = lerp(1f, 0.972f, bottomSheetOpenFraction.value)
                                    scaleX = cs
                                    scaleY = cs
                                }
                            } else if (morphControlsEnabled) {
                                if (f <= 0.004f) {
                                    translationY = 10000f
                                    alpha = 0f
                                } else {
                                    // Keep FullPlayer at alpha = 1f and scale = 1f during expand/collapse
                                    // so shared morph elements align 1:1 with MiniPlayer and avoid a
                                    // full-screen offscreen group layer every animation frame.
                                    alpha = 1f
                                    translationY = 0f
                                    val cs = lerp(1f, 0.972f, bottomSheetOpenFraction.value)
                                    scaleX = cs
                                    scaleY = cs
                                }
                            } else {
                                // Restore classic zoom (0.88 -> 1.0), slide-up, and delayed fade
                                // so FullPlayer never bleeds behind the MiniPlayer on open.
                                if (f <= 0.05f) {
                                    translationY = 10000f
                                    alpha = 0f
                                } else {
                                    alpha = fullPlayerVisualState.contentAlpha
                                    translationY = fullPlayerVisualState.translationY
                                    val cs = fullPlayerVisualState.contentScale * lerp(1f, 0.972f, bottomSheetOpenFraction.value)
                                    scaleX = cs
                                    scaleY = cs
                                }
                            }
                        }
                        .zIndex(if (miniOnTop) 0f else 1f)
                ) {
                    val latestInfrequentPlayerState = rememberUpdatedState(infrequentPlayerState)
                    val latestIsFavorite = rememberUpdatedState(isFavorite)
                    val expansionFractionProvider = remember(playerContentExpansionFraction) {
                        { playerContentExpansionFraction.value }
                    }
                    val isPlayingProvider = remember {
                        { latestInfrequentPlayerState.value.isPlaying }
                    }
                    val playWhenReadyProvider = remember {
                        { latestInfrequentPlayerState.value.playWhenReady }
                    }
                    val repeatModeProvider = remember {
                        { latestInfrequentPlayerState.value.repeatMode }
                    }
                    val isShuffleEnabledProvider = remember {
                        { latestInfrequentPlayerState.value.isShuffleEnabled }
                    }
                    val totalDurationProvider = remember {
                        { latestInfrequentPlayerState.value.totalDuration }
                    }
                    val lyricsProvider = remember {
                        { latestInfrequentPlayerState.value.lyrics }
                    }
                    val isFavoriteProvider = remember {
                        { latestIsFavorite.value }
                    }
                    val onPlayPause = remember(playerViewModel) { playerViewModel::playPause }
                    val onSeek = remember(playerViewModel) { playerViewModel::seekTo }
                    val onNext = remember(playerViewModel) { playerViewModel::nextSong }
                    val onPrevious = remember(playerViewModel) { playerViewModel::previousSong }
                    val onCollapse = remember(playerViewModel) {
                        { playerViewModel.collapsePlayerSheet() }
                    }
                    val onShuffleToggle = remember(playerViewModel) {
                        { playerViewModel.toggleShuffle() }
                    }
                    val onRepeatToggle = remember(playerViewModel) { playerViewModel::cycleRepeatMode }
                    val onFavoriteToggle = remember(playerViewModel) { playerViewModel::toggleFavorite }

                    FullPlayerContent(
                        currentSong = currentSongNonNull,
                        currentPlaybackQueue = currentPlaybackQueue,
                        currentQueueSourceName = currentQueueSourceName,
                        currentMediaItemIndex = infrequentPlayerState.currentMediaItemIndex,
                        isShuffleEnabled = infrequentPlayerState.isShuffleEnabled,
                        shuffleTransitionInProgress = infrequentPlayerState.isShuffleTransitionInProgress,
                        repeatMode = infrequentPlayerState.repeatMode,
                        allowRealtimeUpdates = fullPlayerRuntimePolicy.allowRealtimeUpdates,
                        expansionFractionProvider = expansionFractionProvider,
                        currentSheetState = currentSheetContentState,
                        carouselStyle = carouselStyle,
                        loadingTweaks = fullPlayerLoadingTweaks,
                        isSheetDragGestureActive = isSheetDragGestureActive,
                        playerViewModel = playerViewModel,
                        currentPositionProvider = currentPositionProvider,
                        isPlayingProvider = isPlayingProvider,
                        playWhenReadyProvider = playWhenReadyProvider,
                        repeatModeProvider = repeatModeProvider,
                        isShuffleEnabledProvider = isShuffleEnabledProvider,
                        totalDurationProvider = totalDurationProvider,
                        lyricsProvider = lyricsProvider,
                        isCastConnecting = isCastConnecting,
                        isFavoriteProvider = isFavoriteProvider,
                        onPlayPause = onPlayPause,
                        onSeek = onSeek,
                        onNext = onNext,
                        onPrevious = onPrevious,
                        onCollapse = onCollapse,
                        onShowQueueClicked = onShowQueueClicked,
                        onQueueDragStart = onQueueDragStart,
                        onQueueDrag = onQueueDrag,
                        onQueueRelease = onQueueRelease,
                        onShowCastClicked = onShowCastClicked,
                        onShuffleToggle = onShuffleToggle,
                        onRepeatToggle = onRepeatToggle,
                        onFavoriteToggle = onFavoriteToggle
                    )
                }
            }
        }
    }
}
