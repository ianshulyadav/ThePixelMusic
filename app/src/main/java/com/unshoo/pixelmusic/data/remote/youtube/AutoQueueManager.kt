package com.unshoo.pixelmusic.data.remote.youtube

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import com.unshoo.pixelmusic.data.remote.youtube.queue.EmptyQueue
import com.unshoo.pixelmusic.data.remote.youtube.queue.Queue
import com.unshoo.pixelmusic.data.remote.youtube.queue.ResilientRadioQueue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import timber.log.Timber
import kotlin.math.absoluteValue
import com.unshoo.pixelmusic.utils.YouTubeIdUtils

import unshoo.ianshulyadav.pixelmusic.innertube.models.WatchEndpoint
import com.unshoo.pixelmusic.data.model.Song
import com.unshoo.pixelmusic.data.database.MusicDao
import com.unshoo.pixelmusic.data.preferences.UserPreferencesRepository
import com.unshoo.pixelmusic.data.spotify.SpotifyQueueSeedManager
import com.unshoo.pixelmusic.data.spotify.SpotifyRefillOutcome
import com.unshoo.pixelmusic.utils.ContentFilterUtils
import com.unshoo.pixelmusic.data.lossless.audiosource.TitleMatch
import com.unshoo.pixelmusic.utils.MediaItemBuilder

object AutoQueueManager {
    private const val TAG = "AutoQueueMgr"
    private const val REFILL_THRESHOLD = 15 
    private const val SPOTIFY_REFILL_THRESHOLD = 10
    private const val REFILL_BATCH_SIZE = 20
    private const val MAX_EMPTY_RETRIES = 4
    private const val MAX_REFILL_BATCH_ATTEMPTS = 6
    private const val STARTUP_SAFETY_CHECK_DELAY_MS = 2_500L
    private const val SETTINGS_READ_TIMEOUT_MS = 2_000L

    @Volatile private var currentQueue: Queue = EmptyQueue
    @Volatile private var history = AutoQueueHistory()

    private val refills = AutoQueueRefills()

    private val internalScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private var scope: CoroutineScope? = null
    private var contextRef: Context? = null
    private var datastoreRepository: DatastoreRepository? = null
    private var userPreferencesRepository: UserPreferencesRepository? = null
    private var spotifyQueueSeedManagerRef: SpotifyQueueSeedManager? = null

    // playerRef is kept ONLY for listener add/remove bookkeeping (you must call
    // addListener/removeListener on the exact instance that has the listener).
    // It is NOT used for reading state anymore — see livePlayer() below.
    private var playerRef: Player? = null

    // The dual-player crossfade engine swaps which underlying ExoPlayer instance is
    // "master" on every single transition (see DualPlayerEngine: playerA becomes
    // playerB and vice-versa), and notifies listeners of that swap through several
    // conditional layers (cast-session checks, a pre-crossfade "display player"
    // publish, a post-crossfade publish). If ANY of those layers is delayed or
    // skipped for a given transition, a cached player reference goes stale — and the
    // old instance gets stop()+clearMediaItems()'d moments later. Reading state from
    // a stale reference silently "succeeds" while operating on a dead player nobody
    // is listening to, which looks exactly like "the queue randomly stops
    // populating." playerProvider() sidesteps this entirely: every state read and
    // every addMediaItems() call asks "what is the live player RIGHT NOW", so it is
    // correct even if the swap-notification pipeline is late, skipped, or racy.
    private var playerProvider: (() -> Player)? = null
    private fun livePlayer(): Player? = playerProvider?.invoke() ?: playerRef

    private var musicDaoRef: MusicDao? = null
    private var engagementDaoRef: com.unshoo.pixelmusic.data.database.EngagementDao? = null
    private var onQueueItemsAddedCallback: (() -> Unit)? = null
    @Volatile private var onInstantSpotifyQueueRefillNeededCallback: (() -> Boolean)? = null

    fun setInstantSpotifyQueueHandler(handler: (() -> Boolean)?) {
        onInstantSpotifyQueueRefillNeededCallback = handler
    }

    fun clearInstantSpotifyQueueHandler(handler: () -> Boolean) {
        if (onInstantSpotifyQueueRefillNeededCallback === handler) {
            onInstantSpotifyQueueRefillNeededCallback = null
        }
    }

    internal enum class InstantSpotifyRefillAction {
        SKIP_ACTIVE,
        CLEAR_STALE_AND_REFILL,
    }

    internal fun resolveInstantSpotifyRefillAction(
        hasHandler: Boolean,
        handlerOwnsQueue: Boolean?,
        remainingUpcoming: Int,
    ): InstantSpotifyRefillAction = when {
        hasHandler && handlerOwnsQueue == false -> InstantSpotifyRefillAction.CLEAR_STALE_AND_REFILL
        !hasHandler && remainingUpcoming <= 0 -> InstantSpotifyRefillAction.CLEAR_STALE_AND_REFILL
        else -> InstantSpotifyRefillAction.SKIP_ACTIVE
    }

    @Volatile private var lastReseedRequestAtMs = 0L
    @Volatile private var lastTrimRequestAtMs = 0L
    @Volatile private var suppressRefillUntilMs = 0L
    @Volatile private var deferredSpotifyRetryJob: Job? = null
    private val refillGeneration = java.util.concurrent.atomic.AtomicLong()
    private data class SeedTrackMeta(val title: String, val artist: String, val durationMs: Long)

    @Volatile private var lastNonManualSeedId: String? = null
    @Volatile private var lastNonManualSeedMeta: SeedTrackMeta? = null
    @Volatile private var sessionRecentPlayedLoaded = false
    private val recentPlayedLock = Any()
    private val sessionRecentPlayedIds = LinkedHashSet<String>()
    private val sessionRecentPlayedSignatures = LinkedHashSet<String>()
    private const val MAX_SESSION_RECENT_IDS = 300
    private const val MAX_SESSION_RECENT_SIGNATURES = 150
    private const val DUPLICATE_CALL_DEBOUNCE_MS = 400L

    internal fun primaryArtistKey(artist: String?): String {
        val primaryArtist = artist
            ?.substringBefore(',')
            ?.substringBefore('&')
            ?.substringBefore('/')
            ?.substringBefore('•')
        return TitleMatch.normalize(primaryArtist)
    }

