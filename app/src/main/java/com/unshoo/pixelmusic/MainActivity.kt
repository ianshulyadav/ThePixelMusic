package com.unshoo.pixelmusic

import com.unshoo.pixelmusic.presentation.navigation.navigateSafely
import com.unshoo.pixelmusic.presentation.navigation.navigateToTopLevelSafely

import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import com.unshoo.pixelmusic.presentation.utils.AppIconManager
import android.os.Build
import android.os.Bundle
import android.os.Trace
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import androidx.compose.ui.draw.drawBehind
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.metrics.performance.JankStats
import androidx.metrics.performance.PerformanceMetricsState
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.annotation.DrawableRes
import androidx.annotation.CallSuper
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBarDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures

import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.core.net.toUri
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.media3.common.util.UnstableApi
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.rememberMultiplePermissionsState
import com.unshoo.pixelmusic.data.preferences.AppThemeMode
import com.unshoo.pixelmusic.data.preferences.AppFontMode
import com.unshoo.pixelmusic.data.preferences.NavBarStyle
import com.unshoo.pixelmusic.data.preferences.sanitizeNavBarCornerRadius
import com.unshoo.pixelmusic.data.preferences.ThemePreferencesRepository
import com.unshoo.pixelmusic.data.preferences.ThemePreference
import com.unshoo.pixelmusic.data.preferences.UserPreferencesRepository
import com.unshoo.pixelmusic.data.service.MusicService
import com.unshoo.pixelmusic.data.worker.SyncManager

import com.unshoo.pixelmusic.presentation.components.AllFilesAccessDialog
import com.unshoo.pixelmusic.presentation.components.AppSidebarDrawer
import com.unshoo.pixelmusic.presentation.components.CrashReportDialog
import com.unshoo.pixelmusic.presentation.components.DismissUndoBar
import com.unshoo.pixelmusic.presentation.components.DrawerDestination
import com.unshoo.pixelmusic.presentation.components.MiniPlayerBottomSpacer
import com.unshoo.pixelmusic.presentation.components.MiniPlayerHeight
import com.unshoo.pixelmusic.presentation.components.PlayerInternalNavigationBar
import com.unshoo.pixelmusic.presentation.components.PlayStoreAnnouncementDefaults
import com.unshoo.pixelmusic.presentation.components.PlayStoreAnnouncementDialog
import com.unshoo.pixelmusic.presentation.components.PlayStoreAnnouncementUiModel
import com.unshoo.pixelmusic.presentation.components.UnifiedPlayerSheetV2
import com.unshoo.pixelmusic.presentation.components.calculatePlayerSheetCollapsedTargetY
import com.unshoo.pixelmusic.presentation.components.rememberBottomNavigationSmokeBrush
import com.unshoo.pixelmusic.presentation.components.bottomNavigationSmokeBackground
import com.unshoo.pixelmusic.presentation.components.resolveNavBarOccupiedHeight
import com.unshoo.pixelmusic.presentation.components.resolveNavBarSurfaceHeight
import com.unshoo.pixelmusic.presentation.components.sanitizeNavigationBarBottomInset
import com.unshoo.pixelmusic.presentation.navigation.AppNavigation
import com.unshoo.pixelmusic.presentation.navigation.Screen
import com.unshoo.pixelmusic.presentation.screens.SetupScreen
import com.unshoo.pixelmusic.presentation.viewmodel.MainViewModel
import com.unshoo.pixelmusic.presentation.viewmodel.PlayerViewModel
import com.unshoo.pixelmusic.ui.theme.PixelMusicTheme

import com.unshoo.pixelmusic.utils.CrashHandler
import com.unshoo.pixelmusic.utils.DevicePerformanceUtils
import com.unshoo.pixelmusic.utils.AdaptiveRefreshRateManager
import com.unshoo.pixelmusic.utils.AppLocaleManager
import com.unshoo.pixelmusic.utils.LogUtils
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import javax.inject.Inject

import racra.compose.smooth_corner_rect_library.AbsoluteSmoothCornerShape
import com.unshoo.pixelmusic.presentation.utils.AppHapticsConfig
import com.unshoo.pixelmusic.presentation.utils.LocalAppHapticsConfig
import com.unshoo.pixelmusic.presentation.utils.NoOpHapticFeedback
import com.unshoo.pixelmusic.utils.CrashLogData
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map


@Immutable
data class BottomNavItem(
    val label: String,
    @DrawableRes val iconResId: Int,
    @DrawableRes val selectedIconResId: Int? = null,
    val screen: Screen
)

@Immutable
private data class DismissUndoBarSlice(
    val isVisible: Boolean = false,
    val durationMillis: Long = 4000L
)

/**
 * Cache for the player-expansion backdrop blur [android.graphics.RenderEffect].
 *
 * Creating a blur effect is not free, and assigning a *new* effect instance to
 * a graphics layer forces the whole (full-screen) layer to be re-rendered
 * through the blur pipeline. Doing that on every frame of the player
 * expansion animation — as the previous code did — halves the effective
 * frame budget and is a prime cause of shutter/stutter at 90/120 Hz, where
 * a frame is only ~8.3 ms. Quantizing the radius to coarse steps and reusing
 * the effect instance between steps keeps the visual ramp (steps of 4 px on
 * a 0–24 dp ramp are imperceptible) while letting most frames reuse the
 * already-blurred layer.
 */
@androidx.annotation.RequiresApi(Build.VERSION_CODES.S)
private class QuantizedBlurEffectCache {
    private val effects = mutableMapOf<Float, androidx.compose.ui.graphics.RenderEffect>()
    var radiusPx: Float = -1f
    var effect: androidx.compose.ui.graphics.RenderEffect? = null

    fun effectFor(radiusPx: Float): androidx.compose.ui.graphics.RenderEffect? {
        // Small steps near zero avoid dropping a full 8px of blur in one frame.
        val quantized = ((radiusPx + 1f) / 2f).toInt() * 2f
        if (quantized <= 0f) {
            this.radiusPx = -1f
            this.effect = null
            return null
        }
        if (quantized != this.radiusPx || effect == null) {
            this.radiusPx = quantized
            this.effect = effects.getOrPut(quantized) {
                android.graphics.RenderEffect.createBlurEffect(
                    quantized, quantized, android.graphics.Shader.TileMode.CLAMP
                ).asComposeRenderEffect()
            }
        }
        return effect
    }
}

internal enum class PixelMusicSiteLink {
    DISCORD_JOIN,
    LISTEN,
    WRAPPED
}

internal fun resolvePixelMusicSiteLink(
    scheme: String?,
    host: String?,
    path: String?
): PixelMusicSiteLink? {
    if (!scheme.equals("https", ignoreCase = true)) return null
    val normalizedHost = host?.lowercase() ?: return null
    if (normalizedHost != "pixelmusic.me" && normalizedHost != "www.pixelmusic.me") return null
    return when (path?.trimEnd('/')?.lowercase()) {
        "/_discord/join" -> PixelMusicSiteLink.DISCORD_JOIN
        "/listen" -> PixelMusicSiteLink.LISTEN
        "/wrapped" -> PixelMusicSiteLink.WRAPPED
        else -> null
    }
}

