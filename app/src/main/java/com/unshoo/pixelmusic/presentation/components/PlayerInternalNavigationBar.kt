package com.unshoo.pixelmusic.presentation.components

import android.content.res.Configuration
import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.Constraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import com.unshoo.pixelmusic.BottomNavItem
import com.unshoo.pixelmusic.R
import com.unshoo.pixelmusic.data.preferences.NavBarStyle
import com.unshoo.pixelmusic.presentation.components.scoped.CustomNavigationBarItem
import com.unshoo.pixelmusic.presentation.navigation.Screen
import com.unshoo.pixelmusic.presentation.navigation.navigateToTopLevelSafely
import com.unshoo.pixelmusic.ui.theme.PixelMusicTheme
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** Rounded-square search button (reference design). */
private val SearchButtonShape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp)

internal val NavBarContentHeight = 90.dp
internal val NavBarCompactContentHeight = 64.dp
internal val NavBarContentHeightFullWidth = NavBarContentHeight
private val FloatingPillContentHeight = 76.dp
private val FloatingPillCompactContentHeight = 62.dp
private val MainScreenBottomGradientExtraHeight = MiniPlayerHeight + MiniPlayerBottomSpacer + 8.dp
internal val MaxNavigationBarBottomInset = 96.dp

internal fun sanitizeNavigationBarBottomInset(systemNavBarInset: Dp): Dp {
    if (!systemNavBarInset.value.isFinite()) return 0.dp
    return systemNavBarInset.coerceIn(0.dp, MaxNavigationBarBottomInset)
}

internal fun calculatePlayerSheetCollapsedTargetY(
    containerHeightPx: Float,
    collapsedContentHeightPx: Float,
    bottomMarginPx: Float,
    bottomSpacerPx: Float
): Float {
    val safeContainerHeightPx = containerHeightPx.takeIf { it.isFinite() }?.coerceAtLeast(0f) ?: 0f
    val safeCollapsedContentHeightPx = collapsedContentHeightPx.takeIf { it.isFinite() }?.coerceAtLeast(0f) ?: 0f
    val safeBottomMarginPx = bottomMarginPx.takeIf { it.isFinite() }?.coerceAtLeast(0f) ?: 0f
    val safeBottomSpacerPx = bottomSpacerPx.takeIf { it.isFinite() }?.coerceAtLeast(0f) ?: 0f
    val maxTargetY = (safeContainerHeightPx - safeCollapsedContentHeightPx).coerceAtLeast(0f)

    return (safeContainerHeightPx - safeCollapsedContentHeightPx - safeBottomMarginPx - safeBottomSpacerPx)
        .coerceIn(0f, maxTargetY)
}

internal fun resolveNavBarContentHeight(compactMode: Boolean, heightOffset: Dp = 0.dp): Dp =
    (if (compactMode) NavBarCompactContentHeight else NavBarContentHeight) + heightOffset

internal fun resolveNavBarContentHeight(navBarStyle: String, compactMode: Boolean, heightOffset: Dp = 0.dp): Dp =
    when (navBarStyle) {
        NavBarStyle.FLOATING_PILL ->
            (if (compactMode) FloatingPillCompactContentHeight else FloatingPillContentHeight) + heightOffset
        else -> resolveNavBarContentHeight(compactMode, heightOffset)
    }

internal fun resolveMainScreenBottomGradientHeight(compactMode: Boolean, heightOffset: Dp = 0.dp): Dp =
    resolveNavBarContentHeight(compactMode, heightOffset) + MainScreenBottomGradientExtraHeight

internal fun resolveNavBarSurfaceHeight(
    navBarStyle: String,
    systemNavBarInset: Dp,
    compactMode: Boolean,
    heightOffset: Dp = 0.dp
): Dp {
    val contentHeight = resolveNavBarContentHeight(navBarStyle, compactMode, heightOffset)
    return if (navBarStyle == NavBarStyle.FULL_WIDTH) {
        contentHeight + systemNavBarInset
    } else {
        contentHeight
    }
}

internal fun resolveFloatingNavBarBottomPadding(systemNavBarInset: Dp): Dp =
    if (systemNavBarInset > 0.dp) (systemNavBarInset - 2.dp).coerceAtLeast(0.dp) else 2.dp

internal fun resolveNavBarOccupiedHeight(
    systemNavBarInset: Dp,
    compactMode: Boolean
): Dp = resolveNavBarOccupiedHeight(NavBarStyle.DEFAULT, systemNavBarInset, compactMode, 0.dp)

internal fun resolveNavBarOccupiedHeight(
    navBarStyle: String,
    systemNavBarInset: Dp,
    compactMode: Boolean,
    heightOffset: Dp = 0.dp
): Dp {
    val contentHeight = resolveNavBarContentHeight(navBarStyle, compactMode, heightOffset)
    return if (navBarStyle == NavBarStyle.FULL_WIDTH) {
        contentHeight + systemNavBarInset
    } else {
        contentHeight + resolveFloatingNavBarBottomPadding(systemNavBarInset)
    }
}

