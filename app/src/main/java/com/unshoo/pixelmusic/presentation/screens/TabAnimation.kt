package com.unshoo.pixelmusic.presentation.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

private val TabSmoothMorphEasing = CubicBezierEasing(0.32f, 0f, 0.18f, 1f)
private val TabColorAnimSpec = tween<Color>(durationMillis = 200, easing = TabSmoothMorphEasing)
private const val LIBRARY_TAB_STRETCH_PEAK = 1.045f
private val TabStretchOutSpec = tween<Float>(durationMillis = 120, easing = TabSmoothMorphEasing)
private val TabStretchSettleSpec = spring<Float>(
    dampingRatio = Spring.DampingRatioNoBouncy,
    stiffness = 500f,
)

@Composable
internal fun LibraryTabPill(
    selected: Boolean,
    label: String,
    reducedMotion: Boolean,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val stretch = remember { Animatable(1f) }
    var previousSelected by remember { mutableStateOf(selected) }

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

    // Subtle non-bouncy 4.5% horizontal pill stretch when selection lands, keeping label text unscaled.
    LaunchedEffect(selected, reducedMotion) {
        val becameSelected = selected && !previousSelected
        previousSelected = selected
        if (reducedMotion) {
            stretch.snapTo(1f)
            return@LaunchedEffect
        }
        if (!selected) {
            if (stretch.value != 1f) stretch.animateTo(1f, TabStretchSettleSpec)
            return@LaunchedEffect
        }
        if (!becameSelected) return@LaunchedEffect
        stretch.animateTo(LIBRARY_TAB_STRETCH_PEAK, TabStretchOutSpec)
        stretch.animateTo(1f, TabStretchSettleSpec)
    }

    Box(
        modifier = Modifier
            .padding(4.dp)
            .height(48.dp)
            .selectable(
                selected = selected,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Tab,
            ) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .graphicsLayer { scaleX = stretch.value }
                .clip(CircleShape)
                .background(background),
        )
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
