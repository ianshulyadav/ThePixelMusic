package com.unshoo.pixelmusic.data.jam

import android.content.Context
import android.os.Build
import com.unshoo.pixelmusic.data.jam.relay.RelayJamEngine
import com.unshoo.pixelmusic.data.jam.model.JamActivityLogItem
import com.unshoo.pixelmusic.data.jam.model.JamAudioOutputMode
import com.unshoo.pixelmusic.data.jam.model.JamControlAction
import com.unshoo.pixelmusic.data.jam.model.JamParticipant
import com.unshoo.pixelmusic.data.jam.model.JamPlaybackState
import com.unshoo.pixelmusic.data.jam.model.JamProtocol
import com.unshoo.pixelmusic.data.jam.model.JamQueueItem
import com.unshoo.pixelmusic.data.jam.model.JamRole
import com.unshoo.pixelmusic.data.jam.model.JamRoom
import com.unshoo.pixelmusic.data.jam.model.JamRoomSettings
import com.unshoo.pixelmusic.data.jam.model.toJamQueueItem
import com.unshoo.pixelmusic.data.jam.wifi.LocalWifiJamEngine
import com.unshoo.pixelmusic.data.jam.wifi.NearbyJamInfo
import com.unshoo.pixelmusic.data.model.Song
import com.unshoo.pixelmusic.data.notification.JamNotificationManager
import com.unshoo.pixelmusic.data.sync.relay.RelayAccount
import com.unshoo.pixelmusic.data.sync.relay.RelayConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import timber.log.Timber
import java.security.SecureRandom
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicReference
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Jam session orchestration.
 *
 * Transports:
 *  - **Online** rooms run over the host's own PixelMusic relay, a Cloudflare Worker on the
 *    host's free Cloudflare account ([RelayJamEngine]). The invite link/QR carries the relay's
 *    address, so guests need nothing of their own; the relay enforces host-only state and kicks.
 *  - **Wi-Fi** rooms run over the LAN engine only and work fully offline.
 *
 * The host is the single source of truth: it publishes room/playback/queue state; guests only
 * send join/ping/leave/control messages, which the host authorizes in one place.
 */
