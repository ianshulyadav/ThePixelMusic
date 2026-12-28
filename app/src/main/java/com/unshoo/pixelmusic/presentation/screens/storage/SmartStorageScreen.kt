package com.unshoo.pixelmusic.presentation.screens.storage

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoDelete
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FolderDelete
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import coil.compose.AsyncImage
import com.unshoo.pixelmusic.R
import com.unshoo.pixelmusic.data.storage.ForgottenSongCandidate
import com.unshoo.pixelmusic.data.storage.StorageSpaceInfo
import com.unshoo.pixelmusic.data.storage.StorageTrashItem
import com.unshoo.pixelmusic.presentation.viewmodel.StorageSenseUiState
import com.unshoo.pixelmusic.presentation.viewmodel.StorageSenseViewModel
import com.unshoo.pixelmusic.ui.theme.GoogleSansRounded
import java.util.Locale

/*
 * Smart Storage, Material 3 Expressive: a large title that collapses on scroll, a connected
 * button group for Review / Trash / Rules, tonal hero cards (primary for what can be
 * reclaimed, tertiary for the trash) and rules as radio lists and tonal switch pills.
 */

private val CardShape = RoundedCornerShape(28.dp)
private val OptionShape = RoundedCornerShape(16.dp)
private val PillShape = RoundedCornerShape(24.dp)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SmartStorageScreen(
    navController: NavController,
    viewModel: StorageSenseViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(rememberTopAppBarState())
    val scheme = MaterialTheme.colorScheme

    LaunchedEffect(Unit) {
        viewModel.actionMessage.collect { message -> snackbarHostState.showSnackbar(message) }
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = scheme.surface,
        topBar = {
            Column(Modifier.background(scheme.surface)) {
                LargeTopAppBar(
                    title = {
                        Text(
                            text = stringResource(R.string.smart_storage_title),
                            fontFamily = GoogleSansRounded,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    navigationIcon = {
                        IconButton(
                            onClick = { navController.popBackStack() },
                            colors = IconButtonDefaults.iconButtonColors(
                                containerColor = scheme.surfaceContainerHigh,
                                contentColor = scheme.onSurface
                            ),
                            modifier = Modifier.padding(start = 4.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.ui_label_back))
                        }
                    },
                    actions = {
                        if (uiState.isCleaning || uiState.isLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier
                                    .padding(end = 16.dp)
                                    .size(22.dp),
                                strokeWidth = 2.5.dp
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = scheme.surface,
                        scrolledContainerColor = scheme.surface
                    ),
                    scrollBehavior = scrollBehavior
                )
                StorageTabGroup(
                    selectedTab = uiState.selectedTab,
                    onTabSelected = viewModel::setSelectedTab
                )
                Spacer(Modifier.height(12.dp))
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (uiState.selectedTab == 0 && uiState.selectedCandidateIds.isNotEmpty()) {
                SelectionBar(uiState = uiState, onMoveToTrash = viewModel::moveSelectedToTrash)
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (uiState.selectedTab) {
                0 -> ReviewTabContent(uiState, viewModel)
                1 -> TrashTabContent(uiState, viewModel)
                else -> RulesTabContent(uiState, viewModel)
            }
        }
    }
}

/* ------------------------------------------------------------------------- */
/*                                   TABS                                    */
/* ------------------------------------------------------------------------- */

/** Connected button group: inner corners tight, the selected tab grows and turns fully round. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun StorageTabGroup(selectedTab: Int, onTabSelected: (Int) -> Unit) {
    val tabs = listOf(
        stringResource(R.string.smart_storage_review_tab),
        stringResource(R.string.smart_storage_trash_tab),
        stringResource(R.string.smart_storage_rules_tab)
    )
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)
    ) {
        tabs.forEachIndexed { index, title ->
            val selected = selectedTab == index
            val weight by animateFloatAsState(
                targetValue = if (selected) 1.25f else 1f,
                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow),
                label = "tabWeight"
            )
            ToggleButton(
                checked = selected,
                onCheckedChange = { onTabSelected(index) },
                shapes = when (index) {
                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    tabs.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                },
                colors = ToggleButtonDefaults.toggleButtonColors(
                    containerColor = scheme.surfaceContainer,
                    contentColor = scheme.onSurface,
                    checkedContainerColor = scheme.primary,
                    checkedContentColor = scheme.onPrimary
                ),
                contentPadding = PaddingValues(vertical = 14.dp),
                modifier = Modifier
                    .weight(weight)
                    .heightIn(min = 52.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontFamily = GoogleSansRounded,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                    maxLines = 1
                )
            }
        }
    }
}

/* ------------------------------------------------------------------------- */
/*                                REVIEW TAB                                 */
/* ------------------------------------------------------------------------- */

@Composable
private fun ReviewTabContent(uiState: StorageSenseUiState, viewModel: StorageSenseViewModel) {
    val candidates = uiState.candidates
    val reclaimableBytes = remember(candidates, uiState.storageInfo) {
        candidates.sumOf { it.fileSizeBytes } + (uiState.storageInfo?.totalReclaimableBytes ?: 0L)
    }
    val scheme = MaterialTheme.colorScheme

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "reclaimable_hero", contentType = "hero") {
            HeroStatCard(
                icon = Icons.Rounded.CleaningServices,
                label = stringResource(R.string.smart_storage_reclaimable_header),
                value = formatBytes(reclaimableBytes),
                description = stringResource(R.string.smart_storage_reclaimable_desc, candidates.size),
                containerColor = scheme.primaryContainer,
                contentColor = scheme.onPrimaryContainer
            )
        }

        when {
            !uiState.smartStorageEnabled -> item(key = "off", contentType = "status") {
                StatusCard(
                    icon = Icons.Rounded.Tune,
                    title = stringResource(R.string.smart_storage_is_off_title),
                    description = stringResource(R.string.smart_storage_is_off_desc),
                    actionLabel = stringResource(R.string.smart_storage_open_rules),
                    onAction = { viewModel.setSelectedTab(2) }
                )
            }

            candidates.isEmpty() -> item(key = "clean", contentType = "status") {
                StatusCard(
                    icon = Icons.Rounded.CleaningServices,
                    title = stringResource(R.string.ui_label_library_is_clean),
                    description = stringResource(R.string.ui_label_no_forgotten_tracks_match_your_rules_right_now)
                )
            }

            else -> {
                item(key = "candidates_header", contentType = "header") {
                    val allSelected = uiState.selectedCandidateIds.size == candidates.size
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp, start = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SectionTitle(
                            text = stringResource(R.string.ui_label_dynamic_forgotten_tracks_1_s, candidates.size),
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = {
                                if (allSelected) viewModel.deselectAllCandidates() else viewModel.selectAllCandidates()
                            }
                        ) {
                            Text(if (allSelected) "Deselect all" else "Select all", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                items(items = candidates, key = { it.song.id }, contentType = { "candidate" }) { candidate ->
                    ForgottenCandidateRow(
                        candidate = candidate,
                        isSelected = candidate.song.id in uiState.selectedCandidateIds,
                        onToggle = { viewModel.toggleCandidateSelection(candidate.song.id) }
                    )
                }
            }
        }

        uiState.storageInfo?.let { info ->
            item(key = "app_cache", contentType = "cache") {
                AppCacheCard(info = info, viewModel = viewModel)
            }
        }
    }
}

@Composable
private fun SelectionBar(uiState: StorageSenseUiState, onMoveToTrash: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val selectedBytes = remember(uiState.selectedCandidateIds, uiState.candidates) {
        uiState.candidates.filter { it.song.id in uiState.selectedCandidateIds }.sumOf { it.fileSizeBytes }
    }
    Surface(
        color = scheme.surfaceContainerHigh,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = "${uiState.selectedCandidateIds.size} track(s) selected",
                    style = MaterialTheme.typography.titleMedium,
                    fontFamily = GoogleSansRounded,
                    fontWeight = FontWeight.Bold,
                    color = scheme.onSurface
                )
                Text(
                    text = stringResource(R.string.ui_label_dynamic_frees_1_s, formatBytes(selectedBytes)),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant
                )
            }
            Button(
                onClick = onMoveToTrash,
                colors = ButtonDefaults.buttonColors(
                    containerColor = scheme.errorContainer,
                    contentColor = scheme.onErrorContainer
                )
            ) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.ui_label_move_to_trash), fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun ForgottenCandidateRow(
    candidate: ForgottenSongCandidate,
    isSelected: Boolean,
    onToggle: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val container by animateColorAsState(
        targetValue = if (isSelected) scheme.secondaryContainer else scheme.surfaceContainer,
        label = "candidateBg"
    )
    val song = candidate.song
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = container,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .toggleable(value = isSelected, role = Role.Checkbox, onValueChange = { onToggle() })
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Artwork(model = song.albumArtUriString, size = 56)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = song.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = song.displayArtist,
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    InfoChip(formatBytes(candidate.fileSizeBytes))
                    InfoChip(formatUnplayedDays(candidate.unplayedDays, candidate.isNeverPlayed))
                }
            }
            Checkbox(checked = isSelected, onCheckedChange = null, modifier = Modifier.padding(horizontal = 8.dp))
        }
    }
}

