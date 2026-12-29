package com.unshoo.pixelmusic.presentation.screens.wrapped

import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextOverflow
import com.unshoo.pixelmusic.R
import com.unshoo.pixelmusic.data.preferences.*
import com.unshoo.pixelmusic.presentation.viewmodel.WrappedSlide
import com.unshoo.pixelmusic.presentation.viewmodel.WrappedViewModel

@Composable
internal fun WrappedTabs(settings: Boolean, select: (Boolean) -> Unit, modifier: Modifier) {
    val haptics = LocalHapticFeedback.current
    val c = MaterialTheme.colorScheme
    Row(modifier.clip(CircleShape).background(c.secondaryContainer).padding(6.dp).selectableGroup()) {
        for (tab in listOf(false, true)) {
            val selected = settings == tab
            val label = stringResource(if (tab) R.string.wrapped_settings else R.string.wrapped_recaps)
            val background by animateColorAsState(if (selected) c.inverseSurface else c.secondaryContainer)
            val ink = if (selected) c.inverseOnSurface else c.onSecondaryContainer
            Row(
                Modifier.clip(CircleShape).background(background)
                    .selectable(selected, role = Role.Tab) {
                        if (!selected) {
                            haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                            select(tab)
                        }
                    }
                    .height(56.dp).padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(if (tab) Icons.Rounded.Tune else Icons.Rounded.AutoAwesome, label, tint = ink)
                AnimatedVisibility(selected) {
                    Text(label, Modifier.padding(start = 8.dp), color = ink, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun Heading(id: Int) {
    Text(stringResource(id), Modifier.padding(start = 12.dp, top = 18.dp, bottom = 8.dp),
        color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
}

@Composable
private fun Choices(title: Int, labels: List<Int>, index: Int, help: Int? = null,
                    icons: List<ImageVector> = emptyList(), choose: (Int) -> Unit) {
    val haptics = LocalHapticFeedback.current
    val c = MaterialTheme.colorScheme
    Heading(title)
    Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        labels.forEachIndexed { i, label ->
            val selected = i == index
            val bg by animateColorAsState(if (selected) c.primary else c.surfaceContainer)
            val fg by animateColorAsState(if (selected) c.onPrimary else c.onSurface)
            val left = if (selected || i == 0) 32.dp else 8.dp
            val right = if (selected || i == labels.lastIndex) 32.dp else 8.dp
            Row(Modifier.weight(1f).heightIn(min = 52.dp).clip(RoundedCornerShape(left, right, right, left))
                .background(bg).selectable(selected, role = Role.RadioButton) {
                    if (!selected) {
                        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        choose(i)
                    }
                }.padding(4.dp),
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                icons.getOrNull(i)?.let {
                    Icon(it, null, Modifier.size(18.dp), tint = fg)
                    Spacer(Modifier.width(6.dp))
                }
                Text(stringResource(label), color = fg, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
    if (help != null) Text(stringResource(help), Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
        style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
}

@Composable
private fun SettingSwitch(label: Int, checked: Boolean, first: Boolean, last: Boolean,
                          detail: Int? = null, change: (Boolean) -> Unit) {
    val top = if (first) 24.dp else 8.dp
    val bottom = if (last) 24.dp else 8.dp
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp).clip(RoundedCornerShape(top, top, bottom, bottom))
        .background(MaterialTheme.colorScheme.surface).toggleable(checked, role = Role.Switch, onValueChange = change)
        .padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 10.dp)) {
            Text(stringResource(label), style = MaterialTheme.typography.titleMedium)
            if (detail != null) Text(stringResource(detail), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked, onCheckedChange = null)
    }
}

internal fun LazyListScope.wrappedSettings(p: WrappedPreferences, vm: WrappedViewModel) {
    item {
        Choices(R.string.wrapped_every, listOf(R.string.wrapped_year, R.string.wrapped_month),
            if (p.monthly) 1 else 0, R.string.wrapped_schedule, listOf(Icons.Rounded.CalendarToday, Icons.Rounded.CalendarMonth)) {
            vm.set(WrappedStore.monthly, it == 1)
        }
        Choices(R.string.wrapped_home, listOf(R.string.wrapped_off, R.string.wrapped_due, R.string.wrapped_always),
            p.home.ordinal, R.string.wrapped_home_help) { vm.set(WrappedStore.home, RecapCard.entries[it].name) }
        Choices(R.string.wrapped_stats, listOf(R.string.wrapped_always, R.string.wrapped_due),
            if (p.stats == RecapCard.ALWAYS) 0 else 1, R.string.wrapped_stats_help) {
            vm.set(WrappedStore.stats, if (it == 0) RecapCard.ALWAYS.name else RecapCard.WHEN_READY.name)
        }
        Heading(R.string.wrapped_playback)
        SettingSwitch(R.string.wrapped_advance, p.advance, true, false, R.string.wrapped_advance_help) {
            vm.set(WrappedStore.advance, it)
        }
        SettingSwitch(R.string.wrapped_music, p.music, false, true, R.string.wrapped_music_help) {
            vm.set(WrappedStore.music, it)
        }
        Choices(R.string.wrapped_colours, listOf(R.string.wrapped_app_theme, R.string.wrapped_top_song_option),
            if (p.artwork) 1 else 0, icons = listOf(Icons.Rounded.Palette, Icons.Rounded.Album)) {
            vm.set(WrappedStore.artwork, it == 1)
        }
        Heading(R.string.wrapped_chapters)
    }
    val chapters = WrappedSlide.entries.filter { it != WrappedSlide.INTRO && it != WrappedSlide.SUMMARY }
    itemsIndexed(chapters, key = { _, slide -> slide.name }) { index, slide ->
        SettingSwitch(slideLabelId(slide), slide.name !in p.hidden, index == 0, index == chapters.lastIndex) {
            vm.toggleChapter(slide, it)
        }
    }
}
