package com.unshoo.pixelmusic.data.spotify

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.SystemClock
import android.widget.Toast
import com.unshoo.pixelmusic.data.model.Playlist
import com.unshoo.pixelmusic.data.network.AppProxyManager
import com.unshoo.pixelmusic.data.playlist.SpotifyCandidate
import com.unshoo.pixelmusic.data.playlist.SpotifyParsedPlaylist
import com.unshoo.pixelmusic.data.playlist.SpotifyParsedTrack
import com.unshoo.pixelmusic.data.playlist.SpotifyPlaylistParser
import com.unshoo.pixelmusic.data.playlist.SpotifyTrackMatcher
import com.unshoo.pixelmusic.data.preferences.PlaylistPreferencesRepository
import com.unshoo.pixelmusic.data.preferences.ProxyType
import com.unshoo.pixelmusic.data.remote.youtube.toNativeSong
import com.unshoo.pixelmusic.data.repository.MusicRepository
import com.unshoo.pixelmusic.utils.YouTubeIdUtils
import dagger.hilt.android.qualifiers.ApplicationContext
import io.ktor.client.plugins.ClientRequestException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import timber.log.Timber
import unshoo.ianshulyadav.pixelmusic.innertube.YouTube
import unshoo.ianshulyadav.pixelmusic.innertube.models.SongItem
import java.io.File
import java.net.InetSocketAddress
import java.net.Proxy
import java.security.MessageDigest
import java.text.Normalizer
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

internal data class YoutubeCooldownState(
    val untilMs: Long = 0L,
    val networkKey: String? = null,
    val proxyKey: String? = null,
    val ipHash: String? = null,
)

internal sealed class YoutubeCooldownDecision {
    data object Allow : YoutubeCooldownDecision()
    data class ClearAndAllow(val reason: String) : YoutubeCooldownDecision()
    data class Blocked(val remainingMinutes: Long, val sameIp: Boolean) : YoutubeCooldownDecision()
}

internal fun shouldFetchIpForCooldownCheck(
    state: YoutubeCooldownState,
    nowMs: Long,
    currentNetworkKey: String?,
    currentProxyKey: String,
    forceCheck: Boolean,
    ipCheckRecentlyDone: Boolean,
): Boolean {
    if (state.untilMs <= nowMs) return false
    if (state.networkKey == null && state.proxyKey == null && state.ipHash == null) return false
    if (state.ipHash == null) return false
    val networkChanged = state.networkKey != null && currentNetworkKey != null && state.networkKey != currentNetworkKey
    val proxyChanged = state.proxyKey != null && state.proxyKey != currentProxyKey
    return networkChanged || proxyChanged || forceCheck || !ipCheckRecentlyDone
}

internal fun evaluateYoutubeCooldown(
    state: YoutubeCooldownState,
    nowMs: Long,
    currentNetworkKey: String?,
    currentProxyKey: String,
    currentIpHash: String?,
): YoutubeCooldownDecision {
    val remainingMs = state.untilMs - nowMs
    if (remainingMs <= 0L) {
        return if (state.untilMs > 0L) YoutubeCooldownDecision.ClearAndAllow("expired") else YoutubeCooldownDecision.Allow
    }
    // Legacy unscoped cooldown from an older build: clear once so switching networks before updating doesn't trap sync.
    if (state.networkKey == null && state.proxyKey == null && state.ipHash == null) {
        return YoutubeCooldownDecision.ClearAndAllow("legacy_unscoped")
    }
    val networkChanged = state.networkKey != null && currentNetworkKey != null && state.networkKey != currentNetworkKey
    val proxyChanged = state.proxyKey != null && state.proxyKey != currentProxyKey

    if (state.ipHash != null && currentIpHash != null) {
        return if (currentIpHash != state.ipHash) {
            YoutubeCooldownDecision.ClearAndAllow("ip_changed")
        } else {
            val mins = (remainingMs + 59_999L) / 60_000L
            YoutubeCooldownDecision.Blocked(mins, sameIp = true)
        }
    }
    if (networkChanged || proxyChanged) {
        return YoutubeCooldownDecision.ClearAndAllow("network_changed")
    }
    val mins = (remainingMs + 59_999L) / 60_000L
    return YoutubeCooldownDecision.Blocked(mins, sameIp = false)
}

