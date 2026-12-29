package com.unshoo.pixelmusic.data.spotify

import android.content.Context
import android.os.SystemClock
import android.widget.Toast
import com.unshoo.pixelmusic.data.playlist.SpotifyCandidate
import com.unshoo.pixelmusic.data.playlist.SpotifyParsedPlaylist
import com.unshoo.pixelmusic.data.playlist.SpotifyParsedTrack
import com.unshoo.pixelmusic.data.playlist.SpotifyPlaylistParser
import com.unshoo.pixelmusic.data.playlist.SpotifyTrackMatcher
import com.unshoo.pixelmusic.data.preferences.PlaylistPreferencesRepository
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
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONObject
import timber.log.Timber
import unshoo.ianshulyadav.pixelmusic.innertube.YouTube
import unshoo.ianshulyadav.pixelmusic.innertube.models.SongItem
import java.io.File
import java.text.Normalizer
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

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
    private val summaries = MutableStateFlow<Map<String, SpotifyUserPlaylistSummary>>(emptyMap())
    internal val library = summaries.asStateFlow()
    // Persistent track match cache: "normalizedArtist|normalizedTitle|durationSec" -> unified YouTube Long ID string.
    // Unlike the bounded seed cache, these track links must survive cache eviction.
    private val libraryMatches by lazy { context.getSharedPreferences("spotify_library_matches", Context.MODE_PRIVATE) }
    private val matchCache by lazy { loadMatchCache() }
    private val matchCacheFileLock = Any()
    private var matchCacheFlushJob: Job? = null
    @Volatile private var matchCacheDirty = false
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

    private fun remainingCooldownMs(): Long =
        (prefs.getLong(KEY_YT_COOLDOWN_UNTIL, 0L) - System.currentTimeMillis()).coerceAtLeast(0L)

    @Synchronized
    private fun recordYoutubeCooldown(code: Int, retryAfterHeader: String?): Long {
        val now = System.currentTimeMillis()
        val until = youtubePauseUntil(now, prefs.getLong(KEY_YT_COOLDOWN_UNTIL, 0L), retryAfterHeader)
        prefs.edit().putLong(KEY_YT_COOLDOWN_UNTIL, until).apply()
        Timber.w("YouTube matching paused after HTTP %d", code)
        return minutesRemaining(until - now)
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
            matchCacheFlushJob = null
            if (!matchCacheDirty) return
            matchCacheDirty = false
            runCatching {
                if (matchCache.size > MAX_PERSISTED_MATCHES) {
                    val drop = matchCache.size - MAX_PERSISTED_MATCHES / 2
                    val iterator = matchCache.keys.iterator()
                    var removed = 0
                    while (iterator.hasNext() && removed < drop) {
                        iterator.next()
                        iterator.remove()
                        removed++
                    }
                }
                val jsonText = JSONObject(HashMap(matchCache)).toString()
                val tmp = File(matchCacheFile.parentFile, "${matchCacheFile.name}.tmp")
                tmp.writeText(jsonText)
                if (!tmp.renameTo(matchCacheFile)) {
                    matchCacheFile.writeText(jsonText)
                    tmp.delete()
                }
            }.onFailure {
                Timber.w(it, "Could not persist Spotify match cache")
            }
        }
    }

    internal fun scheduleMatchCacheFlush() {
        synchronized(matchCacheFileLock) {
            if (!matchCacheDirty || matchCacheFlushJob?.isActive == true) return
            matchCacheFlushJob = scope.launch {
                kotlinx.coroutines.delay(1_500L)
                persistMatchCache()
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

    internal fun isYoutubeSearchPaused() = remainingCooldownMs() > 0L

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
                    work.refreshLibrary()
                    coroutineScope {
                        var counts: Job? = null
                        while (true) {
                            work.awaitWork()
                            drainQueue(account, work) { entries ->
                                counts?.cancel()
                                summaries.value = entries.associateBy { it.id }
                                counts = launch { fillMissingCounts(account, entries) }
                            }
                        }
                    }
                } finally {
                    queue = null
                    summaries.value = emptyMap()
                }
            }
        }
    }

    fun isQueued(key: String): Boolean = queue?.isPending(key) == true

    fun syncPlaylistList() {
        queue?.refreshLibrary() ?: showSyncUnavailable()
    }

    fun syncPlaylistOnOpen(rawKey: String, forceRefresh: Boolean = false) {
        val key = rawKey.removePrefix("spotify_").trim()
        if (key.isBlank()) return
        val work = queue
        if (work != null) work.open(key)
        else if (forceRefresh) showSyncUnavailable()
    }

    private fun showSyncUnavailable() {
        scope.launch { toast("Connect Spotify and enable playlist sync in Accounts.") }
    }

    // One-row reads share the paced Spotify client, but never hold up a tap behind
    // the whole list. No matching or song inserts occur while browsing the library.
    private suspend fun fillMissingCounts(account: String, entries: List<SpotifyUserPlaylistSummary>) {
        for (entry in entries) {
            if (entry.trackCount != null || summaries.value[entry.id]?.trackCount != null) continue
            val count = try {
                if (entry.id == "liked_songs") spotify.fetchLikedSongsCount()
                else spotify.fetchPlaylistCount(entry.id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: SpotifySyncStopped) {
                return
            } catch (e: Exception) {
                Timber.w(e, "Could not load Spotify playlist count")
                continue
            } ?: continue
            if (preferences.syncAccount.first() != account) return
            summaries.update { current ->
                if (current[entry.id] == entry) current + (entry.id to entry.copy(trackCount = count))
                else current
            }
        }
    }

    private suspend fun drainQueue(
        account: String,
        work: SpotifySyncQueue,
        publish: (List<SpotifyUserPlaylistSummary>) -> Unit,
    ) {
        var key = work.poll() ?: return
        var failures = 0
        var unmatched = 0
        _running.value = true
        try {
            while (true) {
                if (preferences.syncAccount.first() != account) return
                _activeKey.value = key
                _progress.value = null
                val loadingList = key == SpotifySyncQueue.LIBRARY
                val name = summaries.value[key]?.name ?: "Spotify playlist"
                updateStatus(if (loadingList) "Loading Spotify playlists…" else "Loading $name…", force = true)
                try {
                    if (loadingList) {
                        spotify.librarySync.withLock {
                            spotify.checkCooldown()
                            val entries = spotify.fetchUserPlaylists().getOrThrow()
                            if (preferences.syncAccount.first() != account) return
                            publish(listOf(SpotifyUserPlaylistSummary("liked_songs", "Spotify Liked Songs")) + entries)
                        }
                    } else {
                        val parsed = spotify.librarySync.withLock {
                            spotify.checkCooldown()
                            fetchTracks(key)
                        }
                        if (preferences.syncAccount.first() != account) return
                        val entry = (summaries.value[key] ?: SpotifyUserPlaylistSummary(key, name)).let {
                            it.copy(name = parsed.title.ifBlank { it.name }, coverUrl = parsed.coverUrl ?: it.coverUrl,
                                trackCount = parsed.sourceCount)
                        }
                        summaries.update { it + (key to entry) }
                        playlists.addMissingSpotifyPlaylists(listOf(entry.asPlaylist(System.currentTimeMillis())))
                        unmatched += matchAndSaveSafe(parsed, entry.name, account)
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
            persistMatchCache()
        }
    }

    private suspend fun fetchTracks(key: String): SpotifyParsedPlaylist {
        if (key == "liked_songs") return spotify.fetchLikedSongs().getOrThrow()
        return fetchPlaylistForImport(key)
    }

    internal suspend fun fetchPlaylistForImport(key: String): SpotifyParsedPlaylist {
        if (!preferences.isConnected.first()) return SpotifyPlaylistParser.parse(key)
        val personal = spotify.fetchPlaylist(key).getOrElse { error ->
            if (error is CancellationException || error is SpotifySyncStopped) throw error
            Timber.w(error, "Trying public Spotify playlist %s", key)
            return SpotifyPlaylistParser.parse(key)
        }
        // A genuinely empty playlist is valid, including private collections.
        if (personal.sourceCount == 0 || personal.tracks.isNotEmpty()) return personal
        return SpotifyPlaylistParser.parse(key)
    }

    // Radio and imports share a single paced search stream, including the first search after a block.
    private val searches = YoutubeMatchSearch<SongItem>(SystemClock::elapsedRealtime)

    internal suspend fun search(
        query: String,
        spacing: YoutubeSearchSpacing = YoutubeSearchSpacing.BACKGROUND,
    ): List<SpotifyCandidate<SongItem>> = searches.run(query, spacing = spacing) {
        val remaining = remainingCooldownMs()
        if (remaining > 0L) {
            throw SpotifySyncStopped("YouTube search paused for ${minutesRemaining(remaining)} min.")
        }
        val page = try {
            YouTube.search(query, YouTube.SearchFilter.FILTER_SONG, exactQuery = true).getOrThrow()
        } catch (e: ClientRequestException) {
            val code = e.response.status.value
            if (code != 403 && code != 429) throw e
            val minutes = recordYoutubeCooldown(code, e.response.headers["Retry-After"])
            throw SpotifySyncStopped("YouTube search paused for $minutes min.")
        }
        page.items.filterIsInstance<SongItem>().map {
            SpotifyCandidate(it.id, it.title, it.artists.map { artist -> artist.name }, it.duration, it)
        }
    }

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
        const val MATCH_CACHE_FILE = "spotify_yt_match_cache.json"
        const val BATCH_SIZE = 10
        const val MAX_PERSISTED_MATCHES = 2_000
        val NON_WORD = Regex("[^\\p{L}\\p{N}]")
    }
}
