package com.unshoo.pixelmusic.presentation.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Tab
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.dp

private val TabSmoothMorphEasing = CubicBezierEasing(0.32f, 0f, 0.18f, 1f)
private val TabColorAnimSpec = tween<Color>(durationMillis = 260, easing = TabSmoothMorphEasing)

/**
 * Morph library tabs without changing the measured bounds of their neighbors.
 */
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
    transformOrigin: TransformOrigin = TransformOrigin.Center,
    pageDistance: (() -> Float)? = null,
    content: @Composable () -> Unit
) {
    val hapticFeedback = LocalHapticFeedback.current
    val isSelected = index == selectedIndex

    val colorSpec = if (pageDistance == null) TabColorAnimSpec else tween<Color>(200)
    val direction = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f
    val motion = if (pageDistance == null) Modifier else Modifier.graphicsLayer {
        // Track the finger in the layer only. Reversing a swipe reverses the same curve.
        val distance = pageDistance()
        val pulse = libraryTabPulse(distance)
        scaleX = 1f + 0.05f * pulse
        translationX = direction * distance * pulse * 4.dp.toPx()
        this.transformOrigin = transformOrigin
    }
    val backgroundColorState = animateColorAsState(
        targetValue = if (isSelected) selectedColor else unselectedColor,
        animationSpec = colorSpec,
        label = "Tab Background Color",
    )
    val contentColor by animateColorAsState(
        targetValue = if (isSelected) onSelectedColor else onUnselectedColor,
        animationSpec = colorSpec,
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
                .then(motion)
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

// Smooth at rest and at the exact point where currentPage changes during a swipe.
internal fun libraryTabPulse(distance: Float): Float {
    val t = kotlin.math.abs(distance).coerceIn(0f, 1f)
    val wave = 4f * t * (1f - t)
    return wave * wave
}
