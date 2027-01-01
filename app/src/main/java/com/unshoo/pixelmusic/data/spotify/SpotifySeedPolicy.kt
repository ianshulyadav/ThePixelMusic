package com.unshoo.pixelmusic.data.spotify

import com.unshoo.pixelmusic.data.listenbrainz.MixTrack
import com.unshoo.pixelmusic.data.model.Song
import com.unshoo.pixelmusic.data.playlist.SpotifyTrackMatcher
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import org.json.JSONArray
import org.json.JSONObject
import timber.log.Timber
import java.io.File
import java.text.Normalizer
import java.util.concurrent.ConcurrentHashMap

internal data class SpotifySeedResult(
    val seedTrackId: String,
    val tracks: List<MixTrack>,
)

internal data class SpotifySeedCacheEntry(
    val seedKey: String,
    val spotifySeedTrackId: String,
    val tracks: List<MixTrack>,
    val fetchedAtMs: Long,
)

internal interface SpotifySeedDiskStore {
    fun load(): Map<String, SpotifySeedCacheEntry>
    fun save(entries: Map<String, SpotifySeedCacheEntry>)
}

internal class FileSpotifySeedDiskStore(
    private val file: File,
) : SpotifySeedDiskStore {
    private val fileLock = Any()

    override fun load(): Map<String, SpotifySeedCacheEntry> = synchronized(fileLock) {
        val result = linkedMapOf<String, SpotifySeedCacheEntry>()
        runCatching {
            if (!file.isFile) return@runCatching
            val root = JSONObject(file.readText())
            val keys = root.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val obj = root.optJSONObject(key) ?: continue
                val seedTrackId = obj.optString("seedTrackId").trim()
                val fetchedAtMs = obj.optLong("fetchedAtMs", 0L)
                val rows = obj.optJSONArray("tracks") ?: continue
                if (seedTrackId.isBlank() || fetchedAtMs <= 0L) continue
                val tracks = buildList {
                    for (i in 0 until rows.length()) {
                        val row = rows.optJSONObject(i) ?: continue
                        val name = row.optString("name").trim()
                        val artist = row.optString("artist").trim()
                        if (name.isBlank() || artist.isBlank()) continue
                        add(
                            MixTrack(
                                name = name,
                                artist = artist,
                                imageUrl = row.optString("imageUrl").trim(),
                                durationMs = row.optLong("durationMs", 0L).coerceAtLeast(0L),
                                spotifyTrackId = row.optString("spotifyTrackId").trim().takeIf { it.isNotBlank() },
                            ),
                        )
                    }
                }
                if (tracks.isNotEmpty()) {
                    result[key] = SpotifySeedCacheEntry(key, seedTrackId, tracks, fetchedAtMs)
                }
            }
        }.onFailure {
            Timber.w(it, "Could not read Spotify seed cache")
        }
        result
    }

    override fun save(entries: Map<String, SpotifySeedCacheEntry>) {
        synchronized(fileLock) {
            runCatching {
                val root = JSONObject()
                entries.forEach { (key, entry) ->
                    val rows = JSONArray()
                    entry.tracks.forEach { track ->
                        rows.put(
                            JSONObject()
                                .put("name", track.name)
                                .put("artist", track.artist)
                                .put("imageUrl", track.imageUrl)
                                .put("durationMs", track.durationMs.coerceAtLeast(0L))
                                .apply {
                                    if (!track.spotifyTrackId.isNullOrBlank()) {
                                        put("spotifyTrackId", track.spotifyTrackId)
                                    }
                                },
                        )
                    }
                    root.put(
                        key,
                        JSONObject()
                            .put("seedTrackId", entry.spotifySeedTrackId)
                            .put("fetchedAtMs", entry.fetchedAtMs)
                            .put("tracks", rows),
                    )
                }
                val tmp = File(file.parentFile, "${file.name}.tmp")
                tmp.writeText(root.toString())
                if (!tmp.renameTo(file)) {
                    file.writeText(root.toString())
                    tmp.delete()
                }
            }.onFailure {
                Timber.w(it, "Could not persist Spotify seed cache")
            }
        }
    }
}

