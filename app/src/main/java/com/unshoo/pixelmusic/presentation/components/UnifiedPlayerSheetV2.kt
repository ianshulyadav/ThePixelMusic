package com.unshoo.pixelmusic.presentation.components

import android.widget.Toast
import com.unshoo.pixelmusic.presentation.components.ExpressiveOfflineDialog
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.MutatorMutex
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.ui.layout.layout
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.media3.common.util.UnstableApi
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import com.unshoo.pixelmusic.data.model.Song
import com.unshoo.pixelmusic.data.preferences.sanitizeNavBarCornerRadius
import com.unshoo.pixelmusic.presentation.components.player.FullPlayerAtmosphereBackground
import com.unshoo.pixelmusic.presentation.components.scoped.PlayerAlbumNavigationEffect
import com.unshoo.pixelmusic.presentation.components.scoped.PlayerArtistNavigationEffect
import com.unshoo.pixelmusic.presentation.components.scoped.PlayerSheetPredictiveBackHandler
import com.unshoo.pixelmusic.presentation.components.scoped.QueueSheetRuntimeEffects
import com.unshoo.pixelmusic.presentation.components.scoped.SheetMotionController
import com.unshoo.pixelmusic.presentation.components.scoped.miniPlayerDismissHorizontalGesture
import com.unshoo.pixelmusic.presentation.components.scoped.playerSheetVerticalDragGesture
import com.unshoo.pixelmusic.presentation.components.scoped.rememberFullPlayerCompositionPolicy
import com.unshoo.pixelmusic.presentation.components.scoped.rememberCastSheetState
import com.unshoo.pixelmusic.presentation.components.scoped.rememberFullPlayerVisualState
import com.unshoo.pixelmusic.presentation.components.scoped.rememberMiniPlayerDismissGestureHandler
import com.unshoo.pixelmusic.presentation.components.scoped.rememberQueueSheetState
import com.unshoo.pixelmusic.presentation.components.scoped.rememberSheetActionHandlers
import com.unshoo.pixelmusic.presentation.components.scoped.rememberSheetBackAndDragState
import com.unshoo.pixelmusic.presentation.components.scoped.rememberSheetInteractionState
import com.unshoo.pixelmusic.presentation.components.scoped.rememberSheetModalOverlayController
import com.unshoo.pixelmusic.presentation.components.scoped.rememberSheetOverlayState
import com.unshoo.pixelmusic.presentation.components.scoped.rememberSheetThemeState
import com.unshoo.pixelmusic.presentation.components.scoped.rememberSheetVisualState
import com.unshoo.pixelmusic.presentation.viewmodel.PlayerSheetState
import com.unshoo.pixelmusic.presentation.viewmodel.PlayerViewModel
import com.unshoo.pixelmusic.ui.theme.LocalPixelMusicDarkTheme
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

private data class PlayerUiSheetSliceV2(
    val currentQueueSourceName: String = "",
    val preparingSongId: String? = null
)

