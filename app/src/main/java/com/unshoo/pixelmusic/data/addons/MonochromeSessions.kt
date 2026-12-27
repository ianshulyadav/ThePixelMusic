// Adapted from Mochy Music 10.2.2 (87696b2), GPL-3.0. See THIRD_PARTY_NOTICES.md.
package com.unshoo.pixelmusic.data.addons

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import okhttp3.HttpUrl
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

internal object MonochromeSessions {
    private lateinit var app: Context
    fun initialize(context: Context) {
        app = context.applicationContext
    }

    private val storage by lazy {
        runCatching {
            EncryptedSharedPreferences.create(
                app, "monochrome_session",
                MasterKey.Builder(app).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
            )
        }.getOrNull()
    }

    val waiting: Boolean get() = shared.waiting

    val shared by lazy {
        val client = OkHttpClient.Builder().followRedirects(false).callTimeout(10, TimeUnit.SECONDS).build()
        MonochromeSessionManager(
            check = { WebCheckRunner.run(app) },
            client = client,
            load = { storage?.getString("session", null) },
            save = { storage?.edit()?.putString("session", it)?.apply() },
            onSessionReady = { com.unshoo.pixelmusic.data.lossless.LosslessStreamResolver.onMonochromeSessionReady() },
        )
    }
}

internal class MonochromeCheckPending : IOException("Monochrome quick check pending or unavailable")

// OkHttp copies request tags into every range. Remember a challenge for this transfer only.
internal class DownloadSessionHint {
    @Volatile var required = false
}

sealed interface MonochromeSessionUiState {
    data object Inactive : MonochromeSessionUiState
    data object Verifying : MonochromeSessionUiState
    data class Active(val expiresAtSec: Long) : MonochromeSessionUiState
    data object Required : MonochromeSessionUiState
    data object Failed : MonochromeSessionUiState
}

