package com.unshoo.pixelmusic.presentation.viewmodel

import androidx.lifecycle.viewModelScope
import androidx.paging.cachedIn
import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.launch

@HiltViewModel
class LibraryViewModel @Inject constructor(
    private val libraryStateHolder: LibraryStateHolder
) : ViewModel() {

    val songsPagingFlow = libraryStateHolder.songsPagingFlow.cachedIn(viewModelScope)

    val albumsPagingFlow = libraryStateHolder.albumsPagingFlow.cachedIn(viewModelScope)

    val artistsPagingFlow = libraryStateHolder.artistsPagingFlow.cachedIn(viewModelScope)

    val favoritesPagingFlow = libraryStateHolder.favoritesPagingFlow.cachedIn(viewModelScope)

    val favoriteSongCountFlow = libraryStateHolder.favoriteSongCountFlow

    val isLoadingLibrary = libraryStateHolder.isLoadingLibrary
    val showAlbumsForYou = libraryStateHolder.showAlbumsForYou
    val isYouTubeAlbumSessionActive = libraryStateHolder.isYouTubeAlbumSessionActive
    val recommendedAlbums = libraryStateHolder.recommendedAlbums

    fun refreshAlbumRecommendations() = libraryStateHolder.refreshAlbumRecommendations()

    fun setShowAlbumsForYou(enabled: Boolean) {
        viewModelScope.launch { libraryStateHolder.setShowAlbumsForYou(enabled) }
    }
}
