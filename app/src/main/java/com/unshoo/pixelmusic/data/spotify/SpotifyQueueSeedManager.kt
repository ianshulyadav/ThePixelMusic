package com.unshoo.pixelmusic.data.spotify

import android.content.Context
import com.unshoo.pixelmusic.data.listenbrainz.MixTrack
import com.unshoo.pixelmusic.data.model.Song
import com.unshoo.pixelmusic.data.playlist.SpotifyCandidate
import com.unshoo.pixelmusic.data.playlist.SpotifyParsedTrack
import com.unshoo.pixelmusic.data.playlist.SpotifyTrackMatcher
import com.unshoo.pixelmusic.data.remote.youtube.toNativeSong
import com.unshoo.pixelmusic.data.repository.MusicRepository
import com.unshoo.pixelmusic.utils.ContentFilterUtils
import com.unshoo.pixelmusic.utils.YouTubeIdUtils
import dagger.hilt.android.qualifiers.ApplicationContext
import io.ktor.client.plugins.ClientRequestException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import timber.log.Timber
import unshoo.ianshulyadav.pixelmusic.innertube.YouTube
import unshoo.ianshulyadav.pixelmusic.innertube.models.SongItem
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
)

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
            refillMaxRemaining = REFILL_TRIGGER_REMAINING,
            diskStore = FileSpotifySeedDiskStore(File(appContext.cacheDir, SEED_CACHE_FILE)),
        )
    }
    private val sessionLock = Any()
    private val sessionResolveMutex = Mutex()
    private val hasInstantQueue = AtomicBoolean(false)
    private var activeSession: ActiveSession? = null

    private class ActiveSession(
        val seedKey: String,
        val spotifySeedTrackId: String,
        val pendingTracks: ArrayDeque<MixTrack>,
        val seenSignatures: MutableSet<String>,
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
                    seenSignatures = mutableSetOf(),
                )
            }
        }
    }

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
    ): InstantSpotifyQueue? = withContext(Dispatchers.IO) {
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
                return@withContext null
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
        if (filteredTracks.isEmpty()) return@withContext null

        val seedIds = setOf(song.id, song.id.removePrefix("youtube_"))
        val seedVideoIds = listOfNotNull(song.youtubeId, YouTubeIdUtils.extractVideoId(song.id))
            .filter { it.isNotBlank() }
            .toSet()
        val seedSigs = setOfNotNull(trackSignature(song.title, song.artist))

        // Batch-check persistent disk match cache + local DB with 0 YouTube requests.
        val cachedIdsByIndex = mutableMapOf<Int, String>()
        filteredTracks.forEachIndexed { idx, track ->
            val parsed = SpotifyParsedTrack(track.name, track.artist, track.durationMs)
            syncCoordinator.lookupCachedMatchId(parsed)?.let { cachedIdsByIndex[idx] = it }
        }
        val cachedSongsById = if (cachedIdsByIndex.isEmpty()) {
            emptyMap()
        } else {
            music.getSongsByIdsOnce(cachedIdsByIndex.values.distinct()).associateBy { it.id }
        }

        val entries = mutableListOf<InstantSpotifyQueueEntry>()
        val seenDisplayIds = hashSetOf<String>()
        filteredTracks.forEachIndexed { idx, track ->
            val cachedSong = cachedIdsByIndex[idx]?.let { cachedSongsById[it] }
                ?.takeUnless { it.isExcluded(seedIds, seedIds, seedVideoIds, seedSigs) }
            if (cachedSong != null && seenDisplayIds.add(cachedSong.id)) {
                entries.add(InstantSpotifyQueueEntry(cachedSong, track, isResolved = true))
            } else {
                val pending = buildPendingSong(track, idx)
                if (seenDisplayIds.add(pending.id)) {
                    entries.add(InstantSpotifyQueueEntry(pending, track, isResolved = false))
                }
            }
        }

        if (entries.isEmpty()) null else InstantSpotifyQueue(seeded.seedKey, seeded.spotifySeedTrackId, entries)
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
        applyDelay: Boolean = true,
    ): SingleTrackResolution = withContext(Dispatchers.IO) {
        val normalizedExcludes = excludeIds.mapTo(HashSet()) { it.removePrefix("youtube_") }
        val parsed = SpotifyParsedTrack(track.name, track.artist, track.durationMs)

        // 1. Check persistent disk match cache first (0 YouTube calls, 0ms delay).
        val cachedId = syncCoordinator.lookupCachedMatchId(parsed)
        if (cachedId != null) {
            val cachedSong = music.getSongsByIdsOnce(listOf(cachedId)).firstOrNull()
            if (cachedSong != null && !cachedSong.isExcluded(excludeIds, normalizedExcludes, excludeVideoIds, excludeSignatures)) {
                return@withContext SingleTrackResolution.Resolved(cachedSong)
            }
        }

        // 2. Check shared YouTube 403/429 cooldown.
        if (syncCoordinator.checkYoutubeSearchCooldown(forceCheck = false) is YoutubeCooldownDecision.Blocked) {
            return@withContext SingleTrackResolution.BlockedByYoutubeCooldown
        }

        if (applyDelay) {
            delay(SEARCH_DELAY_MS)
            if (syncCoordinator.checkYoutubeSearchCooldown(forceCheck = false) is YoutubeCooldownDecision.Blocked) {
                return@withContext SingleTrackResolution.BlockedByYoutubeCooldown
            }
        }

        // 3. Single paced exactQuery=true YouTube search.
        val query = "${SpotifyTrackMatcher.youTubeStyleTitle(track.name)} ${track.artist}".trim()
        val result = try {
            YouTube.search(
                query,
                YouTube.SearchFilter.FILTER_SONG,
                exactQuery = true,
            ).getOrThrow()
        } catch (e: CancellationException) {
            throw e
        } catch (e: ClientRequestException) {
            val code = e.response.status.value
            if (code == 403 || code == 429) {
                val mins = syncCoordinator.recordYoutubeSearchBlock(code, e.response.headers["Retry-After"])
                Timber.w("SpotifyQueueSeed: YouTube search blocked (HTTP %d), paused for %d min", code, mins)
                return@withContext SingleTrackResolution.BlockedByYoutubeCooldown
            }
            return@withContext SingleTrackResolution.Unmatched
        } catch (_: Exception) {
            return@withContext SingleTrackResolution.Unmatched
        }

        val items = result.items.filterIsInstance<SongItem>().map {
            SpotifyCandidate(it.id, it.title, it.artists.map { artist -> artist.name }, it.duration, it)
        }
        val match = SpotifyTrackMatcher.best(parsed, items) ?: return@withContext SingleTrackResolution.Unmatched
        val native = match.value.toNativeSong()
        val album = native.album.takeIf { it.isNotBlank() && it != "YouTube Music" } ?: "YouTube Music"
        val resolvedSong = native.copy(album = album)
        val unifiedId = YouTubeIdUtils.toUnifiedYoutubeSongId(match.value.id).toString()
        syncCoordinator.putCachedMatchId(parsed, unifiedId)
        syncCoordinator.flushMatchCache()
        music.insertYoutubeSongs(listOf(resolvedSong))

        if (resolvedSong.isExcluded(excludeIds, normalizedExcludes, excludeVideoIds, excludeSignatures)) {
            SingleTrackResolution.Unmatched
        } else {
            SingleTrackResolution.Resolved(resolvedSong)
        }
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
    ): List<Song> = withContext(Dispatchers.IO) {
        if (remainingUpcoming > REFILL_TRIGGER_REMAINING) {
            return@withContext emptyList()
        }
        val neededCount = (TARGET_UPCOMING_COUNT - remainingUpcoming).coerceIn(1, TARGET_UPCOMING_COUNT)
        val seedingEnabled = preferences.seedingEnabled.first()
        val isConnected = preferences.isConnected.first()
        if (!seedingEnabled || !isConnected) {
            clearActiveSession()
            return@withContext emptyList()
        }

        if (!sessionResolveMutex.tryLock()) return@withContext emptyList()
        try {
            // 1. Drain the already-fetched Spotify session lazily (0 Spotify requests).
            val pendingSnapshot = synchronized(sessionLock) {
                val session = activeSession ?: return@synchronized emptyList()
                if (session.pendingTracks.isEmpty()) {
                    activeSession = null
                    return@synchronized emptyList()
                }
                session.pendingTracks.toList()
            }

            if (pendingSnapshot.isNotEmpty()) {
                val resolution = resolveBatchInternal(
                    candidates = pendingSnapshot.filterNot { track ->
                        val sig = trackSignature(track.name, track.artist)
                        sig != null && sig in excludeSignatures
                    },
                    batchSize = neededCount,
                    excludeIds = excludeIds,
                    excludeVideoIds = excludeVideoIds,
                    excludeSignatures = excludeSignatures,
                )
                val consumedTracks = pendingSnapshot.take(
                    pendingSnapshot.size.coerceAtMost(
                        countConsumedRawTracks(pendingSnapshot, excludeSignatures, resolution.consumedCount),
                    ),
                )
                synchronized(sessionLock) {
                    val session = activeSession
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
                    return@withContext resolution.songs
                }
                if (resolution.blockedByYoutubeCooldown) {
                    clearActiveSession()
                    return@withContext emptyList()
                }
            }

            // 2. Active session exhausted: fetch at most one new Spotify seed session after debounce.
            if (seedTitle.isBlank()) return@withContext emptyList()
            val isCooldownActive = preferences.spotifyRetryAt() > System.currentTimeMillis()
            val isLibrarySyncActive = spotify.librarySync.isLocked
            if (!policy.canAttempt(
                    title = seedTitle,
                    artist = seedArtist,
                    durationMs = seedDurationMs,
                    trigger = SpotifySeedTrigger.QUEUE_REFILL,
                    seedingEnabled = seedingEnabled,
                    isConnected = isConnected,
                    isCooldownActive = isCooldownActive,
                    isLibrarySyncActive = isLibrarySyncActive,
                    remainingUpcoming = remainingUpcoming,
                )
            ) {
                return@withContext emptyList()
            }

            // Skip debounce wait if already cached (0 Spotify requests).
            val cachedHit = policy.getCached(seedTitle, seedArtist, seedDurationMs) != null
            if (!cachedHit) {
                delay(REFILL_DEBOUNCE_MS)
                if (!isStillValid()) return@withContext emptyList()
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
                is SpotifySeedFetchOutcome.Skipped -> return@withContext emptyList()
                is SpotifySeedFetchOutcome.Seeded -> outcome.entry
            }

            if (!isStillValid()) return@withContext emptyList()

            val filtered = filterCandidates(
                seedTitle = seedTitle,
                seedArtist = seedArtist,
                rawTracks = seeded.tracks,
                filterCoverAndLofi = filterCoverAndLofi,
                filterKeywords = filterKeywords,
            ).filterNot { track ->
                val sig = trackSignature(track.name, track.artist)
                sig != null && sig in excludeSignatures
            }
            if (filtered.isEmpty()) return@withContext emptyList()

            val resolution = resolveBatchInternal(
                candidates = filtered,
                batchSize = neededCount,
                excludeIds = excludeIds,
                excludeVideoIds = excludeVideoIds,
                excludeSignatures = excludeSignatures,
            )
            if (resolution.songs.isNotEmpty()) {
                music.insertYoutubeSongs(resolution.songs)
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
            } else {
                clearActiveSession()
            }
            resolution.songs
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
        try {
            return resolveSeedBatchSequentially(
                tracks = candidates,
                batchSize = batchSize,
                maxSearchAttempts = batchSize + MAX_EXTRA_SEARCH_ATTEMPTS,
                delayMs = SEARCH_DELAY_MS,
                isYoutubeCooldownBlocked = {
                    syncCoordinator.checkYoutubeSearchCooldown(forceCheck = false) is YoutubeCooldownDecision.Blocked
                },
                lookupCached = { track ->
                    val parsed = SpotifyParsedTrack(track.name, track.artist, track.durationMs)
                    val cachedId = syncCoordinator.lookupCachedMatchId(parsed) ?: return@resolveSeedBatchSequentially null
                    val song = music.getSongsByIdsOnce(listOf(cachedId)).firstOrNull()
                        ?: return@resolveSeedBatchSequentially null
                    song.takeUnless { it.isExcluded(excludeIds, normalizedExcludes, excludeVideoIds, excludeSignatures) }
                },
                searchYoutube = { track ->
                    val parsed = SpotifyParsedTrack(track.name, track.artist, track.durationMs)
                    val query = "${SpotifyTrackMatcher.youTubeStyleTitle(track.name)} ${track.artist}".trim()
                    val result = try {
                        YouTube.search(
                            query,
                            YouTube.SearchFilter.FILTER_SONG,
                            exactQuery = true,
                        ).getOrThrow()
                    } catch (e: ClientRequestException) {
                        val code = e.response.status.value
                        if (code == 403 || code == 429) {
                            throw YoutubeSearchBlockedException(code, e.response.headers["Retry-After"])
                        }
                        throw e
                    }
                    val items = result.items.filterIsInstance<SongItem>().map {
                        SpotifyCandidate(it.id, it.title, it.artists.map { artist -> artist.name }, it.duration, it)
                    }
                    val match = SpotifyTrackMatcher.best(parsed, items) ?: return@resolveSeedBatchSequentially null
                    val native = match.value.toNativeSong()
                    val album = native.album.takeIf { it.isNotBlank() && it != "YouTube Music" } ?: "YouTube Music"
                    val resolvedSong = native.copy(album = album)
                    val unifiedId = YouTubeIdUtils.toUnifiedYoutubeSongId(match.value.id).toString()
                    syncCoordinator.putCachedMatchId(parsed, unifiedId)
                    resolvedSong.takeUnless { it.isExcluded(excludeIds, normalizedExcludes, excludeVideoIds, excludeSignatures) }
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
        consumedFiltered: Int,
    ): Int {
        if (consumedFiltered <= 0) return 0
        var seenFiltered = 0
        for ((idx, track) in rawTracks.withIndex()) {
            val sig = trackSignature(track.name, track.artist)
            if (sig != null && sig in excludeSignatures) continue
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
        return id in excludeIds ||
            cleanId in normalizedExcludeIds ||
            (vid != null && vid in excludeVideoIds) ||
            (sig != null && sig in excludeSignatures)
    }

    private fun filterCandidates(
        seedTitle: String,
        seedArtist: String,
        rawTracks: List<MixTrack>,
        filterCoverAndLofi: Boolean,
        filterKeywords: List<String>,
    ): List<MixTrack> {
        val seedSig = trackSignature(seedTitle, seedArtist)
        val seedArtistNorm = seedArtist.trim().lowercase()
        val artistCounts = mutableMapOf<String, Int>()
        if (seedArtistNorm.isNotBlank()) artistCounts[seedArtistNorm] = 1
        val seenSigs = hashSetOf<String>()
        if (seedSig != null) seenSigs.add(seedSig)

        val out = mutableListOf<MixTrack>()
        for (track in rawTracks) {
            val name = track.name.trim()
            val artist = track.artist.trim()
            if (name.isBlank() || artist.isBlank()) continue
            val sig = trackSignature(name, artist) ?: continue
            if (!seenSigs.add(sig)) continue
            val artistNorm = artist.lowercase()
            val count = artistCounts[artistNorm] ?: 0
            if (count >= MAX_TRACKS_PER_ARTIST) continue
            if (filterCoverAndLofi && ContentFilterUtils.isCoverOrLofi(name, artist, filterKeywords = filterKeywords)) {
                continue
            }
            artistCounts[artistNorm] = count + 1
            out.add(track)
        }
        return out
    }

    private fun trackSignature(title: String, artist: String): String? {
        val t = title.trim().lowercase()
        val a = artist.trim().lowercase()
        return if (t.isNotBlank() && a.isNotBlank()) "$t|$a" else null
    }

    private companion object {
        const val SEED_CACHE_FILE = "spotify_seed_mix_cache.json"
        const val SEED_TIMEOUT_MS = 8_000L
        const val TARGET_UPCOMING_COUNT = 30
        const val PROGRESSIVE_CHUNK_SIZE = 5
        const val REFILL_TRIGGER_REMAINING = 9
        const val MAX_EXTRA_SEARCH_ATTEMPTS = 4
        const val SEARCH_DELAY_MS = 450L
        const val REFILL_DEBOUNCE_MS = 1_500L
        const val MAX_TRACKS_PER_ARTIST = 3
    }
}