internal object SpotifySeedKey {
    private val NON_WORD = Regex("[^\\p{L}\\p{N}]")

    fun from(title: String, artist: String, durationMs: Long): String {
        val normArtist = Normalizer.normalize(artist.lowercase(), Normalizer.Form.NFKD).replace(NON_WORD, "")
        val normTitle = Normalizer.normalize(SpotifyTrackMatcher.youTubeStyleTitle(title).lowercase(), Normalizer.Form.NFKD)
            .replace(NON_WORD, "")
        val durationSec = if (durationMs > 0L) durationMs / 1000L else 0L
        return "$normArtist|$normTitle|$durationSec"
    }
}

enum class SpotifySeedTrigger {
    START_MIX,
    EXPLICIT_SEARCH_PLAY,
    QUEUE_REFILL,
}

internal fun isSpotifyClientErrorStatus(code: Int?): Boolean =
    code != null && code in 400..499

internal sealed class SpotifySeedFetchOutcome {
    data class Seeded(val entry: SpotifySeedCacheEntry, val fromCache: Boolean) : SpotifySeedFetchOutcome()
    data class Skipped(val reason: String, val httpStatusCode: Int? = null) : SpotifySeedFetchOutcome()
}

const val SPOTIFY_PENDING_ID_PREFIX = "spotify_pending_"

fun Song.isSpotifyPending(): Boolean = id.startsWith(SPOTIFY_PENDING_ID_PREFIX)

internal fun isSearchQueueName(queueName: String): Boolean =
    queueName.startsWith("Search: ") ||
        queueName == "Search Results" ||
        queueName == "Recent searches"

/**
 * Allows Spotify seeding for single-song playback from Search, Home, Explore, Library, etc.,
 * while skipping playlists, quick picks/mixes, radio mixes, favorites/downloads, and podcasts.
 */
internal fun shouldSeedSpotifyForSingleSong(
    queueName: String,
    playlistId: String? = null,
): Boolean {
    if (!playlistId.isNullOrBlank()) return false
    val normalized = queueName.trim().lowercase()
    if (normalized.isEmpty()) return true
    return normalized != "quick picks" &&
        normalized != "quick picks radio" &&
        normalized != "quick mix" &&
        normalized != "your mix" &&
        !normalized.startsWith("daily mix") &&
        !normalized.startsWith("mix:") &&
        !normalized.endsWith(" mix") &&
        !normalized.endsWith(" mix radio") &&
        !normalized.contains("playlist") &&
        !normalized.startsWith("podcast:") &&
        normalized != "liked songs" &&
        normalized != "favorites" &&
        normalized != "downloads"
}

/**
 * Resolves the Spotify seed track ID via Pathfinder first (far less rate-limited than v1/search
 * on web-player tokens), falling back at most once to /v1/search only when [allowFallback] returns
 * true (i.e., Pathfinder genuinely returned HTTP 200 without GraphQL errors and yielded no match).
 * Hard-stops (401/403/429, Retry-After, active cooldown) abort immediately with zero fallback.
 */
internal suspend fun fetchSpotifySeedTrackIdWithFallback(
    pathfinderSearch: suspend () -> String?,
    webApiSearch: suspend () -> String?,
    allowFallback: () -> Boolean = { true },
): String? {
    val fromPathfinder = try {
        pathfinderSearch()?.removePrefix("spotify:track:")?.trim()?.takeIf { it.isNotBlank() }
    } catch (e: CancellationException) {
        throw e
    } catch (e: SpotifySyncStopped) {
        if (e.isHardStop || e.statusCode == 401 || e.statusCode == 403 || e.statusCode == 429) {
            throw e
        }
        null
    } catch (_: Exception) {
        null
    }

    if (fromPathfinder != null) return fromPathfinder
    if (!allowFallback()) return null

    return webApiSearch()?.removePrefix("spotify:track:")?.trim()?.takeIf { it.isNotBlank() }
}