@Composable
private fun AppCacheCard(info: StorageSpaceInfo, viewModel: StorageSenseViewModel) {
    val scheme = MaterialTheme.colorScheme
    Surface(shape = CardShape, color = scheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.ui_label_app_cache),
                    style = MaterialTheme.typography.titleMedium,
                    fontFamily = GoogleSansRounded,
                    fontWeight = FontWeight.Bold,
                    color = scheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                FilledTonalButton(
                    onClick = viewModel::clearAllReclaimable,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)
                ) { Text(stringResource(R.string.ui_label_clean_all)) }
            }
            CacheRow(Icons.Rounded.MusicNote, "Stream playback cache", "Expired: ${formatBytes(info.expiredStreamBytes)}",
                formatBytes(info.streamCacheBytes), "Clear", viewModel::clearStreamCache)
            CacheRow(Icons.Rounded.Image, "Album & artist artwork", "Cached thumbnails",
                formatBytes(info.imageCacheBytes), "Clear", viewModel::clearImageCache)
            CacheRow(Icons.Rounded.History, "Search history", "Older than the latest 25",
                "${info.prunableSearchCount} items", "Prune", viewModel::pruneSearchHistory)
            if (info.invalidSongCount > 0) {
                CacheRow(Icons.Rounded.FolderDelete, "Missing files", "${info.invalidSongCount} tracks no longer on disk",
                    "${info.invalidSongCount} tracks", "Clean", viewModel::cleanInvalidSongs)
            }
        }
    }
}

