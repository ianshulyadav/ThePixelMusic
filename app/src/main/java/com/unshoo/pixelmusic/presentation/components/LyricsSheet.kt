package com.unshoo.pixelmusic.presentation.components

import com.unshoo.pixelmusic.utils.lyricsProviderUrl
import androidx.compose.foundation.gestures.ScrollScope
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.mutableLongStateOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import androidx.compose.runtime.Stable
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.animation.core.CubicBezierEasing
import android.widget.Toast
import com.unshoo.pixelmusic.data.model.Song
import com.unshoo.pixelmusic.data.model.Lyrics
import com.unshoo.pixelmusic.R
import androidx.activity.compose.BackHandler
import com.unshoo.pixelmusic.presentation.components.scoped.LyricsPredictiveBackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.ui.zIndex
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import com.unshoo.pixelmusic.presentation.components.SmartImage
import com.unshoo.pixelmusic.presentation.components.AutoScrollingText
import com.unshoo.pixelmusic.presentation.components.player.FullPlayerAtmosphereBackground
import com.unshoo.pixelmusic.presentation.components.blur.LyricsLineBlur
import racra.compose.smooth_corner_rect_library.AbsoluteSmoothCornerShape
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.util.lerp
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.lifecycle.compose.collectAsStateWithLifecycle

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.fadeOut
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateTo
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ClearAll
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.*
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.runtime.*
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier

import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.animation.core.Animatable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.consumePositionChange
import kotlinx.coroutines.launch
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import kotlinx.coroutines.delay
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

import com.unshoo.pixelmusic.data.model.SyncedLine
import com.unshoo.pixelmusic.data.model.SyncedWord
import com.unshoo.pixelmusic.data.repository.LyricsSearchResult
import com.unshoo.pixelmusic.presentation.screens.TabAnimation
import com.unshoo.pixelmusic.presentation.components.subcomps.FetchLyricsDialog
import com.unshoo.pixelmusic.presentation.components.subcomps.PlayerSeekBar
import com.unshoo.pixelmusic.presentation.viewmodel.LyricsSearchUiState
import com.unshoo.pixelmusic.presentation.viewmodel.StablePlayerState
import com.unshoo.pixelmusic.ui.theme.GoogleSansRounded
import com.unshoo.pixelmusic.utils.BubblesLine
import com.unshoo.pixelmusic.utils.ProviderText
import com.unshoo.pixelmusic.presentation.components.snapping.ExperimentalSnapperApi
import com.unshoo.pixelmusic.presentation.components.snapping.SnapperLayoutInfo
import com.unshoo.pixelmusic.presentation.components.snapping.rememberLazyListSnapperLayoutInfo
import com.unshoo.pixelmusic.presentation.components.snapping.rememberSnapperFlingBehavior
import com.unshoo.pixelmusic.utils.LyricsUtils
import com.unshoo.pixelmusic.presentation.components.subcomps.LyricsMoreBottomSheet
import android.content.BroadcastReceiver
import android.content.Intent
import android.content.IntentFilter
import androidx.compose.ui.platform.LocalView
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.unshoo.pixelmusic.data.preferences.dataStore

import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.text.style.TextGeometricTransform
import androidx.compose.ui.text.style.TextOverflow
import com.unshoo.pixelmusic.presentation.components.subcomps.PlayingEqIcon
import com.unshoo.pixelmusic.utils.MultiLangRomanizer

internal data class LyricsSheetColors(
    val container: Color,
    val content: Color,
    val controlContainer: Color,
    val controlContent: Color,
    val accent: Color,
    val accentContent: Color,
    val lyricHighlight: Color,
    val playPauseContainer: Color,
    val playPauseContent: Color,
    val syncButtonContainer: Color,
    val syncButtonContent: Color
)

internal fun lyricsSheetColors(colorScheme: ColorScheme): LyricsSheetColors {
    val container = colorScheme.primaryContainer
    val content = colorScheme.onPrimaryContainer
    val accent = colorScheme.primary
    val accentContent = colorScheme.onPrimary

    return LyricsSheetColors(
        container = container,
        content = content,
        controlContainer = colorScheme.surfaceContainerLowest,
        controlContent = colorScheme.onSurface,
        accent = accent,
        accentContent = accentContent,
        lyricHighlight = preferredContrastColor(
            background = container,
            preferred = accent,
            fallback = content
        ),
        playPauseContainer = colorScheme.tertiaryFixedDim,
        playPauseContent = colorScheme.onTertiaryFixed,
        syncButtonContainer = colorScheme.secondaryFixedDim,
        syncButtonContent = colorScheme.onSecondaryFixed
    )
}

private fun preferredContrastColor(
    background: Color,
    preferred: Color,
    fallback: Color,
    minContrastRatio: Double = 4.5
): Color {
    if (contrastRatio(preferred, background) >= minContrastRatio) return preferred
    if (contrastRatio(fallback, background) >= minContrastRatio) return fallback

    val blackContrast = contrastRatio(Color.Black, background)
    val whiteContrast = contrastRatio(Color.White, background)
    return if (blackContrast >= whiteContrast) Color.Black else Color.White
}

private fun contrastRatio(foreground: Color, background: Color): Double {
    val foregroundLuminance = foreground.relativeLuminance()
    val backgroundLuminance = background.relativeLuminance()
    val lighter = maxOf(foregroundLuminance, backgroundLuminance)
    val darker = minOf(foregroundLuminance, backgroundLuminance)
    return (lighter + 0.05) / (darker + 0.05)
}

private fun Color.relativeLuminance(): Double {
    val argb = encodedSrgbArgb()
    val red = linearizedChannel((argb shr 16) and 0xFF)
    val green = linearizedChannel((argb shr 8) and 0xFF)
    val blue = linearizedChannel(argb and 0xFF)
    return (0.2126 * red) + (0.7152 * green) + (0.0722 * blue)
}

private fun Color.encodedSrgbArgb(): Int = (value shr 32).toInt()

