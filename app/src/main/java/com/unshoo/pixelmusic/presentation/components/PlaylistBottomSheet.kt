package com.unshoo.pixelmusic.presentation.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MediumExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.unshoo.pixelmusic.R
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.media3.common.util.UnstableApi
import com.unshoo.pixelmusic.data.model.Song
import com.unshoo.pixelmusic.utils.YouTubeIdUtils
import com.unshoo.pixelmusic.presentation.components.subcomps.LibraryActionRow
import com.unshoo.pixelmusic.presentation.screens.CreatePlaylistDialog
import com.unshoo.pixelmusic.presentation.viewmodel.PlayerViewModel
import com.unshoo.pixelmusic.presentation.viewmodel.PlaylistUiState
import com.unshoo.pixelmusic.presentation.viewmodel.PlaylistViewModel
import com.unshoo.pixelmusic.ui.theme.GoogleSansRounded

@androidx.annotation.OptIn(UnstableApi::class)
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
fun PlaylistBottomSheet(
    playlistUiState: PlaylistUiState,
    songs: List<Song>,
    onDismiss: () -> Unit,
    bottomBarHeight: Dp,
    playerViewModel: PlayerViewModel,
    playlistViewModel: PlaylistViewModel = hiltViewModel(),
    currentPlaylistId: String? = null
) {
    val context = LocalContext.current
    var showCreatePlaylistDialog by remember { mutableStateOf(false) }

    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { true }
    )

    var searchQuery by remember { mutableStateOf("") }
    val filteredPlaylists = remember(searchQuery, playlistUiState.playlists) {
        if (searchQuery.isBlank()) playlistUiState.playlists
        else playlistUiState.playlists.filter { it.name.contains(searchQuery, true) }
    }
    val hasActiveAiProviderApiKey by playerViewModel.hasActiveAiProviderApiKey.collectAsStateWithLifecycle()

    val selectedPlaylists = remember(songs) { mutableStateMapOf<String, Boolean>() }
    var membershipReady by remember(songs, playlistUiState.playlists) { mutableStateOf(songs.size != 1) }

    LaunchedEffect(playlistUiState.playlists, songs) {
        if (songs.size == 1) {
            val song = songs.first()
            val candidateIds = playlistSongIds(song.id, song.youtubeId, song.contentUriString)

            // A playlist can contain thousands of IDs. Do not scan them on the opening frame.
            val memberships = withContext(Dispatchers.Default) {
                playlistUiState.playlists.filter { playlist ->
                    playlist.songIds.any { id -> id in candidateIds }
                }.map { it.id }
            }
            // Preserve checkbox changes made while the lookup was running.
            memberships.forEach { id ->
                if (id !in selectedPlaylists) selectedPlaylists[id] = true
            }
            membershipReady = true
        }
    }

    val hasSelection by remember(selectedPlaylists) {
        derivedStateOf { selectedPlaylists.values.any { it } }
    }
    val isAnyPlaylistSelected = membershipReady && hasSelection

    val alpha by animateFloatAsState(
        targetValue = if (isAnyPlaylistSelected) 1f else 0.4f,
        label = "fab_alpha"
    )

    PlayerChildSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        contentWindowInsets = {
            BottomSheetDefaults.modalWindowInsets.union(
                WindowInsets.statusBarsIgnoringVisibility.only(WindowInsetsSides.Top)
            )
        } // Manejo de insets como el teclado
    ) {
        val embedded = LocalPlayerOptionPage.current
        Box(modifier = Modifier.fillMaxSize()) {
            Column {
                if (!embedded || !WindowInsets.isImeVisible) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                horizontal = if (embedded) 16.dp else 26.dp,
                                vertical = if (embedded) 4.dp else 8.dp
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            if (songs.size > 1) {
                                stringResource(R.string.playlist_picker_add_songs_title, songs.size)
                            } else {
                                stringResource(R.string.playlist_picker_select_playlists)
                            },
                            modifier = Modifier.weight(1f),
                            style = if (embedded) MaterialTheme.typography.titleLarge else MaterialTheme.typography.displaySmall,
                            fontFamily = GoogleSansRounded
                        )
                        if (embedded) {
                            val createLabel = stringResource(R.string.cd_create_new_playlist)
                            val colors = MaterialTheme.colorScheme
                            Box(
                                Modifier.height(48.dp).padding(start = 8.dp)
                                    .semantics { contentDescription = createLabel }
                                    .optionPress(colors.primary) { showCreatePlaylistDialog = true },
                                contentAlignment = Alignment.Center,
                            ) {
                                Row(
                                    Modifier.background(colors.primaryContainer, CircleShape)
                                        .padding(start = 9.dp, end = 12.dp, top = 7.dp, bottom = 7.dp),
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, null, Modifier.size(18.dp),
                                        tint = colors.onPrimaryContainer)
                                    Text(stringResource(R.string.library_action_new), style = MaterialTheme.typography.labelMedium,
                                        color = colors.onPrimaryContainer, maxLines = 1)
                                }
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = searchQuery,
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                        disabledIndicatorColor = Color.Transparent,
                        unfocusedTrailingIconColor = Color.Transparent,
                        focusedSupportingTextColor = Color.Transparent,
                    ),
                    onValueChange = { searchQuery = it },
                    label = { Text(stringResource(R.string.search_playlists_hint)) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    shape = CircleShape,
                    singleLine = true,
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) IconButton(onClick = {
                            searchQuery = ""
                        }) { Icon(Icons.Filled.Clear, null) }
                    }
                )

                if (!embedded) {
                    LibraryActionRow(
                        modifier = Modifier.padding(
                            top = 10.dp,
                            start = 10.dp,
                            end = 10.dp
                        ),
                        onMainActionClick = {
                            showCreatePlaylistDialog = true
                        },
                        showSortButton = false,
                        showImportButton = false,
                        onSortClick = { },
                        isPlaylistTab = true,
                        isFoldersTab = false,
                        currentFolder = null,
                        folderRootPath = "",
                        folderRootLabel = "Internal Storage",
                        onFolderClick = { },
                        onNavigateBack = { }
                    )

                    Spacer(modifier = Modifier.height(8.dp))
                }

                PlaylistContainer(
                    playlistUiState = playlistUiState,
                    isRefreshing = false,
                    onRefresh = { },
                    bottomBarHeight = bottomBarHeight,
                    navController = null,
                    playerViewModel = playerViewModel,
                    isAddingToPlaylist = true,
                    currentSong = songs.firstOrNull() ?: Song.emptySong(), // Fallback safe
                    filteredPlaylists = filteredPlaylists,
                    selectedPlaylists = selectedPlaylists
                )

                CreatePlaylistDialog(
                    playerViewModel = playerViewModel,
                    visible = showCreatePlaylistDialog,
                    onDismiss = { showCreatePlaylistDialog = false },
                    onGenerateClick = {
                        showCreatePlaylistDialog = false
                        if (hasActiveAiProviderApiKey) {
                            playerViewModel.showAiPlaylistSheet()
                        } else {
                            playerViewModel.sendToast(context.getString(R.string.toast_set_gemini_api_key_first))
                        }
                    },
                    onCreate = { name, imageUri, color, icon, songIds, cropScale, cropPanX, cropPanY, shapeType, d1, d2, d3, d4, smartRuleKey, privacyStatus ->
                        playlistViewModel.createPlaylist(
                            name = name,
                            coverImageUri = imageUri,
                            coverColor = color,
                            coverIcon = icon,
                            songIds = songIds,
                            songs = if (smartRuleKey != null) emptyList() else songs,
                            privacyStatus = privacyStatus,
                            cropScale = cropScale,
                            cropPanX = cropPanX,
                            cropPanY = cropPanY,
                            isAiGenerated = false,
                            isQueueGenerated = false,
                            coverShapeType = shapeType,
                            coverShapeDetail1 = d1,
                            coverShapeDetail2 = d2,
                            coverShapeDetail3 = d3,
                            coverShapeDetail4 = d4,
                            smartRuleKey = smartRuleKey
                        )
                        showCreatePlaylistDialog = false
                        onDismiss()
                        playerViewModel.sendToast(context.getString(R.string.toast_playlist_created))
                    }
                )
            }

            MediumExtendedFloatingActionButton(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(bottom = 18.dp, end = 8.dp)
                    .graphicsLayer {
                        this.alpha = alpha
                    },
                shape = CircleShape,
                onClick = {
                    if (!isAnyPlaylistSelected) return@MediumExtendedFloatingActionButton

                    if (songs.size == 1) {
                         playlistViewModel.addOrRemoveSongFromPlaylists(
                            songs.first(),
                            selectedPlaylists.filter { it.value }.keys.toList(),
                            currentPlaylistId
                        )
                    } else {
                         // Batch add
                         val selectedPlaylistIds = selectedPlaylists.filter { it.value }.keys.toList()
                         if (selectedPlaylistIds.isNotEmpty()) {
                             playlistViewModel.addSongsToPlaylists(
                                 songs,
                                 selectedPlaylistIds
                             )
                         }
                    }
                    onDismiss()
                    playerViewModel.sendToast(context.getString(R.string.presentation_batch_f_saved))
                    playerViewModel.multiSelectionStateHolder.clearSelection()
                },
                icon = { Icon(Icons.Rounded.Save, contentDescription = null) },
                text = { Text(stringResource(if (songs.size > 1) R.string.ui_label_add else R.string.action_save)) },
            )
        }
    }
}

// Older playlists may store a raw video ID, a prefixed ID, or its unified database ID.
internal fun playlistSongIds(id: String, youtubeId: String?, uri: String): Set<String> = buildSet {
    add(id)
    val video = youtubeId?.takeIf { it.isNotBlank() } ?: when {
        id.startsWith("youtube_") -> id.removePrefix("youtube_")
        uri.startsWith("youtube://") -> uri.removePrefix("youtube://")
        else -> return@buildSet
    }
    if (video.isBlank()) return@buildSet
    add(video)
    add("youtube_$video")
    add(YouTubeIdUtils.toUnifiedSongId(video).toString())
}
