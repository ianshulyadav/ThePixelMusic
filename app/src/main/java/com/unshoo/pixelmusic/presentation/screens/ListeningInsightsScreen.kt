@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.unshoo.pixelmusic.presentation.screens

import com.unshoo.pixelmusic.R
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.WbTwilight
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
import com.unshoo.pixelmusic.data.stats.ListeningInsights
import com.unshoo.pixelmusic.data.stats.PlaybackStatsRepository.PlaybackStatsSummary
import com.unshoo.pixelmusic.data.stats.StatsTimeRange
import com.unshoo.pixelmusic.presentation.components.CollapsibleCommonTopBar
import com.unshoo.pixelmusic.presentation.components.MiniPlayerHeight
import com.unshoo.pixelmusic.presentation.stats.ArtCover
import com.unshoo.pixelmusic.presentation.stats.ArtistBubble
import com.unshoo.pixelmusic.presentation.stats.EmptyStatsNote
import com.unshoo.pixelmusic.presentation.stats.GenreBubble
import com.unshoo.pixelmusic.presentation.stats.HeroStatCard
import com.unshoo.pixelmusic.presentation.stats.MetricTile
import com.unshoo.pixelmusic.presentation.stats.PeakSeal
import com.unshoo.pixelmusic.presentation.stats.PillChipRow
import com.unshoo.pixelmusic.presentation.stats.PillToggle
import com.unshoo.pixelmusic.presentation.stats.RankedRow
import com.unshoo.pixelmusic.presentation.stats.RhythmBar
import com.unshoo.pixelmusic.presentation.stats.RhythmBarChart
import com.unshoo.pixelmusic.presentation.stats.ShareBar
import com.unshoo.pixelmusic.presentation.stats.StatsSectionHeader
import com.unshoo.pixelmusic.presentation.stats.displayNameRes
import com.unshoo.pixelmusic.presentation.stats.groupedShape
import com.unshoo.pixelmusic.presentation.viewmodel.ListeningInsightsViewModel
import com.unshoo.pixelmusic.presentation.viewmodel.ListeningInsightsViewModel.Archetype
import com.unshoo.pixelmusic.presentation.viewmodel.ListeningInsightsViewModel.DailyLogState
import com.unshoo.pixelmusic.presentation.viewmodel.ListeningInsightsViewModel.InsightsState
import com.unshoo.pixelmusic.ui.theme.ExpTitleTypography
import com.unshoo.pixelmusic.utils.formatListeningDurationCompact
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import androidx.compose.ui.res.stringResource

private val WindowLabels = listOf("12 AM", "4 AM", "8 AM", "12 PM", "4 PM", "8 PM")
private fun windowRange(index: Int) = "${WindowLabels[index]} – ${WindowLabels[(index + 1) % WindowLabels.size]}"
private fun count(n: Int, noun: String) = if (n == 1) "1 $noun" else "$n ${noun}s"
private val ShortDate = DateTimeFormatter.ofPattern("MMM d", Locale.getDefault())
private val DayTitle = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.getDefault())
private val MonthTitle = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault())
private val ClockTime = DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault())