/**
 * Fetches Spotify recommendations from radio-apollo first, falling back at most once to
 * /v1/recommendations only when radio-apollo returns empty or a non-401/403/429 failure.
 * Any hard-stop (401/403/429, Retry-After, or active cooldown) aborts immediately.
 */
internal suspend fun fetchSpotifyRecommendationsWithFallback(
    seedTrackId: String,
    apolloRadio: suspend (String) -> List<MixTrack>,
    webRecommendations: suspend (String) -> List<MixTrack>,
    allowFallback: () -> Boolean = { true },
): List<MixTrack> {
    val cleanSeedId = seedTrackId.removePrefix("spotify:track:").trim()
    if (cleanSeedId.isBlank()) return emptyList()

    val apolloTracks = try {
        apolloRadio(cleanSeedId)
    } catch (e: CancellationException) {
        throw e
    } catch (e: SpotifySyncStopped) {
        if (e.isHardStop || e.statusCode == 401 || e.statusCode == 403 || e.statusCode == 429) {
            throw e
        }
        emptyList()
    } catch (_: Exception) {
        emptyList()
    }

    if (apolloTracks.isNotEmpty()) {
        return apolloTracks
    }
    if (!allowFallback()) {
        return emptyList()
    }

    return webRecommendations(cleanSeedId)
}

internal sealed class PathfinderOperationOutcome {
    data class Matched(val trackId: String) : PathfinderOperationOutcome()
    data object CleanZeroMatch : PathfinderOperationOutcome()
    data object ErrorOrMissing : PathfinderOperationOutcome()
}

/**
 * Tries the known `searchTracks` persisted-query hash immediately without downloading Spotify's
 * web-player JS bundles on cold start. Only falls back to live bundle hash lookup when the known
 * hash fails with a non-hard-stop error (e.g. `PersistedQueryNotFound`).
 */
internal suspend fun resolveSeedTrackIdViaPathfinder(
    fallbackSearchTracksHash: String,
    trySearchTracks: suspend (hash: String) -> PathfinderOperationOutcome,
    fetchLiveSearchTracksHash: suspend () -> String?,
    fetchLiveCurationHash: suspend () -> String?,
    tryAssistedCuration: suspend (hash: String) -> PathfinderOperationOutcome,
): PathfinderOperationOutcome {
    when (val primary = trySearchTracks(fallbackSearchTracksHash)) {
        is PathfinderOperationOutcome.Matched,
        PathfinderOperationOutcome.CleanZeroMatch -> return primary
        PathfinderOperationOutcome.ErrorOrMissing -> Unit
    }

    val liveSearchTracksHash = fetchLiveSearchTracksHash()
    if (!liveSearchTracksHash.isNullOrBlank() && liveSearchTracksHash != fallbackSearchTracksHash) {
        when (val retried = trySearchTracks(liveSearchTracksHash)) {
            is PathfinderOperationOutcome.Matched,
            PathfinderOperationOutcome.CleanZeroMatch -> return retried
            PathfinderOperationOutcome.ErrorOrMissing -> Unit
        }
    }

    val curationHash = fetchLiveCurationHash()
        ?: return PathfinderOperationOutcome.ErrorOrMissing
    return tryAssistedCuration(curationHash)
}

/**
 * Pure policy gate for low-request Spotify queue seeding:
 * - 24h in-memory + optional disk cache keyed by normalized "artist|title|durationSec"
 * - Single-flight mutex so concurrent requests never double-hit Spotify
 * - Minimum spacing between uncached Spotify seed requests
 * - Caller-configured low queue threshold for AutoQueue refills
 */
