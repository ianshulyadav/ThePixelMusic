@file:OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class,
    ExperimentalLayoutApi::class,
)

package com.unshoo.pixelmusic.presentation.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.BubbleChart
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LibraryAdd
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.ViewCarousel
import androidx.compose.material.icons.rounded.WavingHand
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.unshoo.pixelmusic.R
import com.unshoo.pixelmusic.data.preferences.CollagePattern
import com.unshoo.pixelmusic.data.preferences.HomeLayoutConfig
import com.unshoo.pixelmusic.data.preferences.HomeLayoutPreferences
import com.unshoo.pixelmusic.data.preferences.HomeSectionId
import com.unshoo.pixelmusic.data.preferences.MostListenedKind
import com.unshoo.pixelmusic.data.preferences.MostListenedRange
import com.unshoo.pixelmusic.data.preferences.QuickPicks
import com.unshoo.pixelmusic.data.preferences.QuickPicksDisplayMode
import com.unshoo.pixelmusic.data.preferences.YourMixStyle
import com.unshoo.pixelmusic.presentation.components.MiniPlayerHeight
import com.unshoo.pixelmusic.presentation.viewmodel.SettingsUiState
import com.unshoo.pixelmusic.presentation.viewmodel.SettingsViewModel
import com.unshoo.pixelmusic.ui.theme.GoogleSansRounded
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

@Composable
fun homeSectionLabel(section: HomeSectionId): String = stringResource(
    when (section) {
        HomeSectionId.QUICK_PICKS -> R.string.home_section_quick_picks
        HomeSectionId.YOUR_MIX -> R.string.home_section_your_mix
        HomeSectionId.DAILY_MIX -> R.string.home_section_daily_mix
        HomeSectionId.RECENTLY_PLAYED -> R.string.home_section_recently_played
        HomeSectionId.RECENTLY_ADDED -> R.string.home_section_recently_added
        HomeSectionId.MOST_LISTENED -> R.string.home_section_most_listened
        HomeSectionId.WRAPPED -> R.string.wrapped_hub_title
        HomeSectionId.LISTENING_STATS -> R.string.home_section_listening_stats
        HomeSectionId.QUEUE_HISTORY -> R.string.home_queue_history_title
    }
)

fun homeSectionIcon(section: HomeSectionId): ImageVector = when (section) {
    HomeSectionId.QUICK_PICKS -> Icons.Rounded.Bolt
    HomeSectionId.YOUR_MIX -> Icons.Rounded.Shuffle
    HomeSectionId.DAILY_MIX -> Icons.Rounded.AutoAwesome
    HomeSectionId.RECENTLY_PLAYED -> Icons.Rounded.History
    HomeSectionId.RECENTLY_ADDED -> Icons.Rounded.LibraryAdd
    HomeSectionId.MOST_LISTENED -> Icons.Rounded.Album
    HomeSectionId.WRAPPED -> Icons.Rounded.AutoAwesome
    HomeSectionId.LISTENING_STATS -> Icons.Rounded.BarChart
    HomeSectionId.QUEUE_HISTORY -> Icons.AutoMirrored.Rounded.QueueMusic
}

@Composable
private fun homeSectionShape(section: HomeSectionId): Shape = when (section) {
    HomeSectionId.QUICK_PICKS -> MaterialShapes.SoftBurst.toShape()
    HomeSectionId.YOUR_MIX -> MaterialShapes.Clover4Leaf.toShape()
    HomeSectionId.DAILY_MIX -> MaterialShapes.Cookie9Sided.toShape()
    HomeSectionId.RECENTLY_PLAYED -> MaterialShapes.Cookie6Sided.toShape()
    HomeSectionId.RECENTLY_ADDED -> MaterialShapes.Cookie12Sided.toShape()
    HomeSectionId.MOST_LISTENED -> MaterialShapes.Flower.toShape()
    HomeSectionId.WRAPPED -> MaterialShapes.Flower.toShape()
    HomeSectionId.LISTENING_STATS -> MaterialShapes.Cookie4Sided.toShape()
    HomeSectionId.QUEUE_HISTORY -> MaterialShapes.Pill.toShape()
}

