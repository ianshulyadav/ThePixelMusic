@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.unshoo.pixelmusic.presentation.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.unshoo.pixelmusic.R
import com.unshoo.pixelmusic.data.stats.PlaybackStatsRepository.PlaybackStatsSummary
import com.unshoo.pixelmusic.data.stats.StatsTimeRange
import com.unshoo.pixelmusic.presentation.components.CollapsibleCommonTopBar
import com.unshoo.pixelmusic.presentation.components.MiniPlayerHeight
import com.unshoo.pixelmusic.presentation.navigation.Screen
import com.unshoo.pixelmusic.presentation.navigation.navigateSafely
import com.unshoo.pixelmusic.presentation.stats.ArtCover
import com.unshoo.pixelmusic.presentation.stats.ArtistBubble
import com.unshoo.pixelmusic.presentation.stats.EmptyStatsNote
import com.unshoo.pixelmusic.presentation.stats.GenreBubble
import com.unshoo.pixelmusic.presentation.stats.HeroStatCard
import com.unshoo.pixelmusic.presentation.stats.InfoNote
import com.unshoo.pixelmusic.presentation.stats.MetricTile
import com.unshoo.pixelmusic.presentation.stats.PillChipRow
import com.unshoo.pixelmusic.presentation.stats.PillToggle
import com.unshoo.pixelmusic.presentation.stats.RankedRow
import com.unshoo.pixelmusic.presentation.stats.RhythmBar
import com.unshoo.pixelmusic.presentation.stats.RhythmBarChart
import com.unshoo.pixelmusic.presentation.stats.ScallopShape
import com.unshoo.pixelmusic.presentation.stats.StatsSectionHeader
import com.unshoo.pixelmusic.presentation.stats.displayNameRes
import com.unshoo.pixelmusic.presentation.stats.groupedShape
import com.unshoo.pixelmusic.presentation.viewmodel.StatsViewModel
import com.unshoo.pixelmusic.ui.theme.ExpTitleTypography
import com.unshoo.pixelmusic.utils.formatListeningDurationCompact
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val PULL_TO_REFRESH_MIN_DURATION_MS = 3500L

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatsScreen(
    navController: NavController,
    statsViewModel: StatsViewModel = hiltViewModel()
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val haptics = LocalHapticFeedback.current
    val openWrapped: () -> Unit = {
        haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
        navController.navigateSafely(Screen.WrappedHub.route)
    }
    val wrappedPreview by remember(statsViewModel, context) {
        statsViewModel.wrappedCard(context, home = false)
    }.collectAsStateWithLifecycle(initialValue = null)
    val uiState by statsViewModel.uiState.collectAsStateWithLifecycle()
    val artistImages by statsViewModel.artistImages.collectAsStateWithLifecycle()
    val summary = uiState.summary
    val lazyListState = rememberLazyListState()
    val density = LocalDensity.current
    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(statsViewModel) {
        statsViewModel.forceRegenerateStats()
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, statsViewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                statsViewModel.refreshIfDateChanged()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val statusBarHeight = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val minTopBarHeight = 62.dp + statusBarHeight
    val maxTopBarHeight = 176.dp
    val minTopBarHeightPx = with(density) { minTopBarHeight.toPx() }
    val maxTopBarHeightPx = with(density) { maxTopBarHeight.toPx() }
    val topBarHeight = remember { Animatable(maxTopBarHeightPx) }
    val collapseFraction =
        1f - ((topBarHeight.value - minTopBarHeightPx) / (maxTopBarHeightPx - minTopBarHeightPx)).coerceIn(0f, 1f)

    val nestedScrollConnection = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val delta = available.y
                val scrollingDown = delta < 0
                if (!scrollingDown && (lazyListState.firstVisibleItemIndex > 0 || lazyListState.firstVisibleItemScrollOffset > 0)) {
                    return Offset.Zero
                }
                val previousHeight = topBarHeight.value
                val newHeight = (previousHeight + delta).coerceIn(minTopBarHeightPx, maxTopBarHeightPx)
                val consumed = newHeight - previousHeight
                if (consumed.roundToInt() != 0) {
                    coroutineScope.launch { topBarHeight.snapTo(newHeight) }
                }
                val canConsume = !(scrollingDown && newHeight == minTopBarHeightPx)
                return if (canConsume) Offset(0f, consumed) else Offset.Zero
            }
        }
    }

    LaunchedEffect(lazyListState.isScrollInProgress) {
        if (!lazyListState.isScrollInProgress) {
            val shouldExpand = topBarHeight.value > (minTopBarHeightPx + maxTopBarHeightPx) / 2
            val canExpand = lazyListState.firstVisibleItemIndex == 0 && lazyListState.firstVisibleItemScrollOffset == 0
            val target = if (shouldExpand && canExpand) maxTopBarHeightPx else minTopBarHeightPx
            if (topBarHeight.value != target) {
                coroutineScope.launch { topBarHeight.animateTo(target, spring(stiffness = Spring.StiffnessMedium)) }
            }
        }
    }

    val currentTopBarHeightDp = with(density) { topBarHeight.value.toDp() }
    val tabsHeight = 62.dp
    var rhythmMetric by rememberSaveable { mutableIntStateOf(0) }
    var rotationTab by rememberSaveable { mutableIntStateOf(0) }
    var showRhythmInfo by rememberSaveable { mutableStateOf(false) }

    val pullToRefreshState = rememberPullToRefreshState()
    var isPullRefreshAnimating by remember { mutableStateOf(false) }
    var isPullRefreshMinDelayActive by remember { mutableStateOf(false) }
    var hasPendingPullRefresh by remember { mutableStateOf(false) }
    val isRefreshingFromViewModel by rememberUpdatedState(uiState.isRefreshing)

    val onPullRefresh: () -> Unit = {
        if (!hasPendingPullRefresh && !uiState.isLoading) {
            hasPendingPullRefresh = true
            isPullRefreshAnimating = true
            isPullRefreshMinDelayActive = true
            statsViewModel.requestStatsRefresh()
            coroutineScope.launch {
                delay(PULL_TO_REFRESH_MIN_DURATION_MS)
                isPullRefreshMinDelayActive = false
                if (!isRefreshingFromViewModel) {
                    isPullRefreshAnimating = false
                    hasPendingPullRefresh = false
                }
            }
        }
    }

    LaunchedEffect(uiState.isRefreshing, hasPendingPullRefresh, isPullRefreshMinDelayActive) {
        if (!hasPendingPullRefresh) return@LaunchedEffect
        if (uiState.isRefreshing) {
            isPullRefreshAnimating = true
        } else if (!isPullRefreshMinDelayActive) {
            isPullRefreshAnimating = false
            hasPendingPullRefresh = false
        }
    }

    PullToRefreshBox(
        isRefreshing = isPullRefreshAnimating,
        onRefresh = onPullRefresh,
        state = pullToRefreshState,
        modifier = Modifier.fillMaxSize(),
        indicator = {
            PullToRefreshDefaults.LoadingIndicator(
                state = pullToRefreshState,
                isRefreshing = isPullRefreshAnimating,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = currentTopBarHeightDp + tabsHeight + 4.dp)
            )
        }
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surface)
                .nestedScroll(nestedScrollConnection)
        ) {
            if (uiState.isLoading && summary == null) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    ContainedLoadingIndicator()
                }
            } else {
                LazyColumn(
                    state = lazyListState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        top = currentTopBarHeightDp + tabsHeight + 20.dp,
                        bottom = MiniPlayerHeight + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 24.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Keep the first key stable when the asynchronous recap preview arrives.
                    item(key = "hero") {
                        wrappedPreview?.let { preview ->
                            com.unshoo.pixelmusic.presentation.screens.wrapped.WrappedEntryCard(
                                preview = preview,
                                onClick = openWrapped,
                                modifier = Modifier.padding(horizontal = 20.dp).padding(bottom = 16.dp)
                            )
                        }
                        StatsHero(summary = summary, modifier = Modifier.padding(horizontal = 20.dp))
                    }
                    item(key = "rhythm_header") {
                        Column(
                            modifier = Modifier.padding(start = 20.dp, end = 8.dp, top = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            StatsSectionHeader(
                                title = rhythmTitle(summary?.range ?: uiState.selectedRange),
                                trailing = {
                                    IconButton(onClick = { showRhythmInfo = !showRhythmInfo }) {
                                        Icon(
                                            imageVector = Icons.Outlined.Info,
                                            contentDescription = stringResource(R.string.ui_label_about_this_chart),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            )
                            AnimatedVisibility(
                                visible = showRhythmInfo,
                                enter = fadeIn() + expandVertically(),
                                exit = fadeOut() + shrinkVertically()
                            ) {
                                InfoNote(
                                    text = rhythmInfo(summary?.range ?: uiState.selectedRange),
                                    onDismiss = { showRhythmInfo = false },
                                    modifier = Modifier.padding(end = 12.dp)
                                )
                            }
                        }
                    }
                    item(key = "rhythm") {
                        RhythmCard(
                            summary = summary,
                            metric = rhythmMetric,
                            onMetricChange = { rhythmMetric = it },
                            modifier = Modifier.padding(horizontal = 20.dp)
                        )
                    }
                    item(key = "rotation_header") {
                        StatsSectionHeader(
                            title = stringResource(R.string.ui_label_heavy_rotation),
                            subtitle = stringResource(R.string.ui_label_what_you_kept_coming_back_to_in_this_range),
                            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp)
                        )
                    }
                    item(key = "rotation_tabs") {
                        PillChipRow(
                            options = listOf("Tracks", "Artists", "Albums", "Genres"),
                            selectedIndex = rotationTab,
                            onSelect = { rotationTab = it }
                        )
                    }
                    item(key = "rotation") {
                        Crossfade(targetState = rotationTab, label = "rotation") { tab ->
                            HeavyRotation(
                                summary = summary,
                                tab = tab,
                                artistImages = artistImages,
                                modifier = Modifier.padding(horizontal = 20.dp)
                            )
                        }
                    }
                    item(key = "habits") {
                        ListeningHabits(summary = summary, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
                    }
                    item(key = "variety") {
                        ListeningVariety(summary = summary, modifier = Modifier.padding(horizontal = 20.dp))
                    }
                }
            }

            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .zIndex(5f)
            ) {
                val solidAlpha = (collapseFraction * 2f).coerceIn(0f, 1f)
                Column(
                    modifier = Modifier
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = solidAlpha))
                        .padding(bottom = 8.dp)
                ) {
                    CollapsibleCommonTopBar(
                        title = stringResource(R.string.presentation_batch_g_stats_title),
                        collapseFraction = collapseFraction,
                        headerHeight = currentTopBarHeightDp,
                        onBackClick = { navController.popBackStack() },
                        containerColor = Color.Transparent,
                        actions = {
                            if (wrappedPreview == null) {
                                IconButton(onClick = openWrapped) {
                                    Icon(Icons.Rounded.AutoAwesome, stringResource(R.string.wrapped_hub_title))
                                }
                            }
                            FilledIconButton(
                                modifier = Modifier.padding(end = 12.dp),
                                onClick = { navController.navigateSafely(Screen.ListeningInsights.route) },
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                    contentColor = MaterialTheme.colorScheme.onSurface
                                )
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.CalendarMonth,
                                    contentDescription = stringResource(R.string.ui_label_listening_insights)
                                )
                            }
                        }
                    )
                    RangeTabsHeader(
                        ranges = uiState.availableRanges,
                        selected = uiState.selectedRange,
                        onRangeSelected = statsViewModel::onRangeSelected
                    )
                }
            }
        }
    }
}

