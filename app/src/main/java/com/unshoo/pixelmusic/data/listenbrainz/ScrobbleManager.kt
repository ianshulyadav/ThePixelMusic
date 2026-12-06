package com.unshoo.pixelmusic.data.listenbrainz

import androidx.media3.common.MediaItem
import kotlinx.coroutines.*
import timber.log.Timber
import kotlin.math.min

/**
 * Times listens and sends them to ListenBrainz: a song counts once it has played for half its
 * length or [scrobbleDelaySeconds], whichever comes first, and "playing now" is sent as it starts.
 */
class ScrobbleManager(
    private val scope: CoroutineScope,
    var minSongDuration: Int = ListenBrainz.DEFAULT_SCROBBLE_MIN_SONG_DURATION,
    var scrobbleDelayPercent: Float = ListenBrainz.DEFAULT_SCROBBLE_DELAY_PERCENT,
    var scrobbleDelaySeconds: Int = ListenBrainz.DEFAULT_SCROBBLE_DELAY_SECONDS
) {
    private var scrobbleJob: Job? = null
    private var scrobbleRemainingMillis: Long = 0L
    private var scrobbleTimerStartedAt: Long = 0L
    private var songStartedAt: Long = 0L
    private var songStarted = false
    var useNowPlaying = true
    var scrobblingEnabled = false

    private var currentMediaItem: MediaItem? = null
    private var currentDurationMs: Long = 0L

    fun destroy() {
        scrobbleJob?.cancel()
        scrobbleRemainingMillis = 0L
        scrobbleTimerStartedAt = 0L
        songStartedAt = 0L
        songStarted = false
        currentMediaItem = null
        currentDurationMs = 0L
    }

    fun onSongStart(mediaItem: MediaItem, durationMs: Long) {
        val artist = mediaItem.mediaMetadata.artist?.toString() ?: ""
        val title = mediaItem.mediaMetadata.title?.toString() ?: ""
        if (artist.isBlank() || title.isBlank()) return

        currentMediaItem = mediaItem
        currentDurationMs = durationMs

        songStartedAt = System.currentTimeMillis() / 1000
        songStarted = true
        startScrobbleTimer(mediaItem, durationMs)
        if (scrobblingEnabled && useNowPlaying) {
            updateNowPlaying(mediaItem, durationMs)
        }
    }

    fun onSongResume(mediaItem: MediaItem) {
        currentMediaItem = mediaItem
        resumeScrobbleTimer(mediaItem)
    }

    fun onSongPause() {
        pauseScrobbleTimer()
    }

    fun onSongStop() {
        stopScrobbleTimer()
        songStarted = false
        currentMediaItem = null
        currentDurationMs = 0L
    }

    private fun startScrobbleTimer(mediaItem: MediaItem, durationMs: Long) {
        scrobbleJob?.cancel()
        scrobbleJob = null
        
        val durationSec = (durationMs / 1000).toInt()
        if (durationSec <= minSongDuration) {
            Timber.tag("ScrobbleManager").d("Song too short to scrobble: ${durationSec}s <= min ${minSongDuration}s")
            return
        }

        val threshold = durationSec * 1000L * scrobbleDelayPercent
        scrobbleRemainingMillis = min(threshold.toLong(), scrobbleDelaySeconds * 1000L)

        if (scrobbleRemainingMillis <= 0) {
            if (scrobblingEnabled) {
                scrobbleSong(mediaItem, durationMs)
            }
            return
        }
        scrobbleTimerStartedAt = System.currentTimeMillis()
        scrobbleJob = scope.launch {
            delay(scrobbleRemainingMillis)
            if (scrobblingEnabled) {
                scrobbleSong(mediaItem, durationMs)
            }
            scrobbleJob = null
        }
    }

    private fun pauseScrobbleTimer() {
        scrobbleJob?.cancel()
        scrobbleJob = null
        if (scrobbleTimerStartedAt != 0L) {
            val elapsed = System.currentTimeMillis() - scrobbleTimerStartedAt
            scrobbleRemainingMillis -= elapsed
            if (scrobbleRemainingMillis < 0) scrobbleRemainingMillis = 0
            scrobbleTimerStartedAt = 0L
        }
    }

    private fun resumeScrobbleTimer(mediaItem: MediaItem) {
        if (scrobbleRemainingMillis <= 0) return
        if (scrobbleJob != null) return // Already running, do not reset/extend
        scrobbleTimerStartedAt = System.currentTimeMillis()
        scrobbleJob = scope.launch {
            delay(scrobbleRemainingMillis)
            if (scrobblingEnabled) {
                scrobbleSong(mediaItem, currentDurationMs)
            }
            scrobbleJob = null
        }
    }

    private fun stopScrobbleTimer() {
        scrobbleJob?.cancel()
        scrobbleJob = null
        scrobbleRemainingMillis = 0
    }

    private fun scrobbleSong(mediaItem: MediaItem, durationMs: Long) {
        val artist = mediaItem.mediaMetadata.artist?.toString() ?: ""
        val title = mediaItem.mediaMetadata.title?.toString() ?: ""
        val album = mediaItem.mediaMetadata.albumTitle?.toString()
        val listenedAt = songStartedAt

        scope.launch {
            if (ListenBrainz.token.isNullOrEmpty()) {
                Timber.tag("ScrobbleManager").d("No ListenBrainz token set; skipping listen")
                return@launch
            }
            ListenBrainz.submitListen(
                artist = artist,
                track = title,
                listenedAt = listenedAt,
                album = album,
                durationMs = durationMs,
            ).onSuccess {
                Timber.tag("ScrobbleManager").d("Submitted listen: $title by $artist")
            }.onFailure { e ->
                Timber.tag("ScrobbleManager").e(e, "Failed to submit listen: $title")
            }
        }
    }

    private fun updateNowPlaying(mediaItem: MediaItem, durationMs: Long) {
        val artist = mediaItem.mediaMetadata.artist?.toString() ?: ""
        val title = mediaItem.mediaMetadata.title?.toString() ?: ""
        val album = mediaItem.mediaMetadata.albumTitle?.toString()

        scope.launch {
            if (ListenBrainz.token.isNullOrEmpty()) return@launch
            ListenBrainz.submitPlayingNow(
                artist = artist,
                track = title,
                album = album,
                durationMs = durationMs,
            ).onFailure { e ->
                Timber.tag("ScrobbleManager").e(e, "Failed to send playing now: $title")
            }
        }
    }

    fun onPlayerStateChanged(isPlaying: Boolean, mediaItem: MediaItem?, durationMs: Long) {
        if (mediaItem == null) {
            onSongStop()
            return
        }

        val artist = mediaItem.mediaMetadata.artist?.toString() ?: ""
        val title = mediaItem.mediaMetadata.title?.toString() ?: ""
        if (artist.isBlank() || title.isBlank()) {
            onSongStop()
            return
        }

        if (isPlaying) {
            val isSameSong = currentMediaItem?.mediaId == mediaItem.mediaId
            val needsStart = !songStarted || !isSameSong || (currentDurationMs <= minSongDuration * 1000L && durationMs > minSongDuration * 1000L)
            if (needsStart) {
                onSongStart(mediaItem, durationMs)
            } else {
                onSongResume(mediaItem)
            }
        } else {
            onSongPause()
        }
    }
}
