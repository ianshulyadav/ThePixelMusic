package com.unshoo.pixelmusic.presentation.screens

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.media3.common.util.UnstableApi
import androidx.paging.compose.LazyPagingItems
import com.unshoo.pixelmusic.data.model.LibraryTabId
import com.unshoo.pixelmusic.data.model.Song
import com.unshoo.pixelmusic.data.model.SortOption
import com.unshoo.pixelmusic.data.model.StorageFilter
import com.unshoo.pixelmusic.presentation.viewmodel.PlayerViewModel

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun LibraryFavoritesTab(
    favoriteSongs: LazyPagingItems<Song>,
    isLoading: Boolean = false,
    playerViewModel: PlayerViewModel,
    bottomBarHeight: Dp,
    onMoreOptionsClick: (Song) -> Unit,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    isSelectionMode: Boolean = false,
    selectedSongIds: Set<String> = emptySet(),
    onSongLongPress: (Song) -> Unit = {},
    onSongSelectionToggle: (Song) -> Unit = {},
    getSelectionIndex: (String) -> Int? = { null },
    sortOption: SortOption,
    onLocateCurrentSongVisibilityChanged: (Boolean) -> Unit = {},
    onRegisterLocateCurrentSongAction: ((() -> Unit)?) -> Unit = {},
    storageFilter: StorageFilter = StorageFilter.ALL,
    hasCurrentSong: Boolean = false
) {
    LibrarySongsTab(
        songs = favoriteSongs,
        isLoading = isLoading,
        playerViewModel = playerViewModel,
        bottomBarHeight = bottomBarHeight,
        onMoreOptionsClick = onMoreOptionsClick,
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        sortOption = sortOption,
        isSelectionMode = isSelectionMode,
        selectedSongIds = selectedSongIds,
        onSongLongPress = onSongLongPress,
        onSongSelectionToggle = onSongSelectionToggle,
        getSelectionIndex = getSelectionIndex,
        onLocateCurrentSongVisibilityChanged = onLocateCurrentSongVisibilityChanged,
        onRegisterLocateCurrentSongAction = onRegisterLocateCurrentSongAction,
        storageFilter = storageFilter,
        hasCurrentSong = hasCurrentSong,
        tabId = LibraryTabId.LIKED,
        onPlaySong = { playerViewModel.showAndPlaySongFromFavorites(it) }
    )
}