private class PillLayoutMetrics {
    var fullWidthPx: Int = 0
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ExpressiveFloatingPillNavigationBar(
    navController: NavHostController,
    navItems: ImmutableList<BottomNavItem>,
    currentRoute: String?,
    modifier: Modifier = Modifier,
    compactMode: Boolean = false,
    frostedBlur: Boolean = false,
    collapseProgressProvider: () -> Float = { 0f },
    expansionFractionProvider: () -> Float = { 0f },
    onCollapsedPillTap: () -> Unit = {},
    inlineMiniPlayer: (@Composable () -> Unit)? = null,
    onSearchIconDoubleTap: () -> Unit = {}
) {
    // Smooth 120 fps morph driven purely inside layout & draw phases — zero recomposition per frame.
    val latestCollapseProvider by rememberUpdatedState(collapseProgressProvider)
    val latestExpansionProvider by rememberUpdatedState(expansionFractionProvider)
    val latestOnCollapsedPillTap by rememberUpdatedState(onCollapsedPillTap)
    val barSize by animateDpAsState(
        targetValue = if (compactMode) 50.dp else 64.dp,
        animationSpec = tween(durationMillis = 220),
        label = "pill_bar_size"
    )
    val pillIconSize by animateDpAsState(
        targetValue = if (compactMode) 22.dp else 24.dp,
        animationSpec = tween(durationMillis = 220),
        label = "pill_icon_size"
    )
    val selectionContainerWidth by animateDpAsState(
        targetValue = if (compactMode) 54.dp else 64.dp,
        animationSpec = tween(durationMillis = 220),
        label = "pill_selection_w"
    )
    val selectionContainerHeight by animateDpAsState(
        targetValue = if (compactMode) 32.dp else 36.dp,
        animationSpec = tween(durationMillis = 220),
        label = "pill_selection_h"
    )
    val searchIconSize by animateDpAsState(
        targetValue = if (compactMode) 22.dp else 26.dp,
        animationSpec = tween(durationMillis = 220),
        label = "pill_search_icon_size"
    )
    val searchShapeRadius by animateDpAsState(
        targetValue = if (compactMode) 16.dp else 20.dp,
        animationSpec = tween(durationMillis = 220),
        label = "pill_search_radius"
    )
    val selectionContainerShape = CircleShape
    val latestCurrentRoute by rememberUpdatedState(currentRoute)
    val latestNavigationEnabled by rememberUpdatedState(currentRoute != null)
    val backdropSource = LocalBackdropSource.current
    val glassTint = frostedGlassTint()
    var lastSearchTapTimestamp by remember { mutableStateOf(0L) }

    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val pillMetrics = remember { PillLayoutMetrics() }
    val gapPx = remember(density) { with(density) { 10.dp.roundToPx() } }
    val innerPadPx = remember(density) { with(density) { 6.dp.toPx() } }
    val dropPx = remember(density) { with(density) { 26.dp.toPx() } }

    val searchItem = remember(navItems) { navItems.find { it.screen.route == Screen.Search.route } }
    val mainItems = remember(navItems) { navItems.filter { it.screen.route != Screen.Search.route } }

    val selectedIndex = mainItems.indexOfFirst { it.screen.route == latestCurrentRoute }
    val activeMainIndex = if (selectedIndex >= 0) selectedIndex else 0

    val colorAnimSpec = remember { tween<Color>(durationMillis = 180) }

    val baseContainerColor = MaterialTheme.colorScheme.primaryContainer
    val surfaceColor = MaterialTheme.colorScheme.surface
    val solidTintedColor = remember(baseContainerColor, surfaceColor) {
        Color(
            red = (baseContainerColor.red * 0.45f) + (surfaceColor.red * 0.55f),
            green = (baseContainerColor.green * 0.45f) + (surfaceColor.green * 0.55f),
            blue = (baseContainerColor.blue * 0.45f) + (surfaceColor.blue * 0.55f),
            alpha = 1f
        )
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 0.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Custom Layout avoids BoxWithConstraints subcomposition and measures the active icon
        // cleanly at its exact interpolated width so it is dead-center when collapsed (p = 1f).
        Layout(
            modifier = Modifier
                .weight(1f)
                .height(barSize),
            content = {
                // Child 0: single continuous morphing pill container.
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .then(
                            if (frostedBlur) {
                                Modifier.frostedBackdrop(source = backdropSource, tint = glassTint)
                            } else {
                                Modifier.background(solidTintedColor)
                            }
                        )
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) {
                            if (latestCollapseProvider() > 0.55f) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                latestOnCollapsedPillTap()
                            }
                        },
                ) {
                    Layout(
                        modifier = Modifier.fillMaxSize(),
                        content = {
                            mainItems.forEachIndexed { index, item ->
                                val isSelected = selectedIndex == index
                                val isActiveForCircle = index == activeMainIndex
                                val itemInteractionSource = remember { MutableInteractionSource() }
                                val containerColor = MaterialTheme.colorScheme.secondaryContainer
                                val animContentColor by animateColorAsState(
                                    targetValue = if (isSelected) {
                                        MaterialTheme.colorScheme.onSecondaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    animationSpec = colorAnimSpec,
                                    label = "pill_content_$index"
                                )
                                val iconBounceScale = com.unshoo.pixelmusic.presentation.components.scoped.rememberNavIconBounceScale(isSelected)
                                val collapsedTint = MaterialTheme.colorScheme.onSurface
                                val activeHasAltSelected = isActiveForCircle && !isSelected &&
                                    item.selectedIconResId != null && item.selectedIconResId != 0
                                val primaryIconRes = if (isSelected && item.selectedIconResId != null && item.selectedIconResId != 0) {
                                    item.selectedIconResId
                                } else {
                                    item.iconResId
                                }

                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(CircleShape)
                                        .clickable(
                                            interactionSource = itemInteractionSource,
                                            indication = null,
                                            enabled = latestNavigationEnabled,
                                        ) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            if (latestCollapseProvider() > 0.55f) {
                                                latestOnCollapsedPillTap()
                                            } else if (latestCurrentRoute != item.screen.route) {
                                                navController.navigateToTopLevelSafely(item.screen.route)
                                            }
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Box(
                                        Modifier.graphicsLayer {
                                            alpha = (1f - latestCollapseProvider() * 2.0f).coerceIn(0f, 1f)
                                        }
                                    ) {
                                        com.unshoo.pixelmusic.presentation.components.scoped.NavSelectionCapsule(
                                            selected = isSelected,
                                            color = containerColor,
                                            shape = selectionContainerShape,
                                            modifier = Modifier
                                                .width(selectionContainerWidth)
                                                .height(selectionContainerHeight)
                                        )
                                    }

                                    Icon(
                                        painter = painterResource(id = primaryIconRes),
                                        contentDescription = item.label,
                                        tint = animContentColor,
                                        modifier = Modifier
                                            .size(pillIconSize)
                                            .graphicsLayer {
                                                val p = latestCollapseProvider().coerceIn(0f, 1f)
                                                alpha = if (activeHasAltSelected) (1f - p * 2f).coerceIn(0f, 1f) else 1f
                                                scaleX = iconBounceScale
                                                scaleY = iconBounceScale
                                            }
                                    )
                                    if (activeHasAltSelected) {
                                        Icon(
                                            painter = painterResource(id = item.selectedIconResId),
                                            contentDescription = null,
                                            tint = collapsedTint,
                                            modifier = Modifier
                                                .size(pillIconSize)
                                                .graphicsLayer {
                                                    val p = latestCollapseProvider().coerceIn(0f, 1f)
                                                    alpha = ((p - 0.35f) / 0.35f).coerceIn(0f, 1f)
                                                }
                                        )
                                    }
                                }
                            }
                        }
                    ) { itemMeasurables, pillConstraints ->
                        val p = latestCollapseProvider().coerceIn(0f, 1f)
                        val pillW = pillConstraints.maxWidth
                        val pillH = pillConstraints.maxHeight
                        val fullW = pillMetrics.fullWidthPx.coerceAtLeast(pillW).toFloat()
                        val itemCount = itemMeasurables.size.coerceAtLeast(1)
                        val expandedSlotW = ((fullW - 2f * innerPadPx) / itemCount).coerceAtLeast(1f)
                        val collapsedCenter = pillW * 0.5f

                        val placed = itemMeasurables.mapIndexed { index, measurable ->
                            val isActiveForCircle = index == activeMainIndex
                            // Shrink the active slot strictly with pillW so it is exact pillH x pillH
                            // at p = 1f — guarantees the Home icon sits dead-center with zero clipping.
                            val slotW = if (isActiveForCircle) {
                                (expandedSlotW + (pillH - expandedSlotW) * p).roundToInt().coerceIn(1, pillW.coerceAtLeast(1))
                            } else {
                                expandedSlotW.roundToInt().coerceAtLeast(1)
                            }
                            val placeable = measurable.measure(Constraints.fixed(slotW, pillH))
                            val expandedCenter = innerPadPx + expandedSlotW * (index + 0.5f)
                            val targetCenter = if (isActiveForCircle) {
                                expandedCenter + (collapsedCenter - expandedCenter) * p
                            } else {
                                expandedCenter + (collapsedCenter - expandedCenter) * (p * 0.35f)
                            }
                            Triple(index, placeable, (targetCenter - slotW * 0.5f).roundToInt())
                        }

                        layout(pillW, pillH) {
                            placed.forEach { (index, placeable, targetX) ->
                                val isActiveForCircle = index == activeMainIndex
                                if (!isActiveForCircle && p > 0.55f) {
                                    // Keep faded inactive slots off-screen so they never swallow taps.
                                    placeable.placeRelative(-10000, 0)
                                } else {
                                    placeable.placeRelativeWithLayer(targetX, 0) {
                                        alpha = if (isActiveForCircle) 1f else (1f - p * 2.4f).coerceIn(0f, 1f)
                                        val shrink = if (isActiveForCircle) 1f else (1f - 0.25f * p)
                                        scaleX = shrink
                                        scaleY = shrink
                                    }
                                }
                            }
                        }
                    }
                }

                // Child 1: always-mounted inline mini player so scrolling never causes composition churn.
                if (inlineMiniPlayer != null) {
                    Box(contentAlignment = Alignment.Center) {
                        inlineMiniPlayer()
                    }
                }
            }
        ) { measurables, constraints ->
            val p = latestCollapseProvider().coerceIn(0f, 1f)
            val fullW = constraints.maxWidth
            val h = constraints.maxHeight
            pillMetrics.fullWidthPx = fullW

            val pillW = (fullW - (fullW - h) * p).roundToInt().coerceIn(h.coerceAtMost(fullW), fullW)
            val pillPlaceable = measurables[0].measure(Constraints.fixed(pillW, h))

            val miniPlaceable = measurables.getOrNull(1)?.let { measurable ->
                val miniW = (fullW - h - gapPx).coerceAtLeast(0)
                measurable.measure(Constraints.fixed(miniW, h))
            }

            layout(fullW, h) {
                if (miniPlaceable != null) {
                    if (p <= 0.01f) {
                        miniPlaceable.placeRelative(fullW + 10000, 0)
                    } else {
                        val miniX = h + gapPx
                        miniPlaceable.placeRelativeWithLayer(miniX, 0) {
                            // Hide real inline dock once shared-element morph takes over (zero double-render).
                            val expF = latestExpansionProvider()
                            alpha = if (expF > 0.004f) 0f else ((p - 0.14f) / 0.72f).coerceIn(0f, 1f)
                            translationY = (1f - p) * -dropPx
                            val s = 0.92f + 0.08f * p
                            scaleX = s
                            scaleY = s
                            transformOrigin = TransformOrigin(0.5f, 0.5f)
                        }
                    }
                }
                pillPlaceable.placeRelative(0, 0)
            }
        }

        // Disconnected Search FAB — M3 Expressive floating action button
        // Uses the solid app theme-based primary color (matching Library header title)
        if (searchItem != null) {
            val isSearchSelected = latestCurrentRoute == searchItem.screen.route
            val searchInteractionSource = remember { MutableInteractionSource() }
            val searchIconScale = com.unshoo.pixelmusic.presentation.components.scoped.rememberNavIconBounceScale(isSearchSelected)

            val searchIconRes = if (isSearchSelected && searchItem.selectedIconResId != null && searchItem.selectedIconResId != 0) {
                searchItem.selectedIconResId
            } else {
                searchItem.iconResId
            }

            val searchColor by animateColorAsState(
                targetValue = if (isSearchSelected) {
                    MaterialTheme.colorScheme.secondaryContainer
                } else {
                    MaterialTheme.colorScheme.primary
                },
                animationSpec = colorAnimSpec,
                label = "search_fab_bg"
            )

            val searchContentColor by animateColorAsState(
                targetValue = if (isSearchSelected) {
                    MaterialTheme.colorScheme.onSecondaryContainer
                } else {
                    MaterialTheme.colorScheme.onPrimary
                },
                animationSpec = colorAnimSpec,
                label = "search_fab_content"
            )

            Surface(
                onClick = {
                    if (!latestNavigationEnabled) return@Surface

                    val now = SystemClock.elapsedRealtime()
                    val isDoubleTap = now - lastSearchTapTimestamp <= 350L
                    lastSearchTapTimestamp = now

                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)

                    if (!isSearchSelected) {
                        navController.navigateToTopLevelSafely(searchItem.screen.route)
                    } else if (isDoubleTap) {
                        lastSearchTapTimestamp = 0L
                        onSearchIconDoubleTap()
                    }
                },
                modifier = Modifier.size(barSize),
                shape = androidx.compose.foundation.shape.RoundedCornerShape(searchShapeRadius),
                color = searchColor,
                contentColor = searchContentColor,
                tonalElevation = 0.dp,
                shadowElevation = if (frostedBlur) 0.dp else com.unshoo.pixelmusic.ui.theme.rememberMinimalShadow(
                    com.unshoo.pixelmusic.ui.theme.MinimalShadows.Floating
                ),
                interactionSource = searchInteractionSource
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    Icon(
                        painter = painterResource(id = searchIconRes),
                        contentDescription = searchItem.label,
                        modifier = Modifier
                            .size(searchIconSize)
                            .graphicsLayer {
                                scaleX = searchIconScale
                                scaleY = searchIconScale
                            }
                    )
                }
            }
        }
    }
}

