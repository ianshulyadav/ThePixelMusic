package com.unshoo.pixelmusic.data.jam.wifi

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import com.unshoo.pixelmusic.data.jam.model.JamControlAction
import com.unshoo.pixelmusic.data.jam.model.JamParticipant
import com.unshoo.pixelmusic.data.jam.model.JamProtocol
import com.unshoo.pixelmusic.data.jam.model.JamRoom
import com.unshoo.pixelmusic.data.notification.JamNotificationManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import timber.log.Timber
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

data class NearbyJamInfo(
    val roomId: String,
    val hostName: String,
    val hostIp: String,
    val port: Int,
    val discoveredAt: Long = System.currentTimeMillis()
)

/**
 * Direct same-Wi-Fi Jam transport (works fully offline).
 *
 * Host: a tiny HTTP server that serves JamManager's room ([hostRoomProvider]) using the shared
 * [JamProtocol] format. Guests long-poll `/sync?since=<version>`: the request is held until the
 * room changes (or [LONG_POLL_MS] passes), so updates are pushed immediately with ~0 idle traffic
 * instead of the old 25-requests-per-second polling. Every guest gets a random session token on
 * `/join`; all other requests must carry it, and removed guests are banned.
 *
 * Guest: one long-poll loop plus a separate clock-sync loop (`/time`, minimum-RTT sample). If the
 * host can't be reached for [HOST_LOST_MS], [onHostLost] fires.
 */
