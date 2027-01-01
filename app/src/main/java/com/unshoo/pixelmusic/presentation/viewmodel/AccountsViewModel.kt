package com.unshoo.pixelmusic.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.unshoo.pixelmusic.data.gdrive.GDriveRepository
import com.unshoo.pixelmusic.data.repository.MusicRepository
import com.unshoo.pixelmusic.data.telegram.TelegramRepository
import com.unshoo.pixelmusic.data.preferences.UserPreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import org.drinkless.tdlib.TdApi

enum class ExternalServiceAccount {
    TELEGRAM,
    GOOGLE_DRIVE,
    YOUTUBE,
    LISTENBRAINZ,
    SPOTIFY
}

data class ExternalAccountUiModel(
    val service: ExternalServiceAccount,
    val title: String,
    val accountLabel: String,
    val syncedContentLabel: String,
    val isLoggingOut: Boolean,
    val isSyncEnabled: Boolean = true,
    val handle: String = "",
    val avatarUrl: String = "",
)

data class AccountsUiState(
    val connectedAccounts: List<ExternalAccountUiModel> = emptyList(),
    val disconnectedServices: List<ExternalServiceAccount> = emptyList(),
    val userName: String? = null
)

@HiltViewModel
class AccountsViewModel @Inject constructor(
    private val telegramRepository: TelegramRepository,
    private val musicRepository: MusicRepository,
    private val gDriveRepository: GDriveRepository,
    private val datastoreRepository: com.unshoo.pixelmusic.data.remote.youtube.DatastoreRepository,
    private val syncManager: com.unshoo.pixelmusic.data.worker.SyncManager,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val spotifyAccountRepository: com.unshoo.pixelmusic.data.spotify.SpotifyAccountRepository,
    private val spotifyPreferences: com.unshoo.pixelmusic.data.spotify.SpotifyPreferences,
    @ApplicationContext private val context: Context
) : ViewModel() {

    init {
        viewModelScope.launch {
            spotifyPreferences.needsProfile.distinctUntilChanged().collect { pending ->
                if (!pending) return@collect
                try {
                    if (!spotifyPreferences.claimProfileLookup()) return@collect
                    refreshSpotifyProfile()
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // Optional profile lookup. The account remains connected.
                }
            }
        }
        viewModelScope.launch {
            // One-time backfill for existing sessions that saved displayName before avatarUrl existed.
            val connected = spotifyPreferences.getSpdc() != null
            if (connected && (spotifyPreferences.getDisplayName().isNullOrBlank() || spotifyPreferences.getAvatarUrl().isNullOrBlank())) {
                try {
                    refreshSpotifyProfile()
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // Optional profile lookup.
                }
            }
        }
    }

    private suspend fun refreshSpotifyProfile() {
        val session = spotifyPreferences.getSpdc() ?: return
        val profile = spotifyAccountRepository.fetchUserProfile() ?: return
        if (spotifyPreferences.getSpdc() != session) return
        if (!profile.displayName.isNullOrBlank()) {
            spotifyPreferences.saveDisplayName(profile.displayName)
        }
        if (!profile.avatarUrl.isNullOrBlank()) {
            spotifyPreferences.saveAvatarUrl(profile.avatarUrl)
        }
    }

    val isSyncing = syncManager.isSyncing

    val syncEnabled: StateFlow<Boolean> = datastoreRepository.syncEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    fun syncLibrary() {
        viewModelScope.launch {
            syncManager.forceRefresh(syncCloud = true)
        }
    }

    val youtubeSyncPlaylistsAndLikes: StateFlow<Boolean> = userPreferencesRepository.youtubeSyncPlaylistsAndLikesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    val youtubeSyncListeningActivity: StateFlow<Boolean> = userPreferencesRepository.youtubeSyncListeningActivityFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    val youtubePersonalizedExplore: StateFlow<Boolean> = userPreferencesRepository.youtubePersonalizedExploreFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    val youtubePersonalizedQueue: StateFlow<Boolean> = userPreferencesRepository.youtubePersonalizedQueueFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    fun toggleYoutubeSyncPlaylistsAndLikes(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setYoutubeSyncPlaylistsAndLikes(enabled)
        }
    }

    fun toggleYoutubeSyncListeningActivity(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setYoutubeSyncListeningActivity(enabled)
        }
    }

    fun toggleYoutubePersonalizedExplore(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setYoutubePersonalizedExplore(enabled)
        }
    }

    fun toggleYoutubePersonalizedQueue(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setYoutubePersonalizedQueue(enabled)
        }
    }

    val spotifySyncPlaylistsAndLikes: StateFlow<Boolean> = spotifyPreferences.syncPlaylistsAndLikes
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    val spotifySeedingEnabled: StateFlow<Boolean> = spotifyPreferences.seedingEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val spotifyLyricsEnabled: StateFlow<Boolean> = spotifyPreferences.lyricsEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    val spotifyCanvasEnabled: StateFlow<Boolean> = spotifyPreferences.canvasEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    fun toggleSpotifySyncPlaylistsAndLikes(enabled: Boolean) {
        viewModelScope.launch { spotifyPreferences.setSyncPlaylistsAndLikes(enabled) }
    }

    fun toggleSpotifySeedingEnabled(enabled: Boolean) {
        viewModelScope.launch { spotifyPreferences.setSeedingEnabled(enabled) }
    }

    fun toggleSpotifyLyricsEnabled(enabled: Boolean) {
        viewModelScope.launch { spotifyPreferences.setLyricsEnabled(enabled) }
    }

    fun toggleSpotifyCanvasEnabled(enabled: Boolean) {
        viewModelScope.launch { spotifyPreferences.setCanvasEnabled(enabled) }
    }

    private val loggingOutServices = MutableStateFlow<Set<ExternalServiceAccount>>(emptySet())

    private val telegramStateFlow = combine(
        telegramRepository.authorizationState
            .map { it is TdApi.AuthorizationStateReady }
            .distinctUntilChanged(),
        musicRepository.getAllTelegramChannels().map { it.size }
    ) { connected, channelCount ->
        connected to channelCount
    }

    private val gDriveStateFlow = combine(
        gDriveRepository.isLoggedInFlow,
        gDriveRepository.getFolders().map { it.size }
    ) { connected, folderCount ->
        connected to folderCount
    }

    private val youtubeStateFlow = combine(
        datastoreRepository.cookies.map {
            unshoo.ianshulyadav.pixelmusic.innertube.PlaybackAuthState(cookie = it.raw).hasLoginCookie
        }.distinctUntilChanged(),
        com.unshoo.pixelmusic.data.database.youtube.AppDatabase.getInstance(context).playlistRepository().observeAll().map { it.size }
    ) { connected, playlistCount ->
        connected to playlistCount
    }

    private val listenBrainzStateFlow = combine(
        userPreferencesRepository.listenBrainzTokenFlow,
        userPreferencesRepository.listenBrainzUsernameFlow,
        userPreferencesRepository.listenBrainzScrobblingEnabledFlow
    ) { session, username, enabled ->
        Triple(session.isNotEmpty(), username, enabled)
    }

    private val telegramUsernameFlow = telegramRepository.authorizationState
        .map { state ->
            if (state is TdApi.AuthorizationStateReady) {
                try {
                    kotlinx.coroutines.withTimeoutOrNull(5000) {
                        val me = telegramRepository.getMe()
                        me?.firstName?.trim()?.takeIf { it.isNotEmpty() }
                    }
                } catch (_: Exception) {
                    null
                }
            } else {
                null
            }
        }
        .onStart { emit(null) }

    private val spotifyStateFlow = combine(
        spotifyPreferences.isConnected,
        spotifyPreferences.displayName,
        spotifyPreferences.avatarUrl
    ) { connected, displayName, avatarUrl ->
        Triple(connected, displayName, avatarUrl)
    }

    val uiState: StateFlow<AccountsUiState> = combine(
        combine(
            listOf(
                telegramStateFlow,
                gDriveStateFlow,
                youtubeStateFlow,
                listenBrainzStateFlow,
                spotifyStateFlow
            )
        ) { it.toList() },
        loggingOutServices,
        combine(datastoreRepository.ytUsername, datastoreRepository.ytHandle, datastoreRepository.ytAvatarUrl, ::Triple),
        telegramUsernameFlow,
        datastoreRepository.syncEnabled
    ) { states, activeLogouts, ytProfile, tgName, ytSyncEnabled ->
        val (ytName, ytHandle, ytAvatar) = ytProfile
        val (telegramConnected, telegramChannelCount) = (states.getOrNull(0) as? Pair<*, *>)?.let { (it.first as? Boolean ?: false) to (it.second as? Int ?: 0) } ?: (false to 0)
        val (gDriveConnected, gDriveFolderCount) = (states.getOrNull(1) as? Pair<*, *>)?.let { (it.first as? Boolean ?: false) to (it.second as? Int ?: 0) } ?: (false to 0)
        val (youtubeConnected, youtubePlaylistCount) = (states.getOrNull(2) as? Pair<*, *>)?.let { (it.first as? Boolean ?: false) to (it.second as? Int ?: 0) } ?: (false to 0)
        val listenBrainzState = states.getOrNull(3) as? Triple<*, *, *>
        val listenBrainzConnected = listenBrainzState?.first as? Boolean ?: false
        val listenBrainzUsername = listenBrainzState?.second as? String ?: ""
        val listenBrainzScrobbleEnabled = listenBrainzState?.third as? Boolean ?: false
        val spotifyState = states.getOrNull(4) as? Triple<*, *, *>
        val spotifyConnected = spotifyState?.first as? Boolean ?: false
        val spotifyDisplayName = spotifyState?.second as? String
        val spotifyAvatarUrl = spotifyState?.third as? String

        val calculatedUserName = when {
            gDriveConnected && !gDriveRepository.userDisplayName.isNullOrBlank() -> gDriveRepository.userDisplayName
            youtubeConnected && ytName.isNotBlank() -> ytName
            telegramConnected && !tgName.isNullOrBlank() -> tgName
            else -> null
        }

        val connectedAccounts = buildList {
            if (telegramConnected) {
                add(
                    ExternalAccountUiModel(
                        service = ExternalServiceAccount.TELEGRAM,
                        title = "Telegram",
                        accountLabel = if (!tgName.isNullOrBlank()) tgName else "Active Telegram session",
                        syncedContentLabel = formatCount(
                            count = telegramChannelCount,
                            singular = "synced channel",
                            plural = "synced channels"
                        ),
                        isLoggingOut = ExternalServiceAccount.TELEGRAM in activeLogouts
                    )
                )
            }
            if (gDriveConnected) {
                add(
                    ExternalAccountUiModel(
                        service = ExternalServiceAccount.GOOGLE_DRIVE,
                        title = "Google Drive",
                        accountLabel = gDriveRepository.userDisplayName
                            ?.takeIf { it.isNotBlank() }
                            ?: gDriveRepository.userEmail
                                ?.takeIf { it.isNotBlank() }
                            ?: "Google account connected",
                        syncedContentLabel = formatCount(
                            count = gDriveFolderCount,
                            singular = "synced folder",
                            plural = "synced folders"
                        ),
                        isLoggingOut = ExternalServiceAccount.GOOGLE_DRIVE in activeLogouts
                    )
                )
            }
            if (youtubeConnected) {
                add(
                    ExternalAccountUiModel(
                        service = ExternalServiceAccount.YOUTUBE,
                        title = "YouTube Client",
                        handle = ytHandle,
                        avatarUrl = ytAvatar,
                        accountLabel = if (ytName.isNotBlank()) ytName else "YouTube session connected",
                        syncedContentLabel = if (ytSyncEnabled) formatCount(
                            count = youtubePlaylistCount,
                            singular = "synced playlist",
                            plural = "synced playlists"
                        ) else "Sync Paused",
                        isLoggingOut = ExternalServiceAccount.YOUTUBE in activeLogouts,
                        isSyncEnabled = ytSyncEnabled
                    )
                )
            }
            if (listenBrainzConnected) {
                add(
                    ExternalAccountUiModel(
                        service = ExternalServiceAccount.LISTENBRAINZ,
                        title = "ListenBrainz",
                        accountLabel = if (listenBrainzUsername.isNotBlank()) listenBrainzUsername else "ListenBrainz account linked",
                        syncedContentLabel = if (listenBrainzScrobbleEnabled) "Scrobbling enabled" else "Scrobbling disabled",
                        isLoggingOut = ExternalServiceAccount.LISTENBRAINZ in activeLogouts
                    )
                )
            }
            if (spotifyConnected) {
                add(
                    ExternalAccountUiModel(
                        service = ExternalServiceAccount.SPOTIFY,
                        title = "Spotify",
                        accountLabel = spotifyDisplayName?.takeIf { it.isNotBlank() } ?: "Spotify session connected",
                        syncedContentLabel = "Playlists & Liked Songs",
                        isLoggingOut = ExternalServiceAccount.SPOTIFY in activeLogouts,
                        avatarUrl = spotifyAvatarUrl.orEmpty()
                    )
                )
            }
        }

        val disconnectedServices = buildList {
            if (!telegramConnected) add(ExternalServiceAccount.TELEGRAM)
            if (!gDriveConnected) add(ExternalServiceAccount.GOOGLE_DRIVE)
            if (!youtubeConnected) add(ExternalServiceAccount.YOUTUBE)
            if (!listenBrainzConnected) add(ExternalServiceAccount.LISTENBRAINZ)
            if (!spotifyConnected) add(ExternalServiceAccount.SPOTIFY)
        }

        AccountsUiState(
            connectedAccounts = connectedAccounts,
            disconnectedServices = disconnectedServices,
            userName = calculatedUserName
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AccountsUiState())

    fun logout(service: ExternalServiceAccount) {
        if (service in loggingOutServices.value) return

        viewModelScope.launch {
            loggingOutServices.update { it + service }
            try {
                runCatching {
                    when (service) {
                        ExternalServiceAccount.TELEGRAM -> {
                            telegramRepository.logout()
                            telegramRepository.clearMemoryCache()
                            musicRepository.clearTelegramData()
                        }
                        ExternalServiceAccount.GOOGLE_DRIVE -> gDriveRepository.logout()
                        ExternalServiceAccount.YOUTUBE -> {
                            datastoreRepository.saveYouTubeSession(com.unshoo.pixelmusic.data.model.youtube.Cookies(), "")
                            val cookieManager = android.webkit.CookieManager.getInstance()
                            cookieManager.removeAllCookies(null)
                            cookieManager.flush()
                            android.webkit.WebStorage.getInstance().deleteAllData()
                        }
                        ExternalServiceAccount.LISTENBRAINZ -> {
                            userPreferencesRepository.setListenBrainzAccount("", "")
                            com.unshoo.pixelmusic.data.listenbrainz.ListenBrainz.token = null
                            com.unshoo.pixelmusic.data.listenbrainz.ListenBrainz.username = null
                        }
                        ExternalServiceAccount.SPOTIFY -> {
                            spotifyPreferences.clearConnection()
                            val cookieManager = android.webkit.CookieManager.getInstance()
                            cookieManager.removeAllCookies(null)
                            cookieManager.flush()
                        }
                    }
                }
            } finally {
                loggingOutServices.update { it - service }
            }
        }
    }

    private fun formatCount(count: Int, singular: String, plural: String): String {
        return if (count == 1) {
            "1 $singular"
        } else {
            "$count $plural"
        }
    }
}
