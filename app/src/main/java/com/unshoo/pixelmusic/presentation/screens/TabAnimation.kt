package com.unshoo.pixelmusic.presentation.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlin.math.abs

private val TabSmoothMorphEasing = CubicBezierEasing(0.32f, 0f, 0.18f, 1f)
private val TabColorAnimSpec = tween<Color>(durationMillis = 200, easing = TabSmoothMorphEasing)
private val TabJumpAnimSpec = tween<Float>(durationMillis = 250, easing = FastOutSlowInEasing)

@Composable
internal fun LibraryTabPill(
    index: Int,
    selectedIndex: Int,
    label: String,
    reducedMotion: Boolean,
    onClick: () -> Unit,
) {
    val selected = index == selectedIndex
    val scheme = MaterialTheme.colorScheme
    val haptic = LocalHapticFeedback.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val density = LocalDensity.current
    val scale = remember { Animatable(1f) }
    val offsetX = remember { Animatable(0f) }
    var hasAnimatedSelectionChange by remember { mutableStateOf(false) }

    val colorSpec = if (!reducedMotion) TabColorAnimSpec else snap<Color>()
    val background by animateColorAsState(
        if (selected) scheme.primary else scheme.surface,
        animationSpec = colorSpec,
        label = "Library tab background",
    )
    val foreground by animateColorAsState(
        if (selected) scheme.onPrimary else scheme.onSurface,
        animationSpec = colorSpec,
        label = "Library tab label",
    )

    // PixelPlayer-style direct jump: selected tab bumps smoothly and only direct neighbors nudge aside.
    // Because selectedIndex jumps straight to tapTarget, intermediate tabs passed during a scroll never animate.
    LaunchedEffect(selectedIndex, reducedMotion) {
        if (!hasAnimatedSelectionChange || reducedMotion) {
            hasAnimatedSelectionChange = true
            scale.snapTo(1f)
            offsetX.snapTo(0f)
            return@LaunchedEffect
        }
        if (selected) {
            launch {
                offsetX.snapTo(0f)
                scale.animateTo(1.05f, animationSpec = TabJumpAnimSpec)
                scale.animateTo(1f, animationSpec = TabJumpAnimSpec)
            }
        } else {
            scale.snapTo(1f)
            val nudgeDp = libraryTabNeighborOffsetDp(index, selectedIndex, isRtl)
            if (nudgeDp != 0f) {
                val nudgePx = with(density) { nudgeDp.dp.toPx() }
                launch {
                    offsetX.animateTo(nudgePx, animationSpec = TabJumpAnimSpec)
                    offsetX.animateTo(0f, animationSpec = TabJumpAnimSpec)
                }
            } else {
                offsetX.snapTo(0f)
            }
        }
    }

    Box(
        modifier = Modifier.padding(4.dp)
            .graphicsLayer {
                scaleX = scale.value
                translationX = offsetX.value
            }
            .clip(CircleShape)
            .background(background)
            .selectable(selected, role = Role.Tab, interactionSource = null, indication = null) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .height(48.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            Modifier.padding(horizontal = 16.dp),
            color = foreground,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

internal fun libraryHighlightIndex(
    current: Int,
    target: Int,
    dragging: Boolean,
    tapTarget: Int? = null,
): Int = when {
    dragging -> current
    tapTarget != null -> tapTarget
    else -> target
}

internal fun libraryTabNeighborOffsetDp(index: Int, selectedIndex: Int, isRtl: Boolean): Float {
    val distance = index - selectedIndex
    if (abs(distance) != 1) return 0f
    val direction = if (distance > 0) 1f else -1f
    val rtlSign = if (isRtl) -1f else 1f
    return 4f * direction * rtlSign
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TabAnimation(
    modifier: Modifier = Modifier,
    index: Int,
    selectedColor: Color = MaterialTheme.colorScheme.primary,
    onSelectedColor: Color = MaterialTheme.colorScheme.onPrimary,
    unselectedColor: Color = MaterialTheme.colorScheme.surface,
    onUnselectedColor: Color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.9f),
    title: String,
    selectedIndex: Int,
    onClick: () -> Unit,
    content: @Composable () -> Unit
) {
    val hapticFeedback = LocalHapticFeedback.current
    val isSelected = index == selectedIndex

    val backgroundColorState = animateColorAsState(
        targetValue = if (isSelected) selectedColor else unselectedColor,
        animationSpec = TabColorAnimSpec,
        label = "Tab Background Color",
    )
    val contentColor by animateColorAsState(
        targetValue = if (isSelected) onSelectedColor else onUnselectedColor,
        animationSpec = TabColorAnimSpec,
        label = "Tab Content Color",
    )
    val onTabClick = remember(hapticFeedback, onClick) {
        {
            hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onClick()
        }
    }

    CompositionLocalProvider(LocalRippleConfiguration provides null) {
        Tab(
            modifier = modifier
                .padding(all = 4.dp)
                .clip(CircleShape)
                .drawBehind { drawRect(backgroundColorState.value) },
            selected = isSelected,
            text = content,
            onClick = onTabClick,
            selectedContentColor = contentColor,
            unselectedContentColor = contentColor,
        )
    }
}