@Composable
private fun PlayerInternalNavigationItemsRow(
    navController: NavHostController,
    navItems: ImmutableList<BottomNavItem>,
    currentRoute: String?,
    modifier: Modifier = Modifier,
    navBarStyle: String,
    compactMode: Boolean,
    bottomBarPadding: Dp,
    onSearchIconDoubleTap: () -> Unit
) {
    val navBarInsetPadding = sanitizeNavigationBarBottomInset(
        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    )
    val innerRowPadding = (navBarInsetPadding - bottomBarPadding).coerceAtLeast(0.dp)
    val latestCurrentRoute by rememberUpdatedState(currentRoute)
    val latestOnSearchIconDoubleTap by rememberUpdatedState(onSearchIconDoubleTap)
    val latestNavigationEnabled by rememberUpdatedState(currentRoute != null)

    val rowModifier = if (navBarStyle == NavBarStyle.FULL_WIDTH) {
        modifier
            .fillMaxWidth()
            .padding(top = 0.dp, bottom = innerRowPadding, start = 12.dp, end = 12.dp)
    } else {
        modifier
            .padding(start = 10.dp, end = 10.dp, bottom = innerRowPadding)
            .fillMaxWidth()
    }
    Row(
        modifier = rowModifier,
        horizontalArrangement = Arrangement.SpaceAround,
        verticalAlignment = Alignment.CenterVertically
    ) {
        val scope = rememberCoroutineScope()
        var lastSearchTapTimestamp by remember { mutableStateOf(0L) }
        navItems.forEach { item ->
            val isSelected = currentRoute != null && currentRoute == item.screen.route
            val baseContainerColor = MaterialTheme.colorScheme.primaryContainer
            val surfaceColor = MaterialTheme.colorScheme.surface
            val solidTintedColor = remember(baseContainerColor, surfaceColor) {
                Color(
                    red = (baseContainerColor.red * 0.45f) + (surfaceColor.red * 0.55f),
                    green = (baseContainerColor.green * 0.45f) + (surfaceColor.green * 0.55f),
                    blue = (baseContainerColor.blue * 0.45f) + (surfaceColor.blue * 0.55f),
                    alpha = 1f
                )
            }
            val indicatorColorFromTheme = if (navBarStyle == NavBarStyle.FULL_WIDTH) {
                MaterialTheme.colorScheme.secondaryContainer
            } else {
                solidTintedColor
            }
            val selectedIconColor = if (navBarStyle == NavBarStyle.FULL_WIDTH) {
                MaterialTheme.colorScheme.onSecondaryContainer
            } else {
                MaterialTheme.colorScheme.primary
            }
            val unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant
            val selectedTextColor = MaterialTheme.colorScheme.onSurface
            val unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant

            val iconPainterResId = if (isSelected && item.selectedIconResId != null && item.selectedIconResId != 0) {
                item.selectedIconResId
            } else {
                item.iconResId
            }
            val label = item.label
            val iconLambda: @Composable () -> Unit = remember(iconPainterResId, label) {
                {
                    Icon(
                        painter = painterResource(id = iconPainterResId),
                        contentDescription = label
                    )
                }
            }
            val selectedIconLambda: @Composable () -> Unit = remember(iconPainterResId, label) {
                {
                    Icon(
                        painter = painterResource(id = iconPainterResId),
                        contentDescription = label
                    )
                }
            }
            val labelLambda: (@Composable () -> Unit)? = if (compactMode) {
                null
            } else {
                remember(label) {
                    { Text(label) }
                }
            }
            val onClickLambda: () -> Unit = remember(item.screen.route, navController, scope) {
                click@{
                    if (!latestNavigationEnabled) {
                        lastSearchTapTimestamp = 0L
                        return@click
                    }

                    val itemRoute = item.screen.route
                    val isSearchTab = itemRoute == Screen.Search.route
                    val isAlreadySelected = latestCurrentRoute == itemRoute

                    if (isSearchTab) {
                        val now = SystemClock.elapsedRealtime()
                        val isDoubleTap = now - lastSearchTapTimestamp <= 350L
                        lastSearchTapTimestamp = now

                        if (!isAlreadySelected) {
                            if (!navController.navigateToTopLevelSafely(itemRoute)) {
                                lastSearchTapTimestamp = 0L
                                return@click
                            }
                        }

                        if (isDoubleTap) {
                            lastSearchTapTimestamp = 0L
                            if (isAlreadySelected) {
                                latestOnSearchIconDoubleTap()
                            } else {
                                scope.launch {
                                    delay(160L)
                                    latestOnSearchIconDoubleTap()
                                }
                            }
                        }
                    } else if (!isAlreadySelected) {
                        lastSearchTapTimestamp = 0L
                        navController.navigateToTopLevelSafely(itemRoute)
                    } else {
                        lastSearchTapTimestamp = 0L
                    }
                }
            }
            CustomNavigationBarItem(
                modifier = Modifier.weight(1f),
                selected = isSelected,
                onClick = onClickLambda,
                enabled = currentRoute != null,
                compactMode = compactMode,
                icon = iconLambda,
                selectedIcon = selectedIconLambda,
                label = labelLambda,
                contentDescription = label,
                alwaysShowLabel = true,
                selectedIconColor = selectedIconColor,
                unselectedIconColor = unselectedIconColor,
                selectedTextColor = selectedTextColor,
                unselectedTextColor = unselectedTextColor,
                indicatorColor = indicatorColorFromTheme
            )
        }
    }
}

