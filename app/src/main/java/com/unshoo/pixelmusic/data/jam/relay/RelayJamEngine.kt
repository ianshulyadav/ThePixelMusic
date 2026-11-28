package com.unshoo.pixelmusic.data.jam.relay

import android.content.Context
import com.unshoo.pixelmusic.data.sync.relay.RelayConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import timber.log.Timber
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.min

/**
 * Jam transport over the host's own PixelMusic relay (a Cloudflare Worker on their account).
 *
 * Same contract the Ably engine had, so JamManager keeps its room semantics:
 *  - host  -> relay: `{t:"state", n, p}`; the relay stores the latest per name and fans it out.
 *  - guest -> relay: `{t:"ctl", n, p}`; the relay forwards it to the host with the guest's uid,
 *    which it derives from a secret only this install knows (so nobody can speak as someone else).
 * The relay also enforces that only the owner (relay key) can host, and keeps kicked guests out.
 */
@Singleton
class RelayJamEngine @Inject constructor(
    @ApplicationContext private val context: Context
) {
    companion object {
        private const val TAG = "PixelMusic-JamRelay"
        /** Queue windows are trimmed below this (the relay accepts up to 96 KiB). */
        const val MAX_MESSAGE_BYTES = 60_000
        private val TERMINAL_CODES = setOf(4000, 4001, 4400, 4403, 4404, 4429)
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val prefs = context.getSharedPreferences("pixelmusic_jam_prefs", Context.MODE_PRIVATE)
    private val http = OkHttpClient.Builder()
        .pingInterval(20, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .build()

    private val _isConnected = MutableStateFlow(false)
    val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

    private val _isAttached = MutableStateFlow(false)
    val isAttached: StateFlow<Boolean> = _isAttached.asStateFlow()

    private val _hostOnline = MutableStateFlow(true)
    /** Guest: whether the host is connected to the relay right now. */
    val hostOnline: StateFlow<Boolean> = _hostOnline.asStateFlow()

    var onHostMessage: ((name: String, payload: JSONObject) -> Unit)? = null
    var onGuestMessage: ((name: String, payload: JSONObject) -> Unit)? = null
    var onAttached: (() -> Unit)? = null
    var onConnectionError: ((message: String) -> Unit)? = null

    @Volatile private var socket: WebSocket? = null
    @Volatile private var config: RelayConfig? = null
    @Volatile private var roomCode: String? = null
    @Volatile private var isHost = false
    @Volatile private var displayName = "Guest"
    @Volatile private var generation = 0
    @Volatile private var attempt = 0
    @Volatile private var serverOffset = 0L
    @Volatile private var bestRtt = Long.MAX_VALUE
    private var reconnectJob: Job? = null

    /** Stable per-install secret; the relay turns it into our guest uid. */
    private val clientSecret: String by lazy {
        prefs.getString("relay_cid", null)?.takeIf { it.length >= 32 } ?: run {
            val bytes = ByteArray(24).also { SecureRandom().nextBytes(it) }
            val id = bytes.joinToString("") { "%02x".format(it) }
            prefs.edit().putString("relay_cid", id).apply()
            id
        }
    }

    /** Our participant id: "host" when hosting (the relay's name for the host), else our guest uid. */
    fun participantId(asHost: Boolean): String =
        if (asHost) "host" else "g-" + sha256Hex("pm-guest:$clientSecret").take(24)

    fun serverTimeOffset(): Long = serverOffset

    /** Connects to /jam/{code}. Returns when the socket is open (or failed). */
    fun connect(config: RelayConfig, code: String, asHost: Boolean, name: String) {
        disconnect()
        this.config = config
        this.roomCode = code
        this.isHost = asHost
        this.displayName = name
        attempt = 0
        bestRtt = Long.MAX_VALUE
        _hostOnline.value = true
        open(++generation)
    }

    private fun open(gen: Int) {
        val cfg = config ?: return
        val code = roomCode ?: return
        val url = if (isHost) {
            "${cfg.wsBase}/jam/$code?role=host"
        } else {
            "${cfg.wsBase}/jam/$code?cid=$clientSecret&name=" + java.net.URLEncoder.encode(displayName, "UTF-8")
        }
        val request = Request.Builder().url(url).apply {
            if (isHost) header("Authorization", "Bearer ${cfg.ownerKey.orEmpty()}")
        }.build()
        socket = http.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                if (gen != generation) return
                _isConnected.value = true
                attempt = 0
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                if (gen != generation) return
                handle(webSocket, text)
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(code, reason)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                if (gen != generation) return
                lost(gen, code, reason)
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                if (gen != generation) return
                val status = response?.code
                Timber.tag(TAG).w("Relay socket failed (%s): %s", status, t.message)
                when (status) {
                    403 -> terminal("This device isn't allowed to host on this relay. Link it again in Jam Setup.")
                    404 -> terminal("The relay isn't installed correctly. Reinstall it in Jam Setup.")
                    else -> lost(gen, -1, t.message.orEmpty())
                }
            }
        })
    }

    private fun handle(ws: WebSocket, text: String) {
        val m = runCatching { JSONObject(text) }.getOrNull() ?: return
        when (m.optString("t")) {
            "hello" -> {
                _hostOnline.value = m.optBoolean("hostOnline", true)
                // Measure the clock: a few round trips, keep the fastest sample.
                scope.launch {
                    repeat(4) {
                        ws.send(JSONObject().put("t", "time").put("c", System.currentTimeMillis()).toString())
                        delay(250)
                    }
                }
                val wasAttached = _isAttached.value
                _isAttached.value = true
                if (!wasAttached) runCatching { onAttached?.invoke() }
                    .onFailure { Timber.tag(TAG).w(it, "onAttached failed") }
            }
            "time" -> {
                val now = System.currentTimeMillis()
                val sent = m.optLong("c")
                val server = m.optLong("s")
                val rtt = now - sent
                if (rtt in 0..10_000 && rtt <= bestRtt) {
                    bestRtt = rtt
                    serverOffset = server - (sent + rtt / 2)
                }
            }
            "state" -> {
                val payload = runCatching { JSONObject(m.optString("p", "{}")) }.getOrNull() ?: JSONObject()
                runCatching { onHostMessage?.invoke(m.optString("n"), payload) }
                    .onFailure { Timber.tag(TAG).w(it, "Host message handler failed") }
            }
            "ctl" -> {
                val uid = m.optString("uid").takeIf { it.isNotBlank() } ?: return
                val payload = runCatching { JSONObject(m.optString("p", "{}")) }.getOrNull() ?: JSONObject()
                // The relay vouches for uid; never trust ids inside the payload.
                payload.put("userId", uid)
                if (payload.has("senderId")) payload.put("senderId", uid)
                runCatching { onGuestMessage?.invoke(m.optString("n"), payload) }
                    .onFailure { Timber.tag(TAG).w(it, "Guest message handler failed") }
            }
            "host" -> _hostOnline.value = m.optBoolean("online", true)
        }
    }

    private fun lost(gen: Int, code: Int, reason: String) {
        _isConnected.value = false
        _isAttached.value = false
        if (code in TERMINAL_CODES) {
            terminal(
                when (code) {
                    4404 -> "This Jam doesn't exist anymore, or the code is wrong."
                    4403 -> "You were removed from the Jam by the host."
                    4429 -> "This Jam is full."
                    4001 -> "This Jam was opened on another of your devices."
                    else -> if (isHost) "The Jam ended." else "The host ended the Jam."
                }
            )
            return
        }
        // Back off 1 s, 2 s, 4 s … 30 s and try again.
        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            val wait = min(30_000L, 1_000L shl min(attempt, 5))
            attempt++
            delay(wait)
            if (gen == generation) open(gen)
        }
    }

    private fun terminal(message: String) {
        generation++
        _isConnected.value = false
        _isAttached.value = false
        socket = null
        onConnectionError?.invoke(message)
    }

    fun publishState(name: String, payload: JSONObject): Boolean {
        if (!isHost) return false
        val ws = socket ?: return false
        return ws.send(JSONObject().put("t", "state").put("n", name).put("p", payload.toString()).toString())
    }

    fun encodedSize(payload: JSONObject): Int = payload.toString().length

    fun publishControl(name: String, payload: JSONObject): Result<Unit> {
        val ws = socket ?: return Result.failure(IllegalStateException("Not connected"))
        val ok = ws.send(JSONObject().put("t", "ctl").put("n", name).put("p", payload.toString()).toString())
        return if (ok) Result.success(Unit) else Result.failure(IllegalStateException("Not connected"))
    }

    /** Skip the reconnect backoff (a network just came back). */
    fun reconnectNow() {
        if (_isAttached.value || config == null || roomCode == null) return
        reconnectJob?.cancel()
        attempt = 0
        val gen = ++generation
        socket?.cancel()
        open(gen)
    }

    fun disconnect() {
        generation++
        reconnectJob?.cancel()
        socket?.close(1000, "bye")
        socket = null
        _isConnected.value = false
        _isAttached.value = false
    }

    private fun sha256Hex(text: String): String =
        MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
}