@Composable
fun ListeningInsightsScreen(
    navController: NavController,
    viewModel: ListeningInsightsViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val artistImages by viewModel.artistImages.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableIntStateOf(0) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshIfDateChanged()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val listState = rememberLazyListState()
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val minHeightPx = with(density) { (62.dp + statusBar).toPx() }
    val maxHeightPx = with(density) { 176.dp.toPx() }
    val topBarHeight = remember { Animatable(maxHeightPx) }
    val collapseFraction = 1f - ((topBarHeight.value - minHeightPx) / (maxHeightPx - minHeightPx)).coerceIn(0f, 1f)

    val nestedScroll = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val delta = available.y
                val down = delta < 0
                if (!down && (listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0)) return Offset.Zero
                val previous = topBarHeight.value
                val next = (previous + delta).coerceIn(minHeightPx, maxHeightPx)
                val consumed = next - previous
                if (consumed.roundToInt() != 0) scope.launch { topBarHeight.snapTo(next) }
                return if (!(down && next == minHeightPx)) Offset(0f, consumed) else Offset.Zero
            }
        }
    }
    LaunchedEffect(listState.isScrollInProgress) {
        if (!listState.isScrollInProgress) {
            val expand = topBarHeight.value > (minHeightPx + maxHeightPx) / 2 &&
                listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0
            val target = if (expand) maxHeightPx else minHeightPx
            if (topBarHeight.value != target) scope.launch { topBarHeight.animateTo(target, spring(stiffness = Spring.StiffnessMedium)) }
        }
    }
    val headerHeight = with(density) { topBarHeight.value.toDp() }
    val tabsHeight = 68.dp

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .nestedScroll(nestedScroll)
    ) {
        if (state.isLoading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { ContainedLoadingIndicator() }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    top = headerHeight + tabsHeight + 16.dp,
                    bottom = MiniPlayerHeight + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 24.dp
                ),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (tab == 0) {
                    dailyLog(
                        state = state.daily,
                        onSelectDate = viewModel::selectDate,
                        onShowMonth = viewModel::showMonth,
                        onGoalChange = viewModel::setGoalMinutes
                    )
                } else {
                    insights(
                        state = state.insights,
                        artistImages = artistImages,
                        onRangeSelected = viewModel::selectInsightsRange
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .zIndex(5f)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = (collapseFraction * 2f).coerceIn(0f, 1f)))
                .padding(bottom = 8.dp)
        ) {
            CollapsibleCommonTopBar(
                title = stringResource(R.string.ui_label_listening_insights_alt),
                collapseFraction = collapseFraction,
                headerHeight = headerHeight,
                onBackClick = { navController.popBackStack() },
                containerColor = Color.Transparent
            )
            PillToggle(
                options = listOf("Daily Log", "Insights"),
                selectedIndex = tab,
                onSelect = {
                    if (it != tab) {
                        tab = it
                        scope.launch { listState.scrollToItem(0) }
                    }
                },
                fillWidth = true,
                height = 52.dp,
                container = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.padding(horizontal = 12.dp)
            )
        }
    }
}

// =========================================================================
// Daily log
// =========================================================================

private fun LazyListScope.dailyLog(
    state: DailyLogState,
    onSelectDate: (LocalDate) -> Unit,
    onShowMonth: (java.time.YearMonth) -> Unit,
    onGoalChange: (Int) -> Unit
) {
    item(key = "calendar") {
        CalendarCard(state, onSelectDate, onShowMonth, Modifier.padding(horizontal = 16.dp))
    }
    item(key = "glance_title") {
        StatsSectionHeader("Month at a glance", Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp))
    }
    item(key = "glance") {
        MonthGlance(state, Modifier.padding(horizontal = 16.dp))
    }
    item(key = "day_title") {
        Text(
            text = if (state.selectedDate == state.today) stringResource(R.string.ui_state_today) else state.selectedDate.format(DayTitle),
            style = ExpTitleTypography.titleLarge.copy(fontSize = 24.sp),
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp)
        )
    }
    item(key = "goal") {
        DailyGoalCard(state, onSelectDate, onGoalChange, Modifier.padding(horizontal = 16.dp))
    }
    val day = state.day
    item(key = "day_hero") {
        val scheme = MaterialTheme.colorScheme
        Row(
            modifier = Modifier
                .padding(horizontal = 16.dp)
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            HeroStatCard(
                title = stringResource(R.string.ui_label_play_time),
                value = formatListeningDurationCompact(day?.totalMs ?: 0L),
                chip = count(day?.sessions?.size ?: 0, "session"),
                icon = Icons.Rounded.Headphones,
                container = scheme.primaryContainer,
                content = scheme.onPrimaryContainer,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            )
            HeroStatCard(
                title = stringResource(R.string.ui_label_tracks_played),
                value = (day?.plays ?: 0).toString(),
                chip = count(day?.tracks ?: 0, "track"),
                icon = Icons.Rounded.MusicNote,
                container = scheme.tertiaryContainer,
                content = scheme.onTertiaryContainer,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            )
        }
    }
    item(key = "hours_title") {
        StatsSectionHeader(
            title = stringResource(R.string.ui_label_listening_hours),
            subtitle = stringResource(R.string.ui_label_when_the_listening_happened_in_four_hour_windows),
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp)
        )
    }
    item(key = "hours") {
        if (day == null || day.totalMs <= 0L) {
            EmptyStatsNote("No listening on this day.", Modifier.padding(horizontal = 16.dp))
        } else {
            ListeningHoursCard(day.windows, day.totalMs, Modifier.padding(horizontal = 16.dp))
        }
    }
    if (day != null && day.sessions.isNotEmpty()) {
        item(key = "sessions_title") {
            StatsSectionHeader(
                title = stringResource(R.string.ui_label_sessions),
                subtitle = stringResource(R.string.ui_label_a_new_session_starts_after_a_30_minute_break),
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp)
            )
        }
        item(key = "sessions") {
            SessionsList(day.sessions, Modifier.padding(horizontal = 16.dp))
        }
    }
    if (day != null && day.topSongs.isNotEmpty()) {
        item(key = "top_songs_title") {
            StatsSectionHeader(
                title = stringResource(R.string.ui_label_top_songs_of_the_day),
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp)
            )
        }
        item(key = "top_songs") {
            val maxMs = day.topSongs.maxOf { it.totalDurationMs }.coerceAtLeast(1L)
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                day.topSongs.forEachIndexed { index, song ->
                    RankedRow(
                        rank = index + 1,
                        title = song.title,
                        subtitle = song.artist,
                        value = formatListeningDurationCompact(song.totalDurationMs),
                        valueSupporting = count(song.playCount, "play"),
                        fraction = song.totalDurationMs.toFloat() / maxMs,
                        shape = groupedShape(index, day.topSongs.size),
                        leading = { ArtCover(song.albumArtUri) }
                    )
                }
            }
        }
    }
}

