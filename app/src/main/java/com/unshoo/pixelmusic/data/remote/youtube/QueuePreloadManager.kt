package com.unshoo.pixelmusic.data.remote.youtube

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import com.unshoo.pixelmusic.data.model.youtube.Song
import com.unshoo.pixelmusic.data.service.player.DualPlayerEngine
import com.unshoo.pixelmusic.data.service.player.PlaybackBuffer
import com.unshoo.pixelmusic.data.lossless.LosslessStreamResolver
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import coil.annotation.ExperimentalCoilApi
import coil.imageLoader
import java.io.File

@OptIn(UnstableApi::class, ExperimentalCoilApi::class)
object QueuePreloadManager {

    private var preloadJob: Job? = null
    private var scope: CoroutineScope? = null
    private var appContext: Context? = null
    private var settingsJob: Job? = null
    private var lookahead = 0
    private var playerRef: Player? = null
    private var engineRef: DualPlayerEngine? = null

    private val playerListener = object : Player.Listener {
        override fun onTimelineChanged(timeline: androidx.media3.common.Timeline, reason: Int) {
            if (reason == Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED) triggerPreload()
        }

        override fun onEvents(player: Player, events: Player.Events) {
            if (player !== playerRef) return
            if (events.containsAny(
                    Player.EVENT_IS_PLAYING_CHANGED,
                    Player.EVENT_MEDIA_ITEM_TRANSITION,
                    Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED,
                    Player.EVENT_REPEAT_MODE_CHANGED,
                    Player.EVENT_PLAY_WHEN_READY_CHANGED,
                )
            ) triggerPreload()
        }
    }

    fun attach(
        player: Player,
        context: Context,
        datastoreRepo: DatastoreRepository,
        coroutineScope: CoroutineScope,
        engine: DualPlayerEngine,
    ) {
        scope = coroutineScope
        appContext = context.applicationContext
        engineRef = engine
        updatePlayer(player)
        settingsJob?.cancel()
        settingsJob = coroutineScope.launch(Dispatchers.Main.immediate) {
            datastoreRepo.settings.map {
                if (it.preloadQueueEnabled) it.preloadQueueSize.coerceIn(0, 30) else 0
            }.distinctUntilChanged().collect {
                lookahead = it
                triggerPreload()
            }
        }
    }

    fun detach(player: Player?) {
        playerRef?.removeListener(playerListener)
        if (player !== playerRef) player?.removeListener(playerListener)
        settingsJob?.cancel()
        settingsJob = null
        preloadJob?.cancel()
        preloadJob = null
        engineRef?.setQueuePreloadEnabled(false)
        playerRef = null
        lookahead = 0
        scope = null
        appContext = null
        engineRef = null
    }

    fun updatePlayer(newPlayer: Player) {
        if (playerRef === newPlayer) return
        playerRef?.removeListener(playerListener)
        playerRef = newPlayer
        newPlayer.addListener(playerListener)
        triggerPreload()
    }

    internal fun refresh() {
        // A new source or network policy invalidates audio prepared under the old policy.
        engineRef?.setQueuePreloadEnabled(false)
        triggerPreload()
    }