@Composable
fun PlayerInternalNavigationBar(
    navController: NavHostController,
    navItems: ImmutableList<BottomNavItem>,
    currentRoute: String?,
    modifier: Modifier = Modifier,
    navBarStyle: String,
    compactMode: Boolean,
    bottomBarPadding: Dp = 0.dp,
    frostedBlur: Boolean = false,
    collapseProgressProvider: () -> Float = { 0f },
    expansionFractionProvider: () -> Float = { 0f },
    onCollapsedPillTap: () -> Unit = {},
    inlineMiniPlayer: (@Composable () -> Unit)? = null,
    onSearchIconDoubleTap: () -> Unit = {}
) {
    if (navBarStyle == NavBarStyle.FLOATING_PILL) {
        ExpressiveFloatingPillNavigationBar(
            navController = navController,
            navItems = navItems,
            currentRoute = currentRoute,
            modifier = modifier,
            compactMode = compactMode,
            frostedBlur = frostedBlur,
            collapseProgressProvider = collapseProgressProvider,
            expansionFractionProvider = expansionFractionProvider,
            onCollapsedPillTap = onCollapsedPillTap,
            inlineMiniPlayer = inlineMiniPlayer,
            onSearchIconDoubleTap = onSearchIconDoubleTap
        )
    } else {
        PlayerInternalNavigationItemsRow(
            navController = navController,
            navItems = navItems,
            currentRoute = currentRoute,
            navBarStyle = navBarStyle,
            compactMode = compactMode,
            bottomBarPadding = bottomBarPadding,
            onSearchIconDoubleTap = onSearchIconDoubleTap,
            modifier = modifier
        )
    }
}

