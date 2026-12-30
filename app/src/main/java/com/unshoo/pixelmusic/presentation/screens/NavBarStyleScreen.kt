@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.unshoo.pixelmusic.presentation.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Style
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RoundedCorner
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.unshoo.pixelmusic.R
import com.unshoo.pixelmusic.data.preferences.MAX_NAV_BAR_CORNER_RADIUS
import com.unshoo.pixelmusic.data.preferences.MIN_NAV_BAR_CORNER_RADIUS
import com.unshoo.pixelmusic.data.preferences.NavBarStyle
import com.unshoo.pixelmusic.data.preferences.sanitizeNavBarCornerRadius
import com.unshoo.pixelmusic.presentation.components.NavBarCompactContentHeight
import com.unshoo.pixelmusic.presentation.components.NavBarContentHeight
import com.unshoo.pixelmusic.presentation.viewmodel.PlayerViewModel
import com.unshoo.pixelmusic.presentation.viewmodel.SettingsViewModel
import com.unshoo.pixelmusic.ui.theme.GoogleSansRounded
import racra.compose.smooth_corner_rect_library.AbsoluteSmoothCornerShape
import kotlin.math.roundToInt

internal enum class NavBarStyleOption(
    val key: String,
    val label: Int,
    val detail: Int,
) {
    DEFAULT(NavBarStyle.DEFAULT, R.string.setcat_navbar_style_default, R.string.navbar_default_detail),
    FULL_WIDTH(NavBarStyle.FULL_WIDTH, R.string.setcat_navbar_style_full_width, R.string.navbar_full_width_detail),
    FLOATING_PILL(NavBarStyle.FLOATING_PILL, R.string.setcat_navbar_style_floating_pill, R.string.navbar_floating_pill_detail);

    companion object {
        fun fromKey(key: String): NavBarStyleOption =
            entries.firstOrNull { it.key == key } ?: DEFAULT
    }
}

private data class PreviewNavTab(
    val labelRes: Int,
    val iconRes: Int,
    val selectedIconRes: Int,
    val isSearch: Boolean = false,
)

private fun previewNavTabs(showExplore: Boolean): List<PreviewNavTab> = buildList {
    add(PreviewNavTab(R.string.tab_home, R.drawable.rounded_home_24, R.drawable.home_24_rounded_filled))
    if (showExplore) {
        add(PreviewNavTab(R.string.tab_explore, R.drawable.rounded_album_24, R.drawable.rounded_album_24))
    }
    add(PreviewNavTab(R.string.search, R.drawable.rounded_search_24, R.drawable.rounded_search_24, isSearch = true))
    add(PreviewNavTab(R.string.tab_library, R.drawable.rounded_library_music_24, R.drawable.round_library_music_24))
}

private fun blendTintedContainer(c: ColorScheme): Color = Color(
    red = (c.primaryContainer.red * 0.45f) + (c.surface.red * 0.55f),
    green = (c.primaryContainer.green * 0.45f) + (c.surface.green * 0.55f),
    blue = (c.primaryContainer.blue * 0.45f) + (c.surface.blue * 0.55f),
    alpha = 1f,
)

/**
 * Clean, smooth vector silhouette representing each navigation bar style in lists and cards
 * (matching the style of 45981.mp4 / 45982.mp4 with zero micro-text aliasing).
 */
