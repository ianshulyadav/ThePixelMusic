package com.unshoo.pixelmusic.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.unshoo.pixelmusic.data.model.Song
import com.unshoo.pixelmusic.data.preferences.CANVAS_MODE_ACCOUNT
import com.unshoo.pixelmusic.data.spotify.SpotifyPreferences
import kotlinx.coroutines.flow.combine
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
    spotifyPreferences: SpotifyPreferences,
    private val canvasRepository: CanvasRepository
) : ViewModel() {

    val enabled: StateFlow<Boolean> = userPreferencesRepository.animatedCanvasEnabledFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    // Wait for both settings before starting a lookup. A disconnected account keeps the still cover.
    val sourceMode: StateFlow<String?> = combine(
        spotifyPreferences.canvasMode(userPreferencesRepository.canvasSourceModeFlow),
        spotifyPreferences.isConnected,
    ) { mode, connected ->
        mode.takeUnless { it == CANVAS_MODE_ACCOUNT && !connected }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val sourceOrder: StateFlow<String> = userPreferencesRepository.canvasSourceOrderFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, CANVAS_ORDER_SPOTIFY_FIRST)

    suspend fun canvasUrlFor(song: Song, mode: String, order: String): String? = canvasRepository.findCanvasUrl(
        mode = mode,
        spotifyFirst = order == CANVAS_ORDER_SPOTIFY_FIRST,
        title = song.title,
        artist = song.displayArtist.ifBlank { song.artist },
        album = song.album,
        durationMillis = song.duration
    )
}