/**
 * Pill mini player docked inline between the collapsed Expressive nav icon and the Search button.
 * - Standard mode: clean frosted art + prev / play-pause / next (matching 46006.mp4).
 * - Compact mode: also displays song title and artist in the extra horizontal space.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun InlineDockMiniPlayer(
    song: com.unshoo.pixelmusic.data.model.Song,
    isPlaying: Boolean,
    containerColor: Color,
    onPrimaryContainerColor: Color,
    primaryColor: Color,
    onPrimaryColor: Color,
    onExpand: () -> Unit,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    isBuffering: Boolean = false,
    isPreparingPlayback: Boolean = false,
    isCastConnecting: Boolean = false,
    frostedBlur: Boolean = false,
    compactMode: Boolean = false,
    albumColorScheme: androidx.compose.material3.ColorScheme? = null,
    isDarkTheme: Boolean = com.unshoo.pixelmusic.ui.theme.LocalPixelMusicDarkTheme.current,
    useMiniPlayerBlur: Boolean = false,
    morphSource: com.unshoo.pixelmusic.presentation.components.player.InlineDockMorphSource? = null,
    shouldCaptureMorphBounds: () -> Boolean = { true },
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val backdropSource = LocalBackdropSource.current
    val latestShouldCapture by rememberUpdatedState(shouldCaptureMorphBounds)
    val controlsEnabled = !isCastConnecting && !isPreparingPlayback && !isBuffering
    val artModel = remember(song.id, song.albumArtUriString, song.youtubeId) {
        com.unshoo.pixelmusic.utils.MediaItemBuilder.resolveArtworkUri(
            song.albumArtUriString, song.id, song.youtubeId
        )
    }
    val dockHeight by animateDpAsState(if (compactMode) 50.dp else 64.dp, tween(220), label = "dock_h")
    val artSize by animateDpAsState(if (compactMode) 36.dp else 40.dp, tween(220), label = "dock_art")
    val playBtnSize by animateDpAsState(if (compactMode) 32.dp else 40.dp, tween(220), label = "dock_play")
    val skipBtnSize by animateDpAsState(if (compactMode) 24.dp else 32.dp, tween(220), label = "dock_skip")
    val skipIconSize by animateDpAsState(if (compactMode) 17.dp else 19.dp, tween(220), label = "dock_skip_icon")
    val playIconSize by animateDpAsState(if (compactMode) 18.dp else 21.dp, tween(220), label = "dock_play_icon")
    val glassTint = remember(containerColor) {
        containerColor.copy(alpha = 0.72f)
    }
    val useAtmosphereBlur = useMiniPlayerBlur && albumColorScheme != null
    val skipCircleColor = remember(onPrimaryColor, compactMode) {
        if (compactMode) Color.Transparent else onPrimaryColor
    }
    val playIconPx = with(density) { playIconSize.toPx() }
    val skipIconPx = with(density) { skipIconSize.toPx() }
    if (morphSource != null) {
        morphSource.compactMode = compactMode
        if (!compactMode) morphSource.hasSongInfo = false
        morphSource.playIconSizePx = playIconPx
        morphSource.skipIconSizePx = skipIconPx
        morphSource.playContainerColor = primaryColor
        morphSource.playContentColor = onPrimaryColor
        morphSource.skipContainerColor = skipCircleColor
        morphSource.skipContentColor = primaryColor
        morphSource.pillContainerColor = containerColor
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(dockHeight)
            .onGloballyPositioned { coords ->
                if (morphSource != null && latestShouldCapture() && coords.isAttached) {
                    val r = coords.boundsInRoot()
                    if (r.width > 0f && r.height > 0f) {
                        morphSource.pillRect = r
                        morphSource.hasPill = true
                    }
                }
            }
            .clip(CircleShape)
            .then(
                when {
                    useAtmosphereBlur -> Modifier
                    frostedBlur -> Modifier.frostedBackdrop(source = backdropSource, tint = glassTint)
                    else -> Modifier.background(containerColor)
                }
            )
            .clickable { onExpand() }
            .pointerInput(morphSource) {
                if (morphSource == null) return@pointerInput
                detectVerticalDragGestures(
                    onDragStart = { morphSource.dragHandler?.onDragStart() },
                    onVerticalDrag = { change, dragAmount ->
                        val handler = morphSource.dragHandler ?: return@detectVerticalDragGestures
                        change.consume()
                        handler.onVerticalDrag(
                            uptimeMillis = change.uptimeMillis,
                            dragAmount = dragAmount,
                        )
                    },
                    onDragEnd = { morphSource.dragHandler?.onDragEnd() },
                    onDragCancel = { morphSource.dragHandler?.onDragCancel() },
                )
            },
    ) {
        if (useAtmosphereBlur && albumColorScheme != null) {
            com.unshoo.pixelmusic.presentation.components.player.FullPlayerAtmosphereBackground(
                currentSong = song,
                albumColorScheme = albumColorScheme,
                isDarkTheme = isDarkTheme,
                expansionFractionProvider = { 0f },
                modifier = Modifier.matchParentSize(),
            )
        }
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = if (compactMode) 7.dp else 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(artSize)
                    .onGloballyPositioned { coords ->
                        if (morphSource != null && latestShouldCapture() && coords.isAttached) {
                            val r = coords.boundsInRoot()
                            if (r.width > 0f && r.height > 0f) {
                                morphSource.artRect = r
                                morphSource.hasArt = true
                            }
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                SmartImage(
                    model = artModel,
                    contentDescription = song.title,
                    shape = CircleShape,
                    targetSize = PlayerCoverTargetSize,
                    placeholderResId = R.drawable.ic_music_placeholder,
                    errorResId = R.drawable.ic_music_placeholder,
                    modifier = Modifier.fillMaxSize().clip(CircleShape),
                )
                if (isCastConnecting) {
                    androidx.compose.material3.CircularProgressIndicator(
                        modifier = Modifier.size(if (compactMode) 20.dp else 24.dp),
                        strokeWidth = 2.dp,
                        color = onPrimaryContainerColor,
                    )
                } else if (isPreparingPlayback) {
                    androidx.compose.material3.CircularWavyProgressIndicator(
                        modifier = Modifier.size(if (compactMode) 20.dp else 24.dp),
                        color = primaryColor,
                    )
                }
            }

            if (compactMode) {
                Spacer(Modifier.width(6.dp))
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 4.dp)
                        .onGloballyPositioned { coords ->
                            if (morphSource != null && latestShouldCapture() && coords.isAttached) {
                                val r = coords.boundsInRoot()
                                if (r.width > 0f && r.height > 0f) {
                                    morphSource.songInfoRect = r
                                    morphSource.hasSongInfo = true
                                }
                            }
                        },
                    verticalArrangement = Arrangement.Center,
                ) {
                    val titleStyle = MaterialTheme.typography.titleSmall.copy(
                        fontSize = 13.sp,
                        lineHeight = 15.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.2).sp,
                        fontFamily = com.unshoo.pixelmusic.ui.theme.GoogleSansRounded,
                        color = onPrimaryContainerColor,
                    )
                    val artistStyle = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 11.sp,
                        lineHeight = 13.sp,
                        fontWeight = FontWeight.Normal,
                        letterSpacing = 0.sp,
                        fontFamily = com.unshoo.pixelmusic.ui.theme.GoogleSansRounded,
                        color = onPrimaryContainerColor.copy(alpha = 0.74f),
                    )
                    AutoScrollingText(
                        text = if (isCastConnecting) "Connecting to device…" else song.title,
                        style = titleStyle,
                        gradientEdgeColor = Color.Black,
                        gradientWidth = 14.dp,
                    )
                    AutoScrollingText(
                        text = song.displayArtist,
                        style = artistStyle,
                        gradientEdgeColor = Color.Black,
                        gradientWidth = 14.dp,
                    )
                }
            } else {
                Spacer(Modifier.weight(1f))
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (compactMode) 2.dp else 5.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(skipBtnSize)
                        .onGloballyPositioned { coords ->
                            if (morphSource != null && latestShouldCapture() && coords.isAttached) {
                                val r = coords.boundsInRoot()
                                if (r.width > 0f && r.height > 0f) {
                                    morphSource.prevRect = r
                                    morphSource.hasPrev = true
                                }
                            }
                        }
                        .clip(CircleShape)
                        .background(skipCircleColor)
                        .clickable(enabled = controlsEnabled) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onPrevious()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.rounded_skip_previous_filled_24),
                        contentDescription = null,
                        tint = primaryColor,
                        modifier = Modifier.size(skipIconSize),
                    )
                }
                Box(
                    modifier = Modifier
                        .size(playBtnSize)
                        .onGloballyPositioned { coords ->
                            if (morphSource != null && latestShouldCapture() && coords.isAttached) {
                                val r = coords.boundsInRoot()
                                if (r.width > 0f && r.height > 0f) {
                                    morphSource.playRect = r
                                    morphSource.hasPlay = true
                                }
                            }
                        }
                        .clip(CircleShape)
                        .background(primaryColor)
                        .clickable(enabled = controlsEnabled) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onPlayPause()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    if ((isPreparingPlayback || isBuffering) && !isPlaying) {
                        androidx.compose.material3.CircularWavyProgressIndicator(
                            modifier = Modifier.size(if (compactMode) 18.dp else 22.dp),
                            color = onPrimaryColor,
                        )
                    } else {
                        com.unshoo.pixelmusic.presentation.components.player.MorphingPlayPauseIcon(
                            isPlaying = isPlaying,
                            tint = onPrimaryColor,
                            size = playIconSize,
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .size(skipBtnSize)
                        .onGloballyPositioned { coords ->
                            if (morphSource != null && latestShouldCapture() && coords.isAttached) {
                                val r = coords.boundsInRoot()
                                if (r.width > 0f && r.height > 0f) {
                                    morphSource.nextRect = r
                                    morphSource.hasNext = true
                                }
                            }
                        }
                        .clip(CircleShape)
                        .background(skipCircleColor)
                        .clickable(enabled = controlsEnabled) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onNext()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.rounded_skip_next_filled_24),
                        contentDescription = null,
                        tint = primaryColor,
                        modifier = Modifier.size(skipIconSize),
                    )
                }
            }
        }
    }
}

/** Dynamic-colour tint for frosted glass chrome (M3 Expressive): surface tinted toward primary. */
@Composable
internal fun frostedGlassTint(songTintStrength: Float = 0.14f): Color {
    val scheme = MaterialTheme.colorScheme
    return remember(scheme.surfaceContainerHigh, scheme.primaryContainer, songTintStrength) {
        // Frosted (milky) rather than clear glass: denser tint over a heavy blur.
        lerp(scheme.surfaceContainerHigh, scheme.primaryContainer, songTintStrength).copy(alpha = 0.80f)
    }
}

