package com.unshoo.pixelmusic.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.unshoo.pixelmusic.data.spotify.SpotifySyncStopped
import com.unshoo.pixelmusic.data.spotify.checkSpotifyCooldown
import com.unshoo.pixelmusic.data.spotify.SpotifyAccountRepository
import com.unshoo.pixelmusic.data.spotify.SpotifyAuthRepository
import com.unshoo.pixelmusic.data.spotify.SpotifyPreferences
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import timber.log.Timber
import javax.inject.Inject

@HiltViewModel
class SpotifyLoginViewModel @Inject constructor(
    private val spotifyPreferences: SpotifyPreferences,
    private val spotifyAuthRepository: SpotifyAuthRepository,
    private val spotifyAccountRepository: SpotifyAccountRepository,
) : ViewModel() {

    val isConnected: StateFlow<Boolean> = spotifyPreferences.isConnected
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    sealed interface Step {
        data object Browser : Step
        data object Checking : Step
        data class Confirm(
            val displayName: String?,
            val avatarUrl: String?,
        ) : Step
    }

    private val _step = MutableStateFlow<Step>(Step.Browser)
    val step: StateFlow<Step> = _step.asStateFlow()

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
        _step.value = Step.Checking
        viewModelScope.launch {
            var pendingSession = false
            val outcome = try {
                spotifyPreferences.checkSpotifyCooldown()
                spotifyPreferences.saveSpdc(value)
                pendingSession = true
                if (spotifyAuthRepository.getPersonalToken().isNullOrBlank()) {
                    Outcome.SESSION_REFUSED
                } else {
                    pendingSession = false
                    // Keep pending so Accounts can backfill if this short lookup fails or returns null.
                    spotifyPreferences.markProfilePending()
                    val profile = withTimeoutOrNull(PROFILE_LOOKUP_TIMEOUT_MS) {
                        try {
                            spotifyAccountRepository.fetchUserProfile()
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: SpotifySyncStopped) {
                            throw e
                        } catch (_: Exception) {
                            null
                        }
                    }
                    if (!profile?.displayName.isNullOrBlank()) {
                        spotifyPreferences.saveDisplayName(profile?.displayName)
                    }
                    if (!profile?.avatarUrl.isNullOrBlank()) {
                        spotifyPreferences.saveAvatarUrl(profile?.avatarUrl)
                    }
                    _step.value = Step.Confirm(
                        displayName = profile?.displayName,
                        avatarUrl = profile?.avatarUrl,
                    )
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
            if (outcome != Outcome.CONNECTED) {
                _step.value = Step.Browser
            }
            onDone(outcome)
        }
    }

    fun resetToBrowser(clearSession: Boolean) {
        _step.value = Step.Browser
        if (clearSession) {
            clearConnection()
        }
    }

    fun clearConnection() {
        viewModelScope.launch {
            spotifyPreferences.clearConnection()
        }
    }

    private companion object {
        const val PROFILE_LOOKUP_TIMEOUT_MS = 4_000L
    }

}