@Composable
private fun CalendarCard(
    state: DailyLogState,
    onSelectDate: (LocalDate) -> Unit,
    onShowMonth: (java.time.YearMonth) -> Unit,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    val month = state.visibleMonth
    val canGoNext = month.isBefore(java.time.YearMonth.from(state.today))
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(scheme.surfaceContainerLow)
            .padding(horizontal = 14.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            MonthArrow(Icons.Rounded.ChevronLeft, "Previous month", enabled = true) { onShowMonth(month.minusMonths(1)) }
            Text(
                text = month.atDay(1).format(MonthTitle),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onSurface,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f)
            )
            MonthArrow(Icons.Rounded.ChevronRight, "Next month", enabled = canGoNext) { onShowMonth(month.plusMonths(1)) }
        }
        Spacer(Modifier.height(4.dp))
        Row(Modifier.fillMaxWidth()) {
            DayOfWeek.entries.forEach { dow ->
                Text(
                    text = dow.getDisplayName(TextStyle.NARROW, Locale.getDefault()),
                    style = MaterialTheme.typography.labelLarge,
                    color = scheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        val leading = month.atDay(1).dayOfWeek.value - 1
        val cells = leading + month.lengthOfMonth()
        val rows = (cells + 6) / 7
        val goalMs = state.goalMs.coerceAtLeast(1L)
        for (row in 0 until rows) {
            Row(Modifier.fillMaxWidth()) {
                for (col in 0 until 7) {
                    val dayNumber = row * 7 + col - leading + 1
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .aspectRatio(1f)
                            .padding(3.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        if (dayNumber in 1..month.lengthOfMonth()) {
                            val date = month.atDay(dayNumber)
                            val total = state.dayTotals[date] ?: 0L
                            val future = date.isAfter(state.today)
                            val selected = date == state.selectedDate
                            val intensity = if (total > 0L) (0.3f + 0.6f * (total.toFloat() / goalMs).coerceIn(0f, 1f)) else 0f
                            val fill = when {
                                total > 0L -> lerp(scheme.surfaceContainerHighest, scheme.primary, intensity)
                                else -> Color.Transparent
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(CircleShape)
                                    .background(fill)
                                    .then(if (selected) Modifier.border(2.dp, scheme.primary, CircleShape) else Modifier)
                                    .clickable(enabled = !future) { onSelectDate(date) }
                                    .alpha(if (future) 0.35f else 1f),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = dayNumber.toString(),
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = if (date == state.today || selected) FontWeight.Bold else FontWeight.Normal,
                                    color = if (intensity > 0.6f) scheme.onPrimary else scheme.onSurface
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
private fun MonthArrow(icon: ImageVector, description: String, enabled: Boolean, onClick: () -> Unit) {
    FilledIconButton(
        onClick = onClick,
        enabled = enabled,
        colors = IconButtonDefaults.filledIconButtonColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            contentColor = MaterialTheme.colorScheme.onSurface
        )
    ) {
        Icon(icon, contentDescription = description)
    }
}

@Composable
private fun MonthGlance(state: DailyLogState, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val days = state.monthDayCount
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            MetricTile(
                icon = Icons.Rounded.Headphones,
                accent = scheme.primary,
                value = formatListeningDurationCompact(state.monthListeningMs),
                label = "Listening",
                shape = RoundedCornerShape(24.dp, 8.dp, 8.dp, 8.dp),
                modifier = Modifier.weight(1f).fillMaxHeight()
            )
            MetricTile(
                icon = Icons.Rounded.CalendarMonth,
                accent = scheme.onSurfaceVariant,
                value = count(state.monthActiveDays, "day"),
                label = "Active days",
                supporting = "of $days",
                shape = RoundedCornerShape(8.dp, 24.dp, 8.dp, 8.dp),
                modifier = Modifier.weight(1f).fillMaxHeight()
            )
        }
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            MetricTile(
                icon = Icons.Rounded.EmojiEvents,
                accent = scheme.tertiary,
                value = count(state.monthGoalMetDays, "day"),
                label = "Goal met",
                supporting = "of $days",
                shape = RoundedCornerShape(8.dp, 8.dp, 8.dp, 24.dp),
                modifier = Modifier.weight(1f).fillMaxHeight()
            )
            MetricTile(
                icon = Icons.Rounded.Bolt,
                accent = scheme.primary,
                filledIcon = true,
                value = state.bestDay?.format(ShortDate) ?: "--",
                label = "Best day",
                supporting = if (state.bestDayMs > 0L) formatListeningDurationCompact(state.bestDayMs) else null,
                shape = RoundedCornerShape(8.dp, 8.dp, 24.dp, 8.dp),
                modifier = Modifier.weight(1f).fillMaxHeight()
            )
        }
    }
}

@Composable
private fun DailyGoalCard(
    state: DailyLogState,
    onSelectDate: (LocalDate) -> Unit,
    onGoalChange: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    var editing by rememberSaveable { mutableStateOf(false) }
    val total = state.day?.totalMs ?: 0L
    val goalMs = state.goalMs.coerceAtLeast(1L)
    val progress = total.toFloat() / goalMs
    val animated by animateFloatAsState(progress.coerceIn(0f, 1f), spring(stiffness = Spring.StiffnessLow), label = "goal")
    val week = remember(state.selectedDate) { ListeningInsightsViewModel.weekOf(state.selectedDate) }
    val metCount = week.count { (state.dayTotals[it] ?: 0L) >= goalMs }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(scheme.surfaceContainerLow)
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(R.string.ui_label_daily_goal),
                style = MaterialTheme.typography.titleMedium,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            FilledIconButton(
                onClick = { editing = !editing },
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = if (editing) scheme.primary else scheme.surfaceContainerHighest,
                    contentColor = if (editing) scheme.onPrimary else scheme.onSurface
                )
            ) {
                Icon(Icons.Rounded.Tune, contentDescription = stringResource(R.string.ui_label_change_daily_goal))
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            Box(Modifier.size(104.dp), contentAlignment = Alignment.Center) {
                val track = scheme.surfaceContainerHighest
                val fill = scheme.primary
                Canvas(Modifier.fillMaxSize()) {
                    val stroke = 11.dp.toPx()
                    val inset = stroke / 2
                    val arcSize = Size(size.width - stroke, size.height - stroke)
                    drawArc(track, 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
                    if (total > 0L) {
                        drawArc(
                            fill, -90f, (360f * animated).coerceAtLeast(0.5f), false,
                            Offset(inset, inset), arcSize, style = Stroke(stroke, cap = StrokeCap.Round)
                        )
                    }
                }
                Text(
                    text = "${(progress * 100).toInt().coerceAtMost(999)}%",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = scheme.onSurface
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = formatListeningDurationCompact(total),
                    style = ExpTitleTypography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = scheme.onSurface
                )
                Text(
                    text = stringResource(R.string.ui_label_dynamic_of_1_s, formatListeningDurationCompact(goalMs)),
                    style = MaterialTheme.typography.bodyLarge,
                    color = scheme.onSurfaceVariant
                )
                Spacer(Modifier.height(6.dp))
                val met = total >= goalMs
                val remaining = formatListeningDurationCompact(goalMs - total)
                Text(
                    text = when {
                        met -> "Goal met"
                        state.selectedDate == state.today -> "$remaining to go"
                        else -> "$remaining short"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = if (met) scheme.onPrimary else scheme.onSurface,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (met) scheme.primary else scheme.surfaceContainerHighest)
                        .padding(horizontal = 12.dp, vertical = 5.dp)
                )
            }
        }
        Row(Modifier.fillMaxWidth()) {
            week.forEach { date ->
                val selected = date == state.selectedDate
                val met = (state.dayTotals[date] ?: 0L) >= goalMs
                val future = date.isAfter(state.today)
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = date.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault()),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                        color = if (selected) scheme.onSurface else scheme.onSurfaceVariant
                    )
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(if (met) scheme.primary else scheme.surfaceContainerHighest.copy(alpha = 0.6f))
                            .then(if (selected) Modifier.border(2.dp, scheme.onSurface, CircleShape) else Modifier)
                            .clickable(enabled = !future) { onSelectDate(date) }
                            .alpha(if (future) 0.4f else 1f),
                        contentAlignment = Alignment.Center
                    ) {
                        if (met) {
                            Icon(Icons.Rounded.Check, contentDescription = stringResource(R.string.ui_label_goal_met), tint = scheme.onPrimary, modifier = Modifier.size(20.dp))
                        } else {
                            Text(
                                text = date.dayOfMonth.toString(),
                                style = MaterialTheme.typography.labelLarge,
                                color = scheme.onSurface
                            )
                        }
                    }
                }
            }
        }
        Text(
            text = stringResource(R.string.ui_label_dynamic_goal_met_on_1_s_of_7_days, metCount),
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
        AnimatedVisibility(
            visible = editing,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            val options = ListeningInsightsViewModel.GOAL_OPTIONS
            PillToggle(
                options = options.map { formatListeningDurationCompact(TimeUnit.MINUTES.toMillis(it.toLong())) },
                selectedIndex = options.indexOf(state.goalMinutes),
                onSelect = { onGoalChange(options[it]) },
                fillWidth = true,
                height = 44.dp
            )
        }
    }
}

@Composable
private fun ListeningHoursCard(windows: List<Long>, dayTotal: Long, modifier: Modifier = Modifier) {
    val bars = remember(windows) { windows.mapIndexed { i, v -> RhythmBar(WindowLabels[i], v.toDouble()) } }
    val peak = windows.indices.maxByOrNull { windows[it] } ?: 0
    var selected by remember(windows) { mutableIntStateOf(peak) }
    val value = windows.getOrElse(selected) { 0L }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = formatListeningDurationCompact(value),
                    style = ExpTitleTypography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = if (selected == peak) stringResource(R.string.ui_state_peak_1_s, windowRange(selected)) else windowRange(selected),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Text(
                text = "${(value.toDouble() / dayTotal.coerceAtLeast(1L) * 100).roundToInt()}% of the day",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        RhythmBarChart(bars = bars, selectedIndex = selected, onSelect = { selected = it }, chartHeight = 180.dp)
    }
}

@Composable
private fun SessionsList(sessions: List<ListeningInsights.ListeningSession>, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val zone = ZoneId.systemDefault()
    val longest = sessions.maxOf { it.durationMs }.coerceAtLeast(1L)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        sessions.forEachIndexed { index, session ->
            val start = Instant.ofEpochMilli(session.startMillis).atZone(zone)
            val end = Instant.ofEpochMilli(session.endMillis).atZone(zone)
            val icon = when (start.hour) {
                in 5..7, in 17..19 -> Icons.Rounded.WbTwilight
                in 8..16 -> Icons.Rounded.WbSunny
                else -> Icons.Rounded.Bedtime
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(groupedShape(index, sessions.size))
                    .background(scheme.surfaceContainer)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(scheme.surfaceContainerHighest),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(icon, contentDescription = null, tint = scheme.onSurface)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "${start.format(ClockTime)} – ${end.format(ClockTime)}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = scheme.onSurface
                    )
                    Text(
                        text = count(session.trackCount, "track"),
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(4.dp))
                    ShareBar(session.durationMs.toFloat() / longest)
                }
                Text(
                    text = formatListeningDurationCompact(session.durationMs),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = scheme.onSurface
                )
            }
        }
    }
}