private val IPV4_REGEX = Regex("^((25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)\\.){3}(25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)$")
private val IPV6_CHARS_REGEX = Regex("^[0-9a-f:]+$")

internal fun normalizeIpLiteral(raw: String?): String? {
    val value = raw?.trim()?.lowercase()?.takeIf { it.isNotEmpty() && it.length <= 45 } ?: return null
    if (IPV4_REGEX.matches(value)) return value
    if (!value.contains(':') || !IPV6_CHARS_REGEX.matches(value) || value.length > 39) return null
    if (value.contains(":::")) return null
    val doubleColonParts = value.split("::")
    if (doubleColonParts.size > 2) return null
    if ((value.startsWith(':') && !value.startsWith("::")) || (value.endsWith(':') && !value.endsWith("::"))) return null
    val groups = doubleColonParts.flatMap { part -> if (part.isEmpty()) emptyList() else part.split(':') }
    if (groups.any { it.isEmpty() || it.length > 4 }) return null
    val validCount = if (doubleColonParts.size == 2) groups.size < 8 else groups.size == 8
    return value.takeIf { validCount }
}

internal fun hashIpLiteral(raw: String?): String? {
    val normalized = normalizeIpLiteral(raw) ?: return null
    val digest = MessageDigest.getInstance("SHA-256").digest(normalized.toByteArray(Charsets.UTF_8))
    return digest.joinToString("") { "%02x".format(it) }
}

/**
 * On-demand Spotify library coordinator (LastWave-style + strict rate-limit safety):
 * - No background WorkManager worker and no daily auto-matching.
 * - "Sync Library Now" only fetches playlist metadata (1 lightweight request) and shows all playlists immediately.
 * - Opening an empty Spotify playlist (or tapping Sync) matches only that playlist sequentially (450ms spacing),
 *   reusing a persistent disk match cache across playlists/restarts and respecting a persistent YouTube 403/429 cooldown.
 */
