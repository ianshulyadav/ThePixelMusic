package com.unshoo.pixelmusic.presentation.components.player

import com.unshoo.pixelmusic.R
import androidx.compose.ui.res.stringResource
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.unshoo.pixelmusic.presentation.components.LocalMaterialTheme
import com.unshoo.pixelmusic.ui.theme.LocalPerformanceModeEnabled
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
                        miniCornerDpProvider = { MiniPlayerMorphMetrics.ButtonCorner },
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
                        exactWidthProvider = { exactSlotWidth(prevWeightAnim.value, it) },
                        slot = MiniTransportSlot.PREVIOUS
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
                            contentDescription = stringResource(R.string.ui_label_previous),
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
                        miniCornerDpProvider = { MiniPlayerMorphMetrics.ButtonCorner },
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
                        exactWidthProvider = { exactSlotWidth(playWeightAnim.value, it) },
                        slot = MiniTransportSlot.PLAY_PAUSE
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
                        miniCornerDpProvider = { MiniPlayerMorphMetrics.ButtonCorner },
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
                        exactWidthProvider = { exactSlotWidth(nextWeightAnim.value, it) },
                        slot = MiniTransportSlot.NEXT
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
                            contentDescription = stringResource(R.string.ui_label_next),
                            tint = tint,
                            modifier = iconMod.size(iconSize)
                        )
                    }
                }
            }
        }
    }
}

/** The mini and expanded controls share one outline so the handoff keeps the same optical centre. */
@Composable
internal fun MorphingPlayPauseIcon(
    isPlaying: Boolean,
    tint: Color,
    size: Dp,
    modifier: Modifier = Modifier,
) {
    val progress by animateFloatAsState(
        targetValue = if (isPlaying) 1f else 0f,
        animationSpec = if (LocalPerformanceModeEnabled.current) snap() else
            tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "playPauseShapeMorph",
    )
    val path = remember { Path() }
    val desc = if (isPlaying) "Pause" else "Play"
    Canvas(modifier.size(size).semantics { contentDescription = desc }) {
        path.rewind()
        val unit = this.size.minDimension / 24f
        val t = progress
        path.addPlayPauseBar(leftPlay, 6f, t, unit)
        path.addPlayPauseBar(rightPlay, 14f, t, unit)
        // The tip gains area faster than the stem as the bars separate. Compensate
        // for the measured centroid drift in viewport units (peak ~0.37 at halfway).
        val drift = (0.09f + 1.3f * t) * (1f - t)
        translate(left = -drift * unit) { drawPath(path, tint) }
    }
}

// Top contours in a 24-unit viewport. The halves share an edge at x=12 in Play.
// The triangle sits slightly right of geometric centre to balance its heavier left edge.
private val leftPlay = floatArrayOf(
    7.5f, 6.9f,
    7.5f, 5.5f, 8.7f, 4.8f, 9.9f, 5.5f,
    12f, 6.7f,
    12f, 6.7f, 12f, 6.7f, 12f, 6.7f,
)
private val rightPlay = floatArrayOf(
    12f, 6.7f,
    12f, 6.7f, 12f, 6.7f, 12f, 6.7f,
    19f, 10.7f,
    19.5f, 10.986f, 19.75f, 11.45f, 19.75f, 12f,
)

// Two matching cubic curves per cap, mirrored vertically. The tip opens into the
// right bar without switching paths mid-animation, including when a tap reverses it.
private fun Path.addPlayPauseBar(play: FloatArray, left: Float, t: Float, unit: Float) {
    fun x(i: Int, dx: Float) = lerp(play[i], left + dx, t) * unit
    fun y(i: Int, end: Float) = lerp(play[i], end, t) * unit
    val height = 24f * unit
    val x0 = x(0, 0f)
    val y0 = y(1, 7f)
    val x1 = x(2, 0f)
    val y1 = y(3, 5.895f)
    val x2 = x(4, 0.895f)
    val y2 = y(5, 5f)
    val x3 = x(6, 2f)
    val y3 = y(7, 5f)
    val x4 = x(8, 2f)
    val y4 = y(9, 5f)
    val x5 = x(10, 3.105f)
    val y5 = y(11, 5f)
    val x6 = x(12, 4f)
    val y6 = y(13, 5.895f)
    val x7 = x(14, 4f)
    val y7 = y(15, 7f)
    moveTo(x0, y0)
    cubicTo(x1, y1, x2, y2, x3, y3)
    lineTo(x4, y4)
    cubicTo(x5, y5, x6, y6, x7, y7)
    lineTo(x7, height - y7)
    cubicTo(x6, height - y6, x5, height - y5, x4, height - y4)
    lineTo(x3, height - y3)
    cubicTo(x2, height - y2, x1, height - y1, x0, height - y0)
    close()
}