// =========================================================================
// Insights
// =========================================================================

private fun periodWord(range: StatsTimeRange, previous: Boolean): String = when (range) {
    StatsTimeRange.DAY -> if (previous) "yesterday" else "today"
    StatsTimeRange.WEEK -> if (previous) "last week" else "this week"
    StatsTimeRange.MONTH -> if (previous) "last month" else "this month"
    StatsTimeRange.YEAR -> if (previous) "last year" else "this year"
    StatsTimeRange.ALL -> if (previous) "before" else "so far"
}

private fun LazyListScope.insights(
    state: InsightsState,
    artistImages: Map<String, String>,
    onRangeSelected: (StatsTimeRange) -> Unit
) {
    val ranges = StatsTimeRange.entries
    item(key = "ranges") {
        PillChipRow(
            options = ranges.map { stringResource(it.displayNameRes()) },
            selectedIndex = ranges.indexOf(state.range),
            onSelect = { onRangeSelected(ranges[it]) },
            outlined = true,
            leadingIconForSelected = Icons.Rounded.History
        )
    }
    val summary = state.summary
    if (summary == null || summary.totalDurationMs <= 0L) {
        item(key = "empty") {
            EmptyStatsNote(
                "No listening ${periodWord(state.range, false)} yet. Play something and check back.",
                Modifier.padding(horizontal = 16.dp)
            )
        }
        return
    }
    state.archetype?.let { archetype ->
        item(key = "archetype") { ArchetypeCard(archetype, Modifier.padding(horizontal = 16.dp)) }
    }
    state.previous?.let { previous ->
        item(key = "compare_title") {
            StatsSectionHeader(
                title = "Compared to ${periodWord(state.range, true)}",
                subtitle = stringResource(R.string.ui_label_measured_over_the_same_stretch_of_time_so_an_unfinished_period_is),
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp)
            )
        }
        item(key = "compare") { ComparisonList(summary, previous, Modifier.padding(horizontal = 16.dp)) }
    }
    item(key = "streaks") {
        val scheme = MaterialTheme.colorScheme
        Row(
            Modifier
                .padding(horizontal = 16.dp)
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            MetricTile(
                icon = Icons.Rounded.LocalFireDepartment,
                accent = scheme.primary,
                value = count(summary.longestStreakDays, "day"),
                label = "Longest streak",
                shape = RoundedCornerShape(24.dp, 8.dp, 8.dp, 24.dp),
                modifier = Modifier.weight(1f).fillMaxHeight()
            )
            MetricTile(
                icon = Icons.Rounded.CalendarMonth,
                accent = scheme.onSurfaceVariant,
                value = count(summary.activeDays, "day"),
                label = "Active days",
                shape = RoundedCornerShape(8.dp, 24.dp, 24.dp, 8.dp),
                modifier = Modifier.weight(1f).fillMaxHeight()
            )
        }
    }
    item(key = "when_title") {
        StatsSectionHeader(
            title = stringResource(R.string.ui_label_when_you_listen),
            subtitle = stringResource(R.string.ui_label_weekday_by_time_of_day_across_this_range),
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp)
        )
    }
    item(key = "heatmap") { HeatmapCard(state, Modifier.padding(horizontal = 16.dp)) }
    if (state.range != StatsTimeRange.ALL) {
        item(key = "discovery_title") {
            StatsSectionHeader(
                title = stringResource(R.string.ui_label_discovery),
                subtitle = "Tracks you played for the first time ${periodWord(state.range, false)}.",
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp)
            )
        }
        item(key = "discovery") { DiscoveryCard(state, summary, Modifier.padding(horizontal = 16.dp)) }
    }
    val total = summary.totalDurationMs.coerceAtLeast(1L)
    fun share(ms: Long) = "${(ms.toDouble() / total * 100).roundToInt()}% of listening"
    if (summary.topGenres.isNotEmpty()) {
        item(key = "genres_title") {
            StatsSectionHeader(
                title = stringResource(R.string.ui_label_top_genres),
                subtitle = stringResource(R.string.ui_label_ranked_by_their_share_of_your_listening_time),
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp)
            )
        }
        item(key = "genres") {
            RankedColumn(summary.topGenres.size) { index, shape ->
                val genre = summary.topGenres[index]
                RankedRow(
                    rank = index + 1, title = genre.genre, subtitle = count(genre.playCount, "play"),
                    value = formatListeningDurationCompact(genre.totalDurationMs), valueSupporting = share(genre.totalDurationMs),
                    fraction = genre.totalDurationMs.toFloat() / total, shape = shape,
                    leading = { GenreBubble(genre.genre) }
                )
            }
        }
    }
    if (summary.topArtists.isNotEmpty()) {
        item(key = "artists_title") {
            StatsSectionHeader("Top artists", Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp))
        }
        item(key = "artists") {
            RankedColumn(summary.topArtists.size) { index, shape ->
                val artist = summary.topArtists[index]
                RankedRow(
                    rank = index + 1, title = artist.artist, subtitle = count(artist.playCount, "play"),
                    value = formatListeningDurationCompact(artist.totalDurationMs), valueSupporting = share(artist.totalDurationMs),
                    fraction = artist.totalDurationMs.toFloat() / total, shape = shape,
                    leading = { ArtistBubble(artist.artist, artistImages[artist.artist.trim().lowercase()]) }
                )
            }
        }
    }
    if (summary.topAlbums.isNotEmpty()) {
        item(key = "albums_title") {
            StatsSectionHeader("Top albums", Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp))
        }
        item(key = "albums") {
            RankedColumn(summary.topAlbums.size) { index, shape ->
                val album = summary.topAlbums[index]
                RankedRow(
                    rank = index + 1, title = album.album, subtitle = count(album.playCount, "play"),
                    value = formatListeningDurationCompact(album.totalDurationMs), valueSupporting = share(album.totalDurationMs),
                    fraction = album.totalDurationMs.toFloat() / total, shape = shape,
                    leading = { ArtCover(album.albumArtUri) }
                )
            }
        }
    }
}