@Composable
internal fun NavBarStyleGlyph(
    option: NavBarStyleOption,
    c: ColorScheme = MaterialTheme.colorScheme,
    selected: Boolean = false,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier.aspectRatio(36f / 46f)) {
        val w = size.width
        val h = size.height
        val screenR = CornerRadius(w * 0.24f, w * 0.24f)
        val screenPath = Path().apply {
            addRoundRect(RoundRect(0f, 0f, w, h, screenR))
        }
        val body = if (selected) c.onPrimaryContainer.copy(alpha = 0.22f) else c.primaryContainer.copy(alpha = 0.85f)
        val border = if (selected) c.onPrimaryContainer.copy(alpha = 0.45f) else c.primary.copy(alpha = 0.35f)
        val bar = if (selected) c.onPrimaryContainer else c.primary
        val barContent = if (selected) c.primaryContainer else c.onPrimary
        val pillActive = barContent.copy(alpha = 0.95f)
        val dot = barContent.copy(alpha = 0.45f)
        val miniBar = if (selected) c.onPrimaryContainer.copy(alpha = 0.18f) else c.primary.copy(alpha = 0.18f)

        clipPath(screenPath) {
            drawRect(body)
            // Subtle top status / header hint so each glyph immediately reads as a phone screen.
            drawRoundRect(
                miniBar,
                Offset(w * 0.16f, h * 0.12f),
                Size(w * 0.44f, h * 0.06f),
                CornerRadius(h, h),
            )
            // Subtle mini-player pill hint above the nav bar.
            val miniH = h * 0.12f
            val miniY = when (option) {
                NavBarStyleOption.FULL_WIDTH -> h * 0.56f
                else -> h * 0.52f
            }
            drawRoundRect(
                miniBar,
                Offset(w * 0.10f, miniY),
                Size(w * 0.80f, miniH),
                CornerRadius(miniH / 2f),
            )
            when (option) {
                NavBarStyleOption.DEFAULT -> {
                    val barW = w * 0.82f
                    val barH = h * 0.20f
                    val barX = (w - barW) / 2f
                    val barY = h * 0.69f
                    drawRoundRect(bar, Offset(barX, barY), Size(barW, barH), CornerRadius(barH * 0.42f))
                    val cy = barY + barH / 2f
                    drawRoundRect(
                        pillActive,
                        Offset(barX + barW * 0.10f, cy - barH * 0.22f),
                        Size(barW * 0.28f, barH * 0.44f),
                        CornerRadius(barH),
                    )
                    drawCircle(dot, w * 0.048f, Offset(barX + barW * 0.55f, cy))
                    drawCircle(dot, w * 0.048f, Offset(barX + barW * 0.78f, cy))
                }
                NavBarStyleOption.FULL_WIDTH -> {
                    val barH = h * 0.26f
                    val barY = h - barH
                    drawRoundRect(bar, Offset(0f, barY), Size(w, barH + w * 0.2f), CornerRadius(w * 0.18f))
                    val cy = barY + barH * 0.46f
                    drawRoundRect(
                        pillActive,
                        Offset(w * 0.10f, cy - barH * 0.18f),
                        Size(w * 0.24f, barH * 0.36f),
                        CornerRadius(barH),
                    )
                    drawCircle(dot, w * 0.048f, Offset(w * 0.52f, cy))
                    drawCircle(dot, w * 0.048f, Offset(w * 0.77f, cy))
                }
                NavBarStyleOption.FLOATING_PILL -> {
                    val pillH = h * 0.19f
                    val pillY = h * 0.70f
                    val pillX = w * 0.09f
                    val fabSide = pillH
                    val gap = w * 0.06f
                    val pillW = w - 2 * pillX - gap - fabSide
                    drawRoundRect(bar, Offset(pillX, pillY), Size(pillW, pillH), CornerRadius(pillH / 2f))
                    val cy = pillY + pillH / 2f
                    drawRoundRect(
                        pillActive,
                        Offset(pillX + pillW * 0.12f, cy - pillH * 0.23f),
                        Size(pillW * 0.34f, pillH * 0.46f),
                        CornerRadius(pillH),
                    )
                    drawCircle(dot, w * 0.048f, Offset(pillX + pillW * 0.72f, cy))
                    drawRoundRect(
                        bar,
                        Offset(pillX + pillW + gap, pillY),
                        Size(fabSide, fabSide),
                        CornerRadius(fabSide * 0.32f),
                    )
                    drawCircle(pillActive, fabSide * 0.17f, Offset(pillX + pillW + gap + fabSide / 2f, cy))
                }
            }
        }
        drawRoundRect(
            color = border,
            topLeft = Offset.Zero,
            size = Size(w, h),
            cornerRadius = screenR,
            style = Stroke(width = w * 0.04f),
        )
    }
}

