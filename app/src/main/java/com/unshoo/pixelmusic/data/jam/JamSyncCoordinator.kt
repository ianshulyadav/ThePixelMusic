package com.unshoo.pixelmusic.data.jam

import unshoo.ianshulyadav.pixelmusic.innertube.models.filterVideo
import unshoo.ianshulyadav.pixelmusic.innertube.models.SongItem
import unshoo.ianshulyadav.pixelmusic.innertube.YouTube
import com.unshoo.pixelmusic.data.remote.youtube.toNativeSong
import com.unshoo.pixelmusic.data.lossless.LosslessStreamResolver
import com.unshoo.pixelmusic.data.jam.model.JamTrackSource
import com.unshoo.pixelmusic.data.jam.model.JamQueueItem
import android.os.SystemClock
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import com.unshoo.pixelmusic.data.jam.model.JamAudioOutputMode
import com.unshoo.pixelmusic.data.jam.model.JamControlAction
import com.unshoo.pixelmusic.data.jam.model.JamPlaybackState
import com.unshoo.pixelmusic.data.jam.model.JamRole
import com.unshoo.pixelmusic.data.jam.model.JamRoom
import com.unshoo.pixelmusic.data.jam.model.toSong
import com.unshoo.pixelmusic.data.media.MediaMapper
import com.unshoo.pixelmusic.data.model.Song
import com.unshoo.pixelmusic.data.service.player.DualPlayerEngine
import com.unshoo.pixelmusic.presentation.viewmodel.PlaybackStateHolder
import com.unshoo.pixelmusic.utils.MediaItemBuilder
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

/**
 * Runs Jam playback sync for the lifetime of the music service (not a screen), so a Jam keeps
 * working when the app's UI is closed while music plays.
 *
 * - Host: watches the service player and publishes playback/queue changes (including seeks)
 *   through [JamManager]; executes authorized guest control actions on the player.
 * - Guest: reconciles the local player with the host's room (queue, track, play/pause) and
 *   keeps position phase-locked with small speed nudges and rate-limited hard seeks.
 *
 * Everything touches the player on the main thread. It works on [DualPlayerEngine.masterPlayer]
 * directly and re-reads it each time, because the engine can swap its player instance.
 */
