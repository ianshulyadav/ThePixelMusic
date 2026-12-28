package com.unshoo.pixelmusic.data.spotify

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import timber.log.Timber
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume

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
    @Volatile private var allBundlesScanned = false
    private val cachedHashes = ConcurrentHashMap<String, String>()
    private val missingOperations = ConcurrentHashMap.newKeySet<String>()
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
            cachedHashes.clear()
            missingOperations.clear()
            allBundlesScanned = false
            val found = read(okHttpClient)
            readAt = System.currentTimeMillis()
            script = found
            found
        }
    }

    suspend fun operationHash(okHttpClient: OkHttpClient, operation: String): String? {
        val now = System.currentTimeMillis()
        if (readAt != 0L && now - readAt < CACHE_TTL_MS) {
            cachedHashes[operation]?.let { return it }
            if (allBundlesScanned || operation in missingOperations) return null
            script?.let { queryHash(it, operation) }?.let { hash ->
                cachedHashes[operation] = hash
                return hash
            }
        }
        return lock.withLock {
            val lockedNow = System.currentTimeMillis()
            if (readAt != 0L && lockedNow - readAt < CACHE_TTL_MS) {
                cachedHashes[operation]?.let { return@withLock it }
                if (allBundlesScanned || operation in missingOperations) return@withLock null
            } else {
                cachedHashes.clear()
                missingOperations.clear()
                allBundlesScanned = false
                script = null
                readAt = 0L
            }
            val page = get(okHttpClient, PLAYER_PAGE) ?: return@withLock null
            val bundles = scripts(page)
            for (bundle in bundles.take(MAX_SCRIPTS)) {
                currentCoroutineContext().ensureActive()
                val body = get(okHttpClient, bundle) ?: continue
                indexHashes(body)
                if (script == null && (queryHash(body, CANVAS_OPERATION) != null || secrets(body).isNotEmpty())) {
                    script = body
                    readAt = System.currentTimeMillis()
                }
            }
            allBundlesScanned = bundles.isNotEmpty()
            if (readAt == 0L) readAt = System.currentTimeMillis()
            val found = cachedHashes[operation]
            if (found == null) missingOperations.add(operation)
            found
        }
    }

    private fun indexHashes(body: String) {
        OPERATION_DECLARATION.findAll(body).forEach { match ->
            cachedHashes.putIfAbsent(match.groupValues[1], match.groupValues[2])
        }
    }

    private suspend fun read(okHttpClient: OkHttpClient): String? {
        val page = get(okHttpClient, PLAYER_PAGE) ?: return null
        val bundles = scripts(page)
        if (bundles.isEmpty()) {
            Timber.w("SpotifyWebPlayer: player page named no bundles")
            return null
        }
        var foundScript: String? = null
        for (bundle in bundles.take(MAX_SCRIPTS)) {
            currentCoroutineContext().ensureActive()
            val body = get(okHttpClient, bundle) ?: continue
            indexHashes(body)
            if (foundScript == null && (queryHash(body, CANVAS_OPERATION) != null || secrets(body).isNotEmpty())) {
                foundScript = body
            }
        }
        allBundlesScanned = true
        if (foundScript == null) {
            Timber.w("SpotifyWebPlayer: none of the player's bundles carried a query hash or secret")
        }
        return foundScript
    }

    private suspend fun get(okHttpClient: OkHttpClient, url: String): String? {
        currentCoroutineContext().ensureActive()
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .header("Referer", PLAYER_PAGE)
            .build()
        return try {
            val call = okHttpClient.newCall(request)
            suspendCancellableCoroutine<String?> { cont ->
                cont.invokeOnCancellation { call.cancel() }
                call.enqueue(
                    object : Callback {
                        override fun onFailure(call: Call, e: IOException) {
                            if (cont.isCancelled) return
                            Timber.w("SpotifyWebPlayer: could not read %s: %s", url, e.message)
                            cont.resume(null)
                        }

                        override fun onResponse(call: Call, response: Response) {
                            response.use {
                                val text = if (it.isSuccessful) {
                                    runCatching { it.body.string() }.getOrNull()
                                } else {
                                    null
                                }
                                if (!cont.isCancelled) cont.resume(text)
                            }
                        }
                    },
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.w("SpotifyWebPlayer: could not read %s: %s", url, e.message)
            null
        }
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