    private fun triggerPreload() {
        val currentScope = scope ?: return
        val player = playerRef ?: return
        val ctx = appContext ?: return
        val engine = engineRef ?: return
        preloadJob?.cancel()
        val timeline = player.currentTimeline
        val currentIndex = player.currentMediaItemIndex
        if (lookahead == 0 || player.repeatMode == Player.REPEAT_MODE_ONE) {
            engine.setQueuePreloadEnabled(false)
            if (lookahead == 0 && player.isPlaying && player.repeatMode != Player.REPEAT_MODE_ONE) {
                val next = player.nextMediaItemIndex
                if (next !in 0 until player.mediaItemCount || next == currentIndex) return
                val item = player.getMediaItemAt(next)
                when (item.localConfiguration?.uri?.scheme) {
                    null, "content", "file", "telegram", "gdrive" -> return
                }
                val videoId = engine.youtubeIdOf(item) ?: return
                preloadJob = currentScope.launch(Dispatchers.Main.immediate) {
                    // One delayed check, no polling or audio/artwork downloads with preload off.
                    delay(3_000L)
                    if (playerRef !== player || !player.isPlaying || player.nextMediaItemIndex != next ||
                        player.getMediaItemAt(next).mediaId != item.mediaId ||
                        !hasPlaybackReserve(engine.bufferedAheadMs, player.bufferedPosition, player.duration)
                    ) return@launch
                    try {
                        withContext(Dispatchers.IO) { YoutubeHelper.warmNextUrl(ctx, videoId) }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        // Speculative metadata must never fail active playback.
                    }
                }
            }
            return
        }
        engine.pauseQueuePreload()
        if (!player.isPlaying) return
        val indices = upcomingIndices(currentIndex, timeline.windowCount, lookahead) { index ->
            timeline.getNextWindowIndex(index, player.repeatMode, player.shuffleModeEnabled)
        }
        val nextIndex = indices.firstOrNull() ?: return
        preloadJob = currentScope.launch(Dispatchers.Main.immediate) {
            // Give the current song the connection first. A pause, stall or queue edit
            // cancels this job through the listener, including its artwork requests.
            delay(750L) // Debounce rapid skips, then let the actual reserve decide.
            suspend fun waitForBuffer() {
                while (player.isPlaying && !hasPlaybackReserve(
                        engine.bufferedAheadMs, player.bufferedPosition, player.duration
                    )
                ) delay(500L)
            }
            waitForBuffer()
            if (!player.isPlaying) return@launch

            suspend fun preloadSlot(i: Int, includeArtworkAsync: Boolean) {
                if (playerRef !== player || i !in 0 until player.mediaItemCount) return
                val mediaItem = player.getMediaItemAt(i)
                val uri = mediaItem.localConfiguration?.uri ?: return
                if (uri.scheme in setOf("content", "file")) return
                if (uri.scheme == "telegram" || uri.scheme == "gdrive") {
                    if (i == nextIndex) engine.resolveCloudUri(uri, isNextInQueue = true, lockForActivePlayback = false)
                    return
                }
                val videoId = engine.youtubeIdOf(mediaItem) ?: return

                val durMs = mediaItem.mediaMetadata.extras
                    ?.getLong(com.unshoo.pixelmusic.utils.MediaItemBuilder.EXTERNAL_EXTRA_DURATION, 0L) ?: 0L
                val rawArtworkUri = com.unshoo.pixelmusic.utils.MediaItemBuilder.resolveArtworkUri(
                    mediaItem.mediaMetadata.extras?.getString(com.unshoo.pixelmusic.utils.MediaItemBuilder.EXTERNAL_EXTRA_ALBUM_ART)
                        ?: mediaItem.mediaMetadata.artworkUri?.toString(),
                    mediaItem.mediaId,
                    videoId
                )
                val upgradedThumb = upgradeThumbnailUrlToHighQuality(rawArtworkUri)
                    ?.takeIf { it.startsWith("http", ignoreCase = true) }
                val song = Song(
                    youtubeId = videoId,
                    title = mediaItem.mediaMetadata.title?.toString() ?: "",
                    artist = mediaItem.mediaMetadata.artist?.toString() ?: "",
                    album = mediaItem.mediaMetadata.albumTitle?.toString(),
                    duration = if (durMs > 0L) (durMs / 1_000L).toString() else "",
                    thumbnailHref = upgradedThumb.orEmpty()
                )

                val isImmediateNext = (i == nextIndex)
                if (includeArtworkAsync && (!rawArtworkUri.isNullOrBlank() || song.thumbnailHref.isNotBlank())) {
                    launch(Dispatchers.IO) {
                        if (isImmediateNext && !rawArtworkUri.isNullOrBlank()) {
                            com.unshoo.pixelmusic.presentation.components.prefetchSmartImage(
                                ctx,
                                rawArtworkUri,
                                com.unshoo.pixelmusic.presentation.components.PlayerCoverTargetSize
                            )
                            com.unshoo.pixelmusic.presentation.components.blur.ArtworkGaussianBlur.load(
                                ctx,
                                rawArtworkUri
                            )
                        }
                        if (song.thumbnailHref.isNotBlank()) {
                            cacheArtworkIfMissing(ctx, videoId, song.thumbnailHref)
                        }
                    }
                }

                try {
                    // Resolve the full provider chain only for the actual next song. Short-lived
                    // lossless links would expire before the rest of the queue reaches playback.
                    val streamUrl = withContext(Dispatchers.IO) {
                        if (!isImmediateNext && LosslessStreamResolver.resultFor(videoId)?.let {
                                LosslessStreamResolver.isFreshUri(it.uri)
                            } == true) return@withContext null
                        // A background lookup holds the same per-song mutex as a user tap.
                        val budget = if (isImmediateNext) YoutubeHelper.LOSSLESS_INLINE_BUDGET_MS + 8_000L else 5_000L
                        withTimeoutOrNull(budget) {
                            YoutubeHelper.getSongPlayerUrl(
                                ctx, song, allowLocal = false,
                                allowLossless = isImmediateNext, isNextInQueue = isImmediateNext,
                            )
                        }
                    } ?: return
                    if (!isImmediateNext || streamUrl.isBlank() || playerRef !== player ||
                        player.nextMediaItemIndex != i || player.getMediaItemAt(i).mediaId != mediaItem.mediaId
                    ) return
                    if (streamUrl.startsWith("http") || LosslessStreamResolver.isLosslessUri(streamUrl)) {
                        engine.cachePreloadedStreamUri("youtube://$videoId", Uri.parse(streamUrl))
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failure: Exception) {
                    timber.log.Timber.tag("QueuePreload").d("Could not preload %s (%s)", videoId, failure.javaClass.simpleName)
                }
            }

            preloadSlot(nextIndex, includeArtworkAsync = true)
            waitForBuffer()
            if (!player.isPlaying) return@launch
            if (playerRef !== player || player.nextMediaItemIndex != nextIndex) return@launch
            engine.setQueuePreloadEnabled(true)
            // Refresh a short-lived URL near the transition, including after a seek.
            val nextId = engine.youtubeIdOf(player.getMediaItemAt(nextIndex))
            if (nextId != null && (player.duration <= 0L || player.duration - player.currentPosition > 30_000L)) launch {
                while (playerRef === player && player.nextMediaItemIndex == nextIndex) {
                    val remaining = player.duration - player.currentPosition
                    if (player.duration <= 0L) {
                        delay(5_000L)
                        continue
                    }
                    if (remaining <= 30_000L) {
                        val previous = LosslessStreamResolver.resultFor(nextId)
                        if (previous == null || !LosslessStreamResolver.isFreshUri(previous.uri)) {
                            preloadSlot(nextIndex, includeArtworkAsync = false)
                        }
                        break
                    }
                    delay(((remaining - 30_000L) / player.playbackParameters.speed).toLong().coerceIn(500L, 5_000L))
                }
            }
            // Deeper slots warm URLs only. Never let them compete with a rebuffer.
            for (index in indices.drop(1)) {
                waitForBuffer()
                if (!player.isPlaying) return@launch
                preloadSlot(index, includeArtworkAsync = true)
            }
        }
    }

    @kotlin.OptIn(ExperimentalCoilApi::class)
    private suspend fun cacheArtworkIfMissing(ctx: Context, videoId: String, thumbnailUrl: String) {
        try {
            val imageDir = PixelMusicHelper.getDownloadDirectory(
                ctx,
                Constants.Downloads.THUMBNAILS_FOLDER
            )
            val destFile = File(imageDir, "$videoId.jpg")
            if (destFile.exists() && destFile.length() > 0L) return

            // Reuse Coil's disk cache before touching the network.
            val diskCache = ctx.imageLoader.diskCache
            if (diskCache != null) {
                for (candidate in com.unshoo.pixelmusic.data.image.YouTubeThumbnailCache.fallbackCandidates(thumbnailUrl)) {
                    val copied = diskCache.openSnapshot(candidate)?.use { snapshot ->
                        val cachedFile = snapshot.data.toFile()
                        if (cachedFile.exists() && cachedFile.length() > 0L) {
                            cachedFile.copyTo(destFile, overwrite = true)
                            true
                        } else false
                    } ?: false
                    if (copied) return
                }
            }

            val artBytes = PixelMusicHelper.fetchArtworkBytes(thumbnailUrl)
            if (artBytes != null && artBytes.isNotEmpty()) {
                destFile.writeBytes(artBytes)
            }
        } catch (_: Exception) {
        }
    }
}

internal fun hasPlaybackReserve(aheadMs: Long, bufferedMs: Long, durationMs: Long): Boolean =
    aheadMs >= PlaybackBuffer.MIN_MS || (durationMs > 0L && bufferedMs >= durationMs)

// Follow Media3's timeline rather than assuming contiguous queue indices. Stop at wraparound.
internal fun upcomingIndices(current: Int, count: Int, limit: Int, next: (Int) -> Int): List<Int> {
    if (current !in 0 until count || limit <= 0) return emptyList()
    val result = mutableListOf<Int>()
    var index = current
    while (result.size < limit && result.size < count - 1) {
        index = next(index)
        if (index !in 0 until count || index == current || index in result) break
        result.add(index)
    }
    return result
}