@UnstableApi
@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val playerViewModel: PlayerViewModel by viewModels()
    private val mainViewModel: MainViewModel by viewModels()
    private var isUIVisiblyReady = false
    @Inject
    lateinit var userPreferencesRepository: UserPreferencesRepository // Inject here
    @Inject
    lateinit var themePreferencesRepository: ThemePreferencesRepository
    @Inject
    lateinit var syncManager: SyncManager
    @Inject
    lateinit var appUpdateScheduler: dagger.Lazy<com.unshoo.pixelmusic.data.worker.AppUpdateScheduler>
    @Inject
    lateinit var announcementsRepository: com.unshoo.pixelmusic.data.announcement.AnnouncementsRepository
    @Inject
    lateinit var appUpdateDownloadManager: com.unshoo.pixelmusic.data.update.AppUpdateDownloadManager

    private val _pendingUpdateRelease =
        kotlinx.coroutines.flow.MutableStateFlow<Pair<com.unshoo.pixelmusic.data.model.update.AppReleaseInfo, com.unshoo.pixelmusic.data.model.update.AppReleaseAsset?>?>(null)
    // For handling shortcut navigation - using StateFlow so composables can observe changes
    private val _pendingPlaylistNavigation = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)
    private val _pendingWrappedNavigation = kotlinx.coroutines.flow.MutableStateFlow(false)
    /** URI of an M3U/M3U8 file shared/opened from another app, waiting to be imported. */
    val pendingM3uImportUri = kotlinx.coroutines.flow.MutableStateFlow<android.net.Uri?>(null)

    @CallSuper
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLocaleManager.wrapContext(newBase))
    }

    @OptIn(ExperimentalPermissionsApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        com.unshoo.pixelmusic.utils.perf.PerfTracker.recordAppStart()
        LogUtils.d(this, "onCreate")
        val activeIcon = AppIconManager.getActiveLauncherIcon(this)
        setTheme(activeIcon.splashThemeRes)
        val splashScreen = installSplashScreen()
        AppIconManager.updateTaskDescription(this, activeIcon)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            ),
            navigationBarStyle = SystemBarStyle.auto(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            )
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isStatusBarContrastEnforced = false
            window.isNavigationBarContrastEnforced = false
        }
        super.onCreate(savedInstanceState)
        // Pin statusBars insets to their physical (ignoring-visibility) height on both
        // static applies and hide/show animations so hiding/showing the status bar in
        // "Full screen player" causes zero vertical jump across Home, Explore, Library,
        // Settings, or the player header.
        com.unshoo.pixelmusic.presentation.components.pinStatusBarInsetsIgnoringVisibility(window)
        com.unshoo.pixelmusic.data.discord.DiscordPresence.onActivityCreated(this)
        lifecycle.addObserver(AdaptiveRefreshRateManager(this, userPreferencesRepository))

        // LEER SEÑAL DE BENCHMARK
        val isBenchmarkMode = intent.getBooleanExtra("is_benchmark", false)
        val shouldBenchmarkRebuildDatabase =
            isBenchmarkMode && intent.getBooleanExtra("benchmark_rebuild_database", false)
        Log.i(
            "PixelMusicBenchmark",
            "onCreate benchmark=$isBenchmarkMode rebuildDatabase=$shouldBenchmarkRebuildDatabase"
        )
        if (shouldBenchmarkRebuildDatabase) {
            lifecycleScope.launch {
                userPreferencesRepository.setInitialSetupDone(true)
                Log.i("PixelMusicBenchmark", "Enqueueing benchmark database rebuild")
                syncManager.rebuildDatabase()
                delay(1_500L)
                playerViewModel.prepareBenchmarkPlayerFromLibrary()
            }
        }

        setContent {
            val systemDarkTheme = isSystemInDarkTheme()
            val appThemeMode by themePreferencesRepository.appThemeModeFlow.collectAsStateWithLifecycle(initialValue = AppThemeMode.FOLLOW_SYSTEM)
            val pitchBlackEnabled by themePreferencesRepository.pitchBlackEnabledFlow.collectAsStateWithLifecycle(initialValue = false)
            val useDarkTheme = when (appThemeMode) {
                AppThemeMode.DARK -> true
                AppThemeMode.LIGHT -> false
                else -> systemDarkTheme
            }
            val playerThemePreference by themePreferencesRepository.playerThemePreferenceFlow.collectAsStateWithLifecycle(initialValue = ThemePreference.ALBUM_ART)
            val colorPalette by themePreferencesRepository.colorPalettePreferenceFlow.collectAsStateWithLifecycle(initialValue = "SAGE")
            val appFontMode by themePreferencesRepository.appFontModeFlow.collectAsStateWithLifecycle(initialValue = AppFontMode.APP_DEFAULT)
            val performanceModeEnabled by userPreferencesRepository.performanceModeEnabledFlow.collectAsStateWithLifecycle(initialValue = false)
            LaunchedEffect(performanceModeEnabled) {
                com.unshoo.pixelmusic.presentation.components.SmartImageCache.performanceModeEnabled = performanceModeEnabled
            }
            val dynamicColorEnabled = colorPalette == "DYNAMIC" || playerThemePreference == ThemePreference.DYNAMIC
            val isSetupComplete by mainViewModel.isSetupComplete.collectAsStateWithLifecycle()
            
            // Keep system splash screen on screen until initial setup state resolves
            splashScreen.setKeepOnScreenCondition { isSetupComplete == null }
            
            // Crash report dialog state
            var showCrashReportDialog by remember { mutableStateOf(false) }
            var crashLogData by remember { mutableStateOf<CrashLogData?>(null) }
            
            // Permissions Logic
            val permissions = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                listOf(Manifest.permission.READ_MEDIA_AUDIO, Manifest.permission.POST_NOTIFICATIONS)
            } else {
                listOf(Manifest.permission.READ_EXTERNAL_STORAGE)
            }
            @OptIn(ExperimentalPermissionsApi::class)
            val permissionState = rememberMultiplePermissionsState(permissions = permissions)
            // Determine if we need to show Setup based on completion OR missing permissions
            val permissionsValid = permissionState.allPermissionsGranted
            val showSetupScreen = remember(isSetupComplete, permissionsValid, isBenchmarkMode) {
                when {
                    isBenchmarkMode -> false
                    isSetupComplete == null -> null
                    else -> !isSetupComplete!! || !permissionsValid
                }
            }

            // Sync Trigger: When we are NOT showing setup (meaning permissions are good and setup is done).
            // BUGFIX (lag — was: delay(800L) on every cold start): the previous
            // implementation waited a fixed 800ms after permissions were granted
            // before starting the MediaStore sync, which meant every cold start
            // took 800ms longer to begin showing songs. We now wait on the
            // AppReadinessSignal — which fires the moment the first frame is
            // committed — and start the sync immediately, off the main thread.
            LaunchedEffect(showSetupScreen) {
                if (showSetupScreen == false) {
                    LogUtils.i(this, "Setup complete/skipped and permissions valid. Starting sync.")
                    mainViewModel.startSync()
                }
            }

            // Check for crash log when app starts.
            LaunchedEffect(Unit) {
                if (!isBenchmarkMode) {
                    crashLogData = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        CrashHandler.getCrashLog()
                    }
                    showCrashReportDialog = crashLogData != null
                    val scheduler = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        com.unshoo.pixelmusic.data.announcement.AnnouncementCheckWorker.schedule(applicationContext)
                        appUpdateScheduler.get().also { it.schedulePeriodicCheck() }
                    }
                    // Shows the update sheet on app open when a newer release is available.
                    scheduler.checkOnStartupIfNeeded(lifecycleScope) { release, asset ->
                        if (_pendingUpdateRelease.value == null) {
                            _pendingUpdateRelease.value = release to asset
                        }
                    }
                }
            }

            PixelMusicTheme(
                darkTheme = useDarkTheme,
                dynamicColor = dynamicColorEnabled,
                colorPalette = colorPalette,
                useSystemFont = (appFontMode == AppFontMode.SYSTEM),
                pitchBlack = (useDarkTheme && pitchBlackEnabled),
                performanceMode = performanceModeEnabled
            ) {
                var contentVisible by remember { mutableStateOf(false) }
                // Keep as State<Float> and read strictly inside graphicsLayer so startup fade
                // runs purely in the RenderNode phase without recomposing the entire app root.
                val contentAlphaState = animateFloatAsState(
                    targetValue = if (contentVisible) 1f else 0f,
                    animationSpec = tween(
                        durationMillis = if (performanceModeEnabled) 120 else 150,
                        easing = LinearOutSlowInEasing
                    ),
                    label = "AppContentAlpha"
                )

                LaunchedEffect(Unit) {
                    // BUGFIX (lag — was: delay(100) which is arbitrary): wait
                    // for the next actual frame instead of a fixed timer. On
                    // a low-end device 100ms may not be enough and we'd hide
                    // the splash before the first frame is committed; on a
                    // high-end device 100ms is wasted. `awaitFrame` is a no-op
                    // suspend that resumes on the next frame callback, so we
                    // hand the UI back the moment a real frame is committed.
                    androidx.compose.runtime.withFrameNanos { /* first frame callback */ }
                    contentVisible = true
                    com.unshoo.pixelmusic.utils.perf.PerfTracker.markFirstFrame()
                    // Signal ViewModels that defer work until UI is ready.
                    // This fires after the first frame has been committed, giving
                    // QuickPicks and other deferred loaders an event-driven trigger
                    // instead of relying on a fixed delay.
                    com.unshoo.pixelmusic.utils.AppReadinessSignal.markReady()
                }

                Surface(
                    modifier = Modifier.fillMaxSize().graphicsLayer { alpha = contentAlphaState.value },
                    color = MaterialTheme.colorScheme.background
                ) {
                    if (showSetupScreen == null) {
                        SetupGateLoadingScreen()
                    } else {
                        AnimatedContent(
                            targetState = showSetupScreen,
                            transitionSpec = {
                                if (performanceModeEnabled) {
                                    fadeIn(animationSpec = tween(180)) togetherWith fadeOut(animationSpec = tween(140))
                                } else if (targetState) {
                                    // Transition to Setup
                                    fadeIn(animationSpec = tween(400)) togetherWith fadeOut(animationSpec = tween(400))
                                } else {
                                    // Transition from Setup to Main App (calm zoom-out/in matching Saurav).
                                    scaleIn(
                                        initialScale = 0.92f,
                                        animationSpec = tween(durationMillis = 360, delayMillis = 60, easing = com.unshoo.pixelmusic.presentation.navigation.SmoothZoomInEasing)
                                    ) + fadeIn(
                                        animationSpec = tween(durationMillis = 300, delayMillis = 60, easing = com.unshoo.pixelmusic.presentation.navigation.SmoothZoomInEasing)
                                    ) togetherWith androidx.compose.animation.scaleOut(
                                        targetScale = 0.94f,
                                        animationSpec = tween(durationMillis = 280, easing = com.unshoo.pixelmusic.presentation.navigation.SmoothZoomOutEasing)
                                    ) + fadeOut(
                                        animationSpec = tween(durationMillis = 240, easing = com.unshoo.pixelmusic.presentation.navigation.SmoothZoomOutEasing)
                                    )
                                }
                            },
                            label = "SetupTransition"
                        ) { shouldShowSetup ->
                            if (shouldShowSetup) {
                                SetupScreen(onSetupComplete = {
                                    // Repository-backed setup completion updates the gate automatically.
                                    com.unshoo.pixelmusic.utils.perf.PerfTracker.markFirstMeaningfulUi()
                                })
                            } else {
                                // Screens show their own loading states. Keep navigation and
                                // playback available while recommendations are still loading.
                                MainAppContent(playerViewModel, mainViewModel)
                                LaunchedEffect(Unit) {
                                    androidx.compose.runtime.withFrameNanos { }
                                    com.unshoo.pixelmusic.utils.perf.PerfTracker.markFirstMeaningfulUi()
                                    com.unshoo.pixelmusic.utils.perf.PerfTracker.markHomeClickable()
                                    com.unshoo.pixelmusic.utils.AppReadinessSignal.awaitInitialFetchFinished()
                                    com.unshoo.pixelmusic.utils.perf.PerfTracker.markStartupNetworkSettled()
                                }
                            }
                        }
                    }

                    com.unshoo.pixelmusic.presentation.components.WebCheckCardHost()

                    // Show crash report dialog if needed
                    if (showCrashReportDialog && crashLogData != null) {
                        CrashReportDialog(
                            crashLog = crashLogData!!,
                            onDismiss = {
                                CrashHandler.clearCrashLog()
                                crashLogData = null
                                showCrashReportDialog = false
                            }
                        )
                    }

                    // Show in-app update bottom sheet when launched from notification
                    val pendingUpdate by _pendingUpdateRelease.collectAsStateWithLifecycle()
                    if (pendingUpdate != null) {
                        val (updateRelease, updateAsset) = pendingUpdate!!
                        com.unshoo.pixelmusic.presentation.components.AppUpdateBottomSheet(
                            release = updateRelease,
                            targetAsset = updateAsset,
                            currentVersion = BuildConfig.VERSION_NAME,
                            downloadManager = appUpdateDownloadManager,
                            onDismissRequest = { _pendingUpdateRelease.value = null },
                            onIgnoreVersion = { version ->
                                _pendingUpdateRelease.value = null
                                lifecycleScope.launch { userPreferencesRepository.setIgnoredUpdateVersion(version) }
                            },
                        )
                    }
                }
            }
        }
        handleIntent(intent)
    }

    private var jankStats: androidx.metrics.performance.JankStats? = null

    override fun onResume() {
        super.onResume()
        if (BuildConfig.DEBUG) {
            if (jankStats == null) {
                jankStats = androidx.metrics.performance.JankStats.createAndTrack(
                    window,
                    { frameData ->
                        if (frameData.isJank) {
                            LogUtils.d(this, "JankStats frame drop detected: ${frameData.frameDurationUiNanos / 1_000_000}ms")
                        }
                    }
                )
            }
            jankStats?.isTrackingEnabled = true
        }
    }

    override fun onPause() {
        super.onPause()
        jankStats?.isTrackingEnabled = false
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent == null) return

        when {
            // Notification tap for a new announcement: open the announcements inbox.
            intent.action == com.unshoo.pixelmusic.data.announcement.AnnouncementNotifier.ACTION_OPEN_ANNOUNCEMENTS -> {
                announcementsRepository.openInbox(fromNotification = true)
            }
            // Handle notification tap to show update dialog
            intent.action == com.unshoo.pixelmusic.data.notification.AppUpdateNotificationManager.ACTION_SHOW_UPDATE_DIALOG -> {
                val tagName = intent.getStringExtra(com.unshoo.pixelmusic.data.notification.AppUpdateNotificationManager.EXTRA_UPDATE_TAG) ?: ""
                val title = intent.getStringExtra(com.unshoo.pixelmusic.data.notification.AppUpdateNotificationManager.EXTRA_UPDATE_TITLE) ?: tagName
                val body = intent.getStringExtra(com.unshoo.pixelmusic.data.notification.AppUpdateNotificationManager.EXTRA_UPDATE_BODY) ?: ""
                // MainActivity is exported, so these extras may come from any app: only keep
                // links that point at this project's GitHub releases.
                val htmlUrl = (intent.getStringExtra(com.unshoo.pixelmusic.data.notification.AppUpdateNotificationManager.EXTRA_UPDATE_HTML_URL) ?: "")
                    .takeIf { it.isEmpty() || com.unshoo.pixelmusic.data.update.AppUpdateDownloadManager.isTrustedReleasePageUrl(it) }
                    .orEmpty()
                val downloadUrl = (intent.getStringExtra(com.unshoo.pixelmusic.data.notification.AppUpdateNotificationManager.EXTRA_UPDATE_DOWNLOAD_URL) ?: "")
                    .takeIf { com.unshoo.pixelmusic.data.update.AppUpdateDownloadManager.isTrustedReleaseDownloadUrl(it) }
                    .orEmpty()
                val assetName = com.unshoo.pixelmusic.data.update.AppUpdateDownloadManager.sanitizeApkFileName(
                    intent.getStringExtra(com.unshoo.pixelmusic.data.notification.AppUpdateNotificationManager.EXTRA_UPDATE_ASSET_NAME)
                )
                val assetSize = intent.getLongExtra(com.unshoo.pixelmusic.data.notification.AppUpdateNotificationManager.EXTRA_UPDATE_ASSET_SIZE, 0L)
                val assetArch = intent.getStringExtra(com.unshoo.pixelmusic.data.notification.AppUpdateNotificationManager.EXTRA_UPDATE_ASSET_ARCH) ?: ""

                if (tagName.isNotEmpty()) {
                    val asset = if (downloadUrl.isNotEmpty()) {
                        com.unshoo.pixelmusic.data.model.update.AppReleaseAsset(
                            name = assetName,
                            downloadUrl = downloadUrl,
                            sizeBytes = assetSize,
                            architecture = assetArch
                        )
                    } else null

                    val releaseInfo = com.unshoo.pixelmusic.data.model.update.AppReleaseInfo(
                        tagName = tagName,
                        name = title,
                        body = body,
                        htmlUrl = htmlUrl,
                        assets = if (asset != null) listOf(asset) else emptyList()
                    )

                    _pendingUpdateRelease.value = releaseInfo to asset
                }
                intent.action = null
            }

            // Voice assistants: "play <query> on PixelMusic"
            intent.action == android.provider.MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH -> {
                val query = intent.getStringExtra(android.app.SearchManager.QUERY)
                playerViewModel.playFromVoiceSearch(query)
                intent.action = null
            }

            // Handle shuffle all shortcut / tile
            intent.action == MainActivityIntentContract.ACTION_SHUFFLE_ALL -> {
                playerViewModel.triggerShuffleAllFromTile()
                intent.action = null // Clear action to prevent re-triggering
            }
            
            // Handle playlist shortcut
            intent.action == MainActivityIntentContract.ACTION_OPEN_PLAYLIST -> {
                intent.getStringExtra(MainActivityIntentContract.EXTRA_PLAYLIST_ID)?.let { playlistId ->
                    _pendingPlaylistNavigation.value = playlistId
                }
                intent.action = null
            }

            intent.getBooleanExtra("ACTION_SHOW_PLAYER", false) -> {
                playerViewModel.showPlayer()
            }

            // Handle incoming M3U/M3U8 playlist — import instead of play
            intent.action == android.content.Intent.ACTION_VIEW &&
                intent.data != null &&
                isM3uMimeOrExtension(intent.type, intent.data?.lastPathSegment) -> {
                intent.data?.let { uri ->
                    persistUriPermissionIfNeeded(intent, uri)
                    pendingM3uImportUri.value = uri
                }
                clearExternalIntentPayload(intent)
            }

            intent.action == android.content.Intent.ACTION_SEND &&
                isM3uMimeOrExtension(intent.type, null) -> {
                resolveStreamUri(intent)?.let { uri ->
                    persistUriPermissionIfNeeded(intent, uri)
                    pendingM3uImportUri.value = uri
                }
                clearExternalIntentPayload(intent)
            }

            // Discord "Join" (pixelmusic.me/_discord/join?secret=...), the
            // "Listen on PixelMusic" button (pixelmusic.me/listen?v=<id>), and PixelWrapped
            // (pixelmusic.me/wrapped) open here when the app is installed; otherwise the same
            // links open the website.
            intent.action == android.content.Intent.ACTION_VIEW && resolvePixelMusicSiteLink(intent.data) != null -> {
                val uri = intent.data!!
                when (resolvePixelMusicSiteLink(uri)) {
                    PixelMusicSiteLink.DISCORD_JOIN -> {
                        val target = com.unshoo.pixelmusic.data.discord.DiscordPresence
                            .parseJoinSecret(uri.getQueryParameter("secret"))
                        if (target != null) {
                            playerViewModel.openYouTubeMusicLink(
                                android.net.Uri.parse("https://music.youtube.com/watch?v=${target.videoId}"),
                                startPositionMs = target.positionMs
                            )
                        }
                    }
                    PixelMusicSiteLink.LISTEN -> uri.getQueryParameter("v")?.takeIf { it.isNotBlank() }?.let { v ->
                        playerViewModel.openYouTubeMusicLink(
                            android.net.Uri.parse("https://music.youtube.com/watch?v=$v")
                        )
                    }
                    PixelMusicSiteLink.WRAPPED -> {
                        _pendingWrappedNavigation.value = true
                    }
                    null -> Unit
                }
                clearExternalIntentPayload(intent)
            }

            intent.action == android.content.Intent.ACTION_VIEW && intent.data != null &&
                isYouTubeMusicLink(intent.data) -> {
                intent.data?.let { uri ->
                    playerViewModel.openYouTubeMusicLink(uri)
                }
                clearExternalIntentPayload(intent)
            }

            intent.action == android.content.Intent.ACTION_VIEW && intent.data != null -> {
                intent.data?.let { uri ->
                    persistUriPermissionIfNeeded(intent, uri)
                    playerViewModel.playExternalUri(uri)
                }
                clearExternalIntentPayload(intent)
            }

            intent.action == android.content.Intent.ACTION_SEND && intent.type?.startsWith("audio/") == true -> {
                resolveStreamUri(intent)?.let { uri ->
                    persistUriPermissionIfNeeded(intent, uri)
                    playerViewModel.playExternalUri(uri)
                }
                clearExternalIntentPayload(intent)
            }
            
            intent.action == "com.unshoo.pixelmusic.ACTION_PLAY_SONG" -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                     intent.getParcelableExtra("song", com.unshoo.pixelmusic.data.model.Song::class.java)?.let { song ->
                         playerViewModel.playSong(song)
                     }
                } else {
                     @Suppress("DEPRECATION")
                     intent.getParcelableExtra<com.unshoo.pixelmusic.data.model.Song>("song")?.let { song ->
                         playerViewModel.playSong(song)
                     }
                }
                intent.action = null
            }
        }
    }
    
    private fun resolveStreamUri(intent: Intent): android.net.Uri? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(android.content.Intent.EXTRA_STREAM, android.net.Uri::class.java)?.let { return it }
        } else {
            @Suppress("DEPRECATION")
            val legacyUri = intent.getParcelableExtra<android.net.Uri>(android.content.Intent.EXTRA_STREAM)
            if (legacyUri != null) return legacyUri
        }

        intent.clipData?.let { clipData ->
            if (clipData.itemCount > 0) {
                return clipData.getItemAt(0).uri
            }
        }

        return intent.data
    }

    private fun persistUriPermissionIfNeeded(intent: Intent, uri: android.net.Uri) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.KITKAT) {
            val hasPersistablePermission = intent.flags and android.content.Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION != 0
            if (hasPersistablePermission) {
                val takeFlags = intent.flags and (android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                if (takeFlags != 0) {
                    try {
                        contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    } catch (securityException: SecurityException) {
                        android.util.Log.w("MainActivity", "Unable to persist URI permission for $uri", securityException)
                    } catch (illegalArgumentException: IllegalArgumentException) {
                        android.util.Log.w("MainActivity", "Persistable URI permission not granted for $uri", illegalArgumentException)
                    }
                }
            }
        }
    }

    private fun clearExternalIntentPayload(intent: Intent) {
        intent.data = null
        intent.clipData = null
        intent.removeExtra(android.content.Intent.EXTRA_STREAM)
    }

    private fun resolvePixelMusicSiteLink(uri: android.net.Uri?): PixelMusicSiteLink? =
        if (uri == null) null else resolvePixelMusicSiteLink(uri.scheme, uri.host, uri.path)

    private fun isYouTubeMusicLink(uri: android.net.Uri?): Boolean {
        if (uri == null) return false
        val scheme = uri.scheme?.lowercase() ?: return false
        if (scheme != "http" && scheme != "https") return false
        val host = uri.host?.lowercase() ?: return false
        return host == "music.youtube.com" || host == "youtube.com" ||
            host == "www.youtube.com" || host == "m.youtube.com" || host == "youtu.be"
    }

    /** Returns true if the MIME type or file name indicates an M3U/M3U8 playlist. */
    private fun isM3uMimeOrExtension(mimeType: String?, fileName: String?): Boolean {
        val m3uMimeTypes = setOf(
            "audio/x-mpegurl",
            "audio/mpegurl",
            "application/vnd.apple.mpegurl"
        )
        if (mimeType != null && mimeType.lowercase() in m3uMimeTypes) return true
        val lower = fileName?.lowercase() ?: return false
        return lower.endsWith(".m3u") || lower.endsWith(".m3u8")
    }

    private fun openExternalUrl(url: String) {
        // Defense in depth: the announcement URL is fetched from a remote
        // properties file on GitHub. If that file is ever tampered with, we
        // must not let it launch arbitrary intents (`intent://...`,
        // `javascript:`, custom schemes, etc.). Allow only the Play Store host.
        val parsed = runCatching { url.toUri() }.getOrNull()
        val scheme = parsed?.scheme?.lowercase()
        val host = parsed?.host?.lowercase()
        val isPlayStore = scheme == "https" &&
            (host == "play.google.com" || host == "market.android.com")
        if (!isPlayStore) {
            LogUtils.w(this, "Refusing to open non-Play-Store announcement URL: $url")
            return
        }
        val intent = Intent(Intent.ACTION_VIEW, parsed)
        try {
            startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            LogUtils.w(this, "No activity available to open URL: $url")
        }
    }

    @OptIn(ExperimentalMaterial3ExpressiveApi::class)
    @Composable
    private fun SetupGateLoadingScreen() {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(32.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                CircularWavyProgressIndicator()
                Spacer(modifier = Modifier.height(20.dp))
                Text(
                    text = "Preparing setup…",
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center
                )
            }
        }
    }

    @androidx.annotation.OptIn(UnstableApi::class)
    @Composable
    private fun MainAppContent(playerViewModel: PlayerViewModel, mainViewModel: MainViewModel) {
        Trace.beginSection("MainActivity.MainAppContent")
        val navController = rememberNavController()
        // Note: initial-sync feedback is handled inside LibraryScreen itself
        // (in-place skeletons + LibraryInlineSyncIndicator + LibrarySyncOverlay for
        // the empty first-run case). No blocking
        // full-screen overlay here, so the app UI is interactive during first sync.
        
        // isMediaControllerReady used below for playlist navigation gate
        val isMediaControllerReady by playerViewModel.isMediaControllerReady.collectAsStateWithLifecycle()
        
        // Observe pending playlist navigation
        val pendingPlaylistNav by _pendingPlaylistNavigation.collectAsStateWithLifecycle()
        var processedPlaylistId by remember { mutableStateOf<String?>(null) }
        
        LaunchedEffect(pendingPlaylistNav, isMediaControllerReady) {
            val playlistId = pendingPlaylistNav
            // Only process if we have a new playlist ID that hasn't been processed yet
            if (playlistId != null && playlistId != processedPlaylistId && isMediaControllerReady) {
                processedPlaylistId = playlistId
                // Wait for navigation graph to be ready (retry with delay)
                var success = false
                var attempts = 0
                while (!success && attempts < 50) { // 5 seconds max
                    try {
                        success = navController.navigateSafely(Screen.PlaylistDetail.createRoute(playlistId))
                        if (success) {
                            _pendingPlaylistNavigation.value = null
                        } else {
                            delay(100)
                            attempts++
                        }
                    } catch (e: IllegalArgumentException) {
                        delay(100)
                        attempts++
                    }
                }
            } else if (playlistId == null) {
                // Reset so the same playlist can be opened again
                processedPlaylistId = null
            }
        }

        val pendingWrappedNav by _pendingWrappedNavigation.collectAsStateWithLifecycle()
        LaunchedEffect(pendingWrappedNav) {
            if (!pendingWrappedNav) return@LaunchedEffect
            var success = false
            var attempts = 0
            while (!success && attempts < 50) { // 5 seconds max
                try {
                    success = navController.navigateSafely(Screen.WrappedHub.route)
                    if (success) {
                        playerViewModel.collapsePlayerSheet()
                        _pendingWrappedNavigation.value = false
                    } else {
                        delay(100)
                        attempts++
                    }
                } catch (_: IllegalArgumentException) {
                    delay(100)
                    attempts++
                }
            }
        }

        Box(modifier = Modifier.fillMaxSize()) {
            MainUI(playerViewModel, navController)
        }
        Trace.endSection() // End MainActivity.MainAppContent
    }

    @androidx.annotation.OptIn(UnstableApi::class)
    @Composable
    private fun MainUI(playerViewModel: PlayerViewModel, navController: NavHostController) {
        Trace.beginSection("MainActivity.MainUI")

        val homeLabel = stringResource(R.string.tab_home)
        val exploreLabel = stringResource(R.string.tab_explore)
        val searchLabel = stringResource(R.string.search)
        val libraryLabel = stringResource(R.string.tab_library)

        // Local Mode turns the app into a pure on-device player: the Explore tab (which is
        // entirely online-driven) is removed from the bar instead of showing an empty page.
        val isLocalMode by playerViewModel.localModeEnabled.collectAsStateWithLifecycle()
        val commonNavItems = remember(homeLabel, exploreLabel, searchLabel, libraryLabel, isLocalMode) {
            if (isLocalMode) {
                persistentListOf(
                    BottomNavItem(homeLabel, R.drawable.rounded_home_24, R.drawable.home_24_rounded_filled, Screen.Home),
                    BottomNavItem(searchLabel, R.drawable.rounded_search_24, R.drawable.rounded_search_24, Screen.Search),
                    BottomNavItem(libraryLabel, R.drawable.rounded_library_music_24, R.drawable.round_library_music_24, Screen.Library)
                )
            } else {
                persistentListOf(
                    BottomNavItem(homeLabel, R.drawable.rounded_home_24, R.drawable.home_24_rounded_filled, Screen.Home),
                    BottomNavItem(exploreLabel, R.drawable.rounded_album_24, R.drawable.rounded_album_24, Screen.Explore),
                    BottomNavItem(searchLabel, R.drawable.rounded_search_24, R.drawable.rounded_search_24, Screen.Search),
                    BottomNavItem(libraryLabel, R.drawable.rounded_library_music_24, R.drawable.round_library_music_24, Screen.Library)
                )
            }
        }
        val navBackStackEntry by navController.currentBackStackEntryAsState()
        val currentRoute = navBackStackEntry?.destination?.route
        // If Local Mode is switched on while Explore is showing, move to Home.
        LaunchedEffect(isLocalMode, currentRoute) {
            if (isLocalMode && currentRoute == Screen.Explore.route) {
                navController.navigateToTopLevelSafely(Screen.Home.route)
            }
        }
        var isSearchBarActive by remember { mutableStateOf(false) }
        // Landscape: the bottom bar becomes a navigation rail on the start edge.
        val windowLayout = com.unshoo.pixelmusic.presentation.components.rememberAppWindowLayout()
        val useNavigationRail = windowLayout.useNavigationRail

        // Positive whitelist. The nav bar is shown ONLY on the four root tabs;
        // everywhere else it is hidden. The previous version enumerated 28 hidden
        // routes and did `hiddenRoute.substringBefore("{")` for each of them on
        // every route change, allocating up to 28 Strings on the transition frame.
        val mainRoutesWithNavigationBar = remember {
            persistentListOf(
                Screen.Home.route,
                Screen.Explore.route,
                Screen.Search.route,
                Screen.Library.route
            )
        }
        val shouldHideNavigationBar by remember(currentRoute, isSearchBarActive, useNavigationRail) {
            derivedStateOf {
                when {
                    currentRoute == null -> false
                    // The rail doesn't compete with the keyboard for height, so it stays.
                    currentRoute == Screen.Search.route && isSearchBarActive && !useNavigationRail -> true
                    else -> currentRoute !in mainRoutesWithNavigationBar
                }
            }
        }

        val navBarStyle by playerViewModel.navBarStyle.collectAsStateWithLifecycle()
        val navBarCompactMode by playerViewModel.navBarCompactMode.collectAsStateWithLifecycle()
        val navBarCollapseOnScroll by playerViewModel.navBarCollapseOnScroll.collectAsStateWithLifecycle()
        val navBarAlwaysCollapsed by playerViewModel.navBarAlwaysCollapsed.collectAsStateWithLifecycle()
        val navBarHeightOffsetRaw by playerViewModel.navBarHeightOffset.collectAsStateWithLifecycle()
        val navBarHeightOffset = navBarHeightOffsetRaw.dp
        val navBarCornerRadiusRaw by playerViewModel.navBarCornerRadius.collectAsStateWithLifecycle()
        val navBarCornerRadius = sanitizeNavBarCornerRadius(navBarCornerRadiusRaw)
        val isMiniPlayerDismissing by playerViewModel.isMiniPlayerDismissing.collectAsStateWithLifecycle()
        val hapticsEnabled by playerViewModel.hapticsEnabled.collectAsStateWithLifecycle()
        val performanceModeEnabled = com.unshoo.pixelmusic.ui.theme.LocalPerformanceModeEnabled.current
        val useBlurEffects by playerViewModel.useBlurEffects.collectAsStateWithLifecycle()
        val nowPlayingBlurEnabled by playerViewModel.nowPlayingBlurEnabled.collectAsStateWithLifecycle()
        val playerExpansionBlurEnabled by playerViewModel.playerExpansionBlurEnabled.collectAsStateWithLifecycle(initialValue = false)
        val isPlayerExpansionBlurActive = !performanceModeEnabled && useBlurEffects && playerExpansionBlurEnabled
        val isMiniPlayerBlurActive = !performanceModeEnabled && useBlurEffects && nowPlayingBlurEnabled
        val rootView = LocalView.current
        // Jank diagnostics: JankStats (wired up in onResume, below) already flags dropped
        // frames but had no way to say *where* — every log line just said "frame drop
        // detected". Tagging the active route here means JankStats attaches it to any frame
        // that overlaps, so a jank report can be traced back to the screen that caused it.
        if (BuildConfig.DEBUG) {
            LaunchedEffect(currentRoute, rootView) {
                PerformanceMetricsState.getHolderForHierarchy(rootView).state
                    ?.putState("screen", currentRoute ?: "unknown")
            }
        }
        val platformHapticFeedback = LocalHapticFeedback.current
        val appHapticsConfig = remember(hapticsEnabled) {
            AppHapticsConfig(enabled = hapticsEnabled)
        }
        val scopedHapticFeedback = remember(platformHapticFeedback, appHapticsConfig.enabled) {
            if (appHapticsConfig.enabled) platformHapticFeedback else NoOpHapticFeedback
        }

        val systemNavBarInset = sanitizeNavigationBarBottomInset(
            WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        )
        val landscapeHorizontalInsets = WindowInsets.displayCutout
            .union(WindowInsets.navigationBars)
            .only(WindowInsetsSides.Horizontal)

        LaunchedEffect(hapticsEnabled, rootView) {
            rootView.isHapticFeedbackEnabled = hapticsEnabled
            rootView.rootView?.isHapticFeedbackEnabled = hapticsEnabled
        }

        val horizontalPadding = when (navBarStyle) {
            NavBarStyle.DEFAULT -> if (systemNavBarInset > 0.dp) 12.dp else 2.dp
            NavBarStyle.FLOATING_PILL -> 12.dp
            else -> 0.dp
        }
        val targetBottomBarPadding = if (navBarStyle == NavBarStyle.FULL_WIDTH) {
            0.dp
        } else {
            com.unshoo.pixelmusic.presentation.components.resolveFloatingNavBarBottomPadding(systemNavBarInset)
        }
        val animatedBottomBarPadding by animateDpAsState(
            targetValue = targetBottomBarPadding,
            animationSpec = tween(if (performanceModeEnabled) 220 else 400, easing = LinearOutSlowInEasing),
            label = "BottomBarPadding"
        )
        val bottomBarPadding = animatedBottomBarPadding
        val smokeBrush = rememberBottomNavigationSmokeBrush(
            backgroundColor = MaterialTheme.colorScheme.background
        )
        val navBarHeight = resolveNavBarSurfaceHeight(navBarStyle, systemNavBarInset, navBarCompactMode, navBarHeightOffset)
        val navBarOccupiedHeight by remember(systemNavBarInset, navBarCompactMode, navBarStyle, navBarHeightOffset) {
            derivedStateOf { resolveNavBarOccupiedHeight(navBarStyle, systemNavBarInset, navBarCompactMode, navBarHeightOffset) }
        }
        // Cold boot: hold the bar off-screen for one frame, then spring it up.
        // Without this the bar pops in instantly on launch and the app feels
        // "assembled" rather than "opened". Leaving a route still uses the fast
        // 150 ms tween so navigation never feels sluggish.
        var isNavBarMounted by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) {
            delay(90)
            isNavBarMounted = true
        }
        val navBarTargetVisible = isNavBarMounted && !shouldHideNavigationBar
        val navBarVisibilityProgressState = animateFloatAsState(
            targetValue = if (navBarTargetVisible) 1f else 0f,
            animationSpec = when {
                performanceModeEnabled -> tween(durationMillis = 160, easing = LinearOutSlowInEasing)
                navBarTargetVisible -> spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
                else -> tween(durationMillis = 150, easing = LinearOutSlowInEasing)
            },
            label = "NavBarVisibilityProgress"
        )
        val miniPlayerBottomMargin by remember(systemNavBarInset, navBarOccupiedHeight, navBarVisibilityProgressState, useNavigationRail) {
            derivedStateOf {
                if (useNavigationRail) {
                    // The rail lives on the side, so the mini player only clears the system bar.
                    systemNavBarInset
                } else {
                    val occupied = navBarOccupiedHeight * navBarVisibilityProgressState.value
                    if (occupied > systemNavBarInset) occupied else systemNavBarInset
                }
            }
        }
        val shouldRenderNavigationBar by remember(shouldHideNavigationBar, navBarVisibilityProgressState) {
            derivedStateOf {
                !shouldHideNavigationBar || navBarVisibilityProgressState.value > 0.01f
            }
        }
        val isNavBarEffectivelyHidden by remember(shouldHideNavigationBar, navBarVisibilityProgressState) {
            derivedStateOf {
                shouldHideNavigationBar && navBarVisibilityProgressState.value <= 0.01f
            }
        }
        val routesWithHiddenMiniPlayer = remember {
            setOf(
                Screen.NavBarCrRad.route,
                Screen.NavBarStyle.route,
                Screen.PlayerLayoutStyle.route,
                Screen.Wrapped.route,
                Screen.YoutubeAuth.route,
                Screen.SpotifyAuth.route,
                Screen.TidalLogin.route,
                Screen.DeezerLogin.route,
                Screen.QobuzLogin.route,
            )
        }
        val shouldHideMiniPlayer by remember(currentRoute) {
            derivedStateOf { currentRoute in routesWithHiddenMiniPlayer }
        }
        val inlinePlayerState by playerViewModel.stablePlayerState.collectAsStateWithLifecycle()
        val inlineSchemePair by playerViewModel.activePlayerColorSchemePair.collectAsStateWithLifecycle()
        val inlineThemedAlbumArtUri by playerViewModel.currentThemedAlbumArtUri.collectAsStateWithLifecycle()
        val isDarkUi = com.unshoo.pixelmusic.ui.theme.LocalPixelMusicDarkTheme.current
        var isExpressiveNavScrolledDown by remember { mutableStateOf(false) }
        val expressiveScrollAccumulator = remember { FloatArray(1) }
        LaunchedEffect(currentRoute) {
            isExpressiveNavScrolledDown = false
            expressiveScrollAccumulator[0] = 0f
        }
        val isUndoBarVisibleForNavBar by remember {
            playerViewModel.playerUiState
                .map { it.showDismissUndoBar }
                .distinctUntilChanged()
        }.collectAsStateWithLifecycle(initialValue = false)
        val inlinePreparingSongId by remember {
            playerViewModel.playerUiState
                .map { it.preparingSongId }
                .distinctUntilChanged()
        }.collectAsStateWithLifecycle(initialValue = null)
        val inlineIsCastConnecting by playerViewModel.isCastConnecting.collectAsStateWithLifecycle()
        LaunchedEffect(inlinePlayerState.currentSong == null || isUndoBarVisibleForNavBar) {
            if (inlinePlayerState.currentSong == null || isUndoBarVisibleForNavBar) {
                isExpressiveNavScrolledDown = false
                expressiveScrollAccumulator[0] = 0f
            }
        }
        val expressiveNavScrollConnection = remember(navBarStyle, navBarCollapseOnScroll, navBarAlwaysCollapsed) {
            object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
                override fun onPreScroll(
                    available: androidx.compose.ui.geometry.Offset,
                    source: androidx.compose.ui.input.nestedscroll.NestedScrollSource,
                ): androidx.compose.ui.geometry.Offset {
                    if (navBarStyle != NavBarStyle.FLOATING_PILL || !navBarCollapseOnScroll || navBarAlwaysCollapsed) {
                        return androidx.compose.ui.geometry.Offset.Zero
                    }
                    if (kotlin.math.abs(available.y) <= kotlin.math.abs(available.x)) {
                        return androidx.compose.ui.geometry.Offset.Zero
                    }
                    val dy = available.y
                    val acc = expressiveScrollAccumulator[0]
                    if ((dy < 0f && acc > 0f) || (dy > 0f && acc < 0f)) {
                        expressiveScrollAccumulator[0] = 0f
                    }
                    expressiveScrollAccumulator[0] += dy
                    if (expressiveScrollAccumulator[0] < -48f && !isExpressiveNavScrolledDown) {
                        isExpressiveNavScrolledDown = true
                    } else if (expressiveScrollAccumulator[0] > 48f && isExpressiveNavScrolledDown) {
                        isExpressiveNavScrolledDown = false
                    }
                    return androidx.compose.ui.geometry.Offset.Zero
                }
            }
        }
        val isInlineMiniPlayerActive =
            navBarStyle == NavBarStyle.FLOATING_PILL &&
                !useNavigationRail &&
                !isNavBarEffectivelyHidden &&
                inlinePlayerState.currentSong != null &&
                !isUndoBarVisibleForNavBar &&
                !shouldHideMiniPlayer &&
                !isMiniPlayerDismissing
        val shouldCollapseExpressiveNav =
            isInlineMiniPlayerActive &&
                (navBarAlwaysCollapsed || (navBarCollapseOnScroll && isExpressiveNavScrolledDown))
        // Keep as State<Float> (no `by`) so scrolling collapse ticks never recompose MainActivity.
        val expressiveCollapseProgressState = animateFloatAsState(
            targetValue = if (shouldCollapseExpressiveNav) 1f else 0f,
            animationSpec = if (performanceModeEnabled) {
                tween(140)
            } else {
                spring(dampingRatio = 0.86f, stiffness = 420f, visibilityThreshold = 0.001f)
            },
            label = "ExpressiveNavCollapseProgress",
        )
        val inlineDockProgressProvider: () -> Float = remember(isInlineMiniPlayerActive, expressiveCollapseProgressState) {
            { if (isInlineMiniPlayerActive) expressiveCollapseProgressState.value else 0f }
        }
        val expressiveCollapseProvider: () -> Float = remember(expressiveCollapseProgressState) {
            { expressiveCollapseProgressState.value }
        }
        val inlinePlayerThemePreference by playerViewModel.playerThemePreference.collectAsStateWithLifecycle()
        val inlineColorPalette by playerViewModel.colorPalette.collectAsStateWithLifecycle()
        val inlineSheetTheme = com.unshoo.pixelmusic.presentation.components.scoped.rememberSheetThemeState(
            activePlayerSchemePair = inlineSchemePair,
            isDarkTheme = isDarkUi,
            playerThemePreference = inlinePlayerThemePreference,
            currentSong = inlinePlayerState.currentSong,
            themedAlbumArtUri = inlineThemedAlbumArtUri,
            preparingSongId = inlinePreparingSongId,
            systemColorScheme = MaterialTheme.colorScheme,
            colorPalette = inlineColorPalette,
        )
        val inlineScheme = inlineSheetTheme.miniPlayerScheme

        val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
        val scope = rememberCoroutineScope()
        val context = LocalContext.current
        var playStoreAnnouncement by remember {
            mutableStateOf(PlayStoreAnnouncementDefaults.localizedTemplate(context))
        }
        var showPlayStoreAnnouncement by remember { mutableStateOf(false) }

        LaunchedEffect(Unit) {
            if (PlayStoreAnnouncementDefaults.LOCAL_PREVIEW_ENABLED) {
                playStoreAnnouncement = PlayStoreAnnouncementDefaults.hardcodedPreview(this@MainActivity)
                showPlayStoreAnnouncement = true
            }
        }

        // December 14th birthday surprise — shown once per year once the app is ready.
        val birthdaySurpriseViewModel: com.unshoo.pixelmusic.presentation.viewmodel.BirthdaySurpriseViewModel =
            androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel()
        var showBirthdaySurprise by rememberSaveable { mutableStateOf(false) }
        LaunchedEffect(birthdaySurpriseViewModel) {
            // Debug builds only: `adb shell am start ... --es birthday_test_date 2026-12-14`
            // simulates app launch on that date without touching the device clock.
            val testDate = if (BuildConfig.DEBUG) {
                intent?.getStringExtra("birthday_test_date")
                    ?.let { runCatching { java.time.LocalDate.parse(it) }.getOrNull() }
            } else null
            val today = testDate ?: java.time.LocalDate.now()
            com.unshoo.pixelmusic.utils.AppReadinessSignal.awaitReady()
            // Mode, date and announcements come from the website admin page; fetch the
            // latest once per app start (the saved copy is only an offline fallback).
            birthdaySurpriseViewModel.refreshSiteConfig()
            if (birthdaySurpriseViewModel.consumeScheduledShow(today, ignoreShownToday = testDate != null)) {
                showBirthdaySurprise = true
            }
            // New announcements no longer pop up at launch: refreshSiteConfig() above updates the
            // unread dot on the announcements button, and opening that page marks them read.
            // A new unread one is also posted as a notification (which badges the app icon).
            com.unshoo.pixelmusic.data.announcement.AnnouncementCheckWorker.runNow(this@MainActivity)
        }
        val pendingAnnouncement by birthdaySurpriseViewModel.pendingAnnouncement.collectAsStateWithLifecycle()
        val announcementsInboxOpen by birthdaySurpriseViewModel.inboxOpen.collectAsStateWithLifecycle()
        val birthdaySiteConfig by birthdaySurpriseViewModel.siteConfig.collectAsStateWithLifecycle()
        val announcementsReadAt by birthdaySurpriseViewModel.announcementsReadAt.collectAsStateWithLifecycle()
        // Read position when the What's new page opened, so items stay marked "New" while it's open.
        val inboxReadAtSnapshot = remember(announcementsInboxOpen) { announcementsReadAt }
        LaunchedEffect(announcementsInboxOpen) {
            if (announcementsInboxOpen) birthdaySurpriseViewModel.refreshInbox()
        }

        LaunchedEffect(userPreferencesRepository) {
            com.unshoo.pixelmusic.utils.AppReadinessSignal.awaitReady()
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                userPreferencesRepository.clearDeprecatedPlayerSheetPreference()
            }
        }

        val navBarFrostedBlurPreference by com.unshoo.pixelmusic.presentation.components.rememberBooleanPreference(
            context = context,
            key = com.unshoo.pixelmusic.presentation.components.UiEffectPreferenceKeys.NAV_BAR_FROSTED_BLUR,
            default = false
        )
        val showScrollbar by userPreferencesRepository.showScrollbarFlow.collectAsStateWithLifecycle(initialValue = true)
        val seekerStyle by userPreferencesRepository.seekerStyleFlow.collectAsStateWithLifecycle(
            initialValue = com.unshoo.pixelmusic.data.preferences.SeekerStyle.WAVY
        )
        val seekerAnimationEnabled by userPreferencesRepository.seekerAnimationEnabledFlow.collectAsStateWithLifecycle(initialValue = false)
        val seekerAnimationDurationMs by userPreferencesRepository.seekerAnimationDurationMsFlow.collectAsStateWithLifecycle(
            initialValue = com.unshoo.pixelmusic.data.preferences.DEFAULT_SEEKER_ANIMATION_DURATION_MS
        )
        val navBarFrostedBlur = !performanceModeEnabled && useBlurEffects && navBarFrostedBlurPreference
        val feedColors by userPreferencesRepository.feedColors.collectAsStateWithLifecycle(initialValue = null)
        val inlineDockMorphSource = remember { com.unshoo.pixelmusic.presentation.components.player.InlineDockMorphSource() }
        val mainBackdropSource = com.unshoo.pixelmusic.presentation.components.rememberBackdropSource()

        CompositionLocalProvider(
            com.unshoo.pixelmusic.presentation.components.LocalFeedColors provides feedColors,
            LocalAppHapticsConfig provides appHapticsConfig,
            LocalHapticFeedback provides scopedHapticFeedback,
            com.unshoo.pixelmusic.presentation.components.LocalBackdropSource provides mainBackdropSource,
            com.unshoo.pixelmusic.presentation.components.player.LocalInlineDockMorphSource provides inlineDockMorphSource,
            com.unshoo.pixelmusic.presentation.components.LocalAppWindowLayout provides windowLayout,
            com.unshoo.pixelmusic.presentation.components.LocalShowScrollbar provides showScrollbar,
            com.unshoo.pixelmusic.presentation.components.LocalSeekerAnimationConfig provides
                com.unshoo.pixelmusic.presentation.components.SeekerAnimationConfig(
                    enabled = seekerAnimationEnabled,
                    durationMs = seekerAnimationDurationMs,
                    style = seekerStyle,
                )
        ) {
            AppSidebarDrawer(
                drawerState = drawerState,
                selectedRoute = currentRoute ?: Screen.Home.route,
                onDestinationSelected = { destination ->
                    scope.launch { drawerState.close() }
                    when (destination) {
                        DrawerDestination.Home -> navController.navigateSafely(Screen.Home.route) {
                            popUpTo(Screen.Home.route) { inclusive = true }
                        }
                        DrawerDestination.Equalizer -> navController.navigateSafely(Screen.Equalizer.route)
                        DrawerDestination.Settings -> navController.navigateSafely(Screen.Settings.route)
                        DrawerDestination.Telegram -> {
                            val intent = Intent(this@MainActivity, com.unshoo.pixelmusic.presentation.telegram.auth.TelegramLoginActivity::class.java)
                            startActivity(intent)
                        }
                    }
                }
        ) {

                Scaffold(
                modifier = Modifier.fillMaxSize(),
                // The root Surface already paints the background; painting it again here
                // doubled full-screen overdraw on every frame (very costly on low-end GPUs).
                containerColor = androidx.compose.ui.graphics.Color.Transparent,
                bottomBar = {
                    if (shouldRenderNavigationBar && !useNavigationRail) {
                        // BUGFIX (was: collected the full PlayerUiState
                        // data class to read one Boolean field):
                        // PlayerUiState is a 50-field data class. Even
                        // though it's @Immutable, every time any field
                        // changes Compose creates a new instance and the
                        // bottomBar lambda re-evaluates — including the
                        // expensive bottom-bar shape & graphicsLayer
                        // blocks below. We subscribe only to the single
                        // Boolean field we actually need.
                        val isPreparing by remember {
                            playerViewModel.playerUiState
                                .map { it.preparingSongId != null }
                                .distinctUntilChanged()
                        }.collectAsStateWithLifecycle(initialValue = false)
                        val currentSongId by remember {
                            playerViewModel.stablePlayerState
                                .map { it.currentSong?.id }
                                .distinctUntilChanged()
                        }.collectAsStateWithLifecycle(initialValue = null)
                        val showPlayerContentArea = (currentSongId != null || isPreparing) && !isUndoBarVisibleForNavBar
                        val navBarElevation = if (com.unshoo.pixelmusic.ui.theme.LocalPixelMusicDarkTheme.current) {
                            0.dp
                        } else {
                            com.unshoo.pixelmusic.ui.theme.rememberMinimalShadow(
                                com.unshoo.pixelmusic.ui.theme.MinimalShadows.Floating
                            )
                        }

                        val animatedNavBarCornerRadius by animateDpAsState(
                            targetValue = navBarCornerRadius.dp,
                            animationSpec = tween(400),
                            label = "NavBarCornerRadius"
                        )

                        val animatedDefaultTopCornerRadius by animateDpAsState(
                            targetValue = if (showPlayerContentArea && !isMiniPlayerDismissing) 10.dp else navBarCornerRadius.dp,
                            animationSpec = tween(400),
                            label = "NavBarDefaultTopCornerRadius"
                        )

                        // Read playerContentExpansionFraction directly inside the shape outline
                        // and graphicsLayer phases so dragging the player sheet never recomposes
                        // the bottom bar or its navigation items.
                        val actualShape = remember(
                            navBarStyle,
                            showPlayerContentArea,
                            isMiniPlayerDismissing,
                            navBarCornerRadius,
                            animatedNavBarCornerRadius,
                            animatedDefaultTopCornerRadius,
                            playerViewModel
                        ) {
                            DynamicSmoothCornerShape(
                                topRadiusProvider = {
                                    when {
                                        navBarStyle == NavBarStyle.DEFAULT -> animatedDefaultTopCornerRadius
                                        navBarStyle == NavBarStyle.FULL_WIDTH -> {
                                            val frac = (playerViewModel.playerContentExpansionFraction.value.coerceIn(0f, 1f) * 100f).toInt() / 100f
                                            lerp(navBarCornerRadius.dp, 26.dp, frac)
                                        }
                                        showPlayerContentArea -> {
                                            val frac = (playerViewModel.playerContentExpansionFraction.value.coerceIn(0f, 1f) * 100f).toInt() / 100f
                                            if (frac < 0.2f) {
                                                lerp(navBarCornerRadius.dp, 26.dp, (frac / 0.2f).coerceIn(0f, 1f))
                                            } else {
                                                26.dp
                                            }
                                        }
                                        else -> navBarCornerRadius.dp
                                    }
                                },
                                bottomRadiusProvider = {
                                    if (navBarStyle == NavBarStyle.FULL_WIDTH) 0.dp else animatedNavBarCornerRadius
                                }
                            )
                        }

                        var componentHeightPx by remember { mutableStateOf(0) }
                        val density = LocalDensity.current
                        val shadowOverflowPx = remember(navBarElevation, density) {
                            with(density) { (navBarElevation * 8).toPx() }
                        }
                        val bottomBarPaddingPx = remember(bottomBarPadding, density) {
                            with(density) { bottomBarPadding.toPx() }
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                // Keep a constant slot height while the bar slides in/out via
                                // graphicsLayer translationY so Scaffold + AppNavigation do not
                                // re-measure and relayout on every animation frame.
                                .height(navBarOccupiedHeight)
                                .clipToBounds()
                        ) {
                            val onSearchIconDoubleTap = remember(playerViewModel) {
                                { playerViewModel.onSearchNavIconDoubleTapped() }
                            }

                            val navBarContainerModifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .padding(bottom = bottomBarPadding)
                                .onSizeChanged { componentHeightPx = it.height }
                                .graphicsLayer {
                                    val expansionHideFraction = if (showPlayerContentArea) {
                                        playerViewModel.playerContentExpansionFraction.value.coerceIn(0f, 1f)
                                    } else {
                                        0f
                                    }
                                    val visibilityHideFraction = (1f - navBarVisibilityProgressState.value).coerceIn(0f, 1f)
                                    val hideFraction = maxOf(expansionHideFraction, visibilityHideFraction)
                                    translationY = (componentHeightPx + shadowOverflowPx + bottomBarPaddingPx) * hideFraction
                                    alpha = 1f
                                }
                                .height(navBarHeight)
                                .padding(horizontal = horizontalPadding)

                            val navBarContent: @Composable () -> Unit = {
                                val dockedSong = inlinePlayerState.currentSong
                                val dockedMiniContent: (@Composable () -> Unit)? =
                                    if (isInlineMiniPlayerActive && dockedSong != null) {
                                        {
                                            val isPreparingInline = inlinePreparingSongId != null &&
                                                inlinePreparingSongId == dockedSong.id
                                            com.unshoo.pixelmusic.presentation.components.InlineDockMiniPlayer(
                                                song = dockedSong,
                                                isPlaying = inlinePlayerState.isPlaying,
                                                containerColor = inlineScheme.primaryContainer,
                                                onPrimaryContainerColor = inlineScheme.onPrimaryContainer,
                                                primaryColor = inlineScheme.primary,
                                                onPrimaryColor = inlineScheme.onPrimary,
                                                onExpand = { playerViewModel.expandPlayerSheet() },
                                                onPrevious = { playerViewModel.previousSong() },
                                                onPlayPause = { playerViewModel.playPause() },
                                                onNext = { playerViewModel.nextSong() },
                                                isBuffering = inlinePlayerState.isBuffering,
                                                isPreparingPlayback = isPreparingInline,
                                                isCastConnecting = inlineIsCastConnecting,
                                                frostedBlur = navBarFrostedBlur,
                                                compactMode = navBarCompactMode,
                                                albumColorScheme = inlineSheetTheme.albumColorScheme,
                                                isDarkTheme = isDarkUi,
                                                useMiniPlayerBlur = isMiniPlayerBlurActive,
                                                morphSource = inlineDockMorphSource,
                                                shouldCaptureMorphBounds = {
                                                    expressiveCollapseProgressState.value >= 0.95f &&
                                                        playerViewModel.playerContentExpansionFraction.value <= 0.004f
                                                },
                                            )
                                        }
                                    } else null
                                PlayerInternalNavigationBar(
                                    navController = navController,
                                    navItems = commonNavItems,
                                    currentRoute = currentRoute,
                                    navBarStyle = navBarStyle,
                                    compactMode = navBarCompactMode,
                                    bottomBarPadding = bottomBarPadding,
                                    frostedBlur = navBarFrostedBlur,
                                    collapseProgressProvider = expressiveCollapseProvider,
                                    expansionFractionProvider = { playerViewModel.playerContentExpansionFraction.value },
                                    onCollapsedPillTap = {
                                        isExpressiveNavScrolledDown = false
                                        expressiveScrollAccumulator[0] = 0f
                                    },
                                    inlineMiniPlayer = dockedMiniContent,
                                    onSearchIconDoubleTap = onSearchIconDoubleTap,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }

                            val isFloatingPill = navBarStyle == NavBarStyle.FLOATING_PILL
                            if (isFloatingPill) {
                                // Floating pill draws its own containers without parent surface
                                Box(modifier = navBarContainerModifier) {
                                    navBarContent()
                                }
                            } else {
                                Surface(
                                    modifier = navBarContainerModifier,
                                    color = if (navBarFrostedBlur) androidx.compose.ui.graphics.Color.Transparent else NavigationBarDefaults.containerColor,
                                    shape = actualShape,
                                    shadowElevation = if (navBarFrostedBlur) 0.dp else navBarElevation
                                ) {
                                    if (navBarFrostedBlur) {
                                        // Frosted glass: blurred backdrop + dynamic tint behind the items.
                                        Box(
                                            modifier = with(com.unshoo.pixelmusic.presentation.components.PixelGlass) {
                                                Modifier.fillMaxSize().navGlass(mainBackdropSource)
                                            }
                                        )
                                    }
                                    navBarContent()
                                }
                            }
                        }
                    }
                }
                ) { innerPadding ->
                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val density = LocalDensity.current
                        val containerHeight = this.maxHeight
                        val screenHeightPx = remember(containerHeight, density) {
                            with(density) { containerHeight.toPx() }
                        }

                        val showPlayerContentInitially by remember {
                            kotlinx.coroutines.flow.combine(
                                playerViewModel.stablePlayerState.map { it.currentSong?.id != null },
                                playerViewModel.playerUiState.map { it.preparingSongId != null },
                                playerViewModel.playerUiState.map { it.showDismissUndoBar }
                            ) { hasSong, isPreparing, isUndoBarVisible ->
                                (hasSong || isPreparing) && !isUndoBarVisible
                            }.distinctUntilChanged()
                        }.collectAsStateWithLifecycle(initialValue = false)

                        // BUGFIX (was: with(density) { … toPx() } on every
                        // recomposition): the previous code called toPx()
                        // for MiniPlayerHeight, MiniPlayerBottomSpacer and
                        // bottomMargin on every recomposition of the inner
                        // BoxWithConstraints lambda. Since the lambda
                        // re-runs whenever any observed State changes
                        // (playerUiState emits frequently during playback),
                        // that's 3-4 dp-to-px conversions per frame for
                        // values that never change at runtime. Memoize
                        // them keyed on the only inputs that affect them.
                        val miniPlayerH = remember(density) { with(density) { MiniPlayerHeight.toPx() } }
                        val totalSheetHeightWhenContentCollapsedPx =
                            if (showPlayerContentInitially && !shouldHideMiniPlayer) miniPlayerH else 0f

                        val bottomMargin = miniPlayerBottomMargin

                        val spacerPx = remember(density) { with(density) { MiniPlayerBottomSpacer.toPx() } }
                        val bottomMarginPx = remember(density, bottomMargin) {
                            with(density) { bottomMargin.toPx() }
                        }
                        val sheetCollapsedTargetY = remember(
                            screenHeightPx,
                            totalSheetHeightWhenContentCollapsedPx,
                            bottomMarginPx,
                            spacerPx
                        ) {
                            calculatePlayerSheetCollapsedTargetY(
                                containerHeightPx = screenHeightPx,
                                collapsedContentHeightPx = totalSheetHeightWhenContentCollapsedPx,
                                bottomMarginPx = bottomMarginPx,
                                bottomSpacerPx = spacerPx
                            )
                        }

                        // Reused across frames: see QuantizedBlurEffectCache.
                        // A fresh blur RenderEffect per frame re-blurs the
                        // entire navigation layer every frame and misses
                        // the 8.3 ms budget at 120 Hz.
                        val expansionBlurCache = remember {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                QuantizedBlurEffectCache()
                            } else null
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .nestedScroll(expressiveNavScrollConnection)
                                .graphicsLayer {
                                    renderEffect = if (
                                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                                        isPlayerExpansionBlurActive && showPlayerContentInitially &&
                                        !shouldHideMiniPlayer && !isMiniPlayerDismissing
                                    ) {
                                        val frac = playerViewModel.playerContentExpansionFraction.value
                                        if (frac <= 0.28f) {
                                            null
                                        } else {
                                            // Gentle, evenly spaced 0..8 dp ramp that clears early on close
                                            // and caps full-screen RenderEffect rebuilds for silky open/close.
                                            val normalized = ((frac - 0.28f) / 0.72f).coerceIn(0f, 1f)
                                            val radiusPx = (normalized * 8.dp.toPx()).coerceAtLeast(0f)
                                            expansionBlurCache?.effectFor(radiusPx)
                                        }
                                    } else {
                                        if (expansionBlurCache != null && expansionBlurCache.radiusPx != -1f) {
                                            expansionBlurCache.effectFor(0f)
                                        }
                                        null
                                    }
                                }
                                .then(
                                    // Landscape: keep screens clear of the camera cutout and a
                                    // side-mounted 3-button bar. Portrait has no horizontal insets.
                                    if (windowLayout.isLandscape) {
                                        Modifier
                                            .background(MaterialTheme.colorScheme.background)
                                            .windowInsetsPadding(landscapeHorizontalInsets)
                                    } else {
                                        Modifier
                                    }
                                )
                        ) {
                            // Capture ONLY the crisp scrolling content (before the bottom smoke overlay)
                            // so frosted glass controls blur real album art instead of solid black smoke.
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .then(
                                        with(com.unshoo.pixelmusic.presentation.components.PixelGlass) {
                                            Modifier.navGlassSource(mainBackdropSource, navBarFrostedBlur)
                                        }
                                    )
                            ) {
                                AppNavigation(
                                    playerViewModel = playerViewModel,
                                    navController = navController,
                                    paddingValues = innerPadding,
                                    userPreferencesRepository = userPreferencesRepository,
                                    onSearchBarActiveChange = { isSearchBarActive = it },
                                    onOpenSidebar = { scope.launch { drawerState.open() } }
                                )
                            }

                            if (useNavigationRail && shouldRenderNavigationBar) {
                                val onRailSearchDoubleTap = remember(playerViewModel) {
                                    { playerViewModel.onSearchNavIconDoubleTapped() }
                                }
                                com.unshoo.pixelmusic.presentation.components.AppNavigationRail(
                                    navController = navController,
                                    navItems = commonNavItems,
                                    currentRoute = currentRoute,
                                    onSearchIconDoubleTap = onRailSearchDoubleTap,
                                    modifier = Modifier
                                        .align(Alignment.CenterStart)
                                        .windowInsetsPadding(
                                            WindowInsets.systemBars.only(WindowInsetsSides.Vertical)
                                        )
                                        .graphicsLayer {
                                            val progress = navBarVisibilityProgressState.value
                                            val hidden = 1f - progress
                                            translationX = -size.width * hidden
                                            alpha = progress
                                        }
                                )
                            }

                            // Smoke overlay directly above scrolling content, fading up from navbar
                            if (shouldRenderNavigationBar && !useNavigationRail) {
                                // Floating pill sits above the content, so give it a taller,
                                // softer edge-to-edge fade under and around it.
                                val smokeHeight = remember(navBarOccupiedHeight, systemNavBarInset, navBarStyle) {
                                    navBarOccupiedHeight + if (navBarStyle == NavBarStyle.FLOATING_PILL) 64.dp else 36.dp
                                }
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .fillMaxWidth()
                                        .height(smokeHeight)
                                        .graphicsLayer {
                                            alpha = navBarVisibilityProgressState.value
                                        }
                                        .bottomNavigationSmokeBackground(brush = smokeBrush)
                                )
                            }
                        }

                        // BUGFIX (recompose storm — read .value off a StateFlow):
                        // `derivedStateOf { someFlow.value > x }` is a known
                        // Compose anti-pattern — it reads the latest value at
                        // composition time but doesn't subscribe to the StateFlow,
                        // so the derived state never re-evaluates on its own.
                        // The fallback here was that the *outer* composition
                        // would re-evaluate (because `playerUiState` changes
                        // frequently), and then re-derive the value. That works
                        // but means every player state tick re-evaluates the
                        // entire content lambda. Use the StateFlow as a
                        // `State<Float>` directly with `collectAsStateWithLifecycle`.
                        val isMiniPlayerDismissingForOverlay by playerViewModel.isMiniPlayerDismissing.collectAsStateWithLifecycle()
                        // (Removed an unused read of playerContentExpansionFraction.value here: reading
                        // it in composition recomposed this whole block on every animation frame.)
                        val dismissUndoBarSlice by remember {
                            playerViewModel.playerUiState
                                .map { state ->
                                    DismissUndoBarSlice(
                                        isVisible = state.showDismissUndoBar,
                                        durationMillis = state.undoBarVisibleDuration
                                    )
                                }
                                .distinctUntilChanged()
                        }.collectAsStateWithLifecycle(initialValue = DismissUndoBarSlice())
                        val isExpandedOrExpanding by remember(shouldHideMiniPlayer) {
                            derivedStateOf {
                                !shouldHideMiniPlayer && !dismissUndoBarSlice.isVisible &&
                                    !isMiniPlayerDismissingForOverlay &&
                                    showPlayerContentInitially &&
                                    playerViewModel.playerContentExpansionFraction.value > 0.01f
                            }
                        }

                        if (isExpandedOrExpanding) {
                            val scrimColor = MaterialTheme.colorScheme.surfaceContainerLowest
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    // Drawn with per-draw alpha instead of a layer alpha: a full-screen
                                    // layer with alpha < 1 forced an offscreen copy of the whole screen
                                    // on every frame while the player was open. Same look, no layer.
                                    .drawBehind {
                                        drawRect(
                                            color = scrimColor,
                                            alpha = (playerViewModel.playerContentExpansionFraction.value * 0.6f).coerceIn(0f, 0.6f)
                                        )
                                    }
                                    .pointerInput(Unit) {
                                        detectTapGestures {
                                            playerViewModel.collapsePlayerSheet()
                                        }
                                    }
                            )
                        }

                        // Landscape: the mini player floats at the bottom end with a fixed width
                        // instead of spanning the whole (very wide) window.
                        val layoutDirection = androidx.compose.ui.platform.LocalLayoutDirection.current
                        val safeStart = landscapeHorizontalInsets.asPaddingValues().calculateStartPadding(layoutDirection)
                        val safeEnd = landscapeHorizontalInsets.asPaddingValues().calculateEndPadding(layoutDirection)
                        val landscapeMiniPadding: Pair<androidx.compose.ui.unit.Dp, androidx.compose.ui.unit.Dp>? =
                            if (useNavigationRail) {
                                val endPad = safeEnd + 16.dp
                                val available = this.maxWidth - safeStart -
                                    com.unshoo.pixelmusic.presentation.components.NavigationRailWidth - endPad
                                val miniWidth = minOf(
                                    com.unshoo.pixelmusic.presentation.components.LandscapeMiniPlayerMaxWidth,
                                    available
                                ).coerceAtLeast(0.dp)
                                (this.maxWidth - endPad - miniWidth) to endPad
                            } else {
                                null
                            }

                        val showSmartMixFab = currentRoute != Screen.Search.route &&
                            !showBirthdaySurprise && !showPlayStoreAnnouncement && !announcementsInboxOpen &&
                            pendingAnnouncement == null && shouldRenderNavigationBar
                        val isMiniPlayerVisibleOnHome = showPlayerContentInitially && !shouldHideMiniPlayer
                        val fabLiftBasePx = remember(density) {
                            with(density) { (MiniPlayerHeight + MiniPlayerBottomSpacer).toPx() }
                        }
                        val fabBaseBottom = (if (useNavigationRail) miniPlayerBottomMargin
                            else innerPadding.calculateBottomPadding()) + 12.dp
                        val fabEndPadding = when {
                            useNavigationRail -> safeEnd + 16.dp
                            navBarStyle == NavBarStyle.FLOATING_PILL -> {
                                // Align SmartMix (56.dp) center X with the Search button (64.dp / 50.dp).
                                val searchButtonSize = if (navBarCompactMode) 50.dp else 64.dp
                                (horizontalPadding + (searchButtonSize - 56.dp) / 2).coerceAtLeast(0.dp)
                            }
                            else -> horizontalPadding + 16.dp
                        }
                        val offlineSmartMixViewModel: com.unshoo.pixelmusic.presentation.viewmodel.OfflineSmartMixViewModel =
                            androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel()
                        AnimatedVisibility(
                            visible = showSmartMixFab,
                            enter = fadeIn(animationSpec = tween(180)) + scaleIn(initialScale = 0.85f, animationSpec = tween(180)),
                            exit = fadeOut(animationSpec = tween(140)) + androidx.compose.animation.scaleOut(targetScale = 0.85f, animationSpec = tween(140)),
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(end = fabEndPadding, bottom = fabBaseBottom)
                                .offset {
                                    val liftPx = when {
                                        dismissUndoBarSlice.isVisible -> fabLiftBasePx
                                        isMiniPlayerVisibleOnHome -> fabLiftBasePx * (1f - inlineDockProgressProvider())
                                        else -> 0f
                                    }
                                    androidx.compose.ui.unit.IntOffset(0, -kotlin.math.round(liftPx).toInt())
                                }
                                .graphicsLayer {
                                    val expansion = if (isMiniPlayerVisibleOnHome) {
                                        playerViewModel.playerContentExpansionFraction.value.coerceIn(0f, 1f)
                                    } else 0f
                                    val vis = navBarVisibilityProgressState.value.coerceIn(0f, 1f)
                                    val shown = (1f - expansion) * vis
                                    alpha = shown
                                    scaleX = 0.85f + 0.15f * shown
                                    scaleY = 0.85f + 0.15f * shown
                                }
                        ) {
                            com.unshoo.pixelmusic.presentation.components.SmartMixFloatingButton(
                                onClick = {
                                    if (!isExpandedOrExpanding) {
                                        offlineSmartMixViewModel.open(
                                            com.unshoo.pixelmusic.presentation.viewmodel.SmartMixTarget.Library
                                        )
                                    }
                                }
                            )
                        }

                        UnifiedPlayerSheetV2(
                            playerViewModel = playerViewModel,
                            sheetCollapsedTargetY = sheetCollapsedTargetY,
                            collapsedStateHorizontalPadding = horizontalPadding,
                            collapsedStartPaddingOverride = landscapeMiniPadding?.first,
                            collapsedEndPaddingOverride = landscapeMiniPadding?.second,
                            hideMiniPlayer = shouldHideMiniPlayer,
                            containerHeight = containerHeight,
                            navController = navController,
                            isNavBarHidden = isNavBarEffectivelyHidden || useNavigationRail,
                            inlineDockProgressProvider = inlineDockProgressProvider,
                            isInlineDockActive = isInlineMiniPlayerActive && shouldCollapseExpressiveNav,
                        )

                        val onUndoDismissPlaylist = remember(playerViewModel) {
                            { playerViewModel.undoDismissPlaylist() }
                        }
                        val onCloseDismissUndoBar = remember(playerViewModel) {
                            { playerViewModel.hideDismissUndoBar() }
                        }

                        AnimatedVisibility(
                            visible = dismissUndoBarSlice.isVisible,
                            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                            exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut(),
                            modifier = if (landscapeMiniPadding != null) {
                                Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(bottom = miniPlayerBottomMargin + MiniPlayerBottomSpacer)
                                    .padding(start = landscapeMiniPadding.first, end = landscapeMiniPadding.second)
                            } else {
                                Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(bottom = innerPadding.calculateBottomPadding() + MiniPlayerBottomSpacer)
                                    .padding(horizontal = horizontalPadding)
                            }
                        ) {
                            DismissUndoBar(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(MiniPlayerHeight)
                                    .padding(horizontal = 14.dp),
                                onUndo = onUndoDismissPlaylist,
                                onClose = onCloseDismissUndoBar,
                                durationMillis = dismissUndoBarSlice.durationMillis
                            )
                        }

                        if (showPlayStoreAnnouncement) {
                            PlayStoreAnnouncementDialog(
                                announcement = playStoreAnnouncement,
                                onDismiss = { showPlayStoreAnnouncement = false },
                                onOpenPlayStore = { url ->
                                    showPlayStoreAnnouncement = false
                                    openExternalUrl(url)
                                }
                            )
                        }

                        if (showBirthdaySurprise && !showPlayStoreAnnouncement) {
                            com.unshoo.pixelmusic.presentation.components.BirthdaySurpriseDialog(
                                onDismiss = { showBirthdaySurprise = false },
                                viewModel = birthdaySurpriseViewModel,
                            )
                        }

                        if (announcementsInboxOpen) {
                            val inboxTabs by birthdaySurpriseViewModel.inboxTabs.collectAsStateWithLifecycle()
                            val fromTeam by birthdaySurpriseViewModel.fromTeamNotification.collectAsStateWithLifecycle()
                            val musicUpdates by birthdaySurpriseViewModel.musicUpdates.collectAsStateWithLifecycle()
                            com.unshoo.pixelmusic.presentation.components.AnnouncementsInboxSheet(
                                music = musicUpdates,
                                visibleTabs = inboxTabs,
                                fromTeamNotification = fromTeam,
                                onSaveTabs = birthdaySurpriseViewModel::setInboxTabs,
                                onSongsRead = birthdaySurpriseViewModel::markSongsRead,
                                onTeamRead = birthdaySurpriseViewModel::markTeamRead,
                                onHideArtist = birthdaySurpriseViewModel::hideMusicArtist,
                                onOpenAlbum = { release ->
                                    val albumId = release.targetAlbumId ?: return@AnnouncementsInboxSheet
                                    birthdaySurpriseViewModel.closeInbox()
                                    navController.navigateSafely(Screen.AlbumDetail.createRoute(albumId))
                                },
                                onRelease = { release ->
                                    birthdaySurpriseViewModel.closeInbox()
                                    if (release.song) {
                                        val uri = android.net.Uri.parse("https://music.youtube.com/watch")
                                            .buildUpon().appendQueryParameter("v", release.id).build()
                                        playerViewModel.openYouTubeMusicLink(uri)
                                    } else {
                                        playerViewModel.openYouTubeMusicLink(
                                            android.net.Uri.parse("https://music.youtube.com/browse")
                                                .buildUpon().appendPath(release.id).build()
                                        )
                                    }
                                },
                                announcements = birthdaySiteConfig.announcements,
                                readAt = inboxReadAtSnapshot,
                                onDismiss = { birthdaySurpriseViewModel.closeInbox() },
                            )
                        }

                        val announcementToShow = pendingAnnouncement
                        if (announcementToShow != null && !showBirthdaySurprise && !showPlayStoreAnnouncement && !announcementsInboxOpen) {
                            com.unshoo.pixelmusic.presentation.components.AppAnnouncementDialog(
                                announcement = announcementToShow,
                                onDismiss = { birthdaySurpriseViewModel.dismissAnnouncement() },
                            )
                        }

                        com.unshoo.pixelmusic.presentation.components.SmartMixHost(
                            playerViewModel = playerViewModel,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = innerPadding.calculateBottomPadding() + MiniPlayerBottomSpacer + MiniPlayerHeight)
                        )
                    }
                }
            }
        }

        Trace.endSection()
    }


    @androidx.annotation.OptIn(UnstableApi::class)
    override fun onStart() {
        super.onStart()
        LogUtils.d(this, "onStart")
        playerViewModel.onMainActivityStart()

        // BUGFIX (was: empty lambda + directExecutor): the previous
        // addListener passed an empty lambda. The whole point of the
        // listener is to react to the future completing, but with no
        // action the call was dead weight, and directExecutor meant
        // the future completion ran inline on the binder thread — which
        // is fine, but the addListener call itself is unused and the
        // MediaController is only needed in onStop() (where it's
        // released). The PlayerViewModel connects its own controller
        // for runtime state. We drop the dead listener entirely.
    }


}