@Composable
private fun RankedColumn(size: Int, row: @Composable (Int, androidx.compose.ui.graphics.Shape) -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        repeat(size) { index -> row(index, groupedShape(index, size)) }
    }
}

@Composable
private fun ArchetypeCard(archetype: Archetype, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val (title, body, icon) = when (archetype) {
        Archetype.Explorer -> Triple(
            "The Sonic Explorer",
            "You chase new sounds. Most of what you play is different from the last thing you heard.",
            Icons.AutoMirrored.Rounded.TrendingUp
        )
        Archetype.Repeater -> Triple(
            "The Loyal Repeater",
            "When a song clicks, you stay with it. Your favourite gets more time than anything else.",
            Icons.Rounded.Repeat
        )
        Archetype.NightOwl -> Triple(
            "The Night Owl",
            "Your music comes alive after dark. Late hours are when you press play the most.",
            Icons.Rounded.Bedtime
        )
        Archetype.EarlyRiser -> Triple(
            "The Early Riser",
            "You start the day with sound. Mornings are your favourite time to listen.",
            Icons.Rounded.WbSunny
        )
        Archetype.Balanced -> Triple(
            "The Balanced Listener",
            "A steady habit: music fills the right moments without taking over your day.",
            Icons.Rounded.Star
        )
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(scheme.tertiaryContainer)
            .padding(20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(CircleShape)
                .background(scheme.onTertiaryContainer.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = scheme.onTertiaryContainer, modifier = Modifier.size(28.dp))
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = stringResource(R.string.ui_label_listener_archetype),
                style = MaterialTheme.typography.labelSmall,
                letterSpacing = 1.sp,
                color = scheme.onTertiaryContainer.copy(alpha = 0.8f)
            )
            Text(
                text = title,
                style = ExpTitleTypography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = scheme.onTertiaryContainer
            )
            Text(text = body, style = MaterialTheme.typography.bodyMedium, color = scheme.onTertiaryContainer.copy(alpha = 0.9f))
        }
    }
}

