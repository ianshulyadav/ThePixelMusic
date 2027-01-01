package com.unshoo.pixelmusic.data.spotify

import android.content.Context
import com.unshoo.pixelmusic.data.listenbrainz.MixTrack
import com.unshoo.pixelmusic.data.model.Song
import com.unshoo.pixelmusic.data.playlist.SpotifyParsedTrack
import com.unshoo.pixelmusic.data.playlist.SpotifyTrackMatcher
import com.unshoo.pixelmusic.data.remote.youtube.toNativeSong
import com.unshoo.pixelmusic.data.repository.MusicRepository
import com.unshoo.pixelmusic.utils.ContentFilterUtils
import com.unshoo.pixelmusic.utils.YouTubeIdUtils
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import timber.log.Timber
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

data class SpotifySeedSession(
    val seedKey: String,
    val spotifySeedTrackId: String,
    val pendingTracks: List<MixTrack>,
)

data class InstantSpotifyQueueEntry(
    val displaySong: Song,
    val mixTrack: MixTrack,
    val isResolved: Boolean,
)

data class InstantSpotifyQueue(
    val seedKey: String,
    val spotifySeedTrackId: String,
    val entries: List<InstantSpotifyQueueEntry>,
    val excludedIds: Set<String> = emptySet(),
)

/**
 * Minimal-displacement pass preserving Spotify's personalized ranking while avoiding
 * back-to-back tracks from the same primary artist (including slot 0 vs [seedArtist]).
 */
internal fun spaceSpotifyTracksByPrimaryArtist(
    seedArtist: String,
    tracks: List<MixTrack>,
    primaryArtistOf: (String) -> String,
): List<MixTrack> {
    if (tracks.size <= 1) return tracks
    val remaining = tracks.toMutableList()
    val result = ArrayList<MixTrack>(tracks.size)
    var lastPrimary = primaryArtistOf(seedArtist)

    while (remaining.isNotEmpty()) {
        val nextIndex = if (lastPrimary.isBlank()) {
            0
        } else {
            remaining.indexOfFirst { primaryArtistOf(it.artist) != lastPrimary }.takeIf { it >= 0 } ?: 0
        }
        val chosen = remaining.removeAt(nextIndex)
        result.add(chosen)
        lastPrimary = primaryArtistOf(chosen.artist)
    }
    return result
}

/**
 * Optionally applies relevance-preserving windowed shuffling before spacing primary artists so
 * repeated Search plays and 24h cache hits vary their queue order while keeping Spotify's best
 * taste-matched tracks near the top and avoiding back-to-back repeats from the same primary artist.
 */
internal fun orderSpotifyCandidates(
    seedArtist: String,
    tracks: List<MixTrack>,
    primaryArtistOf: (String) -> String,
    randomizeOrder: Boolean,
    random: kotlin.random.Random = kotlin.random.Random.Default,
): List<MixTrack> {
    val ordered = if (randomizeOrder && tracks.size > 1) {
        tracks.chunked(RANK_SHUFFLE_WINDOW).flatMap { tier ->
            if (tier.size > 1) tier.shuffled(random) else tier
        }
    } else {
        tracks
    }
    return spaceSpotifyTracksByPrimaryArtist(seedArtist, ordered, primaryArtistOf)
}

private const val RANK_SHUFFLE_WINDOW = 5

internal fun seedKeysReferToSameTrack(a: String, b: String): Boolean {
    if (a == b) return true
    val sepA = a.lastIndexOf('|')
    val sepB = b.lastIndexOf('|')
    if (sepA <= 0 || sepB <= 0) return false
    if (a.substring(0, sepA) != b.substring(0, sepB)) return false
    val durA = a.substring(sepA + 1).toLongOrNull() ?: 0L
    val durB = b.substring(sepB + 1).toLongOrNull() ?: 0L
    return durA <= 0L || durB <= 0L || kotlin.math.abs(durA - durB) <= 5L
}

/** Skip confirmed duplicates instead of turning them back into unresolved placeholders. */
internal fun buildSpotifyQueueEntries(
    tracks: List<MixTrack>,
    cachedIds: Map<Int, String>,
    songs: Map<String, Song>,
    allowCached: (Song) -> Boolean,
    pending: (MixTrack, Int) -> Song,
): List<InstantSpotifyQueueEntry> = buildList {
    val seen = hashSetOf<String>()
    tracks.forEachIndexed { index, track ->
        val cached = cachedIds[index]?.let(songs::get)
        if (cached != null && !allowCached(cached)) return@forEachIndexed
        val song = cached ?: pending(track, index)
        if (seen.add(song.youtubeId ?: song.id.removePrefix("youtube_"))) {
            add(InstantSpotifyQueueEntry(song.copy(isSpotifyRecommendation = true), track, cached != null))
        }
    }
}

sealed class SingleTrackResolution {
    data class Resolved(val song: Song) : SingleTrackResolution()
    data object Unmatched : SingleTrackResolution()
    data object BlockedByYoutubeCooldown : SingleTrackResolution()
}

data class SpotifySeedInitialResult(
    val seeded: Boolean,
    val songs: List<Song>,
    val session: SpotifySeedSession?,
    val blockedByYoutubeCooldown: Boolean,
)

sealed class SpotifyRefillOutcome {
    data class Appended(val songs: List<Song>) : SpotifyRefillOutcome()

    /** Temporarily busy, stale, or spaced: retry shortly instead of falling back to YouTube. */
    data class Deferred(val reason: String, val retryAfterMs: Long = 0L) : SpotifyRefillOutcome()

    /**
     * Spotify cannot serve tracks right now.
     * [allowYoutubeFallback] is true only when Spotify seeding is disabled/disconnected
     * or Spotify returned an HTTP 4xx error (including active 429 cooldown).
     */
    data class Unavailable(
        val reason: String,
        val allowYoutubeFallback: Boolean = false,
    ) : SpotifyRefillOutcome()
}

