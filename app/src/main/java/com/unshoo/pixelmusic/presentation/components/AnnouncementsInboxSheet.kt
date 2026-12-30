package com.unshoo.pixelmusic.presentation.components

import android.text.format.DateUtils
import com.unshoo.pixelmusic.data.announcement.MusicInboxState
import com.unshoo.pixelmusic.data.announcement.MusicUpdate
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MediumExtendedFloatingActionButton
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.core.view.HapticFeedbackConstantsCompat
import com.unshoo.pixelmusic.data.announcement.AnnouncementsRepository
import com.unshoo.pixelmusic.presentation.utils.LocalAppHapticsConfig
import com.unshoo.pixelmusic.presentation.utils.performAppCompatHapticFeedback
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.RadioButton
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material3.Button
import androidx.compose.material3.TextButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.unshoo.pixelmusic.R
import com.unshoo.pixelmusic.data.github.AppAnnouncement
import com.unshoo.pixelmusic.ui.theme.GoogleSansRounded
import racra.compose.smooth_corner_rect_library.AbsoluteSmoothCornerShape

@Composable
fun AnnouncementsInboxSheet(
    announcements: List<AppAnnouncement>,
    music: MusicInboxState,
    visibleTabs: List<String>,
    fromTeamNotification: Boolean,
    onSaveTabs: (List<String>) -> Unit,
    onSongsRead: (Set<String>) -> Unit,
    onTeamRead: () -> Unit,
    onOpenAlbum: (MusicUpdate) -> Unit,
    onRelease: (MusicUpdate) -> Unit,
    onHideArtist: (MusicUpdate, Int) -> Unit,
    readAt: Long,
    onDismiss: () -> Unit,
) {
    val activeTabs = remember(visibleTabs) {
        visibleTabs.filter { it == AnnouncementsRepository.TAB_SONGS || it == AnnouncementsRepository.TAB_TEAM }
            .distinct().ifEmpty { AnnouncementsRepository.DEFAULT_INBOX_TABS }
    }
    val initialTeam = if (fromTeamNotification) true
        else activeTabs.first() == AnnouncementsRepository.TAB_TEAM
    // The first visible tab opens by default (matching Library's tab order).
    var team by rememberSaveable(fromTeamNotification, activeTabs) { mutableStateOf(initialTeam) }
    var editingTabs by remember { mutableStateOf(false) }
    val showingTeam = if (fromTeamNotification) team else when {
        activeTabs.size == 1 -> activeTabs.first() == AnnouncementsRepository.TAB_TEAM
        else -> team
    }
    val showTabBar = activeTabs.size > 1
    val songsScroll = rememberLazyListState()
    val teamScroll = rememberLazyListState()
    val newest = announcements.maxOfOrNull { it.publishedAt } ?: 0L
    var visitedTeam by rememberSaveable { mutableStateOf(false) }
    var highlighted by remember { mutableStateOf(emptySet<String>()) }
    LaunchedEffect(showingTeam, activeTabs, newest, music.unread) {
        if (showingTeam) {
            if (AnnouncementsRepository.TAB_TEAM in activeTabs || fromTeamNotification) {
                visitedTeam = true
                if (newest > readAt) onTeamRead()
            }
        } else if (AnnouncementsRepository.TAB_SONGS in activeTabs && music.unread.isNotEmpty()) {
            highlighted = highlighted + music.unread
            onSongsRead(music.unread)
        }
    }
    var selectedKey by remember { mutableStateOf<String?>(null) }
    var opened by remember { mutableStateOf<AppAnnouncement?>(null) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding(),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    FilledTonalIconButton(onClick = onDismiss) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.birthday_back))
                    }
                    Text(
                        stringResource(R.string.announcements_title),
                        Modifier.weight(1f),
                        fontFamily = GoogleSansRounded,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    FilledTonalIconButton(onClick = { editingTabs = true }) {
                        Icon(Icons.Rounded.Tune, stringResource(R.string.reorder_tabs_sheet_title))
                    }
                }
                if (showTabBar) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                            .selectableGroup(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        activeTabs.forEachIndexed { index, tabKey ->
                            val isTeam = tabKey == AnnouncementsRepository.TAB_TEAM
                            val active = isTeam == showingTeam
                            val isFirst = index == 0
                            val dot = !active && if (isTeam) !visitedTeam && newest > readAt else music.unread.isNotEmpty()
                            val tabShape = if (active) {
                                RoundedCornerShape(22.dp)
                            } else {
                                RoundedCornerShape(
                                    topStart = if (isFirst) 22.dp else 6.dp,
                                    bottomStart = if (isFirst) 22.dp else 6.dp,
                                    topEnd = if (isFirst) 6.dp else 22.dp,
                                    bottomEnd = if (isFirst) 6.dp else 22.dp,
                                )
                            }
                            Surface(
                                modifier = Modifier.weight(1f),
                                shape = tabShape,
                                color = if (active) MaterialTheme.colorScheme.secondaryContainer
                                    else MaterialTheme.colorScheme.surfaceContainerHigh,
                                contentColor = if (active) MaterialTheme.colorScheme.onSecondaryContainer
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                            ) {
                                Row(
                                    Modifier
                                        .selectable(active, role = Role.Tab) { team = isTeam }
                                        .height(42.dp)
                                        .padding(horizontal = 12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        if (isTeam) Icons.Rounded.Campaign else Icons.Rounded.MusicNote,
                                        null,
                                        Modifier.size(16.dp),
                                    )
                                    Text(
                                        stringResource(if (isTeam) R.string.inbox_tab_team else R.string.inbox_songs),
                                        fontFamily = GoogleSansRounded,
                                        fontSize = 14.sp,
                                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (dot) {
                                        Surface(
                                            Modifier.size(6.dp),
                                            shape = CircleShape,
                                            color = MaterialTheme.colorScheme.primary,
                                        ) {}
                                    }
                                }
                            }
                        }
                    }
                }
                if (if (showingTeam) announcements.isEmpty() else music.items.isEmpty()) {
                    EmptyState(showingTeam)
                } else {
                    val newOnes = announcements.filter { it.publishedAt > readAt }
                    val earlier = announcements.filter { it.publishedAt <= readAt }
                    LazyColumn(
                        state = if (showingTeam) teamScroll else songsScroll,
                        modifier = Modifier
                            .fillMaxSize()
                            .navigationBarsPadding(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 32.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        if (showingTeam) {
                            if (newOnes.isNotEmpty()) {
                                item(key = "h-new") { SectionHeader(stringResource(R.string.app_announcement_label)) }
                                items(newOnes.size, key = { "team:" + newOnes[it].id }) { idx ->
                                    val a = newOnes[idx]
                                    FeedItem(a, unread = true, index = idx, count = newOnes.size) { opened = a }
                                }
                            }
                            if (earlier.isNotEmpty()) {
                                item(key = "h-earlier") {
                                    SectionHeader(
                                        stringResource(
                                            if (newOnes.isEmpty()) R.string.inbox_team
                                            else R.string.announcements_section_earlier,
                                        ),
                                    )
                                }
                                items(earlier.size, key = { "team:" + earlier[it].id }) { idx ->
                                    val a = earlier[idx]
                                    FeedItem(a, unread = false, index = idx, count = earlier.size) { opened = a }
                                }
                            }
                        } else {
                            val (personal, other) = music.items.partition { it.personal }
                            if (personal.isNotEmpty()) {
                                item(key = "h-personal") { SectionHeader(stringResource(R.string.inbox_top_artists)) }
                                items(personal.size, key = { personal[it].key }, contentType = { "release" }) { idx ->
                                    val release = personal[idx]
                                    ReleaseRow(
                                        release = release,
                                        unread = release.key in highlighted || release.key in music.unread,
                                        index = idx,
                                        count = personal.size,
                                    ) { selectedKey = release.key }
                                }
                            }
                            if (other.isNotEmpty()) {
                                item(key = "h-releases") { SectionHeader(stringResource(R.string.ui_label_new_releases)) }
                                items(other.size, key = { other[it].key }, contentType = { "release" }) { idx ->
                                    val release = other[idx]
                                    ReleaseRow(
                                        release = release,
                                        unread = release.key in highlighted || release.key in music.unread,
                                        index = idx,
                                        count = other.size,
                                    ) { selectedKey = release.key }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    music.items.firstOrNull { it.key == selectedKey }?.let { release ->
        var choosingArtist by remember(release.key) { mutableStateOf(false) }
        val credits = release.artists.indices.filter { release.artists[it].isNotBlank() }
            .distinctBy { release.artistKey(it) }
        fun hide(index: Int) {
            selectedKey = null
            onHideArtist(release, index)
        }
        Dialog(onDismissRequest = { selectedKey = null }) {
            Surface(shape = RoundedCornerShape(32.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.widthIn(max = 420.dp).fillMaxWidth()) {
                LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            SmartImage(model = release.artwork, contentDescription = null,
                                modifier = Modifier.size(72.dp), shape = RoundedCornerShape(16.dp), isThumbnail = true)
                            Column(Modifier.weight(1f)) {
                                Text(release.title, fontFamily = GoogleSansRounded, fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.titleLarge, maxLines = 3, overflow = TextOverflow.Ellipsis)
                                Text(release.artists.joinToString(), color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                            FilledTonalIconButton(onClick = { selectedKey = null }) {
                                Icon(Icons.Rounded.Close, stringResource(R.string.cd_close))
                            }
                        }
                    }
                    item {
                        Text(stringResource(when {
                            choosingArtist -> R.string.inbox_hide_artist
                            credits.size > 1 -> R.string.inbox_hide_multi
                            else -> R.string.inbox_hide_single
                        }), Modifier.padding(8.dp), style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (choosingArtist) {
                        items(credits) { index ->
                            FilledTonalButton(onClick = { hide(index) }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                                Icon(Icons.Rounded.VisibilityOff, null, Modifier.size(20.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(release.artists[index])
                            }
                        }
                        item {
                            TextButton(onClick = { choosingArtist = false }, modifier = Modifier.fillMaxWidth()) {
                                Text(stringResource(R.string.ui_label_cancel))
                            }
                        }
                    } else {
                        val canOpenAlbum = release.targetAlbumId != null
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Button(
                                    onClick = { selectedKey = null; onRelease(release) },
                                    shape = RoundedCornerShape(24.dp, 24.dp, 6.dp, 6.dp),
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                                ) {
                                    Icon(Icons.Rounded.PlayArrow, null)
                                    Spacer(Modifier.width(8.dp))
                                    Text(stringResource(R.string.ui_label_play), fontWeight = FontWeight.Bold)
                                }
                                if (canOpenAlbum) {
                                    FilledTonalButton(
                                        onClick = { selectedKey = null; onOpenAlbum(release) },
                                        shape = RoundedCornerShape(6.dp),
                                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                                    ) {
                                        Icon(Icons.Rounded.Album, null, Modifier.size(20.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text(stringResource(R.string.inbox_open_album), fontWeight = FontWeight.SemiBold)
                                    }
                                }
                                FilledTonalButton(
                                    onClick = {
                                        if (credits.size == 1) hide(credits.first()) else choosingArtist = true
                                    },
                                    shape = RoundedCornerShape(6.dp, 6.dp, 24.dp, 24.dp),
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                                ) {
                                    Icon(Icons.Rounded.VisibilityOff, null, Modifier.size(20.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(stringResource(R.string.ui_label_not_interested))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (editingTabs) {
        InboxTabsEditorDialog(
            tabs = activeTabs,
            onSave = { updated ->
                onSaveTabs(updated)
                team = updated.first() == AnnouncementsRepository.TAB_TEAM
            },
            onDismiss = { editingTabs = false },
        )
    }

    opened?.let { announcement ->
        AppAnnouncementDialog(announcement = announcement, onDismiss = { opened = null })
    }
}

private fun groupedRowShape(index: Int, count: Int): RoundedCornerShape {
    val outer = 20.dp
    val inner = 6.dp
    return when {
        count <= 1 -> RoundedCornerShape(outer)
        index == 0 -> RoundedCornerShape(topStart = outer, topEnd = outer, bottomStart = inner, bottomEnd = inner)
        index == count - 1 -> RoundedCornerShape(topStart = inner, topEnd = inner, bottomStart = outer, bottomEnd = outer)
        else -> RoundedCornerShape(inner)
    }
}

@Composable
private fun SectionHeader(text: String) {
    Text(
        text = text,
        fontFamily = GoogleSansRounded,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 6.dp, top = 14.dp, bottom = 6.dp),
    )
}

@Composable
private fun ReleaseRow(
    release: MusicUpdate,
    unread: Boolean,
    index: Int,
    count: Int,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = groupedRowShape(index, count),
        color = if (unread) colors.secondaryContainer.copy(alpha = 0.72f) else colors.surfaceContainer,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SmartImage(
                model = release.artwork.takeIf { it.isNotBlank() },
                contentDescription = null,
                modifier = Modifier.size(46.dp),
                shape = RoundedCornerShape(10.dp),
                isThumbnail = true,
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = release.title,
                    fontFamily = GoogleSansRounded,
                    fontSize = 15.sp,
                    lineHeight = 19.sp,
                    fontWeight = if (unread) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (unread) colors.onSecondaryContainer else colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = release.artists.joinToString(),
                    fontFamily = GoogleSansRounded,
                    fontSize = 12.5.sp,
                    lineHeight = 16.sp,
                    color = if (unread) colors.onSecondaryContainer.copy(alpha = 0.75f) else colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (unread) Surface(shape = CircleShape, color = colors.primary, modifier = Modifier.size(6.dp)) {}
            Icon(
                if (release.song) Icons.Rounded.PlayArrow else Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = colors.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun FeedItem(
    announcement: AppAnnouncement,
    unread: Boolean,
    index: Int,
    count: Int,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = groupedRowShape(index, count),
        color = if (unread) colors.secondaryContainer.copy(alpha = 0.72f) else colors.surfaceContainer,
    ) {
        val content = if (unread) colors.onSecondaryContainer else colors.onSurface
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (unread) colors.primary else colors.surfaceContainerHighest,
                modifier = Modifier.size(42.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Rounded.Campaign,
                        contentDescription = null,
                        tint = if (unread) colors.onPrimary else colors.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = announcement.title,
                    fontFamily = GoogleSansRounded,
                    fontSize = 15.sp,
                    lineHeight = 19.sp,
                    fontWeight = if (unread) FontWeight.SemiBold else FontWeight.Medium,
                    color = content,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (announcement.message.isNotBlank()) {
                    Text(
                        text = announcement.message,
                        fontFamily = GoogleSansRounded,
                        fontSize = 13.sp,
                        lineHeight = 17.sp,
                        color = content.copy(alpha = 0.75f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (announcement.publishedAt > 0) {
                    Text(
                        text = DateUtils.getRelativeTimeSpanString(
                            announcement.publishedAt,
                            System.currentTimeMillis(),
                            DateUtils.MINUTE_IN_MILLIS,
                        ).toString(),
                        fontFamily = GoogleSansRounded,
                        fontSize = 11.5.sp,
                        color = content.copy(alpha = 0.58f),
                    )
                }
            }
            if (unread) {
                Spacer(Modifier.width(8.dp))
                Surface(shape = CircleShape, color = colors.primary, modifier = Modifier.size(6.dp)) {}
            }
        }
    }
}

@Composable
private fun InboxTabsEditorDialog(
    tabs: List<String>,
    onSave: (List<String>) -> Unit,
    onDismiss: () -> Unit,
) {
    var visibleTabs by rememberSaveable(tabs) { mutableStateOf(tabs) }
    var showResetDialog by rememberSaveable { mutableStateOf(false) }
    val allTabs = AnnouncementsRepository.DEFAULT_INBOX_TABS
    val hiddenTabs = allTabs.filter { it !in visibleTabs }
    val colors = MaterialTheme.colorScheme
    val listState = rememberLazyListState()
    val view = LocalView.current
    val haptics = LocalAppHapticsConfig.current
    val reorderableState = rememberReorderableLazyListState(listState) { from, to ->
        val fromIndex = (from.key as? String)?.let(visibleTabs::indexOf) ?: -1
        val toIndex = (to.key as? String)?.let(visibleTabs::indexOf) ?: -1
        if (fromIndex >= 0 && toIndex >= 0 && fromIndex != toIndex) {
            visibleTabs = visibleTabs.toMutableList().apply {
                add(toIndex, removeAt(fromIndex))
            }
            performAppCompatHapticFeedback(view, haptics, HapticFeedbackConstantsCompat.SEGMENT_TICK)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = colors.surface) {
            Box(
                modifier = Modifier.windowInsetsPadding(WindowInsets.safeDrawing).fillMaxSize(),
                contentAlignment = Alignment.TopCenter,
            ) {
                Column(Modifier.widthIn(max = 560.dp).fillMaxSize()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(
                            onClick = onDismiss,
                            colors = IconButtonDefaults.iconButtonColors(containerColor = colors.surfaceContainerLowest),
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.cd_close))
                        }
                        Text(
                            stringResource(R.string.reorder_tabs_sheet_title),
                            modifier = Modifier.weight(1f).semantics { heading() },
                            style = MaterialTheme.typography.titleLarge,
                            fontFamily = GoogleSansRounded,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        IconButton(
                            onClick = { showResetDialog = true },
                            colors = IconButtonDefaults.iconButtonColors(
                                containerColor = colors.secondaryContainer,
                                contentColor = colors.onSecondaryContainer,
                            ),
                        ) {
                            Icon(
                                painterResource(R.drawable.outline_restart_alt_24),
                                contentDescription = stringResource(R.string.cd_reset),
                            )
                        }
                    }

                    LazyColumn(
                        state = listState,
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 22.dp, bottom = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(9.dp),
                    ) {
                        item(key = "instructions") {
                            Text(
                                stringResource(R.string.inbox_tabs_instructions),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.onSurfaceVariant,
                            )
                        }
                        item(key = "visible") {
                            InboxTabSection(R.string.reorder_tabs_visible, visibleTabs.size)
                        }
                        items(visibleTabs, key = { it }) { tab ->
                            ReorderableItem(reorderableState, key = tab) { isDragging ->
                                InboxTabEditorRow(
                                    tabKey = tab,
                                    visible = true,
                                    canChangeVisibility = visibleTabs.size > 1,
                                    onToggle = { visibleTabs = visibleTabs - tab },
                                    modifier = Modifier.animateItem(),
                                    isDragging = isDragging,
                                    dragHandle = Modifier.draggableHandle(
                                        enabled = visibleTabs.size > 1,
                                        onDragStarted = {
                                            performAppCompatHapticFeedback(
                                                view, haptics, HapticFeedbackConstantsCompat.GESTURE_START,
                                            )
                                        },
                                    ),
                                )
                            }
                        }
                        if (hiddenTabs.isNotEmpty()) {
                            item(key = "separator") {
                                HorizontalDivider(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 16.dp),
                                    color = colors.outlineVariant,
                                )
                            }
                            item(key = "hidden") {
                                InboxTabSection(R.string.reorder_tabs_hidden, hiddenTabs.size)
                            }
                            items(hiddenTabs, key = { it }) { tab ->
                                InboxTabEditorRow(
                                    tabKey = tab,
                                    visible = false,
                                    onToggle = { visibleTabs = visibleTabs + tab },
                                    modifier = Modifier.animateItem(),
                                )
                            }
                        }
                    }

                    MediumExtendedFloatingActionButton(
                        modifier = Modifier.align(Alignment.End).padding(end = 24.dp, top = 6.dp, bottom = 16.dp),
                        shape = CircleShape,
                        containerColor = colors.tertiaryContainer,
                        contentColor = colors.onTertiaryContainer,
                        onClick = {
                            onSave(visibleTabs)
                            onDismiss()
                        },
                        icon = { Icon(Icons.Rounded.Check, contentDescription = null) },
                        text = { Text(stringResource(R.string.action_done)) },
                    )
                }
            }
        }
    }

    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            title = { Text(stringResource(R.string.reorder_tabs_reset_dialog_title)) },
            text = { Text(stringResource(R.string.reorder_tabs_reset_all_dialog_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        visibleTabs = AnnouncementsRepository.DEFAULT_INBOX_TABS
                        showResetDialog = false
                    },
                ) { Text(stringResource(R.string.action_reset)) }
            },
            dismissButton = {
                TextButton(onClick = { showResetDialog = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}

@Composable
private fun InboxTabSection(titleRes: Int, count: Int) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(titleRes),
            modifier = Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleLarge,
            fontFamily = GoogleSansRounded,
            fontWeight = FontWeight.Bold,
        )
        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer) {
            Text(
                text = "%d".format(count),
                modifier = Modifier.padding(horizontal = 13.dp, vertical = 4.dp),
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

@Composable
private fun InboxTabEditorRow(
    tabKey: String,
    visible: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    canChangeVisibility: Boolean = true,
    isDragging: Boolean = false,
    dragHandle: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val isTeam = tabKey == AnnouncementsRepository.TAB_TEAM
    val title = stringResource(if (isTeam) R.string.inbox_team else R.string.inbox_songs)

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = CircleShape,
        color = if (visible) colors.surfaceVariant else colors.surfaceContainerLowest,
        contentColor = colors.onSurface,
        shadowElevation = if (isDragging) com.unshoo.pixelmusic.ui.theme.rememberMinimalShadow(
            com.unshoo.pixelmusic.ui.theme.MinimalShadows.Floating
        ) else 0.dp,
    ) {
        Row(
            modifier = Modifier.heightIn(min = 66.dp).padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (visible) {
                Box(
                    modifier = dragHandle.size(44.dp).background(colors.surfaceContainerLowest, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.DragIndicator,
                        contentDescription = stringResource(R.string.cd_drag_handle),
                    )
                }
            }
            Box(
                modifier = Modifier.size(44.dp).background(
                    if (visible) colors.secondaryContainer else colors.surfaceVariant,
                    CircleShape,
                ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (isTeam) Icons.Rounded.Campaign else Icons.Rounded.MusicNote,
                    contentDescription = null,
                    tint = if (visible) colors.onSecondaryContainer else colors.onSurfaceVariant,
                )
            }
            Text(
                title,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleMedium,
                fontFamily = GoogleSansRounded,
                fontWeight = if (visible) FontWeight.Bold else FontWeight.Medium,
            )
            IconButton(
                onClick = onToggle,
                enabled = canChangeVisibility,
                colors = IconButtonDefaults.iconButtonColors(
                    containerColor = if (visible) colors.surfaceContainerLowest else colors.secondaryContainer,
                    contentColor = if (visible) colors.onSurface else colors.onSecondaryContainer,
                ),
            ) {
                Icon(
                    imageVector = if (visible) Icons.Rounded.Remove else Icons.Rounded.Add,
                    contentDescription = stringResource(
                        if (visible) R.string.reorder_tabs_hide else R.string.reorder_tabs_show,
                        title,
                    ),
                )
            }
        }
    }
}

@Composable
private fun EmptyState(team: Boolean) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Surface(
                shape = AbsoluteSmoothCornerShape(36.dp, 60),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.size(104.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        if (team) Icons.Rounded.Campaign else Icons.Rounded.MusicNote,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(48.dp),
                    )
                }
            }
            Spacer(Modifier.height(20.dp))
            Text(
                text = stringResource(R.string.announcements_empty),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(if (team) R.string.inbox_no_team else R.string.inbox_no_music),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
