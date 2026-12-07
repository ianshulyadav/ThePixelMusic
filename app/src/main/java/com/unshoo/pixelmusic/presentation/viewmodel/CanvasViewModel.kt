package com.unshoo.pixelmusic.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.unshoo.pixelmusic.data.model.Song
import com.unshoo.pixelmusic.data.preferences.CANVAS_ORDER_SPOTIFY_FIRST
import com.unshoo.pixelmusic.data.preferences.CANVAS_ORDER_SPOTIFY_FIRST
import com.unshoo.pixelmusic.data.preferences.UserPreferencesRepository
import com.unshoo.pixelmusic.data.repository.CanvasRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/** Supplies the experimental canvas video for the full player. */
@HiltViewModel
class CanvasViewModel @Inject constructor(
    userPreferencesRepository: UserPreferencesRepository,
    private val canvasRepository: CanvasRepository
) : ViewModel() {

    val enabled: StateFlow<Boolean> = userPreferencesRepository.animatedCanvasEnabledFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val sourceOrder: StateFlow<String> = userPreferencesRepository.canvasSourceOrderFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, CANVAS_ORDER_SPOTIFY_FIRST)

    suspend fun canvasUrlFor(song: Song, order: String): String? = canvasRepository.findCanvasUrl(
        spotifyFirst = order == CANVAS_ORDER_SPOTIFY_FIRST,
        title = song.title,
        artist = song.displayArtist.ifBlank { song.artist },
        album = song.album,
        durationMillis = song.duration
    )
}