sealed class SpotifyInstantQueueOutcome {
    data class Ready(val queue: InstantSpotifyQueue) : SpotifyInstantQueueOutcome()
    data class Unavailable(
        val reason: String,
        val allowYoutubeFallback: Boolean = false,
    ) : SpotifyInstantQueueOutcome()
}

/**
 * Coordinates safe, low-request Spotify-seeded recommendations for Start Mix, Search playback,
 * and AutoQueue refills:
 * - Gated behind [SpotifyPreferences.seedingEnabled] (default false), connection, and cooldown.
 * - Uses a 24h in-memory + disk cache keyed by normalized "artist|title|durationSec".
 * - Enforces single-flight + spacing and never collides with [SpotifyAccountRepository.librarySync].
 * - Resolves YouTube songs lazily in small sequential batches (4 tracks, 450ms delay, exactQuery=true)
 *   reusing [SpotifyPlaylistSyncCoordinator]'s persistent match cache and YouTube 403/429 cooldown.
 */
@Singleton
class SpotifyQueueSeedManager @Inject constructor(
    @ApplicationContext context: Context,
    private val preferences: SpotifyPreferences,
    private val spotify: SpotifyAccountRepository,
    private val syncCoordinator: SpotifyPlaylistSyncCoordinator,
    private val music: MusicRepository,
) {
    private val appContext = context.applicationContext
    private val policy by lazy {
        SpotifySeedPolicy(
            minExplicitSpacingMs = EXPLICIT_SPACING_MS,
            minRefillSpacingMs = REFILL_SPACING_MS,
            refillMaxRemaining = REFILL_TRIGGER_REMAINING,
            diskStore = FileSpotifySeedDiskStore(File(appContext.cacheDir, SEED_CACHE_FILE)),
        )
    }
    private val sessionLock = Any()
    private val sessionResolveMutex = Mutex()
    private val hasInstantQueue = AtomicBoolean(false)
    private var activeSession: ActiveSession? = null
    @Volatile private var lastSpotifySeedHttp4xxCode: Int? = null

    private fun shouldAllowYoutubeFallback(outcome: SpotifySeedFetchOutcome.Skipped): Boolean {
        val code = outcome.httpStatusCode
        if (isSpotifyClientErrorStatus(code)) {
            lastSpotifySeedHttp4xxCode = code
            return true
        }
        return outcome.reason == "disabled_or_disconnected" ||
            (outcome.reason == "spotify_cooldown" && lastSpotifySeedHttp4xxCode == 429)
    }

    private class ActiveSession(
        val seedKey: String,
        val spotifySeedTrackId: String,
        val pendingTracks: ArrayDeque<MixTrack>,
    )

    fun hasInstantQueue(): Boolean = hasInstantQueue.get()

    fun hasActiveSession(): Boolean = hasInstantQueue.get() || synchronized(sessionLock) {
        activeSession?.pendingTracks?.isNotEmpty() == true
    }

    fun setHasInstantQueue(active: Boolean) {
        hasInstantQueue.set(active)
    }

    fun clearActiveSession() {
        hasInstantQueue.set(false)
        synchronized(sessionLock) {
            activeSession = null
        }
    }

    fun activateSession(session: SpotifySeedSession?) {
        synchronized(sessionLock) {
            activeSession = session?.takeIf { it.pendingTracks.isNotEmpty() }?.let {
                ActiveSession(
                    seedKey = it.seedKey,
                    spotifySeedTrackId = it.spotifySeedTrackId,
                    pendingTracks = ArrayDeque(it.pendingTracks),
                )
            }
        }
    }

    suspend fun isSeedingReady(): Boolean =
        preferences.seedingEnabled.first() && preferences.isConnected.first()

    /**
     * Fetches the ~30-track Spotify recommendation list (~2s uncached, 0s on 24h cache hit),
     * pre-resolves any entries already present in the persistent disk match cache + local DB
     * (0 YouTube calls), and returns display-ready entries immediately so the full queue appears
     * right away while YouTube video IDs are resolved lazily ahead of playback.
     */
    suspend fun fetchInstantQueue(
        song: Song,
        trigger: SpotifySeedTrigger,
        filterCoverAndLofi: Boolean = true,
        filterKeywords: List<String> = ContentFilterUtils.DEFAULT_FILTER_KEYWORDS,
        excludedIds: Set<String> = emptySet(),
        excludedSignatures: Set<String> = emptySet(),
    ): InstantSpotifyQueue? = (
        fetchInstantQueueResult(
            song = song,
            trigger = trigger,
            filterCoverAndLofi = filterCoverAndLofi,
            filterKeywords = filterKeywords,
            excludedIds = excludedIds,
            excludedSignatures = excludedSignatures,
        ) as? SpotifyInstantQueueOutcome.Ready
    )?.queue

    suspend fun fetchInstantQueueResult(
        song: Song,
        trigger: SpotifySeedTrigger,
        filterCoverAndLofi: Boolean = true,
        filterKeywords: List<String> = ContentFilterUtils.DEFAULT_FILTER_KEYWORDS,
        excludedIds: Set<String> = emptySet(),
        excludedSignatures: Set<String> = emptySet(),
    ): SpotifyInstantQueueOutcome = withContext(Dispatchers.IO) {
        val seedingEnabled = preferences.seedingEnabled.first()
        val isConnected = preferences.isConnected.first()
        if (!seedingEnabled || !isConnected) {
            return@withContext SpotifyInstantQueueOutcome.Unavailable(
                reason = "disabled_or_disconnected",
                allowYoutubeFallback = true,
            )
        }
        val isCooldownActive = preferences.spotifyRetryAt() > System.currentTimeMillis()
        val isLibrarySyncActive = spotify.librarySync.isLocked

        suspend fun attemptSeed(): SpotifySeedFetchOutcome = policy.seed(
            title = song.title,
            artist = song.artist,
            durationMs = song.duration,
            trigger = trigger,
            seedingEnabled = seedingEnabled,
            isConnected = isConnected,
            isCooldownActive = isCooldownActive,
            isLibrarySyncActive = isLibrarySyncActive,
            remainingUpcoming = 0,
        ) {
            withTimeoutOrNull(SEED_TIMEOUT_MS) {
                spotify.seedMixWithId(song.title, song.artist, song.duration)
            }
        }

        var outcome = attemptSeed()
        if (outcome is SpotifySeedFetchOutcome.Skipped &&
            (outcome.reason == "min_spacing" || outcome.reason == "in_flight")
        ) {
            // Wait briefly during rapid song switching (cancelled immediately if user taps again).
            val retryMs = if (outcome.reason == "in_flight") {
                IN_FLIGHT_RETRY_MS
            } else {
                policy.remainingRemoteSpacingMs(trigger).coerceIn(MIN_SPACING_WAIT_MS, EXPLICIT_SPACING_MS + 250L)
            }
            Timber.d("SpotifyQueueSeed: waiting %dms after %s", retryMs, outcome.reason)
            delay(retryMs)
            outcome = attemptSeed()
        }

        val (seeded, fromCache) = when (outcome) {
            is SpotifySeedFetchOutcome.Skipped -> {
                Timber.d("SpotifyQueueSeed: skipped (%s)", outcome.reason)
                return@withContext SpotifyInstantQueueOutcome.Unavailable(
                    reason = outcome.reason,
                    allowYoutubeFallback = shouldAllowYoutubeFallback(outcome),
                )
            }
            is SpotifySeedFetchOutcome.Seeded -> {
                lastSpotifySeedHttp4xxCode = null
                outcome.entry to outcome.fromCache
            }
        }

        val filteredTracks = filterCandidates(
            seedTitle = song.title,
            seedArtist = song.artist,
            rawTracks = seeded.tracks,
            filterCoverAndLofi = filterCoverAndLofi,
            filterKeywords = filterKeywords,
            randomizeOrder = trigger == SpotifySeedTrigger.EXPLICIT_SEARCH_PLAY || fromCache,
        )
        if (filteredTracks.isEmpty()) {
            return@withContext SpotifyInstantQueueOutcome.Unavailable("empty_filtered", allowYoutubeFallback = false)
        }

        val seedIds = setOf(song.id, song.id.removePrefix("youtube_")) + excludedIds
        val seedVideoIds = listOfNotNull(song.youtubeId, YouTubeIdUtils.extractVideoId(song.id))
            .filter { it.isNotBlank() }
            .toSet() + music.getDislikedYoutubeIds() + excludedIds
        val seedSigs = buildSet {
            trackSignature(song.title, song.artist)?.let(::add)
            excludedSignatures.forEach { raw ->
                normalizeIncomingSignature(raw)?.let(::add)
            }
        }

        // Drop already-played / excluded tracks before creating unresolved spotify_pending_* entries
        // so songs heard earlier cannot slip through when not yet in the disk match cache.
        val unplayedTracks = filteredTracks.filterNot { track ->
            val sig = trackSignature(track.name, track.artist)
            val spId = track.spotifyTrackId?.removePrefix("spotify:track:")
            (sig != null && sig in seedSigs) ||
                (!spId.isNullOrBlank() && (spId in seedIds || "$SPOTIFY_PENDING_ID_PREFIX$spId" in seedIds))
        }
        if (unplayedTracks.isEmpty()) {
            return@withContext SpotifyInstantQueueOutcome.Unavailable("empty_unplayed", allowYoutubeFallback = false)
        }

        // Batch-check persistent disk match cache + local DB with 0 YouTube requests.
        val cachedIdsByIndex = mutableMapOf<Int, String>()
        unplayedTracks.forEachIndexed { idx, track ->
            val parsed = SpotifyParsedTrack(track.name, track.artist, track.durationMs)
            syncCoordinator.lookupCachedMatchId(parsed)?.let { cachedIdsByIndex[idx] = it }
        }
        val cachedSongsById = if (cachedIdsByIndex.isEmpty()) {
            emptyMap()
        } else {
            music.getSongsByIdsOnce(cachedIdsByIndex.values.distinct()).associateBy { it.id }
        }

        val entries = buildSpotifyQueueEntries(unplayedTracks, cachedIdsByIndex, cachedSongsById,
            allowCached = { !it.isExcluded(seedIds, seedIds, seedVideoIds, seedSigs) },
            pending = ::buildPendingSong,
        )
        if (entries.isEmpty()) {
            SpotifyInstantQueueOutcome.Unavailable("empty_entries", allowYoutubeFallback = false)
        } else {
            SpotifyInstantQueueOutcome.Ready(
                InstantSpotifyQueue(seeded.seedKey, seeded.spotifySeedTrackId, entries, seedIds + seedVideoIds),
            )
        }
    }

    /**
     * Resolves one pending Spotify track to a playable YouTube [Song], checking the persistent
     * disk match cache and network/IP-aware YouTube 403/429 cooldown first.
     */
    suspend fun resolveSingleTrack(
        track: MixTrack,
        excludeIds: Set<String> = emptySet(),
        excludeVideoIds: Set<String> = emptySet(),
        excludeSignatures: Set<String> = emptySet(),
        spacing: YoutubeSearchSpacing = YoutubeSearchSpacing.QUEUE_LOOKAHEAD,
    ): SingleTrackResolution = withContext(Dispatchers.IO) {
        val normalizedExcludes = excludeIds.mapTo(HashSet()) { it.removePrefix("youtube_") }
        val parsed = SpotifyParsedTrack(track.name, track.artist, track.durationMs)

        // 1. Check persistent disk match cache first (0 YouTube calls, 0ms delay).
        val cachedId = syncCoordinator.lookupCachedMatchId(parsed)
        if (cachedId != null) {
            val cachedSong = music.getSongsByIdsOnce(listOf(cachedId)).firstOrNull()
            if (cachedSong != null) {
                if (cachedSong.isExcluded(excludeIds, normalizedExcludes, excludeVideoIds, excludeSignatures)) {
                    return@withContext SingleTrackResolution.Unmatched
                }
                return@withContext SingleTrackResolution.Resolved(cachedSong.copy(isSpotifyRecommendation = true))
            }
        }

        val resolved = try {
            searchRecommendation(parsed, spacing = spacing) ?: return@withContext SingleTrackResolution.Unmatched
        } catch (e: CancellationException) {
            throw e
        } catch (_: SpotifySyncStopped) {
            return@withContext SingleTrackResolution.BlockedByYoutubeCooldown
        } catch (e: Exception) {
            Timber.d(e, "Spotify radio match unavailable")
            return@withContext SingleTrackResolution.Unmatched
        }
        if (resolved.isExcluded(excludeIds, normalizedExcludes, excludeVideoIds, excludeSignatures)) {
            return@withContext SingleTrackResolution.Unmatched
        }
        music.insertYoutubeSongs(listOf(resolved))
        // Batch disk writes so lookahead and taps stay fast and avoid repeated full-file rewrites.
        syncCoordinator.scheduleMatchCacheFlush()
        SingleTrackResolution.Resolved(resolved.copy(isSpotifyRecommendation = true))
    }

    private suspend fun searchRecommendation(
        track: SpotifyParsedTrack,
        spacing: YoutubeSearchSpacing = YoutubeSearchSpacing.QUEUE_LOOKAHEAD,
    ): Song? {
        val primaryQuery = "${SpotifyTrackMatcher.youTubeStyleTitle(track.title)} ${track.artist}".trim()
        val match = SpotifyTrackMatcher.best(track, syncCoordinator.search(primaryQuery, spacing = spacing))
            ?: run {
                // Only spend a fallback search when the user explicitly tapped this track.
                if (spacing != YoutubeSearchSpacing.USER_TAP) return@run null
                val fallbackQuery = SpotifyTrackMatcher.simpleQuery(track)
                if (fallbackQuery.isBlank() || fallbackQuery == primaryQuery) return@run null
                SpotifyTrackMatcher.best(track, syncCoordinator.search(fallbackQuery, spacing = YoutubeSearchSpacing.USER_TAP))
            }
            ?: return null
        val id = YouTubeIdUtils.toUnifiedYoutubeSongId(match.value.id).toString()
        syncCoordinator.putCachedMatchId(track, id)
        return match.value.toNativeSong()
    }

    private fun buildPendingSong(track: MixTrack, index: Int): Song {
        val uniqueSuffix = track.spotifyTrackId?.takeIf { it.isNotBlank() }
            ?: "${SpotifySeedKey.from(track.name, track.artist, track.durationMs)}_$index"
        val id = "$SPOTIFY_PENDING_ID_PREFIX$uniqueSuffix"
        return Song(
            id = id,
            title = track.name,
            artist = track.artist,
            artistId = -1L,
            album = "Spotify",
            albumId = -1L,
            path = "",
            contentUriString = "spotify_pending://$uniqueSuffix",
            albumArtUriString = track.imageUrl.takeIf { it.isNotBlank() },
            duration = track.durationMs.coerceAtLeast(0L),
            genre = "Spotify",
            mimeType = null,
            bitrate = null,
            sampleRate = null,
        )
    }

    suspend fun seedAndResolveInitialBatch(
        song: Song,
        trigger: SpotifySeedTrigger,
        filterCoverAndLofi: Boolean = true,
        filterKeywords: List<String> = ContentFilterUtils.DEFAULT_FILTER_KEYWORDS,
        activateSessionImmediately: Boolean = true,
        onBatchReady: (suspend (batch: List<Song>, isFirstBatch: Boolean) -> Unit)? = null,
    ): SpotifySeedInitialResult = withContext(Dispatchers.IO) {
        val seedingEnabled = preferences.seedingEnabled.first()
        val isConnected = preferences.isConnected.first()
        val isCooldownActive = preferences.spotifyRetryAt() > System.currentTimeMillis()
        val isLibrarySyncActive = spotify.librarySync.isLocked

        val outcome = policy.seed(
            title = song.title,
            artist = song.artist,
            durationMs = song.duration,
            trigger = trigger,
            seedingEnabled = seedingEnabled,
            isConnected = isConnected,
            isCooldownActive = isCooldownActive,
            isLibrarySyncActive = isLibrarySyncActive,
            remainingUpcoming = 0,
        ) {
            withTimeoutOrNull(SEED_TIMEOUT_MS) {
                spotify.seedMixWithId(song.title, song.artist, song.duration)
            }
        }

        val seeded = when (outcome) {
            is SpotifySeedFetchOutcome.Skipped -> {
                Timber.d("SpotifyQueueSeed: skipped (%s)", outcome.reason)
                return@withContext SpotifySeedInitialResult(
                    seeded = false,
                    songs = emptyList(),
                    session = null,
                    blockedByYoutubeCooldown = false,
                )
            }
            is SpotifySeedFetchOutcome.Seeded -> outcome.entry
        }

        val filteredTracks = filterCandidates(
            seedTitle = song.title,
            seedArtist = song.artist,
            rawTracks = seeded.tracks,
            filterCoverAndLofi = filterCoverAndLofi,
            filterKeywords = filterKeywords,
        )
        if (filteredTracks.isEmpty()) {
            return@withContext SpotifySeedInitialResult(
                seeded = true,
                songs = emptyList(),
                session = null,
                blockedByYoutubeCooldown = false,
            )
        }

        val excludeIds = mutableSetOf(song.id, song.id.removePrefix("youtube_"))
        val excludeVideoIds = listOfNotNull(song.youtubeId, YouTubeIdUtils.extractVideoId(song.id))
            .filter { it.isNotBlank() }
            .toMutableSet()
        val excludeSignatures = listOfNotNull(trackSignature(song.title, song.artist)).toMutableSet()

        val allResolved = mutableListOf<Song>()
        var cursor = 0
        var blocked = false
        var firstBatchEmitted = false

        while (allResolved.size < TARGET_UPCOMING_COUNT && cursor < filteredTracks.size) {
            val remainingTarget = TARGET_UPCOMING_COUNT - allResolved.size
            val chunkSize = if (onBatchReady != null) minOf(PROGRESSIVE_CHUNK_SIZE, remainingTarget) else remainingTarget
            val slice = filteredTracks.subList(cursor, filteredTracks.size)
            val chunk = resolveBatchInternal(
                candidates = slice,
                batchSize = chunkSize,
                excludeIds = excludeIds,
                excludeVideoIds = excludeVideoIds,
                excludeSignatures = excludeSignatures,
            )
            cursor += chunk.consumedCount
            if (chunk.songs.isNotEmpty()) {
                music.insertYoutubeSongs(chunk.songs)
                for (resolvedSong in chunk.songs) {
                    excludeIds.add(resolvedSong.id)
                    excludeIds.add(resolvedSong.id.removePrefix("youtube_"))
                    val vid = resolvedSong.youtubeId ?: YouTubeIdUtils.extractVideoId(resolvedSong.id)
                    if (vid.isNotBlank()) excludeVideoIds.add(vid)
                    trackSignature(resolvedSong.title, resolvedSong.artist)?.let(excludeSignatures::add)
                }
                allResolved.addAll(chunk.songs)
                if (onBatchReady != null) {
                    onBatchReady(chunk.songs, !firstBatchEmitted)
                    firstBatchEmitted = true
                }
            }
            if (chunk.blockedByYoutubeCooldown) {
                blocked = true
                break
            }
            if (chunk.consumedCount == 0 || (chunk.songs.isEmpty() && cursor >= filteredTracks.size)) {
                break
            }
        }

        val remaining = if (blocked || allResolved.isEmpty() || cursor >= filteredTracks.size) {
            emptyList()
        } else {
            filteredTracks.drop(cursor)
        }

        val session = if (remaining.isNotEmpty()) {
            SpotifySeedSession(
                seedKey = seeded.seedKey,
                spotifySeedTrackId = seeded.spotifySeedTrackId,
                pendingTracks = remaining,
            )
        } else {
            null
        }

        if (activateSessionImmediately) {
            activateSession(session)
        }

        SpotifySeedInitialResult(
            seeded = true,
            songs = allResolved,
            session = session,
            blockedByYoutubeCooldown = blocked,
        )
    }

    suspend fun resolveNextBatchForRefill(
        seedTitle: String,
        seedArtist: String,
        seedDurationMs: Long,
        remainingUpcoming: Int,
        excludeIds: Set<String>,
        excludeVideoIds: Set<String>,
        excludeSignatures: Set<String>,
        filterCoverAndLofi: Boolean,
        filterKeywords: List<String>,
        isStillValid: suspend () -> Boolean,
    ): List<Song> = when (
        val outcome = resolveNextBatchForRefillDetailed(
            seedTitle = seedTitle,
            seedArtist = seedArtist,
            seedDurationMs = seedDurationMs,
            remainingUpcoming = remainingUpcoming,
            excludeIds = excludeIds,
            excludeVideoIds = excludeVideoIds,
            excludeSignatures = excludeSignatures,
            filterCoverAndLofi = filterCoverAndLofi,
            filterKeywords = filterKeywords,
            isStillValid = isStillValid,
        )
    ) {
        is SpotifyRefillOutcome.Appended -> outcome.songs
        is SpotifyRefillOutcome.Deferred, is SpotifyRefillOutcome.Unavailable -> emptyList()
    }

    suspend fun resolveNextBatchForRefillDetailed(
        seedTitle: String,
        seedArtist: String,
        seedDurationMs: Long,
        remainingUpcoming: Int,
        excludeIds: Set<String>,
        excludeVideoIds: Set<String>,
        excludeSignatures: Set<String>,
        filterCoverAndLofi: Boolean,
        filterKeywords: List<String>,
        isCurrentItemSpotifyRecommendation: Boolean = true,
        isStillValid: suspend () -> Boolean,
    ): SpotifyRefillOutcome = withContext(Dispatchers.IO) {
        if (remainingUpcoming > REFILL_TRIGGER_REMAINING) {
            return@withContext SpotifyRefillOutcome.Deferred("queue_not_low")
        }
        // Publish a playable batch quickly. The timeline listener requests the next one if needed.
        val neededCount = minOf(REFILL_BATCH_SIZE, REFILL_TARGET_UPCOMING - remainingUpcoming).coerceAtLeast(1)
        val seedingEnabled = preferences.seedingEnabled.first()
        val isConnected = preferences.isConnected.first()
        if (!seedingEnabled || !isConnected) {
            clearActiveSession()
            return@withContext SpotifyRefillOutcome.Unavailable("disabled_or_disconnected", allowYoutubeFallback = true)
        }

        if (!sessionResolveMutex.tryLock()) {
            return@withContext SpotifyRefillOutcome.Deferred("session_busy", SESSION_BUSY_RETRY_MS)
        }
        val normalizedExcludeSignatures = excludeSignatures.mapNotNullTo(HashSet(), ::normalizeIncomingSignature)
        try {
            // 1. Drain the already-fetched Spotify session lazily (0 Spotify requests).
            if (hasInstantQueue()) {
                return@withContext SpotifyRefillOutcome.Deferred("instant_queue")
            }
            if (!isStillValid()) {
                return@withContext SpotifyRefillOutcome.Deferred("stale_or_instant", STALE_RETRY_MS)
            }
            val requestedSeedKey = if (seedTitle.isNotBlank()) {
                SpotifySeedKey.from(seedTitle, seedArtist, seedDurationMs)
            } else {
                ""
            }
            val (pendingSession, pendingSnapshot) = synchronized(sessionLock) {
                val existing = activeSession
                // If the user switched onto a non-Spotify track that does not match the active
                // session's seed, drop the stale session so refills follow the current playing song.
                if (existing != null && !isCurrentItemSpotifyRecommendation &&
                    requestedSeedKey.isNotBlank() &&
                    !seedKeysReferToSameTrack(existing.seedKey, requestedSeedKey)
                ) {
                    activeSession = null
                    null to emptyList()
                } else {
                    existing to existing?.pendingTracks?.toList().orEmpty()
                }
            }

            if (pendingSnapshot.isNotEmpty()) {
                val filteredPending = pendingSnapshot.filterNot { track ->
                    val sig = trackSignature(track.name, track.artist)
                    val spId = track.spotifyTrackId?.removePrefix("spotify:track:")
                    (sig != null && sig in normalizedExcludeSignatures) ||
                        (!spId.isNullOrBlank() && (spId in excludeIds || "$SPOTIFY_PENDING_ID_PREFIX$spId" in excludeIds))
                }
                if (filteredPending.isEmpty()) {
                    // Every remaining track in this session was already played/excluded — clear it
                    // instead of getting stuck retrying the same stale session forever.
                    synchronized(sessionLock) {
                        if (activeSession === pendingSession) activeSession = null
                    }
                } else {
                    val resolution = resolveBatchInternal(
                        candidates = filteredPending,
                        batchSize = neededCount,
                        excludeIds = excludeIds,
                        excludeVideoIds = excludeVideoIds,
                        excludeSignatures = normalizedExcludeSignatures,
                    )
                    if (hasInstantQueue()) {
                        return@withContext SpotifyRefillOutcome.Deferred("instant_queue")
                    }
                    if (!isStillValid()) {
                        return@withContext SpotifyRefillOutcome.Deferred("stale_or_instant", STALE_RETRY_MS)
                    }
                    val consumedTracks = pendingSnapshot.take(
                        pendingSnapshot.size.coerceAtMost(
                            countConsumedRawTracks(pendingSnapshot, normalizedExcludeSignatures, excludeIds, resolution.consumedCount),
                        ),
                    )
                    synchronized(sessionLock) {
                        val session = activeSession
                        if (session !== pendingSession) {
                            return@withContext SpotifyRefillOutcome.Deferred("session_replaced")
                        }
                        if (session != null) {
                            repeat(consumedTracks.size) {
                                if (session.pendingTracks.isNotEmpty()) session.pendingTracks.removeFirst()
                            }
                            if (resolution.blockedByYoutubeCooldown || session.pendingTracks.isEmpty()) {
                                activeSession = null
                            }
                        }
                    }
                    if (resolution.songs.isNotEmpty()) {
                        music.insertYoutubeSongs(resolution.songs)
                        return@withContext SpotifyRefillOutcome.Appended(resolution.songs)
                    }
                    if (resolution.blockedByYoutubeCooldown) {
                        return@withContext SpotifyRefillOutcome.Unavailable("youtube_cooldown")
                    }
                }
            }

            // 2. Active session exhausted: fetch at most one new Spotify seed session after debounce.
            if (seedTitle.isBlank()) return@withContext SpotifyRefillOutcome.Unavailable("blank_title")
            val isCooldownActive = preferences.spotifyRetryAt() > System.currentTimeMillis()
            if (isCooldownActive) {
                return@withContext SpotifyRefillOutcome.Unavailable(
                    reason = "spotify_cooldown",
                    allowYoutubeFallback = lastSpotifySeedHttp4xxCode == 429,
                )
            }
            val isLibrarySyncActive = spotify.librarySync.isLocked
            if (isLibrarySyncActive) return@withContext SpotifyRefillOutcome.Unavailable("library_sync_active")
            val cachedHit = policy.getCached(seedTitle, seedArtist, seedDurationMs) != null
            if (!cachedHit) {
                val waitMs = policy.remainingRemoteSpacingMs(SpotifySeedTrigger.QUEUE_REFILL)
                if (waitMs > 0L) {
                    return@withContext SpotifyRefillOutcome.Deferred("min_spacing", waitMs)
                }
                if (!policy.canAttempt(
                        title = seedTitle,
                        artist = seedArtist,
                        durationMs = seedDurationMs,
                        trigger = SpotifySeedTrigger.QUEUE_REFILL,
                        seedingEnabled = seedingEnabled,
                        isConnected = isConnected,
                        isCooldownActive = false,
                        isLibrarySyncActive = false,
                        remainingUpcoming = remainingUpcoming,
                    )
                ) {
                    return@withContext SpotifyRefillOutcome.Unavailable("policy_blocked")
                }
                if (remainingUpcoming > URGENT_REFILL_REMAINING) {
                    delay(REFILL_DEBOUNCE_MS)
                    if (hasInstantQueue()) return@withContext SpotifyRefillOutcome.Deferred("instant_queue")
                    if (!isStillValid()) return@withContext SpotifyRefillOutcome.Deferred("stale_after_debounce", STALE_RETRY_MS)
                }
            }

            val outcome = policy.seed(
                title = seedTitle,
                artist = seedArtist,
                durationMs = seedDurationMs,
                trigger = SpotifySeedTrigger.QUEUE_REFILL,
                seedingEnabled = preferences.seedingEnabled.first(),
                isConnected = preferences.isConnected.first(),
                isCooldownActive = preferences.spotifyRetryAt() > System.currentTimeMillis(),
                isLibrarySyncActive = spotify.librarySync.isLocked,
                remainingUpcoming = remainingUpcoming,
            ) {
                withTimeoutOrNull(SEED_TIMEOUT_MS) {
                    spotify.seedMixWithId(seedTitle, seedArtist, seedDurationMs)
                }
            }

            val seeded = when (outcome) {
                is SpotifySeedFetchOutcome.Skipped -> {
                    return@withContext when (outcome.reason) {
                        "in_flight" -> SpotifyRefillOutcome.Deferred("in_flight", SESSION_BUSY_RETRY_MS)
                        "min_spacing" -> SpotifyRefillOutcome.Deferred(
                            "min_spacing",
                            policy.remainingRemoteSpacingMs(SpotifySeedTrigger.QUEUE_REFILL).coerceAtLeast(MIN_SPACING_WAIT_MS),
                        )
                        else -> SpotifyRefillOutcome.Unavailable(
                            reason = outcome.reason,
                            allowYoutubeFallback = shouldAllowYoutubeFallback(outcome),
                        )
                    }
                }
                is SpotifySeedFetchOutcome.Seeded -> {
                    lastSpotifySeedHttp4xxCode = null
                    outcome.entry
                }
            }

            if (hasInstantQueue()) return@withContext SpotifyRefillOutcome.Deferred("instant_queue")
            if (!isStillValid()) {
                val retryMs = policy.remainingRemoteSpacingMs(SpotifySeedTrigger.QUEUE_REFILL)
                    .coerceAtLeast(STALE_RETRY_MS)
                return@withContext SpotifyRefillOutcome.Deferred("stale_after_seed", retryMs)
            }

            val filtered = filterCandidates(
                seedTitle = seedTitle,
                seedArtist = seedArtist,
                rawTracks = seeded.tracks,
                filterCoverAndLofi = filterCoverAndLofi,
                filterKeywords = filterKeywords,
            ).filterNot { track ->
                val sig = trackSignature(track.name, track.artist)
                val spId = track.spotifyTrackId?.removePrefix("spotify:track:")
                (sig != null && sig in normalizedExcludeSignatures) ||
                    (!spId.isNullOrBlank() && (spId in excludeIds || "$SPOTIFY_PENDING_ID_PREFIX$spId" in excludeIds))
            }
            if (filtered.isEmpty()) return@withContext SpotifyRefillOutcome.Unavailable("empty_filtered")

            val resolution = resolveBatchInternal(
                candidates = filtered,
                batchSize = neededCount,
                excludeIds = excludeIds,
                excludeVideoIds = excludeVideoIds,
                excludeSignatures = normalizedExcludeSignatures,
            )
            if (hasInstantQueue()) {
                return@withContext SpotifyRefillOutcome.Deferred("instant_queue")
            }
            if (!isStillValid()) {
                return@withContext SpotifyRefillOutcome.Deferred("stale_after_resolve", STALE_RETRY_MS)
            }
            if (resolution.songs.isNotEmpty()) {
                music.insertYoutubeSongs(resolution.songs)
                if (hasInstantQueue()) {
                    return@withContext SpotifyRefillOutcome.Deferred("instant_queue")
                }
                if (!isStillValid()) {
                    return@withContext SpotifyRefillOutcome.Deferred("stale_after_insert", STALE_RETRY_MS)
                }
                val remaining = filtered.drop(resolution.consumedCount)
                if (!resolution.blockedByYoutubeCooldown && remaining.isNotEmpty()) {
                    activateSession(
                        SpotifySeedSession(
                            seedKey = seeded.seedKey,
                            spotifySeedTrackId = seeded.spotifySeedTrackId,
                            pendingTracks = remaining,
                        ),
                    )
                }
                SpotifyRefillOutcome.Appended(resolution.songs)
            } else if (resolution.blockedByYoutubeCooldown) {
                SpotifyRefillOutcome.Unavailable("youtube_cooldown")
            } else {
                SpotifyRefillOutcome.Unavailable("no_matches")
            }
        } finally {
            sessionResolveMutex.unlock()
        }
    }

    private suspend fun resolveBatchInternal(
        candidates: List<MixTrack>,
        batchSize: Int,
        excludeIds: Set<String>,
        excludeVideoIds: Set<String>,
        excludeSignatures: Set<String>,
    ): SeedBatchResolution {
        val normalizedExcludes = excludeIds.mapTo(HashSet()) { it.removePrefix("youtube_") }
        val cachedIds = candidates.associateWith { track ->
            syncCoordinator.lookupCachedMatchId(SpotifyParsedTrack(track.name, track.artist, track.durationMs))
        }
        val ids = cachedIds.values.filterNotNull().distinct()
        val cached = if (ids.isEmpty()) emptyMap() else music.getSongsByIdsOnce(ids).associateBy { it.id }
        try {
            return resolveSeedBatchSequentially(
                tracks = candidates,
                batchSize = batchSize,
                maxSearchAttempts = batchSize + MAX_EXTRA_SEARCH_ATTEMPTS,
                delayMs = 0, // The shared search mutex enforces spacing.
                isYoutubeCooldownBlocked = {
                    syncCoordinator.isYoutubeSearchPaused()
                },
                lookupCached = { track -> cachedIds[track]?.let(cached::get) },
                accept = { !it.isExcluded(excludeIds, normalizedExcludes, excludeVideoIds, excludeSignatures) },
                searchYoutube = { track ->
                    searchRecommendation(SpotifyParsedTrack(track.name, track.artist, track.durationMs))
                },
                onYoutubeBlocked = { code, retryAfterHeader ->
                    val mins = syncCoordinator.recordYoutubeSearchBlock(code, retryAfterHeader)
                    Timber.w("SpotifyQueueSeed: YouTube search blocked (HTTP %d), paused for %d min", code, mins)
                },
                onMatched = { _, _ -> },
            )
        } finally {
            syncCoordinator.flushMatchCache()
        }
    }

    private fun countConsumedRawTracks(
        rawTracks: List<MixTrack>,
        excludeSignatures: Set<String>,
        excludeIds: Set<String>,
        consumedFiltered: Int,
    ): Int {
        if (consumedFiltered <= 0) return 0
        var seenFiltered = 0
        for ((idx, track) in rawTracks.withIndex()) {
            val sig = trackSignature(track.name, track.artist)
            val spId = track.spotifyTrackId?.removePrefix("spotify:track:")
            if ((sig != null && sig in excludeSignatures) ||
                (!spId.isNullOrBlank() && (spId in excludeIds || "$SPOTIFY_PENDING_ID_PREFIX$spId" in excludeIds))
            ) continue
            seenFiltered++
            if (seenFiltered >= consumedFiltered) return idx + 1
        }
        return rawTracks.size
    }

    private fun Song.isExcluded(
        excludeIds: Set<String>,
        normalizedExcludeIds: Set<String>,
        excludeVideoIds: Set<String>,
        excludeSignatures: Set<String>,
    ): Boolean {
        val cleanId = id.removePrefix("youtube_")
        val vid = youtubeId ?: YouTubeIdUtils.extractVideoId(id).takeIf { it.isNotBlank() }
        val sig = trackSignature(title, artist)
        val normalizedSigs = excludeSignatures.mapNotNullTo(HashSet(), ::normalizeIncomingSignature)
        return isDisliked || id in excludeIds ||
            (vid != null && YouTubeIdUtils.toUnifiedYoutubeSongId(vid).toString() in excludeIds) ||
            cleanId in normalizedExcludeIds ||
            (vid != null && vid in excludeVideoIds) ||
            (sig != null && (sig in excludeSignatures || sig in normalizedSigs))
    }

    private fun filterCandidates(
        seedTitle: String,
        seedArtist: String,
        rawTracks: List<MixTrack>,
        filterCoverAndLofi: Boolean,
        filterKeywords: List<String>,
        randomizeOrder: Boolean = false,
        random: kotlin.random.Random = kotlin.random.Random.Default,
    ): List<MixTrack> {
        val seedSig = trackSignature(seedTitle, seedArtist)
        val seedPrimaryArtist = primaryArtistKey(seedArtist)
        val artistCounts = mutableMapOf<String, Int>()
        if (seedPrimaryArtist.isNotBlank()) artistCounts[seedPrimaryArtist] = 1
        val seenSigs = hashSetOf<String>()
        val seenSpotifyIds = hashSetOf<String>()
        if (seedSig != null) seenSigs.add(seedSig)

        val out = mutableListOf<MixTrack>()
        for (track in rawTracks) {
            val name = track.name.trim()
            val artist = track.artist.trim()
            if (name.isBlank() || artist.isBlank()) continue
            val id = track.spotifyTrackId?.removePrefix("spotify:track:")
            if (!id.isNullOrBlank() && !seenSpotifyIds.add(id)) continue
            val sig = trackSignature(name, artist) ?: continue
            if (!seenSigs.add(sig)) continue
            val artistKey = primaryArtistKey(artist)
            val count = if (artistKey.isNotBlank()) artistCounts[artistKey] ?: 0 else 0
            if (artistKey.isNotBlank() && count >= MAX_TRACKS_PER_ARTIST) continue
            if (filterCoverAndLofi && ContentFilterUtils.isCoverOrLofi(name, artist, filterKeywords = filterKeywords)) {
                continue
            }
            if (artistKey.isNotBlank()) artistCounts[artistKey] = count + 1
            out.add(track)
        }
        return orderSpotifyCandidates(
            seedArtist = seedArtist,
            tracks = out,
            primaryArtistOf = ::primaryArtistKey,
            randomizeOrder = randomizeOrder,
            random = random,
        )
    }

    private fun primaryArtistKey(artist: String): String =
        com.unshoo.pixelmusic.data.remote.youtube.AutoQueueManager.primaryArtistKey(artist)

    private fun trackSignature(title: String, artist: String): String? =
        com.unshoo.pixelmusic.data.remote.youtube.AutoQueueManager.normalizedQueueTrackSignature(title, artist)

    private fun normalizeIncomingSignature(raw: String): String? =
        com.unshoo.pixelmusic.data.remote.youtube.AutoQueueManager.normalizeSignatureEntry(raw)

    private companion object {
        const val SEED_CACHE_FILE = "spotify_seed_mix_cache.json"
        const val SEED_TIMEOUT_MS = 8_000L
        const val EXPLICIT_SPACING_MS = 2_000L
        const val REFILL_SPACING_MS = 3_000L
        const val IN_FLIGHT_RETRY_MS = 450L
        const val SESSION_BUSY_RETRY_MS = 800L
        const val STALE_RETRY_MS = 350L
        const val MIN_SPACING_WAIT_MS = 250L
        const val TARGET_UPCOMING_COUNT = 30
        const val PROGRESSIVE_CHUNK_SIZE = 5
        const val REFILL_TRIGGER_REMAINING = 10
        const val REFILL_TARGET_UPCOMING = 12
        const val URGENT_REFILL_REMAINING = 2
        const val REFILL_BATCH_SIZE = 4
        const val MAX_EXTRA_SEARCH_ATTEMPTS = 4
        const val REFILL_DEBOUNCE_MS = 200L
        const val MAX_TRACKS_PER_ARTIST = 3
    }
}