@Composable
private fun ComparisonList(current: PlaybackStatsSummary, previous: PlaybackStatsSummary, modifier: Modifier = Modifier) {
    val rows = listOf(
        Triple("Listening", current.totalDurationMs.toDouble(), previous.totalDurationMs.toDouble()),
        Triple("Plays", current.totalPlayCount.toDouble(), previous.totalPlayCount.toDouble()),
        Triple("Active days", current.activeDays.toDouble(), previous.activeDays.toDouble())
    )
    fun format(label: String, value: Double) = when (label) {
        "Listening" -> formatListeningDurationCompact(value.toLong())
        "Active days" -> count(value.toInt(), "day")
        else -> value.toInt().toString()
    }
    val scheme = MaterialTheme.colorScheme
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        rows.forEachIndexed { index, (label, now, before) ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(groupedShape(index, rows.size))
                    .background(scheme.surfaceContainer)
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(label, style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
                    Text(
                        text = format(label, now),
                        style = ExpTitleTypography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = scheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.ui_label_dynamic_was_1_s, format(label, before)),
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant
                    )
                }
                DeltaChip(now, before)
            }
        }
    }
}

@Composable
private fun DeltaChip(now: Double, before: Double) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(scheme.surfaceContainerHighest)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        when {
            before <= 0.0 && now <= 0.0 -> Text("—", style = MaterialTheme.typography.labelLarge, color = scheme.onSurface)
            before <= 0.0 -> Text(stringResource(R.string.ui_label_new), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = scheme.onSurface)
            else -> {
                val change = ((now - before) / before * 100).roundToInt()
                val up = change >= 0
                Icon(
                    imageVector = if (up) Icons.Rounded.ArrowUpward else Icons.Rounded.ArrowDownward,
                    contentDescription = null,
                    tint = if (up) scheme.primary else scheme.onSurface,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = if (up) "+$change%" else "-${abs(change)}%",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurface
                )
            }
        }
    }
}

