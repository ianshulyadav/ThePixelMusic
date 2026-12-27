package com.unshoo.pixelmusic.presentation.components.player

import android.annotation.SuppressLint
import android.content.res.Configuration
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.media3.common.util.UnstableApi
import com.unshoo.pixelmusic.data.model.Lyrics
import com.unshoo.pixelmusic.data.model.Song
import com.unshoo.pixelmusic.data.preferences.FullPlayerLoadingTweaks
import com.unshoo.pixelmusic.presentation.components.UiEffectPreferenceKeys
import com.unshoo.pixelmusic.presentation.components.rememberBooleanPreference
import com.unshoo.pixelmusic.presentation.viewmodel.PlayerSheetState
import com.unshoo.pixelmusic.presentation.viewmodel.PlayerViewModel
import kotlinx.collections.immutable.ImmutableList

/**
 * Now Playing entry point. Picks the layout chosen in Settings › Appearance › Now Playing layout:
 *  - Classic (default): the unified-sheet full player ([ClassicFullPlayerContent]).
 *  - Expressive: full-bleed cover with expressive controls ([ExpressiveFullPlayerContent]).
 *  - Kinetic: art on a turning blob with pill controls ([KineticPlayerLayout]), hosted by
 *    [ExpressiveFullPlayerContent] so it shares its sheets and dialogs.
 * Both share the exact same parameters so switching is instant and state-safe.
 */