private fun linearizedChannel(channel: Int): Double {
    val value = channel / 255.0
    return if (value <= 0.03928) {
        value / 12.92
    } else {
        ((value + 0.055) / 1.055).pow(2.4)
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun LyricsSheet(
    stablePlayerStateFlow: StateFlow<StablePlayerState>,
    playbackPositionFlow: StateFlow<Long>,
    useBlurEffects: Boolean,
    lyricsSearchUiState: LyricsSearchUiState,
    resetLyricsForCurrentSong: () -> Unit,
    onSearchLyrics: (Boolean) -> Unit,
    onPickResult: (LyricsSearchResult) -> Unit,
    onManualSearch: (String, String?) -> Unit,
    onImportLyrics: () -> Unit,
    onDismissLyricsSearch: () -> Unit,
    lyricsSyncOffset: Int,
    onLyricsSyncOffsetChange: (Int) -> Unit,
    lyricsTextStyle: TextStyle,
    colorScheme: ColorScheme,
    onBackClick: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrev: () -> Unit,
    immersiveLyricsEnabled: Boolean,
    immersiveLyricsTimeout: Long,
    isImmersiveTemporarilyDisabled: Boolean,
    onSetImmersiveTemporarilyDisabled: (Boolean) -> Unit,
    onSaveLyricsToFile: (Song, Lyrics, Boolean) -> Unit,
    // BottomToggleRow Params
    isShuffleEnabled: Boolean,
    repeatMode: Int,
    isFavoriteProvider: () -> Boolean,
    onShuffleToggle: () -> Unit,
    onRepeatToggle: () -> Unit,
    onFavoriteToggle: () -> Unit,
    modifier: Modifier = Modifier,
    swipeThreshold: Dp = 100.dp,
    highlightZoneFraction: Float = 0.08f, // Reduced from 0.22 for less padding
    highlightOffsetDp: Dp = 32.dp,
    autoscrollAnimationSpec: AnimationSpec<Float>? = null // null = auto-detect from preference
) {
    // ─── Enter / Exit animation state ────────────────────────────────────────
    // Mirrors the player-sheet pattern: a plain Float in state drives graphicsLayer
    // at draw-phase (no recomposition per frame). 0f = fully visible, 1f = dismissed.
    var backProgress by remember { mutableFloatStateOf(1f) }

    // Draw-phase lambda provider — read only inside graphicsLayer so layout is never
    // re-triggered during the gesture (same technique as SheetVisualState).
    val backProgressProvider = rememberUpdatedState(backProgress)

    // Enter animation: slide up from +6 % height + fade in.
    LaunchedEffect(Unit) {
        val anim = Animatable(1f)
        anim.animateTo(
            targetValue = 0f,
            animationSpec = spring(
                stiffness = Spring.StiffnessMediumLow,
                dampingRatio = Spring.DampingRatioLowBouncy
            )
        ) { backProgress = value }
    }

    // Predictive-back (Android 13+) or plain back on older devices.
    LyricsPredictiveBackHandler(
        enabled = true,
        onProgressChanged = { backProgress = it },
        onBack = onBackClick
    )

    val stablePlayerState by stablePlayerStateFlow.collectAsStateWithLifecycle()
    val sheetColors = remember(colorScheme) { lyricsSheetColors(colorScheme) }
    val backgroundColor = sheetColors.controlContainer
    val onBackgroundColor = sheetColors.controlContent
    val containerColor = sheetColors.container
    val contentColor = sheetColors.content
    val accentColor = sheetColors.accent
    val onAccentColor = sheetColors.accentContent
    val lyricHighlightColor = sheetColors.lyricHighlight
    val playPauseColor = sheetColors.playPauseContainer
    val onPlayPauseColor = sheetColors.playPauseContent

    val isLoadingLyrics by remember(stablePlayerState) { derivedStateOf { stablePlayerState.isLoadingLyrics } }
    val lyrics by remember(stablePlayerState) { derivedStateOf { stablePlayerState.lyrics } }
    val isPlaying by remember(stablePlayerState) { derivedStateOf { stablePlayerState.isPlaying } }
    val currentSong by remember(stablePlayerState) { derivedStateOf { stablePlayerState.currentSong } }

    val hasTranslatedLyrics = remember(lyrics) {
        // Translated lyrics read same timestamp on the lrc, not possible in plain type lyrics
        lyrics?.synced?.any { !it.translation.isNullOrBlank() } == true
    }

    val hasRomanizedLyrics = remember(lyrics) {
        val hasSynced = lyrics?.synced?.any { !it.romanization.isNullOrBlank() } == true
        val hasPlain = lyrics?.plain?.any { line ->
            MultiLangRomanizer.isScriptThatNeedsRomanization(line)
        } == true
        hasSynced || hasPlain
    }

    val context = LocalContext.current

    // Read lyrics alignment preference internally from DataStore
    val lyricsAlignmentFlow = remember(context) {
        context.dataStore.data.map { it[stringPreferencesKey("lyrics_alignment")] ?: "left" }
    }
    val lyricsAlignment by lyricsAlignmentFlow.collectAsStateWithLifecycle(initialValue = "left")

    // Read lyrics translation preference internally from DataStore
    val showLyricsTranslationFlow = remember(context) {
        context.dataStore.data.map { it[booleanPreferencesKey("show_lyrics_translation")] ?: true }
    }
    val showLyricsTranslation by showLyricsTranslationFlow.collectAsStateWithLifecycle(initialValue = true)

    // Read lyrics romanization preference internally from DataStore
    val showLyricsRomanizationFlow = remember(context) {
        context.dataStore.data.map { it[booleanPreferencesKey("show_lyrics_romanization")] ?: true }
    }
    val showLyricsRomanization by showLyricsRomanizationFlow.collectAsStateWithLifecycle(initialValue = true)

    // Read animated lyrics preference internally from DataStore
    val useAnimatedLyricsFlow = remember(context) {
        context.dataStore.data.map { it[booleanPreferencesKey("use_animated_lyrics")] ?: false }
    }
    val animatedLyricsPreference by useAnimatedLyricsFlow.collectAsStateWithLifecycle(initialValue = false)

    val performanceModeEnabledFlow = remember(context) {
        context.dataStore.data.map { it[booleanPreferencesKey("performance_mode_enabled")] ?: false }
    }
    val performanceModeEnabledByPref by performanceModeEnabledFlow.collectAsStateWithLifecycle(initialValue = false)
    val performanceModeEnabled = performanceModeEnabledByPref || com.unshoo.pixelmusic.ui.theme.LocalPerformanceModeEnabled.current

    val useAnimatedLyrics = animatedLyricsPreference && !performanceModeEnabled

    val animatedLyricsBlurEnabledFlow = remember(context) {
        context.dataStore.data.map { it[booleanPreferencesKey("animated_lyrics_blur_enabled")] ?: true }
    }
    val animatedLyricsBlurEnabledRaw by animatedLyricsBlurEnabledFlow.collectAsStateWithLifecycle(initialValue = true)
    val canBlurLyrics = useBlurEffects && !performanceModeEnabled
    val animatedLyricsBlurEnabled = animatedLyricsBlurEnabledRaw && canBlurLyrics

    val animatedLyricsBlurStrengthFlow = remember(context) {
        context.dataStore.data.map { it[androidx.datastore.preferences.core.floatPreferencesKey("animated_lyrics_blur_strength")] ?: 2.5f }
    }
    val animatedLyricsBlurStrength by animatedLyricsBlurStrengthFlow.collectAsStateWithLifecycle(initialValue = 2.5f)

    val isLyricsBlurActiveFlow = remember(context) {
        context.dataStore.data.map { it[booleanPreferencesKey("lyrics_screen_blur_enabled")]
            ?: !com.unshoo.pixelmusic.utils.DevicePerformanceUtils.isLowEndDevice(context) }
    }
    val isLyricsBlurActiveRaw by isLyricsBlurActiveFlow.collectAsStateWithLifecycle(initialValue = false)
    val isLyricsBlurActive = isLyricsBlurActiveRaw && canBlurLyrics

    // Read keep-screen-on preference from DataStore
    val keepScreenOnFlow = remember(context) {
        context.dataStore.data.map { it[booleanPreferencesKey("keep_screen_on_lyrics")] ?: false }
    }
    var keepScreenOn by remember { mutableStateOf(false) }
    // Sync DataStore → local state
    LaunchedEffect(Unit) {
        keepScreenOnFlow.collect { keepScreenOn = it }
    }
    val coroutineScope = rememberCoroutineScope()

    // Apply FLAG_KEEP_SCREEN_ON via the window when enabled
    val view = LocalView.current
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current

    DisposableEffect(keepScreenOn, lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_STOP && keepScreenOn) {
                keepScreenOn = false
                coroutineScope.launch {
                    context.dataStore.edit { prefs ->
                        prefs[booleanPreferencesKey("keep_screen_on_lyrics")] = false
                    }
                }
            }
        }

        if (keepScreenOn) {
            view.keepScreenOn = true
        }

        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            view.keepScreenOn = false
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    DisposableEffect(keepScreenOn, lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_STOP && keepScreenOn) {
                keepScreenOn = false
                coroutineScope.launch {
                    context.dataStore.edit { prefs ->
                        prefs[booleanPreferencesKey("keep_screen_on_lyrics")] = false
                    }
                }
            }
        }
        
        if (keepScreenOn) {
            view.keepScreenOn = true
        }

        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            view.keepScreenOn = false
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val resolvedAutoscrollSpec = autoscrollAnimationSpec ?: if (useAnimatedLyrics) {
        spring(
            stiffness = Spring.StiffnessMediumLow,
            dampingRatio = Spring.DampingRatioLowBouncy
        )
    } else {
        tween(durationMillis = 450, easing = FastOutSlowInEasing)
    }

    var showFetchLyricsDialog by remember { mutableStateOf(false) }
    // Flag to prevent dialog from showing briefly after reset
    var wasResetTriggered by remember { mutableStateOf(false) }
    // Save lyrics dialog state
    var showSaveLyricsDialog by remember { mutableStateOf(false) }
    var showSyncControls by remember { mutableStateOf(false) }
    var previewSeekPositionMs by remember(currentSong?.id) { mutableStateOf<Long?>(null) }

    var showSyncedLyrics by remember(lyrics) {
        mutableStateOf(
            when {
                !lyrics?.synced.isNullOrEmpty() -> true
                !lyrics?.plain.isNullOrEmpty() -> false
                else -> null
            }
        )
    }

    val hasSyncedLyrics = remember(lyrics) {
        !lyrics?.synced.isNullOrEmpty()
    }

    // Immersive Mode State
    var immersiveMode by remember { mutableStateOf(false) }
    var lastInteractionTime by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var showMoreSheet by remember { mutableStateOf(false) }
    val moreSheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true
    )

    // Swipe Gesture State
    val hapticFeedback = LocalHapticFeedback.current
    var dragOffset by remember { mutableFloatStateOf(0f) }
    var isSwipeActive by remember { mutableStateOf(false) }
    var hasTriggeredAction by remember { mutableStateOf(false) }
    val swipeThresholdPx = with(LocalDensity.current) { swipeThreshold.toPx() }
    val overlayTranslation = remember { Animatable(0f) }
    val swipeProgress = remember { Animatable(0f) }

    // Reset keep-screen-on when the physical screen goes off (power button / OEM sleep gesture).
    // ACTION_SCREEN_OFF is a guaranteed platform broadcast; no OEM can suppress it.
    DisposableEffect(Unit) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: android.content.Context, intent: Intent) {
                if (intent.action == Intent.ACTION_SCREEN_OFF) {
                    keepScreenOn = false
                    coroutineScope.launch {
                        context.dataStore.edit { prefs ->
                            prefs[booleanPreferencesKey("keep_screen_on_lyrics")] = false
                        }
                    }
                }
            }
        }
        context.registerReceiver(receiver, IntentFilter(Intent.ACTION_SCREEN_OFF))
        onDispose { context.unregisterReceiver(receiver) }
    }

    // Auto-hide controls logic
    LaunchedEffect(immersiveLyricsEnabled, lastInteractionTime, showSyncedLyrics, isImmersiveTemporarilyDisabled) {
        if (immersiveLyricsEnabled && showSyncedLyrics == true && !isImmersiveTemporarilyDisabled) {
            delay(immersiveLyricsTimeout)
            immersiveMode = true
        } else {
            immersiveMode = false
        }
    }

    // Font Scaling
    val fontScale by animateFloatAsState(
        targetValue = if (immersiveMode) 1.4f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessLow),
        label = "fontScale"
    )
    
    val lyricsTextScaleFlow = remember(context) {
        context.dataStore.data.map { it[androidx.datastore.preferences.core.floatPreferencesKey("lyrics_text_scale")] ?: 1f }
    }
    val lyricsTextScale by lyricsTextScaleFlow.collectAsStateWithLifecycle(initialValue = 1f)
    val scaledTextStyle = lyricsTextStyle.copy(
        fontSize = lyricsTextStyle.fontSize * fontScale * lyricsTextScale,
        lineHeight = lyricsTextStyle.lineHeight * fontScale * lyricsTextScale
    )

    fun resetImmersiveTimer() {
        lastInteractionTime = System.currentTimeMillis()
        immersiveMode = false
    }

    LaunchedEffect(currentSong, lyrics, isLoadingLyrics) {
        if (currentSong != null && lyrics == null && !isLoadingLyrics) {
            // Only show dialog if reset was not just triggered
            if (!wasResetTriggered) {
                showFetchLyricsDialog = true
            }
        } else if (lyrics != null || isLoadingLyrics) {
            showFetchLyricsDialog = false
            wasResetTriggered = false // Reset the flag when lyrics are loaded
        }
    }

    if (showFetchLyricsDialog) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = MaterialTheme.typography,
            shapes = MaterialTheme.shapes
        ) {
            FetchLyricsDialog(
                uiState = lyricsSearchUiState,
                currentSong = currentSong,
                onConfirm = onSearchLyrics,
                onPickResult = onPickResult,
                onManualSearch = onManualSearch,
                onDismiss = {
                    showFetchLyricsDialog = false
                    onDismissLyricsSearch()
                    if (lyrics == null && !isLoadingLyrics) {
                        onBackClick()
                    }
                },
                onImport = onImportLyrics
            )
        }
    }

    // Save Lyrics Dialog
    if (showSaveLyricsDialog && lyrics != null && currentSong != null) {
        val hasSynced = !lyrics?.synced.isNullOrEmpty()
        val hasPlain = !lyrics?.plain.isNullOrEmpty()
        
        AlertDialog(
            onDismissRequest = { showSaveLyricsDialog = false },
            title = { Text(stringResource(R.string.save_lyrics_dialog_title)) },
            text = {
                Column {
                    Text(stringResource(R.string.save_lyrics_dialog_message))
                    Spacer(modifier = Modifier.height(16.dp))
                    if (hasSynced) {
                        FilledTonalButton(
                            onClick = {
                                showSaveLyricsDialog = false
                                onSaveLyricsToFile(
                                    currentSong!!,
                                    lyrics!!,
                                    true
                                )
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(stringResource(R.string.save_synced_lyrics))
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                    if (hasPlain) {
                        OutlinedButton(
                            onClick = {
                                showSaveLyricsDialog = false
                                onSaveLyricsToFile(
                                    currentSong!!,
                                    lyrics!!,
                                    false
                                )
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(stringResource(R.string.save_plain_lyrics))
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showSaveLyricsDialog = false }) {
                    Text(stringResource(R.string.cancel), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        )
    }

    

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            // ─── Enter / Predictive-back exit transformation ──────────────────
            // Read backProgressProvider inside graphicsLayer (draw-phase) — no layout
            // pass is triggered per gesture frame, same pattern as SheetVisualState.
            // 0f = fully visible, 1f = fully dismissed.
            // Effect: scale down to 92 % + slide down 8 % of height + fade to 72 % alpha.
            // Matches Android predictive back spec for full-screen destinations and
            // mirrors the scale+alpha treatment used across the rest of the app.
            .graphicsLayer {
                val p = backProgressProvider.value
                val scale = lerp(1f, 0.92f, p)
                scaleX = scale
                scaleY = scale
                translationY = lerp(0f, size.height * 0.08f, p)
            }
            .clip(RoundedCornerShape(32.dp))
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = {
                        isSwipeActive = true
                        hasTriggeredAction = false
                        dragOffset = 0f
                        resetImmersiveTimer()
                        coroutineScope.launch {
                            swipeProgress.snapTo(0f)
                        }
                    },
                    onDragEnd = {
                        isSwipeActive = false
                        val committed = abs(dragOffset) > swipeThresholdPx && !hasTriggeredAction 
                        
                        if (committed) {
                            if (dragOffset > 0) onPrev() else onNext()
                            hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                        }

                        coroutineScope.launch {
                             swipeProgress.animateTo(0f, tween(200))
                             dragOffset = 0f
                        }
                    },
                    onDragCancel = {
                        isSwipeActive = false
                        dragOffset = 0f
                        coroutineScope.launch {
                            swipeProgress.animateTo(0f, tween(200))
                        }
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        resetImmersiveTimer()
                        
                        if (!hasTriggeredAction) {
                            dragOffset += dragAmount.x
                            val progress = (abs(dragOffset) / swipeThresholdPx).coerceIn(0f, 1f)
                            
                            coroutineScope.launch {
                                swipeProgress.snapTo(progress)
                            }
                        }
                    }
                )
            },
        containerColor = containerColor,
        contentColor = contentColor,
        // Edge-to-edge: the sheet background fills behind the (transparent) status bar.
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        // Removed TopBar and FAB
    ) { _ ->
        val topSafeInset = WindowInsets.statusBars.union(WindowInsets.displayCutout)
            .asPaddingValues().calculateTopPadding()
        val bottomSafeInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val localDensity = LocalDensity.current
        var controlsHeightPx by remember { mutableIntStateOf(0) }
        val controlsHeight = with(localDensity) { controlsHeightPx.toDp() }
        // Lines fade + blur as they scroll under the header pill (top) and the controls (bottom).
        val edgeBlurSpec = LyricsEdgeBlurSpec(
            topSolidPx = with(localDensity) { (topSafeInset + 44.dp).toPx() },
            topFadePx = with(localDensity) { 110.dp.toPx() },
            bottomSolidPx = with(localDensity) { (controlsHeight - 12.dp).coerceAtLeast(0.dp).toPx() },
            bottomFadePx = with(localDensity) { 120.dp.toPx() },
            maxBlurPx = if (canBlurLyrics) with(localDensity) { 14.dp.toPx() } else 0f
        )
        Box(modifier = Modifier.fillMaxSize()) {
            if (isLyricsBlurActive && currentSong != null) {
                // Precomputed Gaussian backdrop (see ArtworkGaussianBlur): one bitmap draw per frame,
                // no full-screen RenderEffect while the lyrics auto-scroll.
                FullPlayerAtmosphereBackground(
                    currentSong = currentSong,
                    albumColorScheme = colorScheme,
                    modifier = Modifier.fillMaxSize(),
                    showTopVignette = false
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {
                    resetImmersiveTimer()
                }
        ) {
            val initialSyncedLineIndex = remember(lyrics, playbackPositionFlow, lyricsSyncOffset) {
                resolveCurrentLineIndex(
                    lines = lyrics?.synced.orEmpty(),
                    position = (playbackPositionFlow.value + lyricsSyncOffset).coerceAtLeast(0L)
                ).coerceAtLeast(0)
            }
            val syncedListState = rememberLazyListState(
                initialFirstVisibleItemIndex = initialSyncedLineIndex
            )
            val staticListState = rememberLazyListState()
            // A new song's lyrics start from the top (not on first open, where the synced list
            // aligns to the current line itself).
            val shownSongId = currentSong?.id
            var lastSongId by remember { mutableStateOf(shownSongId) }
            LaunchedEffect(shownSongId) {
                if (shownSongId == lastSongId) return@LaunchedEffect
                lastSongId = shownSongId
                staticListState.scrollToItem(0)
                syncedListState.scrollToItem(0)
            }

            // Lyrics Content (Weight 1)
            Box(
                modifier = Modifier
                    .fillMaxSize()
            ) {
                // Track Info Header (Fixed at top)
                AnimatedContent(
                    targetState = currentSong,
                    transitionSpec = {
                        (fadeIn(animationSpec = tween(300)) + 
                         scaleIn(initialScale = 0.9f, animationSpec = tween(300)))
                        .togetherWith(fadeOut(animationSpec = tween(300)))
                    },
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .zIndex(2f)
                        .wrapContentWidth(),
                    label = "headerAnimation"
                ) { song ->
                    LyricsTrackInfo(
                        song = song,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(
                                top = topSafeInset + 4.dp, bottom = 24.dp, start = 18.dp, end = 18.dp
                            )
                            .background(
                                color = backgroundColor,
                                shape = CircleShape
                            )
                            .wrapContentWidth()
                            .animateContentSize(), // Animate width changes
                        backgroundColor = backgroundColor, // Distinct solid background
                        contentColor = onBackgroundColor,
                        isPlaying = isPlaying
                    )
                }

                when (showSyncedLyrics) {
                    null -> {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(top = 110.dp, bottom = 24.dp, start = 24.dp, end = 24.dp)
                        ) {
                            item(key = "loader_or_empty") {
                                Box(
                                    modifier = Modifier
                                        .fillParentMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isLoadingLyrics) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text(
                                                text = context.resources.getString(R.string.loading_lyrics),
                                                style = MaterialTheme.typography.titleMedium
                                            )
                                            Spacer(modifier = Modifier.height(8.dp))
                                            LinearWavyProgressIndicator(
                                                trackColor = accentColor.copy(alpha = 0.4f),
                                                color = accentColor,
                                                modifier = Modifier.width(100.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    true -> {
                        lyrics?.synced?.let { synced ->
                            SyncedLyricsList(
                                isPlaying = isPlaying,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 24.dp),
                                contentPadding = PaddingValues(
                                    top = topSafeInset + 130.dp,
                                    bottom = controlsHeight + 100.dp
                                ),
                                edgeBlurSpec = edgeBlurSpec,
                                lines = synced,
                                listState = syncedListState,
                                playbackPositionFlow = playbackPositionFlow,
                                lyricsSyncOffset = lyricsSyncOffset,
                                positionOverrideMs = previewSeekPositionMs,
                                accentColor = lyricHighlightColor,
                                textStyle = scaledTextStyle,
                                onLineClick = { syncedLine -> 
                                    onSeekTo(
                                        resolveSeekPositionMs(
                                            lineTimeMs = syncedLine.time.toLong(),
                                            lyricsSyncOffsetMs = lyricsSyncOffset
                                        )
                                    )
                                    resetImmersiveTimer()
                                },
                                highlightZoneFraction = highlightZoneFraction,
                                highlightOffsetDp = highlightOffsetDp,
                                autoscrollAnimationSpec = resolvedAutoscrollSpec,
                                useAnimatedLyrics = useAnimatedLyrics,
                                animatedLyricsBlurEnabled = animatedLyricsBlurEnabled,
                                animatedLyricsBlurStrength = animatedLyricsBlurStrength,
                                immersiveMode = immersiveMode,
                                lyricsAlignment = lyricsAlignment,
                                showTranslation = showLyricsTranslation,
                                showRomanization = showLyricsRomanization,
                                footer = {
                                    lyricsProviderFooter(lyrics?.provider, lyricHighlightColor)
                                }
                            )
                        }
                    }

                    false -> {
                        lyrics?.plain?.let { plain ->
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                state = staticListState,
                                contentPadding = PaddingValues(
                                    start = 24.dp,
                                    end = 24.dp,
                                    top = topSafeInset + 130.dp,
                                    bottom = controlsHeight + 24.dp
                                )
                            ) {
                                itemsIndexed(
                                    items = plain,
                                    key = { index, line -> "$index-$line" }
                                ) { index, line ->
                                    PlainLyricsLine(
                                        line = line,
                                        style = lyricsTextStyle,
                                        lyricsAlignment = lyricsAlignment,
                                        showTranslation = if (hasTranslatedLyrics) showLyricsTranslation else true,
                                        showRomanization = if (hasRomanizedLyrics) showLyricsRomanization else true,
                                        modifier = Modifier
                                            .lyricsEdgeBlur(staticListState, index, edgeBlurSpec)
                                            .fillMaxWidth()
                                    )
                                    Spacer(modifier = Modifier.height(16.dp))
                                }
                                lyricsProviderFooter(lyrics?.provider, lyricHighlightColor)
                            }
                        }
                    }
                }
                
                // Edge fades are drawn per line (alpha + progressive blur, see lyricsEdgeBlur)
                // so they match any sheet background, including the album atmosphere.
            }

            // Controls Section (Auto-hide in immersive mode). Overlays the lyrics so lines
            // dissolve (blur + fade) behind it instead of being cut at a hard edge.
            AnimatedVisibility(
                visible = !immersiveMode,
                enter = expandVertically(expandFrom = Alignment.Top) + fadeIn(),
                exit = shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .onSizeChanged { controlsHeightPx = it.height }
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = bottomSafeInset + 10.dp, end = 16.dp, start = 16.dp)
                        .pointerInput(Unit) {
                            awaitPointerEventScope {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    // Reset timer on any touch down or move in this area
                                    if (event.changes.any { it.pressed }) {
                                         resetImmersiveTimer()
                                    }
                                }
                            }
                        }
                ) {
                                AnimatedVisibility(
                    visible = showSyncedLyrics == true && lyrics?.synced != null && showSyncControls,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    LyricsSyncControls(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp),
                        offsetMillis = lyricsSyncOffset,
                        onOffsetChange = onLyricsSyncOffsetChange,
                        backgroundColor = backgroundColor,
                        accentColor = sheetColors.syncButtonContainer,
                        onAccentColor = sheetColors.syncButtonContent,
                        onBackgroundColor = onBackgroundColor
                    )
                }

                // Playback Controls Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 0.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Play/Pause Button (Smaller)
                    val playPauseCornerRadius by animateDpAsState(
                        targetValue = if (isPlaying) 18.dp else 50.dp,
                        animationSpec = spring(stiffness = Spring.StiffnessLow),
                        label = "playPauseShape"
                    )

                    Box(
                        modifier = Modifier
                            .size(78.dp)
                            .clip(RoundedCornerShape(playPauseCornerRadius))
                            .background(playPauseColor)
                            .clickable {
                                hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onPlayPause()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        AnimatedContent(
                            targetState = isPlaying,
                            label = "playPauseIconAnimation"
                        ) { playing ->
                            if (playing) {
                                Icon(
                                    modifier = Modifier.size(32.dp),
                                    imageVector = Icons.Rounded.Pause,
                                    contentDescription = stringResource(R.string.ui_label_pause),
                                    tint = onPlayPauseColor
                                )
                            } else {
                                Icon(
                                    modifier = Modifier.size(32.dp),
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = stringResource(R.string.cd_play),
                                    tint = onPlayPauseColor
                                )
                            }
                        }
                    }

                    // Progress Bar
                    LyricsPlaybackSeekBar(
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp),
                        playbackPositionFlow = playbackPositionFlow,
                        backgroundColor = backgroundColor,
                        onBackgroundColor = onBackgroundColor,
                        accentColor = accentColor,
                        totalDuration = stablePlayerState.totalDuration,
                        onSeekTo = onSeekTo,
                        onSeekPreviewChange = { previewSeekPositionMs = it },
                        isPlaying = isPlaying,
                        songId = stablePlayerState.currentSong?.id ?: ""
                    )
                }
                
                Spacer(modifier = Modifier.height(16.dp))

                // Floating Toolbar
                LyricsFloatingToolbar(
                    modifier = Modifier.padding(horizontal = 0.dp),
                    showSyncedLyrics = showSyncedLyrics,
                    hasSyncedLyrics = hasSyncedLyrics,
                    onShowSyncedLyricsChange = { showSyncedLyrics = it },
                    onNavigateBack = {
                        onBackClick()
                    },
                    onMoreClick = { showMoreSheet = true },
                    backgroundColor = backgroundColor,
                    onBackgroundColor = onBackgroundColor,
                    accentColor = accentColor,
                    onAccentColor = onAccentColor,
                    // Pass progress so the back button animates with the gesture (draw-phase).
                    backProgressProvider = { backProgressProvider.value },
                )
             }
            }
        }

        if (showMoreSheet) {
            MaterialTheme(
                colorScheme = colorScheme,
                typography = MaterialTheme.typography,
                shapes = MaterialTheme.shapes
            ) {
                LyricsMoreBottomSheet(
                    onDismissRequest = { showMoreSheet = false },
                    sheetState = moreSheetState,
                    lyrics = lyrics,
                    showSyncedLyrics = showSyncedLyrics == true,
                    isSyncControlsVisible = showSyncControls,
                    onSaveLyricsAsLrc = { showSaveLyricsDialog = true },
                    onResetImportedLyrics = {
                        wasResetTriggered = true
                        resetLyricsForCurrentSong()
                    },
                    onToggleSyncControls = {
                        resetImmersiveTimer()
                        showSyncControls = !showSyncControls
                    },
                    isImmersiveTemporarilyDisabled = isImmersiveTemporarilyDisabled,
                    onSetImmersiveTemporarilyDisabled = {
                        resetImmersiveTimer()
                        onSetImmersiveTemporarilyDisabled(it)
                    },
                    keepScreenOn = keepScreenOn,
                    onKeepScreenOnChange = { enabled ->
                        keepScreenOn = enabled
                        coroutineScope.launch {
                            context.dataStore.edit { prefs ->
                                prefs[booleanPreferencesKey("keep_screen_on_lyrics")] = enabled
                            }
                        }
                    },
                    lyricsAlignment = lyricsAlignment,
                    onLyricsAlignmentChange = { newAlignment ->
                        coroutineScope.launch {
                            context.dataStore.edit { preferences ->
                                preferences[stringPreferencesKey("lyrics_alignment")] = newAlignment
                            }
                        }
                    },
                    hasTranslatedLyrics = hasTranslatedLyrics,
                    hasRomanizedLyrics = hasRomanizedLyrics,
                    showTranslation = showLyricsTranslation,
                    showRomanization = showLyricsRomanization,
                    onShowTranslationChange = { enabled ->
                        resetImmersiveTimer()
                        coroutineScope.launch {
                            context.dataStore.edit { preferences ->
                                preferences[booleanPreferencesKey("show_lyrics_translation")] = enabled
                            }
                        }
                    },
                    onShowRomanizationChange = { enabled ->
                        resetImmersiveTimer()
                        coroutineScope.launch {
                            context.dataStore.edit { preferences ->
                                preferences[booleanPreferencesKey("show_lyrics_romanization")] = enabled
                            }
                        }
                    },
                    immersiveLyricsEnabled = immersiveLyricsEnabled,
                    isShuffleEnabled = isShuffleEnabled,
                    repeatMode = repeatMode,
                    isFavoriteProvider = isFavoriteProvider,
                    onShuffleToggle = {
                        resetImmersiveTimer()
                        onShuffleToggle()
                    },
                    onRepeatToggle = {
                        resetImmersiveTimer()
                        onRepeatToggle()
                    },
                    onFavoriteToggle = {
                        resetImmersiveTimer()
                        onFavoriteToggle()
                    },
                )
            }
        }

       // Show Controls Button (Overlay)
       AnimatedVisibility(
            visible = immersiveMode,
            enter = fadeIn() + slideInVertically { it / 2 },
            exit = fadeOut() + slideOutVertically { it / 2 },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 32.dp)
        ) {
            FilledIconButton(
                onClick = { resetImmersiveTimer() },
                modifier = Modifier.size(48.dp),
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = accentColor,
                    contentColor = onAccentColor
                )
            ) {
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowUp,
                    contentDescription = stringResource(R.string.ui_label_show_controls)
                )
            }
        }
       
       // Swipe Feedback Overlay
       if (isSwipeActive || swipeProgress.value > 0f) {
           val isNext = dragOffset < 0
           val overlayAlignment = if (isNext) Alignment.CenterEnd else Alignment.CenterStart
           val icon = if (isNext) Icons.Rounded.SkipNext else Icons.Rounded.SkipPrevious
           
           Box(
               modifier = Modifier
                   .align(overlayAlignment)
                   .size(100.dp) // Base size
                   .padding(
                       start = if(isNext) 0.dp else 6.dp,
                       end = if(isNext) 6.dp else 0.dp
                   )
                   .graphicsLayer {
                        val widthPx = size.width
                        val initialOffset = if(isNext) widthPx else -widthPx
                        translationX = initialOffset * (1f - swipeProgress.value)

                        scaleX = 0.8f + (swipeProgress.value * 0.2f)
                        scaleY = 0.8f + (swipeProgress.value * 0.2f)
                   }
                   .background(
                        color = accentColor, // No alpha modulation
                        shape = RoundedCornerShape(
                            topStart = if(isNext) 360.dp else 8.dp,
                            bottomStart = if(isNext) 360.dp else 8.dp,
                            topEnd = if(isNext) 8.dp else 360.dp,
                            bottomEnd = if(isNext) 8.dp else 360.dp
                        )
                   ),
               contentAlignment = Alignment.Center
           ) {
               Icon(
                   imageVector = icon,
                   contentDescription = null,
                   modifier = Modifier.size(48.dp),
                   tint = onAccentColor
               )
           }
       }

      }
    }
}

