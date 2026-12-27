package com.unshoo.pixelmusic.presentation.components.player

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.unshoo.pixelmusic.presentation.components.LocalMaterialTheme
import com.unshoo.pixelmusic.ui.theme.fastSpatial
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import racra.compose.smooth_corner_rect_library.AbsoluteSmoothCornerShape

private enum class PlaybackButtonType { NONE, PREVIOUS, PLAY_PAUSE, NEXT }

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun AnimatedPlaybackControls(
    isPlayingProvider: () -> Boolean,
    isBufferingProvider: () -> Boolean = { false },
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 90.dp,
    baseWeight: Float = 1f,
    expansionWeight: Float = 1.1f,
    compressionWeight: Float = 0.65f,
    pressAnimationSpec: AnimationSpec<Float>,
    releaseDelay: Long = 220L,
    playPauseCornerPlaying: Dp = 60.dp,
    playPauseCornerPaused: Dp = 26.dp,
    colorOtherButtons: Color = LocalMaterialTheme.current.secondaryContainer,
    colorPlayPause: Color = LocalMaterialTheme.current.primary,
    tintPlayPauseIcon: Color = LocalMaterialTheme.current.onPrimary,
    tintOtherIcons: Color = LocalMaterialTheme.current.onSecondaryContainer,
    colorPreviousButton: Color = colorOtherButtons,
    colorNextButton: Color = colorOtherButtons,
    tintPreviousIcon: Color = tintOtherIcons,
    tintNextIcon: Color = tintOtherIcons,
    playPauseIconSize: Dp = 36.dp,
    iconSize: Dp = 32.dp,
    morphTracker: ArtworkMorphTracker? = null,
    expansionFractionProvider: (() -> Float)? = null,
    rootCoordsHolder: LayoutCoordsHolder? = null,
) {
    val density = LocalDensity.current
    val miniBtnSizePx = remember(density) { with(density) { MiniPlayerMorphMetrics.ButtonSize.toPx() } }
    val miniBtnTopPx = remember(density) { with(density) { MiniPlayerMorphMetrics.ButtonTop.toPx() } }
    val miniEndPadPx = remember(density) { with(density) { MiniPlayerMorphMetrics.EndPadding.toPx() } }
    val miniGapPx = remember(density) { with(density) { MiniPlayerMorphMetrics.ButtonGap.toPx() } }
    val miniIconSizePx = remember(density) { with(density) { MiniPlayerMorphMetrics.IconSize.toPx() } }
    val rowGapPx = remember(density) { with(density) { 6.dp.toPx() } }
    val miniColors = LocalMiniPlayerMorphColors.current
    val rowBounds = remember { MorphElementBounds() }
    val prevBounds = remember { MorphElementBounds() }
    val playBounds = remember { MorphElementBounds() }
    val nextBounds = remember { MorphElementBounds() }

    val isPlaying = isPlayingProvider()
    var activeButton by remember { mutableStateOf<PlaybackButtonType?>(null) }
    var pulseToken by remember { mutableIntStateOf(0) }
    val latestIsPlayingProvider by rememberUpdatedState(newValue = isPlayingProvider)
    val latestOnPrevious by rememberUpdatedState(newValue = onPrevious)
    val latestOnPlayPause by rememberUpdatedState(newValue = onPlayPause)
    val latestOnNext by rememberUpdatedState(newValue = onNext)
    val latestActiveButton by rememberUpdatedState(newValue = activeButton)
    val isPlayPauseLocked =
        activeButton == PlaybackButtonType.NEXT || activeButton == PlaybackButtonType.PREVIOUS
    var playPauseVisualState by remember { mutableStateOf(isPlaying) }
    var pendingPlayPauseState by remember { mutableStateOf<Boolean?>(null) }
    val hapticFeedback = LocalHapticFeedback.current

    val prevWeightAnim = remember { Animatable(baseWeight) }
    val playWeightAnim = remember { Animatable(baseWeight) }
    val nextWeightAnim = remember { Animatable(baseWeight) }

    fun triggerPulse(button: PlaybackButtonType) {
        activeButton = button
        pulseToken += 1
    }

    DisposableEffect(Unit) {
        onDispose {
            activeButton = null
        }
    }

    // Drive expand and settle back sequentially from a monotonic pulse token so rapid taps
    // restart cleanly and weights ALWAYS return to equal baseWeight instead of getting stuck.
    LaunchedEffect(pulseToken) {
        if (pulseToken == 0) {
            activeButton = null
            prevWeightAnim.snapTo(baseWeight)
            playWeightAnim.snapTo(baseWeight)
            nextWeightAnim.snapTo(baseWeight)
            return@LaunchedEffect
        }
        val clicked = activeButton
        if (clicked != null) {
            val expandSpec = tween<Float>(
                durationMillis = releaseDelay.toInt().coerceIn(80, 220),
                easing = FastOutSlowInEasing
            )
            coroutineScope {
                launch {
                    prevWeightAnim.animateTo(
                        if (clicked == PlaybackButtonType.PREVIOUS) expansionWeight else compressionWeight,
                        expandSpec
                    )
                }
                launch {
                    playWeightAnim.animateTo(
                        if (clicked == PlaybackButtonType.PLAY_PAUSE) expansionWeight else compressionWeight,
                        expandSpec
                    )
                }
                launch {
                    nextWeightAnim.animateTo(
                        if (clicked == PlaybackButtonType.NEXT) expansionWeight else compressionWeight,
                        expandSpec
                    )
                }
            }
        }
        coroutineScope {
            launch { prevWeightAnim.animateTo(baseWeight, pressAnimationSpec) }
            launch { playWeightAnim.animateTo(baseWeight, pressAnimationSpec) }
            launch { nextWeightAnim.animateTo(baseWeight, pressAnimationSpec) }
        }
        activeButton = null
    }

    LaunchedEffect(baseWeight) {
        if (activeButton == null) {
            prevWeightAnim.snapTo(baseWeight)
            playWeightAnim.snapTo(baseWeight)
            nextWeightAnim.snapTo(baseWeight)
        }
    }

    LaunchedEffect(isPlaying) {
        if (isPlaying) {
            pendingPlayPauseState = true
            return@LaunchedEffect
        }

        val shouldDelay = latestActiveButton != PlaybackButtonType.PLAY_PAUSE
        if (shouldDelay) {
            delay(releaseDelay)
        }
        if (!latestIsPlayingProvider()) {
            pendingPlayPauseState = false
        }
    }

    LaunchedEffect(isPlayPauseLocked, pendingPlayPauseState) {
        if (!isPlayPauseLocked) {
            pendingPlayPauseState?.let {
                playPauseVisualState = it
                pendingPlayPauseState = null
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
    ) {
        fun exactSlotWidth(weight: Float, fallbackW: Float): Float {
            if (!rowBounds.hasBounds || rowBounds.size.width <= 0) return fallbackW
            val totalW = (prevWeightAnim.value + playWeightAnim.value + nextWeightAnim.value).coerceAtLeast(0.001f)
            val usableW = (rowBounds.size.width.toFloat() - 2f * rowGapPx).coerceAtLeast(1f)
            return usableW * (weight / totalW)
        }

        fun exactSlotLeft(slotIndex: Int, fallbackX: Float): Float {
            if (!rowBounds.hasBounds || rowBounds.size.width <= 0) return fallbackX
            val w0 = exactSlotWidth(prevWeightAnim.value, 0f)
            val w1 = exactSlotWidth(playWeightAnim.value, 0f)
            return when (slotIndex) {
                0 -> rowBounds.offset.x
                1 -> rowBounds.offset.x + w0 + rowGapPx
                else -> rowBounds.offset.x + w0 + rowGapPx + w1 + rowGapPx
            }
        }

        Row(
            modifier = Modifier
                .fillMaxSize()
                .captureUntransformedBounds(rootCoordsHolder, rowBounds),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Micro-interaction: press-scale via fast spatial spring (M3 token).
            val prevInteractionSource = remember { MutableInteractionSource() }
            val isPrevPressed by prevInteractionSource.collectIsPressedAsState()
            val prevPressScale by animateFloatAsState(
                targetValue = if (isPrevPressed) 0.88f else 1f,
                animationSpec = MaterialTheme.motionScheme.fastSpatial(),
                label = "prevPressScale"
            )
            Box(
                modifier = Modifier
                    .weight(prevWeightAnim.value.coerceAtLeast(0.1f))
                    .fillMaxHeight()
                    .morphTransportButton(
                        slot = MiniTransportSlot.PREVIOUS,
                        bounds = prevBounds,
                        morphTracker = morphTracker,
                        expansionFractionProvider = expansionFractionProvider,
                        rootCoordsHolder = rootCoordsHolder,
                        miniBtnSizePx = miniBtnSizePx,
                        miniBtnTopPx = miniBtnTopPx,
                        miniEndPadPx = miniEndPadPx,
                        miniGapPx = miniGapPx,
                        miniCornerDpProvider = { MiniPlayerMorphMetrics.SkipCorner },
                        fullCornerDpProvider = { height / 2 },
                        sourceColor = miniColors?.skipContainer,
                        targetColor = colorPreviousButton,
                        pressScaleProvider = { prevPressScale },
                        exactWidthProvider = { exactSlotWidth(prevWeightAnim.value, it) },
                        exactLeftProvider = { exactSlotLeft(0, it) }
                    )
                    .clickable(
                        interactionSource = prevInteractionSource,
                        indication = remember(tintPreviousIcon) { ripple(bounded = true, color = tintPreviousIcon) }
                    ) {
                        triggerPulse(PlaybackButtonType.PREVIOUS)
                        hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        latestOnPrevious()
                    },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier.morphTransportIcon(
                        bounds = prevBounds,
                        morphTracker = morphTracker,
                        expansionFractionProvider = expansionFractionProvider,
                        miniBtnSizePx = miniBtnSizePx,
                        miniIconSizePx = miniIconSizePx,
                        fullIconSize = iconSize,
                        exactWidthProvider = { exactSlotWidth(prevWeightAnim.value, it) }
                    )
                ) {
                    MorphCrossfadeIcon(
                        morphTracker = morphTracker,
                        expansionFractionProvider = expansionFractionProvider,
                        sourceTint = miniColors?.skipContent,
                        targetTint = tintPreviousIcon,
                        sourceContainerColor = miniColors?.skipContainer,
                        targetContainerColor = colorPreviousButton
                    ) { tint, iconMod ->
                        Icon(
                            imageVector = Icons.Rounded.SkipPrevious,
                            contentDescription = "Anterior",
                            tint = tint,
                            modifier = iconMod.size(iconSize)
                        )
                    }
                }
            }

            // Tween (matching the Crossfade duration) instead of a spring with
            // StiffnessMedium. The old spring took ~600 ms to settle and read
            // playCorner in the composition phase, recomposing AnimatedPlaybackControls
            // every frame for the entire settle. A bounded 220 ms tween that completes
            // alongside the icon Crossfade keeps the recomposition window small enough
            // that it doesn't overlap with a subsequent sheet-collapse gesture.
            val playCorner by animateDpAsState(
                targetValue = if (!playPauseVisualState) playPauseCornerPlaying else playPauseCornerPaused,
                animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                label = "playCorner"
            )
            val miniPlayCornerDp = if (playPauseVisualState) MiniPlayerMorphMetrics.PlayCornerPlaying else MiniPlayerMorphMetrics.PlayCornerPaused
            // Micro-interaction: press-scale on the hero button (fast spatial spring).
            val playInteractionSource = remember { MutableInteractionSource() }
            val isPlayPressed by playInteractionSource.collectIsPressedAsState()
            val playPressScale by animateFloatAsState(
                targetValue = if (isPlayPressed) 0.9f else 1f,
                animationSpec = MaterialTheme.motionScheme.fastSpatial(),
                label = "playPressScale"
            )
            Box(
                modifier = Modifier
                    .weight(playWeightAnim.value.coerceAtLeast(0.1f))
                    .fillMaxHeight()
                    .morphTransportButton(
                        slot = MiniTransportSlot.PLAY_PAUSE,
                        bounds = playBounds,
                        morphTracker = morphTracker,
                        expansionFractionProvider = expansionFractionProvider,
                        rootCoordsHolder = rootCoordsHolder,
                        miniBtnSizePx = miniBtnSizePx,
                        miniBtnTopPx = miniBtnTopPx,
                        miniEndPadPx = miniEndPadPx,
                        miniGapPx = miniGapPx,
                        miniCornerDpProvider = { miniPlayCornerDp },
                        fullCornerDpProvider = { playCorner },
                        sourceColor = miniColors?.playContainer,
                        targetColor = colorPlayPause,
                        pressScaleProvider = { playPressScale },
                        exactWidthProvider = { exactSlotWidth(playWeightAnim.value, it) },
                        exactLeftProvider = { exactSlotLeft(1, it) }
                    )
                    .clickable(
                        interactionSource = playInteractionSource,
                        indication = remember(tintPlayPauseIcon) { ripple(bounded = true, color = tintPlayPauseIcon) }
                    ) {
                        triggerPulse(PlaybackButtonType.PLAY_PAUSE)
                        hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        latestOnPlayPause()
                    },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier.morphTransportIcon(
                        bounds = playBounds,
                        morphTracker = morphTracker,
                        expansionFractionProvider = expansionFractionProvider,
                        miniBtnSizePx = miniBtnSizePx,
                        miniIconSizePx = miniIconSizePx,
                        fullIconSize = playPauseIconSize,
                        exactWidthProvider = { exactSlotWidth(playWeightAnim.value, it) }
                    )
                ) {
                    if (isBufferingProvider() && !isPlaying) {
                        CircularWavyProgressIndicator(
                            modifier = Modifier.size(playPauseIconSize),
                            color = tintPlayPauseIcon
                        )
                    } else {
                        MorphCrossfadeIcon(
                            morphTracker = morphTracker,
                            expansionFractionProvider = expansionFractionProvider,
                            sourceTint = miniColors?.playContent,
                            targetTint = tintPlayPauseIcon,
                            sourceContainerColor = miniColors?.playContainer,
                            targetContainerColor = colorPlayPause
                        ) { tint, iconMod ->
                            Box(modifier = iconMod) {
                                MorphingPlayPauseIcon(
                                    isPlaying = playPauseVisualState,
                                    tint = tint,
                                    size = playPauseIconSize
                                )
                            }
                        }
                    }
                }
            }

            // Micro-interaction: press-scale via fast spatial spring (M3 token).
            val nextInteractionSource = remember { MutableInteractionSource() }
            val isNextPressed by nextInteractionSource.collectIsPressedAsState()
            val nextPressScale by animateFloatAsState(
                targetValue = if (isNextPressed) 0.88f else 1f,
                animationSpec = MaterialTheme.motionScheme.fastSpatial(),
                label = "nextPressScale"
            )
            Box(
                modifier = Modifier
                    .weight(nextWeightAnim.value.coerceAtLeast(0.1f))
                    .fillMaxHeight()
                    .morphTransportButton(
                        slot = MiniTransportSlot.NEXT,
                        bounds = nextBounds,
                        morphTracker = morphTracker,
                        expansionFractionProvider = expansionFractionProvider,
                        rootCoordsHolder = rootCoordsHolder,
                        miniBtnSizePx = miniBtnSizePx,
                        miniBtnTopPx = miniBtnTopPx,
                        miniEndPadPx = miniEndPadPx,
                        miniGapPx = miniGapPx,
                        miniCornerDpProvider = { MiniPlayerMorphMetrics.SkipCorner },
                        fullCornerDpProvider = { height / 2 },
                        sourceColor = miniColors?.skipContainer,
                        targetColor = colorNextButton,
                        pressScaleProvider = { nextPressScale },
                        exactWidthProvider = { exactSlotWidth(nextWeightAnim.value, it) },
                        exactLeftProvider = { exactSlotLeft(2, it) }
                    )
                    .clickable(
                        interactionSource = nextInteractionSource,
                        indication = remember(tintNextIcon) { ripple(bounded = true, color = tintNextIcon) }
                    ) {
                        triggerPulse(PlaybackButtonType.NEXT)
                        hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        latestOnNext()
                    },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier.morphTransportIcon(
                        bounds = nextBounds,
                        morphTracker = morphTracker,
                        expansionFractionProvider = expansionFractionProvider,
                        miniBtnSizePx = miniBtnSizePx,
                        miniIconSizePx = miniIconSizePx,
                        fullIconSize = iconSize,
                        exactWidthProvider = { exactSlotWidth(nextWeightAnim.value, it) }
                    )
                ) {
                    MorphCrossfadeIcon(
                        morphTracker = morphTracker,
                        expansionFractionProvider = expansionFractionProvider,
                        sourceTint = miniColors?.skipContent,
                        targetTint = tintNextIcon,
                        sourceContainerColor = miniColors?.skipContainer,
                        targetContainerColor = colorNextButton
                    ) { tint, iconMod ->
                        Icon(
                            imageVector = Icons.Rounded.SkipNext,
                            contentDescription = "Siguiente",
                            tint = tint,
                            modifier = iconMod.size(iconSize)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MorphingPlayPauseIcon(
    isPlaying: Boolean,
    tint: Color,
    size: Dp,
) {
    Crossfade(
        targetState = isPlaying,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "playPauseCrossfade"
    ) { playing ->
        Icon(
            imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
            contentDescription = if (playing) "Pausar" else "Reproducir",
            tint = tint,
            modifier = Modifier.size(size)
        )
    }
}
