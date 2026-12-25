package com.unshoo.pixelmusic.presentation.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import androidx.paging.PagingData
import androidx.paging.compose.collectAsLazyPagingItems
import com.unshoo.pixelmusic.R
import com.unshoo.pixelmusic.data.model.LibraryTabId
import com.unshoo.pixelmusic.data.model.Song
import com.unshoo.pixelmusic.data.model.StorageFilter
import com.unshoo.pixelmusic.presentation.components.getDisplayTitle
import com.unshoo.pixelmusic.presentation.viewmodel.CloudDownloadsViewModel
import com.unshoo.pixelmusic.presentation.viewmodel.LibraryViewModel
import com.unshoo.pixelmusic.presentation.viewmodel.PlayerViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.flowOf
import timber.log.Timber

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
internal fun LibraryOfflineSongsTab(
    tab: LibraryTabId,
    isSelected: Boolean,
    libraryViewModel: LibraryViewModel,
    playerViewModel: PlayerViewModel,
    bottomBarHeight: Dp,
    hasCurrentSong: Boolean,
    onMoreOptionsClick: (Song) -> Unit
) {
    var refreshCount by remember { mutableIntStateOf(0) }
    val songs: List<Song>
    val isRefreshing: Boolean
    if (tab == LibraryTabId.CACHED) {
        var cachedSongs by remember { mutableStateOf<List<Song>?>(null) }
        var loadFailed by remember { mutableStateOf(false) }
        var loading by remember { mutableStateOf(true) }
        LaunchedEffect(isSelected, refreshCount) {
            if (!isSelected) return@LaunchedEffect
            loading = true
            loadFailed = false
            try {
                cachedSongs = libraryViewModel.loadCachedSongs()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                Timber.w(failure, "Could not load the playback cache")
                loadFailed = true
            } finally {
                loading = false
            }
        }
        if (loadFailed && cachedSongs == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(stringResource(R.string.library_error_loading_songs))
                    TextButton(onClick = { refreshCount++ }) { Text(stringResource(R.string.library_retry)) }
                }
            }
            return
        }
        if (loading && cachedSongs == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return
        }
        songs = cachedSongs.orEmpty()
        isRefreshing = loading
    } else {
        val downloadsViewModel: CloudDownloadsViewModel = hiltViewModel()
        val downloads by downloadsViewModel.uiState.collectAsStateWithLifecycle()
        if (downloads.isLoading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return
        }
        songs = remember(downloads.completedDownloads) { downloads.completedDownloads.map { it.song } }
        isRefreshing = false
    }

    if (songs.isEmpty()) {
        LibraryExpressiveEmptyState(
            tabId = tab,
            storageFilter = StorageFilter.ALL,
            bottomBarHeight = bottomBarHeight
        )
        return
    }

    val pagedSongs = remember(songs) { flowOf(PagingData.from(songs)) }.collectAsLazyPagingItems()
    val tabTitle = tab.getDisplayTitle()
    LibrarySongsTab(
        songs = pagedSongs,
        isLoading = false,
        playerViewModel = playerViewModel,
        bottomBarHeight = bottomBarHeight,
        onMoreOptionsClick = onMoreOptionsClick,
        isRefreshing = isRefreshing,
        onRefresh = { if (tab == LibraryTabId.CACHED) refreshCount++ },
        sortOption = tab.defaultSort,
        hasCurrentSong = hasCurrentSong,
        tabId = tab,
        onPlaySong = { song -> playerViewModel.playSongs(songs, song, tabTitle) }
    )
}