private class DynamicSmoothCornerShape(
    private val topRadiusProvider: () -> androidx.compose.ui.unit.Dp,
    private val bottomRadiusProvider: () -> androidx.compose.ui.unit.Dp
) : androidx.compose.ui.graphics.Shape {
    private var cachedTopRadius: androidx.compose.ui.unit.Dp = androidx.compose.ui.unit.Dp.Unspecified
    private var cachedBottomRadius: androidx.compose.ui.unit.Dp = androidx.compose.ui.unit.Dp.Unspecified
    private var cachedDelegate: androidx.compose.foundation.shape.RoundedCornerShape? = null

    override fun createOutline(
        size: androidx.compose.ui.geometry.Size,
        layoutDirection: androidx.compose.ui.unit.LayoutDirection,
        density: androidx.compose.ui.unit.Density
    ): androidx.compose.ui.graphics.Outline {
        val topRadius = topRadiusProvider()
        val bottomRadius = bottomRadiusProvider()
        val delegate = cachedDelegate?.takeIf {
            cachedTopRadius == topRadius && cachedBottomRadius == bottomRadius
        } ?: androidx.compose.foundation.shape.RoundedCornerShape(
            topStart = topRadius,
            topEnd = topRadius,
            bottomStart = bottomRadius,
            bottomEnd = bottomRadius
        ).also {
            cachedTopRadius = topRadius
            cachedBottomRadius = bottomRadius
            cachedDelegate = it
        }
        return delegate.createOutline(size, layoutDirection, density)
    }
}