/**
 * V2 real host: no longer delegates to the legacy `UnifiedPlayerSheet`.
 *
 * This path keeps behavior parity, but now owns its own runtime wiring so we can
 * profile and optimize V2 independently while preserving the Experimental switch.
 */
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun UnifiedPlayerSheetV2(
    playerViewModel: PlayerViewModel,
    sheetCollapsedTargetY: Float,
    containerHeight: Dp,
    collapsedStateHorizontalPadding: Dp = 12.dp,
    /** Landscape: explicit start/end insets of the collapsed mini player (docks it bottom-end). */
    collapsedStartPaddingOverride: Dp? = null,
    collapsedEndPaddingOverride: Dp? = null,
    navController: NavHostController,
    hideMiniPlayer: Boolean = false,
    isNavBarHidden: Boolean = false,
    inlineDockProgressProvider: () -> Float = { 0f },
    isInlineDockActive: Boolean = false,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val latestContext by rememberUpdatedState(context)
    var showNoInternetDialog by remember { mutableStateOf(false) }

    // MediaStore write-permission launcher (for metadata editing without MANAGE_EXTERNAL_STORAGE)
    val writePermissionLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        playerViewModel.onWritePermissionResult(result.resultCode == android.app.Activity.RESULT_OK)
    }

    // MediaStore delete-permission launcher (system delete confirmation dialog)
    val deletePermissionLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        playerViewModel.onDeletePermissionResult(result.resultCode == android.app.Activity.RESULT_OK)
    }

    LaunchedEffect(playerViewModel, lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            launch {
                playerViewModel.toastEvents.collect { message ->
                    Toast.makeText(latestContext, message, Toast.LENGTH_SHORT).show()
                }
            }
            launch {
                playerViewModel.showNoInternetDialog.collect {
                    showNoInternetDialog = true
                }
            }
            launch {
                playerViewModel.writePermissionRequest.collect { intentSender ->
                    writePermissionLauncher.launch(
                        androidx.activity.result.IntentSenderRequest.Builder(intentSender).build()
                    )
                }
            }
            launch {
                playerViewModel.deletePermissionRequest.collect { intentSender ->
                    deletePermissionLauncher.launch(
                        androidx.activity.result.IntentSenderRequest.Builder(intentSender).build()
                    )
                }
            }
        }
    }

    if (showNoInternetDialog) {
        ExpressiveOfflineDialog(
            onDismiss = { showNoInternetDialog = false },
            onRetry = {
                 playerViewModel.refreshLocalConnectionInfo()
                 showNoInternetDialog = false
            }
        )
    }

    val infrequentPlayerStateReference = playerViewModel.stablePlayerState.collectAsStateWithLifecycle()
    val infrequentPlayerState = infrequentPlayerStateReference.value
    val currentBackStackEntry by navController.currentBackStackEntryAsState()

    val currentPositionState = playerViewModel.currentPlaybackPosition.collectAsStateWithLifecycle()
    val remotePositionState = playerViewModel.remotePosition.collectAsStateWithLifecycle()
    val isRemotePlaybackActive by playerViewModel.isRemotePlaybackActive.collectAsStateWithLifecycle()
    val positionToDisplayProvider = remember(isRemotePlaybackActive) {
        {
            if (isRemotePlaybackActive) remotePositionState.value
            else currentPositionState.value
        }
    }

    val isFavorite by playerViewModel.isCurrentSongFavorite.collectAsStateWithLifecycle()

    val playerUiSheetSlice by remember {
        playerViewModel.playerUiState
            .map { state ->
                PlayerUiSheetSliceV2(
                    currentQueueSourceName = state.currentQueueSourceName,
                    preparingSongId = state.preparingSongId
                )
            }
            .distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = PlayerUiSheetSliceV2())
    val currentQueueSourceName = playerUiSheetSlice.currentQueueSourceName
    val preparingSongId = playerUiSheetSlice.preparingSongId

    val currentSheetContentState by playerViewModel.sheetState.collectAsStateWithLifecycle()
    val predictiveBackCollapseProgress = playerViewModel.predictiveBackCollapseFraction.collectAsStateWithLifecycle()

    val playerConfig by playerViewModel.playerConfigSlice.collectAsStateWithLifecycle()
    val navBarCornerRadius = sanitizeNavBarCornerRadius(playerConfig.navBarCornerRadius)
    val navBarStyle = playerConfig.navBarStyle
    val carouselStyle = playerConfig.carouselStyle
    val fullPlayerLoadingTweaks = playerConfig.fullPlayerLoadingTweaks
    val tapBackgroundClosesPlayer = playerConfig.tapBackgroundClosesPlayer
    val useSmoothCorners = playerConfig.useSmoothCorners
    val playerThemePreference = playerConfig.playerThemePreference

    val density = LocalDensity.current
    val configuration = LocalConfiguration.current
    val scope = rememberCoroutineScope()

    val offsetAnimatable = remember { Animatable(0f) }
    val screenWidthPx = remember(configuration, density) {
        with(density) { configuration.screenWidthDp.dp.toPx() }
    }
    val dismissThresholdPx = remember(screenWidthPx) { screenWidthPx * 0.4f }
    val swipeDismissProgress = remember(dismissThresholdPx) {
        derivedStateOf {
            if (dismissThresholdPx == 0f) 0f
            else (abs(offsetAnimatable.value) / dismissThresholdPx).coerceIn(0f, 1f)
        }
    }

    val screenHeightPx = remember(configuration, density) {
        with(density) { configuration.screenHeightDp.dp.toPx() }
    }
    val miniPlayerContentHeightPx = remember { with(density) { MiniPlayerHeight.toPx() } }

    val isCastConnecting by playerViewModel.isCastConnecting.collectAsStateWithLifecycle()
    val isMiniPlayerDismissing by playerViewModel.isMiniPlayerDismissing.collectAsStateWithLifecycle()
    val showDismissUndoBar by remember {
        playerViewModel.playerUiState
            .map { it.showDismissUndoBar }
            .distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = false)
    val showPlayerContentArea by remember(
        infrequentPlayerState.currentSong,
        preparingSongId,
        isCastConnecting,
        isMiniPlayerDismissing,
        showDismissUndoBar
    ) {
        derivedStateOf {
            !showDismissUndoBar &&
                !isMiniPlayerDismissing &&
                (infrequentPlayerState.currentSong != null || preparingSongId != null || isCastConnecting)
        }
    }

    val morphControlsEnabled by rememberBooleanPreference(
        context = LocalContext.current,
        key = UiEffectPreferenceKeys.FULL_PLAYER_MORPH_CONTROLS,
        default = true
    )
    val inlineDockMorphSource = com.unshoo.pixelmusic.presentation.components.player.LocalInlineDockMorphSource.current
    val playerContentExpansionFraction = playerViewModel.playerContentExpansionFraction
    val playerSheetDockBounceFraction = remember { Animatable(0f) }
    val visualOvershootScaleY = remember { Animatable(1f) }
    val initialFullPlayerOffsetY = remember(density) { with(density) { 24.dp.toPx() } }
    // When morph is on, use the critically-damped physical spring so shared elements glide 1:1.
    // When morph is off, use 320ms Emphasized Decelerate open and a slightly slower 380ms close.
    val sheetExpandAnimationSpec = remember(morphControlsEnabled) {
        if (morphControlsEnabled) {
            spring<Float>(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = 340f,
                visibilityThreshold = 0.5f
            )
        } else {
            tween<Float>(
                durationMillis = 320,
                easing = CubicBezierEasing(0.2f, 0.0f, 0.0f, 1.0f)
            )
        }
    }
    val sheetFractionAnimationSpec = remember(morphControlsEnabled) {
        if (morphControlsEnabled) {
            spring<Float>(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = 340f,
                visibilityThreshold = 0.001f
            )
        } else {
            tween<Float>(
                durationMillis = 320,
                easing = CubicBezierEasing(0.2f, 0.0f, 0.0f, 1.0f)
            )
        }
    }
    val sheetCollapseAnimationSpec = remember(morphControlsEnabled, sheetExpandAnimationSpec) {
        if (morphControlsEnabled) {
            sheetExpandAnimationSpec
        } else {
            tween<Float>(
                durationMillis = 380,
                easing = CubicBezierEasing(0.25f, 0.0f, 0.1f, 1.0f)
            )
        }
    }
    val activeDockBounceFraction = if (morphControlsEnabled) playerSheetDockBounceFraction else null
    val sheetAnimationMutex = remember { MutatorMutex() }
    val sheetExpandedTargetY = 0f
    val initialY =
        if (currentSheetContentState == PlayerSheetState.COLLAPSED) sheetCollapsedTargetY
        else sheetExpandedTargetY
    val currentSheetTranslationY = remember { Animatable(initialY) }
    val sheetMotionController = remember(
        currentSheetTranslationY,
        playerContentExpansionFraction,
        activeDockBounceFraction,
        sheetAnimationMutex,
        sheetExpandAnimationSpec,
        sheetFractionAnimationSpec
    ) {
        SheetMotionController(
            translationY = currentSheetTranslationY,
            expansionFraction = playerContentExpansionFraction,
            dockBounceFraction = activeDockBounceFraction,
            mutex = sheetAnimationMutex,
            defaultAnimationSpec = sheetExpandAnimationSpec,
            fractionAnimationSpec = sheetFractionAnimationSpec,
            expandedY = sheetExpandedTargetY
        )
    }

    PlayerArtistNavigationEffect(
        navController = navController,
        sheetCollapsedTargetY = sheetCollapsedTargetY,
        sheetMotionController = sheetMotionController,
        playerViewModel = playerViewModel
    )
    PlayerAlbumNavigationEffect(
        navController = navController,
        sheetCollapsedTargetY = sheetCollapsedTargetY,
        sheetMotionController = sheetMotionController,
        playerViewModel = playerViewModel
    )

    val fullPlayerVisualState = rememberFullPlayerVisualState(
        expansionFraction = playerContentExpansionFraction,
        initialOffsetY = initialFullPlayerOffsetY
    )
    val fullPlayerCompositionPolicy = rememberFullPlayerCompositionPolicy(
        currentSongId = infrequentPlayerState.currentSong?.id,
        currentSheetState = currentSheetContentState,
        expansionFraction = playerContentExpansionFraction
    )
    val shouldRenderFullPlayer = fullPlayerCompositionPolicy.shouldRenderFullPlayer

    suspend fun animatePlayerSheet(
        targetExpanded: Boolean,
        animationSpec: androidx.compose.animation.core.AnimationSpec<Float>? = null,
        initialVelocity: Float = 0f
    ) {
        val resolvedSpec = animationSpec ?: if (targetExpanded) sheetExpandAnimationSpec else sheetCollapseAnimationSpec
        sheetMotionController.animateTo(
            targetExpanded = targetExpanded,
            canExpand = showPlayerContentArea,
            collapsedY = sheetCollapsedTargetY,
            animationSpec = resolvedSpec,
            initialVelocity = initialVelocity
        )
    }

    LaunchedEffect(sheetCollapsedTargetY, sheetMotionController) {
        sheetMotionController.syncToExpansion(sheetCollapsedTargetY)
    }

    // A restored sheet can retain its previous expansion after losing its song.
    // Reconcile visibility even when the requested sheet state hasn't changed.
    LaunchedEffect(showPlayerContentArea, currentSheetContentState, sheetMotionController) {
        if (!showPlayerContentArea) {
            sheetMotionController.snapCollapsed(sheetCollapsedTargetY)
            return@LaunchedEffect
        }
        val targetExpanded = currentSheetContentState == PlayerSheetState.EXPANDED
        if (targetExpanded) {
            // When expanding, no spring bounce/oscillation and no scale distortion
            visualOvershootScaleY.snapTo(1f)
            animatePlayerSheet(
                targetExpanded = true,
                animationSpec = sheetExpandAnimationSpec
            )
        } else {
            // When collapsing, keep scale stable at 1f so shape doesn't jump or glitch on settle
            visualOvershootScaleY.snapTo(1f)
            animatePlayerSheet(
                targetExpanded = false,
                animationSpec = sheetCollapseAnimationSpec
            )
        }
    }

    val sheetVisualState = rememberSheetVisualState(
        showPlayerContentArea = showPlayerContentArea,
        collapsedStateHorizontalPadding = collapsedStateHorizontalPadding,
        collapsedStartPaddingOverride = collapsedStartPaddingOverride,
        collapsedEndPaddingOverride = collapsedEndPaddingOverride,
        predictiveBackCollapseProgress = predictiveBackCollapseProgress,
        currentSheetContentState = currentSheetContentState,
        playerContentExpansionFraction = playerContentExpansionFraction,
        playerSheetDockBounceFraction = activeDockBounceFraction,
        containerHeight = containerHeight,
        currentSheetTranslationY = currentSheetTranslationY,
        sheetCollapsedTargetY = sheetCollapsedTargetY,
        navBarStyle = navBarStyle,
        navBarCornerRadiusDp = navBarCornerRadius.dp,
        isNavBarHidden = isNavBarHidden,
        isPlaying = infrequentPlayerState.isPlaying,
        hasCurrentSong = infrequentPlayerState.currentSong != null,
        swipeDismissProgress = swipeDismissProgress
    )
    val currentBottomPadding = sheetVisualState.currentBottomPadding
    val playerContentAreaHeightPxProvider = sheetVisualState.playerContentAreaHeightPxProvider
    val visualSheetTranslationYProvider = sheetVisualState.visualSheetTranslationYProvider
    val overallSheetTopCornerRadiusProvider = sheetVisualState.overallSheetTopCornerRadiusProvider
    val playerContentActualBottomRadiusProvider = sheetVisualState.playerContentActualBottomRadiusProvider
    val currentHorizontalPaddingStartPxProvider = sheetVisualState.currentHorizontalPaddingStartPxProvider
    val currentHorizontalPaddingEndPxProvider = sheetVisualState.currentHorizontalPaddingEndPxProvider

    val queueSheetState = rememberQueueSheetState(
        scope = scope,
        screenHeightPx = screenHeightPx,
        density = density,
        currentBottomPadding = currentBottomPadding,
        showPlayerContentArea = showPlayerContentArea,
        currentSheetContentState = currentSheetContentState
    )
    val showQueueSheet = queueSheetState.showQueueSheet
    val allowQueueSheetInteraction = queueSheetState.allowQueueSheetInteraction
    val queueSheetOffset = queueSheetState.queueSheetOffset
    val queueHiddenOffsetPx = queueSheetState.queueHiddenOffsetPx
    val queueSheetController = queueSheetState.queueSheetController
    val onQueueSheetHeightPxChange = queueSheetState.onQueueSheetHeightPxChange

    val castSheetState = rememberCastSheetState()
    val sheetBackAndDragState = rememberSheetBackAndDragState(
        showPlayerContentArea = showPlayerContentArea,
        currentSheetContentState = currentSheetContentState
    )
    val velocityTracker = remember { VelocityTracker() }
    val sheetModalOverlayController = rememberSheetModalOverlayController(
        scope = scope,
        queueSheetController = queueSheetController,
        animationDurationMs = ANIMATION_DURATION_MS,
        onCollapsePlayerSheet = { playerViewModel.collapsePlayerSheet() }
    )
    val pendingSaveQueueOverlay = sheetModalOverlayController.pendingSaveQueueOverlay
    val selectedSongForInfo = sheetModalOverlayController.selectedSongForInfo

    val sheetOverlayState = rememberSheetOverlayState(
        density = density,
        showQueueSheet = showQueueSheet,
        screenHeightPx = screenHeightPx,
        castSheetOpenFraction = castSheetState.castSheetOpenFraction
    )
    val internalIsKeyboardVisible = sheetOverlayState.internalIsKeyboardVisible
    val bottomSheetOpenFraction = sheetOverlayState.bottomSheetOpenFraction
    val queueScrimAlpha = sheetOverlayState.queueScrimAlpha
    val isFullPlayerModalOpen by playerViewModel.isFullPlayerModalOpen.collectAsStateWithLifecycle()

    // The full-player handler is eligible only when no modal, bottom sheet, lyrics, or queue owns Back.
    // Queue, lyrics, and bottom sheets own Back hierarchically first: Bottom Sheets -> Queue/Lyrics -> FullPlayer.
    val canHandlePlayerBack = sheetBackAndDragState.predictiveBackEnabled &&
        !showQueueSheet && !isFullPlayerModalOpen && !castSheetState.showCastSheet &&
        selectedSongForInfo == null && pendingSaveQueueOverlay == null

    val sheetActionHandlers = rememberSheetActionHandlers(
        scope = scope,
        playerViewModel = playerViewModel,
        queueSheetController = queueSheetController,
        sheetModalOverlayController = sheetModalOverlayController,
    )

    val hapticFeedback = LocalHapticFeedback.current
    val miniDismissGestureHandler = rememberMiniPlayerDismissGestureHandler(
        scope = scope,
        density = density,
        hapticFeedback = hapticFeedback,
        offsetAnimatable = offsetAnimatable,
        screenWidthPx = screenWidthPx,
        onDismissPlaylistAndShowUndo = { playerViewModel.dismissPlaylistAndShowUndo() },
        onDismissStarted = { playerViewModel.setMiniPlayerDismissing(true) },
        onPrevious = { playerViewModel.previousSong() },
        onNext = { playerViewModel.nextSong() }
    )

    QueueSheetRuntimeEffects(
        queueSheetController = queueSheetController,
        queueSheetOffset = queueSheetOffset,
        queueHiddenOffsetPx = queueHiddenOffsetPx,
        showQueueSheet = showQueueSheet,
        allowQueueSheetInteraction = allowQueueSheetInteraction,
        onTopEdgeReached = {
            hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    )

    PlayerSheetPredictiveBackHandler(
        enabled = canHandlePlayerBack,
        playerViewModel = playerViewModel,
        sheetCollapsedTargetY = sheetCollapsedTargetY,
        sheetExpandedTargetY = sheetExpandedTargetY,
        sheetMotionController = sheetMotionController,
        animationDurationMs = ANIMATION_DURATION_MS,
        registrationKey = currentBackStackEntry?.id
    )

    // Keep navigation behind the player disabled for the entire modal lifetime.
    val isPlayerSheetHandlingBack =
        (currentSheetContentState == PlayerSheetState.EXPANDED && showPlayerContentArea) ||
            canHandlePlayerBack ||
            (showQueueSheet && !internalIsKeyboardVisible) ||
            isFullPlayerModalOpen ||
            castSheetState.showCastSheet ||
            selectedSongForInfo != null ||
            pendingSaveQueueOverlay != null
    SideEffect {
        playerViewModel.playerSheetBackCoordinator.updatePlayerSheetHandlingBack(isPlayerSheetHandlingBack)
    }

    LaunchedEffect(showQueueSheet) {
        playerViewModel.updateQueueSheetVisibility(showQueueSheet)
    }
    LaunchedEffect(castSheetState.showCastSheet) {
        playerViewModel.updateCastSheetVisibility(castSheetState.showCastSheet)
    }
    DisposableEffect(playerViewModel) {
        onDispose {
            playerViewModel.updateQueueSheetVisibility(false)
            playerViewModel.updateCastSheetVisibility(false)
            playerViewModel.updateFullPlayerModalOpen(false)
            playerViewModel.playerSheetBackCoordinator.updatePlayerSheetHandlingBack(false)
        }
    }

    val activePlayerSchemePair by playerViewModel.activePlayerColorSchemePair.collectAsStateWithLifecycle()
    val themedAlbumArtUri by playerViewModel.currentThemedAlbumArtUri.collectAsStateWithLifecycle()
    val isDarkTheme = LocalPixelMusicDarkTheme.current
    val currentSong = infrequentPlayerState.currentSong
    
    val colorPalette by playerViewModel.colorPalette.collectAsStateWithLifecycle()

    val sheetThemeState = rememberSheetThemeState(
        activePlayerSchemePair = activePlayerSchemePair,
        isDarkTheme = isDarkTheme,
        playerThemePreference = playerThemePreference,
        currentSong = currentSong,
        themedAlbumArtUri = themedAlbumArtUri,
        preparingSongId = preparingSongId,
        systemColorScheme = MaterialTheme.colorScheme,
        colorPalette = colorPalette
    )
    val albumColorScheme = sheetThemeState.albumColorScheme
    val miniPlayerScheme = sheetThemeState.miniPlayerScheme


    val isPreparingPlayback = sheetThemeState.isPreparingPlayback
    val miniReadyAlpha = sheetThemeState.miniReadyAlpha
    val miniAppearScale = sheetThemeState.miniAppearScale
    val playerAreaBackground = sheetThemeState.playerAreaBackground

    val sheetInteractionState = rememberSheetInteractionState(
        scope = scope,
        velocityTracker = velocityTracker,
        sheetMotionController = sheetMotionController,
        playerContentExpansionFraction = playerContentExpansionFraction,
        currentSheetTranslationY = currentSheetTranslationY,
        visualOvershootScaleY = visualOvershootScaleY,
        sheetCollapsedTargetY = sheetCollapsedTargetY,
        sheetExpandedTargetY = sheetExpandedTargetY,
        miniPlayerContentHeightPx = miniPlayerContentHeightPx,
        currentSheetContentState = currentSheetContentState,
        showPlayerContentArea = showPlayerContentArea,
        overallSheetTopCornerRadiusProvider = overallSheetTopCornerRadiusProvider,
        playerContentActualBottomRadiusProvider = playerContentActualBottomRadiusProvider,
        useSmoothCorners = useSmoothCorners,
        isDragging = sheetBackAndDragState.isDragging,
        onAnimateSheet = { targetExpanded, animationSpec, initialVelocity ->
            animatePlayerSheet(targetExpanded, animationSpec, initialVelocity)
        },
        onExpandSheetState = { playerViewModel.expandPlayerSheet() },
        onCollapseSheetState = { playerViewModel.collapsePlayerSheet() },
        onDraggingChange = sheetBackAndDragState.onDraggingChange,
        onDraggingPlayerAreaChange = sheetBackAndDragState.onDraggingPlayerAreaChange
    )

    // Native hardware rounded-rect outline (zero SW Path Mask rebuilds during corner morphing).
    // Radii are clamped to half of the shorter side and delegated via RoundedCornerShape to avoid
    // stale RenderNode outline clipping on Samsung HWUI/Vulkan when combined with sibling transforms.
    val dynamicPlayerShape = remember(
        overallSheetTopCornerRadiusProvider,
        playerContentActualBottomRadiusProvider,
        playerContentExpansionFraction,
        isInlineDockActive,
        inlineDockMorphSource,
        predictiveBackCollapseProgress,
    ) {
        object : androidx.compose.ui.graphics.Shape {
            override fun createOutline(
                size: androidx.compose.ui.geometry.Size,
                layoutDirection: androidx.compose.ui.unit.LayoutDirection,
                density: androidx.compose.ui.unit.Density
            ): androidx.compose.ui.graphics.Outline {
                val fraction = playerContentExpansionFraction.value.coerceIn(0f, 1f)
                if (isInlineDockActive && inlineDockMorphSource != null && inlineDockMorphSource.hasPill && fraction > 0.004f) {
                    val eff = (fraction * (1f - predictiveBackCollapseProgress.value)).coerceIn(0f, 1f)
                    val smooth = eff * eff * (3f - 2f * eff)
                    val posT = androidx.compose.ui.util.lerp(eff, smooth, 0.25f).coerceIn(0f, 1f)
                    val pill = inlineDockMorphSource.pillRect
                    val left = androidx.compose.ui.util.lerp(pill.left, 0f, posT).coerceIn(0f, size.width)
                    val top = androidx.compose.ui.util.lerp(pill.top, 0f, posT).coerceIn(0f, size.height)
                    val right = androidx.compose.ui.util.lerp(pill.right, size.width, posT).coerceIn(left, size.width)
                    val bottom = androidx.compose.ui.util.lerp(pill.bottom, size.height, posT).coerceIn(top, size.height)
                    val maxR = (minOf(right - left, bottom - top) * 0.5f).coerceAtLeast(0f)
                    val r = androidx.compose.ui.util.lerp(pill.height * 0.5f, 0f, posT).coerceIn(0f, maxR)
                    return androidx.compose.ui.graphics.Outline.Rounded(
                        androidx.compose.ui.geometry.RoundRect(
                            rect = androidx.compose.ui.geometry.Rect(left, top, right, bottom),
                            topLeft = androidx.compose.ui.geometry.CornerRadius(r, r),
                            topRight = androidx.compose.ui.geometry.CornerRadius(r, r),
                            bottomRight = androidx.compose.ui.geometry.CornerRadius(r, r),
                            bottomLeft = androidx.compose.ui.geometry.CornerRadius(r, r)
                        )
                    )
                }
                val maxR = (minOf(size.width, size.height) * 0.5f).coerceAtLeast(0f)
                val topRadiusPx = with(density) { overallSheetTopCornerRadiusProvider().toPx() }.coerceIn(0f, maxR)
                val targetBottomPx = with(density) { playerContentActualBottomRadiusProvider().toPx() }.coerceIn(0f, maxR)
                val bottomRadiusPx = (topRadiusPx + (targetBottomPx - topRadiusPx) * fraction).coerceIn(0f, maxR)
                return androidx.compose.ui.graphics.Outline.Rounded(
                    androidx.compose.ui.geometry.RoundRect(
                        rect = androidx.compose.ui.geometry.Rect(0f, 0f, size.width, size.height),
                        topLeft = androidx.compose.ui.geometry.CornerRadius(topRadiusPx, topRadiusPx),
                        topRight = androidx.compose.ui.geometry.CornerRadius(topRadiusPx, topRadiusPx),
                        bottomRight = androidx.compose.ui.geometry.CornerRadius(bottomRadiusPx, bottomRadiusPx),
                        bottomLeft = androidx.compose.ui.geometry.CornerRadius(bottomRadiusPx, bottomRadiusPx)
                    )
                )
            }
        }
    }

    val canBindInlineDrag = !hideMiniPlayer && showPlayerContentArea
    androidx.compose.runtime.DisposableEffect(inlineDockMorphSource, sheetInteractionState.sheetVerticalDragGestureHandler, canBindInlineDrag) {
        if (canBindInlineDrag) {
            inlineDockMorphSource?.dragHandler = sheetInteractionState.sheetVerticalDragGestureHandler
        } else {
            inlineDockMorphSource?.dragHandler = null
        }
        onDispose {
            if (inlineDockMorphSource?.dragHandler === sheetInteractionState.sheetVerticalDragGestureHandler) {
                inlineDockMorphSource.dragHandler = null
            }
        }
    }
    if (!canBindInlineDrag) return
    val latestInlineDockProvider by rememberUpdatedState(inlineDockProgressProvider)
    val dockDropPx = remember(density) { with(density) { 54.dp.toPx() } }
    if (inlineDockMorphSource != null) {
        inlineDockMorphSource.isActive = isInlineDockActive &&
            inlineDockMorphSource.hasPill &&
            inlineDockMorphSource.hasArt &&
            inlineDockMorphSource.hasPrev &&
            inlineDockMorphSource.hasPlay &&
            inlineDockMorphSource.hasNext
    }

    PlayerWindow(currentSheetContentState, playerContentExpansionFraction, sheetBackAndDragState.isDraggingPlayerArea) {

        val playerSheetSemanticsDescription = remember(
            currentSheetContentState,
            infrequentPlayerState.currentSong?.title
        ) {
            "PixelMusic player sheet ${currentSheetContentState.name.lowercase()} " +
                (infrequentPlayerState.currentSong?.title ?: "")
        }

        // Portrait: the full-width sheet blocks touches below the mini player's top edge (the
        // same as the transparent Surface it used to be). Landscape docks a narrow mini player at
        // the bottom end, so touches beside it must reach the navigation rail and the screen.
        val sheetBlocksTouchesOutsideCard = collapsedStartPaddingOverride == null && collapsedEndPaddingOverride == null
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .offset {
                    val f = playerContentExpansionFraction.value
                    val isCollapsed = currentSheetContentState == PlayerSheetState.COLLAPSED && f <= 0.01f
                    val useInlineCard = isInlineDockActive && (currentSheetContentState == PlayerSheetState.EXPANDED || f > 0.004f)
                    val dockP = latestInlineDockProvider().coerceIn(0f, 1f)
                    when {
                        // Never pop the stacked mini player above the inline dock (even on the first frame of expand).
                        useInlineCard && f <= 0.004f ->
                            IntOffset(0, screenHeightPx.roundToInt() + 2000)
                        useInlineCard ->
                            IntOffset(0, 0)
                        isCollapsed && dockP >= 0.99f ->
                            IntOffset(0, screenHeightPx.roundToInt() + 2000)
                        else ->
                            IntOffset(0, visualSheetTranslationYProvider().roundToInt())
                    }
                }
                .height(containerHeight)
                .then(
                    if (sheetBlocksTouchesOutsideCard) {
                        Modifier.pointerInput(Unit) {}
                    } else {
                        Modifier
                    }
                )
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = currentBottomPadding)
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    if (showPlayerContentArea) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                // Modifier.layout reads from pixel lambdas during the layout phase —
                                // this avoids recomposition per drag frame (unlike derivedStateOf).
                                // Layout still runs per-frame, but composition is skipped entirely.
                                .layout { measurable, constraints ->
                                    val useFullCard = isInlineDockActive && playerContentExpansionFraction.value > 0.004f
                                    val targetHeightPx = if (useFullCard) {
                                        screenHeightPx.toInt().coerceAtLeast(0)
                                    } else {
                                        playerContentAreaHeightPxProvider().toInt().coerceAtLeast(0)
                                    }
                                    val startPaddingPx = if (useFullCard) 0 else {
                                        currentHorizontalPaddingStartPxProvider().toInt().coerceAtLeast(0)
                                    }
                                    val endPaddingPx = if (useFullCard) 0 else {
                                        currentHorizontalPaddingEndPxProvider().toInt().coerceAtLeast(0)
                                    }
                                    val innerWidth = (constraints.maxWidth - startPaddingPx - endPaddingPx)
                                        .coerceAtLeast(0)
                                    val placeable = measurable.measure(
                                        constraints.copy(
                                            minWidth = innerWidth,
                                            maxWidth = innerWidth,
                                            minHeight = targetHeightPx,
                                            maxHeight = targetHeightPx
                                        )
                                    )
                                    layout(constraints.maxWidth, targetHeightPx) {
                                        placeable.placeRelative(startPaddingPx, 0)
                                    }
                                }
                                .miniPlayerDismissHorizontalGesture(
                                    enabled = currentSheetContentState == PlayerSheetState.COLLAPSED && !isInlineDockActive,
                                    handler = miniDismissGestureHandler
                                )
                                .graphicsLayer {
                                    val f = playerContentExpansionFraction.value
                                    val useInlineCard = isInlineDockActive && (currentSheetContentState == PlayerSheetState.EXPANDED || f > 0.004f)
                                    if (useInlineCard) {
                                        // Keep outer card untransformed at 1:1 window coordinates so every
                                        // shared element flies straight out of/into the inline dock pill.
                                        alpha = if (f <= 0.004f) 0f else 1f
                                        scaleX = 1f
                                        scaleY = 1f
                                        translationX = 0f
                                        translationY = 0f
                                        transformOrigin = TransformOrigin.Center
                                    } else {
                                        val isCollapsedForDock = currentSheetContentState == PlayerSheetState.COLLAPSED && f <= 0.01f
                                        val dockP = if (isCollapsedForDock) latestInlineDockProvider().coerceIn(0f, 1f) else 0f
                                        translationX = offsetAnimatable.value
                                        translationY = dockP * dockDropPx
                                        val dockAlpha = (1f - dockP * 1.6f).coerceIn(0f, 1f)
                                        alpha = miniReadyAlpha.value * dockAlpha
                                        scaleX = miniAppearScale.value * (1f - 0.22f * dockP)
                                        scaleY = visualOvershootScaleY.value * miniAppearScale.value * (1f - 0.08f * dockP)
                                        // Pivot at bottom-center: card tilts as if held at its base.
                                        transformOrigin = TransformOrigin(0.5f, 1f)
                                    }
                                }
                                .background(
                                    color = playerAreaBackground,
                                    shape = dynamicPlayerShape
                                )
                                .clip(dynamicPlayerShape)
                                .semantics {
                                    contentDescription = playerSheetSemanticsDescription
                                }
                                .playerSheetVerticalDragGesture(
                                    enabled = sheetInteractionState.canDragSheet,
                                    handler = sheetInteractionState.sheetVerticalDragGestureHandler
                                )
                                .clickable(
                                    enabled = tapBackgroundClosesPlayer || currentSheetContentState == PlayerSheetState.COLLAPSED,
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null
                                ) {
                                    playerViewModel.togglePlayerSheetState()
                                }
                        ) {
                            if (playerConfig.useBlurEffects && playerConfig.nowPlayingBlurEnabled && infrequentPlayerState.currentSong != null) {
                                FullPlayerAtmosphereBackground(
                                    currentSong = infrequentPlayerState.currentSong,
                                    albumColorScheme = albumColorScheme,
                                    isDarkTheme = isDarkTheme,
                                    expansionFractionProvider = { playerContentExpansionFraction.value },
                                    modifier = Modifier.fillMaxSize()
                                )
                            }

                            CompositionLocalProvider(LocalInlineDockTransition provides isInlineDockActive) {
                                UnifiedPlayerMiniAndFullLayers(
                                    currentSong = infrequentPlayerState.currentSong,
                                    miniPlayerScheme = miniPlayerScheme,
                                    overallSheetTopCornerRadiusProvider = overallSheetTopCornerRadiusProvider,
                                    infrequentPlayerState = infrequentPlayerState,
                                    isCastConnecting = isCastConnecting,
                                    isPreparingPlayback = isPreparingPlayback,
                                    playerContentExpansionFraction = playerContentExpansionFraction,
                                    albumColorScheme = albumColorScheme,
                                    bottomSheetOpenFraction = bottomSheetOpenFraction,
                                    fullPlayerVisualState = fullPlayerVisualState,
                                    containerHeight = containerHeight,
                                    currentQueueSourceName = currentQueueSourceName,
                                    currentSheetContentState = currentSheetContentState,
                                    carouselStyle = carouselStyle,
                                    fullPlayerLoadingTweaks = fullPlayerLoadingTweaks,
                                    isSheetDragGestureActive = sheetBackAndDragState.isDraggingPlayerArea,
                                    playerViewModel = playerViewModel,
                                    currentPositionProvider = positionToDisplayProvider,
                                    isFavorite = isFavorite,
                                    shouldRenderFullPlayer = shouldRenderFullPlayer,
                                    onShowQueueClicked = sheetActionHandlers.openQueueSheet,
                                    onQueueDragStart = sheetActionHandlers.beginQueueDrag,
                                    onQueueDrag = sheetActionHandlers.dragQueueBy,
                                    onQueueRelease = sheetActionHandlers.endQueueDrag,
                                    onShowCastClicked = castSheetState.openCastSheet
                                )
                            }
                        }
                    }
                }

                // Priority 1: Top-most Bottom Sheets & Overlays (Song Info, Save Queue)
                BackHandler(
                    enabled = (selectedSongForInfo != null || pendingSaveQueueOverlay != null) && !internalIsKeyboardVisible
                ) {
                    if (selectedSongForInfo != null) {
                        sheetActionHandlers.onSelectedSongForInfoChange(null)
                    } else if (pendingSaveQueueOverlay != null) {
                        sheetModalOverlayController.dismissSaveQueueOverlay()
                    }
                }

                // Priority 2: Queue Sheet (closes queue sheet, preserves full player)
                BackHandler(
                    enabled = showQueueSheet && selectedSongForInfo == null && pendingSaveQueueOverlay == null && !internalIsKeyboardVisible
                ) {
                    sheetActionHandlers.animateQueueSheet(false)
                }

                UnifiedPlayerQueueAndSongInfoHost(
                    albumColorScheme = albumColorScheme,
                    queueScrimAlpha = queueScrimAlpha,
                    showQueueSheet = showQueueSheet,
                    queueSheetOffset = queueSheetOffset,
                    onQueueSheetHeightPxChange = onQueueSheetHeightPxChange,
                    currentQueueSourceName = currentQueueSourceName,
                    infrequentPlayerState = infrequentPlayerState,
                    playerViewModel = playerViewModel,
                    selectedSongForInfo = selectedSongForInfo,
                    onSelectedSongForInfoChange = sheetActionHandlers.onSelectedSongForInfoChange,
                    onAnimateQueueSheet = sheetActionHandlers.animateQueueSheet,
                    onBeginQueueDrag = sheetActionHandlers.beginQueueDrag,
                    onDragQueueBy = sheetActionHandlers.dragQueueBy,
                    onEndQueueDrag = sheetActionHandlers.endQueueDrag,
                    onLaunchSaveQueueOverlay = sheetActionHandlers.onLaunchSaveQueueOverlay,
                    onNavigateToAlbum = sheetActionHandlers.onNavigateToAlbum,
                    onNavigateToArtist = sheetActionHandlers.onNavigateToArtist,
                    onNavigateToGenre = sheetActionHandlers.onNavigateToGenre
                )
            }
        }

        UnifiedPlayerCastLayer(
            showCastSheet = castSheetState.showCastSheet,
            internalIsKeyboardVisible = internalIsKeyboardVisible,
            albumColorScheme = albumColorScheme,
            playerViewModel = playerViewModel,
            onDismiss = castSheetState.dismissCastSheet,
        )

        UnifiedPlayerSaveQueueLayer(
            pendingOverlay = pendingSaveQueueOverlay,
            onDismissOverlay = { sheetModalOverlayController.dismissSaveQueueOverlay() }
        )
    }
}