internal class SpotifySeedPolicy(
    private val ttlMs: Long = DEFAULT_TTL_MS,
    private val minExplicitSpacingMs: Long = DEFAULT_EXPLICIT_SPACING_MS,
    private val minRefillSpacingMs: Long = DEFAULT_REFILL_SPACING_MS,
    private val emptySeedBackoffMs: Long = DEFAULT_EMPTY_SEED_BACKOFF_MS,
    private val maxCachedEntries: Int = DEFAULT_MAX_CACHED_ENTRIES,
    private val refillMaxRemaining: Int = DEFAULT_REFILL_MAX_REMAINING,
    private val clockMs: () -> Long = System::currentTimeMillis,
    private val diskStore: SpotifySeedDiskStore? = null,
    private val seedMutex: Mutex = Mutex(),
) {
    private val memoryCache = ConcurrentHashMap<String, SpotifySeedCacheEntry>()
    private val lastEmptySeedAtMs = ConcurrentHashMap<String, Long>()
    @Volatile private var diskLoaded = false
    @Volatile private var lastRemoteAttemptAtMs = 0L

    private fun ensureLoaded() {
        if (diskLoaded) return
        synchronized(this) {
            if (diskLoaded) return
            val loaded = diskStore?.load().orEmpty()
            val now = clockMs()
            loaded.forEach { (key, entry) ->
                if (!isExpired(entry, now)) {
                    memoryCache[key] = entry
                }
            }
            diskLoaded = true
        }
    }

    private fun isExpired(entry: SpotifySeedCacheEntry, nowMs: Long): Boolean =
        nowMs - entry.fetchedAtMs >= ttlMs

    fun getCached(title: String, artist: String, durationMs: Long): SpotifySeedCacheEntry? {
        ensureLoaded()
        val key = SpotifySeedKey.from(title, artist, durationMs)
        val entry = memoryCache[key] ?: return null
        if (isExpired(entry, clockMs())) {
            memoryCache.remove(key)
            return null
        }
        return entry
    }

    fun remainingRemoteSpacingMs(trigger: SpotifySeedTrigger): Long {
        if (lastRemoteAttemptAtMs <= 0L) return 0L
        val minSpacing = if (trigger == SpotifySeedTrigger.QUEUE_REFILL) minRefillSpacingMs else minExplicitSpacingMs
        return (minSpacing - (clockMs() - lastRemoteAttemptAtMs)).coerceAtLeast(0L)
    }

    /**
     * Checks whether a remote refill attempt would currently be allowed (without acquiring the lock).
     * Used to skip debounce waits when seeding is clearly gated off.
     */
    fun canAttempt(
        title: String,
        artist: String,
        durationMs: Long,
        trigger: SpotifySeedTrigger,
        seedingEnabled: Boolean,
        isConnected: Boolean,
        isCooldownActive: Boolean,
        isLibrarySyncActive: Boolean,
        remainingUpcoming: Int = 0,
    ): Boolean {
        if (title.isBlank() || !seedingEnabled || !isConnected) {
            return false
        }
        if (trigger == SpotifySeedTrigger.QUEUE_REFILL && remainingUpcoming > refillMaxRemaining) {
            return false
        }
        if (getCached(title, artist, durationMs) != null) return true
        if (isCooldownActive || isLibrarySyncActive || seedMutex.isLocked) return false
        val now = clockMs()
        val key = SpotifySeedKey.from(title, artist, durationMs)
        val minSpacing = if (trigger == SpotifySeedTrigger.QUEUE_REFILL) minRefillSpacingMs else minExplicitSpacingMs
        if (lastRemoteAttemptAtMs > 0L && now - lastRemoteAttemptAtMs < minSpacing) return false
        val lastEmpty = lastEmptySeedAtMs[key] ?: 0L
        if (trigger == SpotifySeedTrigger.QUEUE_REFILL && lastEmpty > 0L && now - lastEmpty < emptySeedBackoffMs) {
            return false
        }
        return true
    }

    suspend fun seed(
        title: String,
        artist: String,
        durationMs: Long,
        trigger: SpotifySeedTrigger,
        seedingEnabled: Boolean,
        isConnected: Boolean,
        isCooldownActive: Boolean,
        isLibrarySyncActive: Boolean,
        remainingUpcoming: Int = 0,
        remoteFetch: suspend () -> SpotifySeedResult?,
    ): SpotifySeedFetchOutcome {
        if (title.isBlank()) return SpotifySeedFetchOutcome.Skipped("blank_title")
        if (!seedingEnabled || !isConnected) return SpotifySeedFetchOutcome.Skipped("disabled_or_disconnected")
        if (trigger == SpotifySeedTrigger.QUEUE_REFILL && remainingUpcoming > refillMaxRemaining) {
            return SpotifySeedFetchOutcome.Skipped("queue_not_low")
        }

        // Cache hits make 0 Spotify requests and bypass spacing/single-flight contention.
        getCached(title, artist, durationMs)?.let { cached ->
            return SpotifySeedFetchOutcome.Seeded(cached, fromCache = true)
        }

        if (isCooldownActive) return SpotifySeedFetchOutcome.Skipped("spotify_cooldown")
        if (isLibrarySyncActive) return SpotifySeedFetchOutcome.Skipped("library_sync_active")
        if (!seedMutex.tryLock()) return SpotifySeedFetchOutcome.Skipped("in_flight")
        return try {
            val now = clockMs()
            val key = SpotifySeedKey.from(title, artist, durationMs)
            val minSpacing = if (trigger == SpotifySeedTrigger.QUEUE_REFILL) minRefillSpacingMs else minExplicitSpacingMs
            if (lastRemoteAttemptAtMs > 0L && now - lastRemoteAttemptAtMs < minSpacing) {
                return SpotifySeedFetchOutcome.Skipped("min_spacing")
            }
            val lastEmpty = lastEmptySeedAtMs[key] ?: 0L
            if (trigger == SpotifySeedTrigger.QUEUE_REFILL && lastEmpty > 0L && now - lastEmpty < emptySeedBackoffMs) {
                return SpotifySeedFetchOutcome.Skipped("recent_empty_backoff")
            }

            lastRemoteAttemptAtMs = now
            val result = try {
                remoteFetch()
            } catch (e: CancellationException) {
                throw e
            } catch (e: SpotifySyncStopped) {
                if (!e.isHardStop) {
                    lastEmptySeedAtMs[key] = clockMs()
                }
                val code = e.statusCode
                val reason = if (isSpotifyClientErrorStatus(code)) "spotify_http_$code" else "spotify_stopped"
                return SpotifySeedFetchOutcome.Skipped(reason, httpStatusCode = code)
            } catch (_: Exception) {
                lastEmptySeedAtMs[key] = clockMs()
                return SpotifySeedFetchOutcome.Skipped("remote_error")
            }

            if (result == null || result.seedTrackId.isBlank() || result.tracks.isEmpty()) {
                lastEmptySeedAtMs[key] = clockMs()
                return SpotifySeedFetchOutcome.Skipped("empty_result")
            }

            lastEmptySeedAtMs.remove(key)
            val entry = SpotifySeedCacheEntry(
                seedKey = key,
                spotifySeedTrackId = result.seedTrackId.removePrefix("spotify:track:").trim(),
                tracks = result.tracks.take(DEFAULT_MAX_TRACKS_PER_SEED),
                fetchedAtMs = clockMs(),
            )
            storeEntry(entry)
            SpotifySeedFetchOutcome.Seeded(entry, fromCache = false)
        } finally {
            seedMutex.unlock()
        }
    }

    private fun storeEntry(entry: SpotifySeedCacheEntry) {
        ensureLoaded()
        memoryCache[entry.seedKey] = entry
        val now = clockMs()
        memoryCache.entries.removeIf { isExpired(it.value, now) }
        if (memoryCache.size > maxCachedEntries) {
            val ordered = memoryCache.entries.sortedBy { it.value.fetchedAtMs }
            val dropCount = memoryCache.size - maxCachedEntries
            for (i in 0 until dropCount) {
                memoryCache.remove(ordered[i].key)
            }
        }
        diskStore?.save(HashMap(memoryCache))
    }

    companion object {
        const val DEFAULT_TTL_MS = 24L * 60L * 60L * 1000L
        const val DEFAULT_EXPLICIT_SPACING_MS = 5_000L
        const val DEFAULT_REFILL_SPACING_MS = 8_000L
        const val DEFAULT_EMPTY_SEED_BACKOFF_MS = 10L * 60L * 1000L
        const val DEFAULT_MAX_CACHED_ENTRIES = 150
        const val DEFAULT_REFILL_MAX_REMAINING = 2
        const val DEFAULT_MAX_TRACKS_PER_SEED = 30
    }
}