@Composable
private fun RangeTabsHeader(
    ranges: List<StatsTimeRange>,
    selected: StatsTimeRange,
    onRangeSelected: (StatsTimeRange) -> Unit
) {
    val selectedIndex = remember(ranges, selected) { ranges.indexOf(selected).coerceAtLeast(0) }
    PrimaryScrollableTabRow(
        selectedTabIndex = selectedIndex,
        edgePadding = 12.dp,
        divider = {},
        containerColor = Color.Transparent,
        indicator = {}
    ) {
        ranges.forEachIndexed { index, range ->
            TabAnimation(
                index = index,
                selectedIndex = selectedIndex,
                onClick = { onRangeSelected(range) },
                selectedColor = MaterialTheme.colorScheme.primary,
                onSelectedColor = MaterialTheme.colorScheme.onPrimary,
                unselectedColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                onUnselectedColor = MaterialTheme.colorScheme.onSurfaceVariant,
                title = stringResource(range.displayNameRes())
            ) {
                Text(
                    text = stringResource(range.displayNameRes()),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (index == selectedIndex) FontWeight.Bold else FontWeight.Medium
                )
            }
        }
    }
}

// ---- Hero ---------------------------------------------------------------

@Composable
private fun StatsHero(summary: PlaybackStatsSummary?, modifier: Modifier = Modifier) {
    val hasData = (summary?.totalDurationMs ?: 0L) > 0 || (summary?.totalPlayCount ?: 0) > 0
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        HeroStatCard(
            title = stringResource(R.string.ui_label_listening),
            value = if (hasData) formatListeningDurationCompact(summary?.totalDurationMs ?: 0L) else "--",
            chip = if (hasData) formatListeningDurationCompact(summary?.averageDailyDurationMs ?: 0L) + " / day" else null,
            icon = Icons.Rounded.Headphones,
            container = scheme.primaryContainer,
            content = scheme.onPrimaryContainer,
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
        )
        HeroStatCard(
            title = stringResource(R.string.ui_label_plays),
            value = if (hasData) (summary?.totalPlayCount ?: 0).toString() else "--",
            chip = if (hasData) plural(summary?.uniqueSongs ?: 0, "track") else null,
            icon = Icons.Rounded.MusicNote,
            container = scheme.tertiaryContainer,
            content = scheme.onTertiaryContainer,
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
        )
    }
}

