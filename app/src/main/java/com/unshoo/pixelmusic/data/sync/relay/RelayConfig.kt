package com.unshoo.pixelmusic.data.sync.relay

import android.util.Base64
import org.json.JSONObject

/**
 * Where a PixelMusic relay lives, and (for the owner's own devices) the key that proves it.
 *
 * Every user runs their own relay on their own free Cloudflare account. Guests joining someone's
 * Jam only get [baseUrl] (from the invite link); [ownerKey] never leaves the owner's devices except
 * through a link code the owner shows on their own screen.
 */
data class RelayConfig(
    val baseUrl: String,
    val ownerKey: String? = null
) {
    val wsBase: String get() = baseUrl.replaceFirst("https://", "wss://").trimEnd('/')
    val isOwner: Boolean get() = !ownerKey.isNullOrBlank()

    /** Public part only, for Jam invites (`#r=...`). */
    fun toInviteToken(): String = encode(JSONObject().put("u", baseUrl))

    /** Relay + owner key, for linking the owner's own other device (laptop, second phone). */
    fun toLinkCode(): String = "pmlink:" + encode(JSONObject().put("u", baseUrl).put("k", ownerKey.orEmpty()))

    fun toJson(): JSONObject = JSONObject().put("u", baseUrl).put("k", ownerKey.orEmpty())

    companion object {
        private val URL_RE = Regex("""^https://[a-z0-9][a-z0-9.\-]*\.[a-z]{2,}(:\d+)?$""")

        fun fromJson(j: JSONObject): RelayConfig? {
            val url = j.optString("u").trim().trimEnd('/')
            if (!URL_RE.matches(url)) return null
            return RelayConfig(url, j.optString("k").takeIf { it.isNotBlank() })
        }

        fun fromInviteToken(token: String): RelayConfig? =
            decode(token)?.let(::fromJson)?.copy(ownerKey = null)

        fun fromLinkCode(text: String): RelayConfig? {
            val t = text.trim().substringAfter("pmlink:", "")
            if (t.isBlank()) return null
            return decode(t)?.let(::fromJson)?.takeIf { it.isOwner }
        }

        private fun encode(j: JSONObject): String = Base64.encodeToString(
            j.toString().toByteArray(Charsets.UTF_8),
            Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
        )

        private fun decode(token: String): JSONObject? = runCatching {
            JSONObject(String(Base64.decode(token.trim(), Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING), Charsets.UTF_8))
        }.getOrNull()
    }
}
