package com.unshoo.pixelmusic.presentation.components.player

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import kotlin.math.hypot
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

/**
 * Material 3 Expressive geometric Play ↔ Pause shape morph.
 * Continuously transforms the rounded Play triangle (split seamlessly into two halves)
 * into two vertical rounded Pause bars in draw phase using a spatial spring — zero fade/crossfade.
 */
@Composable
internal fun MorphingPlayPauseIcon(
    isPlaying: Boolean,
    tint: Color,
    size: Dp,
    modifier: Modifier = Modifier,
) {
    val progress by animateFloatAsState(
        targetValue = if (isPlaying) 1f else 0f,
        animationSpec = spring(
            dampingRatio = 0.72f,
            stiffness = 420f,
            visibilityThreshold = 0.001f
        ),
        label = "playPauseShapeMorph"
    )
    val path = remember { Path() }
    val desc = if (isPlaying) "Pause" else "Play"

    Canvas(
        modifier = modifier
            .size(size)
            .semantics { contentDescription = desc }
    ) {
        val w = this.size.width
        val h = this.size.height
        val t = progress.coerceIn(0f, 1f)
        val minDim = minOf(w, h)
        // Plush circular-fillet corners on the Play triangle (zero sharp tips or kinks)
        // morphing into exact semicircular pill ends on the Pause bars (half of 0.18 bar width = 0.09).
        // Seam corners start sharp (0f) at t = 0 so the two halves fuse with zero notch or hairline gap.
        val outerR = lerp(0.175f, 0.09f, t) * minDim
        val seamR = lerp(0f, 0.09f, t) * minDim
        // Cubic Bezier handle ratio matching an exact circular arc for a 60° corner (0.45)
        // and a 90° quarter-circle corner (0.552).
        val handleK = lerp(0.45f, 0.552f, t)

        fun pt(x0: Float, y0: Float, x1: Float, y1: Float) =
            Offset(lerp(x0, x1, t) * w, lerp(y0, y1, t) * h)

        path.rewind()
        // Collinear Play triangle: L0=(0.21, 0.14), L3=(0.21, 0.86), apex=(0.90, 0.50), split at x=0.54
        // Left half of Play triangle -> Left Pause bar
        addRoundedQuad(
            path = path,
            p0 = pt(0.21f, 0.14f, 0.255f, 0.19f),
            p1 = pt(0.555f, 0.320f, 0.435f, 0.19f),
            p2 = pt(0.555f, 0.680f, 0.435f, 0.81f),
            p3 = pt(0.21f, 0.86f, 0.255f, 0.81f),
            r0 = outerR, r1 = seamR, r2 = seamR, r3 = outerR,
            handleK = handleK
        )
        // Right half (tip) of Play triangle -> Right Pause bar (smooth circular apex at t = 0)
        addRoundedRightHalf(
            path = path,
            p0 = pt(0.525f, 0.304f, 0.565f, 0.19f),
            p1 = pt(0.90f, 0.50f, 0.745f, 0.19f),
            p2 = pt(0.90f, 0.50f, 0.745f, 0.81f),
            p3 = pt(0.525f, 0.696f, 0.565f, 0.81f),
            seamR = seamR,
            outerR = outerR,
            tipR = lerp(0.19f, 0.09f, t) * minDim,
            handleK = handleK,
            morphT = t
        )
        drawPath(path = path, color = tint)
    }
}