// ---- Rhythm -------------------------------------------------------------

private fun rhythmTitle(range: StatsTimeRange) = when (range) {
    StatsTimeRange.DAY -> "Daily rhythm"
    StatsTimeRange.WEEK -> "Weekly rhythm"
    StatsTimeRange.MONTH -> "Monthly rhythm"
    StatsTimeRange.YEAR -> "Yearly rhythm"
    StatsTimeRange.ALL -> "All-time rhythm"
}

private fun rhythmInfo(range: StatsTimeRange) = when (range) {
    StatsTimeRange.DAY -> "Bars show today in four-hour windows."
    StatsTimeRange.WEEK -> "Each bar is a day of this week. Tap a bar to see its total."
    StatsTimeRange.MONTH -> "Weekly bars show how the month is trending."
    StatsTimeRange.YEAR -> "Each bar is a month of this year."
    StatsTimeRange.ALL -> "Each bar is a year since you started listening."
}

private fun rhythmLabel(range: StatsTimeRange, label: String): String = when (range) {
    StatsTimeRange.DAY -> label.uppercase(Locale.US).replace("AM", " AM").replace("PM", " PM")
    StatsTimeRange.YEAR -> label.take(1)
    else -> label
}

@Composable
private fun RhythmCard(
    summary: PlaybackStatsSummary?,
    metric: Int,
    onMetricChange: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val range = summary?.range ?: StatsTimeRange.WEEK
    val timeline = summary?.timeline.orEmpty()
    val bars = remember(timeline, metric) {
        timeline.map { entry ->
            RhythmBar(
                label = entry.label,
                value = if (metric == 0) entry.totalDurationMs.toDouble() else entry.playCount.toDouble()
            )
        }
    }
    val peak = bars.indices.maxByOrNull { bars[it].value }?.takeIf { bars[it].value > 0.0 } ?: -1
    var selected by remember(bars) { mutableIntStateOf(peak) }
    val total = bars.sumOf { it.value }
    val shownIndex = selected.takeIf { it in bars.indices } ?: peak
    val shownValue = bars.getOrNull(shownIndex)?.value ?: 0.0

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        PillToggle(
            options = listOf("Listening time", "Play count"),
            selectedIndex = metric,
            onSelect = onMetricChange
        )
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text(
                text = if (metric == 0) formatListeningDurationCompact(shownValue.toLong()) else plural(shownValue.toInt(), "play"),
                style = ExpTitleTypography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = if (total > 0) stringResource(R.string.ui_state_1_s_of_total, (shownValue / total * 100).roundToInt()) else stringResource(R.string.ui_state_no_listening_yet),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        if (bars.isEmpty()) {
            EmptyStatsNote("Play something to start your rhythm.")
        } else {
            RhythmBarChart(
                bars = bars,
                selectedIndex = shownIndex,
                onSelect = { selected = it },
                chartHeight = if (range == StatsTimeRange.YEAR) 160.dp else 190.dp,
                labelFor = { _, bar -> rhythmLabel(range, bar.label) }
            )
        }
    }
}