@androidx.annotation.OptIn(UnstableApi::class)
@SuppressLint("StateFlowValueCalledInComposition")
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun FullPlayerContent(
    currentSong: Song?,
    currentPlaybackQueue: ImmutableList<Song>,
    currentQueueSourceName: String,
    currentMediaItemIndex: Int = -1,
    isShuffleEnabled: Boolean,
    shuffleTransitionInProgress: Boolean,
    repeatMode: Int,
    allowRealtimeUpdates: Boolean = true,
    expansionFractionProvider: () -> Float,
    currentSheetState: PlayerSheetState,
    carouselStyle: String,
    loadingTweaks: FullPlayerLoadingTweaks,
    isSheetDragGestureActive: Boolean = false,
    playerViewModel: PlayerViewModel,
    currentPositionProvider: () -> Long,
    isPlayingProvider: () -> Boolean,
    playWhenReadyProvider: () -> Boolean,
    isFavoriteProvider: () -> Boolean,
    repeatModeProvider: () -> Int,
    isShuffleEnabledProvider: () -> Boolean,
    totalDurationProvider: () -> Long,
    lyricsProvider: () -> Lyrics? = { null },
    isCastConnecting: Boolean = false,
    onPlayPause: () -> Unit,
    onSeek: (Long) -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onCollapse: () -> Unit,
    onShowQueueClicked: () -> Unit,
    onQueueDragStart: () -> Unit,
    onQueueDrag: (Float) -> Unit,
    onQueueRelease: (Float, Float) -> Unit,
    onShowCastClicked: () -> Unit,
    onShuffleToggle: () -> Unit,
    onRepeatToggle: () -> Unit,
    onFavoriteToggle: () -> Unit
) {
    val useExpressiveLayout by rememberBooleanPreference(
        context = LocalContext.current,
        key = UiEffectPreferenceKeys.NOW_PLAYING_EXPRESSIVE_LAYOUT,
        default = false
    )
    val useKineticLayout by rememberBooleanPreference(
        context = LocalContext.current,
        key = UiEffectPreferenceKeys.NOW_PLAYING_KINETIC_LAYOUT,
        default = false
    )
    val morphControlsEnabled by rememberBooleanPreference(
        context = LocalContext.current,
        key = UiEffectPreferenceKeys.FULL_PLAYER_MORPH_CONTROLS,
        default = true
    )

    // Full screen mode: hide status + navigation bars while the full player is open.
    // BUGFIX: this lived only in the Expressive layout, so with the default (Classic) layout the
    // status bar stayed visible even with "Full screen player" on. Applies to both layouts now.
    val fullscreenPlayerEnabled by rememberBooleanPreference(
        context = LocalContext.current,
        key = UiEffectPreferenceKeys.FULL_PLAYER_FULLSCREEN,
        default = true
    )
    // Toggling system bars re-lays out the whole app, so only hide them once the expand
    // animation has settled (never mid-animation, which stutters).
    var fullscreenActive by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(fullscreenPlayerEnabled, currentSheetState) {
        if (fullscreenPlayerEnabled && currentSheetState == PlayerSheetState.EXPANDED) {
            kotlinx.coroutines.delay(320)
            fullscreenActive = true
        } else {
            fullscreenActive = false
        }
    }
    com.unshoo.pixelmusic.presentation.components.FullscreenSystemBarsEffect(enabled = fullscreenActive)
    val windowSize = LocalWindowInfo.current.containerSize
    val isLandscape = if (windowSize.width > 0 && windowSize.height > 0) {
        windowSize.width > windowSize.height
    } else {
        LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    }

    if (useExpressiveLayout || useKineticLayout) {
        ExpressiveFullPlayerContent(
            isLandscape = isLandscape,
            kineticStyle = useKineticLayout,
            animateControlsOnOpen = morphControlsEnabled,
            currentSong = currentSong,
            currentPlaybackQueue = currentPlaybackQueue,
            currentQueueSourceName = currentQueueSourceName,
            currentMediaItemIndex = currentMediaItemIndex,
            isShuffleEnabled = isShuffleEnabled,
            shuffleTransitionInProgress = shuffleTransitionInProgress,
            repeatMode = repeatMode,
            allowRealtimeUpdates = allowRealtimeUpdates,
            expansionFractionProvider = expansionFractionProvider,
            currentSheetState = currentSheetState,
            carouselStyle = carouselStyle,
            loadingTweaks = loadingTweaks,
            isSheetDragGestureActive = isSheetDragGestureActive,
            playerViewModel = playerViewModel,
            currentPositionProvider = currentPositionProvider,
            isPlayingProvider = isPlayingProvider,
            playWhenReadyProvider = playWhenReadyProvider,
            isFavoriteProvider = isFavoriteProvider,
            repeatModeProvider = repeatModeProvider,
            isShuffleEnabledProvider = isShuffleEnabledProvider,
            totalDurationProvider = totalDurationProvider,
            lyricsProvider = lyricsProvider,
            isCastConnecting = isCastConnecting,
            onPlayPause = onPlayPause,
            onSeek = onSeek,
            onNext = onNext,
            onPrevious = onPrevious,
            onCollapse = onCollapse,
            onShowQueueClicked = onShowQueueClicked,
            onQueueDragStart = onQueueDragStart,
            onQueueDrag = onQueueDrag,
            onQueueRelease = onQueueRelease,
            onShowCastClicked = onShowCastClicked,
            onShuffleToggle = onShuffleToggle,
            onRepeatToggle = onRepeatToggle,
            onFavoriteToggle = onFavoriteToggle
        )
    } else {
        ClassicFullPlayerContent(
            isLandscape = isLandscape,
            animateControlsOnOpen = morphControlsEnabled,
            currentSong = currentSong,
            currentPlaybackQueue = currentPlaybackQueue,
            currentQueueSourceName = currentQueueSourceName,
            currentMediaItemIndex = currentMediaItemIndex,
            isShuffleEnabled = isShuffleEnabled,
            shuffleTransitionInProgress = shuffleTransitionInProgress,
            repeatMode = repeatMode,
            allowRealtimeUpdates = allowRealtimeUpdates,
            expansionFractionProvider = expansionFractionProvider,
            currentSheetState = currentSheetState,
            carouselStyle = carouselStyle,
            loadingTweaks = loadingTweaks,
            isSheetDragGestureActive = isSheetDragGestureActive,
            playerViewModel = playerViewModel,
            currentPositionProvider = currentPositionProvider,
            isPlayingProvider = isPlayingProvider,
            playWhenReadyProvider = playWhenReadyProvider,
            isFavoriteProvider = isFavoriteProvider,
            repeatModeProvider = repeatModeProvider,
            isShuffleEnabledProvider = isShuffleEnabledProvider,
            totalDurationProvider = totalDurationProvider,
            lyricsProvider = lyricsProvider,
            isCastConnecting = isCastConnecting,
            onPlayPause = onPlayPause,
            onSeek = onSeek,
            onNext = onNext,
            onPrevious = onPrevious,
            onCollapse = onCollapse,
            onShowQueueClicked = onShowQueueClicked,
            onQueueDragStart = onQueueDragStart,
            onQueueDrag = onQueueDrag,
            onQueueRelease = onQueueRelease,
            onShowCastClicked = onShowCastClicked,
            onShuffleToggle = onShuffleToggle,
            onRepeatToggle = onRepeatToggle,
            onFavoriteToggle = onFavoriteToggle
        )
    }
}
