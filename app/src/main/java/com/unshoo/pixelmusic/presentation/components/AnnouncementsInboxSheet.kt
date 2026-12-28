package com.unshoo.pixelmusic.presentation.components

import android.text.format.DateUtils
import com.unshoo.pixelmusic.data.announcement.MusicInboxState
import com.unshoo.pixelmusic.data.announcement.MusicUpdate
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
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
    teamFirst: Boolean,
    fromTeamNotification: Boolean,
    onDefaultChange: (Boolean) -> Unit,
    onSongsRead: (Set<String>) -> Unit,
    onTeamRead: () -> Unit,
    onRelease: (MusicUpdate) -> Unit,
    onHideArtist: (MusicUpdate, Int) -> Unit,
    readAt: Long,
    onDismiss: () -> Unit,
) {
    // A setting change applies on the next open. Each tab keeps its own scroll position.
    var team by rememberSaveable(fromTeamNotification) { mutableStateOf(fromTeamNotification || teamFirst) }
    var settings by remember { mutableStateOf(false) }
    val songsScroll = rememberLazyListState()
    val teamScroll = rememberLazyListState()
    val newest = announcements.maxOfOrNull { it.publishedAt } ?: 0L
    var visitedTeam by rememberSaveable { mutableStateOf(false) }
    var highlighted by remember { mutableStateOf(emptySet<String>()) }
    LaunchedEffect(team, newest, music.unread) {
        if (team) {
            visitedTeam = true
            if (newest > readAt) onTeamRead()
        } else if (music.unread.isNotEmpty()) {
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
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    FilledTonalIconButton(onClick = onDismiss) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.birthday_back))
                    }
                    Text(stringResource(R.string.announcements_title), Modifier.weight(1f),
                        fontFamily = GoogleSansRounded, style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold)
                    Box {
                        FilledTonalIconButton(onClick = { settings = true }) {
                            Icon(Icons.Rounded.Tune, stringResource(R.string.inbox_default))
                        }
                        DropdownMenu(expanded = settings, onDismissRequest = { settings = false },
                            shape = RoundedCornerShape(24.dp)) {
                            Text(stringResource(R.string.inbox_default),
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
                            for (choice in listOf(false, true)) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(if (choice) R.string.inbox_team else R.string.inbox_songs)) },
                                    leadingIcon = { RadioButton(selected = teamFirst == choice, onClick = null) },
                                    onClick = { onDefaultChange(choice); settings = false },
                                )
                            }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).selectableGroup(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (tab in listOf(false, true)) {
                        val active = tab == team
                        val dot = !active && if (tab) !visitedTeam && newest > readAt else music.unread.isNotEmpty()
                        Surface(
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(
                                topStart = if (tab) 6.dp else 28.dp, bottomStart = if (tab) 6.dp else 28.dp,
                                topEnd = if (tab) 28.dp else 6.dp, bottomEnd = if (tab) 28.dp else 6.dp),
                            color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                        ) {
                            Row(Modifier.selectable(active, role = Role.Tab) { team = tab }
                                .height(56.dp).padding(horizontal = 8.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                                verticalAlignment = Alignment.CenterVertically) {
                                Icon(if (tab) Icons.Rounded.Campaign else Icons.Rounded.MusicNote, null, Modifier.size(18.dp))
                                if (dot) Surface(Modifier.size(8.dp), shape = CircleShape, color = MaterialTheme.colorScheme.primary) {}
                                Text(stringResource(if (tab) R.string.inbox_team else R.string.inbox_songs),
                                    fontFamily = GoogleSansRounded, style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
                if (if (team) announcements.isEmpty() else music.items.isEmpty()) {
                    EmptyState(team)
                } else {
                    val newOnes = announcements.filter { it.publishedAt > readAt }
                    val earlier = announcements.filter { it.publishedAt <= readAt }
                    LazyColumn(
                        state = if (team) teamScroll else songsScroll,
                        modifier = Modifier
                            .fillMaxSize()
                            .navigationBarsPadding(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (team) {
                            if (newOnes.isNotEmpty()) {
                                item(key = "h-new") { SectionHeader(stringResource(R.string.app_announcement_label)) }
                                items(newOnes, key = { "team:" + it.id }) { a -> FeedItem(a, unread = true) { opened = a } }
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
                                items(earlier, key = { "team:" + it.id }) { a -> FeedItem(a, unread = false) { opened = a } }
                            }
                        } else {
                            val (personal, other) = music.items.partition { it.personal }
                            if (personal.isNotEmpty()) {
                                item(key = "h-personal") { SectionHeader(stringResource(R.string.inbox_top_artists)) }
                                items(personal, key = { it.key }, contentType = { "release" }) { release ->
                                    ReleaseRow(release, release.key in highlighted || release.key in music.unread) { selectedKey = release.key }
                                }
                            }
                            if (other.isNotEmpty()) {
                                item(key = "h-releases") { SectionHeader(stringResource(R.string.ui_label_new_releases)) }
                                items(other, key = { it.key }, contentType = { "release" }) { release ->
                                    ReleaseRow(release, release.key in highlighted || release.key in music.unread) { selectedKey = release.key }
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
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Button(onClick = { selectedKey = null; onRelease(release) },
                                    shape = RoundedCornerShape(24.dp, 24.dp, 6.dp, 6.dp),
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                                    Icon(Icons.Rounded.PlayArrow, null)
                                    Spacer(Modifier.width(8.dp))
                                    Text(stringResource(R.string.ui_label_play), fontWeight = FontWeight.Bold)
                                }
                                FilledTonalButton(onClick = {
                                    if (credits.size == 1) hide(credits.first()) else choosingArtist = true
                                }, shape = RoundedCornerShape(6.dp, 6.dp, 24.dp, 24.dp),
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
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

    opened?.let { announcement ->
        AppAnnouncementDialog(announcement = announcement, onDismiss = { opened = null })
    }
}

@Composable
private fun SectionHeader(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 8.dp, top = 16.dp, bottom = 4.dp),
    )
}

@Composable
private fun ReleaseRow(release: MusicUpdate, unread: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = AbsoluteSmoothCornerShape(24.dp, 60),
        color = if (unread) colors.secondaryContainer else colors.surfaceContainer,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SmartImage(
                model = release.artwork.takeIf { it.isNotBlank() },
                contentDescription = null,
                modifier = Modifier.size(58.dp),
                shape = AbsoluteSmoothCornerShape(14.dp, 60),
                isThumbnail = true,
            )
            Column(Modifier.weight(1f)) {
                Text(release.title, style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(release.artists.joinToString(), style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (unread) Surface(shape = CircleShape, color = colors.primary, modifier = Modifier.size(8.dp)) {}
            Icon(if (release.song) Icons.Rounded.PlayArrow else Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null)
        }
    }
}

@Composable
private fun FeedItem(announcement: AppAnnouncement, unread: Boolean, onClick: () -> Unit) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = AbsoluteSmoothCornerShape(24.dp, 60),
        color = if (unread) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer,
    ) {
        val content = if (unread) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Surface(
                shape = AbsoluteSmoothCornerShape(16.dp, 60),
                color = if (unread) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest,
                modifier = Modifier.size(48.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Rounded.Campaign,
                        contentDescription = null,
                        tint = if (unread) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = announcement.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = if (unread) FontWeight.Bold else FontWeight.SemiBold,
                        color = content,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                }
                if (announcement.message.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = announcement.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = content.copy(alpha = 0.8f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (announcement.publishedAt > 0) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = DateUtils.getRelativeTimeSpanString(
                            announcement.publishedAt,
                            System.currentTimeMillis(),
                            DateUtils.MINUTE_IN_MILLIS,
                        ).toString(),
                        style = MaterialTheme.typography.labelMedium,
                        color = content.copy(alpha = 0.6f),
                    )
                }
            }
            if (unread) {
                Spacer(Modifier.width(10.dp))
                Box(
                    modifier = Modifier
                        .padding(top = 6.dp)
                        .size(10.dp)
                        .clickable(enabled = false) {}
                        .then(Modifier),
                ) {
                    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.error, modifier = Modifier.fillMaxSize()) {}
                }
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
