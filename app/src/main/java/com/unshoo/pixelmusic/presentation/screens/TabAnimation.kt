package com.unshoo.pixelmusic.presentation.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp

private val TabSmoothMorphEasing = CubicBezierEasing(0.32f, 0f, 0.18f, 1f)
private val TabColorAnimSpec = tween<Color>(durationMillis = 260, easing = TabSmoothMorphEasing)

// Clip the fill and its contrasting label together. Pager offsets only invalidate drawing.
@Composable
internal fun LibraryTabPill(
    selected: Boolean,
    label: String,
    pageDistance: (() -> Float)?,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val haptic = LocalHapticFeedback.current
    val style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
    Box(
        modifier = Modifier.padding(4.dp)
            .graphicsLayer {
                val pulse = pageDistance?.let { libraryTabPulse(it()) } ?: 0f
                translationY = pulse * 2.dp.toPx()
                scaleY = 1f - pulse * 0.04f
            }
            .clip(CircleShape)
            .background(scheme.surface)
            .selectable(selected, role = Role.Tab, interactionSource = null, indication = null) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .height(48.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, Modifier.padding(horizontal = 16.dp), color = scheme.onSurface, style = style)
        Box(
            Modifier.matchParentSize().clearAndSetSemantics {}.drawWithContent {
                val fill = pageDistance?.let { libraryTabFill(it()) } ?: if (selected) 1f else 0f
                if (fill > 0f) clipRect(bottom = size.height * fill) {
                    drawRect(scheme.primary)
                    this@drawWithContent.drawContent()
                }
            },
            contentAlignment = Alignment.Center,
        ) {
            Text(label, color = scheme.onPrimary, style = style)
        }
    }
}

internal fun libraryTabFill(distance: Float): Float {
    val t = (1f - 2f * kotlin.math.abs(distance)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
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

// Smooth at rest and at the exact point where currentPage changes during a swipe.
internal fun libraryTabPulse(distance: Float): Float {
    val t = kotlin.math.abs(distance).coerceIn(0f, 1f)
    val wave = 4f * t * (1f - t)
    return wave * wave
}