    /** Normalized "title|primaryArtist" signature so alternate YouTube uploads and Spotify tracks match. */
    internal fun normalizedQueueTrackSignature(title: String?, artist: String?): String? {
        val t = TitleMatch.normalize(title)
        val a = primaryArtistKey(artist)
        return if (t.isNotBlank() && a.isNotBlank()) "$t|$a" else null
    }

    internal fun normalizeSignatureEntry(raw: String): String? {
        val sep = raw.indexOf('|')
        if (sep <= 0 || sep >= raw.lastIndex) return null
        return normalizedQueueTrackSignature(raw.substring(0, sep), raw.substring(sep + 1))
    }

    private fun recordRecentIdLocked(id: String) {
        if (id.isBlank()) return
        sessionRecentPlayedIds.remove(id)
        sessionRecentPlayedIds.add(id)
        while (sessionRecentPlayedIds.size > MAX_SESSION_RECENT_IDS) {
            val iter = sessionRecentPlayedIds.iterator()
            if (iter.hasNext()) {
                iter.next()
                iter.remove()
            } else break
        }
    }

    private fun recordRecentSignatureLocked(sig: String?) {
        if (sig.isNullOrBlank()) return
        sessionRecentPlayedSignatures.remove(sig)
        sessionRecentPlayedSignatures.add(sig)
        while (sessionRecentPlayedSignatures.size > MAX_SESSION_RECENT_SIGNATURES) {
            val iter = sessionRecentPlayedSignatures.iterator()
            if (iter.hasNext()) {
                iter.next()
                iter.remove()
            } else break
        }
    }

    private fun recordPlayedItem(mediaItem: MediaItem?) {
        if (mediaItem == null) return
        val id = mediaItem.mediaId
        val clean = id.removePrefix("youtube_")
        val ext = YouTubeIdUtils.extractVideoId(id)
        val uriExt = mediaItem.localConfiguration?.uri?.toString()?.let(YouTubeIdUtils::extractVideoId).orEmpty()
        val sig = normalizedQueueTrackSignature(
            mediaItem.mediaMetadata.title?.toString(),
            mediaItem.mediaMetadata.artist?.toString(),
        )
        synchronized(recentPlayedLock) {
            recordRecentIdLocked(id)
            recordRecentIdLocked(clean)
            if (ext.isNotBlank()) recordRecentIdLocked(ext)
            if (uriExt.isNotBlank()) recordRecentIdLocked(uriExt)
            recordRecentSignatureLocked(sig)
        }
    }

    fun recentPlayedIdsSnapshot(): Set<String> = synchronized(recentPlayedLock) {
        HashSet(sessionRecentPlayedIds)
    }

    fun recentPlayedSignaturesSnapshot(): Set<String> = synchronized(recentPlayedLock) {
        HashSet(sessionRecentPlayedSignatures)
    }

    private fun getActiveScope(): CoroutineScope {
        val s = scope
        return if (s != null && s.isActive) s else internalScope
    }

