package com.unshoo.pixelmusic.presentation.components.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.media3.common.Player
import com.unshoo.pixelmusic.R
import androidx.compose.ui.res.stringResource
import com.unshoo.pixelmusic.presentation.components.LocalMaterialTheme
import com.unshoo.pixelmusic.ui.theme.LocalPixelMusicDarkTheme

/**
 * Material 3 Expressive transport controls:
 *  [  play / pause (wide)  ] [ prev ] [ next ]
 *  ( shuffle | repeat | lyrics )          ( + )
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ExpressivePlayerControls(
    isPlayingProvider: () -> Boolean,
    isBufferingProvider: () -> Boolean,
    onPlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    isShuffleEnabled: Boolean,
    repeatMode: Int,
    onShuffleToggle: () -> Unit,
    onRepeatToggle: () -> Unit,
    onLyricsClick: () -> Unit,
    onAddToPlaylistClick: () -> Unit,
    playPauseContainer: Color,
    playPauseContent: Color,
    skipContainer: Color,
    skipContent: Color,
    isBlurActive: Boolean = false,
    playPausePosition: com.unshoo.pixelmusic.presentation.components.ExpressivePlayPausePosition =
        com.unshoo.pixelmusic.presentation.components.ExpressivePlayPausePosition.LEFT,
    morphTracker: ArtworkMorphTracker? = null,
    expansionFractionProvider: (() -> Float)? = null,
    rootCoordsHolder: LayoutCoordsHolder? = null,
    modifier: Modifier = Modifier
) {
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val miniBtnSizePx = remember(density) { with(density) { MiniPlayerMorphMetrics.ButtonSize.toPx() } }
    val miniBtnTopPx = remember(density) { with(density) { MiniPlayerMorphMetrics.ButtonTop.toPx() } }
    val miniEndPadPx = remember(density) { with(density) { MiniPlayerMorphMetrics.EndPadding.toPx() } }
    val miniGapPx = remember(density) { with(density) { MiniPlayerMorphMetrics.ButtonGap.toPx() } }
    val miniIconSizePx = remember(density) { with(density) { MiniPlayerMorphMetrics.IconSize.toPx() } }
    val miniColors = LocalMiniPlayerMorphColors.current
    val playBounds = remember { MorphElementBounds() }
    val prevBounds = remember { MorphElementBounds() }
    val nextBounds = remember { MorphElementBounds() }
    val rowBounds = remember { MorphElementBounds() }
    val rowGapPx = remember(density) { with(density) { 12.dp.toPx() } }

    // Tap-pulse dynamic weight expansion/compression matching Classic's AnimatedPlaybackControls.
    var activeSlot by remember { mutableStateOf<MiniTransportSlot?>(null) }
    var pulseToken by remember { mutableIntStateOf(0) }
    val playWeightAnim = remember { Animatable(1.75f) }
    val prevWeightAnim = remember { Animatable(1f) }
    val nextWeightAnim = remember { Animatable(1f) }

    val buttonOrder = when (playPausePosition) {
        com.unshoo.pixelmusic.presentation.components.ExpressivePlayPausePosition.LEFT ->
            listOf(MiniTransportSlot.PLAY_PAUSE, MiniTransportSlot.PREVIOUS, MiniTransportSlot.NEXT)
        com.unshoo.pixelmusic.presentation.components.ExpressivePlayPausePosition.CENTER ->
            listOf(MiniTransportSlot.PREVIOUS, MiniTransportSlot.PLAY_PAUSE, MiniTransportSlot.NEXT)
        com.unshoo.pixelmusic.presentation.components.ExpressivePlayPausePosition.RIGHT ->
            listOf(MiniTransportSlot.PREVIOUS, MiniTransportSlot.NEXT, MiniTransportSlot.PLAY_PAUSE)
    }

    LaunchedEffect(pulseToken) {
        if (pulseToken == 0) return@LaunchedEffect
        val clicked = activeSlot
        val expandSpec = tween<Float>(durationMillis = 120, easing = FastOutSlowInEasing)
        val settleSpec = tween<Float>(durationMillis = 220, easing = FastOutSlowInEasing)
        if (clicked != null) {
            coroutineScope {
                launch { playWeightAnim.animateTo(if (clicked == MiniTransportSlot.PLAY_PAUSE) 1.98f else 1.56f, expandSpec) }
                launch { prevWeightAnim.animateTo(if (clicked == MiniTransportSlot.PREVIOUS) 1.18f else 0.88f, expandSpec) }
                launch { nextWeightAnim.animateTo(if (clicked == MiniTransportSlot.NEXT) 1.18f else 0.88f, expandSpec) }
            }
        }
        coroutineScope {
            launch { playWeightAnim.animateTo(1.75f, settleSpec) }
            launch { prevWeightAnim.animateTo(1f, settleSpec) }
            launch { nextWeightAnim.animateTo(1f, settleSpec) }
        }
        activeSlot = null
    }

    fun slotWeight(slot: MiniTransportSlot): Float = when (slot) {
        MiniTransportSlot.PLAY_PAUSE -> playWeightAnim.value
        MiniTransportSlot.PREVIOUS -> prevWeightAnim.value
        MiniTransportSlot.NEXT -> nextWeightAnim.value
    }

    fun exactSlotWidth(weight: Float, fallbackW: Float): Float {
        if (!rowBounds.hasBounds || rowBounds.size.width <= 0) return fallbackW
        val totalW = (playWeightAnim.value + prevWeightAnim.value + nextWeightAnim.value).coerceAtLeast(0.001f)
        val usableW = (rowBounds.size.width.toFloat() - 2f * rowGapPx).coerceAtLeast(1f)
        return usableW * (weight / totalW)
    }

    fun exactSlotLeft(slotIndex: Int, fallbackX: Float): Float {
        if (!rowBounds.hasBounds || rowBounds.size.width <= 0) return fallbackX
        val w0 = exactSlotWidth(slotWeight(buttonOrder[0]), 0f)
        val w1 = exactSlotWidth(slotWeight(buttonOrder[1]), 0f)
        return when (slotIndex) {
            0 -> rowBounds.offset.x
            1 -> rowBounds.offset.x + w0 + rowGapPx
            else -> rowBounds.offset.x + w0 + rowGapPx + w1 + rowGapPx
        }
    }

    val isPlaying = isPlayingProvider()
    val isBuffering = isBufferingProvider()
    val isDark = LocalPixelMusicDarkTheme.current
    val currentTheme = LocalMaterialTheme.current

    // Toolbar colours: in dark theme, dark frosted tint of the player background with light segments;
    // in light theme, solid white (blur off) or subtly frosted white (blur on) with grey segments.
    val toolbarContainer = if (isDark) {
        if (isBlurActive) Color.Black.copy(alpha = 0.30f) else currentTheme.surfaceContainer.copy(alpha = 0.90f)
    } else {
        // Light theme: solid white with blur off; with blur on only lightly influenced by
        // the frosted backdrop so the row still reads as clean white.
        if (isBlurActive) Color.White.copy(alpha = 0.80f) else Color.White
    }
    val segmentInactive = if (isDark) {
        Color.White.copy(alpha = 0.07f)
    } else {
        // Neutral grey segments (not album-tinted) on the white bar.
        Color(0xFF1F1F1F).copy(alpha = 0.07f)
    }
    val segmentActive = skipContainer
    val segmentActiveContent = skipContent
    val segmentInactiveContent = if (isDark) {
        Color.White.copy(alpha = 0.72f)
    } else {
        Color(0xFF1F1F1F).copy(alpha = 0.78f)
    }

    androidx.compose.foundation.layout.BoxWithConstraints(modifier = modifier) {
    // Auto-size to the display width: bigger buttons on wide phones, compact on small ones.
    val transportHeight = (maxWidth * 0.30f).coerceIn(68.dp, 118.dp)
    // Reference proportions: round button ≈ 18% of the width, bar fills the rest.
    val toolbarHeight = (maxWidth * 0.18f).coerceIn(52.dp, 68.dp)
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(20.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(transportHeight)
                .captureUntransformedBounds(rootCoordsHolder, rowBounds),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
        buttonOrder.forEachIndexed { visualSlot, slot ->
            androidx.compose.runtime.key(slot) {
                when (slot) {
                    MiniTransportSlot.PLAY_PAUSE -> {
                        val playCorner by animateDpAsState(
                            targetValue = if (isPlaying) 26.dp else transportHeight / 2,
                            animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow),
                            label = "playPauseCorner"
                        )
                        val playInteraction = remember { MutableInteractionSource() }
                        val playPressed by playInteraction.collectIsPressedAsState()
                        val playPressScale by animateFloatAsState(
                            targetValue = if (playPressed) 0.92f else 1f,
                            animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
                            label = "playTileScale"
                        )
                        Box(
                            modifier = Modifier
                                .weight(playWeightAnim.value.coerceAtLeast(0.2f))
                                .fillMaxHeight()
                                // Keep the primary Play/Pause pill gliding above Prev as it sweeps into place.
                                .zIndex(1f)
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
                                    targetColor = playPauseContainer,
                                    pressScaleProvider = { playPressScale },
                                    exactWidthProvider = { exactSlotWidth(playWeightAnim.value, it) },
                                    exactLeftProvider = { exactSlotLeft(visualSlot, it) }
                                )
                                .clickable(
                                    interactionSource = playInteraction,
                                    indication = remember(playPauseContent) { ripple(bounded = true, color = playPauseContent) }
                                ) {
                                    activeSlot = MiniTransportSlot.PLAY_PAUSE
                                    pulseToken += 1
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onPlayPause()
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
                                    fullIconSize = 46.dp,
                                    exactWidthProvider = { exactSlotWidth(playWeightAnim.value, it) },
                                    slot = MiniTransportSlot.PLAY_PAUSE
                                )
                            ) {
                                if (isBuffering) {
                                    androidx.compose.material3.LoadingIndicator(
                                        modifier = Modifier.size(52.dp),
                                        color = playPauseContent
                                    )
                                } else {
                                    MorphCrossfadeIcon(
                                        morphTracker = morphTracker,
                                        expansionFractionProvider = expansionFractionProvider,
                                        sourceTint = miniColors?.playContent,
                                        targetTint = playPauseContent,
                                        sourceContainerColor = miniColors?.playContainer,
                                        targetContainerColor = playPauseContainer
                                    ) { tint, iconMod ->
                                        MorphingPlayPauseIcon(
                                            isPlaying = isPlaying,
                                            tint = tint,
                                            size = 46.dp,
                                            modifier = iconMod
                                        )
                                    }
                                }
                            }
                        }
                    }

                    MiniTransportSlot.PREVIOUS -> {
                        val prevInteraction = remember { MutableInteractionSource() }
                        val prevPressed by prevInteraction.collectIsPressedAsState()
                        val prevPressScale by animateFloatAsState(
                            targetValue = if (prevPressed) 0.92f else 1f,
                            animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
                            label = "prevTileScale"
                        )
                        Box(
                            modifier = Modifier
                                .weight(prevWeightAnim.value.coerceAtLeast(0.2f))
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
                                    fullCornerDpProvider = { transportHeight / 2 },
                                    sourceColor = miniColors?.skipContainer,
                                    targetColor = skipContainer,
                                    pressScaleProvider = { prevPressScale },
                                    exactWidthProvider = { exactSlotWidth(prevWeightAnim.value, it) },
                                    exactLeftProvider = { exactSlotLeft(visualSlot, it) }
                                )
                                .clickable(
                                    interactionSource = prevInteraction,
                                    indication = remember(skipContent) { ripple(bounded = true, color = skipContent) }
                                ) {
                                    activeSlot = MiniTransportSlot.PREVIOUS
                                    pulseToken += 1
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onPrevious()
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
                                    fullIconSize = 38.dp,
                                    exactWidthProvider = { exactSlotWidth(prevWeightAnim.value, it) },
                                    slot = MiniTransportSlot.PREVIOUS
                                )
                            ) {
                                MorphCrossfadeIcon(
                                    morphTracker = morphTracker,
                                    expansionFractionProvider = expansionFractionProvider,
                                    sourceTint = miniColors?.skipContent,
                                    targetTint = skipContent,
                                    sourceContainerColor = miniColors?.skipContainer,
                                    targetContainerColor = skipContainer
                                ) { tint, iconMod ->
                                    Icon(
                                        painter = painterResource(R.drawable.rounded_skip_previous_filled_24),
                                        contentDescription = stringResource(R.string.ui_label_previous),
                                        tint = tint,
                                        modifier = iconMod.size(38.dp)
                                    )
                                }
                            }
                        }
                    }

                    MiniTransportSlot.NEXT -> {
                        val nextInteraction = remember { MutableInteractionSource() }
                        val nextPressed by nextInteraction.collectIsPressedAsState()
                        val nextPressScale by animateFloatAsState(
                            targetValue = if (nextPressed) 0.92f else 1f,
                            animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
                            label = "nextTileScale"
                        )
                        Box(
                            modifier = Modifier
                                .weight(nextWeightAnim.value.coerceAtLeast(0.2f))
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
                                    fullCornerDpProvider = { transportHeight / 2 },
                                    sourceColor = miniColors?.skipContainer,
                                    targetColor = skipContainer,
                                    pressScaleProvider = { nextPressScale },
                                    exactWidthProvider = { exactSlotWidth(nextWeightAnim.value, it) },
                                    exactLeftProvider = { exactSlotLeft(visualSlot, it) }
                                )
                                .clickable(
                                    interactionSource = nextInteraction,
                                    indication = remember(skipContent) { ripple(bounded = true, color = skipContent) }
                                ) {
                                    activeSlot = MiniTransportSlot.NEXT
                                    pulseToken += 1
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onNext()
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
                                    fullIconSize = 38.dp,
                                    exactWidthProvider = { exactSlotWidth(nextWeightAnim.value, it) },
                                    slot = MiniTransportSlot.NEXT
                                )
                            ) {
                                MorphCrossfadeIcon(
                                    morphTracker = morphTracker,
                                    expansionFractionProvider = expansionFractionProvider,
                                    sourceTint = miniColors?.skipContent,
                                    targetTint = skipContent,
                                    sourceContainerColor = miniColors?.skipContainer,
                                    targetContainerColor = skipContainer
                                ) { tint, iconMod ->
                                    Icon(
                                        painter = painterResource(R.drawable.rounded_skip_next_filled_24),
                                        contentDescription = stringResource(R.string.ui_label_next),
                                        tint = tint,
                                        modifier = iconMod.size(38.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(toolbarHeight)
                .graphicsLayer {
                    alpha = if (morphTracker != null && expansionFractionProvider != null) {
                        morphTracker.evaluate(expansionFractionProvider()).nonArtAlpha
                    } else {
                        1f
                    }
                },
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(toolbarContainer)
                    .padding(6.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                ToolbarSegment(
                    position = SegmentPosition.First,
                    iconRes = R.drawable.rounded_shuffle_24,
                    contentDescription = stringResource(R.string.ui_label_shuffle),
                    active = isShuffleEnabled,
                    activeColor = segmentActive,
                    activeContent = segmentActiveContent,
                    inactiveColor = segmentInactive,
                    inactiveContent = segmentInactiveContent,
                    onClick = onShuffleToggle
                )
                ToolbarSegment(
                    position = SegmentPosition.Middle,
                    iconRes = if (repeatMode == Player.REPEAT_MODE_ONE) R.drawable.rounded_repeat_one_24 else R.drawable.rounded_repeat_24,
                    contentDescription = stringResource(R.string.ui_label_repeat),
                    active = repeatMode != Player.REPEAT_MODE_OFF,
                    activeColor = segmentActive,
                    activeContent = segmentActiveContent,
                    inactiveColor = segmentInactive,
                    inactiveContent = segmentInactiveContent,
                    onClick = onRepeatToggle
                )
                ToolbarSegment(
                    position = SegmentPosition.Last,
                    iconRes = R.drawable.rounded_lyrics_24,
                    contentDescription = stringResource(R.string.ui_label_lyrics),
                    active = false,
                    activeColor = segmentActive,
                    activeContent = segmentActiveContent,
                    inactiveColor = segmentInactive,
                    inactiveContent = segmentInactiveContent,
                    onClick = onLyricsClick
                )
            }
            ExpressiveTile(
                modifier = Modifier
                    .fillMaxHeight()
                    .aspectRatio(1f),
                shape = CircleShape,
                color = toolbarContainer,
                rippleColor = segmentInactiveContent,
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onAddToPlaylistClick()
                }
            ) {
                Icon(
                    painter = painterResource(R.drawable.rounded_more_vert_24),
                    contentDescription = stringResource(R.string.ui_label_more_options),
                    tint = segmentInactiveContent,
                    modifier = Modifier.size(25.dp)
                )
            }
        }
    }
    }
}

@Composable
private fun ExpressiveTile(
    modifier: Modifier,
    shape: androidx.compose.ui.graphics.Shape,
    color: Color,
    rippleColor: Color = Color.Unspecified,
    onClick: () -> Unit,
    content: @Composable () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.92f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "tileScale"
    )
    Box(
        modifier = modifier
            .fillMaxHeight()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(color)
            .clickable(
                interactionSource = interaction,
                indication = remember(rippleColor) { ripple(bounded = true, color = rippleColor) },
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

@Composable
private fun RowScope.ToolbarSegment(
    position: SegmentPosition,
    iconRes: Int,
    contentDescription: String,
    active: Boolean,
    activeColor: Color,
    activeContent: Color,
    inactiveColor: Color,
    inactiveContent: Color,
    onClick: () -> Unit
) {
    val haptics = LocalHapticFeedback.current
    val bg by animateColorAsState(if (active) activeColor else inactiveColor, label = "segmentBg")
    val fg by animateColorAsState(if (active) activeContent else inactiveContent, label = "segmentFg")
    // Connected-button-group corners: outer edges follow the pill, inner edges stay tight;
    // the active segment morphs into a full pill.
    val bouncy = spring<Dp>(dampingRatio = Spring.DampingRatioMediumBouncy)
    val outer = 40.dp
    val inner = 10.dp
    val startCorner by animateDpAsState(
        if (active || position == SegmentPosition.First) outer else inner, bouncy, label = "segStart"
    )
    val endCorner by animateDpAsState(
        if (active || position == SegmentPosition.Last) outer else inner, bouncy, label = "segEnd"
    )
    ExpressiveTile(
        modifier = Modifier.weight(1f),
        shape = RoundedCornerShape(
            topStart = startCorner, bottomStart = startCorner,
            topEnd = endCorner, bottomEnd = endCorner
        ),
        color = bg,
        rippleColor = fg,
        onClick = {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onClick()
        }
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = contentDescription,
            tint = fg,
            modifier = Modifier.size(25.dp)
        )
    }
}

private enum class SegmentPosition { First, Middle, Last }
