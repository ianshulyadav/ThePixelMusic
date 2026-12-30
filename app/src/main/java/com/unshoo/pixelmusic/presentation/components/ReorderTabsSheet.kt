@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.unshoo.pixelmusic.presentation.components

import androidx.core.view.HapticFeedbackConstantsCompat
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MediumExtendedFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.unshoo.pixelmusic.R
import com.unshoo.pixelmusic.data.model.LibraryTabId
import com.unshoo.pixelmusic.presentation.components.getDisplayTitle
import com.unshoo.pixelmusic.presentation.utils.LocalAppHapticsConfig
import com.unshoo.pixelmusic.presentation.utils.performAppCompatHapticFeedback
import com.unshoo.pixelmusic.ui.theme.GoogleSansRounded
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

@Composable
fun ReorderTabsSheet(
    tabs: List<String>,
    onSave: (List<String>) -> Unit,
    onDismiss: () -> Unit
) {
    var visibleTabs by rememberSaveable(tabs) { mutableStateOf(tabs) }
    var showResetDialog by rememberSaveable { mutableStateOf(false) }
    val visible = visibleTabs.map { LibraryTabId.fromStorageKey(it) }
    val hidden = LibraryTabId.entries.filter { it !in visible }
    val colors = MaterialTheme.colorScheme

    val listState = rememberLazyListState()
    val view = LocalView.current
    val haptics = LocalAppHapticsConfig.current
    val reorderableState = rememberReorderableLazyListState(listState) { from, to ->
        // Section headings and hidden tabs share the list with the draggable rows.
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
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = colors.surface) {
            Box(
                modifier = Modifier.windowInsetsPadding(WindowInsets.safeDrawing).fillMaxSize(),
                contentAlignment = Alignment.TopCenter
            ) {
                Column(Modifier.widthIn(max = 560.dp).fillMaxSize()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onDismiss,
                            colors = IconButtonDefaults.iconButtonColors(containerColor = colors.surfaceContainerLowest)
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
                            overflow = TextOverflow.Ellipsis
                        )
                        IconButton(
                            onClick = { showResetDialog = true },
                            colors = IconButtonDefaults.iconButtonColors(
                                containerColor = colors.secondaryContainer,
                                contentColor = colors.onSecondaryContainer
                            )
                        ) {
                            Icon(
                                painterResource(R.drawable.outline_restart_alt_24),
                                contentDescription = stringResource(R.string.cd_reset)
                            )
                        }
                    }

                    LazyColumn(
                        state = listState,
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 22.dp, bottom = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(9.dp)
                    ) {
                        item(key = "instructions") {
                            Text(
                                stringResource(R.string.reorder_tabs_instructions),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.onSurfaceVariant
                            )
                        }
                        item(key = "visible") {
                            LibraryTabSection(R.string.reorder_tabs_visible, visible.size)
                        }
                        items(visible, key = { it.storageKey }) { tab ->
                            ReorderableItem(reorderableState, key = tab.storageKey) { isDragging ->
                                LibraryTabEditorRow(
                                    tab = tab,
                                    visible = true,
                                    canChangeVisibility = visible.size > 1,
                                    onToggle = { visibleTabs = visibleTabs - tab.storageKey },
                                    modifier = Modifier.animateItem(),
                                    isDragging = isDragging,
                                    dragHandle = Modifier.draggableHandle(
                                        enabled = visible.size > 1,
                                        onDragStarted = {
                                            performAppCompatHapticFeedback(
                                                view, haptics, HapticFeedbackConstantsCompat.GESTURE_START
                                            )
                                        }
                                    )
                                )
                            }
                        }
                        item(key = "separator") {
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 16.dp),
                                color = colors.outlineVariant
                            )
                        }
                        item(key = "hidden") {
                            LibraryTabSection(R.string.reorder_tabs_hidden, hidden.size)
                        }
                        items(hidden, key = { it.storageKey }) { tab ->
                            LibraryTabEditorRow(
                                tab = tab,
                                visible = false,
                                onToggle = { visibleTabs = visibleTabs + tab.storageKey },
                                modifier = Modifier.animateItem()
                            )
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
                        text = { Text(stringResource(R.string.action_done)) }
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
                        visibleTabs = LibraryTabId.defaultKeys
                        showResetDialog = false
                    }
                ) { Text(stringResource(R.string.action_reset)) }
            },
            dismissButton = {
                TextButton(onClick = { showResetDialog = false }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }
}

