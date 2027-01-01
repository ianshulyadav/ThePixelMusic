package com.unshoo.pixelmusic.presentation.components.player

import android.view.Gravity
import android.view.TextureView
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import com.unshoo.pixelmusic.data.model.Song
import com.unshoo.pixelmusic.presentation.viewmodel.CanvasViewModel

/**
 * The canvas video URL for [song], or null when the setting is off, the song has none, or the
 * lookup failed. Looks up only while this is in composition, i.e. while the full player shows.
 */
@Composable
internal fun rememberCanvasVideoUrl(song: Song): String? {
    val viewModel: CanvasViewModel = hiltViewModel()
    val enabled by viewModel.enabled.collectAsStateWithLifecycle()
    val performanceMode = com.unshoo.pixelmusic.ui.theme.LocalPerformanceModeEnabled.current
    val context = LocalContext.current
    val mode by viewModel.sourceMode.collectAsStateWithLifecycle()
    val order by viewModel.sourceOrder.collectAsStateWithLifecycle()
    val url by produceState<String?>(initialValue = null, song.id, enabled, performanceMode, mode, order) {
        value = null
        if (enabled && !performanceMode && CanvasDeviceProfile.canPlayVideo(context)) {
            value = mode?.let { viewModel.canvasUrlFor(song, it, order) }
        }
    }
    return url
}

/**
 * Plays [videoUrl] muted and looping, center-cropped to fill this layer. Stays transparent until
 * the first frame is drawn, then fades in over whatever is underneath (the still cover).
 * Uses its own small player, which never takes audio focus, so music playback is untouched.
 */
@OptIn(UnstableApi::class)
@Composable
internal fun CanvasVideoLayer(videoUrl: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var firstFrameShown by remember(videoUrl) { mutableStateOf(false) }
    val alpha by animateFloatAsState(
        targetValue = if (firstFrameShown) 1f else 0f,
        animationSpec = tween(durationMillis = 450),
        label = "canvasAlpha"
    )

    val player = remember(videoUrl) {
        val maxSide = CanvasDeviceProfile.maxVideoSide(context)
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(
                DefaultMediaSourceFactory(
                    CacheDataSource.Factory()
                        .setCache(CanvasVideoCache.get(context))
                        // Tag every cached piece with this video, so it can be dropped as soon
                        // as the song changes (see CanvasVideoCache.release).
                        .setCacheKeyFactory { spec ->
                            CanvasVideoCache.keyFor(videoUrl, spec.key ?: spec.uri.toString())
                        }
                        .setUpstreamDataSourceFactory(DefaultDataSource.Factory(context))
                )
            )
            // The loops are a few seconds long: a small buffer keeps memory use low.
            .setLoadControl(
                DefaultLoadControl.Builder()
                    .setBufferDurationsMs(2_000, 8_000, 500, 1_000)
                    .build()
            )
            .build().apply {
            volume = 0f
            repeatMode = Player.REPEAT_MODE_ONE
            trackSelectionParameters = trackSelectionParameters.buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true)
                // Apple covers come in many sizes (360 to 2160 px square). Take the best one
                // up to what the screen can actually show, never more: a 2160 px video on a
                // 1080 px screen looks the same but costs four times the decoding work.
                .setMaxVideoSize(maxSide, maxSide)
                .setForceHighestSupportedBitrate(true)
                .build()
            setMediaItem(
                MediaItem.Builder()
                    .setUri(videoUrl)
                    // Apple animated covers are HLS playlists; Spotify canvases are plain MP4.
                    .apply { if (videoUrl.contains(".m3u8")) setMimeType(MimeTypes.APPLICATION_M3U8) }
                    .build()
            )
            prepare()
        }
    }
    val frame = remember(videoUrl) {
        AspectRatioFrameLayout(context).apply {
            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
            addView(TextureView(context).also { player.setVideoTextureView(it) })
        }
    }

    DisposableEffect(player, lifecycleOwner) {
        CanvasVideoCache.retain(videoUrl)
        val listener = object : Player.Listener {
            override fun onRenderedFirstFrame() {
                firstFrameShown = true
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.height > 0) {
                    frame.setAspectRatio(
                        videoSize.width * videoSize.pixelWidthHeightRatio / videoSize.height
                    )
                }
            }
        }
        player.addListener(listener)
        // Play only while the screen is visible.
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> player.play()
                Lifecycle.Event.ON_STOP -> player.pause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) player.play()
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            player.removeListener(listener)
            player.release()
            // The song is gone: free its cached video.
            CanvasVideoCache.release(videoUrl)
        }
    }

    AndroidView(
        factory = { ctx ->
            FrameLayout(ctx).apply {
                clipChildren = true
                (frame.parent as? FrameLayout)?.removeView(frame)
                addView(
                    frame,
                    FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        Gravity.CENTER
                    )
                )
            }
        },
        modifier = modifier.graphicsLayer { this.alpha = alpha }
    )
}

