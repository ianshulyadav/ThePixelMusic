package com.unshoo.pixelmusic.data.spotify

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.OkHttpClient
import okhttp3.Request
import timber.log.Timber

/**
 * Reads persisted-query hashes and the one-time-password secret directly from
 * the Spotify web player bundle so requests keep working when Spotify rebuilds it.
 */
object SpotifyWebPlayer {

    private const val PLAYER_PAGE = "https://open.spotify.com/"
    private const val USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"

    private const val CACHE_TTL_MS = 6L * 60 * 60 * 1000
    private const val MAX_SCRIPTS = 4

    @Volatile private var script: String? = null
    @Volatile private var readAt = 0L
    private val lock = Mutex()

    data class Secret(val value: String, val version: Int)

    suspend fun script(okHttpClient: OkHttpClient, forceRefresh: Boolean = false): String? {
        val current = script
        val age = System.currentTimeMillis() - readAt
        if (!forceRefresh && current != null && readAt != 0L && age < CACHE_TTL_MS) {
            return current
        }
        return lock.withLock {
            val again = script
            val againAge = System.currentTimeMillis() - readAt
            if (!forceRefresh && again != null && readAt != 0L && againAge < CACHE_TTL_MS) {
                return@withLock again
            }
            val found = read(okHttpClient)
            readAt = System.currentTimeMillis()
            script = found
            found
        }
    }

    private fun read(okHttpClient: OkHttpClient): String? {
        val page = get(okHttpClient, PLAYER_PAGE) ?: return null
        val bundles = scripts(page)
        if (bundles.isEmpty()) {
            Timber.w("SpotifyWebPlayer: player page named no bundles")
            return null
        }
        for (bundle in bundles.take(MAX_SCRIPTS)) {
            val body = get(okHttpClient, bundle) ?: continue
            if (queryHash(body, CANVAS_OPERATION) != null || secrets(body).isNotEmpty()) {
                return body
            }
        }
        Timber.w("SpotifyWebPlayer: none of the player's bundles carried a query hash or secret")
        return null
    }

    private fun get(okHttpClient: OkHttpClient, url: String): String? = try {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .header("Referer", PLAYER_PAGE)
            .build()
        okHttpClient.newCall(request).execute().use { response ->
            if (response.isSuccessful) response.body.string() else null
        }
    } catch (e: Exception) {
        Timber.w("SpotifyWebPlayer: could not read %s: %s", url, e.message)
        null
    }

    fun scripts(html: String): List<String> =
        WEB_PLAYER_SCRIPT.findAll(html).map { it.value }.distinct().toList()

    private val WEB_PLAYER_SCRIPT =
        Regex("""https://open\.spotifycdn\.com/cdn/build/web-player/[A-Za-z0-9._~-]+\.(?:js|mjs)""")

    fun queryHash(script: String, operation: String): String? =
        OPERATION_DECLARATION.findAll(script)
            .firstOrNull { it.groupValues[1] == operation }
            ?.groupValues
            ?.get(2)

    private val OPERATION_DECLARATION =
        Regex("""["'](\w+)["']\s*,\s*["']query["']\s*,\s*["']([0-9a-f]{64})["']""")

    fun secrets(script: String): List<Secret> {
        val found = SECRET_ENTRY.findAll(script).mapNotNull { match ->
            val raw = match.groupValues[1].ifEmpty { match.groupValues[2] }
            val version = match.groupValues[3].toIntOrNull() ?: return@mapNotNull null
            if (raw.isEmpty()) return@mapNotNull null
            Secret(unescape(raw), version)
        }.toList()
        return found.sortedByDescending { it.version }
    }

    private val SECRET_ENTRY =
        Regex("""secret:\s*(?:'((?:[^'\\]|\\.)*)'|"((?:[^"\\]|\\.)*)")\s*,\s*version:\s*(\d+)""")

    private fun unescape(raw: String): String {
        val out = StringBuilder(raw.length)
        var i = 0
        while (i < raw.length) {
            val c = raw[i]
            if (c == '\\' && i + 1 < raw.length) {
                val next = raw[i + 1]
                out.append(
                    when (next) {
                        'n' -> '\n'
                        'r' -> '\r'
                        't' -> '\t'
                        else -> next
                    },
                )
                i += 2
            } else {
                out.append(c)
                i++
            }
        }
        return out.toString()
    }

    const val CANVAS_OPERATION = "canvas"
    const val SEARCH_OPERATION = "assistedCurationSearch"
    const val PROFILE_ATTRIBUTES_OPERATION = "profileAttributes"
}