@Composable
private fun CacheRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    size: String,
    actionLabel: String,
    onAction: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconBubble(icon = icon, size = 40, background = scheme.surfaceContainerHighest, tint = scheme.onSurfaceVariant)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = scheme.onSurface)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
        }
        Text(size, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = scheme.onSurface)
        Spacer(Modifier.width(8.dp))
        OutlinedButton(
            onClick = onAction,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
            modifier = Modifier.height(34.dp)
        ) { Text(actionLabel, style = MaterialTheme.typography.labelMedium) }
    }
}

/* ------------------------------------------------------------------------- */
/*                                 TRASH TAB                                 */
/* ------------------------------------------------------------------------- */

@Composable
private fun TrashTabContent(uiState: StorageSenseUiState, viewModel: StorageSenseViewModel) {
    val recoverablePlaylists by viewModel.recoverablePlaylists.collectAsStateWithLifecycle()
    val trashItems = uiState.trashItems
    val scheme = MaterialTheme.colorScheme
    var confirmEmpty by remember { mutableStateOf(false) }

    if (confirmEmpty) {
        AlertDialog(
            onDismissRequest = { confirmEmpty = false },
            icon = { Icon(Icons.Rounded.Delete, contentDescription = null) },
            title = { Text(stringResource(R.string.ui_label_empty_trash)) },
            text = { Text(stringResource(R.string.ui_label_dynamic_permanently_delete_1_s_track_s_from_this_device_this_cannot_be_undone, trashItems.size)) },
            confirmButton = {
                Button(
                    onClick = {
                        confirmEmpty = false
                        viewModel.emptyTrash()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = scheme.error, contentColor = scheme.onError)
                ) { Text(stringResource(R.string.ui_label_delete_for_good)) }
            },
            dismissButton = { TextButton(onClick = { confirmEmpty = false }) { Text(stringResource(R.string.ui_label_cancel)) } }
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "trash_hero", contentType = "hero") {
            HeroStatCard(
                icon = Icons.Rounded.AutoDelete,
                label = "IN TRASH",
                value = formatBytes(trashItems.sumOf { it.fileSizeBytes }),
                description = "${trashItems.size} track(s) recoverable until they expire",
                containerColor = scheme.tertiaryContainer,
                contentColor = scheme.onTertiaryContainer
            )
        }

        if (recoverablePlaylists.isNotEmpty()) {
            item(key = "playlists_header", contentType = "header") {
                SectionTitle("Recover playlists", Modifier.padding(top = 8.dp, start = 4.dp))
            }
            items(recoverablePlaylists, key = { "playlist_trash_${it.id}" }, contentType = { "playlist" }) { playlist ->
                Surface(shape = RoundedCornerShape(24.dp), color = scheme.surfaceContainer) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 18.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(playlist.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text(
                                "${playlist.songIds.size} tracks · local copy",
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant
                            )
                        }
                        TextButton(onClick = { viewModel.recoverPlaylist(playlist.id) }) { Text(stringResource(R.string.ui_label_recover)) }
                    }
                }
            }
        }

        if (trashItems.isEmpty()) {
            item(key = "trash_empty", contentType = "status") {
                StatusCard(
                    icon = Icons.Rounded.DeleteOutline,
                    title = stringResource(R.string.smart_storage_trash_empty_title),
                    description = stringResource(R.string.smart_storage_trash_empty_desc)
                )
            }
        } else {
            item(key = "trash_actions", contentType = "actions") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(onClick = viewModel::restoreAllFromTrash, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.smart_storage_restore_all))
                    }
                    Button(
                        onClick = { confirmEmpty = true },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = scheme.errorContainer,
                            contentColor = scheme.onErrorContainer
                        ),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.smart_storage_empty_trash))
                    }
                }
            }
            items(items = trashItems, key = { it.songId }, contentType = { "trash_item" }) { item ->
                TrashItemRow(
                    item = item,
                    retentionDays = uiState.trashRetentionDays,
                    onRestore = { viewModel.restoreFromTrash(setOf(item.songId)) }
                )
            }
        }
    }
}