/**
 * Renders the real-size navigation bar (interactive when [onSelectTab] is non-null).
 * Supports [collapsedInline] for Expressive's single-icon pill + inline mini player dock.
 */
@Composable
internal fun NavBarPreviewBar(
    style: String,
    compactMode: Boolean,
    cornerRadiusDp: Int,
    showExplore: Boolean = true,
    scheme: ColorScheme = MaterialTheme.colorScheme,
    bottomInset: Dp = 0.dp,
    selectedTabIndex: Int = 0,
    collapsedInline: Boolean = false,
    onSelectTab: ((Int) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val safeRadius = sanitizeNavBarCornerRadius(cornerRadiusDp).dp
    val tabs = remember(showExplore) { previewNavTabs(showExplore) }
    val tintedContainer = remember(scheme.primaryContainer, scheme.surface) { blendTintedContainer(scheme) }
    val barColor = scheme.surfaceContainer

    AnimatedContent(
        targetState = style == NavBarStyle.FLOATING_PILL,
        transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
        label = "navPreviewStyleMode",
        modifier = modifier.fillMaxWidth(),
    ) { isFloatingPill ->
        if (isFloatingPill) {
            val mainTabs = tabs.filterNot { it.isSearch }
            val searchTabIndex = tabs.indexOfFirst { it.isSearch }.coerceAtLeast(0)
            val isSearchSelected = selectedTabIndex == searchTabIndex
            val activeMainIdx = if (isSearchSelected) 0 else selectedTabIndex.coerceIn(0, mainTabs.lastIndex.coerceAtLeast(0))
            val pillSize by animateDpAsState(if (compactMode) 50.dp else 64.dp, tween(220), label = "navPrevPillSize")
            val pillIconSize by animateDpAsState(if (compactMode) 22.dp else 24.dp, tween(220), label = "navPrevPillIcon")
            val selW by animateDpAsState(if (compactMode) 54.dp else 64.dp, tween(220), label = "navPrevSelW")
            val selH by animateDpAsState(if (compactMode) 32.dp else 36.dp, tween(220), label = "navPrevSelH")
            val searchIconSize by animateDpAsState(if (compactMode) 22.dp else 26.dp, tween(220), label = "navPrevSearchIcon")
            val searchR by animateDpAsState(if (compactMode) 16.dp else 20.dp, tween(220), label = "navPrevSearchR")
            val miniArtSize by animateDpAsState(if (compactMode) 34.dp else 40.dp, tween(220), label = "navPrevMiniArt")
            val miniPlaySize by animateDpAsState(if (compactMode) 30.dp else 36.dp, tween(220), label = "navPrevMiniPlay")

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                    .padding(bottom = bottomInset),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (collapsedInline) {
                    val activeTab = mainTabs[activeMainIdx]
                    Box(
                        modifier = Modifier
                            .size(pillSize)
                            .clip(CircleShape)
                            .background(tintedContainer)
                            .then(
                                if (onSelectTab != null) Modifier.clickable {
                                    onSelectTab((activeMainIdx + 1) % mainTabs.size)
                                } else Modifier
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painterResource(activeTab.selectedIconRes),
                            contentDescription = null,
                            tint = scheme.onSurface,
                            modifier = Modifier.size(pillIconSize),
                        )
                    }
                    // Inline mock mini player docked between the single-icon pill and Search button.
                    val miniPlaySizeNonCompact = if (compactMode) miniPlaySize else 40.dp
                    val miniArtSizeNonCompact = if (compactMode) miniArtSize else 40.dp
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .height(pillSize)
                            .clip(CircleShape)
                            .background(scheme.primaryContainer)
                            .padding(horizontal = if (compactMode) 7.dp else 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(if (compactMode) 4.dp else 5.dp),
                    ) {
                        Box(
                            Modifier.size(miniArtSizeNonCompact).background(scheme.primary.copy(alpha = 0.22f), CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                painterResource(R.drawable.ic_music_placeholder),
                                contentDescription = null,
                                tint = scheme.onPrimaryContainer,
                                modifier = Modifier.size(if (compactMode) 18.dp else 20.dp),
                            )
                        }
                        if (compactMode) {
                            Column(
                                Modifier.weight(1f).padding(horizontal = 4.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Box(Modifier.fillMaxWidth(0.75f).height(6.dp).background(scheme.onPrimaryContainer.copy(alpha = 0.42f), CircleShape))
                                Box(Modifier.fillMaxWidth(0.50f).height(5.dp).background(scheme.onPrimaryContainer.copy(alpha = 0.24f), CircleShape))
                            }
                        } else {
                            Spacer(Modifier.weight(1f))
                        }
                        Box(
                            Modifier.size(if (compactMode) 26.dp else 34.dp).background(scheme.primary.copy(alpha = 0.22f), CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                painterResource(R.drawable.rounded_skip_previous_filled_24),
                                contentDescription = null,
                                tint = scheme.primary,
                                modifier = Modifier.size(if (compactMode) 16.dp else 20.dp),
                            )
                        }
                        Box(
                            Modifier.size(miniPlaySizeNonCompact).background(scheme.primary, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                painterResource(R.drawable.rounded_play_arrow_filled_24),
                                contentDescription = null,
                                tint = scheme.onPrimary,
                                modifier = Modifier.size(if (compactMode) 18.dp else 22.dp),
                            )
                        }
                        Box(
                            Modifier.size(if (compactMode) 26.dp else 34.dp).background(scheme.primary.copy(alpha = 0.22f), CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                painterResource(R.drawable.rounded_skip_next_filled_24),
                                contentDescription = null,
                                tint = scheme.primary,
                                modifier = Modifier.size(if (compactMode) 16.dp else 20.dp),
                            )
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .height(pillSize)
                            .clip(CircleShape)
                            .background(tintedContainer)
                            .padding(horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        mainTabs.forEachIndexed { index, tab ->
                            val realIndex = tabs.indexOf(tab)
                            val selected = !isSearchSelected && selectedTabIndex == realIndex
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .clip(CircleShape)
                                    .then(
                                        if (onSelectTab != null) Modifier.clickable { onSelectTab(realIndex) }
                                        else Modifier
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (selected) {
                                    Box(
                                        Modifier
                                            .width(selW)
                                            .height(selH)
                                            .background(scheme.secondaryContainer, CircleShape)
                                    )
                                }
                                Icon(
                                    painterResource(if (selected) tab.selectedIconRes else tab.iconRes),
                                    contentDescription = null,
                                    tint = if (selected) scheme.onSecondaryContainer else scheme.onSurfaceVariant,
                                    modifier = Modifier.size(pillIconSize),
                                )
                            }
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .size(pillSize)
                        .clip(RoundedCornerShape(searchR))
                        .background(if (isSearchSelected) scheme.secondaryContainer else scheme.primary)
                        .then(
                            if (onSelectTab != null) Modifier.clickable { onSelectTab(searchTabIndex) }
                            else Modifier
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painterResource(R.drawable.rounded_search_24),
                        contentDescription = null,
                        tint = if (isSearchSelected) scheme.onSecondaryContainer else scheme.onPrimary,
                        modifier = Modifier.size(searchIconSize),
                    )
                }
            }
        } else {
            val isFullWidth = style == NavBarStyle.FULL_WIDTH
            val barHeight by animateDpAsState(
                targetValue = (if (compactMode) NavBarCompactContentHeight else NavBarContentHeight) +
                    if (isFullWidth) bottomInset else 0.dp,
                animationSpec = tween(220),
                label = "navPreviewHeight",
            )
            val topRadius by animateDpAsState(targetValue = safeRadius, animationSpec = tween(160), label = "navPreviewTopR")
            val bottomRadius by animateDpAsState(
                targetValue = if (isFullWidth) 0.dp else safeRadius,
                animationSpec = tween(160),
                label = "navPreviewBotR",
            )
            val horizontalPad by animateDpAsState(
                targetValue = if (isFullWidth) 0.dp else 12.dp,
                animationSpec = tween(220),
                label = "navPreviewPad",
            )
            val indicatorColor by animateColorAsState(
                targetValue = if (isFullWidth) scheme.secondaryContainer else tintedContainer,
                animationSpec = tween(180),
                label = "navPreviewInd",
            )
            val selectedIconColor by animateColorAsState(
                targetValue = if (isFullWidth) scheme.onSecondaryContainer else scheme.primary,
                animationSpec = tween(180),
                label = "navPreviewSelIcon",
            )
            val shape = AbsoluteSmoothCornerShape(
                cornerRadiusTL = topRadius,
                smoothnessAsPercentTL = 60,
                cornerRadiusTR = topRadius,
                smoothnessAsPercentTR = 60,
                cornerRadiusBL = bottomRadius,
                smoothnessAsPercentBL = 60,
                cornerRadiusBR = bottomRadius,
                smoothnessAsPercentBR = 60,
            )
            val rowPad = if (isFullWidth) 12.dp else 10.dp
            val bottomPad = if (isFullWidth) bottomInset else 0.dp
            val outerBottom = if (isFullWidth) 0.dp else bottomInset
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = horizontalPad)
                    .padding(bottom = outerBottom)
                    .height(barHeight)
                    .clip(shape)
                    .background(barColor),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = rowPad, end = rowPad, bottom = bottomPad),
                    horizontalArrangement = Arrangement.SpaceAround,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    tabs.forEachIndexed { index, tab ->
                        val selected = selectedTabIndex.coerceIn(0, tabs.lastIndex) == index
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .then(
                                    if (onSelectTab != null) Modifier.clickable { onSelectTab(index) }
                                    else Modifier
                                ),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Box(
                                modifier = Modifier.size(64.dp, 32.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (selected) {
                                    Box(
                                        Modifier
                                            .fillMaxSize()
                                            .padding(horizontal = 4.dp)
                                            .background(indicatorColor, RoundedCornerShape(16.dp))
                                    )
                                }
                                Icon(
                                    painterResource(if (selected) tab.selectedIconRes else tab.iconRes),
                                    contentDescription = null,
                                    tint = if (selected) selectedIconColor else scheme.onSurfaceVariant,
                                    modifier = Modifier.size(24.dp),
                                )
                            }
                            AnimatedVisibility(
                                visible = !compactMode,
                                enter = fadeIn(tween(150)),
                                exit = fadeOut(tween(100)),
                            ) {
                                Text(
                                    text = stringResource(tab.labelRes),
                                    modifier = Modifier.padding(top = 4.dp),
                                    color = if (selected) scheme.onSurface else scheme.onSurfaceVariant,
                                    fontSize = 13.sp,
                                    fontFamily = GoogleSansRounded,
                                    fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun NavBarStyleItem(
    style: String,
    onClick: () -> Unit,
) {
    val option = NavBarStyleOption.fromKey(style)
    val c = MaterialTheme.colorScheme
    val label = stringResource(R.string.setcat_navbar_style_label)
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().settingsHighlight(label),
        color = c.surfaceContainer,
        shape = RoundedCornerShape(4.dp),
    ) {
        Row(
            Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Box(
                Modifier.size(48.dp).background(c.secondaryContainer.copy(alpha = 0.6f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Outlined.Style, null, tint = c.secondary)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    stringResource(R.string.setcat_navbar_style_desc),
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.onSurfaceVariant,
                )
                Text(
                    stringResource(option.label),
                    Modifier.background(c.surface, CircleShape).padding(horizontal = 12.dp, vertical = 5.dp),
                    color = c.primary,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
            NavBarStyleGlyph(option, c, selected = false, modifier = Modifier.width(34.dp))
        }
    }
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
fun NavBarStyleScreen(
    playerViewModel: PlayerViewModel,
    onBackClick: () -> Unit,
    settingsViewModel: SettingsViewModel = hiltViewModel(),
) {
    val activeStyle by playerViewModel.navBarStyle.collectAsStateWithLifecycle()
    val compactMode by playerViewModel.navBarCompactMode.collectAsStateWithLifecycle()
    val cornerRadius by playerViewModel.navBarCornerRadius.collectAsStateWithLifecycle()
    val collapseOnScroll by playerViewModel.navBarCollapseOnScroll.collectAsStateWithLifecycle()
    val alwaysCollapsed by playerViewModel.navBarAlwaysCollapsed.collectAsStateWithLifecycle()
    val localMode by playerViewModel.localModeEnabled.collectAsStateWithLifecycle()
    NavBarStylePicker(
        active = NavBarStyleOption.fromKey(activeStyle),
        activeCompactMode = compactMode,
        activeCornerRadiusDp = cornerRadius,
        activeCollapseOnScroll = collapseOnScroll,
        activeAlwaysCollapsed = alwaysCollapsed,
        showExplore = !localMode,
        onBackClick = onBackClick,
        onApply = { option, compact, radius, collapseScroll, always ->
            settingsViewModel.applyNavBarSettings(
                style = option.key,
                compactMode = compact,
                cornerRadius = radius,
                collapseOnScroll = collapseScroll,
                alwaysCollapsed = always,
            )
        },
    )
}

@Composable
internal fun NavBarStylePicker(
    active: NavBarStyleOption,
    activeCompactMode: Boolean,
    activeCornerRadiusDp: Int,
    activeCollapseOnScroll: Boolean,
    activeAlwaysCollapsed: Boolean,
    showExplore: Boolean,
    onBackClick: () -> Unit,
    onApply: (NavBarStyleOption, Boolean, Int, Boolean, Boolean) -> Unit,
) {
    val c = MaterialTheme.colorScheme
    val haptic = LocalHapticFeedback.current
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    var pendingStyle by rememberSaveable(active) { mutableStateOf(active) }
    var pendingCompact by rememberSaveable(activeCompactMode) { mutableStateOf(activeCompactMode) }
    var pendingRadius by rememberSaveable(activeCornerRadiusDp) { mutableIntStateOf(sanitizeNavBarCornerRadius(activeCornerRadiusDp)) }
    var pendingCollapseScroll by rememberSaveable(activeCollapseOnScroll) { mutableStateOf(activeCollapseOnScroll) }
    var pendingAlwaysCollapsed by rememberSaveable(activeAlwaysCollapsed) { mutableStateOf(activeAlwaysCollapsed) }
    var previewTab by rememberSaveable { mutableIntStateOf(0) }

    val isExpressive = pendingStyle == NavBarStyleOption.FLOATING_PILL
    val changed = pendingStyle != active ||
        pendingCompact != activeCompactMode ||
        pendingRadius != sanitizeNavBarCornerRadius(activeCornerRadiusDp) ||
        pendingCollapseScroll != activeCollapseOnScroll ||
        pendingAlwaysCollapsed != activeAlwaysCollapsed

    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        topBar = {
            LargeTopAppBar(
                title = { Text(stringResource(R.string.setcat_navbar_style_label), fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    FilledTonalIconButton(onClick = onBackClick) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.cd_back))
                    }
                },
                scrollBehavior = scroll,
            )
        },
        bottomBar = {
            // Pinned real-size interactive preview with floating Apply / Applied button ABOVE the preview (45981.mp4).
            Column(
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    contentAlignment = Alignment.CenterEnd,
                ) {
                    Button(
                        onClick = {
                            onApply(pendingStyle, pendingCompact, pendingRadius, pendingCollapseScroll, pendingAlwaysCollapsed)
                        },
                        enabled = changed,
                        modifier = Modifier.heightIn(min = 48.dp),
                        shape = CircleShape,
                        elevation = ButtonDefaults.buttonElevation(defaultElevation = 4.dp),
                    ) {
                        Icon(Icons.Rounded.Check, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(if (changed) R.string.presentation_batch_f_apply else R.string.player_applied))
                    }
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                        .background(c.surfaceContainerLow)
                        .padding(top = 10.dp),
                ) {
                    AnimatedVisibility(
                        visible = !(isExpressive && pendingAlwaysCollapsed),
                        enter = fadeIn(tween(180)) + expandVertically(),
                        exit = fadeOut(tween(140)) + shrinkVertically(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp)
                                .padding(bottom = 6.dp)
                                .height(56.dp)
                                .clip(RoundedCornerShape(28.dp))
                                .background(c.primaryContainer)
                                .padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                Modifier.size(38.dp).background(c.primary.copy(alpha = 0.22f), CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    painterResource(R.drawable.ic_music_placeholder),
                                    contentDescription = null,
                                    tint = c.onPrimaryContainer,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Box(Modifier.fillMaxWidth(0.55f).height(8.dp).background(c.onPrimaryContainer.copy(alpha = 0.42f), CircleShape))
                                Box(Modifier.fillMaxWidth(0.35f).height(6.dp).background(c.onPrimaryContainer.copy(alpha = 0.24f), CircleShape))
                            }
                            Icon(
                                painterResource(R.drawable.rounded_skip_previous_filled_24),
                                contentDescription = null,
                                tint = c.onPrimaryContainer,
                                modifier = Modifier.size(20.dp),
                            )
                            Box(
                                Modifier.size(36.dp).background(c.primary, CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    painterResource(R.drawable.rounded_play_arrow_filled_24),
                                    contentDescription = null,
                                    tint = c.onPrimary,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            Icon(
                                painterResource(R.drawable.rounded_skip_next_filled_24),
                                contentDescription = null,
                                tint = c.onPrimaryContainer,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(bottom = if (pendingStyle == NavBarStyleOption.FULL_WIDTH) 0.dp else 6.dp),
                    ) {
                        NavBarPreviewBar(
                            style = pendingStyle.key,
                            compactMode = pendingCompact,
                            cornerRadiusDp = pendingRadius,
                            showExplore = showExplore,
                            scheme = c,
                            selectedTabIndex = previewTab,
                            collapsedInline = isExpressive && pendingAlwaysCollapsed,
                            onSelectTab = { previewTab = it },
                        )
                    }
                }
            }
        },
    ) { inset ->
        Column(
            Modifier
                .padding(inset)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = 560.dp).fillMaxWidth()) {
                PlayerSection(R.string.navbar_styles)
                Column(
                    Modifier.clip(RoundedCornerShape(28.dp)).selectableGroup(),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    NavBarStyleOption.entries.forEach { option ->
                        PlayerChoice(
                            title = stringResource(option.label),
                            detail = stringResource(option.detail),
                            selected = pendingStyle == option,
                            onSelect = { pendingStyle = option },
                        ) {
                            NavBarStyleGlyph(option, c, selected = pendingStyle == option, modifier = Modifier.width(38.dp))
                        }
                    }
                }

                PlayerSection(R.string.navbar_options)
                Column(
                    Modifier.clip(RoundedCornerShape(28.dp)),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    NavBarOptionSwitchRow(
                        title = stringResource(R.string.setcat_compact_mode_title),
                        subtitle = stringResource(R.string.setcat_compact_mode_subtitle),
                        checked = pendingCompact,
                        enabled = true,
                        icon = { Icon(painterResource(R.drawable.rounded_view_week_24), null, tint = c.onSurfaceVariant) },
                        onCheckedChange = { pendingCompact = it },
                    )

                    // Inline Corner Radius slider card (matching 45981.mp4).
                    val radiusEnabled = !isExpressive
                    Surface(
                        color = c.surfaceContainer,
                        shape = RoundedCornerShape(4.dp),
                        modifier = Modifier.fillMaxWidth().alpha(if (radiusEnabled) 1f else 0.55f),
                    ) {
                        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                Icon(Icons.Rounded.RoundedCorner, null, tint = c.onSurfaceVariant)
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        stringResource(R.string.navbar_corner_radius_label),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        stringResource(
                                            if (radiusEnabled) R.string.navbar_corner_radius_desc
                                            else R.string.navbar_pill_fixed_note
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = c.onSurfaceVariant,
                                    )
                                }
                                Text(
                                    stringResource(R.string.navbar_corner_radius_value, pendingRadius),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                if (radiusEnabled && pendingRadius != DEFAULT_NAV_BAR_CORNER_RADIUS.toInt()) {
                                    FilledTonalIconButton(
                                        onClick = { pendingRadius = DEFAULT_NAV_BAR_CORNER_RADIUS.toInt() },
                                        modifier = Modifier.size(32.dp),
                                    ) {
                                        Icon(Icons.Rounded.Refresh, stringResource(R.string.cd_reset), Modifier.size(16.dp))
                                    }
                                }
                            }
                            Slider(
                                value = pendingRadius.toFloat(),
                                enabled = radiusEnabled,
                                onValueChange = { next ->
                                    val clamped = next.roundToInt().coerceIn(MIN_NAV_BAR_CORNER_RADIUS, MAX_NAV_BAR_CORNER_RADIUS)
                                    if (clamped != pendingRadius) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        pendingRadius = clamped
                                    }
                                },
                                valueRange = MIN_NAV_BAR_CORNER_RADIUS.toFloat()..MAX_NAV_BAR_CORNER_RADIUS.toFloat(),
                            )
                        }
                    }

                    AnimatedVisibility(visible = isExpressive) {
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            NavBarOptionSwitchRow(
                                title = stringResource(R.string.navbar_collapse_on_scroll_title),
                                subtitle = stringResource(R.string.navbar_collapse_on_scroll_desc),
                                checked = pendingCollapseScroll,
                                enabled = !pendingAlwaysCollapsed,
                                icon = { Icon(painterResource(R.drawable.rounded_view_week_24), null, tint = c.onSurfaceVariant) },
                                onCheckedChange = { pendingCollapseScroll = it },
                            )
                            NavBarOptionSwitchRow(
                                title = stringResource(R.string.navbar_always_collapsed_title),
                                subtitle = stringResource(R.string.navbar_always_collapsed_desc),
                                checked = pendingAlwaysCollapsed,
                                enabled = true,
                                icon = { Icon(painterResource(R.drawable.rounded_view_week_24), null, tint = c.onSurfaceVariant) },
                                onCheckedChange = { pendingAlwaysCollapsed = it },
                            )
                        }
                    }
                }

                PlayerHint(R.string.navbar_style_hint)
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun NavBarOptionSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean,
    icon: @Composable () -> Unit,
    onCheckedChange: (Boolean) -> Unit,
) {
    val c = MaterialTheme.colorScheme
    Surface(
        onClick = { if (enabled) onCheckedChange(!checked) },
        enabled = enabled,
        color = c.surfaceContainer,
        shape = RoundedCornerShape(4.dp),
        modifier = Modifier.fillMaxWidth().alpha(if (enabled) 1f else 0.55f),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            icon()
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
            }
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                enabled = enabled,
                thumbContent = {
                    Icon(
                        imageVector = if (checked) Icons.Rounded.Check else Icons.Rounded.Close,
                        contentDescription = null,
                        modifier = Modifier.size(SwitchDefaults.IconSize),
                    )
                },
            )
        }
    }
}