internal class YoutubeSearchBlockedException(
    val statusCode: Int,
    val retryAfterHeader: String?,
) : RuntimeException("YouTube search blocked (HTTP $statusCode)")

internal data class SeedBatchResolution(
    val songs: List<Song>,
    val consumedCount: Int,
    val blockedByYoutubeCooldown: Boolean,
)

/**
 * Resolves a small batch of recommended tracks sequentially with pacing (450ms delay per uncached
 * YouTube search), checking persistent match cache first and stopping immediately if YouTube
 * search is in cooldown or returns HTTP 403/429.
 */
internal suspend fun resolveSeedBatchSequentially(
    tracks: List<MixTrack>,
    batchSize: Int = 4,
    maxSearchAttempts: Int = batchSize + 2,
    delayMs: Long = 450L,
    isYoutubeCooldownBlocked: () -> Boolean,
    lookupCached: suspend (MixTrack) -> Song?,
    searchYoutube: suspend (MixTrack) -> Song?,
    onYoutubeBlocked: (code: Int, retryAfterHeader: String?) -> Unit,
    onMatched: suspend (MixTrack, Song) -> Unit,
    delayFn: suspend (Long) -> Unit = { delay(it) },
    accept: (Song) -> Boolean = { true },
): SeedBatchResolution {
    if (tracks.isEmpty() || batchSize <= 0) {
        return SeedBatchResolution(emptyList(), consumedCount = 0, blockedByYoutubeCooldown = false)
    }

    val resolved = mutableListOf<Song>()
    val seenIds = hashSetOf<String>()
    var consumed = 0
    var attempts = 0
    var blocked = false

    for (track in tracks) {
        if (resolved.size >= batchSize) break
        val cached = lookupCached(track)
        if (cached != null) {
            consumed++
            if (accept(cached) && seenIds.add(cached.youtubeId ?: cached.id.removePrefix("youtube_"))) {
                resolved.add(cached)
            }
            continue
        }
        if (attempts >= maxSearchAttempts) break
        if (isYoutubeCooldownBlocked()) {
            blocked = true
            break
        }
        consumed++
        if (delayMs > 0L) delayFn(delayMs)
        if (isYoutubeCooldownBlocked()) {
            blocked = true
            break
        }

        attempts++
        val matched = try {
            searchYoutube(track)
        } catch (e: CancellationException) {
            throw e
        } catch (e: SpotifySyncStopped) {
            // The shared search gate has already recorded the cooldown.
            blocked = true
            break
        } catch (e: YoutubeSearchBlockedException) {
            onYoutubeBlocked(e.statusCode, e.retryAfterHeader)
            blocked = true
            break
        } catch (_: Exception) {
            null
        }

        if (matched != null && accept(matched) && seenIds.add(matched.youtubeId ?: matched.id.removePrefix("youtube_"))) {
            onMatched(track, matched)
            resolved.add(matched)
        }
    }

    return SeedBatchResolution(
        songs = resolved,
        consumedCount = consumed,
        blockedByYoutubeCooldown = blocked,
    )
}
