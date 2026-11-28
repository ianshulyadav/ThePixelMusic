package com.unshoo.pixelmusic.presentation.jam

import android.content.Context
import android.content.Intent
import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.unshoo.pixelmusic.data.jam.JamManager
import com.unshoo.pixelmusic.data.jam.model.JamAudioOutputMode
import com.unshoo.pixelmusic.data.jam.model.JamParticipant
import com.unshoo.pixelmusic.data.jam.model.JamQueueItem
import com.unshoo.pixelmusic.data.jam.model.JamRole
import com.unshoo.pixelmusic.data.jam.model.JamRoom
import com.unshoo.pixelmusic.data.jam.model.toJamQueueItem
import com.unshoo.pixelmusic.data.jam.model.toSong
import com.unshoo.pixelmusic.data.jam.wifi.NearbyJamInfo
import com.unshoo.pixelmusic.data.model.Song
import com.unshoo.pixelmusic.data.sync.relay.CloudflareInstaller
import com.unshoo.pixelmusic.data.sync.relay.OwnerDevice
import com.unshoo.pixelmusic.data.sync.relay.RelayAccount
import com.unshoo.pixelmusic.data.sync.relay.RelayConfig
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class JamViewModel @Inject constructor(
    private val jamManager: JamManager,
    private val relayAccount: RelayAccount
) : ViewModel() {

    val currentRoom: StateFlow<JamRoom?> = jamManager.currentRoom
    val currentRole: StateFlow<JamRole> = jamManager.currentRole
    val isConnecting: StateFlow<Boolean> = jamManager.isConnecting
    val lastError: StateFlow<String?> = jamManager.lastError
    val isDirectLocalWifi: StateFlow<Boolean> = jamManager.isDirectLocalWifi
    val nearbyWifiJams: StateFlow<List<NearbyJamInfo>> = jamManager.nearbyWifiJams
    val isWifiDiscovering: StateFlow<Boolean> = jamManager.isWifiDiscovering
    val guestAudioOutputMode: StateFlow<JamAudioOutputMode> = jamManager.guestAudioOutputMode
    val displayName: StateFlow<String> = jamManager.displayName
    val isOnlineConfigured: StateFlow<Boolean> = jamManager.isOnlineConfigured
    val isOnlineConnected: StateFlow<Boolean> = jamManager.isOnlineConnected

    // Own relay (the user's free Cloudflare account)
    val relayConfig: StateFlow<RelayConfig?> = relayAccount.ownConfig
    val relayLinkState: StateFlow<RelayAccount.LinkState> = relayAccount.linkState
    val relayError: StateFlow<String?> = relayAccount.lastError
    val linkedDevices: StateFlow<List<OwnerDevice>> = relayAccount.devices
    val myDeviceId: String get() = relayAccount.deviceId

    /** Shareable invite; for online rooms it carries the host project's public config. */
    val inviteUrl: StateFlow<String?> = jamManager.inviteUrl
    /** What friends type to join (online: relay name + room code). */
    val joinCode: StateFlow<String?> = jamManager.joinCode
    val connectionState: StateFlow<JamManager.ConnectionState> = jamManager.connectionState

    val isJamActive: StateFlow<Boolean> = jamManager.currentRole
        .map { it != JamRole.NONE }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val participants: StateFlow<List<JamParticipant>> = jamManager.currentRoom
        .map { it?.participants?.values?.sortedBy { p -> !p.isHost } ?: emptyList() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val hostQueueList: StateFlow<List<JamQueueItem>> = jamManager.currentRoom
        .map { it?.hostQueueList ?: emptyList() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val settings: StateFlow<com.unshoo.pixelmusic.data.jam.model.JamRoomSettings> = jamManager.currentRoom
        .map { it?.settings ?: com.unshoo.pixelmusic.data.jam.model.JamRoomSettings() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), com.unshoo.pixelmusic.data.jam.model.JamRoomSettings())

    val activityLog: StateFlow<List<com.unshoo.pixelmusic.data.jam.model.JamActivityLogItem>> = jamManager.currentRoom
        .map { it?.activityLog ?: emptyList() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val currentIndex: StateFlow<Int> = jamManager.currentRoom
        .map { it?.currentIndex ?: 0 }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val repeatMode: StateFlow<Int> = jamManager.currentRoom
        .map { it?.repeatMode ?: 0 }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val shuffleEnabled: StateFlow<Boolean> = jamManager.currentRoom
        .map { it?.shuffleEnabled ?: false }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    private val _qrBitmap = MutableStateFlow<ImageBitmap?>(null)
    val qrBitmap: StateFlow<ImageBitmap?> = _qrBitmap.asStateFlow()

    init {
        // Only regenerate the QR when the room id changes (the room itself can emit many times per
        // second), and never encode on the main thread.
        viewModelScope.launch {
            // The invite URL carries the guest pass, so the QR must encode it (not just the code).
            jamManager.inviteUrl
                .collectLatest { url ->
                    _qrBitmap.value = url?.let {
                        withContext(Dispatchers.Default) { QrCodeUtils.generateQrBitmap(it, sizePx = 512) }
                    }
                }
        }
    }

    fun createJam(hostName: String? = null, forceLocalWifiOnly: Boolean = false) {
        viewModelScope.launch {
            val name = hostName ?: jamManager.displayName.value
            jamManager.createJam(name, forceLocalWifiOnly)
        }
    }

    /** Installs the relay on the user's Cloudflare account from their API token. */
    suspend fun installRelay(token: String, onStep: (CloudflareInstaller.Step) -> Unit): Result<Unit> =
        relayAccount.installWithToken(token, onStep)

    /** Links this device with the code shown on the owner's other device. */
    fun linkWithCode(code: String): Result<Unit> = relayAccount.linkWithCode(code)

    /** Code (and QR) to link another of the owner's devices. Contains the owner key. */
    fun linkCode(): String? = relayAccount.linkCode()

    fun removeRelay() {
        if (jamManager.currentRole.value != JamRole.NONE) jamManager.leaveJam()
        relayAccount.removeConfig()
    }

    fun forgetDevice(id: String) = relayAccount.forgetDevice(id)

    fun joinJam(
        code: String,
        guestName: String? = null,
        localHostIp: String? = null,
        localPort: Int? = null
    ) {
        viewModelScope.launch {
            val name = guestName ?: jamManager.displayName.value
            jamManager.joinJam(code, name, localHostIp, localPort)
        }
    }

    fun joinNearbyJam(info: NearbyJamInfo) {
        joinJam(
            code = info.roomId,
            localHostIp = info.hostIp,
            localPort = info.port
        )
    }

    fun startWifiDiscovery() {
        jamManager.startWifiDiscovery()
    }

    fun stopWifiDiscovery() {
        jamManager.stopWifiDiscovery()
    }

    fun getCurrentUserId(): String? = jamManager.getCurrentUserId()

    fun getDisplayName(): String = jamManager.displayName.value

    fun setDisplayName(name: String) {
        jamManager.setDisplayName(name)
    }

    fun setGuestAudioOutputMode(mode: JamAudioOutputMode) {
        jamManager.setGuestAudioOutputMode(mode)
    }

    fun leaveJam() {
        jamManager.leaveJam()
    }

    fun updateSettings(settings: com.unshoo.pixelmusic.data.jam.model.JamRoomSettings) {
        jamManager.updateSettings(settings)
    }

    fun setAllowGuestsToAddTracks(allow: Boolean) {
        val current = settings.value
        updateSettings(current.copy(allowGuestsToAddTracks = allow))
    }

    fun setAllowGuestsToControlPlayback(allow: Boolean) {
        val current = settings.value
        updateSettings(current.copy(allowGuestsToControlPlayback = allow))
    }

    fun setRequireHostApprovalToJoin(require: Boolean) {
        val current = settings.value
        updateSettings(current.copy(requireHostApprovalToJoin = require))
    }

    fun approveParticipant(userId: String) {
        jamManager.approveParticipant(userId)
    }

    fun rejectParticipant(userId: String) {
        jamManager.rejectParticipant(userId)
    }

    fun kickParticipant(userId: String) {
        jamManager.kickParticipant(userId)
    }

    fun sendControlAction(action: com.unshoo.pixelmusic.data.jam.model.JamControlAction) {
        jamManager.sendControlAction(action)
    }

    fun sendPlayPause(currentlyPlaying: Boolean) {
        if (currentlyPlaying) {
            sendControlAction(com.unshoo.pixelmusic.data.jam.model.JamControlAction.Pause)
        } else {
            sendControlAction(com.unshoo.pixelmusic.data.jam.model.JamControlAction.Play)
        }
    }

    fun sendSkipNext() {
        sendControlAction(com.unshoo.pixelmusic.data.jam.model.JamControlAction.SkipNext)
    }

    fun sendSkipPrevious() {
        sendControlAction(com.unshoo.pixelmusic.data.jam.model.JamControlAction.SkipPrevious)
    }

    fun sendSeekTo(positionMs: Long) {
        sendControlAction(com.unshoo.pixelmusic.data.jam.model.JamControlAction.SeekTo(positionMs))
    }

    fun sendSeekToIndex(index: Int, positionMs: Long = 0L) {
        sendControlAction(com.unshoo.pixelmusic.data.jam.model.JamControlAction.SeekToIndex(index, positionMs))
    }

    fun sendSeekToTrack(trackId: String, positionMs: Long = 0L) {
        sendControlAction(com.unshoo.pixelmusic.data.jam.model.JamControlAction.SeekToTrack(trackId, positionMs))
    }

    fun sendSetShuffle(enabled: Boolean) {
        sendControlAction(com.unshoo.pixelmusic.data.jam.model.JamControlAction.SetShuffle(enabled))
    }

    fun sendSetRepeatMode(mode: Int) {
        sendControlAction(com.unshoo.pixelmusic.data.jam.model.JamControlAction.SetRepeatMode(mode))
    }

    fun sendAddTrack(song: Song, isPlayNext: Boolean) {
        val item = song.toJamQueueItem(
            addedBy = jamManager.getCurrentUserId() ?: "",
            addedByName = jamManager.displayName.value,
            isPlayNext = isPlayNext
        )
        sendControlAction(com.unshoo.pixelmusic.data.jam.model.JamControlAction.AddTrack(item, isPlayNext))
    }

    fun clearError() {
        jamManager.clearError()
    }

    fun getInviteUrl(): String {
        val roomId = currentRoom.value?.roomId ?: return ""
        return jamManager.getInviteUrl(roomId)
    }

    fun shareInvite(context: Context) {
        val room = currentRoom.value ?: return
        val url = jamManager.getInviteUrl(room.roomId)
        // Online invites carry the guest pass in the link, so the link (not the bare code) is what to share.
        val shareText = if (room.isOnline) {
            "🎵 Join my Jam on PixelMusic! Tap to listen together in real time:\n\n$url"
        } else {
            "🎵 Join my Jam on PixelMusic (same Wi-Fi). Tap to listen together:\n\n$url\n\nOr pick room ${room.roomId} under Join Jam → Nearby Wi-Fi"
        }

        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "PixelMusic Jam Invite")
            putExtra(Intent.EXTRA_TEXT, shareText)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val chooser = Intent.createChooser(intent, "Invite friends to Jam")
        chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
    }
}
