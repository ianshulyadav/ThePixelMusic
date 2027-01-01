@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.unshoo.pixelmusic.presentation.components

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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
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
import androidx.compose.runtime.remember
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
import androidx.core.view.HapticFeedbackConstantsCompat
import com.unshoo.pixelmusic.R
import com.unshoo.pixelmusic.data.model.OnlineLyricsProvider
import com.unshoo.pixelmusic.presentation.utils.LocalAppHapticsConfig
import com.unshoo.pixelmusic.presentation.utils.performAppCompatHapticFeedback
import com.unshoo.pixelmusic.ui.theme.GoogleSansRounded
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

@Composable
fun ReorderOnlineLyricsSheet(
    currentOrder: String,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val initialKeys = remember(currentOrder) {
        OnlineLyricsProvider.parseOrder(currentOrder).map { it.storageKey }
    }
    var orderedKeys by rememberSaveable(initialKeys) { mutableStateOf(initialKeys) }
    var showResetDialog by rememberSaveable { mutableStateOf(false) }
    val providers = remember(orderedKeys) {
        orderedKeys.mapNotNull(OnlineLyricsProvider::fromStorageKey)
    }
    val colors = MaterialTheme.colorScheme

    val listState = rememberLazyListState()
    val view = LocalView.current
    val haptics = LocalAppHapticsConfig.current
    val reorderableState = rememberReorderableLazyListState(listState) { from, to ->
        val fromIndex = (from.key as? String)?.let(orderedKeys::indexOf) ?: -1
        val toIndex = (to.key as? String)?.let(orderedKeys::indexOf) ?: -1
        if (fromIndex >= 0 && toIndex >= 0 && fromIndex != toIndex) {
            orderedKeys = orderedKeys.toMutableList().apply {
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
                            stringResource(R.string.online_lyrics_order),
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
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(9.dp)
                    ) {
                        item(key = "instructions") {
                            Text(
                                stringResource(R.string.reorder_online_lyrics_instructions),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.onSurfaceVariant
                            )
                        }
                        itemsIndexed(providers, key = { _, provider -> provider.storageKey }) { index, provider ->
                            ReorderableItem(reorderableState, key = provider.storageKey) { isDragging ->
                                OnlineLyricsProviderRow(
                                    rank = index + 1,
                                    provider = provider,
                                    isDragging = isDragging,
                                    modifier = Modifier.animateItem(),
                                    dragHandle = Modifier.draggableHandle(
                                        onDragStarted = {
                                            performAppCompatHapticFeedback(
                                                view,
                                                haptics,
                                                HapticFeedbackConstantsCompat.GESTURE_START
                                            )
                                        }
                                    )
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
                            onSave(OnlineLyricsProvider.serialize(providers))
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
            text = { Text(stringResource(R.string.reorder_online_lyrics_reset_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        orderedKeys = OnlineLyricsProvider.defaultOrder.map { it.storageKey }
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
private fun OnlineLyricsProviderRow(
    rank: Int,
    provider: OnlineLyricsProvider,
    isDragging: Boolean,
    modifier: Modifier = Modifier,
    dragHandle: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = colors.surfaceVariant,
        contentColor = colors.onSurface,
        shadowElevation = if (isDragging) com.unshoo.pixelmusic.ui.theme.rememberMinimalShadow(
            com.unshoo.pixelmusic.ui.theme.MinimalShadows.Floating
        ) else 0.dp
    ) {
        Row(
            modifier = Modifier.heightIn(min = 68.dp).padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = dragHandle.size(44.dp).background(colors.surfaceContainerLowest, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Rounded.DragIndicator,
                    contentDescription = stringResource(R.string.cd_drag_handle)
                )
            }
            Box(
                modifier = Modifier.size(36.dp).background(
                    if (rank == 1) colors.primaryContainer else colors.secondaryContainer,
                    CircleShape
                ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = rank.toString(),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = if (rank == 1) colors.onPrimaryContainer else colors.onSecondaryContainer
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = provider.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    fontFamily = GoogleSansRounded,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = provider.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