private fun HomeSectionId.hasOptions(): Boolean =
    this == HomeSectionId.MOST_LISTENED || this == HomeSectionId.DAILY_MIX ||
        this == HomeSectionId.QUICK_PICKS || this == HomeSectionId.YOUR_MIX

private fun HomeSectionId.optionsKey(): String = "opt_" + storageKey

private fun groupedShape(index: Int, count: Int, outer: Dp = 24.dp, inner: Dp = 8.dp): Shape = when {
    count <= 1 -> RoundedCornerShape(outer)
    index == 0 -> RoundedCornerShape(topStart = outer, topEnd = outer, bottomStart = inner, bottomEnd = inner)
    index == count - 1 -> RoundedCornerShape(topStart = inner, topEnd = inner, bottomStart = outer, bottomEnd = outer)
    else -> RoundedCornerShape(inner)
}

@Composable
fun CustomizeHomeScreen(
    onBackClick: () -> Unit,
    onRegenerateDailyMix: () -> Unit,
    settingsViewModel: SettingsViewModel = hiltViewModel()
) {
    val settingsState by settingsViewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val stored by remember(context) { HomeLayoutPreferences.configFlow(context) }
        .collectAsStateWithLifecycle(initialValue = null)

    var sections by remember { mutableStateOf<List<HomeSectionId>?>(null) }
    LaunchedEffect(stored) {
        if (sections == null && stored != null) sections = stored!!.sections
    }
    var selectedTab by remember { mutableIntStateOf(0) }
    var focusedOptions by remember { mutableStateOf<HomeSectionId?>(null) }
    val config = stored ?: HomeLayoutConfig()
    val current = sections ?: config.sections

    fun persist(list: List<HomeSectionId>) {
        sections = list
        scope.launch { HomeLayoutPreferences.setSections(context, list) }
    }

    val listState = rememberLazyListState()
    val reorderState = rememberReorderableLazyListState(lazyListState = listState) { from, to ->
        val keys = current.map { it.storageKey }
        val fromIdx = keys.indexOf(from.key as? String)
        val toIdx = keys.indexOf(to.key as? String)
        if (fromIdx >= 0 && toIdx >= 0) {
            sections = current.toMutableList().apply { add(toIdx, removeAt(fromIdx)) }
            haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
        }
    }

    val navBarInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bottomDockClearance = navBarInset + MiniPlayerHeight + 92.dp

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
    ) {
        // Expressive top header (zero elevation, clean circular icon buttons)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilledTonalIconButton(
                onClick = onBackClick,
                modifier = Modifier.size(44.dp),
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurface
                )
            ) {
                Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.ui_label_close))
            }
            Text(
                text = stringResource(R.string.customize_home_title),
                style = MaterialTheme.typography.headlineSmall,
                fontFamily = GoogleSansRounded,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            FilledTonalIconButton(
                onClick = {
                    sections = HomeSectionId.DEFAULT_ORDER
                    scope.launch { HomeLayoutPreferences.reset(context) }
                },
                modifier = Modifier.size(44.dp),
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                )
            ) {
                Icon(Icons.Rounded.RestartAlt, contentDescription = "Reset")
            }
        }

        // Official Material 3 Expressive connected ToggleButton group tabs
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)
        ) {
            val tabItems = listOf(
                Triple(0, stringResource(R.string.customize_home_tab_items), Icons.Rounded.Dashboard),
                Triple(1, stringResource(R.string.customize_home_tab_options), Icons.Rounded.Tune),
            )
            tabItems.forEachIndexed { idx, (tabId, label, icon) ->
                val isSelected = selectedTab == tabId
                ToggleButton(
                    checked = isSelected,
                    onCheckedChange = { selectedTab = tabId },
                    shapes = if (idx == 0) ButtonGroupDefaults.connectedLeadingButtonShapes()
                    else ButtonGroupDefaults.connectedTrailingButtonShapes(),
                    colors = ToggleButtonDefaults.toggleButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        checkedContainerColor = MaterialTheme.colorScheme.primary,
                        checkedContentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .semantics { role = Role.Tab }
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = label,
                        fontFamily = GoogleSansRounded,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                }
            }
        }

        Spacer(Modifier.height(6.dp))

        // Main content area
        AnimatedContent(
            targetState = selectedTab,
            transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
            modifier = Modifier.weight(1f),
            label = "customizeHomeTab"
        ) { tab ->
            if (tab == 0) {
                val hidden = HomeSectionId.entries.filter { it !in current }
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 10.dp,
                        bottom = bottomDockClearance
                    ),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    item(key = "header_on_home") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 6.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.customize_home_on_home),
                                style = MaterialTheme.typography.titleSmall,
                                fontFamily = GoogleSansRounded,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f)
                            )
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                tonalElevation = 0.dp,
                                shadowElevation = 0.dp,
                            ) {
                                Text(
                                    text = current.size.toString(),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontFamily = GoogleSansRounded,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }

                    itemsIndexed(current, key = { _, section -> section.storageKey }) { idx, section ->
                        ReorderableItem(reorderState, key = section.storageKey) { isDragging ->
                            val rowColor by animateColorAsState(
                                if (isDragging) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surfaceContainer,
                                label = "dragColor"
                            )
                            val rowShape = if (isDragging) RoundedCornerShape(24.dp)
                            else groupedShape(idx, current.size)

                            SectionRow(
                                section = section,
                                container = rowColor,
                                shape = rowShape,
                                dragHandle = {
                                    Box(
                                        modifier = Modifier
                                            .draggableHandle(
                                                onDragStarted = { haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate) },
                                                onDragStopped = { sections?.let { persist(it) } }
                                            )
                                            .size(40.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            Icons.Rounded.DragIndicator,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                },
                                trailing = {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        if (section.hasOptions()) {
                                            IconButton(
                                                onClick = {
                                                    focusedOptions = section
                                                    selectedTab = 1
                                                },
                                                modifier = Modifier.size(40.dp)
                                            ) {
                                                Icon(
                                                    Icons.Rounded.Settings,
                                                    contentDescription = stringResource(R.string.customize_home_tab_options),
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                        }
                                        Box(
                                            modifier = Modifier
                                                .size(38.dp)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                                .clickable { persist(current - section) },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                Icons.Rounded.Remove,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                }
                            )
                        }
                    }

                    if (hidden.isNotEmpty()) {
                        item(key = "header_add") {
                            Text(
                                text = stringResource(R.string.customize_home_add_section),
                                style = MaterialTheme.typography.titleSmall,
                                fontFamily = GoogleSansRounded,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(start = 6.dp, top = 20.dp, bottom = 8.dp)
                            )
                        }
                        itemsIndexed(hidden, key = { _, section -> "add_" + section.storageKey }) { idx, section ->
                            SectionRow(
                                section = section,
                                container = MaterialTheme.colorScheme.surfaceContainerLow,
                                shape = groupedShape(idx, hidden.size),
                                dragHandle = { Spacer(Modifier.width(4.dp)) },
                                trailing = {
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.primaryContainer)
                                            .clickable { persist(current + section) },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            Icons.Rounded.Add,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            )
                        }
                    }
                }
            } else {
                HomeOptionsTab(
                    config = config,
                    settingsState = settingsState,
                    focusedSection = focusedOptions,
                    bottomPadding = bottomDockClearance,
                    onRangeChange = { scope.launch { HomeLayoutPreferences.setMostListenedRange(context, it) } },
                    onKindChange = { scope.launch { HomeLayoutPreferences.setMostListenedKind(context, it) } },
                    onRegenerateDailyMix = onRegenerateDailyMix,
                    onShowGreetingChange = { scope.launch { HomeLayoutPreferences.setShowGreeting(context, it) } },
                    onCustomGreetingChange = { scope.launch { HomeLayoutPreferences.setCustomGreeting(context, it) } },
                    onQuickPicksModeChange = settingsViewModel::setQuickPicksDisplayMode,
                    onQuickPicksSourceChange = settingsViewModel::setDiscover,
                    onMixStyleChange = { scope.launch { HomeLayoutPreferences.setYourMixStyle(context, it) } },
                    onCollageEnabledChange = settingsViewModel::setCollageEnabled,
                    onCollagePatternChange = settingsViewModel::setCollagePattern,
                    onCollageAutoRotateChange = settingsViewModel::setCollageAutoRotate,
                    onDoneClick = {
                        sections?.let { persist(it) }
                        onBackClick()
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}

@Composable
private fun SectionRow(
    section: HomeSectionId,
    container: Color,
    shape: Shape,
    dragHandle: @Composable () -> Unit,
    trailing: @Composable () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(container)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        dragHandle()
        Spacer(Modifier.width(12.dp))
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(homeSectionShape(section))
                .background(MaterialTheme.colorScheme.primary),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                homeSectionIcon(section),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(22.dp)
            )
        }
        Spacer(Modifier.width(14.dp))
        Text(
            text = homeSectionLabel(section),
            style = MaterialTheme.typography.titleMedium,
            fontFamily = GoogleSansRounded,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        trailing()
    }
}

@Composable
private fun HomeOptionsTab(
    config: HomeLayoutConfig,
    settingsState: SettingsUiState,
    focusedSection: HomeSectionId?,
    bottomPadding: Dp,
    onRangeChange: (MostListenedRange) -> Unit,
    onKindChange: (MostListenedKind) -> Unit,
    onRegenerateDailyMix: () -> Unit,
    onShowGreetingChange: (Boolean) -> Unit,
    onCustomGreetingChange: (String) -> Unit,
    onQuickPicksModeChange: (QuickPicksDisplayMode) -> Unit,
    onQuickPicksSourceChange: (QuickPicks) -> Unit,
    onMixStyleChange: (YourMixStyle) -> Unit,
    onCollageEnabledChange: (Boolean) -> Unit,
    onCollagePatternChange: (CollagePattern) -> Unit,
    onCollageAutoRotateChange: (Boolean) -> Unit,
    onDoneClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val optionsListState = rememberLazyListState()
    val cardKeys = listOf(
        "opt_greeting",
        HomeSectionId.QUICK_PICKS.optionsKey(),
        HomeSectionId.YOUR_MIX.optionsKey(),
        HomeSectionId.MOST_LISTENED.optionsKey(),
        HomeSectionId.DAILY_MIX.optionsKey()
    )
    LaunchedEffect(focusedSection) {
        val index = focusedSection?.let { cardKeys.indexOf(it.optionsKey()) } ?: -1
        if (index >= 0) optionsListState.animateScrollToItem(index)
    }

    LazyColumn(
        state = optionsListState,
        modifier = modifier,
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = bottomPadding),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(key = "opt_greeting") {
            OptionsCard(
                title = stringResource(R.string.customize_home_greeting),
                icon = Icons.Rounded.WavingHand,
                iconShape = MaterialShapes.Cookie9Sided.toShape(),
            ) {
                ToggleRow(
                    title = stringResource(R.string.customize_home_greeting_show),
                    subtitle = stringResource(R.string.customize_home_greeting_show_desc),
                    checked = config.showGreeting,
                    onCheckedChange = onShowGreetingChange
                )
                AnimatedVisibility(
                    visible = config.showGreeting,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    var text by remember(config.customGreeting) { mutableStateOf(config.customGreeting) }
                    OutlinedTextField(
                        value = text,
                        onValueChange = {
                            text = it.take(80)
                            onCustomGreetingChange(text)
                        },
                        label = { Text(stringResource(R.string.customize_home_greeting_custom)) },
                        placeholder = { Text(stringResource(R.string.customize_home_greeting_custom_hint)) },
                        supportingText = { Text(stringResource(R.string.customize_home_greeting_custom_desc)) },
                        singleLine = true,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        item(key = HomeSectionId.QUICK_PICKS.optionsKey()) {
            OptionsCard(
                title = homeSectionLabel(HomeSectionId.QUICK_PICKS),
                icon = homeSectionIcon(HomeSectionId.QUICK_PICKS),
                iconShape = homeSectionShape(HomeSectionId.QUICK_PICKS),
                highlighted = focusedSection == HomeSectionId.QUICK_PICKS
            ) {
                OptionLabel(stringResource(R.string.settings_quick_picks_mode_title))
                // Full-width visual layout picker rows — zero label truncation.
                val modes = listOf(
                    Triple(QuickPicksDisplayMode.M3_MULTI_BROWSE, stringResource(R.string.settings_quick_picks_mode_multi_browse), "Dynamic asymmetric carousel"),
                    Triple(QuickPicksDisplayMode.M3_HERO, stringResource(R.string.settings_quick_picks_mode_hero), "Large featured card with peeking next"),
                    Triple(QuickPicksDisplayMode.CARD, stringResource(R.string.settings_quick_picks_mode_square), "Compact square album grid"),
                    Triple(QuickPicksDisplayMode.PICK_CARDS, stringResource(R.string.settings_quick_picks_mode_classic), "Rich editorial pick cards"),
                    Triple(QuickPicksDisplayMode.CARD_CLASSIC, stringResource(R.string.settings_quick_picks_mode_legacy), "Classic horizontal row"),
                    Triple(QuickPicksDisplayMode.UNCONTAINED, stringResource(R.string.settings_quick_picks_mode_uncontained), "Edge-to-edge scrolling artwork"),
                    Triple(QuickPicksDisplayMode.LIST, stringResource(R.string.settings_quick_picks_mode_list), "Vertical stacked song rows"),
                )
                Column(
                    modifier = Modifier.fillMaxWidth().selectableGroup(),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    modes.forEachIndexed { idx, (mode, label, desc) ->
                        val active = settingsState.quickPicksDisplayMode == mode
                        LayoutOptionRow(
                            mode = mode,
                            title = label,
                            subtitle = desc,
                            selected = active,
                            shape = groupedShape(idx, modes.size, outer = 20.dp, inner = 6.dp),
                            onClick = { onQuickPicksModeChange(mode) }
                        )
                    }
                }

                Spacer(Modifier.height(4.dp))
                OptionLabel(stringResource(R.string.settings_set_quick_picks_title))
                // Stacked/adaptive connected ToggleButton group so "Quick Picks (Discover)" never clips
                val sourceOptions = listOf(
                    QuickPicks.QUICK_PICKS to stringResource(R.string.customize_home_quick_picks_discover),
                    QuickPicks.LAST_LISTEN to stringResource(R.string.customize_home_quick_picks_last_listen),
                )
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    sourceOptions.forEachIndexed { idx, (value, label) ->
                        val active = settingsState.discover == value
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(groupedShape(idx, sourceOptions.size, outer = 20.dp, inner = 6.dp))
                                .selectable(active, role = Role.RadioButton) { onQuickPicksSourceChange(value) },
                            shape = groupedShape(idx, sourceOptions.size, outer = 20.dp, inner = 6.dp),
                            color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                            tonalElevation = 0.dp,
                            shadowElevation = 0.dp,
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(
                                    text = label,
                                    fontFamily = GoogleSansRounded,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                    color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f)
                                )
                                if (active) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        item(key = HomeSectionId.YOUR_MIX.optionsKey()) {
            OptionsCard(
                title = homeSectionLabel(HomeSectionId.YOUR_MIX),
                icon = homeSectionIcon(HomeSectionId.YOUR_MIX),
                iconShape = homeSectionShape(HomeSectionId.YOUR_MIX),
                highlighted = focusedSection == HomeSectionId.YOUR_MIX
            ) {
                OptionLabel(stringResource(R.string.home_mix_layout))
                YourMixStylePicker(config.yourMixStyle, onMixStyleChange)
                if (config.yourMixStyle == YourMixStyle.CLASSIC) {
                    ToggleRow(
                        title = stringResource(R.string.setcat_show_collage_title),
                        subtitle = stringResource(R.string.setcat_show_collage_subtitle),
                        checked = settingsState.collageEnabled,
                        onCheckedChange = onCollageEnabledChange
                    )
                    AnimatedVisibility(
                        visible = settingsState.collageEnabled,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut()
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            OptionLabel(stringResource(R.string.setcat_collage_pattern_label))
                            FlowChipGroup(
                                options = CollagePattern.entries.map { it to it.label },
                                selected = settingsState.collagePattern,
                                onSelect = onCollagePatternChange
                            )
                            ToggleRow(
                                title = stringResource(R.string.setcat_auto_rotate_patterns_title),
                                subtitle = stringResource(R.string.setcat_auto_rotate_patterns_subtitle),
                                checked = settingsState.collageAutoRotate,
                                onCheckedChange = onCollageAutoRotateChange
                            )
                        }
                    }
                }
            }
        }

        item(key = HomeSectionId.MOST_LISTENED.optionsKey()) {
            OptionsCard(
                title = homeSectionLabel(HomeSectionId.MOST_LISTENED),
                icon = homeSectionIcon(HomeSectionId.MOST_LISTENED),
                iconShape = homeSectionShape(HomeSectionId.MOST_LISTENED),
                highlighted = focusedSection == HomeSectionId.MOST_LISTENED
            ) {
                OptionLabel(stringResource(R.string.customize_home_most_listened_range))
                FlowChipGroup(
                    options = listOf(
                        MostListenedRange.TODAY to stringResource(R.string.customize_home_range_today),
                        MostListenedRange.WEEK to stringResource(R.string.customize_home_range_week),
                        MostListenedRange.MONTH to stringResource(R.string.customize_home_range_month),
                        MostListenedRange.YEAR to stringResource(R.string.customize_home_range_year),
                        MostListenedRange.ALL_TIME to stringResource(R.string.customize_home_range_all)
                    ),
                    selected = config.mostListenedRange,
                    onSelect = onRangeChange
                )
                Spacer(Modifier.height(4.dp))
                OptionLabel(stringResource(R.string.customize_home_most_listened_kind))
                ConnectedButtonRow(
                    options = listOf(
                        MostListenedKind.SONGS to stringResource(R.string.customize_home_kind_songs),
                        MostListenedKind.ALBUMS to stringResource(R.string.customize_home_kind_albums),
                        MostListenedKind.ARTISTS to stringResource(R.string.customize_home_kind_artists)
                    ),
                    selected = config.mostListenedKind,
                    onSelect = onKindChange
                )
            }
        }

        item(key = HomeSectionId.DAILY_MIX.optionsKey()) {
            OptionsCard(
                title = homeSectionLabel(HomeSectionId.DAILY_MIX),
                icon = homeSectionIcon(HomeSectionId.DAILY_MIX),
                iconShape = homeSectionShape(HomeSectionId.DAILY_MIX),
                highlighted = focusedSection == HomeSectionId.DAILY_MIX
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .clickable(onClick = onRegenerateDailyMix),
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    tonalElevation = 0.dp,
                    shadowElevation = 0.dp,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.customize_home_daily_mix_regenerate),
                                fontFamily = GoogleSansRounded,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(R.string.customize_home_daily_mix_regenerate_desc),
                                fontFamily = GoogleSansRounded,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(MaterialShapes.Cookie12Sided.toShape())
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Rounded.RestartAlt,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }

        item(key = "opt_done_footer") {
            Button(
                onClick = onDoneClick,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp)
                    .height(54.dp)
            ) {
                Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.customize_home_done),
                    fontFamily = GoogleSansRounded,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleSmall
                )
            }
        }
    }
}

@Composable
private fun LayoutOptionRow(
    mode: QuickPicksDisplayMode,
    title: String,
    subtitle: String,
    selected: Boolean,
    shape: Shape,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val container by animateColorAsState(
        if (selected) colors.primaryContainer else colors.surfaceContainerHigh,
        animationSpec = tween(180),
        label = "layoutRowBg"
    )
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .selectable(selected, role = Role.RadioButton, onClick = onClick),
        shape = shape,
        color = container,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            QuickPicksMiniSchematic(mode = mode, active = selected)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontFamily = GoogleSansRounded,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                    color = if (selected) colors.onPrimaryContainer else colors.onSurface,
                    maxLines = 2,
                )
                Text(
                    text = subtitle,
                    fontFamily = GoogleSansRounded,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (selected) colors.onPrimaryContainer.copy(alpha = 0.78f) else colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(if (selected) colors.primary else colors.surfaceContainerHighest),
                contentAlignment = Alignment.Center
            ) {
                if (selected) {
                    Icon(
                        Icons.Rounded.Check,
                        contentDescription = null,
                        tint = colors.onPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickPicksMiniSchematic(mode: QuickPicksDisplayMode, active: Boolean) {
    val colors = MaterialTheme.colorScheme
    val frame = if (active) colors.surface.copy(alpha = 0.72f) else colors.surfaceContainerHighest
    val block = if (active) colors.primary else colors.onSurfaceVariant.copy(alpha = 0.45f)
    val dim = block.copy(alpha = 0.45f)

    Row(
        modifier = Modifier
            .size(width = 56.dp, height = 38.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(frame)
            .padding(5.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        when (mode) {
            QuickPicksDisplayMode.M3_MULTI_BROWSE -> {
                Box(Modifier.weight(1.4f).height(28.dp).clip(RoundedCornerShape(6.dp)).background(block))
                Box(Modifier.weight(0.9f).height(28.dp).clip(RoundedCornerShape(6.dp)).background(dim))
                Box(Modifier.weight(0.45f).height(28.dp).clip(RoundedCornerShape(4.dp)).background(dim.copy(alpha = 0.35f)))
            }
            QuickPicksDisplayMode.M3_HERO -> {
                Box(Modifier.weight(1.8f).height(28.dp).clip(RoundedCornerShape(7.dp)).background(block))
                Box(Modifier.weight(0.55f).height(28.dp).clip(RoundedCornerShape(5.dp)).background(dim))
            }
            QuickPicksDisplayMode.CARD -> {
                repeat(3) { i ->
                    Box(
                        Modifier.weight(1f).height(22.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(if (i == 0) block else dim)
                    )
                }
            }
            QuickPicksDisplayMode.PICK_CARDS -> {
                repeat(2) { i ->
                    Box(
                        Modifier.weight(1f).height(28.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (i == 0) block else dim)
                    )
                }
            }
            QuickPicksDisplayMode.CARD_CLASSIC -> {
                repeat(2) { i ->
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Box(Modifier.fillMaxWidth().height(19.dp).clip(RoundedCornerShape(4.dp)).background(if (i == 0) block else dim))
                        Box(Modifier.fillMaxWidth(0.7f).height(3.dp).clip(CircleShape).background(dim))
                    }
                }
            }
            QuickPicksDisplayMode.UNCONTAINED -> {
                Box(Modifier.weight(1.2f).height(26.dp).clip(RoundedCornerShape(7.dp)).background(block))
                Box(Modifier.weight(1.2f).height(26.dp).clip(RoundedCornerShape(7.dp)).background(dim))
            }
            QuickPicksDisplayMode.LIST -> {
                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    repeat(3) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(6.dp).clip(CircleShape).background(block))
                            Box(Modifier.weight(1f).height(5.dp).clip(CircleShape).background(dim))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun YourMixStylePicker(selected: YourMixStyle, onSelect: (YourMixStyle) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth().selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)
    ) {
        val entries = YourMixStyle.entries
        entries.forEachIndexed { idx, style ->
            val (label, icon) = when (style) {
                YourMixStyle.CLASSIC -> R.string.home_mix_classic to Icons.Rounded.Dashboard
                YourMixStyle.MODERN -> R.string.home_mix_modern to Icons.Rounded.BubbleChart
                YourMixStyle.CAROUSEL -> R.string.home_mix_carousel to Icons.Rounded.ViewCarousel
            }
            val active = style == selected
            val shape = groupedShape(idx, entries.size, outer = 22.dp, inner = 8.dp)
            val tint = if (active) colors.onPrimary else colors.onSurfaceVariant
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(if (active) RoundedCornerShape(22.dp) else shape)
                    .background(if (active) colors.primary else colors.surfaceContainerHigh)
                    .selectable(active, role = Role.RadioButton) { onSelect(style) }
                    .padding(vertical = 14.dp, horizontal = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
                Text(
                    text = stringResource(label),
                    fontFamily = GoogleSansRounded,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    color = tint
                )
            }
        }
    }
}

@Composable
private fun OptionLabel(text: String) {
    Text(
        text = text,
        fontFamily = GoogleSansRounded,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 2.dp)
    )
}

@Composable
private fun ToggleRow(title: String, subtitle: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                title,
                fontFamily = GoogleSansRounded,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                subtitle,
                fontFamily = GoogleSansRounded,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun OptionsCard(
    title: String,
    icon: ImageVector,
    iconShape: Shape,
    highlighted: Boolean = false,
    content: @Composable () -> Unit
) {
    val highlightAlpha = remember { Animatable(0f) }
    LaunchedEffect(highlighted) {
        if (highlighted) {
            highlightAlpha.snapTo(1f)
            delay(900)
            highlightAlpha.animateTo(0f, tween(700))
        }
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f * highlightAlpha.value))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(bottom = 2.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(iconShape)
                    .background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(21.dp))
            }
            Text(
                title,
                fontFamily = GoogleSansRounded,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        content()
    }
}

@Composable
private fun <T> FlowChipGroup(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    FlowRow(
        modifier = Modifier.fillMaxWidth().selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        options.forEach { (value, label) ->
            val isSelected = value == selected
            ToggleButton(
                checked = isSelected,
                onCheckedChange = { onSelect(value) },
                shapes = ToggleButtonDefaults.shapes(),
                colors = ToggleButtonDefaults.toggleButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    checkedContainerColor = MaterialTheme.colorScheme.primary,
                    checkedContentColor = MaterialTheme.colorScheme.onPrimary,
                ),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                modifier = Modifier.semantics { role = Role.RadioButton }
            ) {
                if (isSelected) {
                    Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                }
                Text(
                    text = label,
                    fontFamily = GoogleSansRounded,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun <T> ConnectedButtonRow(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)
    ) {
        options.forEachIndexed { index, (value, label) ->
            val isSelected = value == selected
            val shapes = when {
                options.size == 1 -> ToggleButtonDefaults.shapes()
                index == 0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                index == options.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
            }
            ToggleButton(
                checked = isSelected,
                onCheckedChange = { onSelect(value) },
                shapes = shapes,
                colors = ToggleButtonDefaults.toggleButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    checkedContainerColor = MaterialTheme.colorScheme.primary,
                    checkedContentColor = MaterialTheme.colorScheme.onPrimary,
                ),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                modifier = Modifier
                    .weight(1f)
                    .semantics { role = Role.RadioButton }
            ) {
                if (isSelected) {
                    Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                }
                Text(
                    text = label,
                    fontFamily = GoogleSansRounded,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
