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
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.sync.withLock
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

/** Session-scoped library queue with durable matches shared by Spotify recommendations. */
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
    private val ipCheckBaseClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(3, TimeUnit.SECONDS)
            .readTimeout(3, TimeUnit.SECONDS)
            .callTimeout(4, TimeUnit.SECONDS)
            .retryOnConnectionFailure(false)
            .build()
    }

    // Persistent track match cache: "normalizedArtist|normalizedTitle|durationSec" -> unified YouTube Long ID string.
    // Unlike the bounded seed cache, these track links must survive cache eviction.
    private val libraryMatches by lazy { context.getSharedPreferences("spotify_library_matches", Context.MODE_PRIVATE) }
    private val matchCache by lazy { loadMatchCache() }
    private val matchCacheFileLock = Any()
    @Volatile private var matchCacheDirty = false
    @Volatile private var lastIpCheckElapsedMs = 0L
    @Volatile private var lastIpCheckNetworkKey: String? = null
    @Volatile private var lastIpCheckProxyKey: String? = null
    @Volatile private var lastIpHash: String? = null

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
        trackCacheKey(track).let { key -> libraryMatches.getString(key, null) ?: matchCache[key] }

    internal fun putCachedMatchId(track: SpotifyParsedTrack, unifiedId: String) {
        if (unifiedId.isBlank()) return
        matchCache[trackCacheKey(track)] = unifiedId
        matchCacheDirty = true
    }

    internal fun flushMatchCache() = persistMatchCache()

    internal fun checkYoutubeSearchCooldown(forceCheck: Boolean = false): YoutubeCooldownDecision =
        if (hasStoredYoutubeCooldown()) resolveYoutubeCooldown(forceCheck) else YoutubeCooldownDecision.Allow

    internal fun recordYoutubeSearchBlock(code: Int, retryAfterHeader: String?): Long =
        recordYoutubeCooldown(code, retryAfterHeader)

    // syncAccount becomes non-null only after token verification and while sync is enabled.
    // The session UUID changes on sign-in, not on ordinary access-token refresh.
    @Volatile private var queue: SpotifySyncQueue? = null
    private val _progress = MutableStateFlow<SpotifySyncProgress?>(null)
    val progress = _progress.asStateFlow()

    init {
        scope.launch {
            preferences.syncAccount.distinctUntilChanged().collectLatest { account ->
                if (account == null) return@collectLatest
                val work = SpotifySyncQueue()
                queue = work
                try {
                    if (prefs.getString(LAST_SYNC_ACCOUNT, null) != account) {
                        work.offer(listOf(SpotifySyncQueue.LIBRARY))
                    }
                    while (true) {
                        work.awaitWork()
                        drainQueue(account, work)
                    }
                } finally {
                    queue = null
                }
            }
        }
    }

    fun isQueued(key: String): Boolean = queue?.isPending(key) == true

    fun syncPlaylistList() {
        queue?.offer(listOf(SpotifySyncQueue.LIBRARY)) ?: showSyncUnavailable()
    }

    fun syncPlaylistOnOpen(rawKey: String, forceRefresh: Boolean = false) {
        val key = rawKey.removePrefix("spotify_").trim()
        if (key.isBlank()) return
        val work = queue
        if (work != null) work.promote(key, forceRefresh)
        else if (forceRefresh) showSyncUnavailable()
    }

    private fun showSyncUnavailable() {
        scope.launch { toast("Connect Spotify and enable playlist sync in Accounts.") }
    }

    private suspend fun drainQueue(account: String, work: SpotifySyncQueue) {
        var key = work.poll() ?: return
        var fullSync = false
        var failures = 0
        var unmatched = 0
        _running.value = true
        try {
            while (true) {
                if (preferences.syncAccount.first() != account) return
                _activeKey.value = key
                _progress.value = null
                val loadingList = key == SpotifySyncQueue.LIBRARY
                val name = knownPlaylistNames[key] ?: "Spotify playlist"
                updateStatus(if (loadingList) "Loading Spotify playlists…" else "Loading $name…", force = true)
                try {
                    if (loadingList) {
                        spotify.librarySync.withLock {
                            spotify.checkCooldown()
                            fullSync = true
                            prefs.edit().remove(LAST_SYNC_ACCOUNT).apply()
                            val summaries = spotify.fetchUserPlaylists().getOrThrow()
                            if (preferences.syncAccount.first() != account) return
                            val entries = summaries + SpotifyUserPlaylistSummary("liked_songs", "Spotify Liked Songs")
                            playlists.addMissingSpotifyPlaylists(entries.map {
                                knownPlaylistNames[it.id] = it.name
                                Playlist("spotify_${it.id}", it.name, emptyList(), coverImageUri = it.coverUrl, source = "SPOTIFY")
                            })
                            // Let small playlists become playable before large collections.
                            work.offer(entries.sortedBy { if (it.trackCount > 0) it.trackCount else Int.MAX_VALUE }.map { it.id })
                        }
                    } else {
                        val parsed = spotify.librarySync.withLock {
                            spotify.checkCooldown()
                            fetchTracks(key)
                        }
                        if (preferences.syncAccount.first() != account) return
                        unmatched += matchAndSaveSafe(parsed, parsed.title.ifBlank { name }, account)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: SpotifySyncStopped) {
                    throw e
                } catch (e: ClientRequestException) {
                    val code = e.response.status.value
                    if (code == 403 || code == 429) {
                        val minutes = recordYoutubeCooldown(code, e.response.headers["Retry-After"])
                        throw SpotifySyncStopped("YouTube search paused for $minutes min.")
                    }
                    failures++
                    Timber.w(e, "Spotify matching failed for %s", key)
                } catch (e: Exception) {
                    failures++
                    Timber.w(e, "Spotify sync failed for %s", key)
                }
                key = work.poll() ?: break
            }
            if (failures > 0) {
                toast("Could not sync $failures Spotify collection(s). Saved tracks were kept.")
            } else if (preferences.syncAccount.first() == account) {
                if (fullSync) prefs.edit().putString(LAST_SYNC_ACCOUNT, account).apply()
                if (unmatched > 0) toast("Couldn't match $unmatched Spotify tracks. Sync again to retry.")
            }
        } catch (e: SpotifySyncStopped) {
            work.clear()
            toast(e.message ?: "Spotify sync paused")
        } finally {
            _progress.value = null
            _activeKey.value = null
            _status.value = ""
            _running.value = false
            // Failed candidates must not mask new results on a later manual retry.
            queries.clear()
            persistMatchCache()
        }
    }

    private suspend fun fetchTracks(key: String): SpotifyParsedPlaylist {
        if (key == "liked_songs") return spotify.fetchLikedSongs().getOrThrow()
        return spotify.fetchPlaylist(key).getOrElse { error ->
            if (error is CancellationException || error is SpotifySyncStopped) throw error
            Timber.w(error, "Trying public Spotify playlist %s", key)
            SpotifyPlaylistParser.parse(key)
        }
    }

    // Radio and imports share a single paced search stream, including the first search after a block.
    private val searchMutex = kotlinx.coroutines.sync.Mutex()

    internal suspend fun search(query: String): List<SpotifyCandidate<SongItem>> = searchMutex.withLock {
        queries[query]?.let { return it }
        if (hasStoredYoutubeCooldown()) {
            val decision = resolveYoutubeCooldown(forceCheck = false)
            if (decision is YoutubeCooldownDecision.Blocked) {
                throw SpotifySyncStopped("YouTube search paused for ${decision.remainingMinutes} min.")
            }
        }
        // Count request time toward the spacing, rather than sleeping after every response.
        val wait = nextSearchAt - SystemClock.elapsedRealtime()
        if (wait > 0) delay(wait)
        nextSearchAt = SystemClock.elapsedRealtime() + SEARCH_DELAY_MS
        val page = try {
            YouTube.search(query, YouTube.SearchFilter.FILTER_SONG, exactQuery = true).getOrThrow()
        } catch (e: ClientRequestException) {
            val code = e.response.status.value
            if (code != 403 && code != 429) throw e
            val minutes = recordYoutubeCooldown(code, e.response.headers["Retry-After"])
            throw SpotifySyncStopped("YouTube search paused for $minutes min.")
        }
        val results = page.items.filterIsInstance<SongItem>().map {
                SpotifyCandidate(it.id, it.title, it.artists.map { artist -> artist.name }, it.duration, it)
            }
        if (queries.size >= MAX_QUERY_CACHE_ENTRIES) queries.clear()
        if (_running.value && results.isNotEmpty()) queries[query] = results
        results
    }

    private var nextSearchAt = 0L

    private suspend fun matchAndSaveSafe(
        parsed: SpotifyParsedPlaylist,
        label: String,
        expectedAccount: String,
    ): Int {
        val tracks = parsed.tracks
        if (tracks.isEmpty()) return 0
        val keys = tracks.map(::trackCacheKey)
        val playlistId = "spotify_${parsed.id}"
        val members = playlists.spotifyMembers(playlistId)
        val uniqueKeys = keys.toSet()
        val cached = uniqueKeys.mapNotNull { key ->
            (libraryMatches.getString(key, null) ?: matchCache[key])?.let { key to it }
        }.toMap()
        val existing = playlists.existingSpotifyMatches(cached.values)
        val valid = cached.filterValues { it in existing }.toMutableMap()
        // Older URL imports didn't save match links. Reuse exact matches from this playlist
        // before searching, without trusting positions after edits or Spotify reordering.
        if (valid.size < uniqueKeys.size && members.isNotEmpty()) {
            val unlinked = members.filterNot { it in existing }
            if (unlinked.isNotEmpty()) {
                for (song in music.getSongsByIdsOnce(unlinked)) {
                    if (!song.isYouTube || song.duration <= 0) continue
                    val key = trackCacheKey(SpotifyParsedTrack(song.title, song.displayArtist, song.duration))
                    if (key in uniqueKeys) valid.putIfAbsent(key, song.id)
                }
            }
        }
        // Promote old seed/cache hits once, without rewriting unchanged links on a resync.
        val legacy = valid.filter { (key, id) -> libraryMatches.getString(key, null) != id }
        if (legacy.isNotEmpty()) storeMatches(legacy)

        val pending = linkedMapOf<String, SongItem>()
        fun report(done: Int) {
            _progress.value = SpotifySyncProgress(parsed.id, done, tracks.size)
            updateStatus("$label · $done/${tracks.size}", force = done == 0 || done == tracks.size)
        }
        report(0)
        val missed = syncSpotifyMembership(
            keys = keys,
            validMatches = valid,
            members = members,
            batchSize = BATCH_SIZE,
            resolve = { index ->
                SpotifyTrackMatcher.matchOne(tracks[index], ::search)?.value?.let { song ->
                    val id = YouTubeIdUtils.toUnifiedYoutubeSongId(song.id).toString()
                    pending[id] = song
                    id
                }
            },
            save = { links, additions ->
                if (preferences.syncAccount.first() == expectedAccount) {
                    if (pending.isNotEmpty()) {
                        val present = playlists.existingSpotifyMatches(pending.keys)
                        val missing = pending.filterKeys { it !in present }.values
                        if (missing.isNotEmpty()) music.insertYoutubeSongs(missing.map { it.toNativeSong() })
                        pending.clear()
                    }
                    if (links.isNotEmpty()) storeMatches(links)
                    if (additions.isNotEmpty()) playlists.appendSpotifySongs(playlistId, additions)
                }
            },
            report = ::report,
        )
        return missed
    }

    private fun storeMatches(links: Map<String, String>) {
        val edit = libraryMatches.edit()
        links.forEach { (key, id) -> edit.putString(key, id) }
        edit.apply()
    }

    private companion object {
        const val PREFS_NAME = "spotify_sync_state"
        const val KEY_YT_COOLDOWN_UNTIL = "youtube_search_cooldown_until"
        const val KEY_YT_COOLDOWN_NETWORK = "youtube_search_cooldown_network"
        const val KEY_YT_COOLDOWN_PROXY = "youtube_search_cooldown_proxy"
        const val KEY_YT_COOLDOWN_IP_HASH = "youtube_search_cooldown_ip_hash"
        const val MATCH_CACHE_FILE = "spotify_yt_match_cache.json"
        const val LAST_SYNC_ACCOUNT = "last_completed_library_session"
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