@Singleton
class LocalWifiJamEngine @Inject constructor(
    @ApplicationContext private val context: Context,
    private val notificationManager: JamNotificationManager
) {
    companion object {
        private const val TAG = "PixelMusic-WifiJam"
        private const val BEACON_PORT = 58245
        private const val BEACON_MAGIC = "pixelmusic_jam"
        private const val LONG_POLL_MS = 4_000L
        // Guests keep playing while the host is unreachable and re-sync when it answers again.
        private const val HOST_LOST_MS = 15L * 60 * 1000
        private const val CLOCK_SYNC_INTERVAL_MS = 15_000L
        private const val CLOCK_SYNC_STEADY_MS = 60_000L
        /** Lookup by typed code waits 4 s, so this must stay comfortably below that. */
        private const val BEACON_INTERVAL_MS = 3_000L
    }

    private val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
    private val connectivityManager = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    private var multicastLock: WifiManager.MulticastLock? = null

    private val scope = CoroutineScope(
        SupervisorJob() + Dispatchers.IO +
            CoroutineExceptionHandler { _, e -> Timber.tag(TAG).e(e, "Uncaught Wi-Fi Jam error") }
    )
    private val random = SecureRandom()

    // =========================================================================================
    // Host state
    // =========================================================================================

    /** JamManager's current room (settings, log, playback, queue, all participants). */
    var hostRoomProvider: (() -> JamRoom?)? = null

    /** (action, senderUserId). JamManager authorizes the sender before applying anything. */
    /** (action, sender uid, message id for de-duplication) */
    var onHostControlActionReceived: ((JamControlAction, String?, String?) -> Unit)? = null

    /** A LAN guest joined or re-joined (JamManager logs + notifies). */
    var onLanGuestJoined: ((JamParticipant) -> Unit)? = null

    /** A LAN guest left. */
    var onLanGuestLeft: ((JamParticipant) -> Unit)? = null

    private var hostServerSocket: ServerSocket? = null
    private var hostServerJob: Job? = null
    private var hostBeaconJob: Job? = null
    @Volatile private var hostRoomId: String? = null
    @Volatile private var hostBeaconName: String = ""
    private val hostParticipants = ConcurrentHashMap<String, JamParticipant>()
    private val guestTokens = ConcurrentHashMap<String, String>()
    private val bannedGuests = ConcurrentHashMap.newKeySet<String>()
    private val roomVersion = MutableStateFlow(0L)

    // Guests connected directly over LAN while hosting; JamManager merges these into the host's
    // room so they can be seen, approved and kicked.
    private val _hostLanParticipants = MutableStateFlow<Map<String, JamParticipant>>(emptyMap())
    val hostLanParticipants: StateFlow<Map<String, JamParticipant>> = _hostLanParticipants.asStateFlow()

    fun getHostParticipant(userId: String): JamParticipant? = hostParticipants[userId]

    fun getHostPort(): Int? = hostServerSocket?.localPort

    // =========================================================================================
    // Guest state
    // =========================================================================================

    var onKickedByHost: (() -> Unit)? = null
    var onHostLost: (() -> Unit)? = null

    private val _isLocalConnected = MutableStateFlow(false)
    val isLocalConnected: StateFlow<Boolean> = _isLocalConnected.asStateFlow()

    private val _localRoomState = MutableStateFlow<JamRoom?>(null)
    val localRoomState: StateFlow<JamRoom?> = _localRoomState.asStateFlow()

    /** Host clock minus our clock (host = local + offset). */
    private val _localClockOffset = MutableStateFlow(0L)
    val localClockOffset: StateFlow<Long> = _localClockOffset.asStateFlow()

    /** Last successful sync with the host (0 when not connected). */
    @Volatile var lastClientSyncOkAt: Long = 0L
        private set

    @Volatile private var myClientUserId: String? = null
    @Volatile private var myClientToken: String? = null
    @Volatile private var connectedHostIp: String? = null
    @Volatile private var connectedHostPort: Int? = null
    @Volatile private var clientVersion = -1L
    private var clientSyncJob: Job? = null
    private var clientClockJob: Job? = null

    /** Participant id the host assigned to us in the current LAN session. */
    val clientUserId: String? get() = myClientUserId

    // =========================================================================================
    // Discovery state
    // =========================================================================================

    private val _nearbyJams = MutableStateFlow<List<NearbyJamInfo>>(emptyList())
    val nearbyJams: StateFlow<List<NearbyJamInfo>> = _nearbyJams.asStateFlow()

    private val _isDiscovering = MutableStateFlow(false)
    val isDiscovering: StateFlow<Boolean> = _isDiscovering.asStateFlow()
    private var udpDiscoveryJob: Job? = null
    private var udpCleanupJob: Job? = null
    private var discoverySocket: DatagramSocket? = null

    // =========================================================================================
    // Network helpers
    // =========================================================================================

    /**
     * IPv4 address of the Wi-Fi/Ethernet network (or the hotspot interface when this phone is
     * the hotspot). Never a cellular, VPN or loopback address.
     */
    fun getLocalWifiIp(): String? {
        try {
            val cm = connectivityManager
            if (cm != null) {
                for (network in cm.allNetworks) {
                    val caps = cm.getNetworkCapabilities(network) ?: continue
                    val isLan = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                        caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
                    if (!isLan || caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) continue
                    val ip = cm.getLinkProperties(network)?.linkAddresses
                        ?.map { it.address }
                        ?.firstOrNull { it is Inet4Address && !it.isLoopbackAddress }
                        ?.hostAddress
                    if (!ip.isNullOrBlank()) return ip
                }
            }
            // Hotspot host: the AP interface isn't exposed as a Network, so look at interface names.
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return null
            for (intf in interfaces) {
                if (intf.isLoopback || !intf.isUp) continue
                val name = intf.name.lowercase()
                if (!(name.startsWith("wlan") || name.startsWith("ap") || name.startsWith("swlan") || name.startsWith("eth"))) continue
                intf.inetAddresses.toList()
                    .firstOrNull { it is Inet4Address && !it.isLoopbackAddress && it.isSiteLocalAddress }
                    ?.hostAddress
                    ?.let { return it }
            }
        } catch (e: Exception) {
            Timber.tag(TAG).w("Error detecting local IP: %s", e.message)
        }
        return null
    }

    private fun getBroadcastAddresses(): List<InetAddress> {
        val broadcastList = mutableListOf<InetAddress>()
        try {
            broadcastList.add(InetAddress.getByName("255.255.255.255"))
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return broadcastList
            for (intf in interfaces) {
                if (intf.isLoopback || !intf.isUp) continue
                for (interfaceAddress in intf.interfaceAddresses) {
                    val broadcast = interfaceAddress.broadcast
                    if (broadcast != null && broadcast !in broadcastList) broadcastList.add(broadcast)
                }
            }
        } catch (_: Exception) {
        }
        return broadcastList
    }

    private fun acquireMulticastLock() {
        try {
            if (multicastLock == null && wifiManager != null) {
                multicastLock = wifiManager.createMulticastLock("PixelMusicWifiJamMulticast").apply {
                    setReferenceCounted(false)
                    acquire()
                }
            }
        } catch (e: Exception) {
            Timber.tag(TAG).w("Could not acquire multicast lock: %s", e.message)
        }
    }

    private fun releaseMulticastLock() {
        try {
            if (multicastLock?.isHeld == true) multicastLock?.release()
            multicastLock = null
        } catch (e: Exception) {
            Timber.tag(TAG).w("Could not release multicast lock: %s", e.message)
        }
    }

    private fun newToken(): String = ByteArray(16).also { random.nextBytes(it) }.joinToString("") { "%02x".format(it) }

    // =========================================================================================
    // HOST: server + beacon
    // =========================================================================================

    fun startLocalHost(room: JamRoom, hostParticipant: JamParticipant) {
        stopLocalHost()
        hostRoomId = room.roomId
        hostBeaconName = room.hostName
        hostParticipants[hostParticipant.userId] = hostParticipant
        publishHostParticipants()

        try {
            val serverSocket = ServerSocket(0)
            hostServerSocket = serverSocket
            val port = serverSocket.localPort
            Timber.tag(TAG).d("Local Jam server started on port %d", port)

            hostServerJob = scope.launch {
                while (isActive && !serverSocket.isClosed) {
                    try {
                        val socket = serverSocket.accept()
                        socket.soTimeout = 5_000
                        socket.tcpNoDelay = true
                        launch { handleClientSocket(socket) }
                    } catch (e: Exception) {
                        if (!serverSocket.isClosed) Timber.tag(TAG).w("Error accepting local connection: %s", e.message)
                    }
                }
            }
            startUdpBeacon(room.roomId, port)
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "Failed to start local host server")
        }
    }

    /** JamManager calls this whenever the host room changes; wakes every waiting long-poll. */
    fun notifyHostRoomChanged() {
        roomVersion.update { it + 1 }
    }

    fun updateHostName(hostName: String) {
        hostBeaconName = hostName
        hostParticipants.values.firstOrNull { it.isHost }?.let { hostP ->
            hostParticipants[hostP.userId] = hostP.copy(name = hostName)
            publishHostParticipants()
        }
    }

    fun approveParticipant(userId: String) {
        hostParticipants[userId]?.let {
            hostParticipants[userId] = it.copy(isPending = false)
            publishHostParticipants()
        }
    }

    /** Removes and bans a LAN guest; their token stops working immediately. */
    fun rejectParticipant(userId: String) {
        bannedGuests.add(userId)
        guestTokens.remove(userId)
        if (hostParticipants.remove(userId) != null) publishHostParticipants()
    }

    fun stopLocalHost() {
        hostBeaconJob?.cancel()
        hostBeaconJob = null
        try {
            hostServerSocket?.close()
        } catch (e: Exception) {
            Timber.tag(TAG).w("Error closing host server socket: %s", e.message)
        }
        hostServerSocket = null
        hostServerJob?.cancel()
        hostServerJob = null
        hostRoomId = null
        hostParticipants.clear()
        guestTokens.clear()
        bannedGuests.clear()
        publishHostParticipants()
    }

    private fun publishHostParticipants() {
        _hostLanParticipants.value = HashMap(hostParticipants)
        notifyHostRoomChanged()
    }

    private fun startUdpBeacon(roomId: String, port: Int) {
        hostBeaconJob?.cancel()
        val beaconWarned = mutableSetOf<InetAddress?>() // log each refused target once, not every 1.5 s
        hostBeaconJob = scope.launch {
            val beaconSocket = try {
                DatagramSocket().apply { broadcast = true }
            } catch (e: Exception) {
                Timber.tag(TAG).w("Error creating beacon socket: %s", e.message)
                null
            }
            while (isActive && beaconSocket != null && !beaconSocket.isClosed) {
                try {
                    val json = JSONObject()
                        .put("app", BEACON_MAGIC)
                        .put("roomId", roomId)
                        .put("hostName", hostBeaconName)
                        .put("port", port)
                    val buffer = json.toString().toByteArray(StandardCharsets.UTF_8)
                    val targets = getBroadcastAddresses()
                    var sent = 0
                    for (target in targets) {
                        // Some targets (e.g. 255.255.255.255 or a cellular interface) are refused
                        // with EPERM; that must not stop the subnet broadcast from going out.
                        try {
                            beaconSocket.send(DatagramPacket(buffer, buffer.size, target, BEACON_PORT))
                            sent++
                        } catch (e: Exception) {
                            if (beaconWarned.add(target)) {
                                Timber.tag(TAG).d("UDP beacon to %s refused: %s", target.hostAddress, e.message)
                            }
                        }
                    }
                    if (sent == 0 && targets.isNotEmpty() && beaconWarned.add(null)) {
                        Timber.tag(TAG).w("UDP beacon could not reach any broadcast address")
                    }
                } catch (e: Exception) {
                    if (isActive) Timber.tag(TAG).w("UDP beacon send error: %s", e.message)
                }
                delay(BEACON_INTERVAL_MS)
            }
            try {
                beaconSocket?.close()
            } catch (_: Exception) {
            }
        }
    }

    private suspend fun handleClientSocket(socket: Socket) {
        try {
            socket.use { s ->
                val reader = BufferedReader(InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8))
                val line = reader.readLine() ?: return
                val parts = line.split(" ")
                if (parts.size < 2) return
                val method = parts[0]
                val uri = android.net.Uri.parse(parts[1])
                val path = uri.path.orEmpty()

                val (status, body) = when {
                    path == "/time" -> 200 to JSONObject().put("serverTime", System.currentTimeMillis())
                    path == "/join" && method == "POST" -> handleJoin(uri)
                    path == "/sync" -> handleSync(uri)
                    (path == "/control" || path == "/queue") && method == "POST" -> handleControl(uri)
                    path == "/leave" && method == "POST" -> handleLeave(uri)
                    else -> 404 to JSONObject().put("error", "not found")
                }
                writeResponse(s, status, body)
            }
        } catch (e: Exception) {
            Timber.tag(TAG).w("Error handling client request: %s", e.message)
        }
    }

    private fun writeResponse(s: Socket, status: Int, body: JSONObject) {
        val bytes = body.toString().toByteArray(StandardCharsets.UTF_8)
        val reason = when (status) {
            200 -> "OK"
            403 -> "Forbidden"
            404 -> "Not Found"
            else -> "Error"
        }
        val header = "HTTP/1.1 $status $reason\r\n" +
            "Content-Type: application/json; charset=UTF-8\r\n" +
            "Content-Length: ${bytes.size}\r\n" +
            "Connection: close\r\n\r\n"
        val out = s.getOutputStream()
        out.write(header.toByteArray(StandardCharsets.US_ASCII))
        out.write(bytes)
        out.flush()
    }

    /** Valid uid + token for a current (not banned) LAN guest. */
    private fun authorizedGuest(uri: android.net.Uri): String? {
        val uid = uri.getQueryParameter("uid")?.takeIf { it.isNotBlank() } ?: return null
        val token = uri.getQueryParameter("token") ?: return null
        if (uid in bannedGuests) return null
        return uid.takeIf { guestTokens[uid] == token && hostParticipants.containsKey(uid) }
    }

    private fun handleJoin(uri: android.net.Uri): Pair<Int, JSONObject> {
        val room = hostRoomProvider?.invoke() ?: return 404 to JSONObject().put("error", "no room")
        val uid = uri.getQueryParameter("uid")?.takeIf { it.isNotBlank() }
            ?: return 403 to JSONObject().put("error", "missing uid")
        if (uid in bannedGuests) return 403 to JSONObject().put("error", "banned")
        val name = uri.getQueryParameter("name")?.ifBlank { null } ?: "Guest"
        val existing = hostParticipants[uid]
        val participant = JamParticipant(
            userId = uid,
            name = name,
            isHost = false,
            isPending = existing?.isPending ?: room.settings.requireHostApprovalToJoin,
            joinedAt = existing?.joinedAt ?: System.currentTimeMillis(),
            device = uri.getQueryParameter("device").orEmpty()
        )
        val token = guestTokens.getOrPut(uid) { newToken() }
        hostParticipants[uid] = participant
        publishHostParticipants()
        if (existing == null) onLanGuestJoined?.invoke(participant)
        val payload = buildSyncPayload(hostRoomProvider?.invoke() ?: room)
            .put("you", JSONObject().put("userId", uid).put("token", token))
        return 200 to payload
    }

    private suspend fun handleSync(uri: android.net.Uri): Pair<Int, JSONObject> {
        authorizedGuest(uri) ?: return 403 to JSONObject().put("error", "not a member")
        val since = uri.getQueryParameter("since")?.toLongOrNull() ?: -1L
        if (since == roomVersion.value) {
            // Long-poll: hold the request until the room changes (or timeout → unchanged reply).
            withTimeoutOrNull(LONG_POLL_MS) { roomVersion.first { it != since } }
        }
        val room = hostRoomProvider?.invoke() ?: return 404 to JSONObject().put("error", "no room")
        return 200 to buildSyncPayload(room)
    }

    private fun handleControl(uri: android.net.Uri): Pair<Int, JSONObject> {
        val uid = authorizedGuest(uri) ?: return 403 to JSONObject().put("error", "not a member")
        val action = parseAction(uri)
        if (action != null) onHostControlActionReceived?.invoke(action, uid, uri.getQueryParameter("mid"))
        return 200 to JSONObject().put("ok", action != null)
    }

    private fun handleLeave(uri: android.net.Uri): Pair<Int, JSONObject> {
        val uid = authorizedGuest(uri) ?: return 200 to JSONObject().put("ok", true)
        guestTokens.remove(uid)
        hostParticipants.remove(uid)?.let { onLanGuestLeft?.invoke(it) }
        publishHostParticipants()
        return 200 to JSONObject().put("ok", true)
    }

    private fun parseAction(uri: android.net.Uri): JamControlAction? {
        val json = JSONObject()
        uri.queryParameterNames.forEach { key -> json.put(key, uri.getQueryParameter(key)) }
        // Query params arrive as strings: coerce the typed fields the protocol expects.
        json.optString("positionMs").toLongOrNull()?.let { json.put("positionMs", it) }
        json.optString("index").toIntOrNull()?.let { json.put("index", it) }
        json.optString("mode").toIntOrNull()?.let { json.put("mode", it) }
        json.optString("enabled").toBooleanStrictOrNull()?.let { json.put("enabled", it) }
        json.optString("isPlayNext").toBooleanStrictOrNull()?.let { json.put("isPlayNext", it) }
        if (json.optString("type").isBlank()) {
            // `/queue` and older clients use `action=` / bare track params.
            val legacy = json.optString("action").ifBlank { if (json.has("title")) "addTrack" else "" }
            json.put("type", legacy)
        }
        if (json.optString("type") == "addTrack" && !json.has("track")) {
            json.put(
                "track",
                JSONObject()
                    .put("trackId", json.optString("trackId"))
                    .put("title", json.optString("title"))
                    .put("artist", json.optString("artist"))
                    .put("artworkUrl", json.optString("artworkUrl"))
                    .put("source", json.optString("source", "YOUTUBE"))
                    .put("durationMs", json.optString("durationMs").toLongOrNull() ?: 0L)
                    .put("youtubeId", json.optString("youtubeId"))
                    .put("contentUri", json.optString("contentUri"))
            )
        }
        return JamProtocol.controlFromJson(json)
    }

    private fun buildSyncPayload(room: JamRoom): JSONObject {
        val withHostParticipants = room.copy(participants = hostParticipants + room.participants)
        return JSONObject()
            .put("v", JamProtocol.VERSION)
            .put("version", roomVersion.value)
            .put("serverTime", System.currentTimeMillis())
            .put("room", JamProtocol.roomToJson(withHostParticipants))
            .apply { room.playback?.let { put("playback", JamProtocol.playbackToJson(it)) } }
            .put(
                "queue",
                JamProtocol.queueToJson(room.hostQueueList, room.currentIndex, room.repeatMode, room.shuffleEnabled, room.hostQueueList.size)
            )
    }

    // =========================================================================================
    // DISCOVERY
    // =========================================================================================

    fun startDiscovery() {
        if (_isDiscovering.value) return
        acquireMulticastLock()
        _isDiscovering.value = true

        udpDiscoveryJob?.cancel()
        udpDiscoveryJob = scope.launch {
            val socket = try {
                DatagramSocket(null).apply {
                    reuseAddress = true
                    broadcast = true
                    bind(InetSocketAddress(BEACON_PORT))
                    // stopDiscovery() closes the socket, which unblocks receive(); the timeout
                    // only bounds the isActive check, so it needn't wake the CPU often.
                    soTimeout = 5_000
                }
            } catch (e: Exception) {
                Timber.tag(TAG).e(e, "Failed to bind UDP discovery socket on port %d", BEACON_PORT)
                null
            }
            discoverySocket = socket
            val rxBuffer = ByteArray(2048)

            while (isActive && socket != null && !socket.isClosed) {
                try {
                    val packet = DatagramPacket(rxBuffer, rxBuffer.size)
                    socket.receive(packet)
                    val text = String(packet.data, 0, packet.length, StandardCharsets.UTF_8).trim()
                    if (!text.startsWith("{") || !text.contains(BEACON_MAGIC)) continue
                    val json = JSONObject(text)
                    if (json.optString("app") != BEACON_MAGIC) continue
                    val roomId = json.optString("roomId")
                    val hostName = json.optString("hostName", "Nearby Friend")
                    val hostPort = json.optInt("port", 0)
                    val hostIp = packet.address?.hostAddress
                    if (roomId.isNotBlank() && !hostIp.isNullOrBlank() && hostPort > 0 && roomId != hostRoomId) {
                        val isNew = _nearbyJams.value.none { it.roomId == roomId }
                        val info = NearbyJamInfo(roomId, hostName, hostIp, hostPort, System.currentTimeMillis())
                        _nearbyJams.value = _nearbyJams.value.filterNot { it.roomId == roomId } + info
                        if (isNew) {
                            Timber.tag(TAG).i("Discovered Wi-Fi Jam via UDP: Room %s at %s:%d (%s)", roomId, hostIp, hostPort, hostName)
                            notificationManager.notifyNearbyJam(roomId, hostName, hostIp, hostPort)
                        }
                    }
                } catch (_: SocketTimeoutException) {
                    // Timeout allows checking isActive
                } catch (e: Exception) {
                    if (isActive && !socket.isClosed) Timber.tag(TAG).w("Error receiving UDP discovery packet: %s", e.message)
                }
            }
            try {
                socket?.close()
            } catch (_: Exception) {
            }
        }

        udpCleanupJob?.cancel()
        udpCleanupJob = scope.launch {
            while (isActive) {
                delay(2500)
                val now = System.currentTimeMillis()
                val fresh = _nearbyJams.value.filter { now - it.discoveredAt < 7000 }
                if (fresh.size != _nearbyJams.value.size) _nearbyJams.value = fresh
            }
        }
    }

    fun stopDiscovery() {
        if (!_isDiscovering.value) return
        _isDiscovering.value = false
        udpDiscoveryJob?.cancel()
        udpDiscoveryJob = null
        udpCleanupJob?.cancel()
        udpCleanupJob = null
        try {
            discoverySocket?.close()
        } catch (_: Exception) {
        }
        discoverySocket = null
        releaseMulticastLock()
    }

    // =========================================================================================
    // GUEST
    // =========================================================================================

    /** Join a host directly over LAN. */
    suspend fun joinLocalWifiJam(
        hostIp: String,
        port: Int,
        userName: String,
        device: String,
        userId: String
    ): Result<JamRoom> = withContext(Dispatchers.IO) {
        try {
            val params = "uid=${enc(userId)}&name=${enc(userName)}&device=${enc(device)}"
            val (code, text) = httpRequest(hostIp, port, "POST", "/join?$params", 3_000, 3_000)
            if (code == 403) return@withContext Result.failure(IllegalStateException("You were removed from this Jam by the host."))
            if (code != 200) return@withContext Result.failure(Exception("Host returned HTTP $code"))

            val json = JSONObject(text)
            val you = json.optJSONObject("you")
            myClientUserId = you?.optString("userId")?.ifBlank { null } ?: userId
            myClientToken = you?.optString("token")?.ifBlank { null }
            connectedHostIp = hostIp
            connectedHostPort = port
            val room = applySyncPayload(json)
            _isLocalConnected.value = true
            lastClientSyncOkAt = System.currentTimeMillis()
            notificationManager.notifyUserJoinedJam(room.hostName, room.roomId)
            startClientLoops(hostIp, port)
            Result.success(room)
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "Failed to connect to local Wi-Fi Jam")
            _isLocalConnected.value = false
            Result.failure(e)
        }
    }

    private fun applySyncPayload(json: JSONObject): JamRoom {
        clientVersion = json.optLong("version", -1L)
        val base = JamProtocol.applyRoomJson(null, json.optJSONObject("room") ?: JSONObject())
        val queue = json.optJSONObject("queue")
        val room = base.copy(
            playback = json.optJSONObject("playback")?.let(JamProtocol::playbackFromJson),
            hostQueueList = queue?.let(JamProtocol::queueItemsFromJson) ?: emptyList(),
            currentIndex = queue?.optInt("currentIndex", 0) ?: 0,
            repeatMode = queue?.optInt("repeatMode", 0) ?: 0,
            shuffleEnabled = queue?.optBoolean("shuffleEnabled", false) ?: false
        )
        _localRoomState.value = room
        return room
    }

    private fun startClientLoops(hostIp: String, port: Int) {
        clientSyncJob?.cancel()
        clientClockJob?.cancel()

        clientSyncJob = scope.launch {
            while (isActive && _isLocalConnected.value) {
                val path = "/sync?since=$clientVersion&${authQuery()}"
                val result = runCatching { httpRequest(hostIp, port, "GET", path, 3_000, (LONG_POLL_MS + 4_000).toInt()) }
                val (code, text) = result.getOrElse { 0 to "" }
                when (code) {
                    200 -> {
                        lastClientSyncOkAt = System.currentTimeMillis()
                        val room = runCatching { applySyncPayload(JSONObject(text)) }.getOrNull()
                        val me = myClientUserId
                        if (room != null && me != null && !room.participants.containsKey(me)) {
                            Timber.tag(TAG).w("No longer in the host's participants; treating as removed")
                            handleKicked()
                            return@launch
                        }
                    }
                    403 -> {
                        Timber.tag(TAG).w("Host rejected our session token; removed from the Jam")
                        handleKicked()
                        return@launch
                    }
                    else -> {
                        if (System.currentTimeMillis() - lastClientSyncOkAt > HOST_LOST_MS) {
                            Timber.tag(TAG).w("Host unreachable for %d ms over Wi-Fi", HOST_LOST_MS)
                            leaveLocalWifiJam(notifyHost = false)
                            onHostLost?.invoke()
                            return@launch
                        }
                        delay(1_000)
                    }
                }
            }
        }

        clientClockJob = scope.launch {
            var syncs = 0
            while (isActive && _isLocalConnected.value) {
                measureClockOffset(hostIp, port)?.let { _localClockOffset.value = it }
                // Converge quickly, then back off: phone clocks drift by milliseconds per hour.
                delay(if (++syncs < 3) CLOCK_SYNC_INTERVAL_MS else CLOCK_SYNC_STEADY_MS)
            }
        }
    }

    /** NTP-style offset from 5 quick `/time` requests, keeping the minimum-RTT sample. */
    private fun measureClockOffset(hostIp: String, port: Int): Long? {
        var best: Pair<Long, Long>? = null
        repeat(5) {
            try {
                val t0 = System.currentTimeMillis()
                val (code, text) = httpRequest(hostIp, port, "GET", "/time", 1_000, 1_000)
                val t1 = System.currentTimeMillis()
                if (code == 200) {
                    val serverTime = JSONObject(text).optLong("serverTime")
                    val rtt = t1 - t0
                    val offset = serverTime + rtt / 2 - t1
                    if (best == null || rtt < best!!.first) best = rtt to offset
                }
            } catch (_: Exception) {
            }
        }
        return best?.second
    }

    private fun handleKicked() {
        leaveLocalWifiJam(notifyHost = false)
        onKickedByHost?.invoke()
    }

    fun leaveLocalWifiJam(notifyHost: Boolean = true) {
        val ip = connectedHostIp
        val port = connectedHostPort
        val auth = if (myClientToken != null) authQuery() else null
        if (notifyHost && ip != null && port != null && auth != null) {
            scope.launch { runCatching { httpRequest(ip, port, "POST", "/leave?$auth", 1_500, 1_500) } }
        }
        clientSyncJob?.cancel()
        clientSyncJob = null
        clientClockJob?.cancel()
        clientClockJob = null
        connectedHostIp = null
        connectedHostPort = null
        myClientUserId = null
        myClientToken = null
        clientVersion = -1L
        lastClientSyncOkAt = 0L
        _isLocalConnected.value = false
        _localRoomState.value = null
        _localClockOffset.value = 0L
    }

    suspend fun sendControlAction(
        action: JamControlAction,
        guestName: String = "Guest",
        senderId: String? = null
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val ip = connectedHostIp ?: return@withContext Result.failure(IllegalStateException("Not connected to host"))
        val port = connectedHostPort ?: return@withContext Result.failure(IllegalStateException("No host port"))
        val json = JamProtocol.controlToJson(action, myClientUserId ?: senderId.orEmpty(), guestName)
        val params = StringBuilder()
        json.keys().forEach { key ->
            if (key == "track") return@forEach
            params.append(enc(key)).append('=').append(enc(json.get(key).toString())).append('&')
        }
        json.optJSONObject("track")?.let { track ->
            track.keys().forEach { key ->
                params.append(enc(key)).append('=').append(enc(track.get(key).toString())).append('&')
            }
        }
        params.append(authQuery())
        try {
            val (code, _) = httpRequest(ip, port, "POST", "/control?$params", 2_000, 2_000)
            when (code) {
                200 -> Result.success(Unit)
                403 -> {
                    handleKicked()
                    Result.failure(IllegalStateException("Removed from the Jam"))
                }
                else -> Result.failure(Exception("HTTP $code"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun authQuery(): String =
        "uid=${enc(myClientUserId.orEmpty())}&token=${enc(myClientToken.orEmpty())}"

    private fun enc(value: String): String = URLEncoder.encode(value, "UTF-8")

    /** Minimal HTTP request; returns (status, body). */
    private fun httpRequest(
        ip: String,
        port: Int,
        method: String,
        pathAndQuery: String,
        connectTimeoutMs: Int,
        readTimeoutMs: Int
    ): Pair<Int, String> {
        val conn = URL("http://$ip:$port$pathAndQuery").openConnection() as HttpURLConnection
        try {
            conn.requestMethod = method
            conn.connectTimeout = connectTimeoutMs
            conn.readTimeout = readTimeoutMs
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            // Reading the body to the end and closing the stream (no disconnect()) returns the
            // socket to HttpURLConnection's keep-alive pool, so the ~4 s long-poll reuses it
            // instead of opening a new TCP connection each time.
            val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            return code to text
        } catch (e: Exception) {
            conn.disconnect() // don't pool a broken connection
            throw e
        }
    }
}