@Composable
private fun LibraryTabSection(@StringRes title: Int, count: Int) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            stringResource(title),
            modifier = Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleLarge,
            fontFamily = GoogleSansRounded,
            fontWeight = FontWeight.Bold
        )
        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer) {
            Text(
                text = "%d".format(count),
                modifier = Modifier.padding(horizontal = 13.dp, vertical = 4.dp),
                style = MaterialTheme.typography.labelLarge
            )
        }
    }
}

@Composable
private fun LibraryTabEditorRow(
    tab: LibraryTabId,
    visible: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    canChangeVisibility: Boolean = true,
    isDragging: Boolean = false,
    dragHandle: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val title = tab.getDisplayTitle()

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = CircleShape,
        color = if (visible) colors.surfaceVariant else colors.surfaceContainerLowest,
        contentColor = colors.onSurface,
        shadowElevation = if (isDragging) com.unshoo.pixelmusic.ui.theme.rememberMinimalShadow(
            com.unshoo.pixelmusic.ui.theme.MinimalShadows.Floating
        ) else 0.dp
    ) {
        Row(
            modifier = Modifier.heightIn(min = 66.dp).padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (visible) {
                Box(
                    modifier = dragHandle.size(44.dp).background(colors.surfaceContainerLowest, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Rounded.DragIndicator,
                        contentDescription = stringResource(R.string.cd_drag_handle)
                    )
                }
            }
            Box(
                modifier = Modifier.size(44.dp).background(
                    if (visible) colors.secondaryContainer else colors.surfaceVariant,
                    CircleShape
                ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painterResource(tab.libraryTabIconRes()),
                    contentDescription = null,
                    tint = if (visible) colors.onSecondaryContainer else colors.onSurfaceVariant
                )
            }
            Text(
                title,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleMedium,
                fontFamily = GoogleSansRounded,
                fontWeight = if (visible) FontWeight.Bold else FontWeight.Medium
            )
            IconButton(
                onClick = onToggle,
                enabled = canChangeVisibility,
                colors = IconButtonDefaults.iconButtonColors(
                    containerColor = if (visible) colors.surfaceContainerLowest else colors.secondaryContainer,
                    contentColor = if (visible) colors.onSurface else colors.onSecondaryContainer
                )
            ) {
                Icon(
                    imageVector = if (visible) Icons.Rounded.Remove else Icons.Rounded.Add,
                    contentDescription = stringResource(
                        if (visible) R.string.reorder_tabs_hide else R.string.reorder_tabs_show,
                        title
                    )
                )
            }
        }
    }
}

@DrawableRes
internal fun LibraryTabId.libraryTabIconRes(): Int = when (this) {
    LibraryTabId.SONGS -> R.drawable.rounded_music_note_24
    LibraryTabId.ALBUMS -> R.drawable.rounded_album_24
    LibraryTabId.ARTISTS -> R.drawable.rounded_artist_24
    LibraryTabId.PLAYLISTS -> R.drawable.rounded_playlist_play_24
    LibraryTabId.FOLDERS -> R.drawable.rounded_folder_24
    LibraryTabId.LIKED -> R.drawable.round_favorite_24
    LibraryTabId.CACHED -> R.drawable.library_cached
    LibraryTabId.DOWNLOADS -> R.drawable.ic_auto_downloads
}
