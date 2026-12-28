/*
 * ArchiveTune (2026)
 * © Chartreux Westia — github.com/ianshulyadav
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */



package unshoo.ianshulyadav.pixelmusic.innertube

import unshoo.ianshulyadav.pixelmusic.innertube.models.YouTubeClient
import unshoo.ianshulyadav.pixelmusic.innertube.utils.parseCookieString
import unshoo.ianshulyadav.pixelmusic.innertube.utils.sha1
import java.util.Locale

data class PlaybackAuthState(
    val cookie: String? = null,
    val visitorData: String? = null,
    val dataSyncId: String? = null,
    val poToken: String? = null,
    val poTokenGvs: String? = null,
    val poTokenPlayer: String? = null,
    val webClientPoTokenEnabled: Boolean = true,
    val pageId: String? = null,
) {
    val hasLoginCookie: Boolean
        get() {
            val currentCookie = cookie ?: return false
            val map = parseCookieString(currentCookie)
            return !map["SAPISID"].isNullOrBlank() || !map["__Secure-3PAPISID"].isNullOrBlank() ||
                !map["__Secure-1PAPISID"].isNullOrBlank()
        }

    fun sameAccountAs(other: PlaybackAuthState): Boolean =
        cookie == other.cookie && dataSyncId == other.dataSyncId && pageId == other.pageId

    val hasPlaybackLoginContext: Boolean
        get() = hasLoginCookie && !dataSyncId.isNullOrBlank()

    val sessionId: String?
        get() = if (hasPlaybackLoginContext) dataSyncId else visitorData

    val fingerprint: String
        get() = sha1(
            listOf(
                cookie.orEmpty(),
                visitorData.orEmpty(),
                dataSyncId.orEmpty(),
                pageId.orEmpty(),
                poToken.orEmpty(),
                poTokenGvs.orEmpty(),
                poTokenPlayer.orEmpty(),
                webClientPoTokenEnabled.toString(),
            ).joinToString(separator = "\u0000")
        )

    fun normalized(): PlaybackAuthState =
        copy(
            cookie = cookie.normalizeAuthValue(),
            visitorData = visitorData.normalizeAuthValue(),
            dataSyncId = dataSyncId.normalizeDataSyncId(),
            pageId = pageId.normalizeAuthValue() ?: dataSyncId?.takeIf {
                it.substringAfter("||", "").isNotBlank()
            }?.substringBefore("||").normalizeAuthValue(),
            poToken = poToken.normalizeAuthValue(),
            poTokenGvs = poTokenGvs.normalizeAuthValue(),
            poTokenPlayer = poTokenPlayer.normalizeAuthValue(),
        )

    fun resolvePlayerPoToken(
        client: YouTubeClient,
        explicitPoToken: String? = null,
    ): String? {
        val explicit = explicitPoToken.normalizeAuthValue()
        if (explicit != null) return explicit
        if (!webClientPoTokenEnabled) return null
        if (!needsServiceIntegrity(client)) return null
        val token = poTokenPlayer ?: poToken
        return token?.takeIf { it.isNotBlank() }
    }

    fun resolveGvsPoToken(client: YouTubeClient? = null): String? {
        if (client != null && !needsServiceIntegrity(client)) return null
        if (!webClientPoTokenEnabled) return null
        val token = poTokenGvs ?: poToken
        return token?.takeIf { it.isNotBlank() }
    }

    companion object {
        val EMPTY = PlaybackAuthState()

        internal fun needsServiceIntegrity(client: YouTubeClient): Boolean {
            val name = client.clientName.uppercase(Locale.US)
            return name == "WEB" ||
                name == "WEB_REMIX" ||
                name == "WEB_CREATOR" ||
                name == "MWEB" ||
                name == "WEB_EMBEDDED_PLAYER" ||
                name == "TVHTML5" ||
                name == "TVHTML5_SIMPLY_EMBEDDED_PLAYER" ||
                name == "TVHTML5_SIMPLY"
        }
    }
}

private fun String?.normalizeAuthValue(): String? {
    val trimmed = this?.trim()
    return trimmed?.takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
}

private fun String?.normalizeDataSyncId(): String? {
    val normalized = this.normalizeAuthValue() ?: return null
    if (!normalized.contains("||")) return normalized
    val delegated = normalized.substringBefore("||").trim()
    return delegated.takeIf { it.isNotEmpty() } ?: normalized.substringAfter("||").trim().takeIf { it.isNotEmpty() }
}