@Composable
private fun TrashItemRow(item: StorageTrashItem, retentionDays: Int, onRestore: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val daysLeft = remember(item.deletedAt, retentionDays) {
        val elapsed = (System.currentTimeMillis() - item.deletedAt) / (24L * 60 * 60 * 1000)
        (retentionDays - elapsed).coerceAtLeast(0L)
    }
    Surface(shape = RoundedCornerShape(24.dp), color = scheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Artwork(model = item.albumArtUri, size = 52)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${item.artist} · ${formatBytes(item.fileSizeBytes)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(6.dp))
                InfoChip(
                    text = if (daysLeft <= 1) stringResource(R.string.ui_state_deleted_within_a_day) else stringResource(R.string.ui_state_deleted_in_1_s_days, daysLeft),
                    container = scheme.tertiaryContainer,
                    content = scheme.onTertiaryContainer
                )
            }
            IconButton(
                onClick = onRestore,
                colors = IconButtonDefaults.iconButtonColors(
                    containerColor = scheme.surfaceContainerHighest,
                    contentColor = scheme.primary
                )
            ) {
                Icon(Icons.Rounded.Restore, contentDescription = stringResource(R.string.ui_label_restore))
            }
        }
    }
}

/* ------------------------------------------------------------------------- */
/*                                 RULES TAB                                 */
/* ------------------------------------------------------------------------- */

