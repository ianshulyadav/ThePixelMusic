package com.unshoo.pixelmusic.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.unshoo.pixelmusic.data.spotify.SpotifySyncStopped
import com.unshoo.pixelmusic.data.spotify.checkSpotifyCooldown
import com.unshoo.pixelmusic.data.spotify.SpotifyAuthRepository
import com.unshoo.pixelmusic.data.spotify.SpotifyPreferences
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import timber.log.Timber
import javax.inject.Inject

@HiltViewModel
class SpotifyLoginViewModel @Inject constructor(
    private val spotifyPreferences: SpotifyPreferences,
    private val spotifyAuthRepository: SpotifyAuthRepository,
) : ViewModel() {

    val isConnected: StateFlow<Boolean> = spotifyPreferences.isConnected
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    private var verifying = false

    sealed interface Outcome {
        data object CONNECTED : Outcome
        data object SESSION_REFUSED : Outcome
        data object FAILED : Outcome
        data class Stopped(val reason: String) : Outcome
    }

    fun saveSpdc(value: String, onDone: (Outcome) -> Unit) {
        if (verifying) return
        verifying = true
        viewModelScope.launch {
            var pendingSession = false
            val outcome = try {
                spotifyPreferences.checkSpotifyCooldown()
                spotifyPreferences.saveSpdc(value)
                pendingSession = true
                if (spotifyAuthRepository.getPersonalToken().isNullOrBlank()) {
                    Outcome.SESSION_REFUSED
                } else {
                    // Name lookup belongs to Accounts and must never delay a successful login.
                    pendingSession = false
                    spotifyPreferences.markProfilePending()
                    Outcome.CONNECTED
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: SpotifySyncStopped) {
                Outcome.Stopped(e.message ?: "Spotify sign-in paused")
            } catch (e: Exception) {
                Timber.w("Spotify sign-in could not be completed")
                Outcome.FAILED
            } finally {
                verifying = false
                if (pendingSession) {
                    kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
                        spotifyPreferences.clearUnverifiedSession()
                    }
                }
            }
            onDone(outcome)
        }
    }

    fun clearConnection() {
        viewModelScope.launch {
            spotifyPreferences.clearConnection()
        }
    }

}