    private fun runOnMain(action: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            action()
        } else {
            Handler(Looper.getMainLooper()).post(action)
        }
    }

    private val playerListener = object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            if (mediaItem == null) return
            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT) return
            recordPlayedItem(mediaItem)
            effectiveSeedId(mediaItem)
            Timber.tag(TAG).d("onMediaItemTransition reason=%d mediaId=%s", reason, mediaItem.mediaId)
            checkAndRefill()
        }

        override fun onTimelineChanged(timeline: Timeline, reason: Int) {
            if (reason == Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED) {
                Timber.tag(TAG).d("onTimelineChanged(PLAYLIST_CHANGED), windowCount=%d", timeline.windowCount)
                checkAndRefill()
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_ENDED) {
                Timber.tag(TAG).d("STATE_ENDED — forcing immediate refill")
                checkAndRefill()
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) checkAndRefill()
        }
    }

    /**
     * @param playerProvider Returns whichever player is CURRENTLY the live/master
     *   player at the moment it's called. For a simple single-player setup this can
     *   just be `{ player }`; for a crossfade dual-player engine it should be
     *   `{ engine.masterPlayer }` so every read reflects reality even between swaps.
     */
    fun attach(
        playerProvider: () -> Player,
        context: Context,
        datastoreRepo: DatastoreRepository,
        coroutineScope: CoroutineScope,
        musicDao: MusicDao,
        engagementDao: com.unshoo.pixelmusic.data.database.EngagementDao,
        onQueueItemsAdded: (() -> Unit)? = null,
        userPreferencesRepo: UserPreferencesRepository? = null,
        spotifyQueueSeedManager: SpotifyQueueSeedManager? = null
    ) {
        runOnMain {
            scope = coroutineScope
            contextRef = context.applicationContext
            datastoreRepository = datastoreRepo
            userPreferencesRepository = userPreferencesRepo
            spotifyQueueSeedManagerRef = spotifyQueueSeedManager
            this.playerProvider = playerProvider
            val initialPlayer = playerProvider()
            playerRef = initialPlayer
            musicDaoRef = musicDao
            engagementDaoRef = engagementDao
            onQueueItemsAddedCallback = onQueueItemsAdded
            initialPlayer.addListener(playerListener)
            recordPlayedItem(initialPlayer.currentMediaItem)
            Timber.tag(TAG).d("Attached to player")

            checkAndRefill()

            getActiveScope().launch(Dispatchers.IO) {
                delay(STARTUP_SAFETY_CHECK_DELAY_MS)
                checkAndRefill()
            }
        }
    }

    /**
     * Re-points the listener after a player swap (crossfade transition, cast
     * connect/disconnect, etc). Only affects listener bookkeeping — state reads
     * already go through [livePlayer] and don't depend on this having fired yet,
     * so a late or occasionally-skipped swap notification can no longer cause a
     * refill to silently operate on a dead player.
     */
    fun updatePlayer(newPlayer: Player) {
        runOnMain {
            val oldPlayer = playerRef
            if (oldPlayer !== newPlayer) {
                oldPlayer?.removeListener(playerListener)
                playerRef = newPlayer
                newPlayer.addListener(playerListener)
                recordPlayedItem(newPlayer.currentMediaItem)
                effectiveSeedId(newPlayer.currentMediaItem)
                Timber.tag(TAG).d("Player updated")
                checkAndRefill()
            }
        }
    }

    fun detach(player: Player?) {
        runOnMain {
            playerRef?.removeListener(playerListener)
            player?.removeListener(playerListener)
            playerRef = null
            playerProvider = null
            scope = null
            contextRef = null
            datastoreRepository = null
            userPreferencesRepository = null
            spotifyQueueSeedManagerRef = null
            musicDaoRef = null
            engagementDaoRef = null
            onQueueItemsAddedCallback = null
            onInstantSpotifyQueueRefillNeededCallback = null
            Timber.tag(TAG).d("Detached")
        }
    }

    fun reset() {
        resetHistory(history.forNextSession())
    }

    private fun resetHistory(next: AutoQueueHistory) {
        refillGeneration.incrementAndGet()
        deferredSpotifyRetryJob?.cancel()
        deferredSpotifyRetryJob = null
        currentQueue = EmptyQueue
        lastNonManualSeedId = null
        lastNonManualSeedMeta = null
        history = next
        spotifyQueueSeedManagerRef?.clearActiveSession()
    }

    // Called on the session player thread. Avoid controller-side indices that may
    // already be stale after a track change or a dual-player swap.
    fun clearExceptCurrent() {
        val player = livePlayer() ?: return
        val current = player.currentMediaItem ?: return
        val seed = effectiveSeedId(current) ?: current.mediaId
        clearAroundCurrent(player.mediaItemCount, player.currentMediaItemIndex, player::removeMediaItems) { nextHistory ->
            // Cleared, unplayed recommendations must be eligible again. Played
            // songs, dislikes and user filters are tracked separately.
            resetHistory(nextHistory)
            lastNonManualSeedId = seed
            scheduleAdaptiveRefill()
        }
    }

    private fun effectiveSeedId(item: MediaItem?): String? {
        if (item == null) return null
        if (MediaItemBuilder.isManuallyQueued(item)) return lastNonManualSeedId
        return item.mediaId.also { lastNonManualSeedId = it }
    }

    private suspend fun loadSessionRecentPlayedOnce() {
        if (sessionRecentPlayedLoaded) return
        val dao = engagementDaoRef ?: return
        runCatching {
            val recentEngagements = dao.getRecentlyPlayedSongs(50)
            val longIds = ArrayList<Long>(recentEngagements.size)
            synchronized(recentPlayedLock) {
                recentEngagements.forEach {
                    recordRecentIdLocked(it.songId)
                    recordRecentIdLocked(it.songId.removePrefix("youtube_"))
                    val ext = YouTubeIdUtils.extractVideoId(it.songId)
                    if (ext.isNotBlank()) recordRecentIdLocked(ext)
                    it.songId.toLongOrNull()?.let(longIds::add)
                }
            }
            if (longIds.isNotEmpty()) {
                val songs = runCatching { musicDaoRef?.getSongsByIdsListSimple(longIds) }.getOrNull().orEmpty()
                synchronized(recentPlayedLock) {
                    songs.forEach { entity ->
                        val ext = YouTubeIdUtils.extractVideoId(entity.contentUriString)
                        if (ext.isNotBlank()) recordRecentIdLocked(ext)
                        recordRecentSignatureLocked(normalizedQueueTrackSignature(entity.title, entity.artistName))
                    }
                }
            }
            sessionRecentPlayedLoaded = true
        }
    }

    /** Suppresses auto-queue refills for [durationMs] (e.g. during shuffle/queue rebuilds). */
    fun suppressRefill(durationMs: Long = 2_000L) {
        suppressRefillUntilMs = maxOf(suppressRefillUntilMs, android.os.SystemClock.elapsedRealtime() + durationMs)
        refillGeneration.incrementAndGet()
    }

    fun clearRefillSuppression() {
        suppressRefillUntilMs = 0L
    }

    fun disableAndTrimQueue() {
        val now = System.currentTimeMillis()
        if (now - lastTrimRequestAtMs < DUPLICATE_CALL_DEBOUNCE_MS) {
            Timber.tag(TAG).d("disableAndTrimQueue() ignored — duplicate call within %d ms", DUPLICATE_CALL_DEBOUNCE_MS)
            return
        }
        lastTrimRequestAtMs = now
        reset()
        getActiveScope().launch(Dispatchers.Main) {
            val player = livePlayer() ?: return@launch
            val totalCount = player.mediaItemCount
            val currentIndex = player.currentMediaItemIndex
            if (totalCount <= currentIndex + 1) return@launch
            player.removeMediaItems(currentIndex + 1, totalCount)
            Timber.tag(TAG).d("disableAndTrimQueue removed %d upcoming tracks", totalCount - currentIndex - 1)
        }
    }

    fun resetAndReseedFromCurrentSong() {
        val now = System.currentTimeMillis()
        if (now - lastReseedRequestAtMs < DUPLICATE_CALL_DEBOUNCE_MS) {
            Timber.tag(TAG).d("resetAndReseedFromCurrentSong() ignored — duplicate call within %d ms", DUPLICATE_CALL_DEBOUNCE_MS)
            return
        }
        lastReseedRequestAtMs = now
        Timber.tag(TAG).d("resetAndReseedFromCurrentSong()")
        val previousSeed = lastNonManualSeedId
        reset()
        lastNonManualSeedId = previousSeed
        getActiveScope().launch(Dispatchers.IO) {
            try {
                if (!isAutoQueueEnabled()) {
                    Timber.tag(TAG).d("AutoQueue disabled, skipping reseed")
                    return@launch
                }
                val currentId = withContext(Dispatchers.Main) { effectiveSeedId(livePlayer()?.currentMediaItem) } ?: return@launch
                seedFromMediaId(currentId)
                checkAndRefill()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.tag(TAG).e(e, "resetAndReseedFromCurrentSong failed")
            }
        }
    }

    fun seed(endpoint: WatchEndpoint, continuation: String?, videoId: String) {
        val dao = musicDaoRef ?: return
        currentQueue = ResilientRadioQueue.resumed(
            endpoint = endpoint,
            continuation = continuation,
            musicDao = dao,
            isOnline = ::hasInternet,
        )
        Timber.tag(TAG).d("seed() videoId=%s hasContinuation=%b", videoId, continuation != null)
        getActiveScope().launch(Dispatchers.IO) { ensureLocalSeed(videoId) }
    }

    private fun scheduleDeferredSpotifyRetry(generation: Long, delayMs: Long) {
        val clamped = delayMs.coerceIn(300L, 10_000L)
        deferredSpotifyRetryJob?.cancel()
        deferredSpotifyRetryJob = getActiveScope().launch(Dispatchers.IO) {
            delay(clamped)
            if (generation != refillGeneration.get()) return@launch
            val waitMs = suppressRefillUntilMs - android.os.SystemClock.elapsedRealtime()
            if (waitMs > 0) delay(waitMs)
            refills.explicit {
                if (generation == refillGeneration.get()) refillSafely(forceRefresh = false)
            }
        }
    }

    fun scheduleAdaptiveRefill(delayMs: Long? = null, forceRefresh: Boolean = false) {
        val generation = refillGeneration.get()
        getActiveScope().launch(Dispatchers.IO) {
            val waitMs = suppressRefillUntilMs - android.os.SystemClock.elapsedRealtime()
            val delayUntilReady = maxOf(delayMs ?: 0L, waitMs)
            if (delayUntilReady > 0) delay(delayUntilReady)
            // Explicit requests wait for older fetches even if a listener check is pending.
            refills.explicit {
                if (generation == refillGeneration.get()) refillSafely(forceRefresh)
            }
        }
    }

    fun scheduleRefill(delayMs: Long = 0L, forceRefresh: Boolean = false) {
        scheduleAdaptiveRefill(delayMs = if (delayMs > 0L) delayMs else null, forceRefresh = forceRefresh)
    }

    fun registerSkip(songId: String, artistName: String? = null) {
        checkAndRefill()
    }

    suspend fun buildMixQueue(seedSong: Song, onlineRelated: List<Song>): List<Song> {
        if (onlineRelated.isEmpty()) return listOf(seedSong)

        val notInterestedIds = runCatching { userPreferencesRepository?.notInterestedSongIdsFlow?.first() }.getOrNull() ?: emptySet()
        val seedNormTitle = TitleMatch.normalize(seedSong.title)
        val seedNormArtist = TitleMatch.normalize(seedSong.artist)

        val seenIds = HashSet<String>().apply { addAll(seedSong.idVariants()) }
        val seenSignatures = HashSet<String>().apply {
            if (seedNormTitle.isNotBlank() && seedNormArtist.isNotBlank()) add("$seedNormTitle|$seedNormArtist")
        }

        val filtered = onlineRelated.filter { s ->
            val ids = s.idVariants()
            if (ids.any { it in notInterestedIds || it in seenIds }) return@filter false

            val sNormTitle = TitleMatch.normalize(s.title)
            val sNormArtist = TitleMatch.normalize(s.artist)

            if (sNormTitle.isNotBlank() && sNormTitle == seedNormTitle) {
                val artistMatch = sNormArtist.isBlank() || seedNormArtist.isBlank() ||
                    sNormArtist == seedNormArtist || sNormArtist.contains(seedNormArtist) ||
                    seedNormArtist.contains(sNormArtist) || TitleMatch.ratio(seedSong.artist, s.artist) >= 0.75
                if (artistMatch) return@filter false
            }

            val sig = if (sNormTitle.isNotBlank() && sNormArtist.isNotBlank()) "$sNormTitle|$sNormArtist" else null
            if (sig != null && !seenSignatures.add(sig)) return@filter false

            seenIds.addAll(ids)
            true
        }

        return listOf(seedSong) + filtered
    }

    private fun Song.idVariants(): List<String> {
        val clean = id.removePrefix("youtube_").removePrefix("monochrome_")
        val yt = youtubeId ?: if (contentUriString.startsWith("youtube://")) contentUriString.removePrefix("youtube://") else null
        return listOfNotNull(id, clean, yt, yt?.let { "youtube_$it" })
    }

    fun pruneNotInterestedFromQueue(songId: String, videoId: String? = null) {
        getActiveScope().launch(Dispatchers.Main) {
            val player = livePlayer() ?: return@launch
            val totalCount = player.mediaItemCount
            val currentIndex = player.currentMediaItemIndex
            if (currentIndex < 0 || totalCount <= currentIndex + 1) return@launch
            for (i in (totalCount - 1) downTo (currentIndex + 1)) {
                val item = player.getMediaItemAt(i)
                val itemVideoId = YouTubeIdUtils.extractVideoId(item.mediaId)
                if (item.mediaId == songId || (videoId != null && (item.mediaId == videoId || itemVideoId == videoId))) {
                    player.removeMediaItem(i)
                    Timber.tag(TAG).d("Pruned not interested song from upcoming queue at index %d: %s", i, item.mediaId)
                }
            }
        }
    }

    private fun checkAndRefill() {
        if (android.os.SystemClock.elapsedRealtime() < suppressRefillUntilMs) return
        getActiveScope().launch(Dispatchers.IO) {
            refills.check { refillSafely() }
        }
    }

    private suspend fun refillSafely(forceRefresh: Boolean = false) {
        try {
            doRefillLocked(forceRefresh)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "AutoQueue refill failed")
        }
    }

    private suspend fun doRefillLocked(forceRefresh: Boolean) {
        val generation = refillGeneration.get()
        val requestHistory = history
        val sessionQueuedIds = requestHistory.queuedIds
        val sessionQueuedSignatures = requestHistory.queuedSignatures
        if (android.os.SystemClock.elapsedRealtime() < suppressRefillUntilMs || livePlayer() == null) return
        if (!isAutoQueueEnabled()) return

        var (remaining, isPlaying) = withContext(Dispatchers.Main) {
            val p = livePlayer() ?: return@withContext Pair(-1, false)
            Pair(computeRemainingUpcoming(p), p.isPlaying || p.playWhenReady)
        }
        if (remaining < 0 || !isPlaying || remaining > REFILL_THRESHOLD) return

        val activeSeedId = withContext(Dispatchers.Main) { effectiveSeedId(livePlayer()?.currentMediaItem) }
        if (generation != refillGeneration.get()) return
        if (requestHistory.isExhausted(activeSeedId)) return

        val filterCoverLofi = runCatching { userPreferencesRepository?.filterCoverAndLofiFlow?.first() }.getOrNull() ?: true
        val filterKeywords = runCatching { userPreferencesRepository?.filterKeywordsFlow?.first() }.getOrNull() ?: ContentFilterUtils.DEFAULT_FILTER_KEYWORDS
        val pureYtMusic = runCatching { userPreferencesRepository?.pureYtMusicOnlyFlow?.first() }.getOrNull() ?: true
        val dislikedYtIds = runCatching { musicDaoRef?.getDislikedYoutubeIds()?.toSet() }.getOrNull() ?: emptySet()
        val dislikedSongIds = runCatching { musicDaoRef?.getDislikedSongIds()?.map { it.toString() }?.toSet() }.getOrNull() ?: emptySet()
        val notInterestedIds = runCatching { userPreferencesRepository?.notInterestedSongIdsFlow?.first() }.getOrNull() ?: emptySet()

        val spotifySeedManager = spotifyQueueSeedManagerRef
        val spotifySeedingReady = spotifySeedManager != null && !offlineSessionActive &&
            runCatching { spotifySeedManager.isSeedingReady() }.getOrDefault(false)
        if (spotifySeedManager != null && !offlineSessionActive) {
            // While PlayerViewModel owns an instant Spotify trailing queue, do not flood
            // ExoPlayer with YouTube Music radio tracks or start another seed refill.
            if (spotifySeedManager.hasInstantQueue()) {
                val handler = onInstantSpotifyQueueRefillNeededCallback
                val handled = handler?.invoke()
                when (resolveInstantSpotifyRefillAction(handler != null, handled, remaining)) {
                    InstantSpotifyRefillAction.CLEAR_STALE_AND_REFILL -> {
                        Timber.tag(TAG).w(
                            "Clearing stale instant Spotify queue flag (handlerAttached=%b, remaining=%d)",
                            handler != null,
                            remaining,
                        )
                        spotifySeedManager.setHasInstantQueue(false)
                    }
                    InstantSpotifyRefillAction.SKIP_ACTIVE -> {
                        Timber.tag(TAG).d(
                            "Skipping refill while instant Spotify queue is active (handlerAttached=%b, remaining=%d)",
                            handler != null,
                            remaining,
                        )
                        return
                    }
                }
            }
            // When Spotify seeding is active (or a Spotify session/tail exists), never fall back
            // to YouTube Music radio while above the Spotify refill threshold.
            if (remaining > SPOTIFY_REFILL_THRESHOLD) {
                val spotifyTail = withContext(Dispatchers.Main) {
                    val player = livePlayer() ?: return@withContext false
                    player.mediaItemCount > 0 &&
                        MediaItemBuilder.isSpotifyRecommendation(player.getMediaItemAt(player.mediaItemCount - 1))
                }
                if (spotifySeedingReady || spotifySeedManager.hasActiveSession() || spotifyTail) return
            }
            if (remaining <= SPOTIFY_REFILL_THRESHOLD) {
                loadSessionRecentPlayedOnce()
                val snapshot = withContext(Dispatchers.Main) {
                    val p = livePlayer() ?: return@withContext null
                    val ids = HashSet<String>(p.mediaItemCount * 2)
                    val vIds = HashSet<String>(p.mediaItemCount * 2)
                    val sigs = HashSet<String>(p.mediaItemCount)
                    for (i in 0 until p.mediaItemCount) {
                        val mi = p.getMediaItemAt(i)
                        ids.add(mi.mediaId)
                        ids.add(mi.mediaId.removePrefix("youtube_"))
                        val extracted = YouTubeIdUtils.extractVideoId(mi.mediaId)
                        if (extracted.isNotBlank()) vIds.add(extracted)
                        val uriId = mi.localConfiguration?.uri?.toString()?.let(YouTubeIdUtils::extractVideoId).orEmpty()
                        if (uriId.isNotBlank()) vIds.add(uriId)
                        val t = mi.mediaMetadata.title?.toString()
                        val a = mi.mediaMetadata.artist?.toString()
                        normalizedQueueTrackSignature(t, a)?.let(sigs::add)
                    }
                    val cur = p.currentMediaItem
                    val curIsManual = cur != null && MediaItemBuilder.isManuallyQueued(cur)
                    val curIsSpotifyRec = curIsManual || (cur != null && MediaItemBuilder.isSpotifyRecommendation(cur))
                    val curTitle = cur?.mediaMetadata?.title?.toString()?.trim().orEmpty()
                    val curArtist = cur?.mediaMetadata?.artist?.toString()?.trim().orEmpty()
                    val curDurationMs = p.duration.takeIf { it > 0L && it != C.TIME_UNSET }
                        ?: cur?.mediaMetadata?.durationMs?.takeIf { it > 0L }
                        ?: 0L
                    val seedMeta = if (!curIsManual && curTitle.isNotBlank()) {
                        SeedTrackMeta(curTitle, curArtist, curDurationMs).also { lastNonManualSeedMeta = it }
                    } else {
                        lastNonManualSeedMeta ?: SeedTrackMeta(curTitle, curArtist, curDurationMs)
                    }
                    SpotifyRefillSnapshot(
                        seedTitle = seedMeta.title,
                        seedArtist = seedMeta.artist,
                        seedDurationMs = seedMeta.durationMs,
                        curMediaId = cur?.mediaId,
                        isCurrentItemSpotifyRecommendation = curIsSpotifyRec,
                        filterSnap = QueueFilterSnapshot(ids, vIds, null, null, sigs),
                    )
                }
                if (snapshot == null || generation != refillGeneration.get()) {
                    if (spotifySeedingReady) return
                } else {
                    val curMediaId = snapshot.curMediaId
                    val filterSnap = snapshot.filterSnap
                    val recentIdsSnap = recentPlayedIdsSnapshot()
                    val recentSigsSnap = recentPlayedSignaturesSnapshot()
                    val queuedIdsSnap = synchronized(sessionQueuedIds) { HashSet(sessionQueuedIds) }
                    val queuedSigsSnap = synchronized(sessionQueuedSignatures) { HashSet(sessionQueuedSignatures) }
                    val excludeIds = HashSet<String>(filterSnap.existingIds).apply {
                        addAll(dislikedSongIds)
                        addAll(notInterestedIds)
                        addAll(queuedIdsSnap)
                        addAll(recentIdsSnap)
                    }
                    val excludeVideoIds = HashSet<String>(filterSnap.existingVideoIds).apply {
                        addAll(dislikedYtIds)
                        addAll(notInterestedIds)
                        addAll(queuedIdsSnap)
                        addAll(recentIdsSnap)
                    }
                    val excludeSignatures = HashSet<String>(filterSnap.existingSignatures).apply {
                        addAll(queuedSigsSnap)
                        addAll(recentSigsSnap)
                    }
                    val spotifyOutcome = try {
                        spotifySeedManager.resolveNextBatchForRefillDetailed(
                            seedTitle = snapshot.seedTitle,
                            seedArtist = snapshot.seedArtist,
                            seedDurationMs = snapshot.seedDurationMs,
                            remainingUpcoming = remaining,
                            excludeIds = excludeIds,
                            excludeVideoIds = excludeVideoIds,
                            excludeSignatures = excludeSignatures,
                            filterCoverAndLofi = filterCoverLofi,
                            filterKeywords = filterKeywords,
                            isCurrentItemSpotifyRecommendation = snapshot.isCurrentItemSpotifyRecommendation,
                            isStillValid = {
                                if (generation != refillGeneration.get()) return@resolveNextBatchForRefillDetailed false
                                withContext(Dispatchers.Main) {
                                    val p = livePlayer() ?: return@withContext false
                                    !spotifySeedManager.hasInstantQueue() &&
                                        (p.isPlaying || p.playWhenReady) &&
                                        p.currentMediaItem?.mediaId == curMediaId &&
                                        computeRemainingUpcoming(p) <= SPOTIFY_REFILL_THRESHOLD
                                }
                            },
                        )
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Timber.tag(TAG).d(e, "Spotify queue refill unavailable, falling back")
                        SpotifyRefillOutcome.Unavailable("exception")
                    }
                    if (generation != refillGeneration.get() || spotifySeedManager.hasInstantQueue()) return
                    when (spotifyOutcome) {
                        is SpotifyRefillOutcome.Deferred -> {
                            Timber.tag(TAG).d(
                                "Spotify refill deferred (%s; retry=%dms); keeping Spotify queue",
                                spotifyOutcome.reason,
                                spotifyOutcome.retryAfterMs,
                            )
                            if (spotifyOutcome.retryAfterMs > 0L && generation == refillGeneration.get()) {
                                scheduleDeferredSpotifyRetry(generation, spotifyOutcome.retryAfterMs)
                            }
                            return
                        }
                        is SpotifyRefillOutcome.Unavailable -> {
                            if (!shouldAllowYoutubeRadioFallback(
                                    spotifySeedingReady = spotifySeedingReady,
                                    unavailableReason = spotifyOutcome.reason,
                                    allowYoutubeFallbackOn4xx = spotifyOutcome.allowYoutubeFallback,
                                )
                            ) {
                                Timber.tag(TAG).d(
                                    "Spotify refill unavailable (%s); keeping queue Spotify-only",
                                    spotifyOutcome.reason,
                                )
                                if (spotifyOutcome.reason == "library_sync_active" && generation == refillGeneration.get()) {
                                    scheduleDeferredSpotifyRetry(generation, 5_000L)
                                }
                                return
                            }
                            Timber.tag(TAG).d(
                                "Spotify refill unavailable (%s; fallback4xx=%b); falling back to YouTube",
                                spotifyOutcome.reason,
                                spotifyOutcome.allowYoutubeFallback,
                            )
                        }
                        is SpotifyRefillOutcome.Appended -> {
                            val spotifyItems = spotifyOutcome.songs.map(MediaItemBuilder::spotifyRecommendation)
                            val stillValid = withContext(Dispatchers.Main) {
                                val player = livePlayer() ?: return@withContext false
                                if (generation != refillGeneration.get() || spotifySeedManager.hasInstantQueue() ||
                                    player.currentMediaItem?.mediaId != curMediaId ||
                                    !(player.isPlaying || player.playWhenReady) ||
                                    computeRemainingUpcoming(player) > SPOTIFY_REFILL_THRESHOLD
                                ) return@withContext false
                                if (spotifyItems.isNotEmpty()) {
                                    player.addMediaItems(spotifyItems)
                                    onQueueItemsAddedCallback?.invoke()
                                }
                                true
                            }
                            if (!stillValid) return
                            if (spotifyItems.isNotEmpty()) {
                                for (item in spotifyItems) {
                                    val yt = YouTubeIdUtils.extractVideoId(item.mediaId)
                                    if (yt.isNotBlank()) sessionQueuedIds.add(yt)
                                    sessionQueuedIds.add(item.mediaId)
                                    normalizedQueueTrackSignature(
                                        item.mediaMetadata.title?.toString(),
                                        item.mediaMetadata.artist?.toString(),
                                    )?.let(sessionQueuedSignatures::add)
                                }
                                Timber.tag(TAG).d("Spotify refill appended %d items", spotifyItems.size)
                                return
                            }
                            if (spotifySeedingReady) return
                        }
                    }
                }
            }
            if (spotifySeedingReady) return
        }

        if ((forceRefresh || currentQueue === EmptyQueue) && activeSeedId != null) {
            seedFromMediaId(activeSeedId, generation)
        }

        loadSessionRecentPlayedOnce()

        var batchAttempts = 0
        var totalAdded = 0
        var consecutiveEmptyFetches = 0
        val batchedItems = mutableListOf<MediaItem>()
        var firstBatchAdded = false

        while (totalAdded < REFILL_BATCH_SIZE && batchAttempts < MAX_REFILL_BATCH_ATTEMPTS && consecutiveEmptyFetches < MAX_EMPTY_RETRIES) {
            if (generation != refillGeneration.get()) return
            batchAttempts++
            val activeQueue = currentQueue
            if (activeQueue === EmptyQueue) {
                val seedMediaId = withContext(Dispatchers.Main) {
                    val p = livePlayer() ?: return@withContext null
                    effectiveSeedId(p.currentMediaItem ?: p.mediaItemCount.takeIf { it > 0 }?.let { p.getMediaItemAt(it - 1) })
                }
                if (seedMediaId != null) {
                    seedFromMediaId(seedMediaId, generation)
                } else {
                    break
                }
            }

            val (existingIds, existingVideoIds, currentTrackSignature, currentVideoId, existingSignatures) = withContext(Dispatchers.Main) {
                val p = livePlayer() ?: return@withContext QueueFilterSnapshot(emptySet(), emptySet(), null, null, emptySet())
                val ids = HashSet<String>(p.mediaItemCount * 2)
                val vIds = HashSet<String>(p.mediaItemCount * 2)
                val sigs = HashSet<String>(p.mediaItemCount)
                for (i in 0 until p.mediaItemCount) {
                    val mi = p.getMediaItemAt(i)
                    ids.add(mi.mediaId)
                    ids.add(mi.mediaId.removePrefix("youtube_"))
                    val extracted = YouTubeIdUtils.extractVideoId(mi.mediaId)
                    if (extracted.isNotBlank()) vIds.add(extracted)
                    val uriId = mi.localConfiguration?.uri?.toString()?.let(YouTubeIdUtils::extractVideoId).orEmpty()
                    if (uriId.isNotBlank()) vIds.add(uriId)
                    val t = mi.mediaMetadata.title?.toString()
                    val a = mi.mediaMetadata.artist?.toString()
                    normalizedQueueTrackSignature(t, a)?.let(sigs::add)
                }
                val cur = p.currentMediaItem
                val sig = normalizedQueueTrackSignature(
                    cur?.mediaMetadata?.title?.toString(),
                    cur?.mediaMetadata?.artist?.toString(),
                )
                val curVid = cur?.let {
                    val idFromMedia = YouTubeIdUtils.extractVideoId(it.mediaId)
                    val idFromUri = it.localConfiguration?.uri?.toString()?.let(YouTubeIdUtils::extractVideoId).orEmpty()
                    if (idFromMedia.length == 11) idFromMedia else if (idFromUri.length == 11) idFromUri else null
                }
                QueueFilterSnapshot(ids, vIds, sig, curVid, sigs)
            }

            val fetched = try {
                currentQueue.nextPage()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.tag(TAG).e(e, "nextPage() failed on batch %d", batchAttempts)
                emptyList()
            }

            val recentIdsSnap = recentPlayedIdsSnapshot()
            val recentSigsSnap = recentPlayedSignaturesSnapshot()
            val queuedSigsSnap = synchronized(sessionQueuedSignatures) { HashSet(sessionQueuedSignatures) }
            val newItems = fetched.filterNot { item ->
                val ytId = YouTubeIdUtils.extractVideoId(item.mediaId)
                val itemSig = normalizedQueueTrackSignature(
                    item.mediaMetadata.title?.toString(),
                    item.mediaMetadata.artist?.toString(),
                )

                item.mediaId in existingIds ||
                item.mediaId.removePrefix("youtube_") in existingIds ||
                (ytId.isNotBlank() && (ytId in existingVideoIds || ytId == currentVideoId)) ||
                (itemSig != null && (itemSig == currentTrackSignature || itemSig in existingSignatures || itemSig in queuedSigsSnap || itemSig in recentSigsSnap)) ||
                item.mediaId in dislikedSongIds ||
                (ytId.isNotBlank() && ytId in dislikedYtIds) ||
                item.mediaId in notInterestedIds ||
                (ytId.isNotBlank() && ytId in notInterestedIds) ||
                (ytId.isNotBlank() && ytId in sessionQueuedIds) ||
                (ytId.isNotBlank() && ytId in recentIdsSnap) ||
                item.mediaId in sessionQueuedIds ||
                item.mediaId in recentIdsSnap
            }.let { items ->
                var filtered = items
                if (filterCoverLofi) {
                    filtered = filtered.filterNot { item ->
                        val title = item.mediaMetadata.title?.toString().orEmpty()
                        val artist = item.mediaMetadata.artist?.toString().orEmpty()
                        val album = item.mediaMetadata.albumTitle?.toString().orEmpty()
                        ContentFilterUtils.isCoverOrLofi(title, artist, album, filterKeywords = filterKeywords)
                    }
                }
                if (pureYtMusic) {
                    filtered = filtered.filterNot { item ->
                        val title = item.mediaMetadata.title?.toString().orEmpty()
                        ContentFilterUtils.isVideoTitle(title)
                    }
                }
                filtered
            }

            if (generation != refillGeneration.get()) return
            if (newItems.isNotEmpty()) {
                consecutiveEmptyFetches = 0
                for (item in newItems) {
                    val yt = YouTubeIdUtils.extractVideoId(item.mediaId)
                    if (yt.isNotBlank()) sessionQueuedIds.add(yt)
                    sessionQueuedIds.add(item.mediaId)
                    normalizedQueueTrackSignature(
                        item.mediaMetadata.title?.toString(),
                        item.mediaMetadata.artist?.toString(),
                    )?.let(sessionQueuedSignatures::add)
                }
                if (!firstBatchAdded && remaining <= 1) {
                    withContext(Dispatchers.Main) {
                        if (generation != refillGeneration.get()) return@withContext
                        livePlayer()?.addMediaItems(newItems)
                        onQueueItemsAddedCallback?.invoke()
                    }
                    firstBatchAdded = true
                } else {
                    batchedItems.addAll(newItems)
                }
                totalAdded += newItems.size
                remaining += newItems.size
                Timber.tag(TAG).d("Batch %d: buffered %d items -> remaining target is now %d", batchAttempts, newItems.size, remaining)
            } else {
                consecutiveEmptyFetches++
                Timber.tag(TAG).w("Batch %d yielded no new items (fetched=%d, existing=%d). Consecutive empty=%d",
                    batchAttempts, fetched.size, existingIds.size, consecutiveEmptyFetches)

                if (consecutiveEmptyFetches >= 2) {
                    // Try reseeding from current playing track or the last track in the player queue
                    val reseedId = withContext(Dispatchers.Main) {
                        val p = livePlayer() ?: return@withContext null
                        effectiveSeedId(p.currentMediaItem ?: p.mediaItemCount.takeIf { it > 0 }?.let { p.getMediaItemAt(it - 1) })
                    }
                    if (reseedId != null) {
                        Timber.tag(TAG).d("Reseeding AutoQueue from song: %s", reseedId)
                        seedFromMediaId(reseedId, generation)
                    } else {
                        break
                    }
                }
            }
        }

        if (batchedItems.isNotEmpty()) {
            withContext(Dispatchers.Main) {
                if (generation != refillGeneration.get()) return@withContext
                livePlayer()?.addMediaItems(batchedItems)
                onQueueItemsAddedCallback?.invoke()
            }
            Timber.tag(TAG).d("Committed %d batched items to livePlayer in a single call", batchedItems.size)
        }

        if (generation != refillGeneration.get()) return
        requestHistory.record(activeSeedId, totalAdded, MAX_EMPTY_RETRIES)

        if (totalAdded > 0) {
            val finalRemaining = withContext(Dispatchers.Main) {
                val p = livePlayer() ?: return@withContext -1
                computeRemainingUpcoming(p)
            }
            Timber.tag(TAG).d("doRefillLocked finished: total added %d items, upcoming remaining is now %d", totalAdded, finalRemaining)
        }
    }

    private suspend fun seedFromMediaId(mediaId: String, generation: Long = refillGeneration.get()) {
        val dao = musicDaoRef ?: return
        val videoId = resolveVideoId(mediaId)
        if (generation != refillGeneration.get()) return
        currentQueue = ResilientRadioQueue.radio(videoId = videoId, musicDao = dao, isOnline = ::hasInternet)
        ensureLocalSeed(videoId ?: mediaId)
    }

    private suspend fun ensureLocalSeed(idOrMediaId: String) {
        val dao = musicDaoRef ?: return
        val queue = currentQueue
        if (queue !is ResilientRadioQueue) return
        val entity = withContext(Dispatchers.IO) {
            val longId = idOrMediaId.toLongOrNull() ?: getDatabaseIdForYoutubeId(normalizeId(idOrMediaId))
            runCatching { dao.getSongByIdOnce(longId) }.getOrNull()
        }
        queue.updateLocalSeed(entity)
    }

    private suspend fun resolveVideoId(mediaId: String): String? {
        val extractedDirect = YouTubeIdUtils.extractVideoId(mediaId)
        if (extractedDirect.length == 11 && extractedDirect.matches(Regex("^[a-zA-Z0-9_-]{11}$"))) {
            return extractedDirect
        }
        val clean = normalizeId(mediaId)
        if (clean.length == 11 && clean.matches(Regex("^[a-zA-Z0-9_-]{11}$"))) return clean

        // Check if live player holds this item with a content URI in extras or local configuration
        val playerUri = withContext(Dispatchers.Main) {
            val p = livePlayer() ?: return@withContext null
            val cur = p.currentMediaItem
            if (cur != null && (cur.mediaId == mediaId || cur.mediaId == clean)) {
                cur.mediaMetadata.extras?.getString(MediaItemBuilder.EXTERNAL_EXTRA_CONTENT_URI)
                    ?: cur.localConfiguration?.uri?.toString()
            } else {
                for (i in 0 until p.mediaItemCount) {
                    val item = p.getMediaItemAt(i)
                    if (item.mediaId == mediaId || item.mediaId == clean) {
                        return@withContext item.mediaMetadata.extras?.getString(MediaItemBuilder.EXTERNAL_EXTRA_CONTENT_URI)
                            ?: item.localConfiguration?.uri?.toString()
                    }
                }
                null
            }
        }
        if (!playerUri.isNullOrBlank()) {
            val fromUri = YouTubeIdUtils.extractVideoId(playerUri)
            if (fromUri.length == 11 && fromUri.matches(Regex("^[a-zA-Z0-9_-]{11}$"))) {
                return fromUri
            }
        }

        val dao = musicDaoRef ?: return null
        val longId = mediaId.toLongOrNull() ?: return null
        val entity = runCatching { dao.getSongByIdOnce(longId) }.getOrNull() ?: return null
        val uri = entity.contentUriString
        val fromEntity = YouTubeIdUtils.extractVideoId(uri)
        if (fromEntity.length == 11 && fromEntity.matches(Regex("^[a-zA-Z0-9_-]{11}$"))) {
            return fromEntity
        }
        return if (uri.startsWith("youtube://")) uri.removePrefix("youtube://") else null
    }

    private fun normalizeId(id: String): String {
        var clean = id.trim()
        if (clean.startsWith("song:")) {
            clean = clean.removePrefix("song:")
        }
        return when {
            clean.startsWith("youtube_") -> clean.substringAfter("youtube_")
            clean.startsWith("youtube://") -> clean.substringAfter("youtube://")
            clean.startsWith("monochrome_") -> clean.substringAfter("monochrome_")
            else -> clean
        }
    }

    /**
     * True while the user is playing on-device music (local files / downloaded playlist) or
     * Local Mode is on. Online radio songs have no audio offline, so they must never be
     * appended to such a queue.
     */
    @Volatile
    var offlineSessionActive: Boolean = false

    private suspend fun isAutoQueueEnabled(): Boolean {
        if (offlineSessionActive) return false
        val localMode = runCatching {
            withTimeoutOrNull(SETTINGS_READ_TIMEOUT_MS) { userPreferencesRepository?.localModeEnabledFlow?.first() }
        }.getOrNull() ?: false
        if (localMode) return false
        val repo = datastoreRepository ?: return true
        return withTimeoutOrNull(SETTINGS_READ_TIMEOUT_MS) {
            repo.settings.first().autoQueueEnabled
        } ?: true
    }

    private fun hasInternet(): Boolean {
        val ctx = contextRef ?: return false
        return try {
            val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager
            val caps = cm?.getNetworkCapabilities(cm.activeNetwork)
            caps?.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
        } catch (e: Exception) {
            false
        }
    }

    internal fun shouldAllowYoutubeRadioFallback(
        spotifySeedingReady: Boolean,
        unavailableReason: String,
        allowYoutubeFallbackOn4xx: Boolean = false,
    ): Boolean = !spotifySeedingReady || unavailableReason == "disabled_or_disconnected" || allowYoutubeFallbackOn4xx

    fun computeRemainingUpcoming(player: Player): Int {
        val timeline = player.currentTimeline
        val count = timeline.windowCount
        if (count == 0) return 0
        val currentIndex = player.currentMediaItemIndex
        if (currentIndex == C.INDEX_UNSET) return 0
        return (count - currentIndex - 1).coerceAtLeast(0)
    }

    fun getDatabaseIdForYoutubeId(youtubeId: String): Long {
        return YouTubeIdUtils.toUnifiedYoutubeSongId(youtubeId)
    }
}

private data class SpotifyRefillSnapshot(
    val seedTitle: String,
    val seedArtist: String,
    val seedDurationMs: Long,
    val curMediaId: String?,
    val isCurrentItemSpotifyRecommendation: Boolean,
    val filterSnap: QueueFilterSnapshot,
)

private data class QueueFilterSnapshot(
    val existingIds: Set<String>,
    val existingVideoIds: Set<String>,
    val currentTrackSignature: String?,
    val currentVideoId: String?,
    val existingSignatures: Set<String>,
)