@Singleton
class SpotifyPlaylistSyncCoordinator @Inject constructor(
    @ApplicationContext private val context: Context,
    private val preferences: SpotifyPreferences,
    private val spotify: SpotifyAccountRepository,
    private val playlists: PlaylistPreferencesRepository,
    private val music: MusicRepository,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val prefs by lazy { context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE) }
    private val matchCacheFile by lazy { File(context.cacheDir, MATCH_CACHE_FILE) }
    private val queries = ConcurrentHashMap<String, List<SpotifyCandidate<SongItem>>>()
    private val knownPlaylistNames = ConcurrentHashMap<String, String>()
    private val attemptedEmptyKeys = ConcurrentHashMap.newKeySet<String>()
    private val blockedToastKeys = ConcurrentHashMap.newKeySet<String>()
    private val ipCheckBaseClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(3, TimeUnit.SECONDS)
            .readTimeout(3, TimeUnit.SECONDS)
            .callTimeout(4, TimeUnit.SECONDS)
            .retryOnConnectionFailure(false)
            .build()
    }

    // Persistent track match cache: "normalizedArtist|normalizedTitle|durationSec" -> unified YouTube Long ID string.
    private val matchCache by lazy { loadMatchCache() }
    private val matchCacheFileLock = Any()
    @Volatile private var matchCacheDirty = false
    @Volatile private var lastIpCheckElapsedMs = 0L
    @Volatile private var lastIpCheckNetworkKey: String? = null
    @Volatile private var lastIpCheckProxyKey: String? = null
    @Volatile private var lastIpHash: String? = null

    private var activeJob: Job? = null
    private var lastStatusAtMs = 0L

    private val _running = MutableStateFlow(false)
    val running: StateFlow<Boolean> = _running.asStateFlow()

    private val _status = MutableStateFlow("")
    val status: StateFlow<String> = _status.asStateFlow()

    private val _activeKey = MutableStateFlow<String?>(null)
    val activeKey: StateFlow<String?> = _activeKey.asStateFlow()

    private fun updateStatus(text: String, force: Boolean = false) {
        val now = SystemClock.elapsedRealtime()
        if (force || (text != _status.value && now - lastStatusAtMs >= 500L)) {
            lastStatusAtMs = now
            _status.value = text
        }
    }

    private suspend fun toast(message: String) {
        withContext(Dispatchers.Main) {
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
        }
    }

    private fun hasStoredYoutubeCooldown(): Boolean =
        prefs.getLong(KEY_YT_COOLDOWN_UNTIL, 0L) > System.currentTimeMillis()

    private fun readYoutubeCooldownState(): YoutubeCooldownState = YoutubeCooldownState(
        untilMs = prefs.getLong(KEY_YT_COOLDOWN_UNTIL, 0L),
        networkKey = prefs.getString(KEY_YT_COOLDOWN_NETWORK, null)?.takeIf { it.isNotBlank() },
        proxyKey = prefs.getString(KEY_YT_COOLDOWN_PROXY, null)?.takeIf { it.isNotBlank() },
        ipHash = prefs.getString(KEY_YT_COOLDOWN_IP_HASH, null)?.takeIf { it.isNotBlank() },
    )

    private fun clearYoutubeCooldown() {
        prefs.edit()
            .remove(KEY_YT_COOLDOWN_UNTIL)
            .remove(KEY_YT_COOLDOWN_NETWORK)
            .remove(KEY_YT_COOLDOWN_PROXY)
            .remove(KEY_YT_COOLDOWN_IP_HASH)
            .apply()
        attemptedEmptyKeys.clear()
        blockedToastKeys.clear()
    }

    private fun currentNetworkKey(): String? {
        return runCatching {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return@runCatching null
            val network = cm.activeNetwork ?: return@runCatching null
            val caps = cm.getNetworkCapabilities(network)
            val transports = buildList {
                if (caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true) add("WIFI")
                if (caps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true) add("CELLULAR")
                if (caps?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true) add("ETHERNET")
                if (caps?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true) add("VPN")
            }.joinToString("+").ifBlank { "OTHER" }
            "${network.networkHandle}:$transports"
        }.getOrNull()
    }

    private fun currentProxyKey(): String {
        val cfg = AppProxyManager.currentConfig
        return if (cfg.isValid) "${cfg.type}:${cfg.host.trim().lowercase()}:${cfg.port}" else "DIRECT"
    }

    private fun fetchCurrentIpHash(): String? {
        val cfg = AppProxyManager.currentConfig
        val client = if (cfg.isValid) {
            val javaType = when (cfg.type) {
                ProxyType.SOCKS -> Proxy.Type.SOCKS
                ProxyType.HTTP -> Proxy.Type.HTTP
            }
            val builder = ipCheckBaseClient.newBuilder()
                .proxy(Proxy(javaType, InetSocketAddress.createUnresolved(cfg.host.trim(), cfg.port)))
            if (cfg.type == ProxyType.HTTP && cfg.username.isNotBlank() && cfg.password.isNotBlank()) {
                builder.proxyAuthenticator { _, response ->
                    var count = 1
                    var prior = response.priorResponse
                    while (prior != null) {
                        count++
                        prior = prior.priorResponse
                    }
                    if (count >= 3) return@proxyAuthenticator null
                    response.request.newBuilder()
                        .header("Proxy-Authorization", Credentials.basic(cfg.username.trim(), cfg.password))
                        .build()
                }
            }
            builder.build()
        } else {
            ipCheckBaseClient
        }
        for (url in IP_CHECK_URLS) {
            val hash = runCatching {
                val request = Request.Builder()
                    .url(url)
                    .header("Connection", "close")
                    .header("Cache-Control", "no-store")
                    .build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@use null
                    val body = response.body?.string()?.take(64)
                    hashIpLiteral(body)
                }
            }.getOrNull()
            if (hash != null) return hash
        }
        return null
    }

    private fun resolveYoutubeCooldown(forceCheck: Boolean): YoutubeCooldownDecision {
        val state = readYoutubeCooldownState()
        val nowMs = System.currentTimeMillis()
        val networkKey = currentNetworkKey()
        val proxyKey = currentProxyKey()
        val elapsedMs = SystemClock.elapsedRealtime()
        val sameCachedPath = networkKey == lastIpCheckNetworkKey && proxyKey == lastIpCheckProxyKey
        val ipCheckRecentlyDone = sameCachedPath && lastIpCheckElapsedMs > 0L && (elapsedMs - lastIpCheckElapsedMs) < IP_CHECK_MIN_INTERVAL_MS

        val currentIpHash = if (shouldFetchIpForCooldownCheck(state, nowMs, networkKey, proxyKey, forceCheck, ipCheckRecentlyDone)) {
            val fetched = fetchCurrentIpHash()
            lastIpCheckElapsedMs = elapsedMs
            lastIpCheckNetworkKey = networkKey
            lastIpCheckProxyKey = proxyKey
            lastIpHash = fetched
            fetched
        } else if (ipCheckRecentlyDone) {
            lastIpHash
        } else {
            null
        }

        val decision = evaluateYoutubeCooldown(state, nowMs, networkKey, proxyKey, currentIpHash)
        if (decision is YoutubeCooldownDecision.ClearAndAllow) {
            Timber.i("Clearing YouTube search cooldown (%s)", decision.reason)
            clearYoutubeCooldown()
        }
        return decision
    }

    private fun recordYoutubeCooldown(code: Int, retryAfterHeader: String?): Long {
        val now = System.currentTimeMillis()
        val retrySeconds = spotifyRetrySeconds(retryAfterHeader, now)
        val cooldownMs = when {
            retrySeconds != null -> (retrySeconds * 1000L).coerceIn(60_000L, 6 * 60 * 60_000L)
            code == 429 -> YT_COOLDOWN_MS
            else -> YT_COOLDOWN_MS
        }
        val networkKey = currentNetworkKey()
        val proxyKey = currentProxyKey()
        val ipHash = fetchCurrentIpHash()
        lastIpCheckElapsedMs = SystemClock.elapsedRealtime()
        lastIpCheckNetworkKey = networkKey
        lastIpCheckProxyKey = proxyKey
        lastIpHash = ipHash

        val editor = prefs.edit().putLong(KEY_YT_COOLDOWN_UNTIL, now + cooldownMs)
        if (networkKey != null) editor.putString(KEY_YT_COOLDOWN_NETWORK, networkKey) else editor.remove(KEY_YT_COOLDOWN_NETWORK)
        editor.putString(KEY_YT_COOLDOWN_PROXY, proxyKey)
        if (ipHash != null) editor.putString(KEY_YT_COOLDOWN_IP_HASH, ipHash) else editor.remove(KEY_YT_COOLDOWN_IP_HASH)
        editor.apply()
        blockedToastKeys.clear()
        return ((cooldownMs + 59_999L) / 60_000L).coerceAtLeast(1L)
    }

    private fun trackCacheKey(track: SpotifyParsedTrack): String {
        val artist = Normalizer.normalize(track.artist.lowercase(), Normalizer.Form.NFKD).replace(NON_WORD, "")
        val title = Normalizer.normalize(SpotifyTrackMatcher.youTubeStyleTitle(track.title).lowercase(), Normalizer.Form.NFKD).replace(NON_WORD, "")
        val sec = if (track.durationMs > 0L) track.durationMs / 1000L else 0L
        return "$artist|$title|$sec"
    }

    private fun loadMatchCache(): ConcurrentHashMap<String, String> {
        val map = ConcurrentHashMap<String, String>()
        runCatching {
            if (!matchCacheFile.isFile) return@runCatching
            val json = JSONObject(matchCacheFile.readText())
            val keys = json.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val v = json.optString(k).takeIf { it.isNotBlank() && it != "null" } ?: continue
                map[k] = v
            }
        }.onFailure {
            Timber.w(it, "Could not read Spotify match cache")
        }
        return map
    }

    private fun persistMatchCache() {
        synchronized(matchCacheFileLock) {
            if (!matchCacheDirty) return
            matchCacheDirty = false
            runCatching {
                if (matchCache.size > MAX_PERSISTED_MATCHES) {
                    val keep = matchCache.entries.take(MAX_PERSISTED_MATCHES / 2)
                    matchCache.clear()
                    keep.forEach { (k, v) -> matchCache[k] = v }
                }
                val json = JSONObject()
                matchCache.forEach { (k, v) -> json.put(k, v) }
                matchCacheFile.writeText(json.toString())
            }.onFailure {
                Timber.w(it, "Could not persist Spotify match cache")
            }
        }
    }

    internal fun lookupCachedMatchId(track: SpotifyParsedTrack): String? =
        matchCache[trackCacheKey(track)]

    internal fun putCachedMatchId(track: SpotifyParsedTrack, unifiedId: String) {
        if (unifiedId.isBlank()) return
        matchCache[trackCacheKey(track)] = unifiedId
        matchCacheDirty = true
    }

    internal fun flushMatchCache() = persistMatchCache()

    internal fun checkYoutubeSearchCooldown(forceCheck: Boolean = false): YoutubeCooldownDecision =
        resolveYoutubeCooldown(forceCheck)

    internal fun recordYoutubeSearchBlock(code: Int, retryAfterHeader: String?): Long =
        recordYoutubeCooldown(code, retryAfterHeader)

    /** Fetches only the playlist list & cover URLs so all Spotify playlists appear instantly without matching tracks. */
    fun syncPlaylistList() {
        val current = activeJob
        if (current?.isActive == true && _activeKey.value == LIST_KEY) return
        current?.cancel()
        activeJob = scope.launch {
            if (!spotify.librarySync.tryLock()) return@launch
            _running.value = true
            _activeKey.value = LIST_KEY
            updateStatus("Loading Spotify playlists…", force = true)
            try {
                val active = preferences.syncAccount.first()
                if (active == null) {
                    toast("Connect Spotify and enable 'Sync Playlists & Liked Songs' first.")
                    return@launch
                }
                spotify.checkCooldown()
                val summaries = spotify.fetchUserPlaylists().getOrThrow()
                summaries.forEach { knownPlaylistNames[it.id] = it.name }
                val liked = Playlist("spotify_liked_songs", "Spotify Liked Songs", emptyList(), source = "SPOTIFY")
                playlists.addMissingSpotifyPlaylists(
                    listOf(liked) + summaries.map {
                        Playlist("spotify_${it.id}", it.name, emptyList(), coverImageUri = it.coverUrl, source = "SPOTIFY")
                    }
                )
                if (hasStoredYoutubeCooldown()) {
                    resolveYoutubeCooldown(forceCheck = true)
                }
                attemptedEmptyKeys.clear()
                toast("Loaded ${summaries.size} Spotify playlists. Open any playlist to sync its songs.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: SpotifySyncStopped) {
                toast(e.message ?: "Spotify sync stopped")
            } catch (e: Exception) {
                Timber.w(e, "Spotify playlist list sync failed")
                toast("Could not load Spotify playlists.")
            } finally {
                _status.value = ""
                _activeKey.value = null
                _running.value = false
                spotify.librarySync.unlock()
            }
        }
    }

    /**
     * Fetches and matches a single Spotify playlist on demand.
     * Respects any active YouTube 403/429 cooldown so repeated taps don't prolong a temporary block.
     */
    fun syncPlaylistOnOpen(rawKey: String, forceRefresh: Boolean = false) {
        val key = rawKey.removePrefix("spotify_").trim()
        if (key.isBlank()) return
        if (activeJob?.isActive == true && _activeKey.value == key) return
        if (!forceRefresh && !hasStoredYoutubeCooldown() && key in attemptedEmptyKeys) return

        val previousJob = activeJob
        if (previousJob?.isActive == true) {
            if (!forceRefresh && _activeKey.value == LIST_KEY) return
            previousJob.cancel()
        }

        activeJob = scope.launch {
            if (!forceRefresh) {
                val existing = playlists.userPlaylistsFlow.first().firstOrNull { it.id == "spotify_$key" }
                if (existing != null && existing.songIds.isNotEmpty()) return@launch
            }
            val active = preferences.syncAccount.first() ?: return@launch

            val cooldownDecision = resolveYoutubeCooldown(forceCheck = forceRefresh)
            if (cooldownDecision is YoutubeCooldownDecision.Blocked) {
                if (forceRefresh || blockedToastKeys.add(key)) {
                    val message = if (cooldownDecision.sameIp) {
                        "Same IP detected. YouTube search is paused for ${cooldownDecision.remainingMinutes} min."
                    } else {
                        "YouTube search is paused after a block. Try again in ${cooldownDecision.remainingMinutes} min."
                    }
                    toast(message)
                }
                return@launch
            }

            if (!forceRefresh && !attemptedEmptyKeys.add(key)) return@launch

            previousJob?.join()
            spotify.librarySync.lock()
            _running.value = true
            _activeKey.value = key
            val displayLabel = if (key == "liked_songs") "Liked Songs" else knownPlaylistNames[key] ?: "Spotify playlist"
            updateStatus("Loading $displayLabel…", force = true)
            try {
                spotify.checkCooldown()
                val parsed = if (key == "liked_songs") {
                    spotify.fetchLikedSongs().getOrThrow()
                } else {
                    val authed = spotify.fetchPlaylist(key).getOrElse { error ->
                        if (error is CancellationException || error is SpotifySyncStopped) throw error
                        Timber.w(error, "Authenticated Spotify fetch failed for %s; using public embed fallback", key)
                        null
                    }
                    if (authed != null && authed.tracks.isNotEmpty()) authed
                    else SpotifyPlaylistParser.parse(key)
                }
                if (preferences.syncAccount.first() != active) return@launch
                val label = parsed.title.ifBlank { displayLabel }
                knownPlaylistNames[key] = label
                matchAndSaveSafe(parsed, label, active)
            } catch (e: CancellationException) {
                throw e
            } catch (e: SpotifySyncStopped) {
                Timber.w("Spotify on-demand sync stopped: %s", e.message)
                toast(e.message ?: "Spotify sync stopped")
            } catch (e: ClientRequestException) {
                val code = e.response.status.value
                val msg = if (code == 403 || code == 429) {
                    val mins = recordYoutubeCooldown(code, e.response.headers["Retry-After"])
                    "YouTube temporarily blocked search (HTTP $code). Paused matching for $mins min."
                } else {
                    "YouTube search error (HTTP $code)."
                }
                Timber.w(e, "Spotify on-demand sync stopped (HTTP %d)", code)
                toast(msg)
            } catch (e: Exception) {
                Timber.w(e, "Spotify on-demand sync failed for %s", key)
                toast("Could not sync $displayLabel.")
            } finally {
                persistMatchCache()
                _status.value = ""
                _activeKey.value = null
                _running.value = false
                spotify.librarySync.unlock()
            }
        }
    }

    private suspend fun matchAndSaveSafe(
        parsed: SpotifyParsedPlaylist,
        label: String,
        expectedAccount: String,
    ) {
        val playlistId = "spotify_${parsed.id}"
        if (parsed.tracks.isEmpty()) {
            val empty = Playlist(playlistId, parsed.title, emptyList(), coverImageUri = parsed.coverUrl, source = "SPOTIFY")
            playlists.saveSpotifyImport(empty, unmatched = 0, librarySync = true) { null }
            return
        }

        // Pre-resolve tracks already present in the persistent match cache and local songs table (0 network calls).
        val cachedUnifiedIds = matchCache.values.distinct()
        val existingSongIds = if (cachedUnifiedIds.isEmpty()) emptySet() else {
            music.getSongsByIdsOnce(cachedUnifiedIds).mapTo(HashSet()) { it.id }
        }
        val resolvedByIndex = arrayOfNulls<String>(parsed.tracks.size)
        val uncachedIndices = mutableListOf<Int>()
        for ((index, track) in parsed.tracks.withIndex()) {
            val cachedId = matchCache[trackCacheKey(track)]
            if (cachedId != null && cachedId in existingSongIds) {
                resolvedByIndex[index] = cachedId
            } else {
                uncachedIndices.add(index)
            }
        }

        var missed = (parsed.sourceCount - parsed.tracks.size).coerceAtLeast(0)
        val pendingSongs = mutableListOf<SongItem>()
        var lastFlushedCount = 0

        fun orderedIds(): List<String> {
            val out = linkedSetOf<String>()
            for (id in resolvedByIndex) {
                if (id != null) out.add(id)
            }
            return out.toList()
        }

        suspend fun flush() {
            if (pendingSongs.isNotEmpty()) {
                val batch = pendingSongs.toList()
                pendingSongs.clear()
                music.insertYoutubeSongs(batch.map { it.toNativeSong() })
            }
            val currentIds = orderedIds()
            if (currentIds.isNotEmpty() && currentIds.size > lastFlushedCount) {
                playlists.extendSpotifyImport(playlistId, currentIds)
                lastFlushedCount = currentIds.size
            }
            persistMatchCache()
        }

        try {
            var pos = 0
            while (pos < uncachedIndices.size) {
                if (preferences.syncAccount.first() != expectedAccount) return
                val end = minOf(pos + BATCH_SIZE, uncachedIndices.size)
                val batchIndices = uncachedIndices.subList(pos, end)
                val batchTracks = batchIndices.map { parsed.tracks[it] }
                val doneBefore = parsed.tracks.size - uncachedIndices.size + pos
                updateStatus("$label · $doneBefore/${parsed.tracks.size}", force = pos == 0)

                val matchedIds = linkedSetOf<String>()
                for ((localIdx, track) in batchTracks.withIndex()) {
                    val originalIndex = batchIndices[localIdx]
                    val single = parsed.copy(tracks = listOf(track), sourceCount = 1)
                    val matches = SpotifyTrackMatcher.resolve(
                        playlist = single,
                        onProgress = { _, _ -> },
                        concurrency = 1,
                    ) { query ->
                        queries[query] ?: run {
                            delay(SEARCH_DELAY_MS)
                            val results = YouTube.search(
                                query,
                                YouTube.SearchFilter.FILTER_SONG,
                                exactQuery = true,
                            ).getOrThrow()
                                .items.filterIsInstance<SongItem>().map {
                                    SpotifyCandidate(it.id, it.title, it.artists.map { artist -> artist.name }, it.duration, it)
                                }
                            if (queries.size >= MAX_QUERY_CACHE_ENTRIES) queries.clear()
                            if (results.isNotEmpty()) queries[query] = results
                            results
                        }
                    }
                    val song = matches.songs.firstOrNull()
                    if (song != null) {
                        val unifiedId = YouTubeIdUtils.toUnifiedYoutubeSongId(song.id).toString()
                        resolvedByIndex[originalIndex] = unifiedId
                        if (matchedIds.add(unifiedId)) pendingSongs.add(song)
                        matchCache[trackCacheKey(track)] = unifiedId
                        matchCacheDirty = true
                    } else {
                        missed++
                    }
                    updateStatus("$label · ${doneBefore + localIdx + 1}/${parsed.tracks.size}")
                }
                pos = end
                flush()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            runCatching { flush() }
            throw e
        }

        flush()
        val finalIds = orderedIds()
        if (finalIds.isEmpty()) {
            toast("No matching songs found for $label.")
            return
        }
        val playlist = Playlist(playlistId, parsed.title, finalIds, coverImageUri = parsed.coverUrl, source = "SPOTIFY")
        playlists.saveSpotifyImport(playlist, missed, librarySync = true) { null }
        val reusedCount = parsed.tracks.size - uncachedIndices.size
        val summary = if (reusedCount > 0) {
            "Synced ${finalIds.size}/${parsed.sourceCount} songs in $label ($reusedCount cached)."
        } else {
            "Synced ${finalIds.size}/${parsed.sourceCount} songs in $label."
        }
        toast(summary)
    }

    private companion object {
        const val PREFS_NAME = "spotify_sync_state"
        const val KEY_YT_COOLDOWN_UNTIL = "youtube_search_cooldown_until"
        const val KEY_YT_COOLDOWN_NETWORK = "youtube_search_cooldown_network"
        const val KEY_YT_COOLDOWN_PROXY = "youtube_search_cooldown_proxy"
        const val KEY_YT_COOLDOWN_IP_HASH = "youtube_search_cooldown_ip_hash"
        const val MATCH_CACHE_FILE = "spotify_yt_match_cache.json"
        const val LIST_KEY = "__list__"
        const val BATCH_SIZE = 10
        const val SEARCH_DELAY_MS = 450L
        const val YT_COOLDOWN_MS = 15 * 60_000L
        const val IP_CHECK_MIN_INTERVAL_MS = 10_000L
        const val MAX_QUERY_CACHE_ENTRIES = 256
        const val MAX_PERSISTED_MATCHES = 2_000
        val IP_CHECK_URLS = listOf("https://api64.ipify.org", "https://icanhazip.com")
        val NON_WORD = Regex("[^\\p{L}\\p{N}]")
    }
}
