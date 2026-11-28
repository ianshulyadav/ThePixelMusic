package com.unshoo.pixelmusic.data.sync.relay

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import timber.log.Timber
import java.security.SecureRandom
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Installs (or updates) the PixelMusic relay on the user's own Cloudflare account, using an API
 * token the user created from the "Edit Cloudflare Workers" template. Everything after pasting
 * the token is automatic: account lookup, workers.dev address, upload, secret, health check.
 */
@Singleton
class CloudflareInstaller @Inject constructor(
    @ApplicationContext private val context: Context
) {
    companion object {
        private const val TAG = "PixelMusic-CfInstall"
        private const val API = "https://api.cloudflare.com/client/v4"
        const val SCRIPT_NAME = "pixelmusic-relay"
        const val RELAY_ASSET = "relay/index.js"
        private const val COMPATIBILITY_DATE = "2025-09-01"
    }

    enum class Step { CHECKING_TOKEN, FINDING_ACCOUNT, PREPARING_ADDRESS, UPLOADING, SECURING, WAITING_ONLINE, DONE }

    private val http = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    class InstallException(message: String) : Exception(message)

    /**
     * Installs the relay and returns its config (address + a fresh owner key). Re-installing
     * replaces the owner key, so the owner's other devices must be linked again afterwards.
     */
    suspend fun install(token: String, onStep: (Step) -> Unit): Result<RelayConfig> = withContext(Dispatchers.IO) {
        runCatching {
            val t = token.trim()
            if (t.length < 30 || t.any { it.isWhitespace() }) throw InstallException("That doesn't look like a Cloudflare API token. Copy it again.")

            onStep(Step.CHECKING_TOKEN)
            val verify = api("GET", "/user/tokens/verify", t)
            if (verify.optJSONObject("result")?.optString("status") != "active") {
                throw InstallException("Cloudflare says this token isn't active. Create it again.")
            }

            onStep(Step.FINDING_ACCOUNT)
            val accounts = api("GET", "/accounts?per_page=5", t).optJSONArray("result") ?: JSONArray()
            if (accounts.length() == 0) {
                throw InstallException("This token can't see your account. Use the \"Edit Cloudflare Workers\" template and pick your account.")
            }
            val accountId = accounts.getJSONObject(0).getString("id")

            onStep(Step.PREPARING_ADDRESS)
            val subdomain = ensureSubdomain(t, accountId)

            onStep(Step.UPLOADING)
            upload(t, accountId)
            // Serve it on <script>.<subdomain>.workers.dev.
            api(
                "POST", "/accounts/$accountId/workers/scripts/$SCRIPT_NAME/subdomain", t,
                JSONObject().put("enabled", true).put("previews_enabled", false)
            )

            onStep(Step.SECURING)
            val ownerKey = randomKey()
            api(
                "PUT", "/accounts/$accountId/workers/scripts/$SCRIPT_NAME/secrets", t,
                JSONObject().put("name", "OWNER_KEY").put("text", ownerKey).put("type", "secret_text")
            )

            onStep(Step.WAITING_ONLINE)
            val baseUrl = "https://$SCRIPT_NAME.$subdomain.workers.dev"
            waitForHealth(baseUrl)

            onStep(Step.DONE)
            RelayConfig(baseUrl, ownerKey)
        }.onFailure { Timber.tag(TAG).w(it, "Relay install failed") }
            .recoverCatching { e ->
                throw if (e is InstallException) e else InstallException(e.message ?: "Install failed")
            }
    }

    private fun ensureSubdomain(token: String, accountId: String): String {
        val existing = runCatching {
            api("GET", "/accounts/$accountId/workers/subdomain", token).optJSONObject("result")?.optString("subdomain")
        }.getOrNull()
        if (!existing.isNullOrBlank()) return existing
        // First Workers use on this account: claim a random free name.
        repeat(5) {
            // Short on purpose: it's part of the join code friends type (e.g. PMK3X9Q2-DZ5964).
            val name = "pm" + randomKey().lowercase().filter { it in 'a'..'z' || it in '0'..'9' }.take(6)
            val ok = runCatching {
                api("PUT", "/accounts/$accountId/workers/subdomain", token, JSONObject().put("subdomain", name))
            }.isSuccess
            if (ok) return name
        }
        throw InstallException("Couldn't set up your free workers.dev address. Try again in a minute.")
    }

    private fun upload(token: String, accountId: String) {
        val script = context.assets.open(RELAY_ASSET).bufferedReader().use { it.readText() }
        val bindings = JSONArray()
            .put(JSONObject().put("type", "durable_object_namespace").put("name", "ROOMS").put("class_name", "JamRoom"))
            .put(JSONObject().put("type", "durable_object_namespace").put("name", "ACCOUNT").put("class_name", "Account"))
        // OWNER_KEY is set as a secret right after the upload (every install sets a fresh one).

        fun body(withMigration: Boolean): RequestBody {
            val metadata = JSONObject()
                .put("main_module", "index.js")
                .put("compatibility_date", COMPATIBILITY_DATE)
                .put("bindings", bindings)
            if (withMigration) {
                metadata.put("migrations", JSONObject().put("new_tag", "v1").put("new_sqlite_classes", JSONArray().put("JamRoom").put("Account")))
            }
            return MultipartBody.Builder().setType(MultipartBody.FORM)
                .addFormDataPart("metadata", null, metadata.toString().toRequestBody("application/json".toMediaType()))
                .addFormDataPart("index.js", "index.js", script.toRequestBody("application/javascript+module".toMediaType()))
                .build()
        }

        // First install creates the Durable Object classes (migration v1); an update must not
        // repeat it. Try with the migration, then without if Cloudflare says it already ran.
        val first = rawRequest("PUT", "/accounts/$accountId/workers/scripts/$SCRIPT_NAME", token, body(true))
        if (first.optBoolean("success")) return
        val second = rawRequest("PUT", "/accounts/$accountId/workers/scripts/$SCRIPT_NAME", token, body(false))
        if (second.optBoolean("success")) return
        throw InstallException("Cloudflare refused the upload: ${errorsOf(first)} / ${errorsOf(second)}")
    }

    private suspend fun waitForHealth(baseUrl: String) {
        // A brand-new workers.dev address can take a minute or two to come online.
        repeat(40) {
            val healthy = runCatching {
                http.newCall(Request.Builder().url("$baseUrl/health").build()).execute().use { r ->
                    r.isSuccessful && JSONObject(r.body.string()).optString("app") == "pixelmusic-relay"
                }
            }.getOrDefault(false)
            if (healthy) return
            delay(6_000)
        }
        throw InstallException("Installed, but your relay isn't answering yet. Wait a few minutes and tap Install again.")
    }

    private fun api(method: String, path: String, token: String, json: JSONObject? = null): JSONObject {
        val body = json?.toString()?.toRequestBody("application/json".toMediaType())
        val res = rawRequest(method, path, token, body)
        if (!res.optBoolean("success")) {
            val err = errorsOf(res)
            throw InstallException(
                when {
                    err.contains("Authentication error", true) || err.contains("10000") ->
                        "The token doesn't have the needed permissions. Create it from the \"Edit Cloudflare Workers\" template."
                    else -> "Cloudflare error: $err"
                }
            )
        }
        return res
    }

    private fun rawRequest(method: String, path: String, token: String, body: RequestBody?): JSONObject {
        val req = Request.Builder()
            .url(API + path)
            .header("Authorization", "Bearer $token")
            .method(method, body ?: if (method == "GET") null else ByteArray(0).toRequestBody(null))
            .build()
        return http.newCall(req).execute().use { r ->
            runCatching { JSONObject(r.body.string()) }.getOrElse { JSONObject().put("success", false).put("http", r.code) }
        }
    }

    private fun errorsOf(res: JSONObject): String {
        val errs = res.optJSONArray("errors") ?: return "HTTP ${res.optInt("http")}"
        return (0 until errs.length()).joinToString("; ") { i ->
            val e = errs.optJSONObject(i)
            "${e?.optInt("code")}: ${e?.optString("message")}"
        }
    }

    private fun randomKey(): String {
        val b = ByteArray(32).also { SecureRandom().nextBytes(it) }
        return android.util.Base64.encodeToString(b, android.util.Base64.URL_SAFE or android.util.Base64.NO_WRAP or android.util.Base64.NO_PADDING)
    }
}