/** "Lyrics provided by <provider>" after the last line, linked when the provider has a site. */
private fun LazyListScope.lyricsProviderFooter(provider: String?, accentColor: Color) {
    item(key = "provider_text") {
        ProviderText(
            providerText = stringResource(R.string.lyrics_provided_by),
            uri = provider?.let(::lyricsProviderUrl),
            providerName = provider ?: stringResource(R.string.lyrics_provider_unknown),
            textAlign = TextAlign.Center,
            accentColor = accentColor,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 16.dp)
        )
    }
}

@Composable
private fun LyricsPlaybackSeekBar(
    playbackPositionFlow: StateFlow<Long>,
    backgroundColor: Color,
    onBackgroundColor: Color,
    accentColor: Color,
    totalDuration: Long,
    onSeekTo: (Long) -> Unit,
    onSeekPreviewChange: (Long?) -> Unit,
    isPlaying: Boolean,
    songId: String,
    modifier: Modifier = Modifier
) {
    val playbackPosition by playbackPositionFlow.collectAsStateWithLifecycle()

    PlayerSeekBar(
        backgroundColor = backgroundColor,
        onBackgroundColor = onBackgroundColor,
        primaryColor = accentColor,
        currentPosition = playbackPosition,
        totalDuration = totalDuration,
        onSeek = onSeekTo,
        onSeekPreview = onSeekPreviewChange,
        isPlaying = isPlaying,
        songId = songId,
        modifier = modifier
    )
}