private fun addRoundedRightHalf(
    path: Path,
    p0: Offset, p1: Offset, p2: Offset, p3: Offset,
    seamR: Float,
    outerR: Float,
    tipR: Float,
    handleK: Float,
    morphT: Float
) {
    fun edgeLen(a: Offset, b: Offset): Float = hypot(b.x - a.x, b.y - a.y)
    fun towards(from: Offset, to: Offset, dist: Float): Offset {
        val len = edgeLen(from, to)
        if (len <= 0.0001f) return from
        val ratio = (dist / len).coerceIn(0f, 0.48f)
        return Offset(from.x + (to.x - from.x) * ratio, from.y + (to.y - from.y) * ratio)
    }
    fun lerpOffset(a: Offset, b: Offset, t: Float): Offset =
        Offset(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t)

    val rightEdgeLen = edgeLen(p1, p2)
    // When the right edge is still pinched into the Play apex, draw a true circular-fillet
    // cubic arc across p1 -> p2 so the tip is plush and round instead of a pointed cusp.
    if (rightEdgeLen <= tipR * 1.4f && morphT < 0.45f) {
        val sR = seamR.coerceIn(0f, minOf(edgeLen(p0, p3), edgeLen(p0, p1)) * 0.46f)
        val p0Entry = towards(p0, p3, sR)
        val p0Exit = towards(p0, p1, sR)
        val apexEntry = towards(p1, p0, tipR.coerceIn(0f, edgeLen(p1, p0) * 0.46f))
        val apexExit = towards(p2, p3, tipR.coerceIn(0f, edgeLen(p2, p3) * 0.46f))
        val c1 = lerpOffset(apexEntry, p1, handleK)
        val c2 = lerpOffset(apexExit, p2, handleK)
        val p3Entry = towards(p3, p2, sR)
        val p3Exit = towards(p3, p0, sR)

        path.moveTo(p0Entry.x, p0Entry.y)
        if (sR > 0.01f) path.quadraticTo(p0.x, p0.y, p0Exit.x, p0Exit.y) else path.lineTo(p0.x, p0.y)
        path.lineTo(apexEntry.x, apexEntry.y)
        path.cubicTo(c1.x, c1.y, c2.x, c2.y, apexExit.x, apexExit.y)
        path.lineTo(p3Entry.x, p3Entry.y)
        if (sR > 0.01f) path.quadraticTo(p3.x, p3.y, p3Exit.x, p3Exit.y) else path.lineTo(p3.x, p3.y)
        path.close()
    } else {
        addRoundedQuad(
            path = path,
            p0 = p0, p1 = p1, p2 = p2, p3 = p3,
            r0 = seamR, r1 = outerR, r2 = outerR, r3 = seamR,
            handleK = handleK
        )
    }
}

private fun addRoundedQuad(
    path: Path,
    p0: Offset, p1: Offset, p2: Offset, p3: Offset,
    r0: Float, r1: Float, r2: Float, r3: Float,
    handleK: Float
) {
    val pts = arrayOf(p0, p1, p2, p3)
    val radii = floatArrayOf(r0, r1, r2, r3)

    fun edgeLen(a: Offset, b: Offset): Float = hypot(b.x - a.x, b.y - a.y)
    fun towards(from: Offset, to: Offset, dist: Float): Offset {
        val len = edgeLen(from, to)
        if (len <= 0.0001f) return from
        val ratio = (dist / len).coerceIn(0f, 0.48f)
        return Offset(from.x + (to.x - from.x) * ratio, from.y + (to.y - from.y) * ratio)
    }
    fun lerpOffset(a: Offset, b: Offset, t: Float): Offset =
        Offset(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t)

    for (i in 0..3) {
        val prev = pts[(i + 3) % 4]
        val curr = pts[i]
        val next = pts[(i + 1) % 4]
        val maxR = minOf(edgeLen(curr, prev), edgeLen(curr, next)) * 0.46f
        val r = radii[i].coerceIn(0f, maxR)
        val entry = towards(curr, prev, r)
        val exit = towards(curr, next, r)
        if (i == 0) path.moveTo(entry.x, entry.y) else path.lineTo(entry.x, entry.y)
        if (r > 0.01f) {
            val c1 = lerpOffset(entry, curr, handleK)
            val c2 = lerpOffset(exit, curr, handleK)
            path.cubicTo(c1.x, c1.y, c2.x, c2.y, exit.x, exit.y)
        } else {
            path.lineTo(curr.x, curr.y)
        }
    }
    path.close()
}
