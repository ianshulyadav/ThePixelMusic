package com.unshoo.pixelmusic.data.service

import com.unshoo.pixelmusic.data.service.player.YouTubeStallMonitor
import com.unshoo.pixelmusic.data.remote.youtube.YoutubeHelper
import com.unshoo.pixelmusic.utils.LocalArtworkUri

import android.app.AlarmManager
import android.app.BackgroundServiceStartNotAllowedException
import android.app.ForegroundServiceStartNotAllowedException
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import com.unshoo.pixelmusic.data.lossless.LosslessStreamResolver
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.graphics.drawable.toBitmap
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.CommandButton
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionCommands
import androidx.media3.session.SessionError
import androidx.media3.session.SessionResult
import com.unshoo.pixelmusic.data.service.cast.CastController
import com.unshoo.pixelmusic.data.service.cast.CastMirror
import com.unshoo.pixelmusic.data.service.cast.CastPlayback
import com.unshoo.pixelmusic.data.service.cast.CastSessionPlayer
import com.unshoo.pixelmusic.data.service.cast.CastStream
import com.unshoo.pixelmusic.data.service.cast.LanCastSource
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import com.unshoo.pixelmusic.PixelMusicApplication
import com.unshoo.pixelmusic.MainActivity
import com.unshoo.pixelmusic.presentation.utils.AppIconManager
import com.unshoo.pixelmusic.R
import com.unshoo.pixelmusic.data.model.PlayerInfo
import com.unshoo.pixelmusic.data.model.PlaybackQueueItemSnapshot
import com.unshoo.pixelmusic.data.model.PlaybackQueueSnapshot
import com.unshoo.pixelmusic.data.model.PlaybackQueueHistoryEntry
import com.unshoo.pixelmusic.data.preferences.EqualizerPreferencesRepository
import com.unshoo.pixelmusic.data.preferences.ThemePreferencesRepository
import com.unshoo.pixelmusic.data.preferences.UserPreferencesRepository
import com.unshoo.pixelmusic.data.repository.MusicRepository
import com.unshoo.pixelmusic.data.service.player.DualPlayerEngine
import com.unshoo.pixelmusic.data.service.player.PlaybackNavigationHistory
import com.unshoo.pixelmusic.data.service.player.TransitionController
import com.unshoo.pixelmusic.ui.glancewidget.PlayerActions
import com.unshoo.pixelmusic.ui.glancewidget.MusicWidgets
import com.unshoo.pixelmusic.utils.AlbumArtUtils
import com.unshoo.pixelmusic.utils.YouTubeIdUtils
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.isActive
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import timber.log.Timber
import com.unshoo.pixelmusic.data.equalizer.EqualizerManager
import com.unshoo.pixelmusic.data.model.WidgetThemeColors
import com.unshoo.pixelmusic.data.preferences.AlbumArtColorAccuracy
import com.unshoo.pixelmusic.data.preferences.AlbumArtPaletteStyle
import com.unshoo.pixelmusic.data.preferences.AppThemeMode
import com.unshoo.pixelmusic.data.preferences.ThemePreference
import com.unshoo.pixelmusic.presentation.viewmodel.ColorSchemeProcessor
import com.unshoo.pixelmusic.ui.glancewidget.WidgetDesignStore
import com.unshoo.pixelmusic.ui.glancewidget.fromColorSchemePair
import com.unshoo.pixelmusic.ui.glancewidget.isAppDarkTheme
import com.unshoo.pixelmusic.ui.glancewidget.resolveAppThemeWidgetColors
import com.unshoo.pixelmusic.data.service.auto.CarLibraryTree
import com.unshoo.pixelmusic.utils.ArtworkTransportSanitizer
import com.unshoo.pixelmusic.utils.MediaItemBuilder
import com.unshoo.pixelmusic.di.AppScope
import com.unshoo.pixelmusic.presentation.viewmodel.ListeningStatsTracker
import com.unshoo.pixelmusic.data.remote.youtube.AutoQueueManager
import com.unshoo.pixelmusic.data.remote.youtube.QueuePreloadManager
import com.unshoo.pixelmusic.data.remote.youtube.DatastoreRepository as YoutubeDatastoreRepository
import kotlin.math.abs
import java.io.ByteArrayOutputStream
import java.util.concurrent.atomic.AtomicInteger
import coil.imageLoader
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Precision

import javax.inject.Inject
import androidx.core.net.toUri

// Acciones personalizadas para compatibilidad con el widget existente


@UnstableApi
@AndroidEntryPoint
class MusicService : MediaLibraryService() {

    @Inject
    lateinit var engine: DualPlayerEngine
    @Inject
    lateinit var controller: TransitionController
    @Inject
    lateinit var musicRepository: MusicRepository
    @Inject
    lateinit var musicDao: com.unshoo.pixelmusic.data.database.MusicDao
    @Inject
    lateinit var userPreferencesRepository: UserPreferencesRepository
    @Inject
    lateinit var equalizerPreferencesRepository: EqualizerPreferencesRepository
    @Inject
    lateinit var themePreferencesRepository: ThemePreferencesRepository
    @Inject
    lateinit var equalizerManager: EqualizerManager
    @Inject
    lateinit var colorSchemeProcessor: ColorSchemeProcessor
    @Inject
    lateinit var carLibraryTree: CarLibraryTree
    @Inject
    lateinit var replayGainManager: com.unshoo.pixelmusic.data.media.ReplayGainManager
    @Inject
    lateinit var listeningStatsTracker: ListeningStatsTracker
    @Inject
    @AppScope
    lateinit var appScope: CoroutineScope
    @Inject
    lateinit var youtubeDatastoreRepository: YoutubeDatastoreRepository
    @Inject
    lateinit var engagementDao: com.unshoo.pixelmusic.data.database.EngagementDao
    @Inject
    lateinit var spotifyQueueSeedManager: com.unshoo.pixelmusic.data.spotify.SpotifyQueueSeedManager

    // FIXED: Proper auth provider for telemetry
    private lateinit var telemetryManager: com.unshoo.pixelmusic.data.remote.youtube.YouTubeTelemetryManager

    // Telemetry state tracking
    private var lastTelemetryVideoId: String? = null

    private var scrobbleManager: com.unshoo.pixelmusic.data.listenbrainz.ScrobbleManager? = null
    private var discordPresenceListener: Player.Listener? = null

    private var replayGainEnabled = false
    private var replayGainUseAlbumGain = false
    private var replayGainJob: Job? = null
    private var replayGainRequestToken = 0L
    private var userSelectedVolume = 1f
    private var expectedReplayGainVolume: Float? = null
    private var pendingReplayGainVolume: Pair<String, Float>? = null
    // Last successfully applied RG volume â€” used to avoid a full-volume spike
    // during the IO read for the next track (Repeat/Shuffle/Queue changes).
    private var lastAppliedReplayGainVolume: Float? = null
    // MediaId for which lastAppliedReplayGainVolume was computed.
    private var lastReplayGainMediaId: String? = null

    private var favoriteSongIds = emptySet<String>()
    private var mediaSession: MediaLibrarySession? = null
    @Volatile
    private var isServiceDestroyed = false
    private val controllerLastBrowsedParent = mutableMapOf<String, String>()
    // BUGFIX (lag â€” service was serialised with the UI): the previous
    // `Dispatchers.Main` made every coroutine this service spawned compete
    // with the main thread for the very same looper the foreground
    // notification, the Media3 session callbacks, and the Compose UI all
    // run on. A single song tap that triggered a listener -> serviceScope
    // coroutine would therefore block the next frame; the runtime log
    // shows a 51-frame Choreographer skip during playback, plus repeated
    // BUFFERING -> READY transitions stacking up on the same thread.
    //
    // We now use a dedicated 4-thread dispatcher with daemon threads that
    // live as long as the service. Audio-engine mutations still hop to
    // Main with explicit `withContext(Dispatchers.Main)` at the call site
    // (see e.g. the auto-queue re-seed path), but the *bulk* of the
    // service's work â€” snapshot writes, queue re-seeds, MediaLibrary
    // callbacks, telemetry â€” now runs off the UI thread.
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var keepPlayingInBackground = true
    private var isManualShuffleEnabled = false
    private var persistentShuffleEnabled = false
    // --- Counted Play State ---
    private var countedPlayActive = false
    private var countedPlayTarget = 0
    private var countedPlayCount = 0
    private var countedOriginalId: String? = null
    private var countedPlayListener: Player.Listener? = null
    private val alarmManager by lazy {
        getSystemService(Context.ALARM_SERVICE) as AlarmManager
    }
    private var endOfTrackTimerSongId: String? = null
    /**
     * Everything that happens on a Cast receiver. See [CastPlayback].
     *
     * There is exactly one of these for the life of the service, and exactly one
     * [CastSessionPlayer] wrapping whichever local player the engine is using â€”
     * the MediaSession is never swapped out from under the receiver, which is
     * what used to make the notification, Android Auto and the app disagree.
     */
    private var castPlayback: CastPlayback? = null
    private var castSessionPlayer: CastSessionPlayer? = null
    private val playbackNavigationHistory = PlaybackNavigationHistory()
    private var playbackSnapshotPersistJob: Job? = null
    private var telemetryJob: Job? = null
    private var telemetryWatchdogJob: Job? = null
    private var streamContinuityWatchdogJob: Job? = null
    private var isRestoringPlaybackSnapshot = false
    private var restoreQueueJob: Job? = null
    @Volatile private var pendingWidgetPlayWhenRestored = false
    private var isPlaybackUnloadInProgress = false
    private val audioManager by lazy {
        getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }
    private var briefBluetooth: BriefBluetoothConnection? = null
    private var headsetReconnectCallback: AudioDeviceCallback? = null
    private var shouldResumeAfterHeadsetReconnect = false
    private var lastNoisyPauseRealtimeMs = 0L
    private var resumeOnHeadsetReconnectEnabled = false
    private var temporaryForegroundStartedInOnCreate = false

    companion object {
        /** Wait for an output-device switch to settle before rebuilding the audio effects. */
        private const val ROUTE_CHANGE_EQ_SETTLE_MS = 800L
        private val YOUTUBE_VIDEO_ID_REGEX = Regex("^[A-Za-z0-9_-]{11}$")
        private val HASHED_YOUTUBE_URI_REGEX = Regex("^youtube://-[0-9]{12,}$")
        /** Session extra: mediaId of the incoming track while a crossfade is audible. */
        const val SESSION_EXTRA_TRANSITION_DISPLAY_MEDIA_ID = "com.unshoo.pixelmusic.TRANSITION_DISPLAY_MEDIA_ID"
        private const val TAG = "MusicService_PixelMusic"
        private const val VOICE_SEARCH_QUEUE_LIMIT = 50
        /** Only auto-resume when the service comes back soon after the kill (sticky restart). */
        private const val RESUME_AFTER_KILL_WINDOW_MS = 3 * 60 * 1000L
        const val NOTIFICATION_ID = 101
        const val ACTION_SLEEP_TIMER_EXPIRED = "com.unshoo.pixelmusic.ACTION_SLEEP_TIMER_EXPIRED"
        const val EXTRA_FORCE_FOREGROUND_ON_START =
            "com.unshoo.pixelmusic.extra.FORCE_FOREGROUND_ON_START"
        // Queue/index/flags snapshot is only used for restore on process death. A full-queue
        // JSON+DataStore rewrite on every Media3 event (track transition fires 3-4 listeners
        // within ~200ms) is unnecessary work. 1500ms coalesces those without harming restore.
        private const val PLAYBACK_SNAPSHOT_DEBOUNCE_MS = 1_500L
        private const val WIDGET_STATE_DEBOUNCE_MS = 60L
        private const val MEDIA_SESSION_BUTTON_DEBOUNCE_MS = 250L

        @Volatile
        private var activeInstance: MusicService? = null

        /** Immediately sync live playback state to all widgets when MusicService is alive. */
        fun requestImmediateWidgetSync() {
            activeInstance?.syncWidgetsNow()
        }

        /**
         * How often the telemetry watchdog checks that the 1s history/heartbeat loop is alive
         * while the player is playing. Cheap enough to run for the whole service lifetime and
         * short enough that at most one heartbeat window is ever lost.
         */
        private const val TELEMETRY_WATCHDOG_INTERVAL_MS = 5_000L

        private const val STREAM_CONTINUITY_WATCHDOG_INTERVAL_MS = 2_000L
        private val pendingMediaButtonForegroundStarts = AtomicInteger(0)

        /** Where a browsing host says "give me the recent root, not the library root". */
        private const val EXTRA_RECENT = "androidx.media.MediaBrowserCompat.EXTRA_RECENT"
        private const val EXTRA_RECENT_COMPAT = "android.service.media.extra.RECENT"
        private const val DEFAULT_STREAM_BUFFER_SIZE = 8 * 1024
        private const val HEADSET_RECONNECT_RESUME_WINDOW_MS = 15_000L

        fun markPendingMediaButtonForegroundStart() {
            pendingMediaButtonForegroundStarts.incrementAndGet()
        }

        fun unmarkPendingMediaButtonForegroundStart() {
            while (true) {
                val currentCount = pendingMediaButtonForegroundStarts.get()
                if (currentCount <= 0) return
                if (pendingMediaButtonForegroundStarts.compareAndSet(currentCount, currentCount - 1)) {
                    return
                }
            }
        }

        private fun consumePendingMediaButtonForegroundStart(): Boolean {
            while (true) {
                val currentCount = pendingMediaButtonForegroundStarts.get()
                if (currentCount <= 0) return false
                if (pendingMediaButtonForegroundStarts.compareAndSet(currentCount, currentCount - 1)) {
                    return true
                }
            }
        }
    }

    private val playerSwapListener: (Player) -> Unit = { newPlayer ->
        bindSessionPlayer(newPlayer, "Swapped MediaSession player to new instance.")
        // An in-place source swap keeps the same song and volume envelope; skip ReplayGain reset.
        if (!engine.isSourceSwapInProgress()) {
            prepareReplayGainForTransitionPlayer(newPlayer)
        }
    }

    private val nextPlayerPreparedListener: (Player) -> Unit = { preparedPlayer ->
        val incomingItem = preparedPlayer.currentMediaItem
        if (incomingItem != null) {
            prefetchReplayGain(incomingItem)
            val cachedVolume = getCachedReplayGainVolume(incomingItem)
            engine.incomingTrackReplayGainVolume = cachedVolume ?: userSelectedVolume
        }
    }

    private val transitionDisplayPlayerListener: (Player) -> Unit = { displayPlayer ->
        bindSessionPlayer(displayPlayer, "Published incoming crossfade player to MediaSession.")
        prepareReplayGainForTransitionPlayer(displayPlayer)
    }

    private val transitionFinishedListener: () -> Unit = {
        mediaSession?.setSessionExtras(Bundle.EMPTY)
        onTransitionFinished()
    }

    private val missingAudioCheck = MissingAudioCheck(serviceScope)
    private var observedMusicPlayer: Player? = null

    private fun attachPlayerListenerTo(target: Player) {
        val previous = observedMusicPlayer
        if (previous === target) return
        missingAudioCheck.cancel()
        briefBluetooth = null
        previous?.removeListener(playerListener)
        observedMusicPlayer = target
        target.addListener(playerListener)
    }

    private fun publishMediaSessionPlayer(player: Player, logMessage: String) {
        val session = mediaSession ?: run {
            attachPlayerListenerTo(player)
            return
        }
        val oldPlayer = session.player
        if (oldPlayer !== player) {
            discordPresenceListener?.let { oldPlayer.removeListener(it) }
            session.player = player
            attachPlayerListenerTo(player)
            discordPresenceListener = com.unshoo.pixelmusic.data.discord.DiscordPresence.attach(player)
            AutoQueueManager.updatePlayer(player)
            QueuePreloadManager.updatePlayer(player)

            // Explicitly sync the new player's track transition state
            handleMediaItemTransition(player.currentMediaItem, Player.MEDIA_ITEM_TRANSITION_REASON_AUTO)
        } else {
            attachPlayerListenerTo(player)
        }

        Timber.tag("MusicService").d(logMessage)
        syncLocalListeningStatsFromPlayer(player)
        requestWidgetFullUpdate()
        refreshMediaSessionUi(session, force = true)
    }

    private fun prepareReplayGainForTransitionPlayer(player: Player) {
        // Pre-compute ReplayGain for the incoming track while the crossfade is still running.
        // isTransitionRunning() is true here, so applyReplayGain stores the result as
        // pendingReplayGainVolume. onTransitionFinished() applies it cleanly once the fade
        // loop ends, avoiding any volume jump on the incoming track.
        //
        // Also try to set incomingTrackReplayGainVolume immediately from cache so the
        // fade loop can use the correct final volume even before the IO coroutine finishes.
        val incomingItem = player.currentMediaItem
        val cachedVolume = getCachedReplayGainVolume(incomingItem)
        engine.incomingTrackReplayGainVolume = cachedVolume ?: userSelectedVolume
        applyReplayGain(incomingItem)
    }

    private fun syncLocalListeningStatsFromPlayer(
        player: Player = engine.masterPlayer,
        forceNewSession: Boolean = false
    ) {
        val mediaItem = player.currentMediaItem
        val songId = mediaItem?.mediaId?.takeIf { it.isNotBlank() }
        if (songId == null) {
            if (
                player.mediaItemCount == 0 ||
                player.playbackState == Player.STATE_IDLE ||
                player.playbackState == Player.STATE_ENDED
            ) {
                listeningStatsTracker.onPlaybackStopped()
            }
            return
        }

        val positionMs = player.currentPosition.coerceAtLeast(0L)
        val durationMs = player.duration
        val fallbackDurationMs = mediaItem.mediaMetadata.extras
            ?.getLong(MediaItemBuilder.EXTERNAL_EXTRA_DURATION, 0L)
            ?: 0L

        val title = mediaItem.mediaMetadata.title?.toString()
        val artist = mediaItem.mediaMetadata.artist?.toString()
        val thumbnail = mediaItem.mediaMetadata.artworkUri?.toString()
            ?: mediaItem.mediaMetadata.extras?.getString(MediaItemBuilder.EXTERNAL_EXTRA_ALBUM_ART)

        if (forceNewSession) {
            listeningStatsTracker.onTrackChanged(
                songId = songId,
                positionMs = positionMs,
                durationMs = durationMs,
                fallbackDurationMs = fallbackDurationMs,
                isPlaying = player.isPlaying,
                title = title,
                artist = artist,
                thumbnail = thumbnail
            )
        } else {
            listeningStatsTracker.ensureSession(
                songId = songId,
                positionMs = positionMs,
                durationMs = durationMs,
                fallbackDurationMs = fallbackDurationMs,
                isPlaying = player.isPlaying,
                title = title,
                artist = artist,
                thumbnail = thumbnail
            )
        }
    }