@Composable
private fun RulesTabContent(uiState: StorageSenseUiState, viewModel: StorageSenseViewModel) {
    val enabled = uiState.smartStorageEnabled
    val forgottenTitle = stringResource(R.string.ui_label_what_counts_as_forgotten)
    val safetyTitle = stringResource(R.string.ui_label_safety_net)
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "enable", contentType = "master") {
            Column {
                SwitchPill(
                    title = stringResource(R.string.ui_label_enable_smart_storage),
                    checked = enabled,
                    onCheckedChange = viewModel::setSmartStorageEnabled,
                    emphasized = false
                )
                Text(
                    text = stringResource(R.string.ui_label_scan_the_library_for_forgotten_tracks_and_run_trash_maintenance_i),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp)
                )
            }
        }

        // Rules that only matter while Smart Storage is on are dimmed and locked when it is off.
        ruleSection(key = "forgotten", title = forgottenTitle, enabled = enabled) {
            OptionsCard(
                title = stringResource(R.string.ui_label_not_played_for),
                subtitle = stringResource(R.string.ui_label_a_track_is_only_suggested_once_it_has_gone_untouched_this_long),
                options = listOf(30 to "1 month", 90 to "3 months", 180 to "6 months", 365 to "1 year", 730 to "2 years"),
                selected = uiState.unplayedDays,
                enabled = enabled,
                onSelect = viewModel::setSmartStorageUnplayedDays
            )
        }
        ruleItem("never_played", enabled) {
            SwitchPill(
                title = stringResource(R.string.ui_label_include_never_played_tracks),
                checked = uiState.includeNeverPlayed,
                enabled = enabled,
                onCheckedChange = viewModel::setSmartStorageIncludeNeverPlayed
            )
        }
        ruleItem("min_size", enabled) {
            OptionsCard(
                title = stringResource(R.string.ui_label_minimum_file_size),
                subtitle = stringResource(R.string.ui_label_skip_small_files_that_would_not_free_meaningful_space),
                options = listOf(0 to "No minimum", 5 to "5 MB", 10 to "10 MB", 25 to "25 MB"),
                selected = uiState.minFileSizeMb,
                enabled = enabled,
                onSelect = viewModel::setSmartStorageMinFileSizeMb
            )
        }

        ruleSection(key = "safety", title = safetyTitle, enabled = enabled) {
            SwitchPill(
                title = stringResource(R.string.ui_label_never_suggest_favourites),
                checked = uiState.neverSuggestFavorites,
                enabled = enabled,
                onCheckedChange = viewModel::setSmartStorageNeverSuggestFavorites
            )
        }
        ruleItem("recent", enabled) {
            OptionsCard(
                title = stringResource(R.string.ui_label_ignore_recently_added),
                subtitle = stringResource(R.string.ui_label_newly_imported_music_is_never_suggested_during_this_window),
                options = listOf(7 to "7 days", 14 to "14 days", 30 to "30 days", 90 to "90 days"),
                selected = uiState.ignoreRecentDays,
                enabled = enabled,
                onSelect = viewModel::setSmartStorageIgnoreRecentDays
            )
        }
        ruleItem("trash_retention", enabled) {
            OptionsCard(
                title = stringResource(R.string.ui_label_keep_in_trash_for),
                subtitle = stringResource(R.string.ui_label_how_long_cleaned_up_tracks_stay_recoverable_before_they_are_delet),
                options = listOf(1 to "1 day", 7 to "7 days", 14 to "14 days", 30 to "30 days", 90 to "90 days"),
                selected = uiState.trashRetentionDays,
                enabled = enabled,
                onSelect = viewModel::setSmartStorageTrashRetentionDays
            )
        }

        // Automation runs on its own, whether or not Smart Storage is on.
        item(key = "automation_title", contentType = "header") {
            SectionTitle("Automation", Modifier.padding(top = 12.dp, start = 4.dp))
        }
        item(key = "stream_ttl", contentType = "options") {
            OptionsCard(
                title = stringResource(R.string.ui_label_clear_old_streams),
                subtitle = stringResource(R.string.ui_label_cached_stream_audio_older_than_this_is_removed_automatically),
                options = listOf(7 to "7 days", 14 to "14 days", 30 to "30 days", 90 to "90 days", 0 to "Never"),
                selected = uiState.streamCacheTtlDays,
                onSelect = viewModel::setStreamCacheTtlDays
            )
        }
        item(key = "stream_size", contentType = "options") {
            OptionsCard(
                title = stringResource(R.string.ui_label_stream_cache_limit),
                subtitle = stringResource(R.string.ui_label_the_most_space_stream_playback_may_keep_on_this_device),
                options = listOf(512 to "500 MB", 1024 to "1 GB", 2048 to "2 GB", 5120 to "5 GB"),
                selected = uiState.streamCacheMaxSizeMb,
                onSelect = viewModel::setStreamCacheMaxSizeMb
            )
        }
        item(key = "prune_search", contentType = "switch") {
            SwitchPill(
                title = stringResource(R.string.ui_label_prune_old_search_history),
                checked = uiState.autoPruneSearchHistory,
                onCheckedChange = viewModel::setAutoPruneSearchHistory
            )
        }
        item(key = "clean_invalid", contentType = "switch") {
            SwitchPill(
                title = stringResource(R.string.ui_label_remove_missing_tracks),
                checked = uiState.autoCleanInvalidSongs,
                onCheckedChange = viewModel::setAutoCleanInvalidSongs
            )
        }
    }
}