/** Thin light rim that sells the glass edge. */
@Composable
internal fun frostedGlassRim(): Color =
    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f)

// -----------------------------------------------------------------------------
// Compose Previews
// -----------------------------------------------------------------------------

@Composable
private fun ExpressiveFloatingPillPreviewWrapper(
    frosted: Boolean,
    compact: Boolean = false
) {
    val navController = rememberNavController()
    val navItems = remember {
        persistentListOf(
            BottomNavItem("Home", R.drawable.rounded_home_24, R.drawable.home_24_rounded_filled, Screen.Home),
            BottomNavItem("Explore", R.drawable.rounded_album_24, R.drawable.rounded_album_24, Screen.Explore),
            BottomNavItem("Search", R.drawable.rounded_search_24, R.drawable.rounded_search_24, Screen.Search),
            BottomNavItem("Library", R.drawable.rounded_library_music_24, R.drawable.round_library_music_24, Screen.Library)
        )
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        contentAlignment = Alignment.Center
    ) {
        ExpressiveFloatingPillNavigationBar(
            navController = navController,
            navItems = navItems,
            currentRoute = Screen.Home.route,
            compactMode = compact,
            frostedBlur = frosted
        )
    }
}

@Preview(name = "Expressive Floating Pill - Light Solid", showBackground = true)
@Composable
fun ExpressiveFloatingPillLightPreview() {
    PixelMusicTheme(darkTheme = false) {
        ExpressiveFloatingPillPreviewWrapper(frosted = false)
    }
}

@Preview(name = "Expressive Floating Pill - Dark Frosted", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
fun ExpressiveFloatingPillDarkFrostedPreview() {
    PixelMusicTheme(darkTheme = true) {
        ExpressiveFloatingPillPreviewWrapper(frosted = true)
    }
}

@Preview(name = "Expressive Floating Pill - Compact Mode", showBackground = true)
@Composable
fun ExpressiveFloatingPillCompactPreview() {
    PixelMusicTheme(darkTheme = false) {
        ExpressiveFloatingPillPreviewWrapper(frosted = false, compact = true)
    }
}