    override fun onCreate() {
        activeInstance = this
        // --- CRITICAL LIFECYCLE FIX (adopted from PixelMusic) ---
        // Self-start the service to decouple it from MainActivity's bound lifecycle.
        // This guarantees the OS won't instantly destroy it when the app is swiped
        // from recents, so music + the media notification keep running.
        try {
            startService(Intent(this, MusicService::class.java))
        } catch (e: Exception) {
            Timber.tag(TAG).w(e, "Failed to self-start service")
        }

        // Use Media3's official foreground-service restriction callback instead of overriding
        // the main thread's UncaughtExceptionHandler (swallowing an uncaught exception on the
        // main thread unwinds Looper.loop() and permanently freezes the app).
        setListener(object : androidx.media3.session.MediaSessionService.Listener {
            override fun onForegroundServiceStartNotAllowedException() {
                // Mark that foreground audio control needs re-promotion once the app returns
                // to the foreground (avoids repeated background startForeground() rejections
                // and recovers from Android's opControlAudio mute).
                needsForegroundRepromotion = true
                val session = mediaSession ?: return
                if (isServiceDestroyed || isPlaybackUnloadInProgress || session.player.currentMediaItem == null) return
                Timber.tag(TAG).w("Foreground promotion rejected; refreshing the media notification")
                publishPlaybackNotification(session, false)
            }
        })

        // A MEDIA_BUTTON broadcast starts the 5-second foreground-service timeout
        // BEFORE MusicService is created. Promote to foreground before super.onCreate()
        // â€” Hilt injection plus MediaLibraryService.onCreate() can otherwise consume
        // most of the budget on a slow cold-start. The temporary notification only uses
        // Context/resources, no injected fields, so it is safe before super.onCreate().
        temporaryForegroundStartedInOnCreate = consumePendingMediaButtonForegroundStart()
        if (temporaryForegroundStartedInOnCreate) {
            startTemporaryForegroundForCommand()
        }

        super.onCreate()

        // Initialize telemetry with direct Innertube mapping (no constructor parameters needed now)
        telemetryManager = com.unshoo.pixelmusic.data.remote.youtube.YouTubeTelemetryManager()

        listeningStatsTracker.initialize(appScope)
        scrobbleManager = com.unshoo.pixelmusic.data.listenbrainz.ScrobbleManager(scope = serviceScope)

        // Clear stale in-memory stream caches on service startup/update to avoid long buffering on old/expired URLs
        try {
            com.unshoo.pixelmusic.data.remote.youtube.YoutubeHelper.clearStreamCache()
            com.unshoo.pixelmusic.data.service.player.StreamChoice.clear()
        } catch (_: Exception) {}

        // Ensure engine is ready (re-initialize if service was restarted)
        // ExoPlayer must be created on the thread that owns its Looper,
        // which is the main thread for a foreground service, so this has
        // to stay here.
        engine.initialize()
        engine.resolvedUriCache.evictAll()
        engine.setOnPlayerAboutToBeReleasedListener { oldPlayer ->
            oldPlayer.removeListener(playerListener)
            if (observedMusicPlayer === oldPlayer) {
                observedMusicPlayer = null
            }
        }
        userSelectedVolume = engine.masterPlayer.volume.coerceIn(0f, 1f)
        syncLocalListeningStatsFromPlayer(engine.masterPlayer)

        attachPlayerListenerTo(engine.masterPlayer)

        // Handle player swaps (crossfade) to keep MediaSession in sync
        engine.addPlayerSwapListener(playerSwapListener)
        engine.beforeQueueReplacement = ::archiveReplacedQueue
        engine.addNextPlayerPreparedListener(nextPlayerPreparedListener)
        engine.addTransitionDisplayPlayerListener(transitionDisplayPlayerListener)
        engine.addTransitionFinishedListener(transitionFinishedListener)

        // Self-healing supervisor for history/telemetry.
        startTelemetryWatchdog()
        startStreamContinuityWatchdog()

        // BUGFIX (was: all on main thread, in onCreate): the calls below
        // â€” `AutoQueueManager.attach`, `QueuePreloadManager.attach`,
        // `controller.initialize()`, `initializeCastWearSync()`,
        // `registerHeadsetReconnectMonitor()` â€” used to run synchronously
        // here, eating into the foreground-service startup budget.
        // The runtime log shows the service takes 500-1500ms to start
        // before the foreground promotion is acknowledged, which is
        // enough to trigger ForegroundServiceStartNotAllowedException
        // on some OEM ROMs. We now hand them off to the background
        // serviceDispatcher (see the field declaration at the top of
        // this class) so the main thread is free to return from onCreate
        // as quickly as possible.
        //
        // BUGFIX (was: ALL of these in a single serviceScope.launch):
        // the Cast SDK and AudioManager both require their setup calls
        // (CastContext.getSharedInstance, addSessionManagerListener,
        // audioManager.registerAudioDeviceCallback) to run on the main
        // thread â€” running them on a background dispatcher will throw
        // IllegalStateException. The safe split is:
        //   - on the background dispatcher: AutoQueueManager.attach,
        //     QueuePreloadManager.attach, controller.initialize() (all
        //     pure network/DB work).
        //   - on the main thread: initializeCastWearSync() and
        //     registerHeadsetReconnectMonitor() (must be Main, but
        //     each is fast â€” they just register callbacks).

        // Attach YouTube radio-mode auto-queue and stream-URL preloader immediately
        AutoQueueManager.attach({ engine.masterPlayer }, this@MusicService, youtubeDatastoreRepository, serviceScope, musicDao, engagementDao, engine::forceRefreshQueueSnapshot, userPreferencesRepository, spotifyQueueSeedManager)
        QueuePreloadManager.attach(engine.masterPlayer, this@MusicService, youtubeDatastoreRepository, serviceScope, engine)

        serviceScope.launch {
            controller.initialize()
        }

        // The Cast and AudioManager setup must run on Main, but we kick
        // them off via a post so onCreate can return immediately. Posting
        // to the main looper is effectively "as soon as possible on Main",
        // which is still much faster than running synchronously in the
        // foreground-service startup window because the rest of onCreate
        // (the MediaLibrarySession build, the widget update, the
        // notification update) has already been queued.
        android.os.Handler(Looper.getMainLooper()).post {
            try {
                initializeCast()
                registerHeadsetReconnectMonitor()
            } catch (e: Exception) {
                Timber.tag(TAG).w(e, "Cast/audio setup failed during deferred init")
            }
        }

        serviceScope.launch {
            musicRepository.telegramRepository.downloadCompleted.collect {
                if (isCurrentWidgetArtworkBackedByTelegram()) {
                    invalidateCachedWidgetArtwork()
                    requestWidgetRefreshWithFollowUp()
                }
            }
        }

        // Restore equalizer state from preferences and only attach audio effects when
        // the user actually has at least one effect enabled for the current session.
        serviceScope.launch {
            val eqEnabled = equalizerPreferencesRepository.equalizerEnabledFlow.first()
            val presetName = equalizerPreferencesRepository.equalizerPresetFlow.first()
            val customBands = equalizerPreferencesRepository.equalizerCustomBandsFlow.first()
            val bassBoostEnabled = equalizerPreferencesRepository.bassBoostEnabledFlow.first()
            val bassBoostStrength = equalizerPreferencesRepository.bassBoostStrengthFlow.first()
            val virtualizerEnabled = equalizerPreferencesRepository.virtualizerEnabledFlow.first()
            val virtualizerStrength = equalizerPreferencesRepository.virtualizerStrengthFlow.first()
            val loudnessEnabled = equalizerPreferencesRepository.loudnessEnhancerEnabledFlow.first()
            val loudnessStrength = equalizerPreferencesRepository.loudnessEnhancerStrengthFlow.first()

            equalizerManager.restoreState(
                eqEnabled, presetName, customBands,
                bassBoostEnabled, bassBoostStrength,
                virtualizerEnabled, virtualizerStrength,
                loudnessEnabled, loudnessStrength
            )

            // Keep offload off while any effect is on: offloaded tracks skip session effects.
            serviceScope.launch {
                kotlinx.coroutines.flow.combine(
                    equalizerManager.isEnabled,
                    equalizerManager.bassBoostEnabled,
                    equalizerManager.virtualizerEnabled,
                    equalizerManager.loudnessEnhancerEnabled
                ) { eq, bass, virt, loud -> eq || bass || virt || loud }
                    .distinctUntilChanged()
                    .collect { active -> engine.setAudioEffectsActive(active) }
            }

            val sessionId = engine.getAudioSessionId()
            if (sessionId != 0) {
                equalizerManager.attachToAudioSessionIfNeeded(sessionId)
            }

            // Re-attach equalizer whenever the active audio session changes (e.g. crossfade)
            engine.activeAudioSessionId.collect { newSessionId ->
                if (newSessionId != 0) {
                    equalizerManager.attachToAudioSessionIfNeeded(newSessionId)
                }
            }
        }

        serviceScope.launch {
            userPreferencesRepository.youtubeSyncListeningActivityFlow.collect { enabled ->
                telemetryManager.setTelemetryEnabled(enabled)
            }
        }

        // Ensure YouTube.personalizedQueueEnabled is set before the first AutoQueue
        // refill, instead of depending on ExploreViewModel being created. Without
        // this, the flag stays at its default (true) and authenticated/personalized
        // "next" API calls may return items with higher overlap against the user's
        // library, amplifying the duplicate-page problem in AutoQueueManager.
        serviceScope.launch {
            userPreferencesRepository.useDeviceLibraryMatchesFlow.collect { enabled ->
                com.unshoo.pixelmusic.data.remote.youtube.YoutubeHelper.useDeviceLibraryMatches = enabled
            }
        }
        serviceScope.launch {
            userPreferencesRepository.youtubePersonalizedQueueFlow.collect { enabled ->
                unshoo.ianshulyadav.pixelmusic.innertube.YouTube.personalizedQueueEnabled = enabled
            }
        }

        serviceScope.launch {
            userPreferencesRepository.keepPlayingInBackgroundFlow.collect { enabled ->
                keepPlayingInBackground = enabled
            }
        }

        serviceScope.launch {
            userPreferencesRepository.listenBrainzScrobblingEnabledFlow.collect { enabled ->
                scrobbleManager?.scrobblingEnabled = enabled
            }
        }

        serviceScope.launch {
            userPreferencesRepository.listenBrainzUseNowPlayingFlow.collect { enabled ->
                scrobbleManager?.useNowPlaying = enabled
            }
        }

        serviceScope.launch {
            userPreferencesRepository.scrobbleMinSongDurationFlow.collect { duration ->
                scrobbleManager?.minSongDuration = duration
            }
        }

        serviceScope.launch {
            userPreferencesRepository.scrobbleDelayPercentFlow.collect { percent ->
                scrobbleManager?.scrobbleDelayPercent = percent
            }
        }

        serviceScope.launch {
            userPreferencesRepository.scrobbleDelaySecondsFlow.collect { seconds ->
                scrobbleManager?.scrobbleDelaySeconds = seconds
            }
        }

        serviceScope.launch {
            userPreferencesRepository.hiFiModeEnabledFlow.collect { enabled ->
                engine.setHiFiMode(enabled)
            }
        }

        serviceScope.launch {
            userPreferencesRepository.resumeOnHeadsetReconnectFlow.collect { enabled ->
                resumeOnHeadsetReconnectEnabled = enabled
                if (!enabled) {
                    clearHeadsetReconnectResume()
                }
            }
        }

        serviceScope.launch {
            userPreferencesRepository.persistentShuffleEnabledFlow.collect { enabled ->
                persistentShuffleEnabled = enabled
            }
        }

        // ReplayGain preference collectors
        serviceScope.launch {
            userPreferencesRepository.replayGainEnabledFlow.collect { enabled ->
                replayGainEnabled = enabled
                // Re-apply to current track when toggled
                applyReplayGain(mediaSession?.player?.currentMediaItem)
            }
        }
        serviceScope.launch {
            userPreferencesRepository.replayGainUseAlbumGainFlow.collect { useAlbum ->
                replayGainUseAlbumGain = useAlbum
                // Re-apply to current track when mode changes
                applyReplayGain(mediaSession?.player?.currentMediaItem)
            }
        }

        // Initialize shuffle state from preferences
        serviceScope.launch {
            val persistent = userPreferencesRepository.persistentShuffleEnabledFlow.first()
            if (persistent) {
                isManualShuffleEnabled = userPreferencesRepository.isShuffleOnFlow.first()
                mediaSession?.let { refreshMediaSessionUi(it) }
            }
        }

        val callback = object : MediaLibrarySession.Callback {
            override fun onConnect(
                session: MediaSession,
                controller: MediaSession.ControllerInfo
            ): MediaSession.ConnectionResult {
                // Wear OS mirrors the phone session through standard Media3 controls.
                // Connection hints are not a reliable way to identify a controller.
                val defaultResult = super.onConnect(session, controller)
                if (!defaultResult.isAccepted) return defaultResult
                val sameApp = controller.uid == android.os.Process.myUid()
                if (!sameApp && !controller.isTrusted) return defaultResult

                val customCommands = listOf(
                    MusicNotificationProvider.CUSTOM_COMMAND_CLOSE_PLAYER,
                    MusicNotificationProvider.CUSTOM_COMMAND_LIKE,
                    MusicNotificationProvider.CUSTOM_COMMAND_SET_FAVORITE_STATE,
                    MusicNotificationProvider.CUSTOM_COMMAND_TOGGLE_SHUFFLE,
                    MusicNotificationProvider.CUSTOM_COMMAND_SHUFFLE_ON,
                    MusicNotificationProvider.CUSTOM_COMMAND_SHUFFLE_OFF,
                    MusicNotificationProvider.CUSTOM_COMMAND_SET_SHUFFLE_STATE,
                    MusicNotificationProvider.CUSTOM_COMMAND_CYCLE_REPEAT_MODE,
                    MusicNotificationProvider.CUSTOM_COMMAND_COUNTED_PLAY,
                    MusicNotificationProvider.CUSTOM_COMMAND_SET_SLEEP_TIMER_DURATION,
                    MusicNotificationProvider.CUSTOM_COMMAND_SET_SLEEP_TIMER_END_OF_TRACK,
                    MusicNotificationProvider.CUSTOM_COMMAND_CANCEL_SLEEP_TIMER,
                    MusicNotificationProvider.CUSTOM_COMMAND_SKIP_NEXT,
                    MusicNotificationProvider.CUSTOM_COMMAND_SKIP_PREVIOUS,
                ).map { SessionCommand(it, Bundle.EMPTY) }

                val sessionCommandsBuilder = SessionCommands.Builder()
                    .addSessionCommands(defaultResult.availableSessionCommands.commands)
                customCommands.forEach { sessionCommandsBuilder.add(it) }
                if (sameApp) {
                    sessionCommandsBuilder.add(SessionCommand(MusicNotificationProvider.CUSTOM_COMMAND_CLEAR_QUEUE, Bundle.EMPTY))
                }
                grantArtworkUriPermissions(
                    controller.packageName,
                    listOfNotNull(session.player.currentMediaItem)
                )

                return MediaSession.ConnectionResult.accept(
                    sessionCommandsBuilder.build(),
                    defaultResult.availablePlayerCommands
                )
            }

            override fun onDisconnected(session: MediaSession, controller: MediaSession.ControllerInfo) {
                clearLastBrowsedParent(controller)
                super.onDisconnected(session, controller)
            }

            override fun onCustomCommand(
                session: MediaSession,
                controller: MediaSession.ControllerInfo,
                customCommand: SessionCommand,
                args: Bundle
            ): ListenableFuture<SessionResult> {
                Timber.tag("MusicService")
                    .d("onCustomCommand received: ${customCommand.customAction}")
                when (customCommand.customAction) {
                    MusicNotificationProvider.CUSTOM_COMMAND_CLEAR_QUEUE -> {
                        AutoQueueManager.clearExceptCurrent()
                    }
                    MusicNotificationProvider.CUSTOM_COMMAND_SKIP_NEXT -> {
                        val hasNext = session.player.hasNextMediaItem()
                        session.player.seekToNext()
                        if (!hasNext) {
                            AutoQueueManager.scheduleAdaptiveRefill(delayMs = 0L, forceRefresh = false)
                        }
                    }
                    MusicNotificationProvider.CUSTOM_COMMAND_SKIP_PREVIOUS -> {
                        session.player.seekToPrevious()
                    }
                    MusicNotificationProvider.CUSTOM_COMMAND_CLOSE_PLAYER -> {
                        closeNotificationPlayer()
                    }
                    MusicNotificationProvider.CUSTOM_COMMAND_COUNTED_PLAY -> {
                        val count = args.getInt("count", 1)
                        startCountedPlay(count)
                    }
                    MusicNotificationProvider.CUSTOM_COMMAND_CANCEL_COUNTED_PLAY -> {
                        stopCountedPlay()
                    }
                    MusicNotificationProvider.CUSTOM_COMMAND_SET_SLEEP_TIMER_DURATION -> {
                        val minutes = args.getInt(
                            MusicNotificationProvider.EXTRA_SLEEP_TIMER_MINUTES,
                            0
                        )
                        setDurationSleepTimer(minutes)
                    }
                    MusicNotificationProvider.CUSTOM_COMMAND_SET_SLEEP_TIMER_END_OF_TRACK -> {
                        val enabled = args.getBoolean(
                            MusicNotificationProvider.EXTRA_END_OF_TRACK_ENABLED,
                            true
                        )
                        setEndOfTrackSleepTimer(enabled)
                    }
                    MusicNotificationProvider.CUSTOM_COMMAND_CANCEL_SLEEP_TIMER -> {
                        cancelSleepTimers()
                    }
                    MusicNotificationProvider.CUSTOM_COMMAND_TOGGLE_SHUFFLE -> {
                        val enabled = !isManualShuffleEnabled
                        updateManualShuffleState(session, enabled = enabled, broadcast = true)
                    }
                    MusicNotificationProvider.CUSTOM_COMMAND_SHUFFLE_ON -> {
                        Timber.tag("MusicService")
                            .d("Executing SHUFFLE_ON. Current shuffleMode: ${session.player.shuffleModeEnabled}")
                        updateManualShuffleState(session, enabled = true, broadcast = true)
                    }
                    MusicNotificationProvider.CUSTOM_COMMAND_SHUFFLE_OFF -> {
                        Timber.tag("MusicService")
                            .d("Executing SHUFFLE_OFF. Current shuffleMode: ${session.player.shuffleModeEnabled}")
                        updateManualShuffleState(session, enabled = false, broadcast = true)
                    }
                    MusicNotificationProvider.CUSTOM_COMMAND_SET_SHUFFLE_STATE -> {
                        val enabled = args.getBoolean(
                            MusicNotificationProvider.EXTRA_SHUFFLE_ENABLED,
                            false
                        )
                        updateManualShuffleState(session, enabled = enabled, broadcast = false)
                    }
                    MusicNotificationProvider.CUSTOM_COMMAND_CYCLE_REPEAT_MODE -> {
                        val currentMode = session.player.repeatMode
                        val newMode = when (currentMode) {
                            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ONE
                            Player.REPEAT_MODE_ONE -> Player.REPEAT_MODE_ALL
                            else -> Player.REPEAT_MODE_OFF
                        }
                        session.player.repeatMode = newMode
                        refreshMediaSessionUi(session)
                        requestWidgetFullUpdate()
                    }
                    MusicNotificationProvider.CUSTOM_COMMAND_LIKE -> {
                        val songId = session.player.currentMediaItem?.mediaId
                            ?: return@onCustomCommand Futures.immediateFuture(
                                SessionResult(SessionError.ERROR_UNKNOWN)
                            )
                        val targetFavoriteState = !isSongFavorite(songId)
                        return setCurrentSongFavoriteState(
                            session = session,
                            targetFavoriteState = targetFavoriteState
                        )
                    }
                    MusicNotificationProvider.CUSTOM_COMMAND_SET_FAVORITE_STATE -> {
                        val enabled = args.getBoolean(
                            MusicNotificationProvider.EXTRA_FAVORITE_ENABLED,
                            false
                        )
                        return setCurrentSongFavoriteState(
                            session = session,
                            targetFavoriteState = enabled
                        )
                    }
                }
                return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
            }

            // --- Android Auto and other MediaBrowser clients ---
            //
            // The car browses CarLibraryTree. Every playable row carries the
            // folder it was found in, so tapping a song queues the album, the
            // playlist or the artist it belongs to rather than one track â€” which
            // is what makes a car behave like the app, and what gives the
            // auto-queue something to extend when the folder runs out.

            override fun onGetLibraryRoot(
                session: MediaLibrarySession,
                browser: MediaSession.ControllerInfo,
                params: MediaLibraryService.LibraryParams?
            ): ListenableFuture<LibraryResult<MediaItem>> {
                carLibraryTree.invalidateForYouCache()
                val wantsRecents = params?.isRecent == true ||
                    params?.isSuggested == true ||
                    params?.extras?.getBoolean(EXTRA_RECENT) == true ||
                    params?.extras?.getBoolean(EXTRA_RECENT_COMPAT) == true ||
                    params?.extras?.getBoolean("androidx.media.MediaBrowserCompat.EXTRA_SUGGESTED") == true ||
                    params?.extras?.getBoolean("android.service.media.extra.SUGGESTED") == true ||
                    browser.packageName == "com.google.android.googlequicksearchbox"
                val extras = CarLibraryTree.styleExtras(
                    CarLibraryTree.CONTENT_STYLE_GRID_ITEM_HINT_VALUE,
                    CarLibraryTree.CONTENT_STYLE_LIST_ITEM_HINT_VALUE
                )
                val root = carLibraryTree.rootItem(isRecentRoot = wantsRecents).buildUpon()
                    .setMediaMetadata(
                        carLibraryTree.rootItem(isRecentRoot = wantsRecents)
                            .mediaMetadata
                            .buildUpon()
                            .setExtras(extras)
                            .build()
                    )
                    .build()
                val libraryParams = MediaLibraryService.LibraryParams.Builder()
                    .setExtras(extras)
                    .build()
                return Futures.immediateFuture(LibraryResult.ofItem(root, libraryParams))
            }

            override fun onGetChildren(
                session: MediaLibrarySession,
                browser: MediaSession.ControllerInfo,
                parentId: String,
                page: Int,
                pageSize: Int,
                params: MediaLibraryService.LibraryParams?
            ): ListenableFuture<LibraryResult<com.google.common.collect.ImmutableList<MediaItem>>> {
                return serviceScope.future {
                    try {
                        val prevParent = getLastBrowsedParent(browser)
                        rememberLastBrowsedParent(browser, parentId)
                        val selectedId = if (parentId == CarLibraryTree.ROOT_ID) {
                            prevParent ?: CarLibraryTree.RECENTS_ID
                        } else {
                            parentId
                        }
                        val children = carLibraryTree.children(parentId, page, pageSize, selectedId)
                        grantArtworkUriPermissions(browser.packageName, children)
                        if (parentId != CarLibraryTree.ROOT_ID && parentId != prevParent) {
                            session.notifyChildrenChanged(browser, CarLibraryTree.ROOT_ID, carLibraryTree.rootItems().size, null)
                        }
                        LibraryResult.ofItemList(children, params)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Timber.tag(TAG).e(e, "onGetChildren failed for parentId=%s", parentId)
                        LibraryResult.ofError(SessionError.ERROR_UNKNOWN)
                    }
                }
            }

            override fun onGetItem(
                session: MediaLibrarySession,
                browser: MediaSession.ControllerInfo,
                mediaId: String
            ): ListenableFuture<LibraryResult<MediaItem>> {
                return serviceScope.future {
                    try {
                        val item = carLibraryTree.item(mediaId)
                        if (item != null) {
                            grantArtworkUriPermissions(browser.packageName, listOf(item))
                            LibraryResult.ofItem(item, null)
                        } else {
                            LibraryResult.ofError(SessionError.ERROR_BAD_VALUE)
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Timber.tag(TAG).e(e, "onGetItem failed for mediaId=%s", mediaId)
                        LibraryResult.ofError(SessionError.ERROR_UNKNOWN)
                    }
                }
            }

            override fun onSearch(
                session: MediaLibrarySession,
                browser: MediaSession.ControllerInfo,
                query: String,
                params: MediaLibraryService.LibraryParams?
            ): ListenableFuture<LibraryResult<Void>> {
                // Media3's search contract is asynchronous: the host waits for
                // this notification before asking for results. Returning success
                // without notifying leaves voice search spinning for ever.
                return serviceScope.future {
                    try {
                        rememberLastBrowsedParent(browser, "${CarLibraryTree.SEARCH_ID}:$query")
                        val count = carLibraryTree.search(query).size
                        session.notifySearchResultChanged(browser, query, count, params)
                        LibraryResult.ofVoid(params)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Timber.tag(TAG).e(e, "onSearch failed for query=%s", query)
                        LibraryResult.ofError(SessionError.ERROR_UNKNOWN)
                    }
                }
            }

            override fun onGetSearchResult(
                session: MediaLibrarySession,
                browser: MediaSession.ControllerInfo,
                query: String,
                page: Int,
                pageSize: Int,
                params: MediaLibraryService.LibraryParams?
            ): ListenableFuture<LibraryResult<com.google.common.collect.ImmutableList<MediaItem>>> {
                return serviceScope.future {
                    try {
                        rememberLastBrowsedParent(browser, "${CarLibraryTree.SEARCH_ID}:$query")
                        val results = paginate(carLibraryTree.search(query), page, pageSize)
                        grantArtworkUriPermissions(browser.packageName, results)
                        LibraryResult.ofItemList(results, params)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Timber.tag(TAG).e(e, "onGetSearchResult failed for query=%s", query)
                        LibraryResult.ofError(SessionError.ERROR_UNKNOWN)
                    }
                }
            }

            /**
             * What the car plays when it connects with nothing to continue: the
             * queue the phone is holding, else what was played last. Without
             * this, a car that reconnects after the app was killed gets an empty
             * session and a dead play button.
             */
            override fun onPlaybackResumption(
                mediaSession: MediaSession,
                controller: MediaSession.ControllerInfo
            ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
                return serviceScope.future {
                    val player = mediaSession.player
                    if (player.mediaItemCount > 0) {
                        val items = (0 until player.mediaItemCount).map { player.getMediaItemAt(it) }
                        val index = player.currentMediaItemIndex.coerceIn(0, items.lastIndex)
                        return@future MediaSession.MediaItemsWithStartPosition(
                            items.toMutableList(),
                            index,
                            player.currentPosition.coerceAtLeast(0L)
                        )
                    }
                    val recents = carLibraryTree.songsOf(CarLibraryTree.CONTEXT_RECENTS, null)
                    val items = recents
                        .map { MediaItemBuilder.buildForExternalController(this@MusicService, it) }
                        .toMutableList()
                    grantArtworkUriPermissions(controller.packageName, items)
                    MediaSession.MediaItemsWithStartPosition(items, 0, 0L)
                }
            }

            override fun onAddMediaItems(
                mediaSession: MediaSession,
                controller: MediaSession.ControllerInfo,
                mediaItems: MutableList<MediaItem>
            ): ListenableFuture<MutableList<MediaItem>> {
                return serviceScope.future {
                    // "Play X on PixelMusic" from Gemini / Assistant / Bixby arrives as a
                    // single item carrying only a search query.
                    resolveVoiceSearchQueue(mediaItems)?.let { voice ->
                        grantArtworkUriPermissions(controller.packageName, voice)
                        return@future voice
                    }
                    if (mediaItems.size == 1) {
                        resolveContextQueueForRequestedItem(mediaItems.first(), controller)?.let { queue ->
                            grantArtworkUriPermissions(controller.packageName, queue.mediaItems)
                            return@future queue.mediaItems
                        }
                    }
                    resolveMediaItemsByIds(mediaItems).also { resolved ->
                        grantArtworkUriPermissions(controller.packageName, resolved.trustedArtworkGrantItems)
                    }.mediaItems
                }
            }

            override fun onSetMediaItems(
                mediaSession: MediaSession,
                controller: MediaSession.ControllerInfo,
                mediaItems: MutableList<MediaItem>,
                startIndex: Int,
                startPositionMs: Long
            ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
                return serviceScope.future {
                    resolveVoiceSearchQueue(mediaItems)?.let { voice ->
                        grantArtworkUriPermissions(controller.packageName, voice)
                        return@future MediaSession.MediaItemsWithStartPosition(voice, 0, 0L)
                    }
                    val requestedIndex = startIndex.coerceIn(0, (mediaItems.size - 1).coerceAtLeast(0))
                    val requestedItem = mediaItems.getOrNull(requestedIndex)

                    val contextQueue = requestedItem?.let {
                        resolveContextQueueForRequestedItem(it, controller)
                    }
                    if (contextQueue != null) {
                        grantArtworkUriPermissions(controller.packageName, contextQueue.mediaItems)
                        return@future MediaSession.MediaItemsWithStartPosition(
                            contextQueue.mediaItems,
                            contextQueue.startIndex,
                            startPositionMs
                        )
                    }

                    val requestedSongId = requestedItem?.let { CarLibraryTree.songIdOf(it.mediaId) }
                    val singleSong = requestedSongId?.let { carLibraryTree.findSong(it) }
                    if (singleSong != null) {
                        val externalItem = MediaItemBuilder.buildForExternalController(this@MusicService, singleSong)
                        grantArtworkUriPermissions(controller.packageName, listOf(externalItem))
                        serviceScope.launch(Dispatchers.Main) {
                            AutoQueueManager.resetAndReseedFromCurrentSong()
                        }
                        return@future MediaSession.MediaItemsWithStartPosition(
                            mutableListOf(externalItem),
                            0,
                            startPositionMs
                        )
                    }

                    val resolved = resolveMediaItemsByIds(mediaItems)
                    grantArtworkUriPermissions(controller.packageName, resolved.trustedArtworkGrantItems)
                    val safeStartIndex = requestedIndex.coerceIn(
                        0,
                        (resolved.mediaItems.size - 1).coerceAtLeast(0)
                    )
                    MediaSession.MediaItemsWithStartPosition(
                        resolved.mediaItems,
                        safeStartIndex,
                        startPositionMs
                    )
                }
            }
        }

        // The player the session hands out. It *is* the phone's player â€” the
        // queue, the timeline and the rows in it â€” except that while a Cast
        // receiver is the speaker its clock and play state come from the
        // receiver. Building the wrapper once and keeping it means no surface
        // ever sees the local player paused while music is coming out of the
        // kitchen speaker.
        val playback = CastPlayback(
            scope = serviceScope,
            localPlayer = { runCatching { engine.masterPlayer }.getOrNull() },
            resolve = { item -> castStreamFor(item) },
            say = { message -> CastMirror.say(message) }
        ).also { castPlayback = it }
        val sessionPlayer = CastSessionPlayer(
            engine.masterPlayer, playback, playbackNavigationHistory, engine::isSkipFadeActive,
            requestRefill = { AutoQueueManager.scheduleAdaptiveRefill() },
        ).also {
            castSessionPlayer = it
            it.skipTransition = engine::fadedSkip
            it.beforeQueueReplacement = { player, items, startIndex ->
                archiveReplacedQueue(player, items, startIndex, null)
            }
        }

        mediaSession = MediaLibrarySession.Builder(this, sessionPlayer, callback)
            .setSessionActivity(getOpenAppPendingIntent())
            .setBitmapLoader(CoilBitmapLoader(this, serviceScope))
            .setPeriodicPositionUpdateEnabled(false)
            .build()

        attachPlayerListenerTo(sessionPlayer)
        discordPresenceListener = com.unshoo.pixelmusic.data.discord.DiscordPresence.attach(sessionPlayer)

        mediaSession?.let { session ->
            val initialButtons = buildMediaButtonPreferences(session)
            session.setMediaButtonPreferences(initialButtons)
            session.setCustomLayout(initialButtons)
            lastAppliedMediaButtonSignature = buildMediaButtonPreferencesSignature(session)
        }

        var lastAutoQueueEnabled: Boolean? = null
        serviceScope.launch {
            youtubeDatastoreRepository.settings
                .map { it.autoQueueEnabled }
                .distinctUntilChanged()
                .collect { enabled ->
                    val wasDisabled = lastAutoQueueEnabled == false
                    lastAutoQueueEnabled = enabled
                    if (enabled && wasDisabled) {
                        // resetAndReseedFromCurrentSong clears addedVideoIds fully, then
                        // appends a fresh related-songs queue on top of whatever is already
                        // queued. Deliberately NOT trimming first: trimming here raced the
                        // network fetch that rebuilds the queue and left the user with an
                        // empty queue whenever that fetch was slow or failed outright (e.g.
                        // on a weak connection).
                        AutoQueueManager.resetAndReseedFromCurrentSong()
                    } else if (!enabled) {
                        AutoQueueManager.disableAndTrimQueue()
                    }
                }
        }

        val playbackProvider = PlaybackNotificationProvider(
            context = this,
            canPromoteAsyncUpdate = {
                !isServiceDestroyed &&
                    ((!needsForegroundRepromotion && isPlaybackOngoing()) || isAppProcessForeground())
            },
            onBackgroundArtworkUpdate = { updated ->
                if (isServiceDestroyed || isPlaybackUnloadInProgress) return@PlaybackNotificationProvider
                runCatching {
                    androidx.core.app.NotificationManagerCompat.from(this)
                        .notify(updated.notificationId, updated.notification)
                }.onFailure { err ->
                    Timber.tag(TAG).w(err, "Background artwork notification update failed")
                }
            },
        ).also {
            it.setSmallIcon(R.drawable.monochrome_player)
        }
        setMediaNotificationProvider(playbackProvider)
        restoreQueueJob = serviceScope.launch {
            restorePlaybackQueueSnapshotIfNeeded()
            mediaSession?.let { refreshMediaSessionUi(it) }
            requestWidgetFullUpdate()
        }

        serviceScope.launch {
            kotlinx.coroutines.flow.combine(
                themePreferencesRepository.appThemeModeFlow,
                themePreferencesRepository.playerThemePreferenceFlow,
                themePreferencesRepository.colorPalettePreferenceFlow,
                themePreferencesRepository.albumArtPaletteStyleFlow,
                themePreferencesRepository.albumArtColorAccuracyFlow,
            ) { mode, playerTheme, palette, style, accuracy ->
                WidgetThemePrefsSnapshot(mode, playerTheme, palette, style, accuracy)
            }.collect { snap ->
                val prev = cachedWidgetThemePrefs
                cachedWidgetThemePrefs = snap
                if (prev != null && prev != snap) {
                    if (prev.paletteStyle != snap.paletteStyle || prev.colorAccuracy != snap.colorAccuracy) {
                        cachedWidgetArtworkColors = null
                        cachedWidgetArtworkThemeKey = null
                    }
                    requestWidgetFullUpdate(immediate = true)
                }
            }
        }

        serviceScope.launch {
            themePreferencesRepository.appLauncherIconFlow.drop(1).collect { iconId ->
                try {
                    val pendingIntent = getOpenAppPendingIntent()
                    mediaSession?.setSessionActivity(pendingIntent)
                    Timber.tag("MusicService").d("Updated mediaSession sessionActivity for appLauncherIcon: $iconId")
                } catch (e: Exception) {
                    Timber.tag("MusicService").w(e, "Failed to update sessionActivity for appLauncherIcon $iconId")
                }
            }
        }

        serviceScope.launch {
            musicRepository.getFavoriteSongIdsFlow().collect { ids ->
                Timber.tag("MusicService")
                    .d("favoriteSongIdsFlow(Room) collected. New ids size: ${ids.size}")
                val oldIds = favoriteSongIds
                favoriteSongIds = ids
                val currentSongId = mediaSession?.player?.currentMediaItem?.mediaId
                if (currentSongId != null) {
                    val wasFavorite = isSongFavoriteWithSet(currentSongId, oldIds)
                    val isFavorite = isSongFavoriteWithSet(currentSongId, ids)
                    if (wasFavorite != isFavorite) {
                        Timber.tag("MusicService")
                            .d("Favorite status changed for current song. Updating notification.")
                        mediaSession?.let { refreshMediaSessionUi(it, force = true) }
                        requestWidgetFullUpdate()
                    }
                }
            }
        }
    }

    private fun createSleepTimerPendingIntent(): PendingIntent {
        val intent = Intent(this, SleepTimerReceiver::class.java).apply {
            action = ACTION_SLEEP_TIMER_EXPIRED
            setPackage(packageName)
        }
        return PendingIntent.getBroadcast(
            this,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun cancelDurationSleepTimerInternal() {
        alarmManager.cancel(createSleepTimerPendingIntent())
    }

    private fun setDurationSleepTimer(minutes: Int) {
        if (minutes <= 0) {
            cancelSleepTimers()
            return
        }
        endOfTrackTimerSongId = null
        val triggerAtMillis = System.currentTimeMillis() + (minutes * 60_000L)
        val pendingIntent = createSleepTimerPendingIntent()

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (alarmManager.canScheduleExactAlarms()) {
                    alarmManager.setExactAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        triggerAtMillis,
                        pendingIntent,
                    )
                } else {
                    alarmManager.setAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        triggerAtMillis,
                        pendingIntent,
                    )
                }
            } else
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    pendingIntent,
                )
            Timber.tag(TAG).d("Sleep timer set from Wear for %d minutes", minutes)
        } catch (e: SecurityException) {
            Timber.tag(TAG).w(e, "Exact alarm denied; using inexact sleep timer")
            alarmManager.set(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
        }
    }

    private fun setEndOfTrackSleepTimer(enabled: Boolean) {
        if (!enabled) {
            endOfTrackTimerSongId = null
            Timber.tag(TAG).d("End-of-track timer disabled from Wear")
            return
        }
        cancelDurationSleepTimerInternal()
        val currentSongId = mediaSession?.player?.currentMediaItem?.mediaId
        if (currentSongId.isNullOrBlank()) {
            endOfTrackTimerSongId = null
            Timber.tag(TAG).d("End-of-track timer ignored: no active song")
            return
        }
        endOfTrackTimerSongId = currentSongId
        Timber.tag(TAG).d("End-of-track timer set from Wear for mediaId=%s", currentSongId)
    }

    private fun cancelSleepTimers() {
        cancelDurationSleepTimerInternal()
        endOfTrackTimerSongId = null
        Timber.tag(TAG).d("Sleep timers cancelled from Wear")
    }

    private fun startTemporaryForegroundForCommand() {
        val notification = NotificationCompat.Builder(
            this,
            PixelMusicApplication.NOTIFICATION_CHANNEL_ID
        )
            .setSmallIcon(R.drawable.monochrome_player)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(getString(R.string.service_processing_action))
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(getOpenAppPendingIntent())
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setOngoing(true)
            .build()
        // Pass mediaPlayback explicitly. On API 34+ a missing/mismatched type can throw
        // MissingForegroundServiceTypeException; ServiceCompat picks the right overload
        // per API level and matches the manifest-declared foregroundServiceType.
        try {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            )
        } catch (e: Exception) {
            Timber.tag(TAG).w(e, "Failed to promote service to foreground for external command")
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    stopForeground(STOP_FOREGROUND_DETACH)
                } else {
                    @Suppress("DEPRECATION")
                    stopForeground(false)
                }
            } catch (detachErr: Throwable) {
                Timber.tag(TAG).w(detachErr, "Failed to detach foreground after failed external command promotion")
            }
        }
    }

    private fun isServiceAlreadyForeground(): Boolean {
        val player = mediaSession?.player ?: return false
        return player.playWhenReady &&
            player.playbackState != Player.STATE_IDLE &&
            player.playbackState != Player.STATE_ENDED
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val startedTemporaryForegroundInOnCreate = temporaryForegroundStartedInOnCreate
        temporaryForegroundStartedInOnCreate = false
        val pendingMediaButtonForegroundStart = consumePendingMediaButtonForegroundStart()
        val forcedForegroundStart =
            intent?.getBooleanExtra(EXTRA_FORCE_FOREGROUND_ON_START, false) == true
        val isMediaButtonIntent = intent?.action == Intent.ACTION_MEDIA_BUTTON
        val needsTemporaryForeground = forcedForegroundStart ||
            pendingMediaButtonForegroundStart ||
            (isMediaButtonIntent &&
                !startedTemporaryForegroundInOnCreate &&
                !isServiceAlreadyForeground()) ||
            when (intent?.action) {
                PlayerActions.PLAY_PAUSE,
                PlayerActions.NEXT,
                PlayerActions.PREVIOUS,
                PlayerActions.FAVORITE,
                PlayerActions.PLAY_FROM_QUEUE,
                PlayerActions.SHUFFLE,
                PlayerActions.REPEAT -> true
                else -> false
            }
        if (needsTemporaryForeground && !startedTemporaryForegroundInOnCreate) {
            startTemporaryForegroundForCommand()
        }

        intent?.action?.let { action ->
            Timber.tag(TAG).d("onStartCommand widget action: %s", action)
            val player = mediaSession?.player ?: engine.masterPlayer
            when (action) {
                PlayerActions.PLAY_PAUSE -> {
                    if (player.mediaItemCount > 0) {
                        pendingWidgetPlayWhenRestored = false
                        if (player.playbackState == Player.STATE_ENDED) {
                            player.seekTo(0)
                            player.prepare()
                            player.playWhenReady = true
                        } else {
                            if (player.playbackState == Player.STATE_IDLE) {
                                player.prepare()
                            }
                            player.playWhenReady = !player.playWhenReady
                        }
                        requestWidgetFullUpdate()
                    } else {
                        handleWidgetPlayWhenQueueEmpty()
                    }
                }
                PlayerActions.NEXT -> {
                    player.seekToNext()
                    requestWidgetFullUpdate()
                }
                PlayerActions.PREVIOUS -> {
                    player.seekToPrevious()
                    requestWidgetFullUpdate()
                }
                PlayerActions.FAVORITE -> {
                    val songId = player.currentMediaItem?.mediaId
                    if (!songId.isNullOrBlank()) {
                        serviceScope.launch {
                            val updatedFavorite = musicRepository.toggleFavoriteStatus(songId)
                            val allIds = getEquivalentSongIds(songId)
                            favoriteSongIds = if (updatedFavorite) {
                                favoriteSongIds + allIds
                            } else {
                                favoriteSongIds - allIds
                            }
                            mediaSession?.let { refreshMediaSessionUi(it, force = true) }
                            requestWidgetFullUpdate()
                        }
                    }
                }
                PlayerActions.PLAY_FROM_QUEUE -> {
                    val songId = intent.getLongExtra("song_id", -1L)
                    if (songId != -1L) {
                        val timeline = player.currentTimeline
                        if (!timeline.isEmpty) {
                            val window = Timeline.Window()
                            for (i in 0 until timeline.windowCount) {
                                timeline.getWindow(i, window)
                                if (window.mediaItem.mediaId.toLongOrNull() == songId) {
                                    player.seekTo(i, C.TIME_UNSET)
                                    player.prepare()
                                    player.play()
                                    break
                                }
                            }
                        }
                    }
                }
                PlayerActions.SHUFFLE -> {
                    val newState = !isManualShuffleEnabled
                    mediaSession?.let { session ->
                        updateManualShuffleState(session, enabled = newState, broadcast = true)
                    } ?: run {
                        // Fallback if session not ready
                        isManualShuffleEnabled = newState
                        requestWidgetFullUpdate()
                    }
                }
                PlayerActions.REPEAT -> {
                    val newMode = when (player.repeatMode) {
                        Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ONE
                        Player.REPEAT_MODE_ONE -> Player.REPEAT_MODE_ALL
                        else -> Player.REPEAT_MODE_OFF
                    }
                    player.repeatMode = newMode
                    requestWidgetFullUpdate()
                }
                ACTION_SLEEP_TIMER_EXPIRED -> {
                    Timber.tag(TAG).d("Sleep timer expired action received. Pausing player.")
                    cancelDurationSleepTimerInternal()
                    player.pause()
                }
            }
        }
        val startCommandResult = super.onStartCommand(intent, flags, startId)
        if (needsTemporaryForeground) {
            val player = mediaSession?.player
            val hasValidMediaItem = player?.currentMediaItem != null || (player?.mediaItemCount ?: 0) > 0
            val isActivelyPlaying = player?.let {
                it.playWhenReady &&
                    it.playbackState != Player.STATE_IDLE &&
                    it.playbackState != Player.STATE_ENDED
            } == true
            if (!isActivelyPlaying && !hasValidMediaItem && !pendingWidgetPlayWhenRestored) {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelfResult(startId)
            } else if (!isActivelyPlaying && hasValidMediaItem) {
                // Prevent service termination and preserve media notification when paused widget actions are handled
                mediaSession?.let { refreshMediaSessionUi(it, force = false) }
            }
        }
        return if (keepPlayingInBackground) START_STICKY else startCommandResult
    }



    // ==================== FIXED TELEMETRY HELPERS ====================

    /**
     * BUGFIX: PixelMusic's unified YouTube media IDs are "youtube_<11-char-video-id>"
     * (see MusicRepositoryImpl / PlaylistViewModel, which build Song.id as
     * "youtube_${youtubeId}"). MediaItemBuilder.build() sets mediaId = song.id directly, so
     * item.mediaId for almost every YouTube song is 19 characters, NOT the bare 11-char video
     * ID YouTube's /player and /api/stats endpoints require as `docid`.
     *
     * The old code only stripped nothing at all: it passed item.mediaId straight through to
     * YouTubeTelemetryManager, so a real ping looked like docid=youtube_dQw4w9WgXcQ instead of
     * docid=dQw4w9WgXcQ. That is not a valid YouTube video ID, so InnerTube's /player lookup for
     * tracking URLs silently fails and the fallback ping YouTube receives is rejected too -
     * explaining "history updates once out of 100 songs" (the rare hit being whatever path
     * happened to hand back a bare, unprefixed ID).
     *
     * item.mediaId survives MediaItem.buildUpon().setUri(...) (used when the youtube:// URI is
     * swapped for a resolved googlevideo.com stream URL during instant playback), so mediaId is
     * always the reliable source of truth here - we never try to parse a video ID out of the
     * CDN stream URL itself.
     */
    private fun canonicalYoutubeVideoId(item: androidx.media3.common.MediaItem): String? {
        val mediaId = item.mediaId
        val rawId = when {
            mediaId.startsWith("youtube_") -> mediaId.removePrefix("youtube_")
            isLikelyYoutubeVideoId(mediaId) -> mediaId
            else -> {
                val uri = item.localConfiguration?.uri
                val metaUri = item.mediaMetadata.extras?.getString("com.unshoo.pixelmusic.external.CONTENT_URI")
                if (uri?.scheme == "youtube") {
                    uri.toString().substringAfter("youtube://").substringBefore('?')
                } else if (metaUri?.startsWith("youtube://") == true) {
                    metaUri.removePrefix("youtube://").substringBefore('?')
                } else {
                    null
                }
            }
        }
        return rawId?.takeIf { isLikelyYoutubeVideoId(it) }
    }

    /** YouTube video IDs are always exactly 11 URL-safe base64 characters. */
    private fun isLikelyYoutubeVideoId(candidate: String): Boolean =
        candidate.length == 11 && candidate.all { it.isLetterOrDigit() || it == '-' || it == '_' }

    /** True if this item is YouTube content at all (used to gate telemetry independent of ID format). */
    private fun isPodcastMediaItem(item: androidx.media3.common.MediaItem): Boolean =
        item.mediaMetadata.extras?.getString(MediaItemBuilder.EXTERNAL_EXTRA_GENRE) ==
            com.unshoo.pixelmusic.data.feed.PODCAST_GENRE

    private fun isYoutubeMediaItem(item: androidx.media3.common.MediaItem): Boolean =
        item.mediaId.startsWith("youtube_") ||
            isLikelyYoutubeVideoId(item.mediaId) ||
            item.localConfiguration?.uri?.scheme == "youtube" ||
            item.localConfiguration?.uri?.toString()?.contains("googlevideo") == true

    /**
     * Opens (or re-opens) the remote YouTube telemetry session for whatever the player is
     * currently on.
     *
     * BUGFIX (history stops recording mid-session): `lastTelemetryVideoId` used to be latched
     * unconditionally, even when YouTubeTelemetryManager refused to start a session (telemetry
     * disabled, or no login cookie yet â€” very common on a cold start, where the player begins
     * before the cookie jar has been restored). Once latched, this method never called
     * onSongChanged() for that track again, so the song played to completion with no session at
     * all and nothing reached YouTube. onSongChanged() now reports whether it actually started,
     * and we only latch on success â€” so the very next 1s tick retries.
     */
    private fun ensureTelemetrySessionForCurrentItem(player: Player) {
        if (!unshoo.ianshulyadav.pixelmusic.innertube.YouTube.hasLoginCookie()) return
        val item = player.currentMediaItem ?: return
        if (!isYoutubeMediaItem(item)) return
        // Podcasts play in guest mode: never report them to the signed-in account's history.
        if (isPodcastMediaItem(item)) {
            if (lastTelemetryVideoId != null) {
                telemetryManager.stopTelemetry()
                lastTelemetryVideoId = null
            }
            return
        }

        // BUGFIX: use the canonical 11-char video ID, not item.mediaId, as the docid.
        val videoId = canonicalYoutubeVideoId(item)
        if (videoId == null) {
            Timber.tag(TAG).w("YouTube item with no extractable video ID: mediaId=%s", item.mediaId)
            return
        }

        val durationMs = if (player.duration != androidx.media3.common.C.TIME_UNSET && player.duration > 0) {
            player.duration
        } else {
            item.mediaMetadata.extras?.getLong(MediaItemBuilder.EXTERNAL_EXTRA_DURATION, 0L) ?: 0L
        }

        // Re-arm whenever the latch disagrees with the manager's real state. The second half of
        // this condition is the self-healing watchdog: if a session was torn down by any path
        // that did not clear the latch, this notices on the next tick instead of staying silent
        // for the rest of the queue.
        if (lastTelemetryVideoId != videoId || !telemetryManager.hasActiveSessionFor(videoId)) {
            if (telemetryManager.onSongChanged(videoId, durationMs)) {
                lastTelemetryVideoId = videoId
            } else {
                lastTelemetryVideoId = null
            }
        }
    }

    private fun startTelemetryReporting() {
        telemetryJob?.cancel()
        val player = mediaSession?.player ?: engine.masterPlayer

        ensureTelemetrySessionForCurrentItem(player)
        if (player.currentMediaItem?.let { isYoutubeMediaItem(it) && !isPodcastMediaItem(it) } == true) {
            telemetryManager.onPlaybackStateChanged(true)
        }

        telemetryJob = serviceScope.launch {
            while (isActive) {
                // BUGFIX (silent telemetry death): the body used to be able to throw straight
                // out of the coroutine (a Player accessor on a released instance, a listener
                // that raised). The loop then stayed dead until the next isPlaying edge, and if
                // playback never dipped to paused - a fully gapless queue - local listening
                // accumulation AND YouTube heartbeats stopped for the rest of the session while
                // songs kept playing. That is precisely the reported symptom. The tick is now
                // individually guarded so one bad tick can never end the loop.
                try {
                    val tickPlayer = mediaSession?.player ?: engine.masterPlayer
                    if (tickPlayer.isPlaying) {
                        val positionMs = tickPlayer.currentPosition.coerceAtLeast(0L)
                        listeningStatsTracker.onProgress(positionMs, true)

                        val item = tickPlayer.currentMediaItem
                        if (item != null && isYoutubeMediaItem(item) && !isPodcastMediaItem(item) &&
                            unshoo.ianshulyadav.pixelmusic.innertube.YouTube.hasLoginCookie()
                        ) {
                            // Watchdog: re-open the session if it went missing (expired cookie
                            // restored late, a torn-down session, a mid-queue transition that
                            // no listener reported).
                            ensureTelemetrySessionForCurrentItem(tickPlayer)
                            telemetryManager.onPlaybackStateChanged(true)

                            // BUGFIX: same canonical extraction for the progress/heartbeat loop.
                            if (canonicalYoutubeVideoId(item) != null) {
                                val durationMs = if (tickPlayer.duration != androidx.media3.common.C.TIME_UNSET && tickPlayer.duration > 0) {
                                    tickPlayer.duration
                                } else 0L
                                telemetryManager.updateProgress(positionMs, durationMs)
                            }
                        }

                        // Keep the local stats session pinned to the item that is really
                        // playing. ensureSession() is a no-op when they already agree, and
                        // repairs the session when a transition callback was missed.
                        syncLocalListeningStatsFromPlayer(tickPlayer)
                    }
                } catch (ce: CancellationException) {
                    throw ce
                } catch (t: Throwable) {
                    Timber.tag(TAG).w(t, "Telemetry tick failed; loop continues")
                }
                delay(3000L)
            }
        }
    }

    private fun stopTelemetryReporting(isPause: Boolean = false) {
        telemetryJob?.cancel()
        telemetryJob = null
        val player = mediaSession?.player ?: engine.masterPlayer
        listeningStatsTracker.onPlayStateChanged(false, player.currentPosition.coerceAtLeast(0L))
        telemetryManager.onPlaybackStateChanged(false)
        if (!isPause) {
            telemetryManager.stopTelemetry()
            lastTelemetryVideoId = null
        }
    }

    /**
     * Supervises [telemetryJob].
     *
     * BUGFIX (the reported "after playing some songs no history is recorded, only songs play"):
     * every driver of history â€” local listening accumulation, YouTube watchtime heartbeats, and
     * the state=ended ping that commits a play â€” hung off a single 1s coroutine that was created
     * only on an `isPlaying -> true` edge and destroyed on the opposite edge. Any path that
     * cancelled it without a matching restart (a cancelled serviceScope child, a crossfade
     * player swap arriving between the two edges, a throwing tick, a queue that never dips to
     * paused) silenced history for the rest of the session while audio kept playing, with no
     * recovery short of a full app restart.
     *
     * This watchdog makes that class of failure self-healing: while the player is actually
     * playing, the reporting loop is guaranteed to exist within one watchdog period.
     */
    private fun startTelemetryWatchdog() {
        telemetryWatchdogJob?.cancel()
        telemetryWatchdogJob = serviceScope.launch {
            while (isActive) {
                delay(TELEMETRY_WATCHDOG_INTERVAL_MS)
                try {
                    val player = mediaSession?.player ?: engine.masterPlayer
                    if (player.isPlaying && telemetryJob?.isActive != true) {
                        Timber.tag(TAG).w("Telemetry reporting loop was dead while playing â€” restarting")
                        startTelemetryReporting()
                    }
                } catch (ce: CancellationException) {
                    throw ce
                } catch (t: Throwable) {
                    Timber.tag(TAG).w(t, "Telemetry watchdog tick failed")
                }
            }
        }
    }

    private val youtubeStalls = YouTubeStallMonitor()

    private fun startStreamContinuityWatchdog() {
        streamContinuityWatchdogJob?.cancel()
        streamContinuityWatchdogJob = serviceScope.launch {
            var previousPlayer: Player? = null
            while (isActive) {
                delay(STREAM_CONTINUITY_WATCHDOG_INTERVAL_MS)
                if (isServiceDestroyed) break
                val player = engine.masterPlayer
                if (player !== previousPlayer) {
                    previousPlayer = player
                    youtubeStalls.reset()
                }
                val item = player.currentMediaItem
                val videoId = item?.let(engine::youtubeIdOf)
                if (item == null || videoId == null || !player.playWhenReady ||
                    player.playerError != null || player.playbackSuppressionReason != Player.PLAYBACK_SUPPRESSION_REASON_NONE ||
                    (!player.isPlaying && player.playbackState != Player.STATE_BUFFERING) ||
                    castPlayback?.active == true || engine.isTransitionRunning() || engine.isSkipFadeActive() ||
                    !engine.isYouTubeStream(item)
                ) {
                    youtubeStalls.reset()
                    continue
                }
                val position = player.currentPosition.coerceAtLeast(0L)
                val index = player.currentMediaItemIndex
                when (youtubeStalls.sample(videoId, index, position, player.bufferedPosition,
                    player.isPlaying, SystemClock.elapsedRealtime())) {
                    YouTubeStallMonitor.Action.WAIT -> continue
                    YouTubeStallMonitor.Action.REFRESH -> {
                        Timber.tag(TAG).w("Refreshing stalled YouTube audio at %d ms", position)
                        val source = "youtube://$videoId"
                        engine.invalidateResolvedUri(source)
                        YoutubeHelper.markStreamStalledOrThrottled(videoId)
                        val retry = item.buildUpon().setUri(source).setCustomCacheKey(null).setMimeType(null).build()
                        engine.noteInPlaceSourceSwap(item.mediaId)
                        // Explicitly release the stalled loader even when the URI is already youtube://.
                        player.stop()
                        player.replaceMediaItem(index, retry)
                        player.seekTo(index, position)
                        player.prepare()
                    }
                    YouTubeStallMonitor.Action.STOP -> {
                        player.pause()
                        player.stop()
                        mediaSession?.sendError(SessionError(SessionError.ERROR_IO,
                            getString(R.string.playback_youtube_stalled)))
                    }
                }
            }
        }
    }

    // Prevent infinite re-resolve loops on permanent stream failures.
    private val maxStreamRecoveries = 3
    private var streamRecoveryAttempts = 0
    private var lastStreamRecoveryMediaId: String? = null

    /** Song whose lossless stream failed and that now plays a fallback; if that fails too, skip it. */
    private var losslessFallbackMediaId: String? = null
    private var playbackStartedAtMs = 0L
    private var consecutiveErrorSkips = 0
    private val maxConsecutiveErrorSkips = 3

    private fun hasUnresolvableStreamCause(error: Throwable?): Boolean {
        var cur = error
        while (cur != null) {
            if (cur is com.unshoo.pixelmusic.data.service.player.UnresolvableStreamException) return true
            cur = cur.cause
        }
        return false
    }

    private fun skipToNextOrPause(player: Player) {
        if (player.playWhenReady && player.hasNextMediaItem() &&
            consecutiveErrorSkips < maxConsecutiveErrorSkips
        ) {
            consecutiveErrorSkips++
            player.seekToNextMediaItem()
            player.prepare()
            player.play()
        } else {
            consecutiveErrorSkips = 0
            player.pause()
        }
    }

    private val playerListener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            if (isServiceDestroyed || castPlayback?.active == true) return
            PlaybackActivityTracker.buffering = player.playWhenReady && player.playbackState == Player.STATE_BUFFERING
            if (!events.containsAny(
                    Player.EVENT_TRACKS_CHANGED,
                    Player.EVENT_IS_PLAYING_CHANGED,
                    Player.EVENT_MEDIA_ITEM_TRANSITION
                )
            ) return
            missingAudioCheck.cancel()
            val master = engine.masterPlayer
            if (!master.isPlaying || master.currentTracks.isTypeSelected(C.TRACK_TYPE_AUDIO)) return
            val item = master.currentMediaItem ?: return
            val index = master.currentMediaItemIndex
            missingAudioCheck.schedule(
                stillMissing = {
                    !isServiceDestroyed && castPlayback?.active != true &&
                        master === engine.masterPlayer && master.currentMediaItemIndex == index &&
                        master.currentMediaItem == item && master.isPlaying &&
                        !master.currentTracks.isTypeSelected(C.TRACK_TYPE_AUDIO)
                },
                recover = {
                    Timber.tag(TAG).w("Playing without selected audio: id=%s positionMs=%d groups=%d",
                        item.mediaId, master.currentPosition, master.currentTracks.groups.size)
                    val fallback = engine.youtubeFallbackForLocalError(item)
                    if (fallback != null) {
                        val position = master.currentPosition
                        engine.noteInPlaceSourceSwap(item.mediaId)
                        master.replaceMediaItem(index, fallback)
                        master.seekTo(index, position)
                        master.prepare()
                    } else {
                        mediaSession?.sendError(SessionError(SessionError.ERROR_NOT_SUPPORTED,
                            getString(R.string.playback_no_playable_audio)))
                        skipToNextOrPause(master)
                    }
                }
            )
        }

        override fun onVolumeChanged(volume: Float) {
            // Fade frames are output levels, not changes to the user's volume.
            if (engine.isTransitionRunning() || engine.isSkipFadeActive() || engine.isVolumeDucked() || engine.isSourceSwapInProgress()) return
            val expectedVolume = expectedReplayGainVolume
            if (expectedVolume != null && abs(expectedVolume - volume) < 0.001f) {
                expectedReplayGainVolume = null
                return
            }
            expectedReplayGainVolume = null
            if (volume > 0.001f) {
                userSelectedVolume = volume.coerceIn(0f, 1f)
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) consecutiveErrorSkips = 0
            val now = android.os.SystemClock.elapsedRealtime()
            if (!isPlaying && playbackStartedAtMs > 0 && now - playbackStartedAtMs >= 30_000L) {
                lastStreamRecoveryMediaId = null
            }
            playbackStartedAtMs = if (isPlaying) now else 0L
            PlaybackActivityTracker.setPlaybackActive(isPlaying)
            val player = mediaSession?.player ?: engine.masterPlayer
            Timber.tag(TAG).d("onIsPlayingChanged: $isPlaying. Duration: ${player.duration}, Seekable: ${player.isCurrentMediaItemSeekable}")
            syncLocalListeningStatsFromPlayer(player)
            
            val durationMs = if (player.duration != androidx.media3.common.C.TIME_UNSET && player.duration > 0) {
                player.duration
            } else {
                player.currentMediaItem?.mediaMetadata?.extras?.getLong(MediaItemBuilder.EXTERNAL_EXTRA_DURATION, 0L) ?: 0L
            }
            scrobbleManager?.onPlayerStateChanged(isPlaying, player.currentMediaItem, durationMs)
            
            if (isPlaying) {
                startTelemetryReporting()
                // Retry attaching once playback is active.
                if (equalizerManager.hasAnyEnabledEffects && !equalizerManager.isAttached) {
                    serviceScope.launch {
                        equalizerManager.attachToAudioSessionIfNeeded(engine.getAudioSessionId())
                    }
                }
            } else {
                stopTelemetryReporting(isPause = true)
            }

            // Re-apply the last known RG volume immediately when resuming playback.
            // After a pause, ExoPlayer may reset the audio track volume internally,
            // causing a brief full-volume spike before the IO coroutine finishes.
            if (isPlaying && replayGainEnabled && !engine.isTransitionRunning() &&
                !engine.isSourceSwapInProgress() &&
                player.currentMediaItem?.mediaId == lastReplayGainMediaId
            ) {
                lastAppliedReplayGainVolume?.let { setPlayerVolume(engine.masterPlayer, it) }
            }
            // Push state immediately so the watch can foreground PixelMusic before
            // system media surfaces take over.
            requestWidgetFullUpdate(immediate = true)
            mediaSession?.let { refreshMediaSessionUi(it) }
            schedulePlaybackSnapshotPersist(immediate = !isPlaying)
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            // The user (or a pause action) stopped playback: never auto-resume it after a later restart.
            if (!playWhenReady) {
                youtubeStalls.reset()
                // Off the main thread: the first access to the prefs file loads it from disk.
                serviceScope.launch(Dispatchers.IO) {
                    runCatching { resumeAfterKillPrefs.edit().remove("marked_at").apply() }
                }
            }
            if (!playWhenReady && reason == Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY) {
                briefBluetooth?.noisyPause(SystemClock.elapsedRealtime())
                maybeResumeBriefBluetooth()
            } else {
                briefBluetooth = null
            }
            when {
                playWhenReady -> clearHeadsetReconnectResume()
                !resumeOnHeadsetReconnectEnabled -> clearHeadsetReconnectResume()
                reason == Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY -> {
                    shouldResumeAfterHeadsetReconnect = true
                    lastNoisyPauseRealtimeMs = SystemClock.elapsedRealtime()
                    Timber.tag(TAG).d("Marked playback for headset reconnect resume")
                }
                else -> clearHeadsetReconnectResume()
            }
            requestWidgetFullUpdate(immediate = true)
            mediaSession?.let { refreshMediaSessionUi(it) }
            schedulePlaybackSnapshotPersist()
        }

        override fun onAvailableCommandsChanged(availableCommands: Player.Commands) {
            val canSeek = availableCommands.contains(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM)
            val player = engine.masterPlayer
            Timber.tag(TAG).w("onAvailableCommandsChanged. Can Seek Command? $canSeek. IsSeekable? ${player.isCurrentMediaItemSeekable}. Duration: ${player.duration}")
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            Timber.tag(TAG).d("Playback state changed: $playbackState")
            val player = mediaSession?.player ?: engine.masterPlayer
            if (playbackState == Player.STATE_IDLE || playbackState == Player.STATE_ENDED) briefBluetooth = null
            if (playbackState == Player.STATE_ENDED) {
                listeningStatsTracker.finalizeCurrentSession()
                telemetryManager.stopTelemetry()
                lastTelemetryVideoId = null
                val mediaItem = player.currentMediaItem

                endOfTrackTimerSongId = null
                
                scrobbleManager?.onPlayerStateChanged(false, mediaItem, 0)
            } else {
                syncLocalListeningStatsFromPlayer(player)
                
                val durationMs = if (player.duration != androidx.media3.common.C.TIME_UNSET && player.duration > 0) {
                    player.duration
                } else {
                    player.currentMediaItem?.mediaMetadata?.extras?.getLong(MediaItemBuilder.EXTERNAL_EXTRA_DURATION, 0L) ?: 0L
                }
                scrobbleManager?.onPlayerStateChanged(player.isPlaying, player.currentMediaItem, durationMs)
            }
            mediaSession?.let { refreshMediaSessionUi(it) }
            if (!isRestoringPlaybackSnapshot) {
                schedulePlaybackSnapshotPersist(immediate = playbackState == Player.STATE_IDLE)
            }
        }

        override fun onTimelineChanged(timeline: Timeline, reason: Int) {
            requestWidgetFullUpdate()
            if (!isRestoringPlaybackSnapshot) {
                schedulePlaybackSnapshotPersist(immediate = timeline.isEmpty)
            }
            // Pre-fetch RG for the next track so the cache is warm before playback starts
            val player = engine.masterPlayer
            val nextIndex = player.nextMediaItemIndex
            if (nextIndex != androidx.media3.common.C.INDEX_UNSET) {
                runCatching { prefetchReplayGain(player.getMediaItemAt(nextIndex)) }
            }
        }

        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int
        ) {


            if (reason == Player.DISCONTINUITY_REASON_AUTO_TRANSITION ||
                reason == Player.DISCONTINUITY_REASON_SEEK
            ) {
                if (reason == Player.DISCONTINUITY_REASON_SEEK) {
                    requestWidgetFullUpdate(immediate = true)
                }
                val currentItem = mediaSession?.player?.currentMediaItem
                val oldMediaId = oldPosition.mediaItem?.mediaId
                val newMediaId = newPosition.mediaItem?.mediaId
                if (oldMediaId != null && oldMediaId == newMediaId) {
                    // Same track (e.g. repeat, seek) â€” no IO needed, apply last known RG volume
                    // immediately to avoid a spike while the coroutine reads tags again.
                    lastAppliedReplayGainVolume?.let {
                        if (!engine.isTransitionRunning() && !engine.isSourceSwapInProgress()) setPlayerVolume(engine.masterPlayer, it)
                    }
                } else {
                    // Different track â€” full recompute needed
                    applyReplayGain(currentItem)
                }
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            briefBluetooth = null
            mediaSession?.let { refreshMediaSessionUi(it, force = true) }
            this@MusicService.handleMediaItemTransition(mediaItem, reason)
        }

        override fun onMediaMetadataChanged(mediaMetadata: MediaMetadata) {
            // Some devices/apps deliver title/artist/art after transition callback.
            // Force an immediate publish for real-time watch and widget metadata.
            requestWidgetFullUpdate(immediate = true)
            mediaSession?.let { refreshMediaSessionUiWithFollowUp(it) }
            grantArtworkPermissionsForCurrentSong()
            // Only recompute RG if the track actually changed â€” onMediaMetadataChanged
            // also fires on queue edits (add/remove) without a track change, which would
            // launch a redundant IO coroutine and cause a brief volume spike.
            val currentMediaId = mediaSession?.player?.currentMediaItem?.mediaId
            if (currentMediaId != null && currentMediaId != lastReplayGainMediaId) {
                applyReplayGain(mediaSession?.player?.currentMediaItem)
            } else if (currentMediaId != null) {
                lastAppliedReplayGainVolume?.let {
                    if (!engine.isTransitionRunning() && !engine.isSourceSwapInProgress()) setPlayerVolume(engine.masterPlayer, it)
                }
            }
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            Timber.tag("MusicService")
                .d("playerListener.onShuffleModeEnabledChanged: $shuffleModeEnabled")
            requestWidgetFullUpdate()
            mediaSession?.let { refreshMediaSessionUi(it) }
            schedulePlaybackSnapshotPersist()
        }



        override fun onRepeatModeChanged(repeatMode: Int) {
            requestWidgetFullUpdate()
            mediaSession?.let { refreshMediaSessionUi(it) }
            schedulePlaybackSnapshotPersist()
        }

        override fun onPlayerError(error: PlaybackException) {
            briefBluetooth = null
            Timber.tag(TAG).e(error, "Player error code=%s message=%s", error.errorCode, error.message)

            val player = mediaSession?.player ?: engine.masterPlayer
            val currentItem = player.currentMediaItem
            val master = engine.masterPlayer
            val localIndex = master.currentMediaItemIndex
            fun stillRecoveringCurrentItem(): Boolean =
                !isServiceDestroyed && engine.masterPlayer === master && castPlayback?.active != true &&
                    localIndex in 0 until master.mediaItemCount && master.currentMediaItemIndex == localIndex &&
                    master.currentMediaItem == currentItem && master.playerError === error

            if (currentItem != null && localIndex in 0 until master.mediaItemCount &&
                master.currentMediaItem?.mediaId == currentItem.mediaId
            ) {
                engine.youtubeFallbackForLocalError(currentItem)?.let { fallback ->
                    val playWhenReady = master.playWhenReady
                    val position = master.currentPosition.coerceAtLeast(0L)
                    engine.noteInPlaceSourceSwap(currentItem.mediaId)
                    master.replaceMediaItem(localIndex, fallback)
                    master.seekTo(localIndex, position)
                    master.prepare()
                    master.playWhenReady = playWhenReady
                    return
                }
            }
            val httpError = engine.findHttpResponseException(error)
            val httpStatusCode = httpError?.responseCode
            val httpFailingUri = httpError?.dataSpec?.uri?.toString()
            val currentUri = currentItem?.localConfiguration?.uri?.toString()
            val effectiveResolvedUri = httpFailingUri
                ?: currentUri?.let { engine.peekResolvedPlaybackUri(it) }
                ?: currentUri
            fun isMonochromeUri(uriStr: String?): Boolean =
                uriStr != null && LosslessStreamResolver.isMonochromeStream(uriStr)
            fun isLosslessOrMonochromeUri(uriStr: String?): Boolean =
                LosslessStreamResolver.isLosslessUri(uriStr) || isMonochromeUri(uriStr)
            val failedSaavn = effectiveResolvedUri?.let {
                com.unshoo.pixelmusic.data.remote.youtube.YoutubeHelper.isSaavnUrl(it)
            } == true && currentItem?.let(engine::youtubeIdOf)?.let {
                com.unshoo.pixelmusic.data.addons.UnifiedSourceId.MONOCHROME in LosslessStreamResolver.failedSources(it)
            } == true
            // Lossless-source streams (Tidal/Qobuz/Deezer CDN links, deezer://, tidal-dash://,
            // flattened Apple files) expire or get evicted; they recover through the same
            // youtube:// re-resolve path, with the resolver's cached decision dropped first.
            val isLosslessStream = isLosslessOrMonochromeUri(currentUri) || isLosslessOrMonochromeUri(effectiveResolvedUri)
            val isYoutube = currentUri?.startsWith("youtube://") == true ||
                currentUri?.contains("googlevideo.com") == true ||
                currentUri?.contains("saavncdn.com") == true ||
                currentUri?.contains("jiosaavn.com") == true ||
                currentItem?.mediaId?.startsWith("youtube_") == true ||
                isLosslessStream

            val mediaId = currentItem?.mediaId
            val now = android.os.SystemClock.elapsedRealtime()
            // Time spent resolving a URL doesn't count as successful playback.
            val hadStablePlayback = playbackStartedAtMs > 0 && now - playbackStartedAtMs >= 30_000L
            playbackStartedAtMs = 0L
            val effectiveAttempt = if (mediaId == lastStreamRecoveryMediaId && !hadStablePlayback) {
                streamRecoveryAttempts + 1
            } else 0
            streamRecoveryAttempts = effectiveAttempt
            lastStreamRecoveryMediaId = mediaId

            // Invalidate any stale resolved stream so the next attempt re-fetches a fresh URL.
            if (!currentUri.isNullOrBlank() || !httpFailingUri.isNullOrBlank()) {
                if (!currentUri.isNullOrBlank()) engine.invalidateResolvedUri(currentUri)
                val youtubeVideoId: String? = when {
                    currentUri?.startsWith("youtube://") == true -> currentUri.removePrefix("youtube://")
                    currentUri?.contains("googlevideo.com") == true ||
                        currentUri?.contains("saavncdn.com") == true ||
                        currentUri?.contains("jiosaavn.com") == true ||
                        isLosslessStream -> {
                        val id = currentItem?.let { engine.youtubeIdOf(it) }
                        id?.also { engine.invalidateResolvedUri("youtube://$it") }
                    }
                    else -> currentItem?.let { engine.youtubeIdOf(it) }
                }
                val isMonochrome = isMonochromeUri(currentUri) ||
                    isMonochromeUri(effectiveResolvedUri) ||
                    currentItem?.mediaId?.startsWith("monochrome_") == true
                val monoTrackId = if (isMonochrome) {
                    currentItem?.mediaId?.takeIf { it.startsWith("monochrome_") }?.removePrefix("monochrome_")
                        ?: currentUri?.takeIf { it.startsWith("monochrome://") }?.removePrefix("monochrome://")?.substringAfterLast("/")
                } else null
                if (monoTrackId != null) {
                    com.unshoo.pixelmusic.data.service.player.StreamChoice.forget("monochrome_$monoTrackId")
                    com.unshoo.pixelmusic.data.service.player.StreamChoice.forget(monoTrackId)
                    com.unshoo.pixelmusic.data.lossless.LosslessStreamResolver.clearResolved(monoTrackId)
                    engine.invalidateResolvedUri("monochrome://$monoTrackId")
                }
                if (httpError != null && engine.isRefusedHttpCode(httpError.responseCode)) {
                    engine.recordRefusedStreamFailure(
                        failingUrl = httpFailingUri ?: effectiveResolvedUri.orEmpty(),
                        responseCode = httpError.responseCode,
                        videoId = youtubeVideoId,
                    )
                }
                if (youtubeVideoId != null) {
                    com.unshoo.pixelmusic.data.service.player.StreamChoice.forget(youtubeVideoId)
                    // Always purge failing stream cache immediately so retry resolves a fresh working stream
                    com.unshoo.pixelmusic.data.remote.youtube.YoutubeHelper.invalidateStreamCache(youtubeVideoId)
                    if (failedSaavn) {
                        LosslessStreamResolver.excludeSaavnFallback(youtubeVideoId)
                    }
                    if (isLosslessStream) {
                        val reasonSuffix = httpStatusCode?.let { " HTTP $it" }.orEmpty()
                        if (!isMonochrome && player.currentPosition > 3_000L) {
                            // Mid-song: fall back to YouTube right away instead of resolving and
                            // buffering another lossless source while the song sits stopped.
                            com.unshoo.pixelmusic.data.lossless.LosslessStreamResolver.markFailedForTrack(youtubeVideoId)
                        } else {
                            // Exclude ONLY the failing addon/source first so retry steps down the unified chain before falling back to YouTube
                            com.unshoo.pixelmusic.data.lossless.LosslessStreamResolver.markCurrentSourceFailedForTrack(
                                mediaId = youtubeVideoId,
                                reason = "Playback error ${error.errorCodeName}$reasonSuffix",
                                failingUri = effectiveResolvedUri,
                            )
                        }
                        losslessFallbackMediaId = mediaId
                    }
                    if (effectiveAttempt >= 1 && !isLosslessStream) {
                        serviceScope.launch {
                            try {
                                com.unshoo.pixelmusic.utils.potoken.BotGuardTokenGenerator.invalidatePlayerToken(youtubeVideoId)
                            } catch (_: Exception) {}
                        }
                    }
                }
            }

            val isNetworkish = error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
                error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ||
                error.errorCode == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS ||
                error.errorCode == PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND ||
                error.errorCode == PlaybackException.ERROR_CODE_IO_UNSPECIFIED ||
                error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED ||
                error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED ||
                error.errorCode == PlaybackException.ERROR_CODE_TIMEOUT ||
                (error.cause is java.io.IOException)

            if (isYoutube || isNetworkish) {
                serviceScope.launch {
                    try {
                        if (!stillRecoveringCurrentItem()) return@launch
                        val position = player.currentPosition.coerceAtLeast(0L)
                        val isMidTrack = position > 3_000L

                        if (!isLosslessStream && !failedSaavn && mediaId != null && mediaId == losslessFallbackMediaId) {
                            // Lossless already failed for this song and now its fallback failed too.
                            Timber.tag(TAG).w("Fallback stream also failed for %s; skipping to next track", mediaId)
                            withContext(Dispatchers.Main.immediate) {
                                streamRecoveryAttempts = 0
                                lastStreamRecoveryMediaId = null
                                losslessFallbackMediaId = null
                                skipToNextOrPause(player)
                            }
                            return@launch
                        }

                        if (!isMidTrack && hasUnresolvableStreamCause(error) && player.playWhenReady) {
                            if (com.unshoo.pixelmusic.data.remote.youtube.YoutubeHelper.isBotCheckedOnCurrentNetwork()) {
                                Timber.tag(TAG).w("YouTube bot-check active for %s; pausing instead of skip-looping", mediaId)
                                withContext(Dispatchers.Main.immediate) {
                                    streamRecoveryAttempts = 0
                                    lastStreamRecoveryMediaId = null
                                    consecutiveErrorSkips = 0
                                    mediaSession?.sendError(
                                        SessionError(
                                            SessionError.ERROR_IO,
                                            "YouTube asked this network to verify it is not a bot"
                                        )
                                    )
                                    player.pause()
                                }
                                return@launch
                            }
                            if (player.hasNextMediaItem()) {
                                Timber.tag(TAG).w("Stream unavailable for %s; skipping to next track", mediaId)
                                withContext(Dispatchers.Main.immediate) {
                                    streamRecoveryAttempts = 0
                                    lastStreamRecoveryMediaId = null
                                    skipToNextOrPause(player)
                                }
                                return@launch
                            }
                        }

                        if (streamRecoveryAttempts >= maxStreamRecoveries) {
                            Timber.tag(TAG).w("Stream recovery exhausted for %s (midTrack=%b); handling gracefully", mediaId, isMidTrack)
                            withContext(Dispatchers.Main.immediate) {
                                streamRecoveryAttempts = 0
                                lastStreamRecoveryMediaId = null
                                // No working stream for this song: move on instead of pausing.
                                skipToNextOrPause(player)
                            }
                            return@launch
                        }

                        val rawItem = currentItem ?: return@launch
                        val rawUriString = rawItem.localConfiguration?.uri?.toString().orEmpty()
                        val failedUriForSource = effectiveResolvedUri ?: rawUriString
                        // BUGFIX: also handle bare 11-char mediaIds for googlevideo remap
                        val rawIsLossless = isLosslessStream || isLosslessOrMonochromeUri(rawUriString)
                        // BUGFIX: JioSaavn links were re-fed unchanged; their 2h freshness mark made
                        // preResolveForPlayback() treat the failing URL as fresh -> recovery loop.
                        val rawIsSaavn = rawUriString.contains("saavncdn.com") || rawUriString.contains("jiosaavn.com") ||
                            failedUriForSource.contains("saavncdn.com") || failedUriForSource.contains("jiosaavn.com")
                        val rawNeedsSourceReset = rawUriString.contains("googlevideo.com") || rawIsLossless || rawIsSaavn
                        val ytVideoId = engine.youtubeIdOf(rawItem)

                        if (!ytVideoId.isNullOrBlank() && !isLosslessStream && !rawIsSaavn &&
                            httpError != null && engine.isRefusedHttpCode(httpError.responseCode)
                        ) {
                            com.unshoo.pixelmusic.data.remote.youtube.YoutubeHelper.noteRefusedStreamUrl(ytVideoId, failedUriForSource)
                        }

                        val isMonochrome = isMonochromeUri(rawUriString) ||
                            isMonochromeUri(failedUriForSource) ||
                            rawItem.mediaId.startsWith("monochrome_")
                        val monoTrackId = if (isMonochrome) {
                            rawItem.mediaId.takeIf { it.startsWith("monochrome_") }?.removePrefix("monochrome_")
                                ?: rawUriString.takeIf { it.startsWith("monochrome://") }?.removePrefix("monochrome://")?.substringAfterLast("/")
                        } else null

                        val item = if (
                            (rawNeedsSourceReset || isMonochrome) && !ytVideoId.isNullOrBlank()
                        ) {
                            if (rawIsSaavn) {
                                com.unshoo.pixelmusic.data.lossless.LosslessStreamResolver.markUriFresh(failedUriForSource, 0L)
                            }
                            rawItem.buildUpon()
                                .setUri(android.net.Uri.parse("youtube://$ytVideoId"))
                                .setCustomCacheKey(null)
                                .setMimeType(null)
                                .build()
                        } else if (isMonochrome && !monoTrackId.isNullOrBlank()) {
                            rawItem.buildUpon()
                                .setUri(android.net.Uri.parse("monochrome://$monoTrackId"))
                                .setMimeType(null)
                                .build()
                        } else {
                            rawItem
                        }
                        val resolved = engine.preResolveForPlayback(item)
                        if (!stillRecoveringCurrentItem()) return@launch
                        withContext(Dispatchers.Main.immediate) {
                            val wasPlaying = master.playWhenReady
                            engine.noteInPlaceSourceSwap(item.mediaId)
                            master.replaceMediaItem(localIndex, resolved)
                            master.seekTo(localIndex, position)
                            master.prepare()
                            master.playWhenReady = wasPlaying
                        }
                        Timber.tag(TAG).i("Recovered from player error by re-resolving stream at position %d ms", position)
                    } catch (cancel: CancellationException) {
                        throw cancel
                    } catch (recover: Exception) {
                        if (!stillRecoveringCurrentItem()) return@launch
                        Timber.tag(TAG).e(recover, "In-place stream recovery failed (attempt $streamRecoveryAttempts)")
                        withContext(Dispatchers.Main.immediate) {
                            try {
                                val position = player.currentPosition.coerceAtLeast(0L)
                                val isMidTrack = position > 3_000L
                                val fallbackFailed = isLosslessStream || mediaId == losslessFallbackMediaId
                                if (streamRecoveryAttempts >= maxStreamRecoveries || fallbackFailed) {
                                    Timber.tag(TAG).w("Recovery exhausted after $streamRecoveryAttempts attempts (midTrack=%b, fallbackFailed=%b); skipping", isMidTrack, fallbackFailed)
                                    streamRecoveryAttempts = 0
                                    lastStreamRecoveryMediaId = null
                                    losslessFallbackMediaId = null
                                    skipToNextOrPause(player)
                                } else {
                                    Timber.tag(TAG).w("Recovery attempt $streamRecoveryAttempts failed; preparing for retry (midTrack=%b)", isMidTrack)
                                    player.prepare()
                                }
                            } catch (skipErr: Exception) {
                                Timber.tag(TAG).e(skipErr, "Skip-after-error also failed")
                            }
                        }
                    }
                }
            } else {
                if (!stillRecoveringCurrentItem()) return
                if (effectiveAttempt == 0 && player.playWhenReady) {
                    player.prepare()
                } else {
                    Timber.tag(TAG).w("Playback recovery stopped for %s (code=%s); skipping", mediaId, error.errorCode)
                    lastStreamRecoveryMediaId = null
                    skipToNextOrPause(player)
                }
            }
        }
    }

    private fun handleMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
        val player = mediaSession?.player ?: engine.masterPlayer
        syncLocalListeningStatsFromPlayer(player, forceNewSession = true)
        grantArtworkPermissionsForCurrentSong(mediaItem)
        if (mediaItem?.mediaId != lastStreamRecoveryMediaId) {
            streamRecoveryAttempts = 0
            lastStreamRecoveryMediaId = null
        }
        if (mediaItem?.mediaId != losslessFallbackMediaId) losslessFallbackMediaId = null
        
        val durationMs = if (player.duration != androidx.media3.common.C.TIME_UNSET && player.duration > 0) {
            player.duration
        } else {
            mediaItem?.mediaMetadata?.extras?.getLong(MediaItemBuilder.EXTERNAL_EXTRA_DURATION, 0L) ?: 0L
        }
        scrobbleManager?.onPlayerStateChanged(player.isPlaying, mediaItem, durationMs)
        


        val eotTargetSongId = endOfTrackTimerSongId
        if (!eotTargetSongId.isNullOrBlank()) {
            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
                val previousSongId = engine.masterPlayer.run {
                    if (previousMediaItemIndex != C.INDEX_UNSET) {
                        runCatching { getMediaItemAt(previousMediaItemIndex).mediaId }.getOrNull()
                    } else {
                        null
                    }
                }
                if (previousSongId == eotTargetSongId) {
                    endOfTrackTimerSongId = null
                    engine.masterPlayer.seekTo(0L)
                    engine.masterPlayer.pause()
                    Timber.tag(TAG).d("Paused playback at end of track from Wear timer")
                }
            } else if (mediaItem?.mediaId != eotTargetSongId) {
                endOfTrackTimerSongId = null
                Timber.tag(TAG).d("Cleared end-of-track timer after manual track change")
            }
        }
        applyReplayGain(mediaSession?.player?.currentMediaItem)
        // Pre-fetch RG for the track after this one so it's cached when needed
        val nextIndex = engine.masterPlayer.nextMediaItemIndex
        if (nextIndex != androidx.media3.common.C.INDEX_UNSET) {
            runCatching { prefetchReplayGain(engine.masterPlayer.getMediaItemAt(nextIndex)) }
        }
        requestWidgetFullUpdate(immediate = true)
        mediaSession?.let { refreshMediaSessionUi(it, force = true) }
        schedulePlaybackSnapshotPersist(immediate = true)

        // BUG 4 FIX: Ensure new telemetry session starts on track transition (vital for gapless auto-transitions)
        // BUG 4b FIX (YT Music sync): player.isPlaying is false while the new item is still
        // buffering (STATE_BUFFERING), which is common right after a transition to a track
        // whose stream wasn't pre-resolved/cached yet. Gating solely on isPlaying meant
        // telemetry was stopped for the old track here but never restarted for the new one;
        // it only had a chance to recover later via onIsPlayingChanged(true) - and if that
        // edge never cleanly fires (e.g. isPlaying was already true and never dipped to
        // false around a near-gapless transition), YouTube Music's "now playing"/history
        // sync would silently stop updating after the first track of a session. playWhenReady
        // reflects intent to play regardless of buffering state, so include it too.
        lastTelemetryVideoId = null
        telemetryManager.stopTelemetry()
        if (player.isPlaying || player.playWhenReady) {
            startTelemetryReporting()
        }
    }

    /**
     * Applies ReplayGain volume normalization to the current track.
     * Reads RG tags from the file and adjusts player.volume accordingly.
     */
    private fun applyReplayGain(mediaItem: MediaItem?) {
        replayGainJob?.cancel()
        replayGainRequestToken += 1
        val requestToken = replayGainRequestToken

        if (mediaItem == null) {
            return
        }

        if (!replayGainEnabled) {
            pendingReplayGainVolume = null
            lastAppliedReplayGainVolume = null
            lastReplayGainMediaId = null
            if (!engine.isTransitionRunning() && !engine.isSourceSwapInProgress()) {
                setPlayerVolume(engine.masterPlayer, userSelectedVolume)
            }
            return
        }

        val mediaId = mediaItem.mediaId
        val filePath = mediaItem.mediaMetadata.extras
            ?.getString(MediaItemBuilder.EXTERNAL_EXTRA_FILE_PATH)

        if (filePath.isNullOrBlank()) {
            Timber.tag(TAG).d("ReplayGain: No file path for track, keeping user-selected volume")
            if (!engine.isTransitionRunning() && !engine.isSourceSwapInProgress()) {
                setPlayerVolume(engine.masterPlayer, userSelectedVolume)
            }
            return
        }

        val useAlbumGain = replayGainUseAlbumGain

        // Apply the last known RG volume immediately so there is no full-volume spike
        // while the IO coroutine reads the tags for the new track.
        if (!engine.isTransitionRunning() && !engine.isSourceSwapInProgress()) {
            lastAppliedReplayGainVolume?.let { setPlayerVolume(engine.masterPlayer, it) }
        }

        // Read ReplayGain tags on IO thread to avoid blocking main
        replayGainJob = serviceScope.launch {
            val rgValues = withContext(Dispatchers.IO) {
                replayGainManager.readReplayGain(filePath)
            }

            if (requestToken != replayGainRequestToken) {
                return@launch
            }

            val currentMediaId = mediaSession?.player?.currentMediaItem?.mediaId
            if (currentMediaId != mediaId) {
                Timber.tag(TAG).d("ReplayGain: Ignoring stale result for mediaId=%s", mediaId)
                return@launch
            }

            val volume = replayGainManager.getVolumeMultiplier(
                rgValues,
                useAlbumGain = useAlbumGain
            )

            if (engine.isSourceSwapInProgress()) {
                return@launch
            }
            if (engine.isTransitionRunning()) {
                // Store for application after transition completes.
                // Also pass to engine so the crossfade loop ends at the correct RG
                // volume instead of hard-coding 1f, preventing the audible jump.
                pendingReplayGainVolume = mediaId to volume
                engine.incomingTrackReplayGainVolume = volume
                Timber.tag(TAG).d("ReplayGain: Stored pending volume=%.2f for %s (transition running)",
                    volume, mediaItem.mediaMetadata.title
                )
            } else {
                pendingReplayGainVolume = null
                engine.incomingTrackReplayGainVolume = null
                lastAppliedReplayGainVolume = volume
                lastReplayGainMediaId = mediaId
                setPlayerVolume(engine.masterPlayer, volume)
                Timber.tag(TAG).d("ReplayGain: Applied volume=%.2f for %s",
                    volume, mediaItem.mediaMetadata.title
                )
            }
        }
    }

    /**
     * Returns the cached ReplayGain volume for a media item if already computed, or null.
     * Does NOT trigger an IO read â€” only reads from the in-memory cache.
     */
    private fun getCachedReplayGainVolume(mediaItem: MediaItem?): Float? {
        if (!replayGainEnabled || mediaItem == null) return null
        val filePath = mediaItem.mediaMetadata.extras
            ?.getString(MediaItemBuilder.EXTERNAL_EXTRA_FILE_PATH) ?: return null
        if (filePath.isBlank()) return null
        val cached = replayGainManager.getCachedReplayGain(filePath) ?: return null
        return replayGainManager.getVolumeMultiplier(cached, useAlbumGain = replayGainUseAlbumGain)
    }

    /**
     * Pre-fetches ReplayGain tags for a media item into the cache without applying the volume.
     * Called on queue changes and track transitions so the cache is warm by the time
     * applyReplayGain() runs, avoiding the 1-2s JNI read delay on playback start.
     */
    private fun prefetchReplayGain(mediaItem: MediaItem?) {
        if (!replayGainEnabled || mediaItem == null) return
        val filePath = mediaItem.mediaMetadata.extras
            ?.getString(MediaItemBuilder.EXTERNAL_EXTRA_FILE_PATH) ?: return
        if (filePath.isBlank()) return
        serviceScope.launch(Dispatchers.IO) {
            replayGainManager.readReplayGain(filePath)
        }
    }

    private fun setPlayerVolume(player: Player, volume: Float) {
        val safeVolume = if (volume <= 0.001f) {
            if (userSelectedVolume > 0.05f) userSelectedVolume else 1f
        } else {
            volume.coerceIn(0.01f, 1f)
        }
        val clampedVolume = safeVolume.coerceIn(0.01f, 1f)
        expectedReplayGainVolume = clampedVolume
        if (player === engine.masterPlayer) engine.setMasterRestVolume(clampedVolume)
        else player.volume = clampedVolume
    }

    private fun onTransitionFinished() {
        val player = engine.masterPlayer
        val pending = pendingReplayGainVolume?.takeIf { it.first == player.currentMediaItem?.mediaId }?.second
        pendingReplayGainVolume = null

        if (!replayGainEnabled) {
            setPlayerVolume(player, userSelectedVolume)
            Timber.tag(TAG).d("ReplayGain: Transition finished, RG disabled â€” restored userSelectedVolume=%.2f", userSelectedVolume)
            return
        }

        if (pending != null) {
            // The crossfade loop ramps to this value; apply it now as the stable post-fade volume.
            // Also update lastAppliedReplayGainVolume so any subsequent onPositionDiscontinuity
            // (REASON_AUTO_TRANSITION fires right after crossfade ends) uses this value
            // immediately instead of launching a new IO coroutine and causing a spike.
            lastAppliedReplayGainVolume = pending
            lastReplayGainMediaId = player.currentMediaItem?.mediaId
            setPlayerVolume(player, pending)
            Timber.tag(TAG).d("ReplayGain: Transition finished, applied pending volume=%.2f", pending)
        } else {
            // No pending volume was computed during transition, trigger full computation
            applyReplayGain(mediaSession?.player?.currentMediaItem)
            Timber.tag(TAG).d("ReplayGain: Transition finished, no pending volume â€” triggering full recomputation")
        }
    }

    /**
     * The casting half, switched on once the session exists.
     *
     * [CastController] owns route discovery and the session; [CastPlayback] owns
     * what plays on the receiver. Nothing else in the app touches a `CastSession`
     * any more â€” the UI observes [CastMirror], the player layer is
     * [CastSessionPlayer]. That one-way ownership is the fix: the old code had
     * the screen, the ViewModel *and* the service loading the receiver's queue,
     * each overwriting the other.
     */
    private fun initializeCast() {
        val playback = castPlayback ?: return
        CastController.ensureStarted(this)
        CastController.attach(playback)

        // A refusal ("this track can't be cast") belongs where the listener can
        // see it, not in a log nobody reads.
        serviceScope.launch {
            CastMirror.message.collect { text ->
                if (text.isNullOrBlank()) return@collect
                Timber.tag(TAG).w("Cast: %s", text)
                CastMirror.consumeMessage()
            }
        }
    }

    /**
     * Re-points the session at a new local player instance, keeping the casting
     * wrapper in front of it. Called on start-up and after every crossfade swap.
     */
    private fun bindSessionPlayer(localPlayer: Player, logMessage: String) {
        val playback = castPlayback
        if (playback == null) {
            publishMediaSessionPlayer(localPlayer, logMessage)
            return
        }
        val previous = castSessionPlayer
        if (previous?.wraps(localPlayer) == true) {
            publishMediaSessionPlayer(previous, logMessage)
            return
        }
        val wrapper = CastSessionPlayer(
            localPlayer, playback, playbackNavigationHistory, engine::isSkipFadeActive,
            requestRefill = { AutoQueueManager.scheduleAdaptiveRefill() },
        )
        wrapper.skipTransition = engine::fadedSkip
        wrapper.beforeQueueReplacement = { player, items, startIndex ->
            archiveReplacedQueue(player, items, startIndex, null)
        }
        castSessionPlayer = wrapper
        publishMediaSessionPlayer(wrapper, logMessage)
        if (previous !== wrapper) previous?.release()
    }

    /**
     * Turns one of this app's media items into something a receiver can open on
     * its own: an absolute URL and a content type.
     *
     * A Chromecast cannot resolve `youtube://` or `telegram://` and cannot read a
     * file on this phone, so both are settled here first â€” the first through the
     * engine's own resolver, the second by handing the file out over the LAN
     * ([LanCastSource]). Tracks that cannot be settled are refused, and
     * [CastPlayback] says so, instead of being loaded and left silent.
     */
    private suspend fun castStreamFor(item: MediaItem): CastStream? {
        val resolved = runCatching { engine.resolveMediaItem(item) }.getOrNull()
        val uri = resolved?.localConfiguration?.uri
            ?: item.localConfiguration?.uri
            ?: return null
        val declaredMime = resolved?.localConfiguration?.mimeType
            ?: item.localConfiguration?.mimeType

        return when (uri.scheme?.lowercase()) {
            "http", "https" -> CastStream(
                url = uri.toString(),
                mimeType = declaredMime ?: CastPlayback.mimeTypeOf(uri.toString())
            )
            "content", "file" -> {
                val songId = CarLibraryTree.songIdOf(item.mediaId)
                val session = CastController.currentSession
                val allowed = (queueSongIds() + songId).distinct()
                val serverAddress = LanCastSource.ensureRunning(this, session, allowed) ?: run {
                    Timber.tag(TAG).w("Cast: LAN server unavailable for local track %s", songId)
                    return null
                }
                val url = LanCastSource.urlFor(serverAddress, songId, allowed, session) ?: return null
                CastStream(
                    url = url,
                    mimeType = declaredMime ?: CastPlayback.mimeTypeOf(url)
                )
            }
            else -> {
                Timber.tag(TAG).w("Cast: %s has no castable form (scheme=%s)", item.mediaId, uri.scheme)
                null
            }
        }
    }

    /** The song ids the session player is holding right now, in order. */
    private fun queueSongIds(): List<String> {
        val player = runCatching { engine.masterPlayer }.getOrNull() ?: return emptyList()
        return (0 until player.mediaItemCount).map {
            CarLibraryTree.songIdOf(player.getMediaItemAt(it).mediaId)
        }
    }

    private fun teardownCast() {
        castSessionPlayer?.release()
        castSessionPlayer = null
        castPlayback?.let { playback ->
            CastController.detach(playback)
            playback.release()
        }
        castPlayback = null
        LanCastSource.stop(this)
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val session = mediaSession
        val activePlayer = session?.player ?: engine.masterPlayer
        val hasMediaItems = activePlayer.mediaItemCount > 0 || engine.masterPlayer.currentMediaItem != null
        val isPlaybackActive = activePlayer.playWhenReady || activePlayer.isPlaying || isPlaybackOngoing()

        if (keepPlayingInBackground && (hasMediaItems || isPlaybackActive || session != null)) {
            Timber.tag(TAG).i(
                "Task removed with keepPlayingInBackground=true. Preserving service and playback."
            )
            // Vivo/OPPO-family cleaners kill the whole process right after this callback, which no
            // service code can prevent. Save the exact queue/position now and leave a marker, so
            // that when Android restarts this START_STICKY service it resumes playback by itself.
            if (activePlayer.playWhenReady || activePlayer.isPlaying) {
                runCatching { persistPlaybackSnapshotBlocking() }
                markResumeAfterKill()
            }
            if (session != null && !isPlaybackOngoing()) {
                if (isAppProcessForeground()) {
                    Timber.tag(TAG).w(
                        "Task removed while playing without foreground state; re-promoting."
                    )
                    try {
                        onUpdateNotification(session, startInForegroundRequired = true)
                    } catch (e: Exception) {
                        needsForegroundRepromotion = true
                        Timber.tag(TAG).w(e, "Failed to re-promote foreground onTaskRemoved")
                    }
                } else {
                    needsForegroundRepromotion = true
                    publishPlaybackNotification(session, false)
                }
            }
            return
        }

        Timber.tag(TAG).d("Task removed and keepPlayingInBackground is false. Stopping playback and unloading.")
        stopPlaybackAndUnload(reason = "task_removed", preservePlaybackSnapshot = true)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? =
        if (isServiceDestroyed) null else mediaSession

    override fun onDestroy() {
        if (activeInstance === this) activeInstance = null
        isServiceDestroyed = true
        streamContinuityWatchdogJob?.cancel()
        PlaybackActivityTracker.buffering = false
        PlaybackActivityTracker.setPlaybackActive(false)
        telemetryManager.destroy()
        playbackSnapshotPersistJob?.cancel()
        playbackSnapshotDelayPending = false
        mediaSessionButtonRefreshJob?.cancel()
        followUpMediaSessionUiRefreshJob?.cancel()
        followUpWidgetUpdateJob?.cancel()
        debouncedWidgetUpdateJob?.cancel()
        teardownCast()
        unregisterHeadsetReconnectMonitor()
        replayGainJob?.cancel()
        scrobbleManager?.destroy()
        scrobbleManager = null

        // Detach YouTube radio-mode auto-queue and stream-URL preloader
        AutoQueueManager.detach(engine.masterPlayer)
        QueuePreloadManager.detach(engine.masterPlayer)

        engine.removePlayerSwapListener(playerSwapListener)
        engine.beforeQueueReplacement = null
        engine.removeNextPlayerPreparedListener(nextPlayerPreparedListener)
        engine.removeTransitionDisplayPlayerListener(transitionDisplayPlayerListener)
        engine.removeTransitionFinishedListener(transitionFinishedListener)
        discordPresenceListener?.let { mediaSession?.player?.removeListener(it) }
        discordPresenceListener = null
        observedMusicPlayer?.removeListener(playerListener)
        observedMusicPlayer = null
        mediaSession?.player?.removeListener(playerListener)
        engine.masterPlayer.removeListener(playerListener)

        mediaSession?.run {
            release()
            mediaSession = null
        }
        engine.setOnPlayerAboutToBeReleasedListener {}
        engine.release()
        controller.release()
        serviceScope.cancel()
        clearListener()
        super.onDestroy()
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        requestWidgetFullUpdate(immediate = true)
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        // Release in-process bitmap caches when the system signals memory pressure.
        // MusicService holds up to ~220 KB in cachedWidgetArtBytes and another copy
        // in the most recently delivered widget state. Under moderate-to-critical
        // pressure these are safe to drop â€” the next widget update cycle will reload them.
        //
        // Raw int value used instead of deprecated ComponentCallbacks2 constant:
        //   TRIM_MEMORY_RUNNING_LOW = 10
        // This single threshold covers all higher-severity levels too
        // (TRIM_MEMORY_BACKGROUND = 40, TRIM_MEMORY_COMPLETE = 80, etc.).
        if (level >= 10 /* TRIM_MEMORY_RUNNING_LOW */) {
            Timber.tag(TAG).d("onTrimMemory(level=%d): releasing widget bitmap caches", level)
            MusicWidgets.trimMemory()
            // UI_HIDDEN is when the home screen becomes visible. Keep pending cover work alive.
            if (coverJob?.isActive != true && level != TRIM_MEMORY_UI_HIDDEN) invalidateCachedWidgetArtwork()
            // Drop the stale PlayerInfo copy so its embedded ByteArray is GC-eligible.
            // The next widget update will rebuild it from scratch.
            widgetDelivery.invalidate()
            // Sweep expired resolved-stream-URL entries so a long session doesn't
            // accumulate an unbounded cache. Purely memory hygiene: every read path
            // already re-validates expiry before trusting a cached URL.
            com.unshoo.pixelmusic.data.remote.youtube.YoutubeHelper.pruneExpiredCaches()
        }
    }

    private fun registerHeadsetReconnectMonitor() {
        val callback = object : AudioDeviceCallback() {
            // registerAudioDeviceCallback reports every already-connected device once right away;
            // that is not a route change, so it must not rebuild the effects.
            private var primed = false

            override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
                if (!primed) {
                    primed = true
                    return
                }
                if (addedDevices.any { it.isSink }) {
                    verifyEqualizerOnRouteChange()
                    requestWidgetFullUpdate(immediate = true)
                }
                val output = addedDevices.firstOrNull { it.isSink && isReconnectableHeadsetOutput(it) } ?: return
                val player = observedMusicPlayer
                val mediaId = player?.currentMediaItem?.mediaId
                briefBluetooth = if (player != null && player.isPlaying && !mediaId.isNullOrEmpty() &&
                    player.deviceInfo.playbackType == androidx.media3.common.DeviceInfo.PLAYBACK_TYPE_LOCAL &&
                    output.type in listOf(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLE_HEADSET,
                        AudioDeviceInfo.TYPE_BLE_SPEAKER)
                ) BriefBluetoothConnection(output.id, mediaId, SystemClock.elapsedRealtime()) else null
                maybeResumeAfterHeadsetReconnect()
            }

            override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) {
                removedDevices.filter { it.isSink && isReconnectableHeadsetOutput(it) }.forEach {
                    briefBluetooth?.removed(it.id, SystemClock.elapsedRealtime())
                    maybeResumeBriefBluetooth()
                }
                if (removedDevices.any { it.isSink }) {
                    verifyEqualizerOnRouteChange()
                    requestWidgetFullUpdate(immediate = true)
                }
            }
        }

        audioManager.registerAudioDeviceCallback(callback, null)
        headsetReconnectCallback = callback
    }

    private var routeChangeEqJob: Job? = null

    /**
     * After an output-device change the effects can still look "attached" while the chain on the
     * new output has lost its settings, so always rebuild them. Debounced: a switch usually
     * reports a removal and an addition back to back, and the route needs a moment to settle.
     */
    private fun verifyEqualizerOnRouteChange() {
        if (!equalizerManager.hasAnyEnabledEffects) return
        routeChangeEqJob?.cancel()
        routeChangeEqJob = serviceScope.launch {
            delay(ROUTE_CHANGE_EQ_SETTLE_MS)
            val sessionId = engine.getAudioSessionId()
            if (sessionId != 0) {
                equalizerManager.reattachAfterRouteChange(sessionId)
            }
        }
    }

    private fun maybeResumeBriefBluetooth() {
        val connection = briefBluetooth ?: return
        if (!connection.canResume(SystemClock.elapsedRealtime())) return
        serviceScope.launch {
            // Let audio policy settle before checking for other playback or a call.
            delay(200)
            if (briefBluetooth !== connection) return@launch
            briefBluetooth = null
            val player = observedMusicPlayer ?: return@launch
            if (player.currentMediaItem?.mediaId != connection.mediaId || player.playWhenReady ||
                player.playbackState != Player.STATE_READY || player.playerError != null ||
                player.playbackSuppressionReason != Player.PLAYBACK_SUPPRESSION_REASON_NONE ||
                audioManager.mode != AudioManager.MODE_NORMAL || audioManager.isMusicActive ||
                hasReconnectableHeadsetOutput()
            ) return@launch
            Timber.tag(TAG).d("Resuming after Bluetooth disconnected within one second")
            clearHeadsetReconnectResume()
            player.play()
        }
    }

    private fun unregisterHeadsetReconnectMonitor() {
        briefBluetooth = null
        headsetReconnectCallback?.let { callback ->
            runCatching { audioManager.unregisterAudioDeviceCallback(callback) }
        }
        headsetReconnectCallback = null
        clearHeadsetReconnectResume()
    }

    private fun maybeResumeAfterHeadsetReconnect() {
        if (!resumeOnHeadsetReconnectEnabled || !shouldResumeAfterHeadsetReconnect) return

        val elapsedSinceNoisyPause = SystemClock.elapsedRealtime() - lastNoisyPauseRealtimeMs
        if (elapsedSinceNoisyPause > HEADSET_RECONNECT_RESUME_WINDOW_MS) {
            clearHeadsetReconnectResume()
            return
        }

        if (!hasReconnectableHeadsetOutput()) {
            return
        }

        val player = engine.masterPlayer
        if (
            player.currentMediaItem == null ||
            player.playWhenReady ||
            player.playbackState == Player.STATE_IDLE ||
            player.playbackState == Player.STATE_ENDED
        ) {
            clearHeadsetReconnectResume()
            return
        }

        Timber.tag(TAG).d("Resuming playback after headset reconnect")
        clearHeadsetReconnectResume()
        player.play()
    }

    private fun hasReconnectableHeadsetOutput(): Boolean {
        return audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            .any(::isReconnectableHeadsetOutput)
    }

    private fun isReconnectableHeadsetOutput(device: AudioDeviceInfo): Boolean {
        return when (device.type) {
            AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
            AudioDeviceInfo.TYPE_USB_HEADSET,
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
            AudioDeviceInfo.TYPE_BLE_HEADSET,
            AudioDeviceInfo.TYPE_BLE_SPEAKER -> true
            else -> false
        }
    }

    private fun clearHeadsetReconnectResume() {
        shouldResumeAfterHeadsetReconnect = false
        lastNoisyPauseRealtimeMs = 0L
    }

    // True while a debounced snapshot write is waiting out its delay. Its snapshot is captured when
    // it runs (not when it was scheduled), so further debounced requests in that window are
    // coalesced into it instead of cancelling and relaunching the job on every event.
    @Volatile
    private var playbackSnapshotDelayPending = false

    private fun schedulePlaybackSnapshotPersist(immediate: Boolean = false) {
        if (isPlaybackUnloadInProgress) {
            return
        }
        if (!immediate && playbackSnapshotDelayPending) {
            return
        }
        playbackSnapshotPersistJob?.cancel()
        playbackSnapshotDelayPending = !immediate
        playbackSnapshotPersistJob = serviceScope.launch {
            if (!immediate) {
                delay(PLAYBACK_SNAPSHOT_DEBOUNCE_MS)
            }
            playbackSnapshotDelayPending = false
            persistPlaybackSnapshot()
        }
    }

    private suspend fun persistPlaybackSnapshot(playWhenReadyOverride: Boolean? = null) {
        if (isRestoringPlaybackSnapshot) return
        val snapshot = capturePlaybackSnapshot(playWhenReadyOverride)
        runCatching {
            userPreferencesRepository.setPlaybackQueueSnapshot(snapshot)
        }.onFailure { e ->
            Timber.tag(TAG).w(e, "Failed to persist playback snapshot")
        }
    }

    private suspend fun capturePlaybackSnapshot(playWhenReadyOverride: Boolean? = null): PlaybackQueueSnapshot? =
        withContext(Dispatchers.Main.immediate) {
            capturePlaybackSnapshotFromPlayer(playWhenReadyOverride)
        }

    // Reuse cache for [capturePlaybackSnapshotFromPlayer]. Main-thread only: every read of the
    // player already has to happen on its application thread.
    private var cachedSnapshotSources: List<MediaItem> = emptyList()
    private var cachedSnapshotItems: List<PlaybackQueueItemSnapshot> = emptyList()

    /**
     * Per-item snapshot entries for the whole queue.
     *
     * The snapshot is persisted on every play/pause, state change and timeline event, but the queue
     * itself almost never changes between those. Rebuilding it meant allocating an entry plus several
     * strings for every song on the main thread each time (thousands of objects for a large queue).
     * Entries are a pure function of each [MediaItem], and a replaced item is a new instance, so when
     * every item is reference-identical to the last capture the previous entries are still exact.
     * Any difference (added, removed, reordered or replaced item) falls through to a full rebuild.
     */
    private fun snapshotItemsFor(player: Player, mediaItemCount: Int): List<PlaybackQueueItemSnapshot> {
        val cachedSources = cachedSnapshotSources
        if (cachedSources.size == mediaItemCount) {
            var unchanged = true
            for (index in 0 until mediaItemCount) {
                if (player.getMediaItemAt(index) !== cachedSources[index]) {
                    unchanged = false
                    break
                }
            }
            if (unchanged) return cachedSnapshotItems
        }

        val sources = ArrayList<MediaItem>(mediaItemCount)
        val items = ArrayList<PlaybackQueueItemSnapshot>(mediaItemCount)
        for (index in 0 until mediaItemCount) {
            val mediaItem = player.getMediaItemAt(index)
            sources.add(mediaItem)
            val metadata = mediaItem.mediaMetadata
            val rawContentUri = metadata.extras?.getString(MediaItemBuilder.EXTERNAL_EXTRA_CONTENT_URI)
            val localUri = mediaItem.localConfiguration?.uri?.toString()
            val uri = when {
                mediaItem.mediaId.startsWith("youtube_") -> "youtube://${mediaItem.mediaId.removePrefix("youtube_")}"
                mediaItem.mediaId.length == 11 && !mediaItem.mediaId.startsWith("external:") -> "youtube://${mediaItem.mediaId}"
                rawContentUri?.startsWith("youtube://") == true -> rawContentUri
                localUri?.startsWith("youtube://") == true -> localUri
                !rawContentUri.isNullOrBlank() && !rawContentUri.startsWith("http") -> rawContentUri
                !rawContentUri.isNullOrBlank() -> rawContentUri
                else -> localUri
            }

            val finalUri = if (!uri.isNullOrBlank()) {
                uri
            } else if (mediaItem.mediaId.startsWith("youtube_")) {
                "youtube://${mediaItem.mediaId.removePrefix("youtube_")}"
            } else if (mediaItem.mediaId.length == 11 && !mediaItem.mediaId.startsWith("external:")) {
                "youtube://${mediaItem.mediaId}"
            } else {
                null
            }

            if (mediaItem.mediaId.isBlank() || finalUri.isNullOrBlank()) {
                continue
            }

            val durationMs = metadata.extras
                ?.getLong(MediaItemBuilder.EXTERNAL_EXTRA_DURATION)
                ?.takeIf { it > 0L }

            val rawArt = resolveStoredArtworkUriString(metadata)
            val cleanArt = MediaItemBuilder.resolveArtworkUri(rawArt, mediaItem.mediaId, finalUri.removePrefix("youtube://"))

            items.add(
                PlaybackQueueItemSnapshot(
                    mediaId = mediaItem.mediaId,
                    uri = finalUri,
                    title = metadata.title?.toString(),
                    artist = metadata.artist?.toString(),
                    albumTitle = metadata.albumTitle?.toString(),
                    artworkUri = cleanArt,
                    durationMs = durationMs,
                    unshuffledIndex = MediaItemBuilder.unshuffledIndex(mediaItem),
                    manuallyQueued = MediaItemBuilder.isManuallyQueued(mediaItem),
                )
            )
        }

        cachedSnapshotSources = sources
        cachedSnapshotItems = items
        return items
    }

    private var queueHistorySourceName: String? = null
    private var queueHistoryStartMediaId: String? = null

    private fun archiveReplacedQueue(
        player: Player,
        replacement: List<MediaItem>?,
        startIndex: Int,
        sourceName: String?,
    ): Boolean {
        var archived = false
        if (replacement == null || player.shouldArchiveQueueBeforeReplacing(replacement)) {
            val items = snapshotItemsFor(player, player.mediaItemCount)
            if (items.size >= 2) {
                val entry = PlaybackQueueHistoryEntry(
                    id = java.util.UUID.randomUUID().toString(),
                    name = queueHistorySourceName,
                    items = items,
                    startIndex = items.indexOfFirst { it.mediaId == queueHistoryStartMediaId }.coerceAtLeast(0),
                    savedAtEpochMs = System.currentTimeMillis(),
                )
                archived = true
                appScope.launch {
                    try {
                        userPreferencesRepository.recordQueueHistory(entry)
                    } catch (error: java.io.IOException) {
                        Timber.tag(TAG).w(error, "Could not save replaced queue")
                    }
                }
            }
        }
        queueHistorySourceName = sourceName?.takeUnless { it.isBlank() || it == "None" }
        queueHistoryStartMediaId = replacement?.getOrNull(startIndex)?.mediaId
        return archived
    }

    private fun capturePlaybackSnapshotFromPlayer(
        playWhenReadyOverride: Boolean? = null
    ): PlaybackQueueSnapshot? {
        val player = engine.masterPlayer
        val mediaItemCount = player.mediaItemCount
        if (mediaItemCount <= 0) {
            cachedSnapshotSources = emptyList()
            cachedSnapshotItems = emptyList()
            return null
        }

        val snapshotItems = snapshotItemsFor(player, mediaItemCount)

        if (snapshotItems.isEmpty()) {
            return null
        }

        val currentMediaId = player.currentMediaItem?.mediaId
        val indexFromMediaId = currentMediaId
            ?.let { id -> snapshotItems.indexOfFirst { it.mediaId == id } }
            ?.takeIf { it >= 0 }

        val safeCurrentIndex = when {
            indexFromMediaId != null -> indexFromMediaId
            player.currentMediaItemIndex in snapshotItems.indices -> player.currentMediaItemIndex
            else -> 0
        }

        val safeRepeatMode = when (player.repeatMode) {
            Player.REPEAT_MODE_OFF,
            Player.REPEAT_MODE_ONE,
            Player.REPEAT_MODE_ALL -> player.repeatMode
            else -> Player.REPEAT_MODE_OFF
        }

        return PlaybackQueueSnapshot(
            items = snapshotItems,
            currentMediaId = currentMediaId,
            currentIndex = safeCurrentIndex,
            currentPositionMs = player.currentPosition.coerceAtLeast(0L),
            playWhenReady = playWhenReadyOverride ?: player.playWhenReady,
            repeatMode = safeRepeatMode,
            shuffleEnabled = isManualShuffleEnabled,
        )
    }

    // â”€â”€ Resume after an OEM "clear from Recents" kill â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€
    private val resumeAfterKillPrefs by lazy {
        getSharedPreferences("playback_resume_after_kill", MODE_PRIVATE)
    }

    private fun markResumeAfterKill() {
        // commit(), not apply(): the process may die before an async write lands.
        resumeAfterKillPrefs.edit().putLong("marked_at", System.currentTimeMillis()).commit()
    }

    /** True once if playback was interrupted by a Recents kill in the last few minutes. */
    private fun consumeResumeAfterKill(): Boolean {
        val markedAt = resumeAfterKillPrefs.getLong("marked_at", 0L)
        if (markedAt == 0L) return false
        resumeAfterKillPrefs.edit().remove("marked_at").commit()
        return System.currentTimeMillis() - markedAt in 0L..RESUME_AFTER_KILL_WINDOW_MS
    }

    private fun handleWidgetPlayWhenQueueEmpty() {
        if (pendingWidgetPlayWhenRestored && restoreQueueJob?.isActive == true) {
            pendingWidgetPlayWhenRestored = false
            return
        }
        pendingWidgetPlayWhenRestored = true
        val priorRestore = restoreQueueJob
        restoreQueueJob = serviceScope.launch {
            priorRestore?.join()
            if (engine.masterPlayer.mediaItemCount == 0) {
                restorePlaybackQueueSnapshotIfNeeded()
            }
            withContext(Dispatchers.Main.immediate) {
                val currentPlayer = mediaSession?.player ?: engine.masterPlayer
                val shouldPlay = pendingWidgetPlayWhenRestored
                pendingWidgetPlayWhenRestored = false
                if (shouldPlay && currentPlayer.mediaItemCount > 0) {
                    if (currentPlayer.playbackState == Player.STATE_IDLE) {
                        currentPlayer.prepare()
                    } else if (currentPlayer.playbackState == Player.STATE_ENDED) {
                        currentPlayer.seekTo(0)
                    }
                    currentPlayer.playWhenReady = true
                    mediaSession?.let { refreshMediaSessionUi(it) }
                } else if (!currentPlayer.playWhenReady && currentPlayer.mediaItemCount == 0) {
                    stopForeground(STOP_FOREGROUND_REMOVE)
                }
                requestWidgetFullUpdate()
            }
        }
    }

    private suspend fun restorePlaybackQueueSnapshotIfNeeded() {
        val alreadyHasQueue = withContext(Dispatchers.Main.immediate) {
            engine.masterPlayer.mediaItemCount > 0
        }
        if (alreadyHasQueue) return

        val snapshot = runCatching {
            userPreferencesRepository.getPlaybackQueueSnapshotOnce()
        }.getOrNull() ?: return

        if (snapshot.items.isEmpty()) {
            return
        }

        val restoredItems = repairHashedYoutubeUris(snapshot.items).mapNotNull(::buildMediaItemFromSnapshot)
        if (restoredItems.isEmpty()) {
            return
        }

        val resolvedIndex = snapshot.resolveCurrentIndex(restoredItems.map { it.mediaId })

        // Preserve entire queue history across cold restore
        val preparedItems = restoredItems.toMutableList()
        val targetIndex = if (resolvedIndex in preparedItems.indices) resolvedIndex else 0
        val currentItem = preparedItems.getOrNull(targetIndex) ?: return

        // Do not block player restoration on resolving the track's streaming URI from network.
        // Instead, restore immediately with the unresolved media item so the UI displays the song instantly.
        // The URI resolution is launched asynchronously to warm up the cache with fresh URLs.
        serviceScope.launch(Dispatchers.IO) {
            runCatching { engine.preResolveForPlayback(currentItem) }
        }

        withContext(Dispatchers.Main.immediate) {
            val player = engine.masterPlayer
            if (player.mediaItemCount > 0) {
                return@withContext
            }

            val safeRepeatMode = when (snapshot.repeatMode) {
                Player.REPEAT_MODE_OFF,
                Player.REPEAT_MODE_ONE,
                Player.REPEAT_MODE_ALL -> snapshot.repeatMode
                else -> Player.REPEAT_MODE_OFF
            }

            isRestoringPlaybackSnapshot = true
            try {
                // Restore entire queue preserving preceding history, starting at targetIndex
                player.setMediaItems(
                    preparedItems,
                    targetIndex,
                    snapshot.currentPositionMs.coerceAtLeast(0L)
                )
                player.repeatMode = safeRepeatMode
                player.shuffleModeEnabled = snapshot.shuffleEnabled
                isManualShuffleEnabled = snapshot.shuffleEnabled
                // Paused restore: do NOT call player.prepare()!
                // setMediaItems() alone creates the timeline and populates currentMediaItem.
                // Delaying prepare() until playback is actually requested avoids loading
                // unresolved cloud streams in the background on cold start.
                player.playWhenReady = false
            } finally {
                isRestoringPlaybackSnapshot = false
            }
        }

        // SharedPreferences read + commit() hit the disk: keep it off the main thread
        // (StrictMode DiskRead at this call site). The result drives the Main-side resume below.
        val resumeAfterKill = withContext(Dispatchers.IO) { consumeResumeAfterKill() }
        if (resumeAfterKill || pendingWidgetPlayWhenRestored) {
            withContext(Dispatchers.Main.immediate) {
                val player = engine.masterPlayer
                val shouldPlay = resumeAfterKill || pendingWidgetPlayWhenRestored
                pendingWidgetPlayWhenRestored = false
                if (shouldPlay && player.mediaItemCount > 0) {
                    Timber.tag(TAG).i(
                        "Starting playback after queue restore (resumeAfterKill=%s)",
                        resumeAfterKill
                    )
                    player.prepare()
                    player.playWhenReady = true
                }
            }
        }

        Timber.tag(TAG).i(
            "Restored playback queue snapshot: totalItems=%d targetIndex=%d position=%d",
            preparedItems.size,
            targetIndex,
            snapshot.currentPositionMs
        )
        schedulePlaybackSnapshotPersist(immediate = true)

    }

    /**
     * Queues saved by older builds can hold `youtube://-15â€¦` (a hashed song id where the video id
     * belongs). Look the real video id up in the library so those tracks play again; entries that
     * can't be repaired are left as they are and fail fast in the resolver instead of buffering.
     */
    private suspend fun repairHashedYoutubeUris(
        items: List<PlaybackQueueItemSnapshot>
    ): List<PlaybackQueueItemSnapshot> {
        if (items.none { isHashedYoutubeUri(it.uri) }) return items
        return withContext(Dispatchers.IO) {
            items.map { item ->
                if (!isHashedYoutubeUri(item.uri)) return@map item
                val song = runCatching { musicRepository.getSong(item.mediaId).first() }.getOrNull()
                val videoId = song?.youtubeId?.takeIf { YOUTUBE_VIDEO_ID_REGEX.matches(it) }
                    ?: song?.contentUriString
                        ?.takeIf { it.startsWith("youtube://") }
                        ?.removePrefix("youtube://")
                        ?.takeIf { YOUTUBE_VIDEO_ID_REGEX.matches(it) }
                if (videoId != null) {
                    Timber.tag(TAG).i("Repaired hashed queue uri for %s -> %s", item.mediaId, videoId)
                    item.copy(uri = "youtube://$videoId")
                } else {
                    item
                }
            }
        }
    }

    // Real video ids may start with '-' too ("-KwYW3nnrTw"); hashed song ids are '-' + digits only.
    private fun isHashedYoutubeUri(uri: String): Boolean =
        HASHED_YOUTUBE_URI_REGEX.matches(uri)

    private fun buildMediaItemFromSnapshot(snapshotItem: PlaybackQueueItemSnapshot): MediaItem? {
        if (snapshotItem.mediaId.isBlank()) {
            return null
        }
        val uriStr = when {
            snapshotItem.mediaId.startsWith("youtube_") -> "youtube://${snapshotItem.mediaId.removePrefix("youtube_")}"
            snapshotItem.mediaId.length == 11 && !snapshotItem.mediaId.startsWith("external:") -> "youtube://${snapshotItem.mediaId}"
            // "-15â€¦" media ids are a one-way hash of the video id (YOUTUBE_SONG_ID_OFFSET), never a
            // video id themselves. Turning them into youtube://-15â€¦ (as this used to) discarded the
            // real youtube:// uri saved right next to them and left the track unplayable forever.
            snapshotItem.uri.startsWith("youtube://") -> snapshotItem.uri
            snapshotItem.uri.isNotBlank() && !snapshotItem.uri.startsWith("http") -> snapshotItem.uri
            snapshotItem.mediaId.isNotBlank() && (
                snapshotItem.uri.contains("googlevideo.com") ||
                snapshotItem.uri.contains("youtube.com") ||
                snapshotItem.uri.contains("saavncdn.com") ||
                snapshotItem.uri.contains("jiosaavn.com")
            ) -> {
                val cleanId = snapshotItem.mediaId.removePrefix("youtube_")
                "youtube://$cleanId"
            }
            snapshotItem.uri.isNotBlank() -> snapshotItem.uri
            else -> snapshotItem.mediaId
        }

        val cleanArt = MediaItemBuilder.resolveArtworkUri(snapshotItem.artworkUri, snapshotItem.mediaId, uriStr.removePrefix("youtube://"))

        val metadataBuilder = MediaMetadata.Builder()
            .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
        snapshotItem.title?.takeIf { it.isNotBlank() }?.let { metadataBuilder.setTitle(it) }
        snapshotItem.artist?.takeIf { it.isNotBlank() }?.let { metadataBuilder.setArtist(it) }
        snapshotItem.albumTitle?.takeIf { it.isNotBlank() }?.let { metadataBuilder.setAlbumTitle(it) }
        MediaItemBuilder.artworkUri(cleanArt)
            ?.let { metadataBuilder.setArtworkUri(it) }

        val extras = Bundle().apply {
            putBoolean(
                MediaItemBuilder.EXTERNAL_EXTRA_FLAG,
                snapshotItem.mediaId.startsWith("external:")
            )
            putString(MediaItemBuilder.EXTERNAL_EXTRA_CONTENT_URI, uriStr)
            snapshotItem.albumTitle?.takeIf { it.isNotBlank() }?.let {
                putString(MediaItemBuilder.EXTERNAL_EXTRA_ALBUM, it)
            }
            cleanArt?.takeIf { it.isNotBlank() }?.let {
                putString(MediaItemBuilder.EXTERNAL_EXTRA_ALBUM_ART, it)
            }
            snapshotItem.durationMs?.takeIf { it > 0L }?.let {
                putLong(MediaItemBuilder.EXTERNAL_EXTRA_DURATION, it)
            }
        }
        metadataBuilder.setExtras(extras)

        var item = MediaItem.Builder()
            .setMediaId(snapshotItem.mediaId)
            .setUri(MediaItemBuilder.playbackUri(uriStr))
            .setMediaMetadata(metadataBuilder.build())
            .build()
        snapshotItem.unshuffledIndex?.let { item = MediaItemBuilder.withUnshuffledIndex(item, it) }
        if (snapshotItem.manuallyQueued) item = MediaItemBuilder.asManuallyQueued(item)
        return item
    }

    private fun getOpenAppPendingIntent(): PendingIntent {
        val activeIcon = AppIconManager.getActiveLauncherIcon(this)
        val intent = Intent().apply {
            component = ComponentName(packageName, activeIcon.aliasClassName)
            action = Intent.ACTION_MAIN
            addCategory(Intent.CATEGORY_DEFAULT)
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("ACTION_SHOW_PLAYER", true) // Signal to MainActivity to show the player
        }
        return PendingIntent.getActivity(
            this,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    // Widget and media session updates
    private var debouncedWidgetUpdateJob: Job? = null
    private var deckProgressJob: Job? = null
    private var followUpWidgetUpdateJob: Job? = null
    @Volatile
    private var widgetRefreshDirty: Boolean = false
    @Volatile
    private var widgetRefreshImmediate: Boolean = false
    private var followUpMediaSessionUiRefreshJob: Job? = null
    private var mediaSessionButtonRefreshJob: Job? = null
    private var lastAppliedMediaButtonSignature: String? = null
    private val widgetDelivery = WidgetDelivery()

    private fun syncWidgetsNow() {
        widgetDelivery.invalidate()
        requestWidgetFullUpdate(immediate = true)
    }

    private fun requestWidgetFullUpdate(immediate: Boolean = false) {
        widgetRefreshDirty = true
        if (immediate) widgetRefreshImmediate = true
        if (debouncedWidgetUpdateJob?.isActive == true) return
        debouncedWidgetUpdateJob = serviceScope.launch {
            while (widgetRefreshDirty && !isServiceDestroyed) {
                val skipDelay = widgetRefreshImmediate
                widgetRefreshDirty = false
                widgetRefreshImmediate = false
                if (!skipDelay) delay(WIDGET_STATE_DEBOUNCE_MS)
                try {
                    refreshWidgets()
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (e: Exception) {
                    widgetDelivery.invalidate()
                    Timber.w(e, "Widget delivery failed")
                }
            }
        }
    }

    private fun requestWidgetRefreshWithFollowUp() {
        requestWidgetFullUpdate()
        followUpWidgetUpdateJob?.cancel()
        followUpWidgetUpdateJob = serviceScope.launch {
            delay(250L)
            requestWidgetFullUpdate()
        }
    }

    // Called on the service's main scope. Snapshot the session before any I/O.
    private suspend fun buildPlayerInfo(includeArtworkBytes: Boolean, includeArtworkPalette: Boolean): PlayerInfo {
        val player = mediaSession?.player ?: engine.masterPlayer
        val currentItem = player.currentMediaItem
        val isPlaying = player.isPlaying
        val repeatMode = player.repeatMode
        val currentPosition = player.currentPosition
        val totalDuration = player.duration.coerceAtLeast(0)
        val shuffleEnabled = isManualShuffleEnabled
        val metadata = player.mediaMetadata
        val original = currentItem?.mediaMetadata
        val title = (metadata.title ?: original?.title)?.toString().orEmpty()
        val artist = (metadata.artist ?: original?.artist)?.toString().orEmpty()
        val mediaId = currentItem?.mediaId
        val themePrefs = cachedWidgetThemePrefs ?: WidgetThemePrefsSnapshot()
        val isDark = isAppDarkTheme(applicationContext, themePrefs.appThemeMode)
        val appColors = resolveAppThemeWidgetColors(
            context = applicationContext,
            playerTheme = themePrefs.playerTheme,
            colorPalette = themePrefs.colorPalette,
        )
        val artwork = if ((includeArtworkBytes || includeArtworkPalette) && currentItem != null) {
            WidgetCover(
                mediaId = mediaId,
                embedded = metadata.artworkData ?: original?.artworkData,
                uris = (resolveWidgetArtworkUriCandidates(metadata, metadata.artworkUri) +
                    resolveWidgetArtworkUriCandidates(original)).distinct(),
                needBytes = includeArtworkBytes,
                needPalette = includeArtworkPalette,
                paletteStyle = themePrefs.paletteStyle,
                colorAccuracy = themePrefs.colorAccuracy,
            )
        } else null
        if (artwork != requestedCover) {
            invalidateCachedWidgetArtwork()
            requestedCover = artwork
            if (artwork != null) {
                val job = serviceScope.launch {
                    val artUriForPalette = artwork.uris.firstOrNull()?.toString()
                        ?: withContext(Dispatchers.IO) { resolveRepositoryArtworkUri(artwork.mediaId)?.toString() }
                    val paletteDeferred = if (artwork.needPalette && !artUriForPalette.isNullOrBlank()) {
                        async(Dispatchers.IO) {
                            runCatching {
                                colorSchemeProcessor.getOrGenerateColorScheme(
                                    albumArtUri = artUriForPalette,
                                    paletteStyle = artwork.paletteStyle,
                                    colorAccuracyLevel = artwork.colorAccuracy,
                                )
                            }.onFailure { err ->
                                if (err is CancellationException) throw err
                                Timber.w(err, "Widget artwork palette unavailable")
                            }.getOrNull()
                        }
                    } else null
                    val bytesDeferred = if (artwork.needBytes) {
                        async(Dispatchers.IO) {
                            for (wait in listOf(0L, 600L, 2500L)) {
                                if (wait > 0) delay(wait)
                                val result = try {
                                    loadWidgetCover(artwork)
                                } catch (cancel: CancellationException) {
                                    throw cancel
                                } catch (e: Exception) {
                                    Timber.w(e, "Widget cover unavailable")
                                    null
                                }
                                if (result != null) return@async result
                            }
                            null
                        }
                    } else null

                    // Wait for BOTH artwork bytes and its palette so widgets swap atomically in one
                    // single frame (eliminating the old-palette -> new-palette double flash on skip).
                    val pair = paletteDeferred?.await()
                    val artBytes = bytesDeferred?.await()
                    if (requestedCover !== artwork || !isActive) return@launch
                    var changed = false
                    if (pair != null) {
                        cachedWidgetArtworkColors = WidgetThemeColors.fromColorSchemePair(pair)
                        cachedWidgetArtworkThemeKey = "$artUriForPalette|${artwork.paletteStyle}|${artwork.colorAccuracy}"
                        changed = true
                    }
                    if (artBytes != null) {
                        cachedWidgetArtBytes = artBytes
                        changed = true
                    }
                    if (changed && !coverAwaitedByCaller) {
                        requestWidgetFullUpdate(immediate = true)
                    }
                }
                coverJob = job
                // Give cached/local artwork + palette up to 280ms to finish together before publishing
                // the first frame of the new song. On slow networks we fall through and show the new
                // title immediately so the previous track never stays stuck.
                coverAwaitedByCaller = true
                kotlinx.coroutines.withTimeoutOrNull(280L) { job.join() }
                coverAwaitedByCaller = false
                if (requestedCover !== artwork) {
                    // Another skip happened while waiting — let the next loop iteration publish it.
                    return buildPlayerInfo(includeArtworkBytes, includeArtworkPalette)
                }
            }
        }

        val currentThemeColors = if (title.isNotBlank()) cachedWidgetArtworkColors else null
        val (outputName, outputType) = com.unshoo.pixelmusic.ui.glancewidget.resolveActiveOutputDevice(applicationContext)
        val prevIdx = player.previousMediaItemIndex
        val nextIdx = player.nextMediaItemIndex
        val prevArt = if (prevIdx != androidx.media3.common.C.INDEX_UNSET) {
            runCatching {
                resolveWidgetArtworkUriCandidates(player.getMediaItemAt(prevIdx).mediaMetadata).firstOrNull()?.toString()
            }.getOrNull()
        } else null
        val nextArt = if (nextIdx != androidx.media3.common.C.INDEX_UNSET) {
            runCatching {
                resolveWidgetArtworkUriCandidates(player.getMediaItemAt(nextIdx).mediaMetadata).firstOrNull()?.toString()
            }.getOrNull()
        } else null
        return PlayerInfo(
            songTitle = title,
            artistName = artist,
            isPlaying = isPlaying,
            albumArtUri = if (cachedWidgetArtBytes != null) artwork?.uris?.firstOrNull()?.toString() else null,
            albumArtBitmapData = cachedWidgetArtBytes,
            currentPositionMs = currentPosition,
            totalDurationMs = totalDuration,
            isFavorite = isSongFavorite(mediaId),
            themeColors = currentThemeColors,
            appThemeColors = appColors,
            isDarkTheme = isDark,
            outputDeviceName = outputName,
            outputDeviceType = outputType,
            prevArtUri = prevArt,
            nextArtUri = nextArt,
            isShuffleEnabled = shuffleEnabled,
            repeatMode = repeatMode,
        )
    }

    private data class WidgetThemePrefsSnapshot(
        val appThemeMode: String = AppThemeMode.FOLLOW_SYSTEM,
        val playerTheme: String = ThemePreference.ALBUM_ART,
        val colorPalette: String = "SAGE",
        val paletteStyle: AlbumArtPaletteStyle = AlbumArtPaletteStyle.default,
        val colorAccuracy: Int = AlbumArtColorAccuracy.DEFAULT,
    )

    private data class WidgetCover(
        val mediaId: String?,
        val embedded: ByteArray?,
        val uris: List<Uri>,
        val needBytes: Boolean,
        val needPalette: Boolean,
        val paletteStyle: AlbumArtPaletteStyle,
        val colorAccuracy: Int,
    ) {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is WidgetCover) return false
            return mediaId == other.mediaId &&
                embedded.contentEquals(other.embedded) &&
                uris == other.uris &&
                needBytes == other.needBytes &&
                needPalette == other.needPalette &&
                paletteStyle == other.paletteStyle &&
                colorAccuracy == other.colorAccuracy
        }

        override fun hashCode(): Int {
            var result = mediaId?.hashCode() ?: 0
            result = 31 * result + (embedded?.contentHashCode() ?: 0)
            result = 31 * result + uris.hashCode()
            result = 31 * result + needBytes.hashCode()
            result = 31 * result + needPalette.hashCode()
            result = 31 * result + paletteStyle.hashCode()
            result = 31 * result + colorAccuracy
            return result
        }
    }
    @Volatile
    private var cachedWidgetThemePrefs: WidgetThemePrefsSnapshot? = null
    private var cachedWidgetArtworkColors: WidgetThemeColors? = null
    private var cachedWidgetArtworkThemeKey: String? = null
    private var requestedCover: WidgetCover? = null
    private var coverJob: Job? = null
    private var coverAwaitedByCaller: Boolean = false
    private var cachedWidgetArtBytes: ByteArray? = null
    private val queueArtworkUriCache = androidx.collection.LruCache<String, Uri>(16)

    private fun invalidateCachedWidgetArtwork() {
        coverJob?.cancel()
        requestedCover = null
        cachedWidgetArtBytes = null
        cachedWidgetArtworkColors = null
        cachedWidgetArtworkThemeKey = null
    }

    private fun isCurrentWidgetArtworkBackedByTelegram(): Boolean {
        val currentItem = engine.masterPlayer.currentMediaItem ?: return false
        val metadata = currentItem.mediaMetadata
        val contentUriString = currentItem.localConfiguration?.uri?.toString()
            ?: metadata.extras?.getString(MediaItemBuilder.EXTERNAL_EXTRA_CONTENT_URI)
        val artworkUriString = resolveStoredArtworkUriString(metadata)
        return contentUriString?.startsWith("telegram://") == true ||
            artworkUriString?.startsWith("telegram_art://") == true
    }

    private suspend fun loadWidgetCover(cover: WidgetCover): ByteArray? {
        cover.embedded?.takeIf { it.isNotEmpty() }?.let { bytes ->
            runCatching {
                ArtworkTransportSanitizer.sanitizeEncodedBytes(bytes, ArtworkTransportSanitizer.WIDGET_CONFIG)
            }.getOrNull()?.let { return it }
        }
        for (uri in cover.uris) {
            loadArtworkBytesForWidget(uri)?.let { return it }
        }
        return resolveRepositoryArtworkUri(cover.mediaId)?.takeUnless { it in cover.uris }
            ?.let { loadArtworkBytesForWidget(it) }
    }

    private fun resolveStoredArtworkUriString(metadata: MediaMetadata?): String? {
        metadata ?: return null
        return metadata.extras
            ?.getString(MediaItemBuilder.EXTERNAL_EXTRA_ALBUM_ART)
            ?.takeIf { it.isNotBlank() }
            ?: metadata.artworkUri
                ?.toString()
                ?.takeIf { it.isNotBlank() }
    }

    private fun resolveWidgetArtworkUriCandidates(
        metadata: MediaMetadata?,
        preferredArtworkUri: Uri? = null,
    ): List<Uri> {
        val candidates = LinkedHashSet<String>()
        preferredArtworkUri
            ?.toString()
            ?.takeIf { it.isNotBlank() }
            ?.let(candidates::add)
        resolveStoredArtworkUriString(metadata)?.let(candidates::add)
        metadata?.artworkUri
            ?.toString()
            ?.takeIf { it.isNotBlank() }
            ?.let(candidates::add)
        return candidates.mapNotNull(::parseArtworkUriString)
    }

    private fun parseArtworkUriString(rawArtworkUri: String?): Uri? {
        if (rawArtworkUri.isNullOrBlank()) {
            return null
        }

        return MediaItemBuilder.artworkUri(rawArtworkUri)
            ?: if (rawArtworkUri.startsWith("/")) {
                Uri.fromFile(java.io.File(rawArtworkUri))
            } else {
                runCatching { rawArtworkUri.toUri() }.getOrNull()
            }
    }

    private fun resolveArtworkUri(metadata: MediaMetadata?): Uri? {
        metadata ?: return null
        metadata.artworkUri?.let { return it }
        val extrasUri = metadata.extras
            ?.getString(MediaItemBuilder.EXTERNAL_EXTRA_ALBUM_ART)
            ?.takeIf { it.isNotBlank() }
            ?: return null
        return parseArtworkUriString(extrasUri)
    }

    private suspend fun resolveRepositoryArtworkUri(mediaId: String?): Uri? {
        val songId = mediaId?.takeIf { it.isNotBlank() } ?: return null
        queueArtworkUriCache[songId]?.let { return it }
        val song = withContext(Dispatchers.IO) {
            musicRepository.getSong(songId).first()
        } ?: return null

        val uri = MediaItemBuilder.artworkUri(song.albumArtUriString)
            ?: song.albumArtUriString
                ?.takeIf { it.isNotBlank() }
                ?.let { raw ->
                    if (raw.startsWith("/")) Uri.fromFile(java.io.File(raw))
                    else runCatching { Uri.parse(raw) }.getOrNull()
                }
        if (uri != null) {
            queueArtworkUriCache.put(songId, uri)
        }
        return uri
    }

    private suspend fun loadArtworkBytesForWidget(uri: Uri): ByteArray? {
        val uriString = uri.toString()
        val remote = com.unshoo.pixelmusic.data.provider.SharedArtworkContentProvider.unwrapRemoteUrl(uriString)
        if (remote != null && (remote.startsWith("https://") || remote.startsWith("http://"))) {
            val playerSize = com.unshoo.pixelmusic.presentation.components.smartImageRequestSize(
                com.unshoo.pixelmusic.presentation.components.PlayerCoverTargetSize
            )
            val optimized = com.unshoo.pixelmusic.presentation.components.smartImageOptimizedModel(
                remote, playerSize, isThumbnail = false
            ) as? String
            val candidates = buildList {
                if (!optimized.isNullOrBlank()) {
                    addAll(com.unshoo.pixelmusic.data.image.YouTubeThumbnailCache.fallbackCandidates(optimized))
                }
                addAll(com.unshoo.pixelmusic.data.image.YouTubeThumbnailCache.fallbackCandidates(remote))
            }.distinct()
            for (candidate in candidates) {
                loadArtworkBytesViaCoil(Uri.parse(candidate))?.let { return it }
            }
            return null
        }
        val scheme = uri.scheme?.lowercase()
        val isLocalArtworkUri = com.unshoo.pixelmusic.utils.LocalArtworkUri.isLocalArtworkUri(uriString)
        return when {
            isLocalArtworkUri || scheme == "content" || scheme == "file" || scheme == "android.resource" -> {
                runCatching {
                    AlbumArtUtils.openArtworkInputStream(applicationContext, uri)?.use { input ->
                        readBytesCapped(input, ArtworkTransportSanitizer.WIDGET_CONFIG.sourceBytesLimit)
                            ?.let { bytes ->
                                ArtworkTransportSanitizer.sanitizeEncodedBytes(
                                    data = bytes,
                                    config = ArtworkTransportSanitizer.WIDGET_CONFIG,
                                )
                            }
                    }
                }.getOrElse { error ->
                    if (error is CancellationException) throw error
                    Timber.tag(TAG).w(error, "Widget artwork read failed for local uri=%s", uri)
                    null
                }
            }
            else -> loadArtworkBytesViaCoil(uri)
        }
    }

    private suspend fun loadArtworkBytesViaCoil(uri: Uri): ByteArray? {
        val request = ImageRequest.Builder(applicationContext)
            .data(uri)
            .size(
                ArtworkTransportSanitizer.WIDGET_CONFIG.maxDimensionPx,
                ArtworkTransportSanitizer.WIDGET_CONFIG.maxDimensionPx,
            )
            .precision(Precision.INEXACT)
            .allowHardware(false)
            .memoryCachePolicy(CachePolicy.ENABLED)
            .networkCachePolicy(CachePolicy.ENABLED)
            .build()

        return runCatching {
            val drawable = (applicationContext.imageLoader.execute(request) as? coil.request.SuccessResult)?.drawable ?: return@runCatching null
            val fallbackSizePx = ArtworkTransportSanitizer.WIDGET_CONFIG.maxDimensionPx
            val bitmap = drawable.toBitmap(
                width = drawable.intrinsicWidth.takeIf { it > 0 } ?: fallbackSizePx,
                height = drawable.intrinsicHeight.takeIf { it > 0 } ?: fallbackSizePx,
                config = Bitmap.Config.ARGB_8888,
            )
            val encodedBytes = ByteArrayOutputStream().use { output ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 92, output)
                output.toByteArray()
            }
            ArtworkTransportSanitizer.sanitizeEncodedBytes(
                data = encodedBytes,
                config = ArtworkTransportSanitizer.WIDGET_CONFIG,
            )
        }.getOrElse { error ->
            if (error is CancellationException) throw error
            Timber.tag(TAG).w(error, "Widget artwork read failed via Coil for uri=%s", uri)
            null
        }
    }

    private fun readBytesCapped(input: java.io.InputStream, maxBytes: Int): ByteArray? {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(DEFAULT_STREAM_BUFFER_SIZE)
        var totalRead = 0
        while (true) {
            val read = input.read(buffer)
            if (read <= 0) break
            totalRead += read
            if (totalRead > maxBytes) return null
            output.write(buffer, 0, read)
        }
        return output.toByteArray().takeIf { it.isNotEmpty() }
    }

    private suspend fun refreshWidgets() {
        val targets = withContext(Dispatchers.IO) { MusicWidgets.targets(applicationContext) }
        val deck = targets[com.unshoo.pixelmusic.ui.glancewidget.MusicWidget.Deck]
        val vinyl = targets[com.unshoo.pixelmusic.ui.glancewidget.MusicWidget.Vinyl]
        deckProgressJob?.cancel()
        if ((deck != null || vinyl != null) && mediaSession?.player?.isPlaying == true) {
            deckProgressJob = serviceScope.launch {
                while (isActive) {
                    delay(5_000)
                    val player = mediaSession?.player ?: break
                    if (!player.isPlaying) break
                    val position = player.currentPosition
                    val duration = player.duration
                    val activeDeck = if (deck != null) {
                        withContext(Dispatchers.IO) {
                            MusicWidgets.updateProgress(applicationContext, deck, position, duration)
                        }
                    } else false
                    val activeVinyl = if (vinyl != null) {
                        withContext(Dispatchers.IO) {
                            MusicWidgets.updateVinylTime(applicationContext, vinyl, position, duration)
                        }
                    } else false
                    if (!activeDeck && !activeVinyl) break
                }
            }
        }
        if (targets.isEmpty()) {
            invalidateCachedWidgetArtwork()
            widgetDelivery.invalidate()
            return
        }
        val needBytes = targets.keys.any { it.hasArt }
        val needPalette = WidgetDesignStore.anyUsesArtwork(applicationContext, targets.keys.map { it.name })
        widgetDelivery.publish(buildPlayerInfo(includeArtworkBytes = needBytes, includeArtworkPalette = needPalette)) { info ->
            withContext(Dispatchers.IO) { MusicWidgets.update(applicationContext, targets, info) }
        }
    }

    private fun getEquivalentSongIds(songId: String?): Set<String> {
        val bare = songId?.removePrefix("youtube_")?.takeIf { it.isNotBlank() } ?: return emptySet()
        val unifiedId = runCatching { YouTubeIdUtils.toUnifiedYoutubeSongId(bare).toString() }.getOrNull()
        return setOfNotNull(songId, bare, "youtube_$bare", unifiedId)
    }

    private fun isSongFavoriteWithSet(songId: String?, idsSet: Set<String>): Boolean =
        getEquivalentSongIds(songId).any { it in idsSet }

    fun isSongFavorite(songId: String?): Boolean {
        return isSongFavoriteWithSet(songId, favoriteSongIds)
    }

    private val recoveryWindow = PlaybackRecoveryWindow()
    private var errorNotificationJob: Job? = null
    @Volatile private var needsForegroundRepromotion = false

    private fun isAppProcessForeground(): Boolean = runCatching {
        val info = android.app.ActivityManager.RunningAppProcessInfo()
        android.app.ActivityManager.getMyMemoryState(info)
        info.importance == android.app.ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND
    }.getOrDefault(false)

    override fun onUpdateNotification(session: MediaSession, startInForegroundRequired: Boolean) {
        errorNotificationJob?.cancel()
        errorNotificationJob = null
        // ExoPlayer briefly enters IDLE between a source error and an automatic skip.
        // Dropping an existing foreground service here can prevent background re-entry.
        val player = session.player
        val waitMs = recoveryWindow.remainingMs(
            now = SystemClock.elapsedRealtime(),
            idle = player.playbackState == Player.STATE_IDLE,
            wantsPlayback = player.playWhenReady && !isPlaybackUnloadInProgress && !isServiceDestroyed,
            foreground = isPlaybackOngoing(),
            failed = player.playerError != null,
            hasNext = player.hasNextMediaItem(),
        )
        if (waitMs > 0L) {
            errorNotificationJob = serviceScope.launch {
                delay(waitMs)
                if (mediaSession === session && !isServiceDestroyed && !isPlaybackUnloadInProgress &&
                    session.player.playbackState == Player.STATE_IDLE
                ) {
                    val keepForeground = session.player.playWhenReady && session.player.hasNextMediaItem()
                    publishPlaybackNotification(session, keepForeground)
                }
            }
            return
        }
        val effectiveStartForeground = startInForegroundRequired || (needsForegroundRepromotion && isAppProcessForeground())
        publishPlaybackNotification(session, effectiveStartForeground)
    }

    private fun publishPlaybackNotification(session: MediaSession, startInForegroundRequired: Boolean) {
        val playWhenReady = session.player.playWhenReady
        val playbackState = session.player.playbackState
        val isFocusPaused = engine.isFocusLossPaused

        // Android 12+ (API 31+): Keep foreground when actively playing, transiently paused
        // by audio focus (e.g. phone call), recovering into the next track, or when
        // keepPlayingInBackground is active with a queue.
        val isRecoveringToNext = playbackState == Player.STATE_IDLE &&
            playWhenReady && session.player.hasNextMediaItem() &&
            !isPlaybackUnloadInProgress && !isServiceDestroyed
        val isTransitionActive = (engine.isTransitionRunning() || engine.isSourceSwapInProgress()) &&
            !isPlaybackUnloadInProgress && !isServiceDestroyed
        val shouldStartInForeground = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (startInForegroundRequired || (isTransitionActive && keepPlayingInBackground && (!needsForegroundRepromotion || isAppProcessForeground()))) && (
                playWhenReady || isFocusPaused || isRecoveringToNext || isTransitionActive ||
                    (keepPlayingInBackground && session.player.mediaItemCount > 0)
                ) &&
                (playbackState != Player.STATE_IDLE || isRecoveringToNext || isTransitionActive) &&
                playbackState != Player.STATE_ENDED
        } else {
            startInForegroundRequired
        }

        try {
            super.onUpdateNotification(session, shouldStartInForeground)
            if (shouldStartInForeground) {
                needsForegroundRepromotion = false
            }
        } catch (e: Exception) {
            if (shouldStartInForeground && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                e is ForegroundServiceStartNotAllowedException
            ) {
                needsForegroundRepromotion = true
            }
            Timber.tag(TAG).w(e, "onUpdateNotification suppressed: ${e.message}")
        }
    }

    override fun startForegroundService(serviceIntent: Intent?): ComponentName? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            return try {
                super.startForegroundService(serviceIntent)
            } catch (e: ForegroundServiceStartNotAllowedException) {
                Timber.tag(TAG).w(
                    e,
                    "startForegroundService not allowed; ignoring redundant self-start request"
                )
                serviceIntent?.component ?: ComponentName(this, javaClass)
            } catch (e: BackgroundServiceStartNotAllowedException) {
                Timber.tag(TAG).w(
                    e,
                    "startForegroundService blocked (app in background); ignoring self-start request"
                )
                serviceIntent?.component ?: ComponentName(this, javaClass)
            }
        }
        return super.startForegroundService(serviceIntent)
    }

    private fun applyMediaSessionUiButtons(session: MediaSession, signature: String) {
        if (mediaSession !== session) return
        val buttons = buildMediaButtonPreferences(session)
        session.setMediaButtonPreferences(buttons)
        session.setCustomLayout(buttons)
        lastAppliedMediaButtonSignature = signature
    }

    private fun refreshMediaSessionUi(session: MediaSession, force: Boolean = false) {
        val pendingSignature = buildMediaButtonPreferencesSignature(session)
        if (!force && pendingSignature == lastAppliedMediaButtonSignature) {
            return
        }

        mediaSessionButtonRefreshJob?.cancel()

        // When forced or running directly on the Main thread where the signature has changed,
        // apply immediately and synchronously so track transitions and user action toggles
        // update the media notification / PlaybackStateCompat before the next frame is rendered.
        if (force || (Looper.myLooper() == Looper.getMainLooper() && pendingSignature != lastAppliedMediaButtonSignature)) {
            applyMediaSessionUiButtons(session, pendingSignature)
            return
        }

        mediaSessionButtonRefreshJob = serviceScope.launch {
            if (!force) {
                delay(MEDIA_SESSION_BUTTON_DEBOUNCE_MS)
            }
            if (mediaSession !== session) {
                return@launch
            }

            val latestSignature = buildMediaButtonPreferencesSignature(session)
            if (latestSignature == lastAppliedMediaButtonSignature) {
                return@launch
            }

            applyMediaSessionUiButtons(session, latestSignature)
        }
    }

    private fun closeNotificationPlayer() {
        engine.archiveQueueBeforeDiscard()
        stopPlaybackAndUnload(
            reason = "notification_close_button",
            preservePlaybackSnapshot = false
        )
    }

    private fun stopPlaybackAndUnload(
        reason: String,
        preservePlaybackSnapshot: Boolean = true,
    ) {
        Timber.tag(TAG).d(
            "Stopping playback and unloading service. reason=%s",
            reason
        )
        isPlaybackUnloadInProgress = true
        followUpMediaSessionUiRefreshJob?.cancel()
        mediaSessionButtonRefreshJob?.cancel()
        followUpWidgetUpdateJob?.cancel()
        debouncedWidgetUpdateJob?.cancel()
        deckProgressJob?.cancel()
        invalidateCachedWidgetArtwork()
        playbackSnapshotPersistJob?.cancel()

        val sessionToRelease = mediaSession
        val player = sessionToRelease?.player ?: engine.masterPlayer

        briefBluetooth = null
        clearHeadsetReconnectResume()
        cancelDurationSleepTimerInternal()
        endOfTrackTimerSongId = null

        if (preservePlaybackSnapshot) {
            persistPlaybackSnapshotBlocking()
        } else {
            clearPlaybackSnapshotBlocking()
        }

        listeningStatsTracker.finalizeCurrentSession(forceSynchronousPersistence = true)

        player.playWhenReady = false
        player.stop()
        player.clearMediaItems()

        requestWidgetFullUpdate()
        stopForeground(STOP_FOREGROUND_REMOVE)

        stopSelf()
    }

    private fun persistPlaybackSnapshotBlocking() {
        val snapshot = capturePlaybackSnapshotFromPlayer(playWhenReadyOverride = false)
        writePlaybackSnapshotBlocking(snapshot)
    }

    private fun clearPlaybackSnapshotBlocking() {
        writePlaybackSnapshotBlocking(null)
    }

    private fun writePlaybackSnapshotBlocking(snapshot: PlaybackQueueSnapshot?) {
        // BUGFIX (freeze after long idle): this used to be an unbounded runBlocking, called from
        // the main thread during service teardown (onTaskRemoved/onDestroy). If the DataStore
        // write ever stalled - e.g. right after the process/disk resumes from a long idle period
        // - the main thread would hang forever with no way to recover short of a force-stop.
        // withTimeoutOrNull() bounds the worst case instead of leaving it open-ended.
        // BUGFIX (task-specific timeouts): 2s, matching ListeningStatsTracker's DB timeout - a
        // healthy local write is fast; DB timeouts should be the shortest tier in this app.
        runCatching {
            runBlocking(Dispatchers.IO) {
                kotlinx.coroutines.withTimeoutOrNull(2_000L) {
                    userPreferencesRepository.setPlaybackQueueSnapshot(snapshot)
                } ?: Timber.tag(TAG).w("Playback snapshot write timed out during unload")
            }
        }.onFailure { e ->
            if (e is kotlinx.coroutines.CancellationException) throw e
            Timber.tag(TAG).w(e, "Failed to persist playback snapshot during unload")
        }
    }

    private fun refreshMediaSessionUiWithFollowUp(
        session: MediaSession,
        delayMs: Long = 250L
    ) {
        refreshMediaSessionUi(session, force = true)
        followUpMediaSessionUiRefreshJob?.cancel()
        followUpMediaSessionUiRefreshJob = serviceScope.launch {
            delay(delayMs)
            if (mediaSession === session) {
                refreshMediaSessionUi(session)
            }
        }
    }

    private var shuffleCommandJob: kotlinx.coroutines.Job? = null

    private fun updateManualShuffleState(
        session: MediaSession,
        enabled: Boolean,
        broadcast: Boolean
    ) {
        shuffleCommandJob?.cancel()
        if (broadcast && castPlayback?.active != true && enabled != engine.masterPlayer.shuffleModeEnabled) {
            shuffleCommandJob = serviceScope.launch {
                engine.reorderUpcomingForShuffle(enabled)
                publishManualShuffleState(session, enabled, broadcast = true)
            }
        } else {
            publishManualShuffleState(session, enabled, broadcast)
        }
    }

    private fun publishManualShuffleState(session: MediaSession, enabled: Boolean, broadcast: Boolean) {
        val changed = isManualShuffleEnabled != enabled
        isManualShuffleEnabled = enabled
        session.player.shuffleModeEnabled = enabled
        
        if (persistentShuffleEnabled) {
            serviceScope.launch {
                userPreferencesRepository.setShuffleOn(enabled)
            }
        }

        if (broadcast && changed) {
            val args = Bundle().apply {
                putBoolean(MusicNotificationProvider.EXTRA_SHUFFLE_ENABLED, enabled)
            }
            session.broadcastCustomCommand(
                SessionCommand(MusicNotificationProvider.CUSTOM_COMMAND_SET_SHUFFLE_STATE, Bundle.EMPTY),
                args
            )
        }
        refreshMediaSessionUi(session)
        requestWidgetFullUpdate()
        schedulePlaybackSnapshotPersist()
    }

    private fun setCurrentSongFavoriteState(
        session: MediaSession,
        targetFavoriteState: Boolean
    ): ListenableFuture<SessionResult> {
        val songId = session.player.currentMediaItem?.mediaId
            ?: return Futures.immediateFuture(SessionResult(SessionError.ERROR_UNKNOWN))

        val isCurrentlyFavorite = isSongFavorite(songId)
        if (isCurrentlyFavorite == targetFavoriteState) {
            refreshMediaSessionUi(session, force = true)
            requestWidgetFullUpdate()
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }

        val allIds = getEquivalentSongIds(songId)
        favoriteSongIds = if (targetFavoriteState) {
            favoriteSongIds + allIds
        } else {
            favoriteSongIds - allIds
        }

        refreshMediaSessionUi(session, force = true)
        requestWidgetFullUpdate()

        serviceScope.launch {
            Timber.tag("MusicService")
                .d("Applying favorite=$targetFavoriteState for songId: $songId")
            musicRepository.setFavoriteStatus(songId, targetFavoriteState)
            refreshMediaSessionUi(session, force = true)
            requestWidgetFullUpdate()
        }

        return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
    }

    private data class ContextQueueResolution(
        val mediaItems: MutableList<MediaItem>,
        val startIndex: Int
    )

    private fun controllerKey(controller: MediaSession.ControllerInfo): String {
        return "${controller.packageName}:${controller.uid}"
    }

    private fun rememberLastBrowsedParent(controller: MediaSession.ControllerInfo, parentId: String) {
        synchronized(controllerLastBrowsedParent) {
            controllerLastBrowsedParent[controllerKey(controller)] = parentId
        }
    }

    private fun getLastBrowsedParent(controller: MediaSession.ControllerInfo): String? {
        return synchronized(controllerLastBrowsedParent) {
            controllerLastBrowsedParent[controllerKey(controller)]
        }
    }

    private fun clearLastBrowsedParent(controller: MediaSession.ControllerInfo) {
        synchronized(controllerLastBrowsedParent) {
            controllerLastBrowsedParent.remove(controllerKey(controller))
        }
    }

    /**
     * The queue a tapped row stands for.
     *
     * A car hands back one media item and expects the app to decide what "play"
     * means; here it means the whole folder the row was browsed in. The folder is
     * named on the item itself (see CarLibraryTree), with the last browsed parent
     * as the fallback for hosts that rebuild items from ids.
     */
    /**
     * Voice assistants (Gemini, Google Assistant, Bixby, Android Auto) send "play X" as a single
     * [MediaItem] with no media id and only [MediaItem.RequestMetadata.searchQuery] set.
     * Returns the queue to play for it, or null when [items] is not a voice search request.
     * An empty query ("play music on PixelMusic") plays the user's recent / for-you mix.
     */
    private suspend fun resolveVoiceSearchQueue(items: List<MediaItem>): MutableList<MediaItem>? {
        val item = items.singleOrNull() ?: return null
        if (item.mediaId.isNotBlank()) return null
        val query = item.requestMetadata.searchQuery ?: return null
        val trimmed = query.trim()
        Timber.tag(TAG).i("Voice search request: \"%s\"", trimmed)
        val songs = runCatching {
            if (trimmed.isEmpty()) {
                carLibraryTree.songsOf(CarLibraryTree.CONTEXT_RECENTS, null).shuffled()
            } else {
                carLibraryTree.songsOf(CarLibraryTree.CONTEXT_SEARCH, trimmed)
            }
        }.onFailure { Timber.tag(TAG).e(it, "Voice search failed for \"%s\"", trimmed) }
            .getOrDefault(emptyList())
            .take(VOICE_SEARCH_QUEUE_LIMIT)
        if (songs.isEmpty()) return mutableListOf()
        serviceScope.launch(Dispatchers.Main) { AutoQueueManager.resetAndReseedFromCurrentSong() }
        return songs.map { MediaItemBuilder.buildForExternalController(this, it) }.toMutableList()
    }

    private suspend fun resolveContextQueueForRequestedItem(
        requestedItem: MediaItem,
        controller: MediaSession.ControllerInfo
    ): ContextQueueResolution? {
        val requestedSongId = CarLibraryTree.songIdOf(requestedItem.mediaId)
        val cleanSongId = if (requestedSongId.startsWith("youtube_")) requestedSongId.removePrefix("youtube_") else requestedSongId

        val fromItem = carLibraryTree.contextOfItem(requestedItem)
        val parentId = requestedItem.mediaMetadata.extras
            ?.getString(CarLibraryTree.KEY_CONTEXT_PARENT)
            ?: getLastBrowsedParent(controller)

        val isSearchParent = parentId?.startsWith(CarLibraryTree.SEARCH_ID) == true || fromItem?.first == CarLibraryTree.CONTEXT_SEARCH
        val inSearchSongs = carLibraryTree.lastSearchSongs.any {
            val bare = CarLibraryTree.songIdOf(it.id)
            it.id == requestedSongId || it.id == cleanSongId || bare == requestedSongId || bare == cleanSongId
        }

        // When playing from Android Auto search, set ONLY the tapped song into the playback queue
        // and trigger the auto radio mix / related songs queue, exactly matching the in-app search behavior.
        if (isSearchParent || inSearchSongs) {
            val targetSong = carLibraryTree.lastSearchSongs.firstOrNull {
                val bare = CarLibraryTree.songIdOf(it.id)
                it.id == requestedSongId || it.id == cleanSongId || bare == requestedSongId || bare == cleanSongId
            } ?: carLibraryTree.findSong(requestedSongId)

            if (targetSong != null) {
                val singleItem = MediaItemBuilder.buildForExternalController(this, targetSong)
                grantArtworkUriPermissions(controller.packageName, listOf(singleItem))
                serviceScope.launch(Dispatchers.Main) {
                    kotlinx.coroutines.delay(150)
                    AutoQueueManager.resetAndReseedFromCurrentSong()
                }
                return ContextQueueResolution(
                    mediaItems = mutableListOf(singleItem),
                    startIndex = 0
                )
            }
        }

        val songs = when {
            fromItem != null -> carLibraryTree.songsOf(fromItem.first, fromItem.second)
            parentId != null -> carLibraryTree.contextOf(parentId)?.let { carLibraryTree.songsOf(it.first, it.second) } ?: emptyList()
            else -> emptyList()
        }

        val foundIndex = songs.indexOfFirst {
            val bare = CarLibraryTree.songIdOf(it.id)
            it.id == requestedSongId || it.id == cleanSongId || bare == requestedSongId || bare == cleanSongId
        }

        if (foundIndex < 0) {
            return null
        }

        return ContextQueueResolution(
            mediaItems = songs
                .map { MediaItemBuilder.buildForExternalController(this, it) }
                .toMutableList(),
            startIndex = foundIndex
        )
    }

    /** Pages a list the way a car asked for it. */
    private fun paginate(items: List<MediaItem>, page: Int, pageSize: Int): MutableList<MediaItem> {
        if (pageSize <= 0) return items.toMutableList()
        val offset = (page.coerceAtLeast(0).toLong() * pageSize.toLong())
            .coerceAtMost(Int.MAX_VALUE.toLong())
            .toInt()
        return items.drop(offset).take(pageSize).toMutableList()
    }

    private suspend fun resolveMediaItemsByIds(
        requestedItems: List<MediaItem>
    ): TrustedMediaItemsResolution {
        // Rows browsed in the car carry a `song:` prefix so their ids parse back
        // unambiguously; the database wants the bare id.
        val songIds = requestedItems.map { CarLibraryTree.songIdOf(it.mediaId) }
        val songMap = songIds.distinct().mapNotNull { id ->
            carLibraryTree.findSong(id)?.let { id to it }
        }.toMap()

        return resolveMediaItemsWithTrustedArtworkGrants(requestedItems) { mediaId ->
            val bareId = CarLibraryTree.songIdOf(mediaId)
            songMap[bareId]?.let { song ->
                MediaItemBuilder.buildForExternalController(this, song)
            }
        }
    }

    private fun grantArtworkUriPermissions(
        targetPackage: String,
        mediaItems: List<MediaItem>
    ) {
        if (targetPackage.isBlank()) return

        val providerAuthority = "$packageName.provider"
        val artworkAuthority = "$packageName.artwork"
        mediaItems.forEach { mediaItem ->
            val artworkUri = resolveArtworkUri(mediaItem.mediaMetadata) ?: return@forEach
            val authority = artworkUri.authority
            if (artworkUri.scheme?.lowercase() != "content" || 
                (authority != providerAuthority && authority != artworkAuthority)
            ) {
                return@forEach
            }

            runCatching {
                grantUriPermission(targetPackage, artworkUri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }.onFailure { error ->
                Timber.tag(TAG).w(
                    error,
                    "Failed to grant artwork URI permission to package=%s uri=%s",
                    targetPackage,
                    artworkUri
                )
            }
        }
    }

    private fun grantArtworkPermissionsForCurrentSong(mediaItem: MediaItem? = null) {
        val currentItem = mediaItem ?: mediaSession?.player?.currentMediaItem ?: return
        val targetPackages = LinkedHashSet<String>().apply {
            add("com.android.systemui")
            add("com.miui.systemui")
            add("com.miui.miwallpaper")
            add("com.miui.aod")
            add("com.miui.player")
            add("com.xiaomi.xmsf")
            add("com.miui.notification")
            add("com.miui.home")
            add("com.miui.personalassistant")
            add("com.android.settings")
            // Other vendor system UIs for general robustness:
            add("com.huawei.systemui")
            add("com.huawei.aod")
            add("com.huawei.android.totemweather")
            add("com.samsung.android.app.aodservice")
            add("com.sec.android.systemui")
            add("com.oneplus.aod")
            add("com.oppo.aod")
            mediaSession?.connectedControllers?.forEach { controller ->
                if (controller.packageName.isNotBlank()) {
                    add(controller.packageName)
                }
            }
        }
        // Package manager IPC can stall a track transition on the player looper.
        serviceScope.launch(Dispatchers.IO) {
            val items = listOf(currentItem)
            targetPackages.forEach { pkg -> grantArtworkUriPermissions(pkg, items) }
        }
    }

    private fun buildMediaButtonPreferencesSignature(session: MediaSession): String {
        val player = session.player
        return buildString {
            append(player.currentMediaItem?.mediaId.orEmpty())
            append('|')
            append(isSongFavorite(player.currentMediaItem?.mediaId))
            append('|')
            append(isManualShuffleEnabled)
            append('|')
            append(player.repeatMode)
        }
    }

    private fun buildMediaButtonPreferences(session: MediaSession): List<CommandButton> {
        val player = session.player
        val songId = player.currentMediaItem?.mediaId
        val isFavorite = isSongFavorite(songId)
        val likeButton = CommandButton.Builder(
            if (isFavorite) CommandButton.ICON_HEART_FILLED else CommandButton.ICON_HEART_UNFILLED
        )
            .setDisplayName(if (isFavorite) "Unlike" else "Like")
            .setSessionCommand(SessionCommand(MusicNotificationProvider.CUSTOM_COMMAND_LIKE, Bundle.EMPTY))
            .setSlots(CommandButton.SLOT_OVERFLOW)
            .build()

        val shuffleOn = isManualShuffleEnabled
        val shuffleCommandAction = if (shuffleOn) {
            MusicNotificationProvider.CUSTOM_COMMAND_SHUFFLE_OFF
        } else {
            MusicNotificationProvider.CUSTOM_COMMAND_SHUFFLE_ON
        }
        val shuffleButton = CommandButton.Builder(
            if (shuffleOn) CommandButton.ICON_SHUFFLE_ON else CommandButton.ICON_SHUFFLE_OFF
        )
            .setDisplayName("Shuffle")
            .setSessionCommand(SessionCommand(shuffleCommandAction, Bundle.EMPTY))
            .setSlots(CommandButton.SLOT_OVERFLOW)
            .build()

        val repeatButton = CommandButton.Builder(
            when (player.repeatMode) {
                Player.REPEAT_MODE_ONE -> CommandButton.ICON_REPEAT_ONE
                Player.REPEAT_MODE_ALL -> CommandButton.ICON_REPEAT_ALL
                else -> CommandButton.ICON_REPEAT_OFF
            }
        )
            .setDisplayName("Repeat")
            .setSessionCommand(SessionCommand(MusicNotificationProvider.CUSTOM_COMMAND_CYCLE_REPEAT_MODE, Bundle.EMPTY))
            .setSlots(CommandButton.SLOT_OVERFLOW)
            .build()

        val closeButton = CommandButton.Builder(CommandButton.ICON_UNDEFINED)
            .setCustomIconResId(R.drawable.rounded_close_24)
            .setDisplayName(getString(R.string.close_notification_player))
            .setSessionCommand(SessionCommand(MusicNotificationProvider.CUSTOM_COMMAND_CLOSE_PLAYER, Bundle.EMPTY))
            .setSlots(CommandButton.SLOT_OVERFLOW)
            .build()

        // Let Media3 provide the primary previous/play-next transport buttons from player
        // commands instead of advertising custom back/forward slots here. When custom
        // SLOT_BACK/SLOT_FORWARD buttons are present, Media3 strips the legacy
        // ACTION_SKIP_TO_PREVIOUS/NEXT flags from PlaybackStateCompat, which causes some
        // OEM compact system players (including ColorOS Control Center) to gray out skip.
        return listOf(likeButton, closeButton, shuffleButton, repeatButton)
    }

    // ------------------------
    // Counted Play Controls
    // ------------------------
    fun startCountedPlay(count: Int) {
        val player = engine.masterPlayer
        val currentItem = player.currentMediaItem ?: return

        stopCountedPlay()  // reset previous

        countedPlayTarget = count
        countedPlayCount = 1
        countedOriginalId = currentItem.mediaId
        countedPlayActive = true

        // Force repeat-one
        player.repeatMode = Player.REPEAT_MODE_ONE

        val listener = object : Player.Listener {

            override fun onPositionDiscontinuity(
                oldPosition: Player.PositionInfo,
                newPosition: Player.PositionInfo,
                reason: Int
            ) {
                if (!countedPlayActive) return

                if (reason == Player.DISCONTINUITY_REASON_AUTO_TRANSITION) {
                    countedPlayCount++

                    if (countedPlayCount > countedPlayTarget) {
                        player.pause()
                        stopCountedPlay()
                        return
                    }
                }
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                if (!countedPlayActive) return

                // If user manually changes the song -> cancel
                if (mediaItem?.mediaId != countedOriginalId) {
                    stopCountedPlay()
                }
            }

            override fun onRepeatModeChanged(repeatMode: Int) {
                // User explicitly changed repeat mode while counted play is active:
                // cancel counted play and accept the new mode instead of fighting back.
                if (countedPlayActive && repeatMode != Player.REPEAT_MODE_ONE) {
                    stopCountedPlay(restoreRepeatMode = false)
                }
            }
        }

        countedPlayListener = listener
        player.addListener(listener)
    }

    fun stopCountedPlay(restoreRepeatMode: Boolean = true) {
        if (!countedPlayActive) return

        countedPlayActive = false
        countedPlayTarget = 0
        countedPlayCount = 0
        countedOriginalId = null

        countedPlayListener?.let {
            engine.masterPlayer.removeListener(it)
        }
        countedPlayListener = null

        // Restore normal repeat mode (OFF) only when not triggered by a user repeat-mode change
        if (restoreRepeatMode) {
            engine.masterPlayer.repeatMode = Player.REPEAT_MODE_OFF
        }
    }

    /**
     * Bridges a suspend block into a [ListenableFuture] for Media3 callback methods.
     */
    private fun <T> CoroutineScope.future(block: suspend () -> T): ListenableFuture<T> {
        val future = SettableFuture.create<T>()
        launch(Dispatchers.IO) {
            try {
                future.set(block())
            } catch (e: Exception) {
                future.setException(e)
            }
        }
        return future
    }
}