private fun LazyListScope.ruleSection(
    key: String,
    title: String,
    enabled: Boolean,
    content: @Composable () -> Unit
) {
    item(key = "${key}_title", contentType = "header") {
        SectionTitle(title, Modifier.padding(top = 12.dp, start = 4.dp))
    }
    ruleItem(key, enabled, content)
}

private fun LazyListScope.ruleItem(key: String, enabled: Boolean, content: @Composable () -> Unit) {
    item(key = key, contentType = key) {
        val alpha by animateFloatAsState(if (enabled) 1f else 0.45f, label = "ruleAlpha")
        Box(Modifier.alpha(alpha)) { content() }
    }
}

/** A titled card with a single-choice list: the chosen row is filled with the secondary container. */
@Composable
private fun <T> OptionsCard(
    title: String,
    subtitle: String,
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    enabled: Boolean = true
) {
    val scheme = MaterialTheme.colorScheme
    Surface(shape = CardShape, color = scheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(start = 12.dp, end = 12.dp, top = 18.dp, bottom = 12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontFamily = GoogleSansRounded,
                fontWeight = FontWeight.Bold,
                color = scheme.onSurface,
                modifier = Modifier.padding(horizontal = 6.dp)
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 6.dp, end = 6.dp, top = 2.dp, bottom = 12.dp)
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                options.forEach { (value, label) ->
                    val isSelected = value == selected
                    val rowColor by animateColorAsState(
                        targetValue = if (isSelected) scheme.secondaryContainer else scheme.surfaceContainerHigh,
                        label = "optionBg"
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .clip(OptionShape)
                            .background(rowColor)
                            .selectable(
                                selected = isSelected,
                                enabled = enabled,
                                role = Role.RadioButton,
                                onClick = { onSelect(value) }
                            )
                            .padding(start = 16.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (isSelected) scheme.onSecondaryContainer else scheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        RadioButton(selected = isSelected, onClick = null, enabled = enabled, modifier = Modifier.padding(12.dp))
                    }
                }
            }
        }
    }
}

/**
 * A full-width switch row. When on (and [emphasized]) the pill fills with the tertiary colour,
 * as in Expressive settings; the master switch stays neutral.
 */
@Composable
private fun SwitchPill(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
    emphasized: Boolean = true
) {
    val scheme = MaterialTheme.colorScheme
    val filled = checked && emphasized
    val container by animateColorAsState(if (filled) scheme.tertiary else scheme.surfaceContainer, label = "pillBg")
    val content by animateColorAsState(if (filled) scheme.onTertiary else scheme.onSurface, label = "pillFg")
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clip(PillShape)
            .background(container)
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange)
            .padding(start = 20.dp, end = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Medium,
            color = content,
            modifier = Modifier.weight(1f)
        )
        Switch(
            checked = checked,
            onCheckedChange = null,
            enabled = enabled,
            thumbContent = if (checked) {
                { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(SwitchDefaults.IconSize)) }
            } else null,
            colors = if (filled) {
                SwitchDefaults.colors(
                    checkedTrackColor = scheme.onTertiary,
                    checkedThumbColor = scheme.tertiary,
                    checkedIconColor = scheme.onTertiary,
                    checkedBorderColor = Color.Transparent
                )
            } else SwitchDefaults.colors()
        )
    }
}