// ---- Heavy rotation -----------------------------------------------------

private data class RotationItem(
    val title: String,
    val subtitle: String,
    val durationMs: Long,
    val plays: Int,
    val art: Any?,
    val kind: Int
)

@Composable
private fun HeavyRotation(
    summary: PlaybackStatsSummary?,
    tab: Int,
    artistImages: Map<String, String>,
    modifier: Modifier = Modifier
) {
    val items = remember(summary, tab) {
        when (tab) {
            0 -> summary?.topSongs.orEmpty().map {
                RotationItem(it.title, it.artist, it.totalDurationMs, it.playCount, it.albumArtUri, 0)
            }
            1 -> summary?.topArtists.orEmpty().map {
                RotationItem(it.artist, plural(it.uniqueSongs, "track"), it.totalDurationMs, it.playCount, null, 1)
            }
            2 -> summary?.topAlbums.orEmpty().map {
                RotationItem(it.album, it.artist ?: plural(it.uniqueSongs, "track"), it.totalDurationMs, it.playCount, it.albumArtUri, 2)
            }
            else -> summary?.topGenres.orEmpty().map {
                RotationItem(it.genre, plural(it.uniqueArtists, "artist"), it.totalDurationMs, it.playCount, null, 3)
            }
        }
    }
    if (items.isEmpty()) {
        EmptyStatsNote("Nothing on repeat yet in this range.", modifier = modifier)
        return
    }
    val maxDuration = items.maxOf { it.durationMs }.coerceAtLeast(1L)
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        TopPickCard(item = items.first(), artistImages = artistImages)
        Spacer(Modifier.height(4.dp))
        val rest = items.drop(1)
        rest.forEachIndexed { index, item ->
            RankedRow(
                rank = index + 2,
                title = item.title,
                subtitle = item.subtitle,
                value = formatListeningDurationCompact(item.durationMs),
                valueSupporting = plural(item.plays, "play"),
                fraction = item.durationMs.toFloat() / maxDuration,
                shape = groupedShape(index, rest.size),
                leading = { RotationLeading(item, artistImages, 48.dp) }
            )
        }
    }
}