@Composable
private fun HeatmapCard(state: InsightsState, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val grid = state.heatmap
    val max = grid.flatten().maxOrNull()?.takeIf { it > 0L } ?: 1L
    var peakRow = -1
    var peakCol = -1
    grid.forEachIndexed { r, row -> row.forEachIndexed { c, v -> if (v == max && peakRow < 0 && v > 0L) { peakRow = r; peakCol = c } } }
    val levels = listOf(
        scheme.surfaceContainerHighest,
        lerp(scheme.surfaceContainerHighest, scheme.primary, 0.3f),
        lerp(scheme.surfaceContainerHighest, scheme.primary, 0.55f),
        lerp(scheme.surfaceContainerHighest, scheme.primary, 0.8f),
        scheme.primary
    )
    fun levelOf(v: Long): Int = when {
        v <= 0L -> 0
        v == max -> 4
        else -> (1 + (v.toDouble() / max * 3).toInt()).coerceIn(1, 3)
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(scheme.surfaceContainerLow)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.width(22.dp))
            WindowLabels.forEach { label ->
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = scheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        DayOfWeek.entries.forEachIndexed { r, dow ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = dow.getDisplayName(TextStyle.NARROW, Locale.getDefault()),
                    style = MaterialTheme.typography.labelMedium,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.width(22.dp)
                )
                for (c in 0 until ListeningInsights.WINDOW_COUNT) {
                    val v = grid.getOrNull(r)?.getOrNull(c) ?: 0L
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .padding(3.dp)
                            .height(30.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(levels[levelOf(v)]),
                        contentAlignment = Alignment.Center
                    ) {
                        if (r == peakRow && c == peakCol) PeakSeal(tint = scheme.onPrimary, size = 18.dp)
                    }
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(stringResource(R.string.ui_label_less), style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
            levels.drop(1).forEach {
                Box(
                    Modifier
                        .padding(horizontal = 2.dp)
                        .size(12.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(it)
                )
            }
            Text(stringResource(R.string.ui_label_more), style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(4.dp))
        Row(
            Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            HighlightChip(
                label = "Favorite day",
                value = state.favoriteDay?.getDisplayName(TextStyle.FULL, Locale.getDefault()) ?: "--",
                container = scheme.primaryContainer,
                content = scheme.onPrimaryContainer,
                modifier = Modifier.weight(1f).fillMaxHeight()
            )
            HighlightChip(
                label = "Peak window",
                value = state.peakWindow?.let(::windowRange) ?: "--",
                container = scheme.surfaceContainerHighest,
                content = scheme.onSurface,
                modifier = Modifier.weight(1f).fillMaxHeight()
            )
        }
    }
}

@Composable
private fun HighlightChip(label: String, value: String, container: Color, content: Color, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .background(container)
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = content.copy(alpha = 0.85f))
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = content,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun DiscoveryCard(state: InsightsState, summary: PlaybackStatsSummary, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val unique = summary.uniqueSongs.coerceAtLeast(1)
    val newCount = state.newTracks
    val familiar = (summary.uniqueSongs - newCount).coerceAtLeast(0)
    val share = newCount.toFloat() / unique
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(scheme.surfaceContainerLow)
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "${count(newCount, "new track")}",
                style = ExpTitleTypography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = scheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            Text("${(share * 100).roundToInt()}%", style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
        }
        ShareBar(fraction = share, color = scheme.tertiary, track = scheme.primary.copy(alpha = 0.85f), height = 20.dp)
        LegendRow("New to you", count(newCount, "track"), scheme.tertiary)
        LegendRow("Familiar", count(familiar, "track"), scheme.primary)
        state.bestNewFind?.let { song ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(scheme.tertiaryContainer)
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ArtCover(song.albumArtUri, size = 52.dp)
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.ui_label_best_new_find), style = MaterialTheme.typography.labelLarge, color = scheme.onTertiaryContainer.copy(alpha = 0.8f))
                    Text(
                        text = song.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = scheme.onTertiaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = song.artist,
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onTertiaryContainer.copy(alpha = 0.8f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = count(song.playCount, "play"),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = scheme.onTertiaryContainer
                )
            }
        }
    }
}

@Composable
private fun LegendRow(label: String, value: String, color: Color) {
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
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier
                .padding(start = 12.dp)
                .weight(1f)
        )
        Text(value, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
    }
}