/**
 * Small disk cache for canvas videos. It only holds the video(s) on screen right now, so loops
 * replay from disk instead of downloading again; a video is deleted as soon as its song is no
 * longer shown, and anything left from an earlier run is deleted on first use.
 */
@OptIn(UnstableApi::class)
private object CanvasVideoCache {
    /** Safety cap; normally only one video (a few MB) is stored at a time. */
    private const val MAX_BYTES = 64L * 1024 * 1024
    private const val SEPARATOR = "|canvas|"

    @Volatile private var cache: SimpleCache? = null
    private val active = java.util.concurrent.ConcurrentHashMap<String, Int>()
    private val io = java.util.concurrent.Executors.newSingleThreadExecutor { r ->
        Thread(r, "CanvasVideoCache").apply { priority = Thread.MIN_PRIORITY }
    }

    fun get(context: android.content.Context): SimpleCache =
        cache ?: synchronized(this) {
            cache ?: SimpleCache(
                java.io.File(context.applicationContext.cacheDir, "canvas_video_cache"),
                LeastRecentlyUsedCacheEvictor(MAX_BYTES),
                StandaloneDatabaseProvider(context.applicationContext)
            ).also {
                cache = it
                trim() // Leftovers from the last run.
            }
        }

    fun keyFor(videoUrl: String, pieceKey: String): String = "${tag(videoUrl)}$SEPARATOR$pieceKey"

    fun retain(videoUrl: String) {
        active.merge(tag(videoUrl), 1, Int::plus)
    }

    fun release(videoUrl: String) {
        active.computeIfPresent(tag(videoUrl)) { _, n -> (n - 1).takeIf { it > 0 } }
        trim()
    }

    /** Deletes, off the main thread, every cached video that is not on screen. */
    private fun trim() {
        val c = cache ?: return
        io.execute {
            runCatching {
                c.keys.forEach { key ->
                    if (!active.containsKey(key.substringBefore(SEPARATOR, ""))) c.removeResource(key)
                }
            }
        }
    }

    private fun tag(videoUrl: String): String = Integer.toHexString(videoUrl.hashCode())
}

/** Decides how much video work this phone should do. */
private object CanvasDeviceProfile {
    /** No video on low-RAM/constrained devices (<= ~3.2 GB RAM or <= 4 cores), or while battery saver is on. */
    fun canPlayVideo(context: android.content.Context): Boolean {
        val powerManager = context.getSystemService(android.os.PowerManager::class.java)
        return !com.unshoo.pixelmusic.utils.DevicePerformanceUtils.isConstrainedDevice(context) &&
            powerManager?.isPowerSaveMode != true
    }

    /** Largest video side worth decoding: the screen width, and at most 720 px on modest phones. */
    fun maxVideoSide(context: android.content.Context): Int {
        val screen = context.resources.displayMetrics.let { minOf(it.widthPixels, it.heightPixels) }
        val activityManager = context.getSystemService(android.app.ActivityManager::class.java)
        val memory = android.app.ActivityManager.MemoryInfo().also { activityManager?.getMemoryInfo(it) }
        val modest = memory.totalMem in 1 until 6L * 1024 * 1024 * 1024
        return if (modest) minOf(screen, 720) else screen
    }
}