@Composable
private fun RotationLeading(item: RotationItem, artistImages: Map<String, String>, size: androidx.compose.ui.unit.Dp) {
    when (item.kind) {
        1 -> ArtistBubble(item.title, artistImages[item.title.trim().lowercase()], size)
        3 -> GenreBubble(item.title, size)
        else -> ArtCover(item.art, size = size, corner = if (size > 60.dp) 18.dp else 12.dp)
    }
}

@Composable
private fun TopPickCard(item: RotationItem, artistImages: Map<String, String>) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(scheme.secondaryContainer)
            .padding(18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Box {
            Box(Modifier.padding(start = 6.dp, top = 6.dp)) {
                RotationLeading(item, artistImages, 100.dp)
            }
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(ScallopShape)
                    .background(scheme.tertiaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "1",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = scheme.onTertiaryContainer
                )
            }
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = stringResource(R.string.ui_label_top_pick),
                style = MaterialTheme.typography.labelLarge,
                color = scheme.onSecondaryContainer.copy(alpha = 0.8f)
            )
            Text(
                text = item.title,
                style = ExpTitleTypography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = scheme.onSecondaryContainer,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = item.subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSecondaryContainer.copy(alpha = 0.8f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                StatChip(formatListeningDurationCompact(item.durationMs))
                StatChip(plural(item.plays, "play"))
            }
        }
    }
}

@Composable
private fun StatChip(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = Modifier
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.12f))
            .padding(horizontal = 12.dp, vertical = 4.dp)
    )
}

// ---- Habits -------------------------------------------------------------