@Singleton
class JamSyncCoordinator @Inject constructor(
    private val jamManager: JamManager,
    private val engine: DualPlayerEngine,
    private val mediaMapper: MediaMapper,
    private val playbackStateHolder: PlaybackStateHolder
) {
    companion object {
        private const val TAG = "PixelMusic-JamSync"
        private const val HOST_POLL_MS = 500L
        private const val HOST_HEARTBEAT_MS = 5_000L
        private const val HARD_SEEK_COOLDOWN_MS = 20_000L
        /** After a hard seek, give the player this long to buffer before measuring drift again. */
        private const val SEEK_SETTLE_MS = 2_500L
        /** A seek lands slightly late (decoder restart), so aim a little ahead. */
        private const val SEEK_LEAD_MS = 120L
        /** Versions whose lengths differ more than this are treated as different cuts. */
        private const val VERSION_MISMATCH_MS = 3_000L
        /** Longer "durations" are placeholders for an unknown length, not a real song length. */
        private const val MAX_PLAUSIBLE_DURATION_MS = 2L * 60 * 60 * 1000
        /** A host update this far from our position is a seek (or a skip): follow it at once. */
        private const val EVENT_JUMP_LAN_MS = 800L
        private const val EVENT_JUMP_ONLINE_MS = 1_500L
        private const val QUEUE_REBUILD_RETRY_MS = 10_000L
        private const val PLAY_REQUEST_DEBOUNCE_MS = 1_500L
        private const val DRIFT_TICK_MS = 1_000L
        private const val MIRROR_TICK_MS = 500L
    }

    private var scope: CoroutineScope? = null

    /**
     * Called when [keepsServiceInForeground] may have changed, so the service can re-evaluate its
     * foreground state while the app is still in the foreground (Android only lets a background
     * app *start* a foreground service in narrow cases).
     */
    @Volatile var onKeepAliveChanged: (() -> Unit)? = null

    /**
     * While a Jam is active the player can be resumed remotely (a guest's play request, or the
     * host's playback for a guest) with no UI or media-button involved. Android refuses to start
     * a foreground service from the background then, so the music service must not leave the
     * foreground when paused — otherwise the system (or a Samsung Recents swipe) kills it.
     */
    fun keepsServiceInForeground(): Boolean = jamManager.currentRole.value != JamRole.NONE
    private val player: Player get() = engine.masterPlayer

    // ---- guest state ----
    private var lastSpeed = 1f
    private var lastHardSeekAtMs = 0L
    private var lastDriftLogAtMs = 0L
    private var lastPlayRequestAtMs = 0L
    private var lastQueueRebuildSignature = 0
    private var lastQueueRebuildAtMs = 0L
    private var savedRepeatMode: Int? = null
    private var queueRebuildJob: Job? = null

    // ---- host state ----
    private var lastHostSignature: List<Any?>? = null
    private var lastQueueSignature = 0
    private var cachedQueue: List<Song> = emptyList()
    private var lastHostPositionMs = 0L
    private var lastHostSampleAtMs = 0L
    private var lastHeartbeatAtMs = 0L

    /**
     * Another app took the host's audio (a call, a video, another music app). Like Spotify's Jam,
     * the Jam keeps playing for everyone: the host keeps publishing a running clock, and when the
     * host's player gets the audio back it jumps to where the Jam is.
     */
    private var hostVirtualPlay = false
    private var virtualAnchorPosMs = 0L
    private var virtualAnchorAtMs = 0L
    private var hostWasPlaying = false
    /** The host stalled while loading and should jump to the Jam's clock once it can play. */
    private var hostCatchUpPending = false
    /** Where this phone's own position froze when the stall began. */
    private var stallRawPositionMs = 0L

    private fun virtualPositionMs(now: Long = SystemClock.elapsedRealtime()): Long =
        virtualAnchorPosMs + (now - virtualAnchorAtMs)

    // ---- guest: skip room updates that change nothing we act on ----
    private var lastGuestRoomKey: Any? = null

    // ---- guest: each guest plays with its OWN audio settings (lossless or not) ----
    /** Host-only tracks (a file on the host's phone): our YouTube stand-in, or null if none found. */
    private val substitutes = java.util.concurrent.ConcurrentHashMap<String, java.util.Optional<Song>>()
    private val substituteSearches = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    private val substitutesVersion = kotlinx.coroutines.flow.MutableStateFlow(0)
    /** Tracks whose version here is a different cut than the host's (length differs). */
    private val versionMismatch = java.util.concurrent.ConcurrentHashMap<String, Int>()

    /**
     * The song this guest plays for a host queue item. YouTube and JioSaavn tracks resolve with
     * this phone's own settings (a lossless guest gets lossless). A file that only exists on the
     * host is replaced by the best YouTube match for its title and artist.
     */
    private fun guestSongFor(item: JamQueueItem): Song {
        val original = item.toSong()
        // A stand-in we already switched to (e.g. JioSaavn failed here) wins.
        substitutes[item.trackId]?.orElse(null)?.let { return it }
        if (isPlayableHere(item)) return original
        substitutes[item.trackId]?.let { found -> return found.orElse(original) }
        if (substituteSearches.add(item.trackId)) {
            scope?.launch(Dispatchers.IO) {
                val match = runCatching { searchYoutubeMatch(item.title, item.artist) }.getOrNull()
                substitutes[item.trackId] = java.util.Optional.ofNullable(match)
                Timber.tag(TAG).i("Stand-in for host-only \"%s\": %s", item.title, match?.id ?: "none")
                substitutesVersion.value++
            }
        }
        return original
    }

    /**
     * The guest's stream for a host track failed (e.g. JioSaavn unreachable from this network or
     * region): look the song up on YouTube and play that instead. Once per track.
     */
    private fun replaceFailedTrack(item: JamQueueItem) {
        if (substitutes.containsKey(item.trackId) || !substituteSearches.add(item.trackId)) return
        Timber.tag(TAG).w("\"%s\" won't play here; looking for it on YouTube", item.title)
        scope?.launch(Dispatchers.IO) {
            val match = runCatching { searchYoutubeMatch(item.title, item.artist) }.getOrNull()
            substitutes[item.trackId] = java.util.Optional.ofNullable(match)
            if (match != null) {
                jamManager.showNotice("\"${item.title}\" isn't available here, playing it from YouTube.")
                lastGuestRoomKey = null
                substitutesVersion.value++
            }
        }
    }

    private fun isPlayableHere(item: JamQueueItem): Boolean {
        if (JamTrackSource.youtubeIdOf(item.trackId, item.contentUri, item.youtubeId) != null) return true
        val uri = item.contentUri.orEmpty()
        return uri.startsWith("http://") || uri.startsWith("https://") || uri.startsWith("saavn:")
    }

    private suspend fun searchYoutubeMatch(title: String, artist: String): Song? {
        if (title.isBlank()) return null
        val result = YouTube.search("$title $artist", YouTube.SearchFilter.FILTER_SONG).getOrNull()
        val songs = result?.items?.filterIsInstance<SongItem>()?.filterVideo(true).orEmpty()
        val best = songs.firstOrNull {
            it.endpoint?.watchEndpointMusicSupportedConfigs?.watchEndpointMusicConfig?.musicVideoType == "MUSIC_VIDEO_TYPE_ATV"
        } ?: songs.firstOrNull()
        return best?.toNativeSong()
    }

    fun start() {
        if (scope != null) return
        val newScope = CoroutineScope(
            SupervisorJob() + Dispatchers.Main.immediate +
                CoroutineExceptionHandler { _, e -> Timber.tag(TAG).e(e, "Jam sync error") }
        )
        scope = newScope
        Timber.tag(TAG).i("Jam sync coordinator started")

        newScope.launch { hostLoop() }
        newScope.launch { jamManager.onHostControlAction.collect { executeHostAction(it) } }
        newScope.launch { guestRoomLoop() }
        newScope.launch { guestDriftLoop() }
        newScope.launch { roleAndOutputModeLoop() }
        newScope.launch { hostDeviceMirrorLoop() }
    }

    /**
     * "Listen on host's device": this phone plays nothing (the local player stays paused, so no
     * streaming), but the player UI should still show the host's track, play state and a moving
     * seek bar. Feed the UI state straight from the room instead of from the local player.
     */
    private suspend fun hostDeviceMirrorLoop() {
        combine(jamManager.currentRole, jamManager.guestAudioOutputMode) { role, mode ->
            role == JamRole.GUEST && mode == JamAudioOutputMode.HOST_DEVICE
        }.distinctUntilChanged().collectLatest { mirroring ->
            if (!mirroring) return@collectLatest
            // Snapshot what the local player was showing, to put back when mirroring ends.
            val saved = playbackStateHolder.stablePlayerState.value
            val savedPosition = playbackStateHolder.currentPosition.value
            try {
                while (currentCoroutineIsActive()) {
                    mirrorHostPlayback()
                    delay(MIRROR_TICK_MS)
                }
            } finally {
                // Leaving the Jam / switching to this-device output: restore the local view.
                // (Switching to this device then loads the host queue, which updates it again.)
                playbackStateHolder.setRemoteMirror(null, 0L)
                playbackStateHolder.updateStablePlayerState {
                    it.copy(
                        currentSong = saved.currentSong,
                        isPlaying = false,
                        playWhenReady = false,
                        totalDuration = saved.totalDuration,
                        isBuffering = false
                    )
                }
                playbackStateHolder.setCurrentPosition(savedPosition)
            }
        }
    }

    private fun mirrorHostPlayback() {
        val room = jamManager.currentRoom.value ?: return
        val playback = room.playback ?: return
        if (playback.trackId.isBlank()) return
        val song = room.hostQueueList.firstOrNull { it.trackId == playback.trackId }?.toSong() ?: return
        val duration = playback.durationMs.takeIf { it > 0L } ?: song.duration
        playbackStateHolder.setRemoteMirror(
            PlaybackStateHolder.RemoteMirror(song, playback.isPlaying, duration),
            mirrorPosition(playback)
        )
    }

    /**
     * Like [targetPosition] but without its 5 s cap: online hosts only re-publish every ~20 s
     * while nothing changes, and a capped estimate froze the seek bar between updates.
     */
    private fun mirrorPosition(playback: JamPlaybackState): Long {
        if (!playback.isPlaying) return playback.positionMs.coerceAtLeast(0L)
        val elapsed = if (jamManager.isDirectLocalWifi.value && playback.hostClockMs > 0L) {
            System.currentTimeMillis() + jamManager.localClockOffset.value - playback.hostClockMs
        } else {
            System.currentTimeMillis() + jamManager.serverTimeOffset.value - playback.serverTimestamp
        }.coerceAtLeast(0L)
        val pos = playback.positionMs + elapsed
        return if (playback.durationMs > 0L) pos.coerceAtMost(playback.durationMs) else pos
    }

    fun stop() {
        scope?.cancel()
        scope = null
        setSpeed(1f)
        Timber.tag(TAG).i("Jam sync coordinator stopped")
    }

    // =========================================================================================
    // HOST
    // =========================================================================================

    /** Polls the player while hosting and publishes changes (works across engine player swaps). */
    private suspend fun hostLoop() {
        jamManager.currentRole.collectLatest { role ->
            if (role != JamRole.HOST) {
                lastHostSignature = null
                lastQueueSignature = 0
                hostVirtualPlay = false
                hostWasPlaying = false
                return@collectLatest
            }
            while (currentCoroutineIsActive()) {
                publishHostStateIfChanged()
                delay(HOST_POLL_MS)
            }
        }
    }

    private suspend fun currentCoroutineIsActive(): Boolean = kotlinx.coroutines.currentCoroutineContext().isActive

    private fun publishHostStateIfChanged() {
        val p = player
        val count = p.mediaItemCount
        val now = SystemClock.elapsedRealtime()
        var position = p.currentPosition.coerceAtLeast(0L)
        val rawPlaying = p.playWhenReady

        // Paused by another app: keep the Jam running for the guests.
        if (hostWasPlaying && !rawPlaying && now - engine.lastFocusLossPauseAtMs < 2_500L) {
            hostVirtualPlay = true
            virtualAnchorPosMs = position
            virtualAnchorAtMs = now
            Timber.tag(TAG).i("Host paused by another app; Jam continues at %d ms", position)
        }
        if (hostVirtualPlay && rawPlaying) {
            // Audio is back (focus regained, or the host pressed play): catch up with the Jam.
            hostVirtualPlay = false
            val target = virtualPositionMs(now)
            val duration = p.duration.takeIf { it > 0 } ?: Long.MAX_VALUE
            if (target < duration) {
                p.seekTo(target)
                position = target
            }
            Timber.tag(TAG).i("Host has audio again; caught up to %d ms", target)
        }
        if (hostVirtualPlay) {
            val duration = p.duration.takeIf { it > 0 } ?: Long.MAX_VALUE
            if (virtualPositionMs(now) >= duration) {
                if (p.hasNextMediaItem()) {
                    // The song "ended" in the Jam: move on, still silent on this phone.
                    p.seekToNextMediaItem()
                    virtualAnchorPosMs = 0L
                    virtualAnchorAtMs = now
                } else {
                    hostVirtualPlay = false
                }
            }
            position = if (hostVirtualPlay) virtualPositionMs(now) else position
        }
        hostWasPlaying = rawPlaying
        val isPlaying = rawPlaying || hostVirtualPlay
        val index = p.currentMediaItemIndex
        val shuffle = playbackStateHolder.stablePlayerState.value.isShuffleEnabled

        var queueHash = count
        for (i in 0 until count) queueHash = queueHash * 31 + p.getMediaItemAt(i).mediaId.hashCode()
        if (queueHash != lastQueueSignature) {
            cachedQueue = (0 until count).mapNotNull { mediaMapper.resolveSongFromMediaItem(p.getMediaItemAt(it)) }
        }

        // The Jam's clock: where playback should be if nothing stalled.
        val expected = if (lastHostSampleAtMs > 0 && isPlaying) {
            lastHostPositionMs + (now - lastHostSampleAtMs)
        } else {
            lastHostPositionMs
        }
        val state = p.playbackState
        val loading = rawPlaying && !hostVirtualPlay && state == Player.STATE_BUFFERING
        var seeked = false
        // Still the same stall? Compare against where this phone froze, not against the running
        // clock (which moves on while we're stuck, and would look like a seek backwards).
        val sameStall = hostCatchUpPending && abs(position - stallRawPositionMs) <= 1_500L
        if (loading && lastHostSampleAtMs > 0 && (sameStall || abs(position - expected) <= 1_500L)) {
            if (!hostCatchUpPending) stallRawPositionMs = position
            // This phone is still downloading (after a seek or a track change): its position
            // stands still, but the Jam must not. Keep the clock running for the guests instead
            // of pulling them back to where this phone is stuck; this phone catches up below.
            position = expected
            hostCatchUpPending = true
        } else {
            if (hostCatchUpPending && state == Player.STATE_READY && abs(position - stallRawPositionMs) <= 1_500L) {
                hostCatchUpPending = false
                val duration = p.duration.takeIf { it > 0 } ?: Long.MAX_VALUE
                if (position < expected - 800L && expected < duration) {
                    // Audio is ready again: jump this phone to the Jam's clock (not the reverse).
                    Timber.tag(TAG).i("Host caught up after loading: %d -> %d ms", position, expected)
                    p.seekTo(expected)
                    position = expected
                }
            }
            // A position jump that playback alone can't explain = a real seek.
            seeked = lastHostSampleAtMs > 0 && abs(position - expected) > 1_500L
            // A real seek starts fresh: any stall from before it no longer matters.
            if (seeked) hostCatchUpPending = false
        }
        lastHostPositionMs = position
        lastHostSampleAtMs = now

        val currentSong = (cachedQueue.getOrNull(index)
            ?: p.currentMediaItem?.let { mediaMapper.resolveSongFromMediaItem(it) })
            ?.let { song -> p.duration.takeIf { it > 0 && it != androidx.media3.common.C.TIME_UNSET }?.let { song.copy(duration = it) } ?: song }
        val signature = listOf(currentSong?.id, isPlaying, index, p.repeatMode, shuffle)

        when {
            signature != lastHostSignature || queueHash != lastQueueSignature -> {
                lastHostSignature = signature
                lastQueueSignature = queueHash
                lastHeartbeatAtMs = now
                jamManager.broadcastPlaybackStateAndQueue(
                    song = currentSong,
                    isPlaying = isPlaying,
                    positionMs = position,
                    queue = cachedQueue,
                    currentIndex = index,
                    repeatMode = p.repeatMode,
                    shuffleEnabled = shuffle
                )
            }
            seeked -> {
                lastHeartbeatAtMs = now
                jamManager.broadcastPlayback(currentSong, isPlaying, position, force = true)
            }
            isPlaying && now - lastHeartbeatAtMs >= HOST_HEARTBEAT_MS -> {
                lastHeartbeatAtMs = now
                jamManager.broadcastPlayback(currentSong, true, position)
            }
        }
    }

    /** Executes an already-authorized guest action on the host's player. */
    private suspend fun executeHostAction(action: JamControlAction) {
        if (jamManager.currentRole.value != JamRole.HOST) return
        val p = player
        when (action) {
            JamControlAction.Play -> resume()
            JamControlAction.Pause -> {
                if (hostVirtualPlay) {
                    // A guest paused while another app has the host's audio: freeze the Jam here.
                    val target = virtualPositionMs()
                    hostVirtualPlay = false
                    if (target < (p.duration.takeIf { it > 0 } ?: Long.MAX_VALUE)) p.seekTo(target)
                }
                if (p.playWhenReady) p.pause()
            }
            JamControlAction.SkipNext -> if (p.hasNextMediaItem()) p.seekToNextMediaItem()
            JamControlAction.SkipPrevious -> p.seekToPrevious()
            is JamControlAction.SeekTo -> p.seekTo(action.positionMs.coerceAtLeast(0L))
            is JamControlAction.SeekToIndex ->
                if (action.index in 0 until p.mediaItemCount) p.seekTo(action.index, action.positionMs.coerceAtLeast(0L))
            is JamControlAction.SeekToTrack -> {
                val idx = (0 until p.mediaItemCount).firstOrNull { p.getMediaItemAt(it).mediaId == action.trackId }
                if (idx != null) p.seekTo(idx, action.positionMs.coerceAtLeast(0L))
            }
            is JamControlAction.SetShuffle -> {
                val handler = jamManager.shuffleHandler
                if (handler != null) handler(action.enabled) else Timber.tag(TAG).w("Shuffle request ignored: no UI shuffle handler")
            }
            is JamControlAction.SetRepeatMode -> p.repeatMode = action.repeatMode
            is JamControlAction.MoveTrack -> {
                val ids = (0 until p.mediaItemCount).map { p.getMediaItemAt(it).mediaId }
                val from = ids.indexOf(action.trackId)
                val to = ids.indexOf(action.anchorTrackId)
                if (from >= 0 && to >= 0 && from != to) p.moveMediaItem(from, to)
            }
            is JamControlAction.RemoveTrack -> {
                val idx = (0 until p.mediaItemCount).firstOrNull { p.getMediaItemAt(it).mediaId == action.trackId }
                // Never cut the song that's playing for everyone.
                if (idx != null && idx != p.currentMediaItemIndex) p.removeMediaItem(idx)
            }
            is JamControlAction.AddTrack -> {
                val song = action.track.toSong()
                var item = MediaItemBuilder.build(song)
                item = withContext(Dispatchers.IO) { runCatching { engine.preResolveForPlayback(item) }.getOrDefault(item) }
                val target = player
                val insertAt = if ((action.isPlayNext || action.playNow) && target.mediaItemCount > 0) {
                    (target.currentMediaItemIndex + 1).coerceAtMost(target.mediaItemCount)
                } else {
                    target.mediaItemCount
                }
                target.addMediaItem(insertAt, item)
                if (action.playNow && target.mediaItemCount > 1) {
                    target.seekTo(insertAt, 0L)
                    if (target.playbackState == Player.STATE_IDLE || target.playbackState == Player.STATE_ENDED) target.prepare()
                    target.play()
                } else if (target.mediaItemCount == 1) {
                    target.prepare()
                    target.play()
                }
            }
        }
    }

    /** Start/resume playback, refreshing expired stream URLs first (mirrors the UI's resume path). */
    private suspend fun resume() {
        val p = player
        if (p.playWhenReady) return
        runCatching { engine.ensureFreshStreamForResume() }
        val target = player
        if (target.playbackState == Player.STATE_IDLE || target.playbackState == Player.STATE_ENDED) target.prepare()
        target.play()
    }

    // =========================================================================================
    // GUEST
    // =========================================================================================

    private fun isActiveGuest(): Boolean =
        jamManager.currentRole.value == JamRole.GUEST &&
            jamManager.guestAudioOutputMode.value != JamAudioOutputMode.HOST_DEVICE

    private fun amPending(room: JamRoom): Boolean =
        jamManager.getCurrentUserId()?.let { room.participants[it]?.isPending } == true

    /** Queue / track / play-pause reconciliation on every room update. */
    private suspend fun guestRoomLoop() {
        combine(jamManager.currentRoom, jamManager.hostAway, substitutesVersion) { room, away, _ -> room to away }.collectLatest { (room, hostAway) ->
            if (jamManager.currentRole.value != JamRole.GUEST || room == null) {
                lastGuestRoomKey = null
                return@collectLatest
            }
            // Room updates arrive often (every few ms over Wi-Fi) and mostly change nothing we
            // act on; rebuilding the queue each time made slow phones stutter.
            val key = listOf(room.hostQueueList, room.playback, room.currentIndex, amPending(room), hostAway, isActiveGuest(), substitutesVersion.value)
            if (key == lastGuestRoomKey) return@collectLatest
            lastGuestRoomKey = key
            if (!isActiveGuest() || amPending(room)) {
                applyPause()
                return@collectLatest
            }
            if (hostAway) {
                // Host lost connection: the music keeps playing here (the local queue carries on).
                // When the host is back, its fresh state arrives and we continue from there.
                return@collectLatest
            }
            val playback = room.playback ?: return@collectLatest
            val desiredQueue = room.hostQueueList
            if (desiredQueue.isEmpty()) return@collectLatest
            val p = player

            val songs = desiredQueue.map { guestSongFor(it) }
            val desiredIds = songs.map { it.id }
            val targetIndex = room.currentIndex
                .takeIf { it in desiredQueue.indices && desiredQueue[it].trackId == playback.trackId }
                ?: desiredQueue.indexOfFirst { it.trackId == playback.trackId }.takeIf { it >= 0 }
                ?: room.currentIndex.coerceIn(0, songs.lastIndex)

            // Guests follow the host's order and track changes: never repeat locally.
            if (p.repeatMode != Player.REPEAT_MODE_OFF) p.repeatMode = Player.REPEAT_MODE_OFF

            val localIds = (0 until p.mediaItemCount).map { p.getMediaItemAt(it).mediaId }
            if (desiredIds != localIds) {
                val signature = desiredIds.hashCode()
                val now = SystemClock.elapsedRealtime()
                val sameTrackLoaded = p.mediaItemCount > 0 && p.currentMediaItem?.mediaId == songs[targetIndex].id
                if (sameTrackLoaded) {
                    // Queue edited around the playing track: apply only the difference, audio keeps going.
                    applyQueueDiff(songs)
                    lastQueueRebuildSignature = signature
                } else if (signature != lastQueueRebuildSignature || now - lastQueueRebuildAtMs > QUEUE_REBUILD_RETRY_MS) {
                    lastQueueRebuildSignature = signature
                    lastQueueRebuildAtMs = now
                    lastHardSeekAtMs = 0L
                    loadHostQueue(songs, targetIndex, playback)
                }
                if (!playback.isPlaying) applyPause()
                return@collectLatest
            }

            if (targetIndex != p.currentMediaItemIndex && targetIndex < p.mediaItemCount) {
                p.seekTo(targetIndex, targetPosition(playback))
                lastHardSeekAtMs = SystemClock.elapsedRealtime()
            } else {
                // Same song: did the host seek? Follow right away (Spotify-style event sync).
                val target = targetPosition(playback)
                val threshold = if (jamManager.isDirectLocalWifi.value) EVENT_JUMP_LAN_MS else EVENT_JUMP_ONLINE_MS
                if (p.mediaItemCount > 0 && abs(p.currentPosition - target) > threshold) {
                    Timber.tag(TAG).i("Host seek: %d -> %d ms", p.currentPosition, target)
                    p.seekTo(target + if (playback.isPlaying) SEEK_LEAD_MS else 0L)
                    lastHardSeekAtMs = SystemClock.elapsedRealtime()
                }
            }
            if (playback.isPlaying) applyPlay() else applyPause()
        }
    }

    /**
     * Drift correction on its own ticker (not tied to room-update frequency, which is every 40 ms on
     * old LAN hosts or every few seconds online).
     */
    private suspend fun guestDriftLoop() {
        while (currentCoroutineIsActive()) {
            delay(DRIFT_TICK_MS)
            // While the host is away there's no live clock to follow: just keep playing.
            if (!isActiveGuest() || jamManager.hostAway.value) {
                setSpeed(1f)
                continue
            }
            val room = jamManager.currentRoom.value ?: continue
            val playback = room.playback ?: continue
            if (!playback.isPlaying || amPending(room)) {
                setSpeed(1f)
                continue
            }
            val p = player
            val hostItem = room.hostQueueList.firstOrNull { it.trackId == playback.trackId }
            val expectedId = hostItem?.let { guestSongFor(it).id }
            val current = p.currentMediaItem
            // This phone can't play the host's stream (JioSaavn blocked, link expired…): fall back.
            if (p.playerError != null && hostItem != null && current?.mediaId == expectedId &&
                JamTrackSource.classify(hostItem.trackId, hostItem.contentUri, hostItem.youtubeId) != JamTrackSource.YOUTUBE
            ) {
                replaceFailedTrack(hostItem)
                continue
            }
            if (p.playbackState != Player.STATE_READY || !p.playWhenReady || current?.mediaId != expectedId) {
                setSpeed(1f)
                continue
            }
            // Same song, different cut? (lossless album version vs a YouTube upload with an
            // intro, a stand-in match…) Then position-based sync would keep jumping.
            val hostDuration = playback.durationMs
            val myDuration = p.duration
            if (hostDuration in 1..MAX_PLAUSIBLE_DURATION_MS && myDuration > 0 &&
                abs(myDuration - hostDuration) > VERSION_MISMATCH_MS
            ) {
                val id = current!!.mediaId
                val isLosslessHere = LosslessStreamResolver.resultFor(id)?.let { LosslessStreamResolver.isLosslessUri(it.uri) } == true
                val tries = versionMismatch[id] ?: 0
                if (isLosslessHere && tries < 2) {
                    // Keep this guest's lossless choice in general; just not for a cut that
                    // can't stay in sync. Its normal stream for this one song.
                    versionMismatch[id] = tries + 1
                    Timber.tag(TAG).i("Different version (%d vs host %d ms); using the standard stream for this song", myDuration, hostDuration)
                    jamManager.showNotice("This song's lossless version is a different cut, so it plays in standard quality to stay in sync.")
                    engine.failoverLosslessToYoutube(current, reason = "Jam: different version than the host")
                    lastHardSeekAtMs = SystemClock.elapsedRealtime()
                    continue
                }
                if (tries < 10) {
                    versionMismatch[id] = 10
                    Timber.tag(TAG).i("Different version (%d vs host %d ms); playing along without corrections", myDuration, hostDuration)
                }
                // Nothing better to switch to: keep playing, don't fight it with seeks.
                setSpeed(1f)
                continue
            }
            val target = targetPosition(playback)
            val drift = p.currentPosition - target
            val absDrift = abs(drift)
            val isLan = jamManager.isDirectLocalWifi.value
            // Spotify-style: play at normal speed, never nudge the speed (each change restarts the
            // audio pipeline = audible stutter, worst on slow phones). Only jump when clearly
            // apart, rarely, and into audio that's already buffered so there's no gap.
            val jumpThreshold = if (isLan) 1_000L else 2_000L
            val now = SystemClock.elapsedRealtime()
            if (now - lastDriftLogAtMs > 15_000L) {
                lastDriftLogAtMs = now
                Timber.tag(TAG).d("drift=%d ms lan=%b", drift, isLan)
            }
            setSpeed(1f)
            if (now - lastHardSeekAtMs < SEEK_SETTLE_MS) continue
            if (absDrift > jumpThreshold && now - lastHardSeekAtMs > HARD_SEEK_COOLDOWN_MS) {
                val aim = target + SEEK_LEAD_MS
                val buffered = p.bufferedPosition
                // Behind: only jump if the destination is already downloaded (seamless), unless far off.
                val seamless = aim <= buffered - 1_500L || drift > 0
                if (seamless || absDrift > 6_000L) {
                    Timber.tag(TAG).i("Jump: drift %d ms (buffered to %d)", drift, buffered)
                    p.seekTo(aim)
                    lastHardSeekAtMs = now
                }
            }
        }
    }

    /** Leaving the Jam / host-device output: undo every local adjustment; save/restore repeat. */
    private suspend fun roleAndOutputModeLoop() {
        combine(jamManager.currentRole, jamManager.guestAudioOutputMode) { role, mode -> role to mode }
            .distinctUntilChanged()
            .collect { (role, mode) ->
                onKeepAliveChanged?.invoke()
                val isGuest = role == JamRole.GUEST
                if (isGuest && savedRepeatMode == null) {
                    savedRepeatMode = player.repeatMode
                } else if (!isGuest) {
                    savedRepeatMode?.let { saved ->
                        savedRepeatMode = null
                        if (player.repeatMode != saved) player.repeatMode = saved
                    }
                }
                if (!isGuest) {
                    substitutes.clear()
                    substituteSearches.clear()
                    versionMismatch.clear()
                }
                if (!isGuest || mode == JamAudioOutputMode.HOST_DEVICE) {
                    setSpeed(1f)
                    lastQueueRebuildSignature = 0
                    lastQueueRebuildAtMs = 0L
                    lastHardSeekAtMs = 0L
                    queueRebuildJob?.cancel()
                }
                if (isGuest && mode == JamAudioOutputMode.HOST_DEVICE) applyPause()
            }
    }

    private fun loadHostQueue(songs: List<Song>, targetIndex: Int, playback: JamPlaybackState) {
        // Guests play the host's exact order: turn off our app-level shuffle flag.
        if (playbackStateHolder.stablePlayerState.value.isShuffleEnabled) {
            playbackStateHolder.updateStablePlayerState { it.copy(isShuffleEnabled = false) }
        }
        queueRebuildJob?.cancel()
        queueRebuildJob = scope?.launch {
            val items = songs.map { MediaItemBuilder.build(it) }
            // Resolve just the target stream (like normal playback) so audio starts quickly.
            val resolved = withContext(Dispatchers.IO) {
                runCatching { engine.preResolveForPlayback(items, targetIndex) }.getOrDefault(items)
            }
            val p = player
            // Position computed at the moment we load, not when the update arrived.
            p.setMediaItems(resolved, targetIndex, targetPosition(playback))
            p.prepare()
            p.playWhenReady = playback.isPlaying
            Timber.tag(TAG).i("Loaded host queue (%d items) at index %d", resolved.size, targetIndex)
        }
    }

    /**
     * Makes the local timeline equal to the host's [songs] with the fewest edits: remove what's
     * extra, move what's out of place, insert what's missing. The playing item is never removed
     * or re-created (only moved), so audio is uninterrupted and the queue UI sees small, clean
     * changes instead of a full rebuild (which could show duplicates).
     */
    private fun applyQueueDiff(songs: List<Song>) {
        val p = player
        val desired = songs.map { it.id }
        val local = (0 until p.mediaItemCount).map { p.getMediaItemAt(it).mediaId }.toMutableList()
        val current = p.currentMediaItemIndex
        if (current !in local.indices || local[current] !in desired) {
            Timber.tag(TAG).w("Queue diff: playing item not in host queue; skipping")
            return
        }
        // 1. Remove extras (keep as many of each id as the host has; never the playing item).
        val budget = desired.groupingBy { it }.eachCount().toMutableMap()
        budget[local[current]] = (budget[local[current]] ?: 1) - 1
        val toRemove = local.indices.filter { i ->
            if (i == current) return@filter false
            val left = budget[local[i]] ?: 0
            if (left > 0) { budget[local[i]] = left - 1; false } else true
        }
        for (i in toRemove.asReversed()) {
            p.removeMediaItem(i)
            local.removeAt(i)
        }
        // 2. Walk the host order: move existing items into place, insert missing ones.
        for (j in desired.indices) {
            if (j < local.size && local[j] == desired[j]) continue
            val k = (j + 1 until local.size).firstOrNull { local[it] == desired[j] }
            if (k != null) {
                p.moveMediaItem(k, j)
                local.add(j, local.removeAt(k))
            } else {
                p.addMediaItem(j, MediaItemBuilder.build(songs[j]))
                local.add(j, desired[j])
            }
        }
        Timber.tag(TAG).d("Queue diff applied: -%d, now %d items", toRemove.size, local.size)
    }

    /** Host-side position "now", in the timestamp domain of the transport the state arrived on. */
    private fun targetPosition(playback: JamPlaybackState): Long {
        if (!playback.isPlaying) return playback.positionMs.coerceAtLeast(0L)
        val elapsed = if (jamManager.isDirectLocalWifi.value && playback.hostClockMs > 0L) {
            System.currentTimeMillis() + jamManager.localClockOffset.value - playback.hostClockMs
        } else {
            System.currentTimeMillis() + jamManager.serverTimeOffset.value - playback.serverTimestamp
        }.coerceIn(0L, 30_000L) // heartbeat is 5 s; allow for a few missed ones
        val pos = playback.positionMs + elapsed
        return if (playback.durationMs > 0L) pos.coerceAtMost(playback.durationMs) else pos
    }

    private suspend fun applyPlay() {
        if (player.playWhenReady) return
        val now = SystemClock.elapsedRealtime()
        if (now - lastPlayRequestAtMs < PLAY_REQUEST_DEBOUNCE_MS) return
        lastPlayRequestAtMs = now
        resume()
    }

    private fun applyPause() {
        setSpeed(1f)
        lastPlayRequestAtMs = 0L
        if (player.playWhenReady) player.pause()
    }

    private fun setSpeed(speed: Float) {
        if (lastSpeed == speed) return
        lastSpeed = speed
        runCatching { player.setPlaybackSpeed(speed) }
    }
}
