@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.unshoo.pixelmusic.presentation.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

private val TabSmoothMorphEasing = CubicBezierEasing(0.32f, 0f, 0.18f, 1f)
private val TabColorAnimSpec = tween<Color>(durationMillis = 200, easing = TabSmoothMorphEasing)
private val LibraryTabRowEdgePadding = 12.dp
private val LibraryTabButtonSpacing = 8.dp
private val LibraryTabContentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp)

@Composable
internal fun LibraryTabRow(
    labels: List<String>,
    pagerState: PagerState,
    dragging: Boolean,
    tapTargetIndex: Int?,
    reducedMotion: Boolean,
    onTabSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    trailingContent: @Composable () -> Unit = {},
) {
    if (labels.isEmpty()) return
    val tabCount = labels.size
    val scheme = MaterialTheme.colorScheme
    val haptic = LocalHapticFeedback.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val scrollState = rememberScrollState()
    var viewportWidthPx by remember { mutableFloatStateOf(0f) }
    var rowWidthPx by remember { mutableFloatStateOf(0f) }
    val itemCenters = remember(tabCount) { mutableStateMapOf<Int, Float>() }

    val highlighted = libraryHighlightIndex(
        current = pagerState.currentPage.coerceIn(0, tabCount - 1),
        target = pagerState.targetPage.coerceIn(0, tabCount - 1),
        dragging = dragging,
        tapTarget = tapTargetIndex,
    ).coerceIn(0, tabCount - 1)

    LaunchedEffect(highlighted, reducedMotion, isRtl) {
        snapshotFlow {
            val center = itemCenters[highlighted] ?: return@snapshotFlow null
            if (viewportWidthPx <= 0f || rowWidthPx <= 0f) return@snapshotFlow null
            computeLibraryTabScrollOffset(
                capsuleCenterX = center,
                viewportWidthPx = viewportWidthPx,
                contentWidthPx = rowWidthPx,
                isRtl = isRtl,
            ).coerceIn(0f, (rowWidthPx - viewportWidthPx).coerceAtLeast(0f)).roundToInt()
        }.collect { desired ->
            if (desired == null || desired == scrollState.value) return@collect
            if (reducedMotion) scrollState.scrollTo(desired) else scrollState.animateScrollTo(desired)
        }
    }

    // Material 3 Expressive small (40dp) ToggleButton morphs shape natively on press & selection.
    Row(
        modifier = modifier
            .onPlaced { viewportWidthPx = it.size.width.toFloat() }
            .horizontalScroll(scrollState)
            .onPlaced { rowWidthPx = it.size.width.toFloat() }
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(LibraryTabButtonSpacing),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Spacer(Modifier.width(LibraryTabRowEdgePadding - LibraryTabButtonSpacing))
        labels.forEachIndexed { index, label ->
            val isSelected = index == highlighted
            ToggleButton(
                checked = isSelected,
                onCheckedChange = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onTabSelected(index)
                },
                modifier = Modifier
                    .height(ButtonDefaults.MinHeight)
                    .onPlaced { coords ->
                        itemCenters[index] = coords.positionInParent().x + coords.size.width * 0.5f
                    }
                    .semantics { selected = isSelected },
                shapes = ToggleButtonDefaults.shapes(
                    shape = CircleShape,
                    pressedShape = RoundedCornerShape(10.dp),
                    checkedShape = CircleShape,
                ),
                colors = ToggleButtonDefaults.toggleButtonColors(
                    containerColor = scheme.surface,
                    contentColor = scheme.onSurface,
                    checkedContainerColor = scheme.primary,
                    checkedContentColor = scheme.onPrimary,
                ),
                contentPadding = LibraryTabContentPadding,
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
        trailingContent()
        Spacer(Modifier.width(LibraryTabRowEdgePadding - LibraryTabButtonSpacing))
    }
}

internal fun computeLibraryTabScrollOffset(
    capsuleCenterX: Float,
    viewportWidthPx: Float,
    contentWidthPx: Float,
    isRtl: Boolean,
): Float {
    val halfViewport = viewportWidthPx * 0.5f
    return if (isRtl) {
        contentWidthPx - capsuleCenterX - halfViewport
    } else {
        capsuleCenterX - halfViewport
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