@OptIn(ExperimentalSnapperApi::class)
@Composable
fun SyncedLyricsList(
    lines: List<SyncedLine>,
    listState: LazyListState,
    playbackPositionFlow: StateFlow<Long>,
    lyricsSyncOffset: Int,
    positionOverrideMs: Long? = null,
    accentColor: Color,
    textStyle: TextStyle,
    onLineClick: (SyncedLine) -> Unit,
    highlightZoneFraction: Float,
    highlightOffsetDp: Dp,
    autoscrollAnimationSpec: AnimationSpec<Float>,
    useAnimatedLyrics: Boolean = false,
    animatedLyricsBlurEnabled: Boolean = true,
    animatedLyricsBlurStrength: Float = 2.5f,
    immersiveMode: Boolean = false,
    lyricsAlignment: String = "left",
    showTranslation: Boolean = true,
    showRomanization: Boolean = true,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    edgeBlurSpec: LyricsEdgeBlurSpec? = null,
    isPlaying: Boolean = true,
    footer: LazyListScope.() -> Unit = {}
) {
    // Word-by-word and Chinese sources list only sung lines; add the instrumental-gap lines that
    // drive the gap dots and the blur around them (LRCLIB-style lyrics already have them).
    @Suppress("NAME_SHADOWING")
    val lines = remember(lines) { withInstrumentalBreaks(lines) }
    val density = LocalDensity.current
    val playbackPosition = playbackPositionFlow.collectAsStateWithLifecycle()
    val position = remember(playbackPosition, lyricsSyncOffset, positionOverrideMs) {
        derivedStateOf {
            positionOverrideMs ?: (playbackPosition.value + lyricsSyncOffset).coerceAtLeast(0L)
        }
    }
    val isPreviewSeeking = positionOverrideMs != null
    val currentLineIndex by remember(position, lines) {
        derivedStateOf {
            resolveCurrentLineIndex(lines = lines, position = position.value)
        }
    }
    // The line the column moves to and enlarges: the next line a little before it starts, so it
    // is in place and full size on its first word. Highlighting still follows the real position.
    val scrollLineIndex by remember(position, lines, useAnimatedLyrics) {
        derivedStateOf {
            val ahead = if (useAnimatedLyrics) LYRICS_SCROLL_AHEAD_MS else 0L
            resolveCurrentLineIndex(lines = lines, position = position.value + ahead)
        }
    }
    val cascade = remember(lines) { LyricsScrollCascade() }
    val cascadeScope = rememberCoroutineScope()
    var hasAlignedInitialLine by remember(lines) { mutableStateOf(false) }
    var lastAutoScrolledLineIndex by remember(lines) { mutableIntStateOf(-1) }

    BoxWithConstraints(modifier = modifier) {
        val metrics = remember(maxHeight, highlightZoneFraction, highlightOffsetDp) {
            calculateHighlightMetrics(maxHeight, highlightZoneFraction, highlightOffsetDp)
        }
        val highlightOffsetPx = remember(highlightOffsetDp, density) { with(density) { highlightOffsetDp.toPx() } }

        val snapperLayoutInfo = rememberLazyListSnapperLayoutInfo(
            lazyListState = listState,
            snapOffsetForItem = { layoutInfo, item ->
                val viewportHeight = layoutInfo.endScrollOffset - layoutInfo.startScrollOffset
                highlightSnapOffsetPx(viewportHeight, item.size, highlightOffsetPx)
            }
        )
        val flingBehavior = rememberSnapperFlingBehavior(layoutInfo = snapperLayoutInfo)

        val autoScrollIndex = if (useAnimatedLyrics && !isPreviewSeeking) scrollLineIndex else currentLineIndex
        LaunchedEffect(autoScrollIndex, lines.size, metrics, isPreviewSeeking) {
            if (lines.isEmpty()) return@LaunchedEffect
            if (listState.layoutInfo.totalItemsCount == 0) return@LaunchedEffect
            // Before the first line (a new song's intro) start from the top. The list state is
            // shared between songs, so without this it stayed where the last song ended.
            if (autoScrollIndex < 0) {
                if (listState.firstVisibleItemIndex != 0 || listState.firstVisibleItemScrollOffset != 0) {
                    listState.scrollToItem(0)
                }
                lastAutoScrolledLineIndex = -1
                return@LaunchedEffect
            }
            if (autoScrollIndex !in lines.indices) return@LaunchedEffect

            if (!hasAlignedInitialLine) {
                listState.scrollToItem(autoScrollIndex)
                snapToSnapIndex(
                    listState = listState,
                    layoutInfo = snapperLayoutInfo,
                    targetIndex = autoScrollIndex
                )
                // Line heights settle over the first frames (text wraps, the active line grows,
                // romanization rows measure late). Re-snap while hidden until the position holds
                // for two frames, so the list is revealed already in place instead of drifting.
                var stableFrames = 0
                var frames = 0
                while (stableFrames < 2 && frames < 20) {
                    androidx.compose.runtime.withFrameNanos { }
                    frames++
                    if (snapperLayoutInfo.distanceToIndexSnap(autoScrollIndex) == 0) {
                        stableFrames++
                    } else {
                        stableFrames = 0
                        snapToSnapIndex(listState, snapperLayoutInfo, autoScrollIndex)
                    }
                }
                hasAlignedInitialLine = true
                lastAutoScrolledLineIndex = autoScrollIndex
                return@LaunchedEffect
            }

            if (listState.isScrollInProgress && !isPreviewSeeking) return@LaunchedEffect

            val lineJumpDistance = if (lastAutoScrolledLineIndex >= 0) {
                abs(autoScrollIndex - lastAutoScrolledLineIndex)
            } else {
                0
            }

            if (isPreviewSeeking) {
                if (lineJumpDistance > 2) {
                    listState.scrollToItem(autoScrollIndex)
                    snapToSnapIndex(
                        listState = listState,
                        layoutInfo = snapperLayoutInfo,
                        targetIndex = autoScrollIndex
                    )
                } else {
                    animateToSnapIndex(
                        listState = listState,
                        layoutInfo = snapperLayoutInfo,
                        targetIndex = autoScrollIndex,
                        animationSpec = tween(durationMillis = 110, easing = FastOutSlowInEasing)
                    )
                }
                lastAutoScrolledLineIndex = autoScrollIndex
                return@LaunchedEffect
            }

            // Same line, but the viewport or line sizes changed (sheet still expanding, window
            // resize): hold the line in place frame-by-frame. Animating here restarted a slow
            // tween on every layout pass and made the line visibly chase its position.
            if (autoScrollIndex == lastAutoScrolledLineIndex) {
                snapToSnapIndex(listState, snapperLayoutInfo, autoScrollIndex)
                return@LaunchedEffect
            }

            // Animated lyrics: the desktop cascade. The column jumps to the new line at once and
            // every line glides from where it was, the lines further down starting a little later.
            if (useAnimatedLyrics && lineJumpDistance in 1..3 &&
                listState.layoutInfo.visibleItemsInfo.any { it.index == autoScrollIndex }
            ) {
                val distance = snapperLayoutInfo.distanceToIndexSnap(autoScrollIndex).toFloat()
                var consumed = 0f
                if (distance != 0f) listState.scroll { consumed = scrollBy(distance) }
                if (consumed != 0f) cascade.kick(consumed, autoScrollIndex, cascadeScope)
                lastAutoScrolledLineIndex = autoScrollIndex
                return@LaunchedEffect
            }

            // Music Style Dynamic Velocity
            val dynamicAnimationSpec = if (useAnimatedLyrics) {
                val currentLineTime = lines.getOrNull(autoScrollIndex)?.time ?: 0
                val nextLineTime = lines.getOrNull(autoScrollIndex + 1)?.time ?: (currentLineTime + 1000)
                // Quick, smooth glide: stretching it over the whole line (up to 2 s) made the list
                // crawl and still be moving when the next line started.
                val timeDiff = (nextLineTime - currentLineTime).coerceIn(250, 600)
                
                tween<Float>(
                    durationMillis = timeDiff,
                    easing = FastOutSlowInEasing
                )
            } else {
                autoscrollAnimationSpec
            }

            animateToSnapIndex(
                listState = listState,
                layoutInfo = snapperLayoutInfo,
                targetIndex = autoScrollIndex,
                animationSpec = dynamicAnimationSpec
            )
            lastAutoScrolledLineIndex = autoScrollIndex
        }

        // Opening the sheet used to show line 0 for a frame, then jump/settle onto the current
        // line (the visible "catch" when lyrics open). Keep the list invisible until the
        // initial alignment is done, then fade it in already in place.
        val listRevealAlpha by animateFloatAsState(
            targetValue = if (hasAlignedInitialLine || currentLineIndex !in lines.indices) 1f else 0f,
            animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
            label = "lyricsReveal"
        )
        Box(modifier = Modifier.fillMaxSize()) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = listRevealAlpha },
                state = listState,
                flingBehavior = flingBehavior,
                contentPadding = contentPadding
            ) {
                itemsIndexed(
                    items = lines,
                    key = { index, item -> "${item.time}_$index" }
                ) { index, line ->
                    val nextTime = lines.getOrNull(index + 1)?.time ?: Int.MAX_VALUE
                    val emphasisIndex = if (useAnimatedLyrics) scrollLineIndex else currentLineIndex
                    val distanceFromCurrent = if (emphasisIndex != -1) abs(emphasisIndex - index) else 100
                    
                    val parallaxModifier = if (useAnimatedLyrics) {
                        Modifier.graphicsLayer { translationY = cascade.offsetFor(index) }
                    } else Modifier
                    val edgeModifier = if (edgeBlurSpec != null) {
                        Modifier.lyricsEdgeBlur(listState, index, edgeBlurSpec)
                    } else Modifier

                    if (line.line.isNotBlank()) {
                        LyricLineRow(
                            line = line,
                            nextTime = nextTime,
                            position = position,
                            isPlaying = isPlaying,
                            distanceFromCurrent = distanceFromCurrent,
                            useAnimatedLyrics = useAnimatedLyrics,
                            animatedLyricsBlurEnabled = animatedLyricsBlurEnabled,
                            animatedLyricsBlurStrength = animatedLyricsBlurStrength,
                            immersiveMode = immersiveMode,
                            lyricsAlignment = lyricsAlignment,
                            showTranslation = showTranslation,
                            showRomanization = showRomanization,
                            accentColor = accentColor,
                            style = textStyle,
                            modifier = edgeModifier
                                .then(parallaxModifier)
                                .fillMaxWidth()
                                .testTag("synced_line_${line.time}"),
                            onClick = { onLineClick(line) }
                        )
                    } else {
                        BubblesLine(
                            positionFlow = playbackPositionFlow,
                            time = line.time,
                            color = LocalContentColor.current.copy(alpha = 0.6f),
                            nextTime = nextTime,
                            modifier = edgeModifier
                                .then(parallaxModifier)
                                .fillMaxWidth()
                                .padding(vertical = 8.dp)
                        )
                    }
// 16 dp Spacer removed to allow dynamic padding in LyricLineRow
                }
                footer()
            }

