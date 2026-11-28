package com.unshoo.pixelmusic.data.sync.relay

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import timber.log.Timber
import java.security.SecureRandom
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.min

/** One of the owner's devices connected to their relay. */
data class OwnerDevice(
    val id: String,
    val name: String,
    val platform: String,
    val online: Boolean,
    val lastSeen: Long
)

/** A message from another of the owner's devices (device switching). */
data class DeviceMessage(val from: String, val payload: String)

/**
 * The user's own relay (their Cloudflare account) and this device's link to it.
 *
 * Devices holding the same relay + owner key are the same account: they can host Jams, see each
 * other and switch playback between them. The first device installs the relay from a Cloudflare
 * token; others link with a code the first one shows.
 */
@Singleton
class RelayAccount @Inject constructor(
    @ApplicationContext private val context: Context,
    private val installer: CloudflareInstaller
) {
    companion object {
        private const val TAG = "PixelMusic-Relay"
        private const val KEY_CONFIG = "relay_config"
        private const val KEY_DEVICE_ID = "device_id"
        private const val KEY_RECENT_HOSTS = "recent_hosts"
        private const val MAX_RECENT_HOSTS = 5
    }

    enum class LinkState { NOT_CONFIGURED, CONNECTING, LINKED, ERROR }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val prefs: SharedPreferences = securePrefs()
    private val http = OkHttpClient.Builder().pingInterval(25, TimeUnit.SECONDS).readTimeout(0, TimeUnit.MILLISECONDS).build()

    private val _config = MutableStateFlow(loadConfig())
    /** Our own relay (with owner key), or null when not set up. */
    val ownConfig: StateFlow<RelayConfig?> = _config.asStateFlow()

    private val _linkState = MutableStateFlow(if (_config.value == null) LinkState.NOT_CONFIGURED else LinkState.CONNECTING)
    val linkState: StateFlow<LinkState> = _linkState.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    private val _devices = MutableStateFlow<List<OwnerDevice>>(emptyList())
    val devices: StateFlow<List<OwnerDevice>> = _devices.asStateFlow()

    private val _messages = MutableSharedFlow<DeviceMessage>(extraBufferCapacity = 16)
    val messages: SharedFlow<DeviceMessage> = _messages

    private val _lastPlayback = MutableStateFlow<DeviceMessage?>(null)
    /** Latest playback snapshot published by one of our devices (for "continue here"). */
    val lastPlayback: StateFlow<DeviceMessage?> = _lastPlayback.asStateFlow()

    /** This device may host Jams (it holds the owner key). */
    val canHost: StateFlow<Boolean> = _config.map { it?.isOwner == true }.stateIn(scope, SharingStarted.Eagerly, _config.value?.isOwner == true)

    val deviceId: String by lazy {
        prefs.getString(KEY_DEVICE_ID, null) ?: run {
            val b = ByteArray(12).also { SecureRandom().nextBytes(it) }
            val id = "d" + b.joinToString("") { "%02x".format(it) }
            prefs.edit().putString(KEY_DEVICE_ID, id).apply()
            id
        }
    }

    @Volatile private var socket: WebSocket? = null
    @Volatile private var generation = 0
    @Volatile private var attempt = 0
    private var reconnectJob: Job? = null

    init {
        _config.value?.let { connect(it) }
    }

    fun deviceName(): String {
        val model = Build.MODEL
        val manufacturer = Build.MANUFACTURER
        return if (model.startsWith(manufacturer, ignoreCase = true)) model
        else "${manufacturer.replaceFirstChar { it.uppercase() }} $model"
    }

    /** Installs the relay on the user's Cloudflare account and links this device as owner. */
    suspend fun installWithToken(token: String, onStep: (CloudflareInstaller.Step) -> Unit): Result<Unit> =
        installer.install(token, onStep).map { save(it) }

    /** Links this device with a code shown by another of the owner's devices. */
    fun linkWithCode(text: String): Result<Unit> {
        val cfg = RelayConfig.fromLinkCode(text)
            ?: return Result.failure(IllegalArgumentException("That's not a PixelMusic link code. Copy it again from your other device."))
        save(cfg)
        return Result.success(Unit)
    }

    /** Code to show on this device so the owner's other device can link (contains the owner key). */
    fun linkCode(): String? = _config.value?.takeIf { it.isOwner }?.toLinkCode()

    fun removeConfig() {
        disconnect()
        prefs.edit().remove(KEY_CONFIG).apply()
        _config.value = null
        _devices.value = emptyList()
        _linkState.value = LinkState.NOT_CONFIGURED
        _lastError.value = null
    }

    /** Hides a device from the list (it reappears if it connects again). */
    fun forgetDevice(id: String) {
        socket?.send(JSONObject().put("t", "forget").put("id", id).toString())
    }

    /** Sends a command to one of our other devices (or all of them when [to] is null). */
    fun sendToDevice(to: String?, payload: String): Boolean =
        socket?.send(JSONObject().put("t", "msg").put("to", to.orEmpty()).put("p", payload).toString()) == true

    /** Publishes this device's playback snapshot to our other devices. */
    fun publishPlayback(payload: String): Boolean =
        socket?.send(JSONObject().put("t", "playback").put("p", payload).toString()) == true

    // ---------------------------------------------------------------- recent Jam hosts

    fun recentHostConfigs(): List<RelayConfig> = runCatching {
        val arr = JSONArray(prefs.getString(KEY_RECENT_HOSTS, "[]"))
        (0 until arr.length()).mapNotNull { arr.optJSONObject(it)?.let(RelayConfig::fromJson) }
    }.getOrDefault(emptyList())

    fun rememberHost(config: RelayConfig) {
        if (config.baseUrl == _config.value?.baseUrl) return
        val list = (listOf(config.copy(ownerKey = null)) + recentHostConfigs().filter { it.baseUrl != config.baseUrl }).take(MAX_RECENT_HOSTS)
        prefs.edit().putString(KEY_RECENT_HOSTS, JSONArray().apply { list.forEach { put(it.toJson()) } }.toString()).apply()
    }

    // ---------------------------------------------------------------- connection

    private fun save(cfg: RelayConfig) {
        prefs.edit().putString(KEY_CONFIG, cfg.toJson().toString()).apply()
        _config.value = cfg
        _lastError.value = null
        connect(cfg)
    }

    private fun connect(cfg: RelayConfig) {
        disconnect()
        _linkState.value = LinkState.CONNECTING
        attempt = 0
        open(cfg, ++generation)
    }

    private fun open(cfg: RelayConfig, gen: Int) {
        val url = "${cfg.wsBase}/account?device=$deviceId&platform=android&name=" + java.net.URLEncoder.encode(deviceName(), "UTF-8")
        val req = Request.Builder().url(url).header("Authorization", "Bearer ${cfg.ownerKey.orEmpty()}").build()
        socket = http.newWebSocket(req, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                if (gen != generation) return
                attempt = 0
                _linkState.value = LinkState.LINKED
                _lastError.value = null
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                if (gen != generation) return
                val m = runCatching { JSONObject(text) }.getOrNull() ?: return
                when (m.optString("t")) {
                    "devices" -> {
                        val list = m.optJSONArray("list") ?: JSONArray()
                        _devices.value = (0 until list.length()).mapNotNull { i ->
                            val d = list.optJSONObject(i) ?: return@mapNotNull null
                            OwnerDevice(
                                id = d.optString("id"),
                                name = d.optString("name", "Device"),
                                platform = d.optString("platform", "android"),
                                online = d.optBoolean("online"),
                                lastSeen = d.optLong("lastSeen")
                            )
                        }.sortedWith(compareByDescending<OwnerDevice> { it.id == deviceId }.thenByDescending { it.online })
                    }
                    "msg" -> _messages.tryEmit(DeviceMessage(m.optString("from"), m.optString("p")))
                    "playback" -> _lastPlayback.value = DeviceMessage(m.optString("from"), m.optString("p"))
                }
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(code, reason)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                if (gen != generation) return
                retry(cfg, gen)
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                if (gen != generation) return
                when (response?.code) {
                    403 -> {
                        // The relay was reinstalled (new key) or this device was never linked.
                        _lastError.value = "Your relay no longer accepts this device. Link it again from your other device."
                        _linkState.value = LinkState.ERROR
                        generation++
                    }
                    404 -> {
                        _lastError.value = "Your relay isn't installed. Install it again."
                        _linkState.value = LinkState.ERROR
                        generation++
                    }
                    else -> retry(cfg, gen)
                }
            }
        })
    }

    private fun retry(cfg: RelayConfig, gen: Int) {
        if (_linkState.value == LinkState.LINKED) _linkState.value = LinkState.CONNECTING
        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            delay(min(60_000L, 2_000L shl min(attempt, 5)))
            attempt++
            if (gen == generation) open(cfg, gen)
        }
    }

    /** A network came back: retry now instead of waiting out the backoff. */
    fun reconnectNow() {
        val cfg = _config.value ?: return
        if (_linkState.value == LinkState.LINKED) return
        connect(cfg)
    }

    private fun disconnect() {
        generation++
        reconnectJob?.cancel()
        socket?.close(1000, "bye")
        socket = null
    }

    private fun loadConfig(): RelayConfig? =
        prefs.getString(KEY_CONFIG, null)?.let { runCatching { RelayConfig.fromJson(JSONObject(it)) }.getOrNull() }

    private fun securePrefs(): SharedPreferences = runCatching {
        EncryptedSharedPreferences.create(
            context,
            "pixelmusic_relay_secure",
            MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }.getOrElse {
        Timber.tag(TAG).w(it, "Encrypted prefs unavailable; using private prefs")
        context.getSharedPreferences("pixelmusic_relay", Context.MODE_PRIVATE)
    }
}