@Singleton
class JamManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val localWifiJamEngine: LocalWifiJamEngine,
    private val jamNotificationManager: JamNotificationManager,
    private val relayEngine: RelayJamEngine,
    private val relayAccount: RelayAccount
) {
    companion object {
        private const val TAG = "PixelMusic-Jam"
        const val WEBSITE_BASE_URL = "https://pixelmusic.me/jam"
        private const val HOST_ROOM_HEARTBEAT_MS = 20_000L
        private const val GUEST_PING_INTERVAL_MS = 30_000L
        private const val GUEST_TIMEOUT_MS = 90_000L
        /** Guests keep playing while the host is away; only after this long does the Jam end. */
        private const val HOST_AWAY_END_MS = 15L * 60 * 1000
        private const val JOIN_TIMEOUT_MS = 12_000L
        private const val LAN_LOOKUP_TIMEOUT_MS = 4_000L
        private const val ATTACH_TIMEOUT_MS = 10_000L
        private const val CLOCK_RESYNC_MS = 5_000L
        private const val ROOM_PUBLISH_DEBOUNCE_MS = 250L
        private const val MAX_ACTIVITY_LOG = 40
    }

    // SupervisorJob: one failed child must not cancel the scope (which would silently freeze
    // currentRoom's stateIn and turn every later launch into a no-op).
    private val scope = CoroutineScope(
        SupervisorJob() + Dispatchers.IO +
            CoroutineExceptionHandler { _, e -> Timber.tag(TAG).e(e, "Uncaught Jam coroutine error") }
    )

    private val prefs = context.getSharedPreferences("pixelmusic_jam_prefs", Context.MODE_PRIVATE)

    /**
     * Shuffle is an app-level operation (PlaybackStateHolder reorders the queue), so the UI layer
     * registers it here while alive. JamSyncCoordinator uses it for guests' shuffle requests.
     */
    @Volatile var shuffleHandler: ((Boolean) -> Unit)? = null

    // =========================================================================================
    // Public state
    // =========================================================================================

    /** Serialises create/join so double taps or a deep link can't start two sessions at once. */
    private val sessionOpMutex = Mutex()

    /** Host: the authoritative room. Online guest: the room assembled from host messages. */
    private val _onlineRoom = MutableStateFlow<JamRoom?>(null)

    private val _currentRole = MutableStateFlow(JamRole.NONE)
    val currentRole: StateFlow<JamRole> = _currentRole.asStateFlow()

    private val _isConnecting = MutableStateFlow(false)
    val isConnecting: StateFlow<Boolean> = _isConnecting.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    /** Relay server time minus local time. Online timestamps use this domain on both sides. */
    private val _serverTimeOffset = MutableStateFlow(0L)
    val serverTimeOffset: StateFlow<Long> = _serverTimeOffset.asStateFlow()

    private val _isDirectLocalWifi = MutableStateFlow(false)
    val isDirectLocalWifi: StateFlow<Boolean> = _isDirectLocalWifi.asStateFlow()
    val localClockOffset: StateFlow<Long> = localWifiJamEngine.localClockOffset

    private val _guestAudioOutputMode = MutableStateFlow(JamAudioOutputMode.THIS_DEVICE)
    val guestAudioOutputMode: StateFlow<JamAudioOutputMode> = _guestAudioOutputMode.asStateFlow()

    /** Authorized guest actions for the host's player to execute. */
    val onHostControlAction = MutableSharedFlow<JamControlAction>(extraBufferCapacity = 32)

    // While hosting, guests that joined directly over LAN only exist inside the LAN engine, so
    // merge them in — otherwise the host can't see, approve or kick them.
    val currentRoom: StateFlow<JamRoom?> = combine(
        _onlineRoom,
        localWifiJamEngine.localRoomState,
        _isDirectLocalWifi,
        localWifiJamEngine.hostLanParticipants
    ) { onlineRoom, lanRoom, isLan, lanParticipants ->
        when {
            isLan && lanRoom != null -> lanRoom
            onlineRoom != null && lanParticipants.isNotEmpty() ->
                onlineRoom.copy(participants = lanParticipants + onlineRoom.participants)
            else -> onlineRoom
        }
    }.stateIn(scope, SharingStarted.Eagerly, null)

    /** Health of the current session's link, for the UI status chip/banner. */
    enum class ConnectionState { NONE, CONNECTED, RECONNECTING, HOST_UNREACHABLE }

    private val _connectionState = MutableStateFlow(ConnectionState.NONE)
    val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    private val _hostAway = MutableStateFlow(false)
    /** Guest: the host lost connection. Guests keep playing; the host catches up when it's back. */
    val hostAway: StateFlow<Boolean> = _hostAway.asStateFlow()
    @Volatile private var hostAwaySince = 0L

    /** Shareable invite (link + QR). For online rooms it carries the host project's public config. */
    private val _inviteUrl = MutableStateFlow<String?>(null)
    val inviteUrl: StateFlow<String?> = _inviteUrl.asStateFlow()

    /**
     * What friends type to join. Wi-Fi rooms: the room code. Online rooms: the host's relay name
     * + room code (e.g. `PIXELMUSIC-DZ5964`), so the code alone finds the host's relay.
     */
    private val _joinCode = MutableStateFlow<String?>(null)
    val joinCode: StateFlow<String?> = _joinCode.asStateFlow()

    val nearbyWifiJams: StateFlow<List<NearbyJamInfo>> = localWifiJamEngine.nearbyJams
    val isWifiDiscovering: StateFlow<Boolean> = localWifiJamEngine.isDiscovering

    /** This device can host online Jams: its own relay is installed/linked. */
    val isOnlineConfigured: StateFlow<Boolean> = relayAccount.canHost

    val isOnlineConnected: StateFlow<Boolean> = relayEngine.isConnected

    private val _displayName = MutableStateFlow(getDeviceDisplayName())
    val displayName: StateFlow<String> = _displayName.asStateFlow()

    // =========================================================================================
    // Session state
    // =========================================================================================

    @Volatile private var myUserId: String? = null
    @Volatile private var roomCode: String? = null

    /** Guest: the relay of the room we're in (from the invite, a remembered host, or our own). */
    @Volatile private var guestConfig: RelayConfig? = null

    /** Host: our own relay, handed out (address only) in invites. */
    @Volatile private var hostConfig: RelayConfig? = null

    /** Host: online guests' last-seen time (ms), for pruning silent guests. */
    private val onlineGuestLastSeen = ConcurrentHashMap<String, Long>()
    private val bannedUserIds = ConcurrentHashMap.newKeySet<String>()
    private val knownParticipantIds = ConcurrentHashMap.newKeySet<String>()
    /**
     * Host: track key -> (userId, name) of the guest who added it, for "added by" avatars.
     * Keyed by YouTube id when there is one: the host re-creates YouTube songs with its own ids,
     * so the guest's trackId wouldn't match.
     */
    private val queueAttribution = ConcurrentHashMap<String, Pair<String, String>>()

    @Volatile private var lastHostMessageAt = 0L
    @Volatile private var joinSignal: CompletableDeferred<Unit>? = null
    @Volatile private var lastConnectionError: String? = null

    private val sessionJobs = mutableListOf<Job>()
    private var roomPublishJob: Job? = null

    private val secureRandom = SecureRandom()
    private val codeAlphabet = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ".toCharArray()

    init {
        // Every inbound guest control (LAN or relay) goes through handleIncomingControl(), which
        // enforces membership, approval and room permissions in one place.
        localWifiJamEngine.onHostControlActionReceived = { action, senderId, messageId ->
            handleIncomingControl(action, senderId, messageId)
        }
        // The LAN server serves JamManager's room; every room change wakes waiting guests.
        localWifiJamEngine.hostRoomProvider = { currentRoom.value }
        scope.launch {
            currentRoom.collect { if (_currentRole.value == JamRole.HOST) localWifiJamEngine.notifyHostRoomChanged() }
        }
        localWifiJamEngine.onLanGuestJoined = { p ->
            if (knownParticipantIds.add(p.userId)) {
                val roomId = roomCode.orEmpty()
                if (p.isPending) {
                    appendLog("person", "${p.name} requested to join")
                    jamNotificationManager.notifyParticipantRequested(p.name, roomId)
                } else {
                    appendLog("join", "${p.name} joined the Jam")
                    jamNotificationManager.notifyParticipantJoined(p.name, roomId, isHost = true)
                }
            }
        }
        localWifiJamEngine.onLanGuestLeft = { p ->
            knownParticipantIds.remove(p.userId)
            appendLog("leave", "${p.name} left the Jam")
        }
        localWifiJamEngine.onHostLost = {
            scope.launch {
                leaveJam()
                _lastError.value = "Lost connection to the host on Wi-Fi. The Jam has ended."
            }
        }
        localWifiJamEngine.onKickedByHost = {
            scope.launch {
                Timber.tag(TAG).w("Removed from the Jam by the host (Wi-Fi)")
                leaveJam()
                _lastError.value = "You were removed from the Jam by the host."
            }
        }

        relayEngine.onGuestMessage = { name, payload -> handleGuestMessage(name, payload) }
        relayEngine.onHostMessage = { name, payload -> handleHostMessage(name, payload) }
        relayEngine.onAttached = {
            when (_currentRole.value) {
                // After a reconnect, guests may have missed updates: push everything again.
                JamRole.HOST -> publishFullState()
                // Joining, or re-attached after a reconnect: (re)announce ourselves.
                else -> if (guestConfig != null) scope.launch { sendGuestMessage(JamProtocol.MSG_JOIN) }
            }
        }
        relayEngine.onConnectionError = { message ->
            lastConnectionError = message.ifBlank { "Relay connection error" }
            if (_currentRole.value != JamRole.NONE) _lastError.value = message
        }
    }

    // =========================================================================================
    // Settings: display name, identity
    // =========================================================================================

    fun getDeviceDisplayName(): String {
        val saved = prefs.getString("user_display_name", null)?.trim()
        if (!saved.isNullOrBlank()) return saved
        val model = Build.MODEL
        val manufacturer = Build.MANUFACTURER
        return if (model.startsWith(manufacturer, ignoreCase = true)) {
            model
        } else {
            "${manufacturer.replaceFirstChar { it.uppercase() }} $model"
        }
    }

    /** Our participant id in the current session. */
    fun getCurrentUserId(): String? = myUserId

    /** Stable per-install id used as our participant id in every Jam. */
    private fun localJamUserId(): String {
        prefs.getString("local_uid", null)?.takeIf { it.isNotBlank() }?.let { return it }
        val id = "u-" + UUID.randomUUID().toString()
        prefs.edit().putString("local_uid", id).apply()
        return id
    }

    fun setDisplayName(name: String) {
        val clean = name.trim()
        if (clean.isBlank()) return
        val saved = prefs.edit().putString("user_display_name", clean).commit()
        _displayName.value = clean
        Timber.tag(TAG).i("Display name updated to '%s' (prefs commit: %b)", clean, saved)

        when (_currentRole.value) {
            JamRole.HOST -> {
                val room = _onlineRoom.value ?: return
                val uid = myUserId
                _onlineRoom.value = room.copy(
                    hostName = clean,
                    participants = room.participants.mapValues { (id, p) ->
                        if (id == uid || p.isHost) p.copy(name = clean) else p
                    }
                )
                localWifiJamEngine.updateHostName(clean)
                scheduleRoomPublish()
            }
            JamRole.GUEST -> if (!_isDirectLocalWifi.value) {
                // Re-announce with the new name; the host updates our participant entry.
                scope.launch { sendGuestMessage(JamProtocol.MSG_JOIN) }
            }
            JamRole.NONE -> Unit
        }
    }

    fun setGuestAudioOutputMode(mode: JamAudioOutputMode) {
        _guestAudioOutputMode.value = mode
        Timber.tag(TAG).d("Guest audio output mode set to: %s", mode)
    }

    /** A short, non-error message for the Jam screen (shown as a toast). */
    fun showNotice(message: String) {
        _lastError.value = message
    }

    fun clearError() {
        _lastError.value = null
    }

    // =========================================================================================
    // Wi-Fi discovery
    // =========================================================================================

    fun startWifiDiscovery() = localWifiJamEngine.startDiscovery()

    fun stopWifiDiscovery() = localWifiJamEngine.stopDiscovery()

    // =========================================================================================
    // Create / join / leave
    // =========================================================================================

    suspend fun createJam(
        hostName: String = displayName.value,
        forceLocalWifiOnly: Boolean = false
    ): Result<String> {
        if (!sessionOpMutex.tryLock()) {
            return Result.failure(IllegalStateException("A Jam connection is already in progress"))
        }
        return try {
            // Never run two sessions at once: leave whatever we're in first.
            if (_currentRole.value != JamRole.NONE) leaveJam()
            createJamInternal(hostName, forceLocalWifiOnly)
        } finally {
            sessionOpMutex.unlock()
        }
    }

    suspend fun joinJam(
        roomIdInput: String,
        guestName: String = displayName.value,
        forceLocalHostIp: String? = null,
        forceLocalPort: Int? = null
    ): Result<Unit> {
        if (!sessionOpMutex.tryLock()) {
            return Result.failure(IllegalStateException("A Jam connection is already in progress"))
        }
        return try {
            val code = parseHostCode(roomIdInput)?.second ?: normalizeRoomCode(roomIdInput)
            // Re-joining the room we're already a guest in (e.g. tapping the invite again): no-op.
            if (_currentRole.value == JamRole.GUEST && code.isNotBlank() &&
                currentRoom.value?.roomId.equals(code, ignoreCase = true)
            ) {
                return Result.success(Unit)
            }
            if (_currentRole.value != JamRole.NONE) leaveJam()
            joinJamInternal(roomIdInput, guestName, forceLocalHostIp, forceLocalPort)
        } finally {
            sessionOpMutex.unlock()
        }
    }

    private suspend fun createJamInternal(
        hostName: String,
        forceLocalWifiOnly: Boolean
    ): Result<String> = withContext(Dispatchers.IO) {
        _isConnecting.value = true
        _lastError.value = null
        lastConnectionError = null
        val online = !forceLocalWifiOnly
        try {
            val config = if (online) {
                relayAccount.ownConfig.value?.takeIf { it.isOwner }
                    ?: throw IllegalStateException("Online Jam needs your free relay. Set it up in Jam Setup.")
            } else {
                null
            }

            // Online: the relay calls the host "host" in every guest message, so use that id.
            val uid = if (config != null) relayEngine.participantId(asHost = true) else localJamUserId()
            myUserId = uid
            val code = generateRoomCode()
            val name = hostName.ifBlank { "Host" }
            val now = System.currentTimeMillis()

            val hostParticipant = JamParticipant(
                userId = uid,
                name = name,
                isHost = true,
                joinedAt = now,
                device = getDeviceDisplayName()
            )
            var room = JamRoom(
                roomId = code,
                hostId = uid,
                hostName = name,
                createdAt = now,
                participants = mapOf(uid to hostParticipant),
                settings = JamRoomSettings(),
                activityLog = listOf(newLogItem("fire", "Session started by $name")),
                localHostIp = localWifiJamEngine.getLocalWifiIp(),
                isOnline = online
            )

            // Every room also runs the LAN server, so nearby guests get ~0 ms sync.
            localWifiJamEngine.startLocalHost(room, hostParticipant)
            room = room.copy(localPort = localWifiJamEngine.getHostPort())

            if (config != null) {
                hostConfig = config
                relayEngine.connect(config, code, asHost = true, name = name)
                awaitOnlineAttached()
                delay(1_200) // let the first clock samples arrive before stamping playback
                _serverTimeOffset.value = relayEngine.serverTimeOffset()
            }

            roomCode = code
            knownParticipantIds.clear()
            knownParticipantIds.add(uid)
            _onlineRoom.value = room
            _currentRole.value = JamRole.HOST
            updateInviteUrl()
            startHostLoops(online)
            _isConnecting.value = false
            Result.success(code)
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "Failed to create Jam")
            relayEngine.disconnect()
            localWifiJamEngine.stopLocalHost()
            resetSessionState()
            _isConnecting.value = false
            _lastError.value = e.message ?: "Failed to create Jam room"
            Result.failure(e)
        }
    }

    private suspend fun joinJamInternal(
        roomIdInput: String,
        guestName: String,
        forceLocalHostIp: String?,
        forceLocalPort: Int?
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val code = parseHostCode(roomIdInput)?.second ?: normalizeRoomCode(roomIdInput)
        if (code.isBlank()) {
            val err = "Please enter a valid Jam room code"
            _lastError.value = err
            return@withContext Result.failure(IllegalArgumentException(err))
        }
        _isConnecting.value = true
        _lastError.value = null
        lastConnectionError = null
        val uid = localJamUserId()
        myUserId = uid
        val hostCode = parseHostCode(roomIdInput)
        val inviteConfig = parseInviteConfig(roomIdInput) ?: hostCode?.first

        // 1. Same Wi-Fi: join the host's LAN server directly (works offline).
        val inviteUri = runCatching { android.net.Uri.parse(roomIdInput.trim()) }.getOrNull()
        val lanIp = forceLocalHostIp ?: inviteUri?.getQueryParameter("localHost")
        val lanPort = forceLocalPort ?: inviteUri?.getQueryParameter("localPort")?.toIntOrNull()
        val nearby = if (lanIp != null && lanPort != null) {
            NearbyJamInfo(code, "Host", lanIp, lanPort)
        } else if (inviteConfig == null) {
            // A typed code has no guest pass, so the LAN is the only route that needs nothing
            // else. Listen for the host's beacon briefly even if the Nearby list isn't open.
            findNearbyRoom(code)
        } else {
            localWifiJamEngine.nearbyJams.value.firstOrNull { it.roomId.equals(code, ignoreCase = true) }
        }
        if (nearby != null) {
            if (joinOverLan(nearby.hostIp, nearby.port, guestName, uid)) {
                return@withContext Result.success(Unit)
            }
            Timber.tag(TAG).w("Direct Wi-Fi join failed; trying online")
        }

        // 2. Online over the host's relay (from the invite); for a typed code, try our own relay
        //    (our other device hosting) and hosts we joined before.
        val candidates = if (inviteConfig != null) {
            listOf(inviteConfig)
        } else {
            (listOfNotNull(relayAccount.ownConfig.value) + relayAccount.recentHostConfigs()).distinctBy { it.baseUrl }
        }
        if (candidates.isEmpty()) {
            val err = if (nearby != null) {
                "Couldn't reach the host on this Wi-Fi. Open their invite link or scan their QR code to join online."
            } else {
                "Jam #$code isn't on this Wi-Fi. The first time, open the host's invite link or scan " +
                    "their QR code; after that the code alone works."
            }
            return@withContext failJoin(err)
        }

        var lastFailure: String? = null
        for (config in candidates) {
            try {
                val myOnlineId = relayEngine.participantId(asHost = false)
                guestConfig = config
                roomCode = code
                myUserId = myOnlineId
                val signal = CompletableDeferred<Unit>()
                joinSignal = signal
                lastHostMessageAt = 0L
                lastConnectionError = null
                relayEngine.connect(config, code, asHost = false, name = guestName)
                // onAttached sends our join; the host answers with the room (and us in it).
                val joined = withTimeoutOrNull(JOIN_TIMEOUT_MS) { signal.await() }
                _serverTimeOffset.value = relayEngine.serverTimeOffset()
                if (joined == null) {
                    relayEngine.disconnect()
                    lastFailure = lastConnectionError?.let { "Couldn't connect to the Jam: $it" }
                        ?: "Jam #$code didn't answer. The host may be offline."
                    continue
                }

                if (config == inviteConfig) relayAccount.rememberHost(config)
                _isDirectLocalWifi.value = false
                _currentRole.value = JamRole.GUEST
                _isConnecting.value = false
                _onlineRoom.value?.let { jamNotificationManager.notifyUserJoinedJam(it.hostName, it.roomId) }
                startGuestLoops()
                // Same network as the host? Switch to direct Wi-Fi for ~0 ms sync.
                scope.launch { tryUpgradeToLan(guestName) }
                return@withContext Result.success(Unit)
            } catch (e: Exception) {
                Timber.tag(TAG).e(e, "Failed to join Jam")
                relayEngine.disconnect()
                lastFailure = e.message
            }
        }
        failJoin(
            if (inviteConfig == null) {
                "Jam #$code wasn't found. Ask the host for their invite link or QR code."
            } else {
                lastFailure ?: "Failed to join Jam"
            }
        )
    }

    /** Waits up to [LAN_LOOKUP_TIMEOUT_MS] for [code]'s UDP beacon (hosts beacon every 1.5 s). */
    private suspend fun findNearbyRoom(code: String): NearbyJamInfo? {
        fun match(list: List<NearbyJamInfo>) = list.firstOrNull { it.roomId.equals(code, ignoreCase = true) }
        match(localWifiJamEngine.nearbyJams.value)?.let { return it }
        val startedHere = !localWifiJamEngine.isDiscovering.value
        if (startedHere) localWifiJamEngine.startDiscovery()
        return try {
            withTimeoutOrNull(LAN_LOOKUP_TIMEOUT_MS) {
                localWifiJamEngine.nearbyJams.map { match(it) }.filterNotNull().first()
            }
        } finally {
            if (startedHere) localWifiJamEngine.stopDiscovery()
        }
    }

    private fun failJoin(message: String): Result<Unit> {
        resetSessionState()
        _isConnecting.value = false
        _lastError.value = message
        return Result.failure(IllegalStateException(message))
    }

    private suspend fun joinOverLan(hostIp: String, port: Int, guestName: String, uid: String): Boolean {
        // One retry: the first connect to a host that has just been woken is sometimes refused.
        var result = localWifiJamEngine.joinLocalWifiJam(
            hostIp = hostIp, port = port, userName = guestName, device = getDeviceDisplayName(), userId = uid
        )
        if (result.isFailure) {
            delay(600)
            result = localWifiJamEngine.joinLocalWifiJam(
                hostIp = hostIp, port = port, userName = guestName, device = getDeviceDisplayName(), userId = uid
            )
        }
        if (result.isFailure) return false
        myUserId = localWifiJamEngine.clientUserId ?: uid
        _isDirectLocalWifi.value = true
        _currentRole.value = JamRole.GUEST
        _isConnecting.value = false
        if (synchronized(sessionJobs) { sessionJobs.isEmpty() }) startConnectionMonitor()
        return true
    }

    /** Online guest on the host's Wi-Fi: move to the direct LAN connection and leave the relay. */
    private suspend fun tryUpgradeToLan(guestName: String) {
        val room = _onlineRoom.value ?: return
        val ip = room.localHostIp ?: return
        val port = room.localPort ?: return
        val reachable = try {
            java.net.Socket().use { s ->
                s.connect(java.net.InetSocketAddress(ip, port), 300)
                true
            }
        } catch (_: Exception) {
            false
        }
        if (!reachable || _currentRole.value != JamRole.GUEST) return
        val uid = myUserId ?: return
        Timber.tag(TAG).i("Host reachable on Wi-Fi at %s:%d; switching to direct LAN sync", ip, port)
        if (joinOverLan(ip, port, guestName, uid)) {
            sendGuestMessage(JamProtocol.MSG_LEAVE)
            relayEngine.disconnect()
            _onlineRoom.value = null
        }
    }

    fun leaveJam() {
        val role = _currentRole.value
        val uid = myUserId
        val wasLan = _isDirectLocalWifi.value

        synchronized(sessionJobs) {
            sessionJobs.forEach { it.cancel() }
            sessionJobs.clear()
        }
        roomPublishJob?.cancel()

        if (role == JamRole.HOST && hostConfig != null) {
            // OkHttp sends queued messages before the close frame, so guests still get "end".
            relayEngine.publishState(JamProtocol.MSG_END, JSONObject())
        }
        if (role == JamRole.GUEST && !wasLan && guestConfig != null && uid != null) {
            relayEngine.publishControl(JamProtocol.MSG_LEAVE, guestPayload(uid))
        }

        relayEngine.disconnect()
        localWifiJamEngine.stopLocalHost()
        localWifiJamEngine.leaveLocalWifiJam()
        jamNotificationManager.cancelSessionNotification()
        resetSessionState()
    }

    /** Host: the host queued [song] themselves during the Jam (Add to queue / Play next). */
    fun recordHostQueueAddition(song: Song) {
        if (_currentRole.value != JamRole.HOST) return
        val name = _onlineRoom.value?.hostName.orEmpty()
        queueAttribution[attributionKey(song.id, song.contentUriString, song.youtubeId)] = myUserId.orEmpty() to name
    }

    private fun attributionKey(id: String, contentUri: String?, youtubeId: String?): String =
        com.unshoo.pixelmusic.data.jam.model.JamTrackSource.youtubeIdOf(id, contentUri, youtubeId) ?: id

    private fun resetSessionState() {
        unregisterNetworkCallback()
        queueAttribution.clear()
        _connectionState.value = ConnectionState.NONE
        _hostAway.value = false
        hostAwaySince = 0L
        _onlineRoom.value = null
        _currentRole.value = JamRole.NONE
        _isConnecting.value = false
        _isDirectLocalWifi.value = false
        _inviteUrl.value = null
        _joinCode.value = null
        roomCode = null
        guestConfig = null
        hostConfig = null
        joinSignal = null
        lastHostMessageAt = 0L
        onlineGuestLastSeen.clear()
        bannedUserIds.clear()
        knownParticipantIds.clear()
        lastBroadcastSongId = null
        lastBroadcastIsPlaying = null
        lastBroadcastPosMs = 0L
        lastBroadcastTimeMs = 0L
        lastBroadcastQueueHash = 0
    }

    private suspend fun awaitOnlineAttached() {
        val attached = withTimeoutOrNull(ATTACH_TIMEOUT_MS) {
            while (!relayEngine.isAttached.value && lastConnectionError == null) delay(100)
            relayEngine.isAttached.value
        }
        if (attached != true) {
            throw java.io.IOException(
                lastConnectionError?.let { "Couldn't connect to the relay: $it" }
                    ?: "Couldn't connect to the relay. Check your internet connection."
            )
        }
    }

    // =========================================================================================
    // Background loops
    // =========================================================================================

    private fun launchSessionJob(block: suspend CoroutineScope.() -> Unit) {
        val job = scope.launch(block = block)
        synchronized(sessionJobs) { sessionJobs.add(job) }
    }

    private fun startConnectionMonitor() {
        launchSessionJob {
            while (isActive) {
                updateHostAway()
                _connectionState.value = computeConnectionState()
                delay(1_000)
            }
        }
        registerNetworkCallback()
    }

    private fun computeConnectionState(): ConnectionState {
        val role = _currentRole.value
        if (role == JamRole.NONE) return ConnectionState.NONE
        val now = System.currentTimeMillis()
        if (role == JamRole.GUEST && _isDirectLocalWifi.value) {
            val sinceOk = now - localWifiJamEngine.lastClientSyncOkAt
            return if (sinceOk > 6_000) ConnectionState.RECONNECTING else ConnectionState.CONNECTED
        }
        val online = _onlineRoom.value?.isOnline == true || role == JamRole.GUEST
        if (!online) return ConnectionState.CONNECTED // Wi-Fi-only host: nothing to reconnect
        if (!relayEngine.isAttached.value) return ConnectionState.RECONNECTING
        if (role == JamRole.GUEST && _hostAway.value) return ConnectionState.HOST_UNREACHABLE
        return ConnectionState.CONNECTED
    }

    /**
     * Guest: is the host gone? Online: the relay says the host disconnected, or the host has
     * been silent much longer than its heartbeat (3 s while playing, 20 s while paused).
     * Wi-Fi: the host stopped answering. After [HOST_AWAY_END_MS] the Jam ends for us.
     */
    private fun updateHostAway() {
        if (_currentRole.value != JamRole.GUEST) {
            _hostAway.value = false
            hostAwaySince = 0L
            return
        }
        val now = System.currentTimeMillis()
        val away = if (_isDirectLocalWifi.value) {
            localWifiJamEngine.lastClientSyncOkAt > 0 && now - localWifiJamEngine.lastClientSyncOkAt > 6_000
        } else {
            val playing = _onlineRoom.value?.playback?.isPlaying == true
            val silence = if (lastHostMessageAt > 0) now - lastHostMessageAt else 0L
            relayEngine.isAttached.value && (!relayEngine.hostOnline.value || silence > (if (playing) 10_000L else 45_000L))
        }
        if (away != _hostAway.value) {
            Timber.tag(TAG).i(if (away) "Host lost connection; guests keep playing" else "Host is back")
            _hostAway.value = away
            hostAwaySince = if (away) now else 0L
        }
        if (away && now - hostAwaySince > HOST_AWAY_END_MS) {
            Timber.tag(TAG).w("Host gone for %d ms; ending the Jam", now - hostAwaySince)
            scope.launch {
                leaveJam()
                _lastError.value = "The host lost connection, so the Jam ended."
            }
        }
    }

    private var networkCallback: android.net.ConnectivityManager.NetworkCallback? = null

    /** Reconnect to the relay as soon as a network comes back instead of waiting out the backoff. */
    private fun registerNetworkCallback() {
        if (networkCallback != null) return
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager ?: return
        val cb = object : android.net.ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: android.net.Network) {
                relayEngine.reconnectNow()
            }
        }
        try {
            cm.registerDefaultNetworkCallback(cb)
            networkCallback = cb
        } catch (e: Exception) {
            Timber.tag(TAG).w("Couldn't register network callback: %s", e.message)
        }
    }

    private fun unregisterNetworkCallback() {
        val cb = networkCallback ?: return
        networkCallback = null
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager ?: return
        try {
            cm.unregisterNetworkCallback(cb)
        } catch (_: Exception) {
        }
    }

    private fun startHostLoops(online: Boolean) {
        startConnectionMonitor()
        if (!online) return
        // Room heartbeat: lets guests know the host is alive even while paused.
        launchSessionJob {
            while (isActive) {
                delay(HOST_ROOM_HEARTBEAT_MS)
                publishRoomNow()
            }
        }
        // Drop guests that stopped pinging (app killed, network gone).
        launchSessionJob {
            while (isActive) {
                delay(15_000)
                val now = System.currentTimeMillis()
                val gone = onlineGuestLastSeen.filterValues { now - it > GUEST_TIMEOUT_MS }.keys
                gone.forEach { removeOnlineGuest(it, "left the Jam") }
            }
        }
        launchSessionJob { clockResyncLoop() }
    }

    private fun startGuestLoops() {
        startConnectionMonitor()
        launchSessionJob {
            while (isActive) {
                delay(GUEST_PING_INTERVAL_MS)
                if (!_isDirectLocalWifi.value) sendGuestMessage(JamProtocol.MSG_PING)
            }
        }
        // Host vanishing is handled by updateHostAway() in the connection monitor.
        launchSessionJob { clockResyncLoop() }
    }

    private suspend fun clockResyncLoop() {
        while (true) {
            delay(CLOCK_RESYNC_MS)
            if (relayEngine.isAttached.value) _serverTimeOffset.value = relayEngine.serverTimeOffset()
        }
    }

    // =========================================================================================
    // Host: handling guest messages
    // =========================================================================================

    private fun guestPayload(uid: String): JSONObject = JSONObject()
        .put("userId", uid)
        .put("name", displayName.value)
        .put("device", getDeviceDisplayName())
        .put("joinedAt", System.currentTimeMillis())

    private fun handleGuestMessage(name: String, payload: JSONObject) {
        if (_currentRole.value != JamRole.HOST) return
        when (name) {
            JamProtocol.MSG_JOIN, JamProtocol.MSG_PING -> {
                val uid = payload.optString("userId").takeIf { it.isNotBlank() } ?: return
                if (uid in bannedUserIds) {
                    relayEngine.publishState(JamProtocol.MSG_KICK, JSONObject().put("userId", uid))
                    return
                }
                onlineGuestLastSeen[uid] = System.currentTimeMillis()
                val room = _onlineRoom.value ?: return
                val existing = room.participants[uid]
                // A ping from an unknown guest (e.g. after a host restart) re-registers them.
                if (name == JamProtocol.MSG_PING && existing != null) return

                val guestName = payload.optString("name").ifBlank { "Guest" }
                val participant = JamParticipant(
                    userId = uid,
                    name = guestName,
                    isHost = false,
                    isPending = existing?.isPending ?: room.settings.requireHostApprovalToJoin,
                    joinedAt = existing?.joinedAt ?: payload.optLong("joinedAt", System.currentTimeMillis()),
                    device = payload.optString("device")
                )
                _onlineRoom.value = room.copy(participants = room.participants + (uid to participant))
                if (knownParticipantIds.add(uid)) {
                    if (participant.isPending) {
                        appendLog("person", "$guestName requested to join")
                        jamNotificationManager.notifyParticipantRequested(guestName, room.roomId)
                    } else {
                        appendLog("join", "$guestName joined the Jam")
                        jamNotificationManager.notifyParticipantJoined(guestName, room.roomId, isHost = true)
                    }
                }
                // A (re)joining guest needs the complete picture right away.
                publishFullState()
            }
            JamProtocol.MSG_LEAVE -> {
                val uid = payload.optString("userId").takeIf { it.isNotBlank() } ?: return
                removeOnlineGuest(uid, "left the Jam")
            }
            JamProtocol.MSG_CONTROL -> {
                val senderId = payload.optString("senderId").takeIf { it.isNotBlank() }
                senderId?.let { onlineGuestLastSeen[it] = System.currentTimeMillis() }
                val action = JamProtocol.controlFromJson(payload) ?: return
                handleIncomingControl(action, senderId, payload.optString("mid").takeIf { it.isNotBlank() })
            }
        }
    }

    private fun removeOnlineGuest(uid: String, reason: String) {
        onlineGuestLastSeen.remove(uid)
        val room = _onlineRoom.value ?: return
        val removed = room.participants[uid] ?: return
        if (removed.isHost) return
        _onlineRoom.value = room.copy(participants = room.participants - uid)
        knownParticipantIds.remove(uid)
        appendLog("leave", "${removed.name} $reason")
    }

    private fun findParticipant(userId: String): JamParticipant? =
        currentRoom.value?.participants?.get(userId)
            ?: _onlineRoom.value?.participants?.get(userId)
            ?: localWifiJamEngine.getHostParticipant(userId)

    /**
     * Host-side gate for every inbound guest control, whatever transport it arrived on.
     * Drops actions from unknown, banned or pending (unapproved) senders and actions the room
     * settings forbid. Activity-log entries use the participant's stored name.
     */
    /** Recently handled command ids (a network layer may resend the same request). */
    private val handledMessageIds = java.util.Collections.synchronizedSet(
        java.util.Collections.newSetFromMap(object : java.util.LinkedHashMap<String, Boolean>() {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Boolean>?) = size > 256
        })
    )
    /** sender+track -> time, so one tap can never add the same song twice. */
    private val recentAdds = ConcurrentHashMap<String, Long>()

    private fun handleIncomingControl(action: JamControlAction, senderId: String?, messageId: String? = null) {
        if (_currentRole.value != JamRole.HOST) return
        if (messageId != null && !handledMessageIds.add(messageId)) {
            Timber.tag(TAG).d("Ignoring repeated command %s (%s)", messageId, action::class.simpleName)
            return
        }
        val sender = senderId?.takeIf { it.isNotBlank() && it !in bannedUserIds }?.let { findParticipant(it) }
        if (sender == null) {
            Timber.tag(TAG).w("Dropping %s from unknown sender '%s'", action, senderId)
            return
        }
        if (action is JamControlAction.AddTrack) {
            val key = sender.userId + "|" + attributionKey(action.track.trackId, action.track.contentUri, action.track.youtubeId)
            val now = System.currentTimeMillis()
            val last = recentAdds.put(key, now)
            if (last != null && now - last < 5_000L) {
                Timber.tag(TAG).i("Ignoring duplicate add of \"%s\" from %s", action.track.title, sender.name)
                return
            }
        }
        Timber.tag(TAG).i("Guest command from %s: %s", sender.name, action::class.simpleName)
        if (sender.isPending) {
            Timber.tag(TAG).w("Dropping %s from pending guest %s", action, sender.userId)
            return
        }
        val settings = currentRoom.value?.settings ?: JamRoomSettings()
        val allowed = when (action) {
            is JamControlAction.AddTrack, is JamControlAction.MoveTrack, is JamControlAction.RemoveTrack ->
                settings.allowGuestsToAddTracks
            else -> settings.allowGuestsToControlPlayback
        }
        if (!allowed) {
            Timber.tag(TAG).d("Dropping %s: not permitted by room settings", action)
            return
        }

        val name = sender.name.ifBlank { "Guest" }
        val accepted = if (action is JamControlAction.AddTrack) {
            action.copy(track = action.track.copy(addedBy = sender.userId, addedByName = name))
        } else {
            action
        }
        if (accepted is JamControlAction.AddTrack) {
            val t = accepted.track
            queueAttribution[attributionKey(t.trackId, t.contentUri, t.youtubeId)] = t.addedBy to t.addedByName
        }
        scope.launch { onHostControlAction.emit(accepted) }

        when (accepted) {
            JamControlAction.Play -> addActivityLogItem("play", "$name resumed playback")
            JamControlAction.Pause -> addActivityLogItem("pause", "$name paused playback")
            JamControlAction.SkipNext -> addActivityLogItem("skip", "$name skipped to next track")
            JamControlAction.SkipPrevious -> addActivityLogItem("skip", "$name skipped to previous track")
            is JamControlAction.SetShuffle -> addActivityLogItem("shuffle", "$name set shuffle to ${accepted.enabled}")
            is JamControlAction.SetRepeatMode -> addActivityLogItem("repeat", "$name set repeat mode")
            is JamControlAction.MoveTrack -> addActivityLogItem("queue", "$name reordered the queue")
            is JamControlAction.RemoveTrack -> addActivityLogItem("queue", "$name removed a song from the queue")
            is JamControlAction.AddTrack -> addActivityLogItem(
                "queue",
                if (accepted.playNow) "$name played \"${accepted.track.title}\""
                else "$name added \"${accepted.track.title}\" to ${if (accepted.isPlayNext) "play next" else "queue"}"
            )
            else -> Unit
        }
    }

    // =========================================================================================
    // Guest: handling host messages
    // =========================================================================================

    private fun handleHostMessage(name: String, payload: JSONObject) {
        if (_currentRole.value == JamRole.HOST || roomCode == null) return
        lastHostMessageAt = System.currentTimeMillis()
        val me = myUserId
        when (name) {
            JamProtocol.MSG_ROOM -> {
                val room = JamProtocol.applyRoomJson(_onlineRoom.value, payload)
                _onlineRoom.value = room
                if (me != null && room.participants.containsKey(me)) joinSignal?.complete(Unit)
            }
            JamProtocol.MSG_PLAYBACK -> {
                val playback = JamProtocol.playbackFromJson(payload)
                _onlineRoom.value = (_onlineRoom.value ?: JamRoom(roomId = roomCode ?: "")).copy(playback = playback)
            }
            JamProtocol.MSG_QUEUE -> {
                _onlineRoom.value = (_onlineRoom.value ?: JamRoom(roomId = roomCode ?: "")).copy(
                    hostQueueList = JamProtocol.queueItemsFromJson(payload),
                    currentIndex = payload.optInt("currentIndex", 0),
                    repeatMode = payload.optInt("repeatMode", 0),
                    shuffleEnabled = payload.optBoolean("shuffleEnabled", false)
                )
            }
            JamProtocol.MSG_KICK -> {
                if (payload.optString("userId") == me) {
                    val wasJoining = _currentRole.value == JamRole.NONE
                    joinSignal?.completeExceptionally(IllegalStateException("removed"))
                    scope.launch {
                        if (!wasJoining) leaveJam()
                        _lastError.value = "You were removed from the Jam by the host."
                    }
                }
            }
            JamProtocol.MSG_END -> {
                if (_currentRole.value == JamRole.GUEST) {
                    scope.launch {
                        leaveJam()
                        _lastError.value = "The host ended the Jam."
                    }
                }
            }
        }
    }

    private suspend fun sendGuestMessage(name: String): Result<Unit> {
        val code = roomCode ?: return Result.failure(IllegalStateException("Not in a Jam"))
        if (guestConfig == null) return Result.failure(IllegalStateException("Not connected online"))
        val uid = myUserId ?: return Result.failure(IllegalStateException("No user id"))
        if (code.isBlank()) return Result.failure(IllegalStateException("No room"))
        return relayEngine.publishControl(name, guestPayload(uid))
            .onFailure { Timber.tag(TAG).w("Guest '%s' publish failed: %s", name, it.message) }
    }

    /** Guest-side: send a control action to the host over exactly one transport. */
    fun sendControlAction(action: JamControlAction) {
        if (_currentRole.value != JamRole.GUEST) return
        val name = displayName.value
        val uid = myUserId ?: return
        if (_isDirectLocalWifi.value) {
            scope.launch { localWifiJamEngine.sendControlAction(action, name, uid) }
            return
        }
        if (roomCode == null || guestConfig == null) return
        scope.launch {
            relayEngine.publishControl(JamProtocol.MSG_CONTROL, JamProtocol.controlToJson(action, uid, name))
                .onFailure { _lastError.value = "Couldn't reach the host. Check your connection." }
        }
    }

    /**
     * Guest-side check before sending (and before applying locally). Returns a user-facing reason
     * when the action isn't allowed right now, or null when it is.
     */
    fun guestActionBlockReason(isAddTrack: Boolean): String? {
        if (_currentRole.value != JamRole.GUEST) return null
        val room = currentRoom.value ?: return null
        val me = getCurrentUserId()?.let { room.participants[it] }
        if (me?.isPending == true) return "Waiting for the host to approve you"
        return if (isAddTrack) {
            if (!room.settings.allowGuestsToAddTracks) "The host has turned off adding tracks" else null
        } else {
            if (!room.settings.allowGuestsToControlPlayback) "The host has turned off guest playback controls" else null
        }
    }

    // =========================================================================================
    // Host: room management
    // =========================================================================================

    private fun newLogItem(iconType: String, message: String) = JamActivityLogItem(
        id = UUID.randomUUID().toString(),
        iconType = iconType,
        message = message,
        timestamp = System.currentTimeMillis()
    )

    private fun appendLog(iconType: String, message: String) {
        val room = _onlineRoom.value ?: return
        _onlineRoom.value = room.copy(activityLog = (room.activityLog + newLogItem(iconType, message)).takeLast(MAX_ACTIVITY_LOG))
        scheduleRoomPublish()
    }

    fun addActivityLogItem(iconType: String, message: String) {
        if (_currentRole.value != JamRole.HOST) return
        appendLog(iconType, message)
    }

    fun updateSettings(settings: JamRoomSettings) {
        if (_currentRole.value != JamRole.HOST) return
        _onlineRoom.value = _onlineRoom.value?.copy(settings = settings)
        scheduleRoomPublish()
    }

    fun approveParticipant(userId: String) {
        val room = _onlineRoom.value ?: return
        val p = room.participants[userId]
        if (p != null) {
            _onlineRoom.value = room.copy(participants = room.participants + (userId to p.copy(isPending = false)))
            appendLog("check", "${p.name} was approved")
        }
        localWifiJamEngine.approveParticipant(userId)
        scheduleRoomPublish()
    }

    fun rejectParticipant(userId: String) {
        val room = _onlineRoom.value ?: return
        val p = room.participants[userId]
        if (p?.isHost == true) return
        bannedUserIds.add(userId)
        onlineGuestLastSeen.remove(userId)
        knownParticipantIds.remove(userId)
        if (p != null) {
            _onlineRoom.value = room.copy(participants = room.participants - userId)
            appendLog("close", "${p.name} was removed")
        }
        if (isPublishingOnline()) relayEngine.publishState(JamProtocol.MSG_KICK, JSONObject().put("userId", userId))
        localWifiJamEngine.rejectParticipant(userId)
        scheduleRoomPublish()
    }

    fun kickParticipant(userId: String) = rejectParticipant(userId)

    // =========================================================================================
    // Host: publishing
    // =========================================================================================

    private var lastBroadcastSongId: String? = null
    private var lastBroadcastIsPlaying: Boolean? = null
    private var lastBroadcastPosMs: Long = 0L
    private var lastBroadcastTimeMs: Long = 0L
    private var lastBroadcastQueueHash: Int = 0

    private fun isPublishingOnline(): Boolean =
        _currentRole.value == JamRole.HOST && _onlineRoom.value?.isOnline == true && relayEngine.isAttached.value

    private fun scheduleRoomPublish() {
        if (_currentRole.value != JamRole.HOST) return
        roomPublishJob?.cancel()
        roomPublishJob = scope.launch {
            delay(ROOM_PUBLISH_DEBOUNCE_MS)
            publishRoomNow()
        }
    }

    private fun publishRoomNow() {
        if (!isPublishingOnline()) return
        val room = currentRoom.value ?: _onlineRoom.value ?: return
        relayEngine.publishState(JamProtocol.MSG_ROOM, JamProtocol.roomToJson(room))
    }

    /** Room + queue + playback, e.g. for a guest that just (re)joined or after reconnecting. */
    private fun publishFullState() {
        if (!isPublishingOnline()) return
        publishRoomNow()
        val room = _onlineRoom.value ?: return
        publishQueue(room.hostQueueList, room.currentIndex, room.repeatMode, room.shuffleEnabled)
        room.playback?.let {
            if (shouldPublishPlayback(it, force = true)) {
                relayEngine.publishState(JamProtocol.MSG_PLAYBACK, JamProtocol.playbackToJson(it))
            }
        }
    }

    /** Publishes the queue, trimming it to a window around the current track if too large. */
    private fun publishQueue(items: List<JamQueueItem>, currentIndex: Int, repeatMode: Int, shuffle: Boolean) {
        var window = items
        var relIndex = currentIndex.coerceIn(0, (items.size - 1).coerceAtLeast(0))
        var payload = JamProtocol.queueToJson(window, relIndex, repeatMode, shuffle, items.size)
        while (relayEngine.encodedSize(payload) > RelayJamEngine.MAX_MESSAGE_BYTES && window.size > 10) {
            val keep = (window.size * 0.7).toInt().coerceAtLeast(10)
            val center = currentIndex.coerceIn(0, items.lastIndex)
            val start = (center - keep / 4).coerceIn(0, (items.size - keep).coerceAtLeast(0))
            window = items.subList(start, (start + keep).coerceAtMost(items.size))
            relIndex = center - start
            payload = JamProtocol.queueToJson(window, relIndex, repeatMode, shuffle, items.size)
        }
        relayEngine.publishState(JamProtocol.MSG_QUEUE, payload)
    }

    /**
     * Single source of truth for the host's playback snapshot. Stamps BOTH clock domains once,
     * at capture time: [JamPlaybackState.serverTimestamp] (relay server time, used by online
     * guests) and [JamPlaybackState.hostClockMs] (host wall clock, used by LAN guests).
     * Transports must forward these values untouched — never re-stamp.
     */
    private fun buildPlaybackState(song: Song?, isPlaying: Boolean, positionMs: Long): JamPlaybackState {
        val hostNow = System.currentTimeMillis()
        val serverNow = hostNow + _serverTimeOffset.value
        if (song == null) {
            return JamPlaybackState(isPlaying = false, positionMs = 0L, serverTimestamp = serverNow, hostClockMs = hostNow)
        }
        val asItem = song.toJamQueueItem()
        return JamPlaybackState(
            trackId = song.id,
            title = song.title,
            artist = song.artist,
            artworkUrl = song.albumArtUriString ?: "",
            source = asItem.source,
            isPlaying = isPlaying,
            positionMs = positionMs.coerceAtLeast(0L),
            serverTimestamp = serverNow,
            hostClockMs = hostNow,
            durationMs = song.duration,
            youtubeId = asItem.youtubeId,
            contentUri = song.contentUriString.takeIf { it.isNotBlank() }
        )
    }

    /** De-duplication: true when this playback snapshot is worth publishing. */
    private fun shouldPublishPlayback(state: JamPlaybackState, force: Boolean): Boolean {
        val now = System.currentTimeMillis()
        val songChanged = state.trackId != lastBroadcastSongId
        val playStateChanged = state.isPlaying != lastBroadcastIsPlaying
        // Position only advances while playing; comparing against an advancing estimate while
        // paused made every paused broadcast look like a seek.
        val expectedPos = if (lastBroadcastIsPlaying == true) {
            lastBroadcastPosMs + (now - lastBroadcastTimeMs)
        } else {
            lastBroadcastPosMs
        }
        val seeked = kotlin.math.abs(state.positionMs - expectedPos) > 1500L
        // Guests extrapolate between updates, so a slow heartbeat is enough (less traffic, less work).
        val heartbeatDue = state.isPlaying && (now - lastBroadcastTimeMs) >= 5000L
        if (!(force || songChanged || playStateChanged || seeked || heartbeatDue)) return false
        lastBroadcastSongId = state.trackId
        lastBroadcastIsPlaying = state.isPlaying
        lastBroadcastPosMs = state.positionMs
        lastBroadcastTimeMs = now
        return true
    }

    fun broadcastPlayback(song: Song?, isPlaying: Boolean, positionMs: Long, force: Boolean = false) {
        if (_currentRole.value != JamRole.HOST) return
        val state = buildPlaybackState(song, isPlaying, positionMs)
        _onlineRoom.value = _onlineRoom.value?.copy(playback = state)
        if (isPublishingOnline() && shouldPublishPlayback(state, force)) {
            relayEngine.publishState(JamProtocol.MSG_PLAYBACK, JamProtocol.playbackToJson(state))
        }
    }

    fun broadcastPlaybackStateAndQueue(
        song: Song?,
        isPlaying: Boolean,
        positionMs: Long,
        queue: List<Song>,
        currentIndex: Int,
        repeatMode: Int,
        shuffleEnabled: Boolean
    ) {
        if (_currentRole.value != JamRole.HOST) return

        // Position-based ids: the same song can appear in the queue more than once, and the UI
        // uses queueId as a LazyColumn key (duplicate keys crash).
        // Only songs added during the Jam carry an adder; the queue the host started with has none.
        val queueItems = queue.mapIndexed { i, s ->
            val by = queueAttribution[attributionKey(s.id, s.contentUriString, s.youtubeId)]
            s.toJamQueueItem(addedBy = by?.first.orEmpty(), addedByName = by?.second.orEmpty())
                .copy(queueId = "${i}_${s.id}")
        }
        val queueHash = queueItems.map { it.queueId to it.trackId }.hashCode()
        val state = buildPlaybackState(song, isPlaying, positionMs)

        _onlineRoom.value = _onlineRoom.value?.copy(
            playback = state,
            hostQueueList = queueItems,
            currentIndex = currentIndex,
            repeatMode = repeatMode,
            shuffleEnabled = shuffleEnabled
        )

        if (!isPublishingOnline()) return
        if (queueHash != lastBroadcastQueueHash) {
            lastBroadcastQueueHash = queueHash
            publishQueue(queueItems, currentIndex, repeatMode, shuffleEnabled)
        } else {
            // Same items, but index/repeat/shuffle may have changed: cheap to resend.
            publishQueue(queueItems, currentIndex, repeatMode, shuffleEnabled)
        }
        if (shouldPublishPlayback(state, force = false)) {
            relayEngine.publishState(JamProtocol.MSG_PLAYBACK, JamProtocol.playbackToJson(state))
        }
    }

    // =========================================================================================
    // Invites & room codes
    // =========================================================================================

    fun getInviteUrl(roomId: String): String =
        _inviteUrl.value?.takeIf { roomCode.equals(roomId, ignoreCase = true) } ?: "$WEBSITE_BASE_URL/$roomId"

    private fun updateInviteUrl() {
        val code = roomCode ?: run { _inviteUrl.value = null; _joinCode.value = null; return }
        _joinCode.value = hostConfig?.takeIf { _onlineRoom.value?.isOnline == true }
            ?.let { relayName(it) }?.let { "${it.uppercase()}-$code" } ?: code
        val room = _onlineRoom.value
        val base = "$WEBSITE_BASE_URL/$code"
        _inviteUrl.value = when {
            // Online: the host's relay address travels in the fragment (never sent to the web server).
            room?.isOnline == true && hostConfig != null ->
                base + "#r=" + hostConfig!!.toInviteToken()
            // Wi-Fi only: carry the host's LAN address so the QR works even where UDP discovery is blocked.
            room?.localHostIp != null && room.localPort != null ->
                "$base?localHost=${room.localHostIp}&localPort=${room.localPort}"
            else -> base
        }    }

    private fun normalizeRoomCode(roomIdInput: String): String {
        val cleanInput = roomIdInput.trim()
        return if (cleanInput.startsWith("http://") || cleanInput.startsWith("https://") || cleanInput.startsWith("pixelmusic://")) {
            android.net.Uri.parse(cleanInput).lastPathSegment?.trim()?.uppercase() ?: ""
        } else {
            cleanInput.replace("-", "").replace(" ", "").uppercase()
        }
    }

    /** The relay's workers.dev name: `https://pixelmusic-relay.<name>.workers.dev` -> `<name>`. */
    private fun relayName(config: RelayConfig): String? =
        Regex("""^https://pixelmusic-relay\.([a-z0-9-]+)\.workers\.dev$""").find(config.baseUrl)?.groupValues?.get(1)

    /**
     * A typed online join code `<relay name>-<ROOM>` (also with a space instead of the dash).
     * Returns the host's relay and the room code, or null for a plain room code / link.
     */
    private fun parseHostCode(input: String): Pair<RelayConfig, String>? {
        val t = input.trim()
        if (t.contains("://")) return null
        val m = Regex("""^([A-Za-z0-9][A-Za-z0-9-]{0,62})[-\s]+([2-9A-HJ-NP-Za-hj-np-z]{6,8})$""").find(t) ?: return null
        val name = m.groupValues[1].lowercase().trimEnd('-')
        val room = m.groupValues[2].uppercase()
        if (name.isBlank()) return null
        return RelayConfig("https://pixelmusic-relay.$name.workers.dev") to room
    }

    /** Host relay from an invite link: `...#r=<token>` (or `?r=<token>`). */
    private fun parseInviteConfig(input: String): RelayConfig? {
        val uri = runCatching { android.net.Uri.parse(input.trim()) }.getOrNull() ?: return null
        val token = uri.encodedFragment
            ?.split('&')
            ?.firstOrNull { it.startsWith("r=") }
            ?.removePrefix("r=")
            ?: runCatching { uri.getQueryParameter("r") }.getOrNull()
        return token?.takeIf { it.isNotBlank() }?.let(RelayConfig::fromInviteToken)
    }

    /** Random 6-char code (32^6 ≈ 1 billion; collisions on one relay are negligible). */
    private fun generateRoomCode(): String =
        String(CharArray(6) { codeAlphabet[secureRandom.nextInt(codeAlphabet.size)] })
}