//            if (metrics.zoneHeight > 0.dp) {
//                Box(
//                    modifier = Modifier
//                        .fillMaxWidth()
//                        .offset(y = metrics.topPadding)
//                        .height(metrics.zoneHeight)
//                        .align(Alignment.TopCenter)
//                        .clip(RoundedCornerShape(18.dp))
//                        .background(accentColor.copy(alpha = 0.12f))
//                        .testTag("synced_highlight_zone")
//                )
//            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LyricLineRow(
    line: SyncedLine,
    nextTime: Int,
    position: State<Long>,
    isPlaying: Boolean = true,
    distanceFromCurrent: Int = 100,
    useAnimatedLyrics: Boolean = false,
    animatedLyricsBlurEnabled: Boolean = true,
    animatedLyricsBlurStrength: Float = 2.5f,
    immersiveMode: Boolean = false,
    lyricsAlignment: String = "left",
    showTranslation: Boolean = true,
    showRomanization: Boolean = true,
    accentColor: Color,
    style: TextStyle,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val sanitizedLine = remember(line.line) { sanitizeLyricLineText(line.line) }
    val sanitizedWords = remember(line.words) {
        line.words?.let(::sanitizeSyncedWords)
    }
    val lineEndTime = remember(line, nextTime) {
        resolveLineEndTimeMs(line, nextTime)
    }
    // Word-by-word for every synced line: real word timings when the source has them,
    // otherwise timings estimated from the line's start and length.
    val effectiveWords = remember(sanitizedWords, sanitizedLine, line.time, lineEndTime) {
        sanitizedWords?.takeIf { it.isNotEmpty() }
            ?: synthesizeSyncedWords(sanitizedLine, line.time.toLong(), lineEndTime)
                .takeIf { it.isNotEmpty() }
    }
    val isCurrentLine by remember(position, line.time, lineEndTime) {
        derivedStateOf { position.value in line.time.toLong()..<lineEndTime }
    }
    val unhighlightedColor = LocalContentColor.current.copy(alpha = 0.45f)
    val lineColor by animateColorAsState(
        targetValue = if (isCurrentLine) accentColor else unhighlightedColor,
        animationSpec = tween(durationMillis = if (useAnimatedLyrics) 280 else 250, easing = FastOutSlowInEasing),
        label = "lineColor"
    )

    // Animated mode, as in PixelMusic Desktop: the line being sung is full size and every other
    // line sits slightly smaller (0.94×); only the line itself grows, nothing in between.
    val activeScale = if (immersiveMode) 1.02f else 1.1f
    val targetScale = if (useAnimatedLyrics) {
        if (distanceFromCurrent == 0) activeScale else activeScale * LYRICS_IDLE_SCALE
    } else 1f
    // Constant row padding: animating it changed every row's height on each line change, so
    // the list re-laid out every frame while auto-scroll was moving and the scroll stuttered.
    // Emphasis comes from scale and alpha, which are draw-only.
    val verticalPadding = if (useAnimatedLyrics) 18.dp else 12.dp
    // Other lines dim a little more with each step away from the current one.
    val targetAlpha = if (useAnimatedLyrics) {
        if (distanceFromCurrent == 0) 1f
        else (0.78f * (1f - 0.09f * (distanceFromCurrent - 1))).coerceAtLeast(0.27f)
    } else 1f

    val scale by animateFloatAsState(
        targetValue = targetScale,
        animationSpec = if (useAnimatedLyrics) tween(durationMillis = 300, easing = LyricsEmphasizedEasing)
        else tween(durationMillis = 200),
        label = "lineScale"
    )
    val alpha by animateFloatAsState(
        targetValue = targetAlpha,
        animationSpec = if (useAnimatedLyrics) tween(durationMillis = 280, easing = LyricsOutCubicEasing)
        else tween(durationMillis = 200),
        label = "lineAlpha"
    )

    // Blur Effect: the same soft blur on every line but the current one.
    val targetBlur = if (useAnimatedLyrics && animatedLyricsBlurEnabled && distanceFromCurrent > 0) {
        (animatedLyricsBlurStrength * 1.2f).coerceAtMost(10f).dp
    } else 0.dp

    val blurRadius by animateDpAsState(
        targetValue = targetBlur,
        animationSpec = if (useAnimatedLyrics) tween(durationMillis = 400) else tween(durationMillis = 200),
        label = "lineBlur"
    )

    // Animated mode: apply graphicsLayer for scale/alpha transforms
    val baseModifier = if (useAnimatedLyrics && !immersiveMode) {
        when (lyricsAlignment) {
            "center" -> modifier.padding(horizontal = 36.dp)
            "right" -> modifier.padding(start = 36.dp)
            else -> modifier.padding(end = 36.dp)
        }
    } else {
        modifier
    }
    val animatedModifier = if (useAnimatedLyrics) {
        baseModifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                this.alpha = alpha
                transformOrigin = TransformOrigin(
                    pivotFractionX = when (lyricsAlignment) {
                        "center" -> 0.5f
                        "right" -> 1f
                        else -> 0f
                    },
                    pivotFractionY = 0.5f
                )
                // Perf: blurRadius is read here, in the layer phase, so its 400ms animation no
                // longer recomposes every visible line each frame (Modifier.blur(blurRadius) read it
                // during composition and rebuilt a RenderEffect per line per frame). Effects are
                // quantised and cached, and Decal tiling lets the glow bleed instead of hard-clipping.
                renderEffect = if (animatedLyricsBlurEnabled) LyricsLineBlur.effectFor(blurRadius.toPx()) else null
            }
    } else baseModifier

    // Roman or Translate Logic
    val translationText = line.translation
    val romanizationText = line.romanization

    val secondaryStyle = remember(style) {
        style.copy(
            fontSize = (style.fontSize.value * 0.75f).sp,
            fontWeight = FontWeight.Normal
        )
    }

    val romanizationColor = lineColor.copy(alpha = lineColor.alpha * 0.85f)
    val translationColor = lineColor.copy(alpha = lineColor.alpha * 0.55f)

    val horizontalAlignment = when (lyricsAlignment) {
        "center" -> Alignment.CenterHorizontally
        "right" -> Alignment.End
        else -> Alignment.Start
    }

    val textAlign = when (lyricsAlignment) {
        "center" -> TextAlign.Center
        "right" -> TextAlign.Right
        else -> TextAlign.Left
    }

    val boxAlignment = when (lyricsAlignment) {
        "center" -> Alignment.TopCenter
        "right" -> Alignment.TopEnd
        else -> Alignment.TopStart
    }

    if (effectiveWords.isNullOrEmpty()) {
        Column(
            modifier = animatedModifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable { onClick() }
                .padding(vertical = verticalPadding, horizontal = 2.dp),
            horizontalAlignment = horizontalAlignment
        ) {
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = boxAlignment) {
                // Invisible bold text to reserve layout space and prevent reflow
                Text(
                    text = sanitizedLine,
                    style = style,
                    color = Color.Transparent,
                    fontWeight = FontWeight.Bold,
                    textAlign = textAlign
                )
                Text(
                    text = sanitizedLine,
                    style = style,
                    color = lineColor,
                    fontWeight = if (isCurrentLine) FontWeight.Bold else FontWeight.Normal,
                    textAlign = textAlign
                )
            }

            if (showRomanization && !romanizationText.isNullOrBlank()) {
                Text(
                    text = romanizationText,
                    style = secondaryStyle,
                    color = romanizationColor,
                    textAlign = textAlign,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            if (showTranslation && !translationText.isNullOrBlank()) {
                Text(
                    text = translationText,
                    style = secondaryStyle,
                    color = translationColor,
                    textAlign = textAlign,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
        }
    } else {
        val words = requireNotNull(effectiveWords)
        val wordEndTimes = remember(words, lineEndTime) {
            resolveWordEndTimes(words, lineEndTime)
        }
        val karaokeText = remember(sanitizedLine, words) {
            resolveKaraokeText(sanitizedLine, words)
        }

        Column(
            modifier = animatedModifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable { onClick() }
                .padding(vertical = verticalPadding, horizontal = 2.dp),
            horizontalAlignment = horizontalAlignment
        ) {
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = boxAlignment) {
                KaraokeLineText(
                    karaokeText = karaokeText,
                    words = words,
                    wordEndTimes = wordEndTimes,
                    position = position,
                    isPlaying = isPlaying,
                    isLineActive = isCurrentLine,
                    style = style,
                    textAlign = textAlign,
                    lineColor = lineColor,
                    highlightedColor = accentColor,
                    unhighlightedColor = unhighlightedColor
                )
            }

            if (showRomanization && !romanizationText.isNullOrBlank()) {
                Text(
                    text = romanizationText,
                    style = secondaryStyle,
                    color = romanizationColor,
                    textAlign = textAlign,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            if (showTranslation && !translationText.isNullOrBlank()) {
                Text(
                    text = translationText,
                    style = secondaryStyle,
                    color = translationColor,
                    textAlign = textAlign,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
        }
    }
}

/**
 * One synced line laid out as normal text (real spaces and wrapping), with a karaoke sweep:
 * sung words turn the accent color and the word being sung fills with a soft, feathered edge
 * (right to left for RTL scripts). Nothing scales, moves or glows behind the text.
 *
 * The player reports its position only every ~250 ms, so the active line runs its own frame
 * clock between reports; the sweep is computed while drawing and never recomposes the line.
 */
@Composable
private fun KaraokeLineText(
    karaokeText: KaraokeText,
    words: List<SyncedWord>,
    wordEndTimes: LongArray,
    position: State<Long>,
    isPlaying: Boolean,
    isLineActive: Boolean,
    style: TextStyle,
    textAlign: TextAlign,
    lineColor: Color,
    highlightedColor: Color,
    unhighlightedColor: Color
) {
    val text = karaokeText.text
    // Same weight on every line: switching to bold on activation shifted the glyphs mid-transition.
    val weight = FontWeight.Bold
    val density = LocalDensity.current
    val featherPx = remember(style.fontSize, density) {
        with(density) { (style.fontSize.takeIf { it.isSpecified }?.toPx() ?: 24f) * 1.1f }
    }

    // Frame-accurate position for the active line: anchored on each report from the player and
    // advanced with the frame clock while playing (capped, so a stall cannot run far ahead).
    val smoothPosition = remember { mutableLongStateOf(position.value) }
    LaunchedEffect(isLineActive, isPlaying) {
        if (!isLineActive) return@LaunchedEffect
        var anchorPosition = position.value
        smoothPosition.longValue = anchorPosition // before the first frame, never a stale value
        var anchorNanos = withFrameNanos { it }
        while (true) {
            withFrameNanos { now ->
                val reported = position.value
                if (reported != anchorPosition) {
                    anchorPosition = reported
                    anchorNanos = now
                }
                val elapsedMs = if (isPlaying) {
                    ((now - anchorNanos) / 1_000_000L).coerceIn(0L, KARAOKE_MAX_EXTRAPOLATION_MS)
                } else 0L
                val estimate = anchorPosition + elapsedMs
                val shown = smoothPosition.longValue
                // A report landing a little behind our estimate must not pull the sweep back;
                // hold until the estimate catches up. Real seeks move further and apply at once.
                smoothPosition.longValue =
                    if (estimate < shown && shown - estimate < KARAOKE_BACKSTEP_TOLERANCE_MS) shown else estimate
            }
        }
    }

    var layout by remember(text) { mutableStateOf<TextLayoutResult?>(null) }
    val wordBounds = remember(layout, karaokeText) {
        val l = layout ?: return@remember null
        karaokeText.ranges.map { range ->
            range?.takeIf { it.last < l.layoutInput.text.length }
                ?.let { l.getPathForRange(it.first, it.last + 1).getBounds() }
        }
    }
    // Paint area of each word. Glyph boxes are too tight for marks that reach past the letters
    // (Devanagari ि loops left, ँ/ॅ sit above, ु/ू hang below), and anything outside a word's
    // area lost its highlight or was cut while the word rose. So the areas tile each visual line:
    // a word reaches halfway into the gaps beside it (the line's edges for the first/last word),
    // lines meet at their shared boundary, and the top and bottom lines get extra headroom.
    val overhangPx = remember(style.fontSize, density) {
        with(density) { (style.fontSize.takeIf { it.isSpecified }?.toPx() ?: 24f) * 0.45f }
    }
    val wordPaintRects = remember(layout, wordBounds, karaokeText, overhangPx) {
        val l = layout ?: return@remember null
        val bounds = wordBounds ?: return@remember null
        val lineOf = IntArray(bounds.size) { i ->
            val range = karaokeText.ranges[i]
            if (bounds[i] == null || range == null) -1 else l.getLineForOffset(range.first)
        }
        val lastLine = l.lineCount - 1
        val width = l.size.width.toFloat()
        bounds.mapIndexed { i, b ->
            if (b == null) return@mapIndexed null
            val line = lineOf[i]
            // Neighbours on the same visual line, in screen order (also right for RTL).
            var leftNeighbour: Rect? = null
            var rightNeighbour: Rect? = null
            for (j in bounds.indices) {
                val o = bounds[j] ?: continue
                if (j == i || lineOf[j] != line) continue
                if (o.center.x < b.center.x && (leftNeighbour == null || o.right > leftNeighbour.right)) leftNeighbour = o
                if (o.center.x > b.center.x && (rightNeighbour == null || o.left < rightNeighbour.left)) rightNeighbour = o
            }
            val left = leftNeighbour?.let { (it.right + b.left) / 2f } ?: minOf(0f, b.left - overhangPx)
            val right = rightNeighbour?.let { (b.right + it.left) / 2f } ?: maxOf(width, b.right + overhangPx)
            val top = l.getLineTop(line) - if (line == 0) overhangPx else 0f
            val bottom = l.getLineBottom(line) + if (line == lastLine) overhangPx else 0f
            Rect(left, top, right, bottom)
        }
    }
    fun paintRectOf(i: Int, bounds: Rect): Rect = wordPaintRects?.getOrNull(i) ?: karaokeWordRect(bounds)
    val rtlWords = remember(words) {
        BooleanArray(words.size) { i ->
            words[i].word.any {
                val d = Character.getDirectionality(it)
                d == Character.DIRECTIONALITY_RIGHT_TO_LEFT || d == Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC
            }
        }
    }
    val maskPaint = remember { Paint() }
    val fontPx = remember(style.fontSize, density) {
        with(density) { style.fontSize.takeIf { it.isSpecified }?.toPx() ?: 24f }
    }
    // PixelMusic Desktop's "normal" style: each word rises a touch while it is sung and settles
    // after, so a small wave runs along the line; long held notes also swell slightly. The whole
    // word moves, so joined scripts (Devanagari, Gurmukhi, Arabic…) stay intact.
    val liftPx = fontPx * KARAOKE_WORD_LIFT_EM
    // Soft sweep edge: half of it on each side of the fill position (0.45 em in all).
    val featherHalfPx = fontPx * KARAOKE_FEATHER_EM / 2f

    fun progressOf(i: Int, pos: Long): Float {
        val start = words[i].time.toLong()
        val end = wordEndTimes[i]
        return ((pos - start).toFloat() / (end - start).coerceAtLeast(1L)).coerceIn(0f, 1f)
    }

    // Attack → hold → release, in real time: up in 130–220 ms, held while the word sounds,
    // down in 210 ms once it ends. Neighbouring words overlap into a running wave.
    fun envelopeOf(i: Int, pos: Long): Float {
        val wordStart = words[i].time.toLong()
        val end = wordEndTimes[i]
        val dur = (end - wordStart).coerceAtLeast(1L)
        val s = (wordStart - KARAOKE_WORD_LEAD_MS).toFloat()
        val attack = (dur * 0.62f).coerceIn(KARAOKE_ATTACK_MIN_MS, KARAOKE_ATTACK_MAX_MS)
        val fallStart = maxOf(end.toFloat(), s + attack)
        val t = pos.toFloat()
        return when {
            t <= s -> 0f
            t >= fallStart + KARAOKE_RELEASE_MS -> 0f
            t < s + attack -> karaokeSmoothstep((t - s) / attack)
            t <= fallStart -> 1f
            else -> 1f - karaokeSmoothstep((t - fallStart) / KARAOKE_RELEASE_MS)
        }
    }

    // Held notes (about a second or longer) swell while they fill.
    fun glowOf(i: Int, pos: Long): Float {
        val dur = wordEndTimes[i] - words[i].time.toLong()
        if (dur < KARAOKE_HELD_MS || words[i].word.length > 14) return 0f
        val p = progressOf(i, pos)
        return if (p <= 0f || p >= 1f) 0f else kotlin.math.sin(Math.PI.toFloat() * p)
    }

    fun isMoving(i: Int, pos: Long): Boolean = envelopeOf(i, pos) > 0.001f || glowOf(i, pos) > 0.005f

    // Draws word i at its wave height and size; [content] paints it inside its own box.
    fun DrawScope.drawMovedWord(i: Int, pos: Long, bounds: Rect, content: DrawScope.(Rect) -> Unit) {
        val rect = paintRectOf(i, bounds)
        val grow = 1f + KARAOKE_HELD_GROW * glowOf(i, pos)
        withTransform({
            translate(top = -liftPx * envelopeOf(i, pos))
            scale(grow, grow, rect.center)
        }) { content(rect) }
    }

    // Invisible bold copy reserves the active layout so the line never reflows.
    Text(text = text, style = style, color = Color.Transparent, fontWeight = FontWeight.Bold, textAlign = textAlign)
    // Unsung layer: the inactive line color, dimmed on the active line. Moving words are cut out
    // here and redrawn at their wave height, so a word never shows twice.
    Text(
        text = text,
        style = style,
        color = if (isLineActive) unhighlightedColor else lineColor,
        fontWeight = weight,
        textAlign = textAlign,
        modifier = Modifier.drawWithContent {
            val bounds = wordBounds
            if (!isLineActive || bounds == null) {
                drawContent()
                return@drawWithContent
            }
            val pos = smoothPosition.longValue
            val movingPath = Path()
            var anyMoving = false
            for (i in bounds.indices) {
                val b = bounds[i] ?: continue
                if (!isMoving(i, pos)) continue
                movingPath.addRect(paintRectOf(i, b))
                anyMoving = true
            }
            if (!anyMoving) {
                drawContent()
                return@drawWithContent
            }
            clipPath(movingPath, clipOp = ClipOp.Difference) { this@drawWithContent.drawContent() }
            for (i in bounds.indices) {
                val b = bounds[i] ?: continue
                if (!isMoving(i, pos)) continue
                drawMovedWord(i, pos, b) { r ->
                    clipRect(r.left, r.top, r.right, r.bottom) { this@drawWithContent.drawContent() }
                }
            }
        }
    )
    if (isLineActive) {
        Text(
            text = text,
            style = style,
            color = highlightedColor,
            fontWeight = weight,
            textAlign = textAlign,
            onTextLayout = { layout = it },
            modifier = Modifier.drawWithContent {
                val bounds = wordBounds ?: return@drawWithContent
                val pos = smoothPosition.longValue
                val sungPath = Path()
                var anySung = false
                for (i in bounds.indices) {
                    val b = bounds[i] ?: continue
                    val p = progressOf(i, pos)
                    if (p <= 0f) continue
                    val moving = isMoving(i, pos)
                    if (p >= 1f && !moving) {
                        sungPath.addRect(paintRectOf(i, b))
                        anySung = true
                        continue
                    }
                    if (p >= 1f) {
                        drawMovedWord(i, pos, b) { r ->
                            clipRect(r.left, r.top, r.right, r.bottom) { this@drawWithContent.drawContent() }
                        }
                        continue
                    }
                    // Word being sung: the fill edge runs from just before the word to just past
                    // it, with a soft gradient either side (mirrored for right-to-left words).
                    val half = minOf(featherHalfPx, b.width.coerceAtLeast(1f) / 2f)
                    val brush = if (rtlWords[i]) {
                        val edge = b.right + half - p * (b.width + 2f * half)
                        Brush.horizontalGradient(
                            0f to Color.Transparent, 1f to Color.Black,
                            startX = edge - half, endX = edge + half
                        )
                    } else {
                        val edge = b.left - half + p * (b.width + 2f * half)
                        Brush.horizontalGradient(
                            0f to Color.Black, 1f to Color.Transparent,
                            startX = edge - half, endX = edge + half
                        )
                    }
                    drawMovedWord(i, pos, b) { r ->
                        drawContext.canvas.saveLayer(r, maskPaint)
                        clipRect(r.left, r.top, r.right, r.bottom) { this@drawWithContent.drawContent() }
                        drawRect(brush = brush, topLeft = r.topLeft, size = r.size, blendMode = BlendMode.DstIn)
                        drawContext.canvas.restore()
                    }
                }
                if (anySung) {
                    clipPath(sungPath) { this@drawWithContent.drawContent() }
                }
            }
        )
    }
}

private const val KARAOKE_MAX_EXTRAPOLATION_MS = 1_000L
private const val KARAOKE_BACKSTEP_TOLERANCE_MS = 150L
private const val KARAOKE_WORD_LIFT_EM = 0.055f
private const val KARAOKE_FEATHER_EM = 0.45f
private const val KARAOKE_WORD_LEAD_MS = 15L
private const val KARAOKE_ATTACK_MIN_MS = 130f
private const val KARAOKE_ATTACK_MAX_MS = 220f
private const val KARAOKE_RELEASE_MS = 210f
private const val KARAOKE_HELD_MS = 950L
private const val KARAOKE_HELD_GROW = 0.042f

/** A word's paint area: its line box plus a little room for overhangs. */
private fun karaokeWordRect(bounds: Rect): Rect =
    Rect(bounds.left - 2f, bounds.top - 4f, bounds.right + 2f, bounds.bottom + 4f)

private fun karaokeSmoothstep(t: Float): Float {
    val x = t.coerceIn(0f, 1f)
    return x * x * (3f - 2f * x)
}

/** How far before a line starts the column moves to it and enlarges it (animated lyrics). */
internal const val LYRICS_SCROLL_AHEAD_MS = 270L
private const val LYRICS_IDLE_SCALE = 0.94f
private const val LYRICS_SCROLL_DURATION_MS = 600f
private const val LYRICS_SCROLL_STAGGER_MS = 42f
private val LyricsEmphasizedEasing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
private val LyricsOutCubicEasing = CubicBezierEasing(0.33f, 1f, 0.68f, 1f)

/**
 * The desktop's cascading scroll. The list jumps to the new line at once; each kick then holds
 * every line back by the jumped distance and lets it glide home, lines further below the new
 * line starting a little later (up to 7 steps), so the column flows like a wave.
 */
@Stable
internal class LyricsScrollCascade {
    private class Kick(val dy: Float, val anchorIndex: Int, val startNanos: Long)

    private var kicks: List<Kick> = emptyList()
    private val frameNanos = mutableLongStateOf(0L)
    private var loop: Job? = null

    fun kick(dy: Float, anchorIndex: Int, scope: CoroutineScope) {
        val now = System.nanoTime()
        kicks = kicks.filter { !it.isDone(now) } + Kick(dy, anchorIndex, now)
        frameNanos.longValue = now
        if (loop?.isActive == true) return
        loop = scope.launch {
            while (kicks.isNotEmpty()) {
                withFrameNanos { }
                val t = System.nanoTime()
                kicks = kicks.filter { !it.isDone(t) }
                frameNanos.longValue = t
            }
        }
    }

    /** Vertical offset for the row at [index]; read it in a graphics layer. */
    fun offsetFor(index: Int): Float {
        val now = frameNanos.longValue
        var offset = 0f
        for (k in kicks) {
            val delay = (index - k.anchorIndex + 1).coerceIn(0, 7) * LYRICS_SCROLL_STAGGER_MS
            val elapsed = (now - k.startNanos) / 1_000_000f - delay
            val t = (elapsed / LYRICS_SCROLL_DURATION_MS).coerceIn(0f, 1f)
            offset += k.dy * (1f - LyricsEmphasizedEasing.transform(t))
        }
        return offset
    }

    private fun Kick.isDone(now: Long): Boolean =
        (now - startNanos) / 1_000_000f > LYRICS_SCROLL_DURATION_MS + 7 * LYRICS_SCROLL_STAGGER_MS
}

private val StandaloneLetterScripts = setOf(
    Character.UnicodeScript.LATIN,
    Character.UnicodeScript.CYRILLIC,
    Character.UnicodeScript.GREEK,
    Character.UnicodeScript.COMMON,
    Character.UnicodeScript.INHERITED
)

/** True when every letter can be drawn on its own without breaking joined or stacked glyphs. */
internal fun karaokeLettersStandAlone(word: String): Boolean {
    var i = 0
    while (i < word.length) {
        val cp = word.codePointAt(i)
        if (Character.UnicodeScript.of(cp) !in StandaloneLetterScripts) return false
        i += Character.charCount(cp)
    }
    return true
}


/**
 * Adds empty "instrumental" lines where the lyrics pause, for sources that list only sung lines.
 * An empty line shows the gap dots and becomes the current line, so the lines around it blur
 * like they do for LRCLIB lyrics. Lyrics that already contain empty lines are left unchanged.
 */
internal fun withInstrumentalBreaks(lines: List<SyncedLine>): List<SyncedLine> {
    if (lines.isEmpty() || lines.any { it.line.isBlank() }) return lines
    val result = ArrayList<SyncedLine>(lines.size + 8)
    // Intro: singing starts well after the song does.
    if (lines.first().time >= INSTRUMENTAL_INTRO_MIN_MS) result += SyncedLine(time = 0, line = "")
    lines.forEachIndexed { index, line ->
        result += line
        val next = lines.getOrNull(index + 1) ?: return@forEachIndexed
        val sungEnd = estimatedSungEndMs(line)
        val gapStart = sungEnd + INSTRUMENTAL_GAP_LEAD_MS
        // Without word timing the line's end is a guess, so ask for a longer pause before
        // calling it instrumental: the dots must never show while a slow line is still sung.
        val minGap = if (line.words.isNullOrEmpty()) INSTRUMENTAL_GAP_MIN_GUESSED_MS else INSTRUMENTAL_GAP_MIN_MS
        if (next.time - gapStart >= minGap) {
            result += SyncedLine(time = gapStart.toInt(), line = "")
        }
    }
    return result
}

/** When a line's singing ends: last word start + a word's length, or a length guess from its text. */
private fun estimatedSungEndMs(line: SyncedLine): Long {
    val lastWord = line.words?.maxOfOrNull { it.time.toLong() }
    if (lastWord != null) return lastWord + INSTRUMENTAL_LAST_WORD_MS
    val chars = sanitizeLyricLineText(line.line).length
    return line.time.toLong() + (chars * 110L).coerceIn(2_500L, 8_000L)
}

private const val INSTRUMENTAL_INTRO_MIN_MS = 4_000
private const val INSTRUMENTAL_GAP_MIN_MS = 5_000L
private const val INSTRUMENTAL_GAP_MIN_GUESSED_MS = 7_000L
private const val INSTRUMENTAL_GAP_LEAD_MS = 600L
private const val INSTRUMENTAL_LAST_WORD_MS = 900L

/** The line text plus where each timed word sits in it. */
internal data class KaraokeText(val text: String, val ranges: List<IntRange?>)

/**
 * Places each timed word in the line's own text so spacing and punctuation stay exactly as
 * written. If the words cannot all be found in order, the text is rebuilt from the words.
 */
internal fun resolveKaraokeText(lineText: String, words: List<SyncedWord>): KaraokeText {
    var cursor = 0
    var missing = 0
    val ranges = ArrayList<IntRange?>(words.size)
    for (word in words) {
        val index = lineText.indexOf(word.word, cursor)
        if (index < 0) {
            ranges += null
            missing++
        } else {
            ranges += index until index + word.word.length
            cursor = index + word.word.length
        }
    }
    if (lineText.isNotBlank() && missing == 0) return KaraokeText(lineText, ranges)

    val builder = StringBuilder()
    val built = ArrayList<IntRange?>(words.size)
    words.forEachIndexed { index, word ->
        if (index > 0 && word.startsNewWord) builder.append(' ')
        val start = builder.length
        builder.append(word.word)
        built += start until builder.length
    }
    return KaraokeText(builder.toString(), built)
}

@Composable
fun PlainLyricsLine(
    line: String,
    style: TextStyle,
    lyricsAlignment: String = "left",
    showTranslation: Boolean = true,
    showRomanization: Boolean = true,
    modifier: Modifier = Modifier
) {
    val sanitizedLines = remember(line) { line.split("\n") }
    val primaryText = remember(sanitizedLines) { if (sanitizedLines.isNotEmpty()) sanitizeLyricLineText(sanitizedLines[0]) else "" }

    val isRomanizedScript = remember(primaryText) {
        MultiLangRomanizer.isScriptThatNeedsRomanization(primaryText)
    }

    val translationText = remember(sanitizedLines, primaryText, isRomanizedScript) {
        if (sanitizedLines.size > 1) {
            val firstExtra = sanitizedLines[1]
            val rest = if (sanitizedLines.size > 2) sanitizedLines.drop(2).joinToString("\n") { sanitizeLyricLineText(it) } else ""
            
            val isLatin = firstExtra.any { it.code in 32..126 } 
            val isFirstRomanization = isRomanizedScript && isLatin

            if (isFirstRomanization) rest else sanitizedLines.drop(1).joinToString("\n") { sanitizeLyricLineText(it) }
        } else ""
    }

    val romanizationText = remember(sanitizedLines, primaryText, isRomanizedScript) {
         if (sanitizedLines.size > 1) {
            val firstExtra = sanitizedLines[1]
            val isLatin = firstExtra.any { it.code in 32..126 } 
            val isFirstRomanization = isRomanizedScript && isLatin
            
            if (isFirstRomanization) sanitizeLyricLineText(firstExtra) else ""
        } else ""
    }
    val textAlign = when (lyricsAlignment) {
        "center" -> TextAlign.Center
        "right" -> TextAlign.Right
        else -> TextAlign.Left
    }

    val horizontalAlignment = when (lyricsAlignment) {
        "center" -> Alignment.CenterHorizontally
        "right" -> Alignment.End
        else -> Alignment.Start
    }

    val translationStyle = remember(style) {
        style.copy(
            fontSize = (style.fontSize.value * 0.75f).sp,
            fontWeight = FontWeight.Normal
        )
    }
    val translationColor = LocalContentColor.current.copy(alpha = 0.45f)

    Column(modifier = modifier, horizontalAlignment = horizontalAlignment) {
        if (primaryText.isNotBlank()) {
            Text(text = primaryText, style = style, color = LocalContentColor.current.copy(alpha = 0.7f), textAlign = textAlign)

            if (showRomanization && romanizationText.isNotBlank()) {
                Text(
                    text = romanizationText,
                    style = translationStyle,
                    color = translationColor,
                    textAlign = textAlign,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            if (showTranslation && translationText.isNotBlank()) {
                Text(
                    text = translationText,
                    style = translationStyle,
                    color = translationColor,
                    textAlign = textAlign,
                    modifier = Modifier.padding(top = if (showRomanization && romanizationText.isNotBlank()) 2.dp else 4.dp)
                )
            }
        }
    }
}

private val LeadingTagRegex = Regex("^v\\d+:\\s*", RegexOption.IGNORE_CASE)

internal fun sanitizeLyricLineText(raw: String): String =
    LyricsUtils.stripLrcTimestamps(raw).replace(LeadingTagRegex, "").trimStart()

internal fun sanitizeSyncedWords(words: List<SyncedWord>): List<SyncedWord> =
    buildList {
        words.forEachIndexed { index, word ->
            val sanitized = if (index == 0) LeadingTagRegex.replace(word.word, "") else word.word
            val normalized = sanitized.trim()
            if (normalized.isEmpty()) return@forEachIndexed

            add(
                word.copy(
                    word = normalized,
                    startsNewWord = if (isEmpty()) true else word.startsNewWord
                )
            )
        }
    }

internal data class SyncedWordCluster(
    val startIndex: Int,
    val words: List<SyncedWord>
)

internal fun clusterSyncedWords(words: List<SyncedWord>): List<SyncedWordCluster> {
    if (words.isEmpty()) return emptyList()

    val clusters = mutableListOf<SyncedWordCluster>()
    var currentWords = mutableListOf<SyncedWord>()
    var currentStartIndex = 0

    words.forEachIndexed { index, word ->
        if (word.startsNewWord && currentWords.isNotEmpty()) {
            clusters += SyncedWordCluster(startIndex = currentStartIndex, words = currentWords.toList())
            currentWords = mutableListOf()
            currentStartIndex = index
        } else if (currentWords.isEmpty()) {
            currentStartIndex = index
        }

        currentWords += word
    }

    if (currentWords.isNotEmpty()) {
        clusters += SyncedWordCluster(startIndex = currentStartIndex, words = currentWords.toList())
    }

    return clusters
}

internal fun normalizeWordEndTime(
    currentWordTimeMs: Long,
    nextWordTimeMs: Long,
    lineEndTimeMs: Long
): Long {
    val minEnd = currentWordTimeMs + 1L
    val boundedLineEnd = lineEndTimeMs.coerceAtLeast(minEnd)
    return nextWordTimeMs.coerceIn(minEnd, boundedLineEnd)
}

internal fun resolveLineEndTimeMs(line: SyncedLine, nextLineStartMs: Int): Long {
    val baseEnd = nextLineStartMs.toLong()
    val lastWordStart = line.words?.maxOfOrNull { it.time.toLong() } ?: line.time.toLong()
    return maxOf(baseEnd, lastWordStart + 1L)
}

private val WordSplitRegex = Regex("\\s+")

/**
 * Line-synced lyrics (most LRC sources) have no word timings. Estimate them so the line can still
 * be sung word by word: words share an estimate of how long the line is sung, weighted by length.
 * The estimate is not the whole gap to the next line, which often holds an instrumental break.
 */
internal fun synthesizeSyncedWords(
    lineText: String,
    lineStartMs: Long,
    lineEndMs: Long
): List<SyncedWord> {
    val tokens = lineText.split(WordSplitRegex).filter { it.isNotBlank() }
    if (tokens.isEmpty()) return emptyList()
    val lineDuration = (lineEndMs - lineStartMs).coerceAtLeast(1L)
    val sungDuration = minOf((lineDuration * 0.9).toLong(), tokens.size * 450L + 400L)
        .coerceAtLeast(minOf(lineDuration, 200L))
    // +2 so short words ("a", "I") still get a moment of their own.
    val weights = tokens.map { it.length + 2 }
    val total = weights.sum().toFloat()
    var sungWeight = 0
    return tokens.mapIndexed { index, token ->
        val start = lineStartMs + (sungDuration * (sungWeight / total)).toLong()
        sungWeight += weights[index]
        SyncedWord(time = start.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(), word = token, startsNewWord = true)
    }
}

/**
 * When each word finishes, for the karaoke sweep: the next word's start, and for the last word
 * the line end capped to a typical word length so it does not crawl through an instrumental gap.
 */
internal fun resolveWordEndTimes(words: List<SyncedWord>, lineEndTimeMs: Long): LongArray {
    val ends = LongArray(words.size)
    for (i in words.indices) {
        val start = words[i].time.toLong()
        val next = if (i + 1 < words.size) words[i + 1].time.toLong()
        else minOf(lineEndTimeMs, start + LAST_WORD_MAX_SWEEP_MS)
        ends[i] = normalizeWordEndTime(start, next, lineEndTimeMs)
    }
    return ends
}

private const val LAST_WORD_MAX_SWEEP_MS = 1_200L

internal fun resolveHighlightedWordIndex(
    words: List<SyncedWord>,
    positionMs: Long,
    lineStartTimeMs: Long,
    lineEndTimeMs: Long
): Int {
    if (positionMs < lineStartTimeMs || positionMs >= lineEndTimeMs) return -1
    return words.indexOfLast { it.time.toLong() <= positionMs }
}

internal fun resolveSeekPositionMs(
    lineTimeMs: Long,
    lyricsSyncOffsetMs: Int
): Long = (lineTimeMs - lyricsSyncOffsetMs.toLong()).coerceAtLeast(0L)

internal data class HighlightZoneMetrics(
    val topPadding: Dp,
    val bottomPadding: Dp,
    val zoneHeight: Dp,
    val centerFromTop: Dp
)

internal fun calculateHighlightMetrics(
    containerHeight: Dp,
    highlightZoneFraction: Float,
    highlightOffset: Dp
): HighlightZoneMetrics {
    val container = containerHeight.value
    val zoneHeight = (containerHeight * highlightZoneFraction).value.coerceAtLeast(0f)
    val offset = highlightOffset.value
    val minCenter = zoneHeight / 2f
    val maxCenter = (container - zoneHeight / 2f).coerceAtLeast(minCenter)
    val unclampedCenter = container / 2f - offset
    val center = unclampedCenter.coerceIn(minCenter, maxCenter)
    val topPadding = (center - zoneHeight / 2f).coerceAtLeast(0f)
    val bottomPadding = (container - center - zoneHeight / 2f).coerceAtLeast(0f)

    return HighlightZoneMetrics(
        topPadding = topPadding.dp,
        bottomPadding = bottomPadding.dp,
        zoneHeight = zoneHeight.dp,
        centerFromTop = center.dp
    )
}

internal fun highlightSnapOffsetPx(
    viewportHeight: Int,
    itemSize: Int,
    highlightOffsetPx: Float
): Int {
    if (viewportHeight <= 0 || itemSize <= 0) return 0
    if (itemSize >= viewportHeight) return 0
    val viewport = viewportHeight.toFloat()
    val halfItem = itemSize / 2f
    val targetCenter = (viewport / 2f) - highlightOffsetPx
    val clampedCenter = targetCenter.coerceIn(halfItem, viewport - halfItem)
    return (clampedCenter - halfItem).roundToInt()
}

internal suspend fun animateToSnapIndex(
    listState: LazyListState,
    layoutInfo: SnapperLayoutInfo,
    targetIndex: Int,
    animationSpec: AnimationSpec<Float>
) {
    val distance = layoutInfo.distanceToIndexSnap(targetIndex)
    if (distance == 0) return

    listState.scroll {
        var previous = 0f
        AnimationState(initialValue = 0f).animateTo(
            targetValue = distance.toFloat(),
            animationSpec = animationSpec
        ) {
            val delta = value - previous
            val consumed = scrollBy(delta)
            previous = value
            if (abs(delta - consumed) > 0.5f) cancelAnimation()
        }
    }
}

internal suspend fun snapToSnapIndex(
    listState: LazyListState,
    layoutInfo: SnapperLayoutInfo,
    targetIndex: Int
) {
    val distance = layoutInfo.distanceToIndexSnap(targetIndex)
    if (distance == 0) return

    listState.scroll {
        scrollBy(distance.toFloat())
    }
}

internal fun resolveCurrentLineIndex(
    lines: List<SyncedLine>,
    position: Long
): Int {
    if (lines.isEmpty()) return -1

    return lines.withIndex().lastOrNull { (index, line) ->
        val nextTime = lines.getOrNull(index + 1)?.time ?: Int.MAX_VALUE
        val lineEndTime = resolveLineEndTimeMs(line, nextTime)
        position in line.time.toLong()..<lineEndTime
    }?.index ?: -1
}

@Composable
private fun LyricsTrackInfo(
    song: Song?,
    modifier: Modifier = Modifier,
    backgroundColor: Color,
    contentColor: Color,
    isPlaying: Boolean
) {
    if (song == null) return

    val albumShape = CircleShape

    // Helper state to stop rotation when paused, but we want it to pause in place?
    // Using infiniteTransition.animateFloat will reset on recomposition if spec changes or stops.
    // For a realistic vinyl pause, we need a manual Animatable that loops.
    // But for simplicity requested: "Animate the cover art to rotate... when music is playing".
    // If we just use conditional Modifier.graphicsLayer rotation, it might jump.
    // Let's use a simpler approach: if isPlaying, rotate.
    
    // Better approach for pausing rotation in place is non-trivial without a dedicated running time state.
    // Given the constraints, I will use a simple AnimatedVisibility or just let it reset, OR
    // use a monotonic clock if possible.
    // Let's stick to infinite transition for running, and maybe 0f for static?
    // Actually, user said "simulate a vinyl record". This implies continuous storage of rotation?
    // I'll try to implement continuous rotation.
    
    val currentRotation = remember { Animatable(0f) }
    
    LaunchedEffect(isPlaying) {
        if (isPlaying) {
            // Spin forever. 8s per revolution halves the effective per-second animation work
            // vs the original 4s cadence — visually still clearly a rotating "vinyl", but
            // drives fewer Compose invalidations during long listening sessions.
            while (true) {
                currentRotation.animateTo(
                    targetValue = currentRotation.value + 360f,
                    animationSpec = tween(8000, easing = LinearEasing)
                )
            }
        } else {
             currentRotation.stop()
        }
    }

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        SmartImage(
            model = song.albumArtUriString ?: R.drawable.rounded_album_24,
            shape = albumShape,
            contentDescription = stringResource(R.string.ui_label_cover_art),
            modifier = Modifier
                .size(66.dp)
                .padding(6.dp)
                .graphicsLayer {
                    rotationZ = currentRotation.value % 360f
                }
                .clip(albumShape),
            contentScale = ContentScale.Crop
        )

        Column(
            modifier = Modifier
                .weight(1f, fill = false) // Allow shrinking if content is small
                .padding(vertical = 6.dp)
                .padding(end = 6.dp),
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = song.title,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    color = contentColor,
                    //textGeometricTransform = TextGeometricTransform(scaleX = (0.9f)),
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = song.displayArtist,
                style = MaterialTheme.typography.bodyMedium.copy(
                    color = contentColor.copy(alpha = 0.7f),
                    //textGeometricTransform = TextGeometricTransform(scaleX = (0.9f)),
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        PlayingEqIcon(
            modifier = Modifier
                .padding(start = 8.dp, end = 18.dp)
                .size(width = 18.dp, height = 16.dp),
            color = contentColor,
            isPlaying = isPlaying
        )
    }
}

/**
 * Describes the top / bottom "dissolve" zones of the lyrics viewport. Inside [topSolidPx] /
 * [bottomSolidPx] (measured from the viewport edge) a line is fully hidden; over the following
 * fade distance it progressively sharpens and fades back in.
 */
@androidx.compose.runtime.Immutable
data class LyricsEdgeBlurSpec(
    val topSolidPx: Float,
    val topFadePx: Float,
    val bottomSolidPx: Float,
    val bottomFadePx: Float,
    val maxBlurPx: Float
)

private class EdgeBlurCache {
    var radius = -1f
    var effect: androidx.compose.ui.graphics.RenderEffect? = null
    fun effectFor(radiusPx: Float): androidx.compose.ui.graphics.RenderEffect? {
        // 1.5 px steps: smooth to the eye while reusing the RenderEffect between frames.
        val q = (radiusPx / 1.5f).roundToInt() * 1.5f
        if (q < 0.75f) {
            radius = -1f; effect = null; return null
        }
        if (q != radius || effect == null) {
            radius = q
            effect = androidx.compose.ui.graphics.BlurEffect(q, q, androidx.compose.ui.graphics.TileMode.Decal)
        }
        return effect
    }
}

/**
 * Progressive edge blur for a lazy list item: as the item approaches the header pill or the
 * playback controls it fades out and blurs smoothly (draw phase only, no recomposition).
 */
@Composable
internal fun Modifier.lyricsEdgeBlur(
    listState: LazyListState,
    index: Int,
    spec: LyricsEdgeBlurSpec
): Modifier {
    val cache = remember { EdgeBlurCache() }
    val blurSupported = android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S
    return this.graphicsLayer {
        val info = listState.layoutInfo
        val item = info.visibleItemsInfo.firstOrNull { it.index == index }
        if (item == null) {
            alpha = 1f
            renderEffect = null
            return@graphicsLayer
        }
        // Physical y of the item's centre inside the viewport.
        val viewportHeight = (info.viewportEndOffset - info.viewportStartOffset).toFloat()
        val centerY = (item.offset - info.viewportStartOffset) + item.size / 2f
        val fromBottom = viewportHeight - centerY

        fun edgeFactor(distance: Float, solid: Float, fade: Float): Float {
            if (fade <= 0f) return 0f
            val t = ((distance - solid) / fade).coerceIn(0f, 1f)
            // Smoothstep -> 1 at the edge, 0 once fully clear of the zone.
            val s = t * t * (3f - 2f * t)
            return 1f - s
        }

        val f = maxOf(
            edgeFactor(centerY, spec.topSolidPx, spec.topFadePx),
            edgeFactor(fromBottom, spec.bottomSolidPx, spec.bottomFadePx)
        )
        alpha = 1f - f * f
        renderEffect = if (blurSupported && spec.maxBlurPx > 0f && f > 0f) {
            cache.effectFor(spec.maxBlurPx * f)
        } else {
            null
        }
    }
}