@Composable
private fun ListeningHabits(summary: PlaybackStatsSummary?, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        StatsSectionHeader(title = stringResource(R.string.ui_label_listening_habits))
        if (summary == null || summary.totalDurationMs <= 0L) {
            EmptyStatsNote("Your habits show up once you've listened for a while.")
            return@Column
        }
        val shortRange = summary.range == StatsTimeRange.DAY || summary.range == StatsTimeRange.WEEK
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                MetricTile(
                    icon = Icons.Rounded.Hearing,
                    accent = scheme.primary,
                    filledIcon = true,
                    value = formatListeningDurationCompact(summary.averageSessionDurationMs),
                    label = "Avg session",
                    supporting = plural(summary.totalSessions, "session"),
                    shape = RoundedCornerShape(topStart = 24.dp, topEnd = 8.dp, bottomStart = 8.dp, bottomEnd = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                )
                if (shortRange) {
                    MetricTile(
                        icon = Icons.Rounded.CalendarMonth,
                        accent = scheme.onSurfaceVariant,
                        value = plural(summary.longestStreakDays, "day"),
                        label = "Longest streak",
                        shape = RoundedCornerShape(topStart = 8.dp, topEnd = 24.dp, bottomStart = 8.dp, bottomEnd = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                } else {
                    MetricTile(
                        icon = Icons.Rounded.CalendarMonth,
                        accent = scheme.onSurfaceVariant,
                        value = summary.peakDayLabel ?: "--",
                        label = "Most active day",
                        supporting = formatListeningDurationCompact(summary.peakDayDurationMs),
                        shape = RoundedCornerShape(topStart = 8.dp, topEnd = 24.dp, bottomStart = 8.dp, bottomEnd = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                MetricTile(
                    icon = Icons.Rounded.Bolt,
                    accent = scheme.tertiary,
                    value = formatListeningDurationCompact(summary.longestSessionDurationMs),
                    label = "Longest session",
                    shape = RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp, bottomStart = 24.dp, bottomEnd = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                )
                MetricTile(
                    icon = Icons.Rounded.AutoAwesome,
                    accent = scheme.primary,
                    filledIcon = true,
                    value = String.format(Locale.US, "%.1f", summary.averageSessionsPerDay),
                    label = "Sessions/day",
                    supporting = plural(summary.activeDays, "active day"),
                    shape = RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp, bottomStart = 8.dp, bottomEnd = 24.dp),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                )
            }
        }
    }
}

// ---- Variety ------------------------------------------------------------

@Composable
private fun ListeningVariety(summary: PlaybackStatsSummary?, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        StatsSectionHeader(
            title = stringResource(R.string.ui_label_listening_variety),
            subtitle = stringResource(R.string.ui_label_how_your_listening_time_is_distributed_across_your_top_tracks)
        )
        val songs = summary?.songs.orEmpty().sortedByDescending { it.totalDurationMs }
        val total = songs.sumOf { it.totalDurationMs }
        if (songs.isEmpty() || total <= 0L) {
            EmptyStatsNote("Not enough listening to measure variety yet.")
            return@Column
        }
        val top1 = songs.first().totalDurationMs
        val top23 = songs.drop(1).take(2).sumOf { it.totalDurationMs }
        val others = (total - top1 - top23).coerceAtLeast(0L)
        val slices = listOf(
            Triple("Top 1", top1, scheme.primary),
            Triple("Top 2-3", top23, scheme.tertiary),
            Triple("Others", others, scheme.secondary)
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
                .background(scheme.surfaceContainerLow)
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(22.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                slices.filter { it.second > 0L }.forEach { (_, value, color) ->
                    Box(
                        modifier = Modifier
                            .weight(value.toFloat().coerceAtLeast(total * 0.04f))
                            .fillMaxHeight()
                            .clip(CircleShape)
                            .background(color)
                    )
                }
            }
            slices.forEach { (label, value, color) ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(color)
                    )
                    Text(
                        text = label,
                        style = MaterialTheme.typography.bodyLarge,
                        color = scheme.onSurface,
                        modifier = Modifier
                            .padding(start = 12.dp)
                            .weight(1f)
                    )
                    Text(
                        text = formatListeningDurationCompact(value),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = scheme.onSurface
                    )
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                VarietyTile(
                    value = "${((top1 + top23).toDouble() / total * 100).roundToInt()}%",
                    label = "Top 3 share",
                    container = scheme.primaryContainer,
                    content = scheme.onPrimaryContainer,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                )
                val playsPerTrack = (summary?.totalPlayCount ?: 0).toDouble() / (summary?.uniqueSongs ?: 1).coerceAtLeast(1)
                VarietyTile(
                    value = String.format(Locale.US, "%.1f", playsPerTrack),
                    label = "Avg plays/track",
                    container = scheme.tertiaryContainer,
                    content = scheme.onTertiaryContainer,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                )
            }
        }
    }
}

@Composable
private fun VarietyTile(
    value: String,
    label: String,
    container: Color,
    content: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(22.dp))
            .background(container)
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Text(
            text = value,
            style = ExpTitleTypography.headlineSmall.copy(fontSize = 26.sp),
            fontWeight = FontWeight.Bold,
            color = content
        )
        Text(text = label, style = MaterialTheme.typography.bodyMedium, color = content)
    }
}

private fun plural(count: Int, noun: String): String = if (count == 1) "1 $noun" else "$count ${noun}s"