internal class MonochromeSessionManager(
    private val check: () -> String?,
    private val client: OkHttpClient,
    private val load: () -> String? = { null },
    private val save: (String?) -> Unit = {},
    private val onSessionReady: () -> Unit = {},
) {
    private class Session(val value: String, val expires: Long)
    private var restored = false
    private var session: Session? = null
    private val _state = MutableStateFlow<MonochromeSessionUiState>(MonochromeSessionUiState.Inactive)
    val state: StateFlow<MonochromeSessionUiState> = _state.asStateFlow()

    private fun restore(): Session? = runCatching {
        load()?.let { JSONObject(it) }?.let { Session(it.getString("session"), it.getLong("expires")) }
    }.getOrNull()

    fun refreshState() {
        synchronized(this) {
            if (!restored) {
                session = restore()
                restored = true
            }
            val nowSec = System.currentTimeMillis() / 1000
            val held = session
            _state.value = when {
                checking != null -> MonochromeSessionUiState.Verifying
                held != null && held.expires > nowSec -> MonochromeSessionUiState.Active(held.expires)
                else -> {
                    session = null
                    MonochromeSessionUiState.Inactive
                }
            }
        }
    }

    /** Triggers an interactive verification run immediately (ignoring backoff) for the Verify button. */
    fun verifyInteractive() {
        synchronized(this) {
            if (!restored) {
                session = restore()
                restored = true
            }
            if (checking == null) startCheck()
        }
    }

    val waiting: Boolean get() = synchronized(this) { checking != null && session == null }
    private var checking: CompletableFuture<Session?>? = null
    private var failures = 0
    private var retryAt = 0L

    // Keep session values out of media IDs, player caches and persisted download URLs.
    fun interceptor(testing: Boolean = false, forDownload: Boolean = false) = Interceptor { chain ->
        val request = chain.request()
        val url = request.url
        val conductor = url.host == "conductor.monochrome.st"
        val search = conductor && url.encodedPath == "/catalog/search/tracks"
        val play = conductor && url.encodedPath.startsWith("/v2/play/")
        val legacy = !conductor && url.encodedPath.startsWith("/track/")
        if (!gated(url) || !(search || play || legacy)) return@Interceptor chain.proceed(request)
        // Some download endpoints still serve public ranges. Only request a session on rejection.
        val hint = request.tag(DownloadSessionHint::class.java)
        if (search || (forDownload && hint?.required != true)) {
            val public = chain.proceed(request)
            if (public.code != 401 && (search || public.code != 403)) return@Interceptor public
            public.close()
            if (!search) hint?.required = true
        }
        fun open(held: Session): Response {
            val signed = url.newBuilder().removeAllQueryParameters("s").apply {
                if (held.value.isNotEmpty()) addQueryParameter("s", held.value)
            }.build()
            return chain.proceed(request.newBuilder().url(signed)
                .header("User-Agent", MonochromeInstancePool.USER_AGENT).build())
        }
        val held = acquire(testing)
        val response = open(held)
        if (response.code != 401) return@Interceptor response
        response.close()
        synchronized(this) {
            if (session === held) {
                session = null
                runCatching { save(null) }
            }
        }
        open(acquire(testing))
    }

    private fun acquire(testing: Boolean): Session {
        val future = synchronized(this) {
            if (!restored) {
                session = restore()
                restored = true
            }
            val now = System.currentTimeMillis()
            if ((session?.expires ?: 0L) <= now / 1000) session = null
            val held = session
            if (held != null && held.expires > now / 1000 + 1800) return held
            val pending = checking ?: if (testing || now >= retryAt) startCheck() else null
            if (held != null) return held
            pending
        }
        return runCatching { future?.get(if (testing) 60L else 8L, TimeUnit.SECONDS) }.getOrNull()
            ?: throw MonochromeCheckPending()
    }

    private fun startCheck(): CompletableFuture<Session?> {
        val pending = CompletableFuture<Session?>()
        checking = pending
        _state.value = MonochromeSessionUiState.Verifying
        thread(name = "MonochromeCheck", isDaemon = true) {
            val fresh = runCatching { exchange() }.getOrNull()
            synchronized(this) {
                checking = null
                if (fresh != null) {
                    session = fresh
                    failures = 0
                    retryAt = 0L
                    _state.value = MonochromeSessionUiState.Active(fresh.expires)
                    runCatching {
                        save(JSONObject().put("session", fresh.value).put("expires", fresh.expires).toString())
                    }
                } else {
                    val delay = when (failures++) {
                        0 -> 60_000L
                        1 -> 300_000L
                        else -> 900_000L
                    }
                    retryAt = System.currentTimeMillis() + delay
                    _state.value = if (failures <= 1) MonochromeSessionUiState.Required else MonochromeSessionUiState.Failed
                }
            }
            if (fresh != null) {
                runCatching { onSessionReady() }
            }
            pending.complete(fresh)
        }
        return pending
    }

    private fun exchange(): Session? {
        val token = check()?.takeIf { it.isNotBlank() } ?: return null
        val body = JSONObject().put("token", token).toString().toRequestBody("application/json".toMediaType())
        val request = Request.Builder().url("${MonochromeInstancePool.CONDUCTOR}/session")
            .header("Accept", "application/json")
            .header("User-Agent", MonochromeInstancePool.USER_AGENT)
            .post(body).build()
        client.newCall(request).execute().use { response ->
            if (response.code == 429) MonochromeInstancePool.noteBusy(response)
            if (!response.isSuccessful) return null
            val root = JSONObject(response.body.string())
            val value = if (root.isNull("session")) "" else root.optString("session")
            val now = System.currentTimeMillis() / 1000
            val expires = root.optLong("expires").takeIf { value.isNotEmpty() && it > now } ?: (now + 2400)
            return Session(value, expires)
        }
    }

    companion object {
        private val hosts = setOf("conductor.monochrome.st", "apiv2.monochrome.st", "apiv2n2.monochrome.st", "search-api.monochrome.st",
            "tracks.monochrome.st", "senl.monochrome.st")

        fun gated(url: HttpUrl) = url.isHttps && url.port == 443 && url.host in hosts
    }
}
