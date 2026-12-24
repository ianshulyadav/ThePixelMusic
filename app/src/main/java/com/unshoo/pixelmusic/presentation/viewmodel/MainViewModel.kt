package com.unshoo.pixelmusic.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.unshoo.pixelmusic.data.preferences.UserPreferencesRepository
import com.unshoo.pixelmusic.data.repository.MusicRepository
import com.unshoo.pixelmusic.data.worker.SyncManager
import com.unshoo.pixelmusic.data.worker.SyncProgress
import com.unshoo.pixelmusic.utils.LogUtils
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import javax.inject.Inject
import com.unshoo.pixelmusic.data.preferences.PlaylistPreferencesRepository
import unshoo.ianshulyadav.pixelmusic.innertube.YouTube

@HiltViewModel
class MainViewModel @Inject constructor(
    private val syncManager: SyncManager,
    private val datastoreRepository: com.unshoo.pixelmusic.data.remote.youtube.DatastoreRepository,
    private val playlistPreferencesRepository: PlaylistPreferencesRepository,
    private val youTubeLibrarySyncManager: com.unshoo.pixelmusic.data.worker.YouTubeLibrarySyncManager,
    musicRepository: MusicRepository,
    userPreferencesRepository: UserPreferencesRepository
) : ViewModel() {

    private var lastKnownCookie: String? = null
    private var profileRefreshJob: Job? = null

    init {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            playlistPreferencesRepository.pruneExpiredPlaylists()
        }
        viewModelScope.launch {
            YouTube.authStateFlow
                .distinctUntilChanged { old, new -> old.sameAccountAs(new) }
                .collect { session ->
                    val rawCookie = session.cookie.orEmpty()
                    val isInitialValue = lastKnownCookie == null
                    if (isInitialValue && !session.hasLoginCookie) return@collect
                    lastKnownCookie = rawCookie
                    if (session.hasLoginCookie) {
                        refreshProfile(session, rawCookie, delayForColdStart = isInitialValue)
                    } else {
                        profileRefreshJob?.cancel()
                        profileRefreshJob = null
                        com.unshoo.pixelmusic.data.remote.youtube.YouTubePremiumStatus.clear()
                        datastoreRepository.saveYtProfile("", "", "")
                        datastoreRepository.clearYtPremiumState()
                    }
                }
        }
    }

    private fun refreshProfile(
        session: unshoo.ianshulyadav.pixelmusic.innertube.PlaybackAuthState,
        cookie: String,
        delayForColdStart: Boolean,
    ) {
        profileRefreshJob?.cancel()
        profileRefreshJob = viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            com.unshoo.pixelmusic.utils.AppReadinessSignal.awaitReady()
            if (delayForColdStart) delay(10_000L)
            if (lastKnownCookie != cookie) return@launch
            try {
                unshoo.ianshulyadav.pixelmusic.innertube.YouTube.accountInfo()
                    .onSuccess { info ->
                        datastoreRepository.saveYtProfile(
                            name = info.name,
                            handle = info.channelHandle ?: "",
                            avatarUrl = info.thumbnailUrl ?: ""
                        )
                        info.isPremium?.let { isPremium ->
                            com.unshoo.pixelmusic.data.remote.youtube.YouTubePremiumStatus.recordChecked(
                                session,
                                isPremium,
                            )
                        }
                    }
                    .onFailure { error ->
                        LogUtils.e(this@MainViewModel, error, "Failed to fetch YouTube account info")
                    }
            } catch (error: Exception) {
                LogUtils.e(this@MainViewModel, error, "Error fetching YouTube account info")
            }

            // Low-priority gentle background sync for playlists & library when account is connected.
            // syncNow() internally enforces a 10-minute interval, uses boundary detection (skipping unchanged playlists),
            // and yields between pages so it never overheats the CPU or causes UI stutters.
            try {
                delay(4_000L) // Wait for UI to settle after startup
                youTubeLibrarySyncManager.syncNow(force = false)
            } catch (_: Exception) {}
        }
    }

    val isSetupComplete: StateFlow<Boolean?> = userPreferencesRepository.initialSetupDoneFlow
        .map { it as Boolean? }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = null
        )

    val hasCompletedInitialSync: StateFlow<Boolean> = userPreferencesRepository.lastSyncTimestampFlow
        .map { it > 0L }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = true // 乐观策略：默认已同步
        )

    /**
     * Un Flow que emite `true` si el SyncWorker está encolado o en ejecución.
     * Ideal para mostrar un indicador de carga.
     */
    val isSyncing: StateFlow<Boolean> = syncManager.isSyncing
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = false
        )

    /**
     * Flow that exposes detailed sync progress including file count and phase.
     */
    val syncProgress: StateFlow<SyncProgress> = syncManager.syncProgress
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = SyncProgress()
        )

    /**
     * Un Flow que emite `true` si la base de datos de Room no tiene canciones.
     * Nos ayuda a saber si es la primera vez que se abre la app.
     */
    val isLibraryEmpty: StateFlow<Boolean> = musicRepository
        .getSongCountFlow()
        .map { it == 0 }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = false
        )

    /**
     * Función para iniciar la sincronización de la biblioteca de música.
     * Se debe llamar después de que los permisos hayan sido concedidos.
     */
    fun startSync() {
        LogUtils.i(this, "startSync called")
        viewModelScope.launch {
            if (isSetupComplete.value == true) {
                com.unshoo.pixelmusic.utils.AppReadinessSignal.awaitReady()
                syncManager.start()
            }
        }
    }
}
