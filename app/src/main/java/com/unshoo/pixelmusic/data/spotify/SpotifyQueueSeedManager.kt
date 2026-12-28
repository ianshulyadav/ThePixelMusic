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
import javax.inject.Inject
import javax.inject.Singleton

data class SpotifySeedSession(
    val seedKey: String,
    val spotifySeedTrackId: String,
    val pendingTracks: List<MixTrack>,
)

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
    private val policy = SpotifySeedPolicy(
        diskStore = FileSpotifySeedDiskStore(File(context.cacheDir, SEED_CACHE_FILE)),
    )
    private val sessionLock = Any()
    private val sessionResolveMutex = Mutex()
    private var activeSession: ActiveSession? = null

    private class ActiveSession(
        val seedKey: String,
        val spotifySeedTrackId: String,
        val pendingTracks: ArrayDeque<MixTrack>,
        val seenSignatures: MutableSet<String>,
    )

    fun hasActiveSession(): Boolean = synchronized(sessionLock) {
        activeSession?.pendingTracks?.isNotEmpty() == true
    }

    fun clearActiveSession() {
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

    suspend fun seedAndResolveInitialBatch(
        song: Song,
        trigger: SpotifySeedTrigger,
        filterCoverAndLofi: Boolean = true,
        filterKeywords: List<String> = ContentFilterUtils.DEFAULT_FILTER_KEYWORDS,
        activateSessionImmediately: Boolean = true,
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

        val resolution = resolveBatchInternal(
            candidates = filteredTracks,
            batchSize = LAZY_BATCH_SIZE,
            excludeIds = setOf(song.id, song.id.removePrefix("youtube_")),
            excludeVideoIds = listOfNotNull(song.youtubeId, YouTubeIdUtils.extractVideoId(song.id))
                .filter { it.isNotBlank() }
                .toSet(),
            excludeSignatures = setOfNotNull(trackSignature(song.title, song.artist)),
        )

        if (resolution.songs.isNotEmpty()) {
            music.insertYoutubeSongs(resolution.songs)
        }

        val remaining = if (resolution.blockedByYoutubeCooldown || resolution.songs.isEmpty()) {
            emptyList()
        } else {
            filteredTracks.drop(resolution.consumedCount)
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
            songs = resolution.songs,
            session = session,
            blockedByYoutubeCooldown = resolution.blockedByYoutubeCooldown,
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
        if (remainingUpcoming > SpotifySeedPolicy.DEFAULT_REFILL_MAX_REMAINING) {
            return@withContext emptyList()
        }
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
                    batchSize = LAZY_BATCH_SIZE,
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
                batchSize = LAZY_BATCH_SIZE,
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
                maxSearchAttempts = batchSize + 2,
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
        const val LAZY_BATCH_SIZE = 4
        const val SEARCH_DELAY_MS = 450L
        const val REFILL_DEBOUNCE_MS = 1_500L
        const val MAX_TRACKS_PER_ARTIST = 3
    }
}