/* ------------------------------------------------------------------------- */
/*                              SHARED PIECES                                */
/* ------------------------------------------------------------------------- */

/** Tonal summary card: icon in a bubble, a small caps label, a big expressive number, a caption. */
@Composable
private fun HeroStatCard(
    icon: ImageVector,
    label: String,
    value: String,
    description: String,
    containerColor: Color,
    contentColor: Color
) {
    Surface(shape = CardShape, color = containerColor, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 22.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconBubble(icon = icon, size = 56, background = contentColor.copy(alpha = 0.12f), tint = contentColor)
            Spacer(Modifier.width(18.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = label.uppercase(Locale.getDefault()),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.2.sp,
                    color = contentColor.copy(alpha = 0.8f)
                )
                Text(text = value, style = rememberHeroNumberStyle(), color = contentColor)
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = contentColor.copy(alpha = 0.8f)
                )
            }
        }
    }
}

/** Centred empty/status card with an icon bubble and an optional action. */
@Composable
private fun StatusCard(
    icon: ImageVector,
    title: String,
    description: String,
    actionLabel: String? = null,
    onAction: () -> Unit = {}
) {
    val scheme = MaterialTheme.colorScheme
    Surface(shape = CardShape, color = scheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            IconBubble(icon = icon, size = 64, background = scheme.surfaceContainerHighest, tint = scheme.onSurfaceVariant)
            Spacer(Modifier.height(18.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                fontFamily = GoogleSansRounded,
                fontWeight = FontWeight.Bold,
                color = scheme.onSurface,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            if (actionLabel != null) {
                Spacer(Modifier.height(20.dp))
                Button(onClick = onAction, contentPadding = PaddingValues(horizontal = 28.dp, vertical = 12.dp)) {
                    Text(actionLabel, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleLarge,
        fontFamily = GoogleSansRounded,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = modifier
    )
}

@Composable
private fun IconBubble(icon: ImageVector, size: Int, background: Color, tint: Color) {
    Box(
        modifier = Modifier
            .size(size.dp)
            .clip(CircleShape)
            .background(background),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size((size * 0.46f).dp))
    }
}

@Composable
private fun Artwork(model: String?, size: Int) {
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .size(size.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(scheme.surfaceContainerHighest),
        contentAlignment = Alignment.Center
    ) {
        if (!model.isNullOrBlank()) {
            AsyncImage(
                model = model,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = scheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun InfoChip(
    text: String,
    container: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
    content: Color = MaterialTheme.colorScheme.onSurfaceVariant
) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Medium,
        color = content,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(container)
            .padding(horizontal = 8.dp, vertical = 3.dp)
    )
}

/** The wide, rounded Google Sans Flex cut used for Home's "Your Mix", sized for a stat. */
@Composable
private fun rememberHeroNumberStyle(): TextStyle = remember {
    TextStyle(
        fontFamily = FontFamily(
            Font(
                resId = R.font.gflex_variable,
                variationSettings = FontVariation.Settings(
                    FontVariation.weight(700),
                    FontVariation.width(152f),
                    FontVariation.Setting("ROND", 100f)
                )
            )
        ),
        fontWeight = FontWeight.Bold,
        fontSize = 32.sp,
        lineHeight = 38.sp
    )
}

/* ------------------------------------------------------------------------- */
/*                                  HELPERS                                  */
/* ------------------------------------------------------------------------- */

private fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    val gb = mb / 1024.0
    return when {
        gb >= 1.0 -> String.format(Locale.US, "%.1f GB", gb)
        mb >= 1.0 -> String.format(Locale.US, "%.1f MB", mb)
        kb >= 1.0 -> String.format(Locale.US, "%.0f KB", kb)
        else -> "$bytes B"
    }
}

private fun formatUnplayedDays(days: Int, isNeverPlayed: Boolean): String {
    if (isNeverPlayed) return "Never played"
    return when {
        days < 30 -> "$days d unplayed"
        days < 365 -> "${days / 30} mo unplayed"
        else -> "${days / 365} yr unplayed"
    }
}
