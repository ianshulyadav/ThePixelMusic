// Adapted from Mochy Music 10.2.2 (87696b2), GPL-3.0. See THIRD_PARTY_NOTICES.md.
package com.unshoo.pixelmusic.data.lossless.applemusic

import android.webkit.CookieManager
import android.webkit.WebStorage
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

internal object AppleSignIn {
    const val ORIGIN = "https://music.apple.com"
    const val START = "$ORIGIN/library/playlists"

    fun isPlayer(url: String?): Boolean = url?.toHttpUrlOrNull()?.run {
        isHttps && port == 443 && host == "music.apple.com"
    } == true

    fun isMusicApi(url: String): Boolean = url.toHttpUrlOrNull()?.run {
        isHttps && port == 443 && host == "amp-api.music.apple.com"
    } == true

    fun canNavigate(url: String): Boolean = url == "about:blank" || url.toHttpUrlOrNull()?.run {
        isHttps && port == 443 && (host == "apple.com" || host.endsWith(".apple.com"))
    } == true

    fun userToken(value: String?): String? = value?.trim()?.trim('"')?.takeIf {
        it.length in 20..8192 && it.all { c -> c in '!'..'~' }
    }

    fun clearWebSession() {
        val cookies = CookieManager.getInstance()
        for (origin in listOf(ORIGIN, "https://idmsa.apple.com", "https://authorize.music.apple.com")) {
            WebStorage.getInstance().deleteOrigin(origin)
            cookies.getCookie(origin)?.split(';')?.forEach { pair ->
                val name = pair.substringBefore('=').trim()
                if (name.isNotEmpty()) {
                    val expired = "$name=; Max-Age=0; Path=/; Secure"
                    cookies.setCookie(origin, expired)
                    if (name.equals("media-user-token", ignoreCase = true)) {
                        cookies.setCookie(origin, "$expired; Domain=.apple.com")
                    }
                }
            }
        }
        cookies.flush()
    }

    // A saved developer token must never override the current player's token during sign-in.
    suspend fun verify(
        media: String,
        playerToken: String?,
        current: suspend () -> String? = { AppleMusicProvider.currentDevToken() },
        refresh: suspend () -> String? = { AppleMusicProvider.refreshToken() },
        check: suspend (String, String) -> AppleMusicAudioProvider.StorefrontCheck =
            AppleMusicAudioProvider::checkStorefront,
    ): String? {
        val first = playerToken ?: current()
        if (first != null) {
            val result = check(media, first)
            if (result.id != null) return first
            if (!result.rejected) return null
        }
        val second = refresh()?.takeUnless { it == first } ?: return null
        return second.takeIf { check(media, second).id != null }
    }
}
