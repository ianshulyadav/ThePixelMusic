package com.unshoo.pixelmusic.presentation.components.player

import com.unshoo.pixelmusic.presentation.components.frostedBackdrop
import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import com.unshoo.pixelmusic.presentation.components.AudioFormatInfoSheet
import com.unshoo.pixelmusic.data.model.Lyrics
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LoadingIndicator
// import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults // Removed
// import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState // Removed
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.ThumbDown
import androidx.compose.material.icons.rounded.ThumbDownOffAlt
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.draw.shadow
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.ModalBottomSheet
import android.widget.Toast
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.runtime.mutableIntStateOf
import com.unshoo.pixelmusic.presentation.components.SmartImage
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.res.stringResource
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import com.unshoo.pixelmusic.R
import com.unshoo.pixelmusic.data.model.Artist
import com.unshoo.pixelmusic.data.model.Song
import com.unshoo.pixelmusic.data.preferences.AlbumArtQuality
import com.unshoo.pixelmusic.data.preferences.CarouselStyle
import com.unshoo.pixelmusic.data.preferences.FullPlayerLoadingTweaks
import com.unshoo.pixelmusic.presentation.components.AlbumCarouselSection
import com.unshoo.pixelmusic.presentation.components.AutoScrollingTextOnDemand
import com.unshoo.pixelmusic.presentation.components.LocalMaterialTheme
import com.unshoo.pixelmusic.presentation.components.LyricsSheet
import com.unshoo.pixelmusic.presentation.components.ShareBottomSheet
import com.unshoo.pixelmusic.presentation.viewmodel.SongInfoBottomSheetViewModel
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.unshoo.pixelmusic.presentation.components.PlaylistBottomSheet
import com.unshoo.pixelmusic.presentation.viewmodel.PlaylistViewModel
import com.unshoo.pixelmusic.presentation.components.scoped.rememberSmoothProgress
import com.unshoo.pixelmusic.presentation.components.subcomps.FetchLyricsDialog
import com.unshoo.pixelmusic.presentation.viewmodel.LyricsSearchUiState
import com.unshoo.pixelmusic.presentation.viewmodel.PlayerSheetState
import com.unshoo.pixelmusic.presentation.viewmodel.PlayerViewModel
import com.unshoo.pixelmusic.ui.theme.GoogleSansRounded
import com.unshoo.pixelmusic.ui.theme.LocalPixelMusicDarkTheme
import com.unshoo.pixelmusic.utils.AudioMetaUtils.mimeTypeToFormat
import com.unshoo.pixelmusic.utils.LyricsImportFailureReason
import com.unshoo.pixelmusic.utils.LyricsImportSecurity
import com.unshoo.pixelmusic.utils.LyricsImportValidationResult
import com.unshoo.pixelmusic.utils.ValidatedLyricsImport
import com.unshoo.pixelmusic.utils.formatDuration
import kotlinx.collections.immutable.ImmutableList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import racra.compose.smooth_corner_rect_library.AbsoluteSmoothCornerShape
import timber.log.Timber
import java.util.Locale
import kotlin.math.roundToLong
import com.unshoo.pixelmusic.presentation.components.WavySliderExpressive
import com.unshoo.pixelmusic.presentation.components.ToggleSegmentButton
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.withContext

private const val PREVIOUS_TRACK_RESTART_THRESHOLD_MS = 10_000L
private const val SKIP_COMMAND_GUARD_MS = 96L

private enum class SkipDirection { PREVIOUS, NEXT }

private suspend fun validateLyricsImport(
    context: Context,
    uri: Uri
): LyricsImportValidationResult = withContext(Dispatchers.IO) {
    val contentResolver = context.contentResolver

    var fileName = ""
    var fileSize: Long? = null
    contentResolver.query(uri, null, null, null, null)?.use { cursor ->
        val nameIndex = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
        val sizeIndex = cursor.getColumnIndex(android.provider.OpenableColumns.SIZE)
        if (cursor.moveToFirst()) {
            fileName = if (nameIndex != -1) cursor.getString(nameIndex) else ""
            fileSize = if (sizeIndex != -1 && !cursor.isNull(sizeIndex)) {
                cursor.getLong(sizeIndex)
            } else {
                null
            }
        }
    }

    contentResolver.openInputStream(uri)?.use { inputStream ->
        LyricsImportSecurity.validateImportedLyricsFile(
            fileName = fileName,
            mimeType = contentResolver.getType(uri),
            inputStream = inputStream,
            reportedSizeBytes = fileSize
        )
    } ?: LyricsImportValidationResult.Invalid(LyricsImportFailureReason.EMPTY_CONTENT)
}

@androidx.annotation.OptIn(UnstableApi::class)
@SuppressLint("StateFlowValueCalledInComposition")
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ExpressiveFullPlayerContent(
    isLandscape: Boolean,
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
    playerViewModel: PlayerViewModel, // For stable state like totalDuration and lyrics
    // State Providers
    currentPositionProvider: () -> Long,
    isPlayingProvider: () -> Boolean,
    playWhenReadyProvider: () -> Boolean,
    isFavoriteProvider: () -> Boolean,
    repeatModeProvider: () -> Int,
    isShuffleEnabledProvider: () -> Boolean,
    totalDurationProvider: () -> Long,
    lyricsProvider: () -> Lyrics? = { null }, 
    // State
    isCastConnecting: Boolean = false,
    // Event Handlers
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
    onFavoriteToggle: () -> Unit,
    /** Render the Kinetic layout (see KineticFullPlayerContent.kt) with this player's sheets. */
    kineticStyle: Boolean = false,
    animateControlsOnOpen: Boolean = true
) {
    var retainedSong by remember { mutableStateOf(currentSong) }
    LaunchedEffect(currentSong?.id) {
        if (currentSong != null) {
            retainedSong = currentSong
        }
    }

    val song = currentSong ?: retainedSong ?: return // Keep the player visible while transitioning
    var showSongInfoBottomSheet by remember { mutableStateOf(false) }
    var showPlaylistBottomSheet by remember { mutableStateOf(false) }
    var showLyricsSheet by remember { mutableStateOf(false) }
    var showShareSheet by remember { mutableStateOf(false) }
    var showArtistPicker by rememberSaveable { mutableStateOf(false) }
    var showAudioFormatInfoSheet by rememberSaveable { mutableStateOf(false) }
    var showSleepTimerSheet by rememberSaveable { mutableStateOf(false) }

    val isAnyModalOpen = showLyricsSheet || showSongInfoBottomSheet || showPlaylistBottomSheet ||
        showShareSheet || showArtistPicker || showAudioFormatInfoSheet ||
        showSleepTimerSheet

    LaunchedEffect(isAnyModalOpen) {
        playerViewModel.updateFullPlayerModalOpen(isAnyModalOpen)
    }
    DisposableEffect(Unit) {
        onDispose {
            playerViewModel.updateFullPlayerModalOpen(false)
        }
    }

    // Full screen (hidden system bars) is handled once for both layouts in FullPlayerContent.

    androidx.activity.compose.BackHandler(enabled = showLyricsSheet) {
        showLyricsSheet = false
    }
    androidx.activity.compose.BackHandler(enabled = showSongInfoBottomSheet) {
        showSongInfoBottomSheet = false
    }
    androidx.activity.compose.BackHandler(enabled = showPlaylistBottomSheet) {
        showPlaylistBottomSheet = false
    }
    androidx.activity.compose.BackHandler(enabled = showShareSheet) {
        showShareSheet = false
    }
    androidx.activity.compose.BackHandler(enabled = showArtistPicker) {
        showArtistPicker = false
    }
    androidx.activity.compose.BackHandler(enabled = showAudioFormatInfoSheet) {
        showAudioFormatInfoSheet = false
    }
    
    val lyricsSearchUiState by playerViewModel.lyricsSearchUiState.collectAsStateWithLifecycle()
    val playerState by playerViewModel.stablePlayerState.collectAsStateWithLifecycle()
    val lyricsLines = remember(playerState.lyrics) {
        val lyrics = playerState.lyrics
        if (lyrics != null) {
            lyrics.synced?.map { it.line }?.filter { it.isNotBlank() }
                ?: lyrics.plain?.filter { it.isNotBlank() }
                ?: emptyList()
        } else {
            emptyList()
        }
    }

    // Single subscription — replaces 11 independent collectAsStateWithLifecycle calls.
    // distinctUntilChanged in the ViewModel ensures this only emits when something
    // actually changed, batching multiple rapid updates into one recomposition.
    val fullPlayerSlice by playerViewModel.fullPlayerSlice.collectAsStateWithLifecycle()
    val currentSongArtists = fullPlayerSlice.currentSongArtists
    val lyricsSyncOffset = fullPlayerSlice.lyricsSyncOffset
    val albumArtQuality = fullPlayerSlice.albumArtQuality
    val playbackAudioMetadata = fullPlayerSlice.audioMetadata
    val activeDecoderInfo by playerViewModel.activeDecoderInfo.collectAsStateWithLifecycle()
    val isHiFiEnabled by playerViewModel.hiFiModeEnabled.collectAsStateWithLifecycle()
    val showPlayerFileInfo = fullPlayerSlice.showPlayerFileInfo
    val immersiveLyricsEnabled = fullPlayerSlice.immersiveLyricsEnabled
    val immersiveLyricsTimeout = fullPlayerSlice.immersiveLyricsTimeout
    val isImmersiveTemporarilyDisabled = fullPlayerSlice.isImmersiveTemporarilyDisabled
    val isRemotePlaybackActive = fullPlayerSlice.isRemotePlaybackActive
    val selectedRouteName = fullPlayerSlice.selectedRouteName
    val isBluetoothEnabled = fullPlayerSlice.isBluetoothEnabled
    val bluetoothName = fullPlayerSlice.bluetoothName
    val navigationBarBottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val queueGestureBottomExclusion = maxOf(20.dp, navigationBarBottomInset + 8.dp)
    val queueGestureBottomExclusionPx = with(LocalDensity.current) {
        queueGestureBottomExclusion.toPx()
    }

    val playerConfig by playerViewModel.playerConfigSlice.collectAsStateWithLifecycle()
    val isGradientTheme = playerConfig.playerBackgroundStyle == com.unshoo.pixelmusic.data.preferences.PlayerBackgroundStyle.GRADIENT
    val isBlurActive = (playerConfig.useBlurEffects && playerConfig.nowPlayingBlurEnabled) && isGradientTheme

    var showFetchLyricsDialog by remember { mutableStateOf(false) }
    var totalDrag by remember { mutableStateOf(0f) }

    val context = LocalContext.current
    val fileImportScope = rememberCoroutineScope()
    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = { uri: Uri? ->
            uri?.let {
                fileImportScope.launch {
                    try {
                        val validation = validateLyricsImport(context, it)
                        val validatedImport: ValidatedLyricsImport = when (validation) {
                            is LyricsImportValidationResult.Valid -> validation.value
                            is LyricsImportValidationResult.Invalid -> {
                                playerViewModel.sendToast(
                                    LyricsImportSecurity.messageFor(validation.reason)
                                )
                                return@launch
                            }
                        }

                        val currentSongId = currentSong?.id?.toLongOrNull()
                        if (currentSongId == null) {
                            playerViewModel.sendToast("No song selected for lyrics import.")
                            return@launch
                        }

                        playerViewModel.importLyricsFromFile(currentSongId, validatedImport)
                        showFetchLyricsDialog = false
                        showLyricsSheet = true
                    } catch (e: Exception) {
                        Timber.e(e, "Error reading imported lyrics file")
                        playerViewModel.sendToast("Error reading file.")
                    }
                }
            }
        }
    )

    // totalDurationValue is derived from stablePlayerState, so it's fine.
    // OPTIMIZATION: Use passed provider instead of collecting flow
    val totalDurationValue = totalDurationProvider()
    val morphEnabled = !isLandscape && !kineticStyle && animateControlsOnOpen
    val rootCoordsHolder = remember { LayoutCoordsHolder() }
    val artworkMorphTracker = remember { ArtworkMorphTracker() }
    val activeMorphTracker = if (morphEnabled) artworkMorphTracker else null
    val activeRootCoordsHolder = if (morphEnabled) rootCoordsHolder else null

    val playerOnBaseColor = LocalMaterialTheme.current.onPrimaryContainer
    val playerAccentColor = LocalMaterialTheme.current.primary
    val playerOnAccentColor = LocalMaterialTheme.current.onPrimary
    val transportPlayPauseColors = expressivePlayPauseButtonColors(LocalMaterialTheme.current)
    val transportSkipColors = expressiveSkipButtonColors(LocalMaterialTheme.current)
    val transportSkipButtonColors = TransportButtonColors(
        container = playerAccentColor,
        content = playerOnAccentColor
    )
    val progressActiveColor = playerOnBaseColor

    val placeholderColor = playerOnBaseColor.copy(alpha = 0.1f)
    val placeholderOnColor = playerOnBaseColor.copy(alpha = 0.2f)

    val actionButtonGradientBrush = remember(playerOnAccentColor) {
        Brush.verticalGradient(
            listOf(
                playerOnAccentColor.copy(alpha = 0.65f),
                playerOnAccentColor.copy(alpha = 0.45f)
            )
        )
    }



    // Lógica para el botón de Lyrics en el reproductor expandido
    val onLyricsClick = {
        val lyrics = lyricsProvider()
        if (lyrics?.synced.isNullOrEmpty() && lyrics?.plain.isNullOrEmpty()) {
            // Si no hay letra, mostramos el diálogo para buscar
            showFetchLyricsDialog = true
        } else {
            // Si hay letra, mostramos el sheet directamente
            showLyricsSheet = true
        }
    }

    if (showFetchLyricsDialog) {
        MaterialTheme(
            colorScheme = LocalMaterialTheme.current,
            typography = MaterialTheme.typography,
            shapes = MaterialTheme.shapes
        ) {
            FetchLyricsDialog(
                uiState = lyricsSearchUiState,
                currentSong = song, // Use 'song' which is derived from args/retained
                onConfirm = { forcePick ->
                    // El usuario confirma, iniciamos la búsqueda
                    playerViewModel.fetchLyricsForCurrentSong(forcePick)
                },
                onPickResult = { result ->
                    playerViewModel.acceptLyricsSearchResultForCurrentSong(result)
                },
                onManualSearch = { title, artist ->
                    playerViewModel.searchLyricsManually(title, artist)
                },
                onDismiss = {
                    // El usuario cancela o cierra el diálogo
                    showFetchLyricsDialog = false
                    playerViewModel.resetLyricsSearchState()
                },
                onImport = {
                    filePickerLauncher.launch(com.unshoo.pixelmusic.utils.LyricsImportSecurity.pickerMimeTypes())
                }
            )
        }
    }

    // Observador para reaccionar al resultado de la búsqueda de letras
    LaunchedEffect(lyricsSearchUiState) {
        when (val state = lyricsSearchUiState) {
            is LyricsSearchUiState.Success -> {
                if (showFetchLyricsDialog) {
                    showFetchLyricsDialog = false
                    showLyricsSheet = true
                    playerViewModel.resetLyricsSearchState()
                }
            }
            is LyricsSearchUiState.Error -> {
            }
            else -> Unit
        }
    }

    val onAlbumSongSelected: (Song) -> Unit = { newSong ->
        playerViewModel.showAndPlaySong(
            song = newSong,
            contextSongs = currentPlaybackQueue,
            queueName = currentQueueSourceName
        )
    }

    val onSongMetadataQueueClick = {
        onShowQueueClicked()
    }

    val onSongMetadataArtistClick = {
        val primaryArtist = currentSongArtists.firstOrNull { it.id != 0L && it.id != -1L }
            ?: currentSongArtists.firstOrNull()
        val isStreamedSong = song.id.toLongOrNull() == null
        val resolvedArtistIdStr = primaryArtist?.channelId?.takeIf { it.isNotBlank() }
            ?: song.artists.firstOrNull()?.channelId?.takeIf { it.isNotBlank() }
            ?: primaryArtist?.name?.takeIf { isStreamedSong && it.isNotBlank() }
            ?: primaryArtist?.id?.toString()
            ?: song.displayArtist.takeIf { isStreamedSong && it.isNotBlank() }
            ?: song.artistId.toString()
        if (currentSongArtists.size > 1) {
            showArtistPicker = true
        } else {
            playerViewModel.triggerArtistNavigationFromPlayer(resolvedArtistIdStr)
        }
    }

    var pendingCarouselIndex by remember { mutableStateOf<Int?>(null) }
    val currentQueueIndex = remember(song.id, currentMediaItemIndex, currentPlaybackQueue) {
        resolveQueueIndex(
            queue = currentPlaybackQueue,
            songId = song.id,
            currentMediaItemIndex = currentMediaItemIndex
        )
    }
    val skipRequests = remember {
        MutableSharedFlow<SkipDirection>(
            extraBufferCapacity = 64,
            onBufferOverflow = BufferOverflow.DROP_OLDEST
        )
    }
    val latestQueue by rememberUpdatedState(currentPlaybackQueue)
    val latestSongId by rememberUpdatedState(song.id)
    val latestCurrentQueueIndex by rememberUpdatedState(currentQueueIndex)
    val latestRepeatMode by rememberUpdatedState(repeatMode)
    val latestIsRemotePlaybackActive by rememberUpdatedState(isRemotePlaybackActive)
    val latestCurrentPositionProvider by rememberUpdatedState(currentPositionProvider)
    val latestOnNext by rememberUpdatedState(onNext)
    val latestOnPrevious by rememberUpdatedState(onPrevious)

    LaunchedEffect(currentQueueIndex, pendingCarouselIndex) {
        if (pendingCarouselIndex == currentQueueIndex) {
            pendingCarouselIndex = null
        }
    }

    LaunchedEffect(pendingCarouselIndex, currentQueueIndex) {
        val targetIndex = pendingCarouselIndex ?: return@LaunchedEffect
        kotlinx.coroutines.delay(900)
        if (pendingCarouselIndex == targetIndex && currentQueueIndex != targetIndex) {
            pendingCarouselIndex = null
        }
    }

    LaunchedEffect(skipRequests) {
        skipRequests.collect { direction ->
            when (direction) {
                SkipDirection.NEXT -> latestOnNext()
                SkipDirection.PREVIOUS -> latestOnPrevious()
            }

            kotlinx.coroutines.delay(SKIP_COMMAND_GUARD_MS)
        }
    }

    fun predictSkipCarouselIndex(direction: SkipDirection): Int? {
        val queueSnapshot = latestQueue
        val baseIndex = pendingCarouselIndex
            ?: latestCurrentQueueIndex
            ?: queueSnapshot.indexOfFirst { it.id == latestSongId }.takeIf { it >= 0 }

        return when (direction) {
            SkipDirection.NEXT -> predictSkipNextCarouselIndex(
                currentIndex = baseIndex,
                queue = queueSnapshot,
                repeatMode = latestRepeatMode,
                isRemotePlaybackActive = latestIsRemotePlaybackActive
            )
            SkipDirection.PREVIOUS -> predictSkipPreviousCarouselIndex(
                currentIndex = baseIndex,
                queue = queueSnapshot,
                currentPositionMs = latestCurrentPositionProvider(),
                repeatMode = latestRepeatMode,
                isRemotePlaybackActive = latestIsRemotePlaybackActive
            )
        }
    }

    fun requestSkip(direction: SkipDirection) {
        val predictedTargetIndex = predictSkipCarouselIndex(direction)
        if (skipRequests.tryEmit(direction) && predictedTargetIndex != null) {
            pendingCarouselIndex = predictedTargetIndex
        }
    }

    val onNextWithOptimisticCarousel = {
        requestSkip(SkipDirection.NEXT)
        Unit
    }

    val onPreviousWithOptimisticCarousel = {
        requestSkip(SkipDirection.PREVIOUS)
        Unit
    }

    val albumCoverSection: @Composable (Modifier) -> Unit = { modifier ->
        FullPlayerAlbumCoverSection(
            song = song,
            currentPlaybackQueue = currentPlaybackQueue,
            currentMediaItemIndex = currentQueueIndex ?: currentMediaItemIndex,
            carouselStyle = carouselStyle,
            loadingTweaks = loadingTweaks,
            isSheetDragGestureActive = isSheetDragGestureActive,
            expansionFractionProvider = expansionFractionProvider,
            currentSheetState = currentSheetState,
            isPlayingProvider = isPlayingProvider,
            playWhenReadyProvider = playWhenReadyProvider,
            placeholderColor = placeholderColor,
            placeholderOnColor = placeholderOnColor,
            albumArtQuality = albumArtQuality,
            requestedScrollIndex = pendingCarouselIndex,
            onSongSelected = onAlbumSongSelected,
            onAlbumClick = { albumSong ->
                val resolvedAlbumIdStr = albumSong.albumBrowseId ?: albumSong.albumId.toString()
                playerViewModel.triggerAlbumNavigationFromPlayer(resolvedAlbumIdStr)
            },
            modifier = modifier
        )
    }

    val playerProgressSection: @Composable () -> Unit = {
        FullPlayerProgressSection(
            song = song,
            playbackMetadataMediaId = playbackAudioMetadata.mediaId,
            playbackMetadataMimeType = playbackAudioMetadata.mimeType,
            playbackMetadataBitrate = playbackAudioMetadata.bitrate,
            playbackMetadataSampleRate = playbackAudioMetadata.sampleRate,
            playbackMetadataBitDepth = playbackAudioMetadata.bitDepth,
            playbackMetadataFormatTag = playbackAudioMetadata.formatTag,
            onFormatBadgeClick = { showAudioFormatInfoSheet = true },
            currentPositionProvider = currentPositionProvider,
            totalDurationValue = totalDurationValue,
            showPlayerFileInfo = showPlayerFileInfo,
            onSeek = onSeek,
            expansionFractionProvider = expansionFractionProvider,
            isPlayingProvider = isPlayingProvider,
            currentSheetState = currentSheetState,
            progressActiveColor = progressActiveColor,
            playerOnBaseColor = playerOnBaseColor,
            allowRealtimeUpdates = allowRealtimeUpdates,
            isSheetDragGestureActive = isSheetDragGestureActive,
            loadingTweaks = loadingTweaks,
            morphTracker = activeMorphTracker
        )
    }

    val controlsSection: @Composable () -> Unit = {
        FullPlayerControlsSection(
            loadingTweaks = loadingTweaks,
            isSheetDragGestureActive = isSheetDragGestureActive,
            expansionFractionProvider = expansionFractionProvider,
            currentSheetState = currentSheetState,
            placeholderColor = placeholderColor,
            placeholderOnColor = placeholderOnColor,
            isPlayingProvider = isPlayingProvider,
            isBufferingProvider = { playerState.isBuffering },
            onPrevious = onPreviousWithOptimisticCarousel,
            onPlayPause = onPlayPause,
            onNext = onNextWithOptimisticCarousel,
            transportPlayPauseColors = transportPlayPauseColors,
            transportSkipColors = transportSkipButtonColors,
            isShuffleEnabledProvider = isShuffleEnabledProvider,
            shuffleTransitionInProgress = shuffleTransitionInProgress,
            repeatModeProvider = repeatModeProvider,
            isFavoriteProvider = isFavoriteProvider,
            onShuffleToggle = onShuffleToggle,
            onRepeatToggle = onRepeatToggle,
            onFavoriteToggle = onFavoriteToggle,
            isGradientTheme = isGradientTheme,
            isBlurActive = isBlurActive,
            onLyricsClick = onLyricsClick,
            onAddToPlaylistClick = { showSongInfoBottomSheet = true },
            morphTracker = activeMorphTracker,
            rootCoordsHolder = activeRootCoordsHolder
        )
    }

    val portraitSongMetadataSection: @Composable () -> Unit = {
        FullPlayerSongMetadataSection(
            song = song,
            currentSongArtists = currentSongArtists,
            loadingTweaks = loadingTweaks,
            isSheetDragGestureActive = isSheetDragGestureActive,
            expansionFractionProvider = expansionFractionProvider,
            currentSheetState = currentSheetState,
            placeholderColor = placeholderColor,
            placeholderOnColor = placeholderOnColor,
            isLandscape = false,
            onLyricsClick = onLyricsClick,
            onShareClick = { showSongInfoBottomSheet = true },
            playerOnBaseColor = playerOnBaseColor,
            playerViewModel = playerViewModel,
            gradientEdgeColor = LocalMaterialTheme.current.primaryContainer,
            chipColor = playerOnAccentColor.copy(alpha = 0.92f),
            chipContentColor = playerAccentColor,
            onQueueClick = onSongMetadataQueueClick,
            onArtistClick = onSongMetadataArtistClick,
            isGradientTheme = isGradientTheme,
            isFavoriteProvider = isFavoriteProvider,
            onFavoriteToggle = onFavoriteToggle,
            morphTracker = activeMorphTracker,
            rootCoordsHolder = activeRootCoordsHolder
        )
    }

    val landscapeSongMetadataSection: @Composable () -> Unit = {
        FullPlayerSongMetadataSection(
            song = song,
            currentSongArtists = currentSongArtists,
            loadingTweaks = loadingTweaks,
            isSheetDragGestureActive = isSheetDragGestureActive,
            expansionFractionProvider = expansionFractionProvider,
            currentSheetState = currentSheetState,
            placeholderColor = placeholderColor,
            placeholderOnColor = placeholderOnColor,
            isLandscape = true,
            onLyricsClick = onLyricsClick,
            onShareClick = { showSongInfoBottomSheet = true },
            playerOnBaseColor = playerOnBaseColor,
            playerViewModel = playerViewModel,
            gradientEdgeColor = LocalMaterialTheme.current.primaryContainer,
            chipColor = playerOnAccentColor.copy(alpha = 0.92f),
            chipContentColor = playerAccentColor,
            onQueueClick = onSongMetadataQueueClick,
            onArtistClick = onSongMetadataArtistClick,
            isGradientTheme = isGradientTheme,
            isFavoriteProvider = isFavoriteProvider,
            onFavoriteToggle = onFavoriteToggle
        )
    }

    // Top bar buttons sit over the cover art:
    // Frosted blur appearance with dynamic pastel color influence.
    // For light artwork/theme, blend with pure frosted white + saturated dynamic pastel accent
    // so buttons never look dark/murky; for dark artwork, keep subtle sleek tone.
    val isDarkTheme = com.unshoo.pixelmusic.ui.theme.LocalPixelMusicDarkTheme.current
    val currentTheme = LocalMaterialTheme.current
    val isLightAlbum = currentTheme.surface.luminance() > 0.45f || !isDarkTheme
    val dynamicGlassTint = if (isLightAlbum) {
        // Bright milky frosted base with rich dynamic pastel color saturation
        androidx.compose.ui.graphics.lerp(
            Color.White,
            currentTheme.primaryContainer,
            0.52f
        )
    } else {
        androidx.compose.ui.graphics.lerp(
            currentTheme.surfaceContainerHigh,
            currentTheme.primaryContainer,
            0.40f
        )
    }
    // Top controls are translucent over the cover art, tinted with the dynamic colour.
    val topButtonContainer = dynamicGlassTint.copy(alpha = if (isLightAlbum) 0.50f else 0.34f)
    val topButtonContent = if (isLightAlbum) currentTheme.onPrimaryContainer else currentTheme.primary
    // Plain translucent tint over the cover (no blur): the artwork shows through.
    val coverBackdropSource: com.unshoo.pixelmusic.presentation.components.BackdropSource? = null
    val frostedTopButton: Modifier = Modifier.background(topButtonContainer)

    // Auto-hide the floating top controls (collapse arrow, cast/output, queue) over the
    // full-bleed cover/canvas after 3.5s of inactivity; any touch wakes them right back up.
    var topControlsVisible by remember { mutableStateOf(true) }
    var topControlsTouchToken by remember { mutableIntStateOf(0) }
    LaunchedEffect(kineticStyle, isLandscape, showLyricsSheet, isCastConnecting, currentSheetState, currentSong?.id, topControlsTouchToken) {
        if (kineticStyle || isLandscape || showLyricsSheet || isCastConnecting || currentSheetState != PlayerSheetState.EXPANDED) {
            topControlsVisible = true
            return@LaunchedEffect
        }
        topControlsVisible = true
        kotlinx.coroutines.delay(3500L)
        topControlsVisible = false
    }

    val topControlsAlpha by animateFloatAsState(
        targetValue = if (topControlsVisible) 1f else 0f,
        animationSpec = tween(
            durationMillis = if (topControlsVisible) 240 else 320,
            easing = FastOutSlowInEasing
        ),
        label = "topControlsIdleAlpha"
    )
    val topControlsDensity = LocalDensity.current
    val topControlsSlidePx = remember(topControlsDensity) { with(topControlsDensity) { 6.dp.toPx() } }

    androidx.compose.runtime.CompositionLocalProvider(
        com.unshoo.pixelmusic.presentation.components.LocalCoverBackdropSource provides coverBackdropSource
    ) {
    Scaffold(
        containerColor = Color.Transparent,
        modifier = Modifier
            .captureRootCoords(rootCoordsHolder)
            .pointerInput(kineticStyle) {
                if (kineticStyle) return@pointerInput
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (event.changes.any { it.changedToDownIgnoreConsumed() }) {
                            topControlsTouchToken++
                        }
                    }
                }
            }
            .pointerInput(currentSheetState, queueGestureBottomExclusionPx) {
            val queueDragActivationThresholdPx = 4.dp.toPx()
            val quickFlickVelocityThreshold = -520f

            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                // Check condition AFTER the down event occurs
                val isFullyExpanded = currentSheetState == PlayerSheetState.EXPANDED && expansionFractionProvider() >= 0.99f

                if (!isFullyExpanded) {
                    return@awaitEachGesture
                }

                val bottomGestureBoundaryY =
                    (size.height.toFloat() - queueGestureBottomExclusionPx).coerceAtLeast(0f)
                if (down.position.y >= bottomGestureBoundaryY) {
                    // Let the system Home/back gesture win near the bottom edge.
                    return@awaitEachGesture
                }

                // Proceed with gesture logic
                var dragConsumedByQueue = false
                val velocityTracker = VelocityTracker()
                var totalDrag = 0f
                velocityTracker.addPosition(down.uptimeMillis, down.position)

                drag(down.id) { change ->
                    val dragAmount = change.positionChange().y
                    totalDrag += dragAmount
                    velocityTracker.addPosition(change.uptimeMillis, change.position)
                    val isDraggingUp = totalDrag < -queueDragActivationThresholdPx

                    if (isDraggingUp && !dragConsumedByQueue) {
                        dragConsumedByQueue = true
                        onQueueDragStart()
                    }

                    if (dragConsumedByQueue) {
                        change.consume()
                        onQueueDrag(dragAmount)
                    }
                }

                val velocity = velocityTracker.calculateVelocity().y
                if (dragConsumedByQueue) {
                    onQueueRelease(totalDrag, velocity)
                } else if (
                    totalDrag < -(queueDragActivationThresholdPx * 2f) &&
                    velocity < quickFlickVelocityThreshold
                ) {
                    // Treat short/fast upward flick as queue-open intent.
                    onQueueRelease(totalDrag, velocity)
                }
            }
        },
        topBar = {
            // Kinetic draws its own header inside the layout.
            if (!kineticStyle) {
            // MD3: TopAppBar 在竖屏时滑入，横屏时向上滑出淡出
            AnimatedVisibility(
                visible = !isLandscape && !showLyricsSheet,
                enter = fadeIn(animationSpec = tween(350, easing = FastOutSlowInEasing)) +
                        slideInVertically(
                            initialOffsetY = { -it / 2 },
                            animationSpec = tween(350, easing = FastOutSlowInEasing)
                        ),
                exit = fadeOut(animationSpec = tween(220, easing = FastOutSlowInEasing)) +
                       slideOutVertically(
                           targetOffsetY = { -it / 2 },
                           animationSpec = tween(220, easing = FastOutSlowInEasing)
                       )
            ) {
                // Keep TopAppBar mounted across idle hides (zero Scaffold re-measure or state reset)
                // and composite translucent pills + icons together as one unit while fading.
                TopAppBar(
                    modifier = Modifier.graphicsLayer {
                        val fraction = expansionFractionProvider()
                        val morphAlpha = activeMorphTracker?.evaluate(fraction)?.nonArtAlpha
                            ?: fraction.coerceIn(0f, 1f)
                        val combinedAlpha = morphAlpha * topControlsAlpha
                        alpha = combinedAlpha
                        translationY = -(1f - topControlsAlpha) * topControlsSlidePx
                        // Only allocate an offscreen layer during idle hide/wake fades, not across
                        // every open/close morph frame.
                        compositingStrategy = if (topControlsAlpha in 0.001f..0.999f) {
                            androidx.compose.ui.graphics.CompositingStrategy.Offscreen
                        } else {
                            androidx.compose.ui.graphics.CompositingStrategy.Auto
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                        titleContentColor = LocalMaterialTheme.current.onPrimaryContainer,
                    ),
                    title = {
                        if (!isCastConnecting) {
                            AnimatedVisibility(visible = (!isRemotePlaybackActive)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    // No "Now Playing" title: the cover art is the header (reference design).
                                    Spacer(Modifier.width(8.dp))

                                    if (currentSong != null && (currentSong.telegramChatId != null || currentSong.contentUriString.startsWith("telegram:"))) {
                                        Icon(
                                            imageVector = androidx.compose.material.icons.Icons.Rounded.Cloud,
                                            contentDescription = stringResource(R.string.presentation_batch_g_player_cd_cloud_stream),
                                            tint = LocalMaterialTheme.current.onPrimaryContainer.copy(alpha = 0.6f),
                                            modifier = Modifier.padding(start = 8.dp).size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    },
                    navigationIcon = {
                        Box(
                            modifier = Modifier
                                .width(56.dp)
                                .height(46.dp),
                            contentAlignment = Alignment.CenterEnd
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(CircleShape)
                                    .then(
                                        frostedTopButton
                                    )
                                    .clickable(enabled = topControlsVisible, onClick = onCollapse),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.rounded_keyboard_arrow_down_24),
                                    contentDescription = stringResource(R.string.presentation_batch_g_player_cd_collapse),
                                    tint = topButtonContent,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                        }
                    },
                    actions = {
                        Row(
                            modifier = Modifier
                                .padding(end = 14.dp),
                            // Connected "D" pair: devices + queue read as one split button.
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val showCastLabel = isCastConnecting || (isRemotePlaybackActive && selectedRouteName != null)
                            val isBluetoothActive =
                                isBluetoothEnabled && !bluetoothName.isNullOrEmpty() && !isRemotePlaybackActive && !isCastConnecting
                            val castIconPainter = when {
                                isCastConnecting || isRemotePlaybackActive -> painterResource(R.drawable.rounded_cast_24)
                                isBluetoothActive -> painterResource(R.drawable.rounded_bluetooth_24)
                                else -> painterResource(R.drawable.rounded_mobile_speaker_24)
                            }
                            val castCornersExpanded = 50.dp
                            val castCornersCompact = 4.dp
                            val castTopStart = castCornersExpanded
                            val castTopEnd by animateDpAsState(
                                targetValue = if (showCastLabel) castCornersExpanded else castCornersCompact,
                                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow)
                            )
                            val castBottomStart = castCornersExpanded
                            val castBottomEnd by animateDpAsState(
                                targetValue = if (showCastLabel) castCornersExpanded else castCornersCompact,
                                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow)
                            )
                            val castContainerColor = topButtonContainer
                            val castShape = RoundedCornerShape(
                                topStart = castTopStart.coerceAtLeast(0.dp),
                                topEnd = castTopEnd.coerceAtLeast(0.dp),
                                bottomStart = castBottomStart.coerceAtLeast(0.dp),
                                bottomEnd = castBottomEnd.coerceAtLeast(0.dp)
                            )
                            Box(
                                modifier = Modifier
                                    .height(46.dp)
                                    .align(Alignment.CenterVertically)
                                    .animateContentSize(
                                        animationSpec = spring(
                                            dampingRatio = Spring.DampingRatioMediumBouncy,
                                            stiffness = Spring.StiffnessLow
                                        )
                                    )
                                    .widthIn(
                                        min = 52.dp,
                                        max = if (showCastLabel) 180.dp else 52.dp
                                    )
                                    .clip(castShape)
                                    .then(
                                        frostedTopButton
                                    )
                                    .clickable(enabled = topControlsVisible) { onShowCastClicked() },
                                contentAlignment = Alignment.CenterStart
                            ) {
                                Row(
                                    modifier = Modifier
                                        .then(
                                            if (showCastLabel) Modifier.padding(start = 14.dp)
                                            else Modifier.fillMaxWidth()
                                        ),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = if (showCastLabel) Arrangement.Start else Arrangement.Center
                                ) {
                                    Icon(
                                        painter = castIconPainter,
                                        contentDescription = when {
                                            isCastConnecting || isRemotePlaybackActive -> stringResource(R.string.presentation_batch_g_player_cd_cast)
                                            isBluetoothActive -> stringResource(R.string.presentation_batch_g_player_cd_bluetooth)
                                            else -> stringResource(R.string.presentation_batch_g_player_cd_local_playback)
                                        },
                                        tint = topButtonContent,
                                        modifier = Modifier.size(24.dp)
                                    )
                                    AnimatedVisibility(visible = showCastLabel) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Spacer(Modifier.width(8.dp))
                                            AnimatedContent(
                                                targetState = when {
                                                    isCastConnecting -> stringResource(R.string.presentation_batch_g_player_connecting)
                                                    isRemotePlaybackActive && selectedRouteName != null -> selectedRouteName
                                                    else -> ""
                                                },
                                                transitionSpec = {
                                                    fadeIn(animationSpec = tween(150)) togetherWith fadeOut(animationSpec = tween(120))
                                                },
                                                label = "castButtonLabel"
                                            ) { label ->
                                                Row(
                                                    modifier = Modifier.padding(end = 16.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                                ) {
                                                    Text(
                                                        text = label,
                                                        style = MaterialTheme.typography.labelMedium,
                                                        color = topButtonContent,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f, fill = false)
                                                    )
                                                    AnimatedVisibility(visible = isCastConnecting) {
                                                        CircularProgressIndicator(
                                                            modifier = Modifier
                                                                .size(14.dp),
                                                            strokeWidth = 2.dp,
                                                            color = topButtonContent
                                                        )
                                                    }
                                                    if (isRemotePlaybackActive && !isCastConnecting) {
                                                        Box(
                                                            modifier = Modifier
                                                                .size(8.dp)
                                                                .clip(CircleShape)
                                                                .background(LocalMaterialTheme.current.onTertiaryContainer)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            // Queue Button
                            val topQueueShape = RoundedCornerShape(
                                topStart = 4.dp,
                                topEnd = 50.dp,
                                bottomStart = 4.dp,
                                bottomEnd = 50.dp
                            )
                            Box(
                                modifier = Modifier
                                    .size(height = 46.dp, width = 52.dp)
                                    .clip(topQueueShape)
                                    .then(
                                        frostedTopButton
                                    )
                                    .clickable(enabled = topControlsVisible) {
                                        onShowQueueClicked()
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.rounded_queue_music_24),
                                    contentDescription = stringResource(R.string.presentation_batch_g_player_cd_queue),
                                    tint = topButtonContent,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                    }
                )
            }
            } // !kineticStyle
        }
    ) { paddingValues ->
        // MD3: 方向变化时先 alpha=0 再淡入新布局，避免双布局同时测量导致错位
        var contentVisible by remember(isLandscape) { mutableStateOf(false) }
        LaunchedEffect(isLandscape) { contentVisible = true }
        val contentAlpha by animateFloatAsState(
            targetValue = if (contentVisible) 1f else 0f,
            animationSpec = tween(durationMillis = 380, easing = FastOutSlowInEasing),
            label = "orientationAlpha"
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = if (showLyricsSheet) 0f else contentAlpha }
        ) {
            if (kineticStyle) {
                // Observed state (not the plain providers), so the toolbar highlight updates on tap.
                val kineticShuffle = androidx.compose.runtime.rememberUpdatedState(isShuffleEnabled)
                val kineticRepeat = androidx.compose.runtime.rememberUpdatedState(repeatMode)
                val sleepTimerDisplay by playerViewModel.activeTimerValueDisplay.collectAsStateWithLifecycle()
                val endOfTrackTimerActive by playerViewModel.isEndOfTrackTimerActive.collectAsStateWithLifecycle()
                val kineticActions = remember(playerViewModel, onCollapse, onShowQueueClicked, onFavoriteToggle, onPlayPause) {
                    KineticPlayerActions(
                        onCollapse = onCollapse,
                        onMore = { showSongInfoBottomSheet = true },
                        onShowQueue = onShowQueueClicked,
                        onLyrics = { onLyricsClick() },
                        onFavoriteToggle = onFavoriteToggle,
                        onAddToPlaylist = { showPlaylistBottomSheet = true },
                        onSleepTimer = { showSleepTimerSheet = true },
                        onSongInfo = { showSongInfoBottomSheet = true },
                        onShuffleToggle = onShuffleToggle,
                        onRepeatToggle = onRepeatToggle,
                        isShuffleEnabledProvider = { kineticShuffle.value },
                        repeatModeProvider = { kineticRepeat.value },
                        onArtistClick = { onSongMetadataArtistClick() },
                        onPlayPause = onPlayPause,
                        onNext = { onNextWithOptimisticCarousel() },
                        onPrevious = { onPreviousWithOptimisticCarousel() }
                    )
                }
                KineticPlayerLayout(
                    isLandscape = isLandscape,
                    paddingValues = paddingValues,
                    song = song,
                    artistsText = song.displayArtist,
                    queueName = currentQueueSourceName,
                    isPlayingProvider = isPlayingProvider,
                    isBufferingProvider = { playerState.isBuffering },
                    isFavoriteProvider = isFavoriteProvider,
                    isSleepTimerActive = sleepTimerDisplay != null || endOfTrackTimerActive,
                    progressSection = playerProgressSection,
                    actions = kineticActions,
                    morphTracker = if (!isLandscape && animateControlsOnOpen) artworkMorphTracker else null,
                    expansionFractionProvider = expansionFractionProvider,
                    rootCoordsHolder = if (!isLandscape && animateControlsOnOpen) rootCoordsHolder else null
                )
            } else if (isLandscape) {
                FullPlayerLandscapeContent(
                    paddingValues = paddingValues,
                    albumCoverSection = albumCoverSection,
                    songMetadataSection = landscapeSongMetadataSection,
                    playerProgressSection = playerProgressSection,
                    controlsSection = controlsSection
                )
            } else {
                FullPlayerPortraitContent(
                    paddingValues = paddingValues,
                    artworkModel = remember(song.id, song.albumArtUriString, song.youtubeId) {
                        com.unshoo.pixelmusic.utils.MediaItemBuilder.resolveArtworkUri(
                            song.albumArtUriString, song.id, song.youtubeId
                        )
                    },
                    albumArtQuality = albumArtQuality,
                    canvasVideoUrl = rememberCanvasVideoUrl(song),
                    onSwipeNext = onNextWithOptimisticCarousel,
                    onSwipePrevious = onPreviousWithOptimisticCarousel,
                    albumCoverSection = albumCoverSection,
                    songMetadataSection = portraitSongMetadataSection,
                    playerProgressSection = playerProgressSection,
                    controlsSection = controlsSection,
                    morphTracker = activeMorphTracker,
                    expansionFractionProvider = expansionFractionProvider,
                    rootCoordsHolder = activeRootCoordsHolder
                )
            }
        }
    }
    } // CompositionLocalProvider(LocalCoverBackdropSource)
    AnimatedVisibility(
        visible = showLyricsSheet,
        enter = slideInVertically(
            initialOffsetY = { it / 5 },
            animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)
        ) + fadeIn(animationSpec = tween(durationMillis = 160)),
        exit = slideOutVertically(
            targetOffsetY = { it / 6 },
            animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing)
        ) + fadeOut(animationSpec = tween(durationMillis = 120)),
        modifier = Modifier.fillMaxSize()
    ) {
        LyricsSheet(
            modifier = Modifier.fillMaxSize(),
            stablePlayerStateFlow = playerViewModel.stablePlayerState,
            playbackPositionFlow = playerViewModel.currentPlaybackPosition,
            useBlurEffects = playerConfig.useBlurEffects,
            lyricsSearchUiState = lyricsSearchUiState,
            resetLyricsForCurrentSong = {
                showLyricsSheet = false
                playerViewModel.resetLyricsForCurrentSong()
            },
            onSearchLyrics = { forcePick -> playerViewModel.fetchLyricsForCurrentSong(forcePick) },
            onPickResult = { playerViewModel.acceptLyricsSearchResultForCurrentSong(it) },
            onManualSearch = { title, artist -> playerViewModel.searchLyricsManually(title, artist) },
            onImportLyrics = { filePickerLauncher.launch(com.unshoo.pixelmusic.utils.LyricsImportSecurity.pickerMimeTypes()) },
            onDismissLyricsSearch = { playerViewModel.resetLyricsSearchState() },
            lyricsSyncOffset = lyricsSyncOffset,
            onLyricsSyncOffsetChange = { currentSong?.id?.let { songId -> playerViewModel.setLyricsSyncOffset(songId, it) } },
            lyricsTextStyle = MaterialTheme.typography.titleLarge,
            colorScheme = LocalMaterialTheme.current,
            onBackClick = { showLyricsSheet = false },
            onSaveLyricsToFile = playerViewModel::saveLyricsToFile,
            onSeekTo = { playerViewModel.seekTo(it) },
            onPlayPause = {
                playerViewModel.playPause()
            },
            onNext = onNext,
            onPrev = onPrevious,
            immersiveLyricsEnabled = immersiveLyricsEnabled,
            immersiveLyricsTimeout = immersiveLyricsTimeout,
            isImmersiveTemporarilyDisabled = isImmersiveTemporarilyDisabled,
            onSetImmersiveTemporarilyDisabled = { playerViewModel.setImmersiveTemporarilyDisabled(it) },
            isShuffleEnabled = isShuffleEnabled,
            repeatMode = repeatMode,
            isFavoriteProvider = isFavoriteProvider,
            onShuffleToggle = onShuffleToggle,
            onRepeatToggle = onRepeatToggle,
            onFavoriteToggle = onFavoriteToggle
        )
    }

    if (showSleepTimerSheet) {
        val timerDisplay by playerViewModel.activeTimerValueDisplay.collectAsStateWithLifecycle()
        val timerMinutes by playerViewModel.activeTimerDurationMinutes.collectAsStateWithLifecycle()
        val timerPlayCount by playerViewModel.playCount.collectAsStateWithLifecycle()
        val timerEndOfTrack by playerViewModel.isEndOfTrackTimerActive.collectAsStateWithLifecycle()
        com.unshoo.pixelmusic.presentation.components.TimerOptionsBottomSheet(
            onPlayCounter = playerViewModel::playCounted,
            activeTimerValueDisplay = timerDisplay,
            activeTimerDurationMinutes = timerMinutes,
            playCount = timerPlayCount,
            isEndOfTrackTimerActive = timerEndOfTrack,
            onDismiss = { showSleepTimerSheet = false },
            onCancelCountedPlay = playerViewModel::cancelCountedPlay,
            onSetPredefinedTimer = { minutes -> playerViewModel.setSleepTimer(minutes) },
            onSetEndOfTrackTimer = { enable -> playerViewModel.setEndOfTrackTimer(enable) },
            onOpenCustomTimePicker = {},
            onCancelTimer = { playerViewModel.cancelSleepTimer() }
        )
    }

    val artistPickerSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    if (showArtistPicker && currentSongArtists.isNotEmpty()) {
        PlayerArtistPickerBottomSheet(
            song = song,
            artists = currentSongArtists,
            sheetState = artistPickerSheetState,
            onDismiss = { showArtistPicker = false },
            onArtistClick = { artist ->
                val isStreamedSong = song.id.toLongOrNull() == null
                val artistIdStr = artist.channelId?.takeIf { it.isNotBlank() }
                    ?: artist.name.takeIf { isStreamedSong && it.isNotBlank() }
                    ?: artist.id.toString()
                playerViewModel.triggerArtistNavigationFromPlayer(artistIdStr)
                showArtistPicker = false
            }
        )
    }

    if (showAudioFormatInfoSheet) {
        val mediaIdClean = playbackAudioMetadata.mediaId?.removePrefix("youtube_")
        val isMetadataForCurrentSong = mediaIdClean == null ||
            mediaIdClean == song.id.removePrefix("youtube_") ||
            mediaIdClean == song.youtubeId

        AudioFormatInfoSheet(
            themeStateHolder = playerViewModel.themeStateHolder,
            song = song,
            channelCount = playbackAudioMetadata.channelCount.takeIf { isMetadataForCurrentSong },
            mimeType = if (isMetadataForCurrentSong) playbackAudioMetadata.mimeType ?: song.mimeType else song.mimeType,
            bitrate = if (isMetadataForCurrentSong) playbackAudioMetadata.bitrate ?: song.bitrate else song.bitrate,
            sampleRate = if (isMetadataForCurrentSong) playbackAudioMetadata.sampleRate ?: song.sampleRate else song.sampleRate,
            bitDepth = if (isMetadataForCurrentSong) playbackAudioMetadata.bitDepth else null,
            formatTag = if (isMetadataForCurrentSong) playbackAudioMetadata.formatTag else null,
            provider = if (isMetadataForCurrentSong) playbackAudioMetadata.sourceName else null,
            filePath = if (song.isLocal) song.contentUriString else null,
            activeDecoderInfo = activeDecoderInfo,
            hiFiModeEnabled = isHiFiEnabled,
            onSelectSource = if (song.isLocal) null else { unifiedSourceId ->
                playerViewModel.switchSongSource(song, unifiedSourceId)
            },
            onDismiss = { showAudioFormatInfoSheet = false }
        )
    }

    // Share Bottom Sheet
    if (showShareSheet) {
        val mediaIdClean = playbackAudioMetadata.mediaId?.removePrefix("youtube_")
        val isMetadataForCurrentSong = mediaIdClean == null ||
            mediaIdClean == song.id.removePrefix("youtube_") ||
            mediaIdClean == song.youtubeId

        ShareBottomSheet(
            song = song,
            onDismiss = { showShareSheet = false },
            onAddToPlaylist = {
                showShareSheet = false
                showPlaylistBottomSheet = true
            },
            colorScheme = LocalMaterialTheme.current,
            lyricsLines = lyricsLines,
            formatTag = if (isMetadataForCurrentSong) playbackAudioMetadata.formatTag else null,
            playbackMimeType = if (isMetadataForCurrentSong) playbackAudioMetadata.mimeType else null,
            playbackSampleRate = if (isMetadataForCurrentSong) playbackAudioMetadata.sampleRate else null,
            playbackBitDepth = if (isMetadataForCurrentSong) playbackAudioMetadata.bitDepth else null
        )
    }

    if (showPlaylistBottomSheet) {
        val playlistViewModel: PlaylistViewModel = hiltViewModel()
        val playlistUiState by playlistViewModel.uiState.collectAsStateWithLifecycle()
        PlaylistBottomSheet(
            playlistUiState = playlistUiState,
            songs = listOf(song),
            onDismiss = { showPlaylistBottomSheet = false },
            bottomBarHeight = 0.dp,
            playerViewModel = playerViewModel
        )
    }

    // Player Options Menu Bottom Sheet
    if (showSongInfoBottomSheet) {
        val songInfoViewModel: SongInfoBottomSheetViewModel = hiltViewModel()
        val isDownloaded by songInfoViewModel.isSongDownloaded.collectAsStateWithLifecycle()
        val isDownloading by songInfoViewModel.isSongDownloading.collectAsStateWithLifecycle()

        LaunchedEffect(song.id) {
            songInfoViewModel.loadDownloadState(song)
        }

        val sheetShape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showSongInfoBottomSheet = false },
            sheetState = sheetState,
            dragHandle = null,
            containerColor = LocalMaterialTheme.current.surfaceContainerHigh,
            shape = sheetShape,
            contentWindowInsets = { WindowInsets(0, 0, 0, 0) }
        ) {
            MaterialTheme(
                colorScheme = LocalMaterialTheme.current,
                typography = MaterialTheme.typography,
                shapes = MaterialTheme.shapes
            ) {
                CompositionLocalProvider(LocalOverscrollFactory provides null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(sheetShape)
                            .background(LocalMaterialTheme.current.surfaceContainerHigh)
                            .navigationBarsPadding()
                            .padding(bottom = 16.dp)
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            // Custom Drag Handle inside the Column
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 16.dp, bottom = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(36.dp)
                                        .height(4.dp)
                                        .clip(CircleShape)
                                        .background(LocalMaterialTheme.current.primary.copy(alpha = 0.4f))
                                )
                            }
                            
                            // Material 3 Expressive Header: Cover + Metadata + Paired Like/Dislike Button Group
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                SmartImage(
                                    model = song.albumArtUriString,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    isThumbnail = true,
                                    targetSize = com.unshoo.pixelmusic.presentation.components.SmartImageListTargetSize,
                                    modifier = Modifier
                                        .size(60.dp)
                                        .clip(AbsoluteSmoothCornerShape(14.dp, 60))
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = song.title,
                                        fontFamily = GoogleSansRounded,
                                        fontWeight = FontWeight.Bold,
                                        style = MaterialTheme.typography.titleLarge,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        color = LocalMaterialTheme.current.onSurface
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = song.displayArtist,
                                        fontFamily = GoogleSansRounded,
                                        fontWeight = FontWeight.Medium,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = LocalMaterialTheme.current.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                
                                // Paired Button Group for Like & Dislike
                                var isDisliked by remember(song.isDisliked) { mutableStateOf(song.isDisliked) }
                                val isYouTubeSong = remember(song) {
                                    !song.youtubeId.isNullOrEmpty() ||
                                            song.contentUriString.startsWith("youtube://") ||
                                            song.id.startsWith("youtube_")
                                }
                                Surface(
                                    shape = CircleShape,
                                    color = LocalMaterialTheme.current.surfaceContainerHighest,
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 6.dp)
                                    ) {
                                        // Like Button
                                        IconButton(
                                            onClick = {
                                                val targetState = !isFavoriteProvider()
                                                onFavoriteToggle()
                                                if (isYouTubeSong && songInfoViewModel.isLoggedIn()) {
                                                    songInfoViewModel.likeOnYouTube(song, targetState) { success ->
                                                        if (success && targetState) {
                                                            isDisliked = false
                                                        }
                                                    }
                                                } else if (targetState && isDisliked) {
                                                    isDisliked = false
                                                }
                                            },
                                            modifier = Modifier.size(40.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (isFavoriteProvider()) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                                contentDescription = "Like",
                                                tint = if (isFavoriteProvider()) LocalMaterialTheme.current.primary else LocalMaterialTheme.current.onSurfaceVariant,
                                                modifier = Modifier.size(24.dp)
                                            )
                                        }
                                        Box(
                                            modifier = Modifier
                                                .width(1.5.dp)
                                                .height(22.dp)
                                                .background(LocalMaterialTheme.current.onSurfaceVariant.copy(alpha = 0.25f))
                                        )
                                        // Dislike Button
                                        IconButton(
                                            onClick = {
                                                val targetState = !isDisliked
                                                if (isYouTubeSong && songInfoViewModel.isLoggedIn()) {
                                                    songInfoViewModel.dislikeOnYouTube(song, targetState) { success ->
                                                        if (success) {
                                                            isDisliked = targetState
                                                            if (targetState && isFavoriteProvider()) {
                                                                onFavoriteToggle()
                                                            }
                                                            Toast.makeText(context, if (targetState) "Disliked on YouTube" else "Removed Dislike", Toast.LENGTH_SHORT).show()
                                                        }
                                                    }
                                                } else {
                                                    isDisliked = targetState
                                                    if (targetState && isFavoriteProvider()) {
                                                        onFavoriteToggle()
                                                    }
                                                    Toast.makeText(context, if (targetState) "Marked as disliked" else "Removed dislike", Toast.LENGTH_SHORT).show()
                                                }
                                            },
                                            modifier = Modifier.size(40.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (isDisliked) Icons.Rounded.ThumbDown else Icons.Rounded.ThumbDownOffAlt,
                                                contentDescription = "Dislike",
                                                tint = if (isDisliked) LocalMaterialTheme.current.error else LocalMaterialTheme.current.onSurfaceVariant,
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            // TOP 3 QUICK ACTION CARDS (Play next, Save to playlist, Share)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                // 1. Play Next
                                Surface(
                                    onClick = {
                                        showSongInfoBottomSheet = false
                                        playerViewModel.addSongNextToQueue(song)
                                        Toast.makeText(context, "Queued to play next", Toast.LENGTH_SHORT).show()
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(88.dp),
                                    shape = AbsoluteSmoothCornerShape(22.dp, 50),
                                    color = LocalMaterialTheme.current.surfaceContainerLow
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(horizontal = 4.dp, vertical = 6.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                                            contentDescription = null,
                                            tint = LocalMaterialTheme.current.onSurface,
                                            modifier = Modifier.size(24.dp)
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = stringResource(R.string.player_play_next),
                                            fontFamily = GoogleSansRounded,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 11.5.sp,
                                            lineHeight = 13.5.sp,
                                            textAlign = TextAlign.Center,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            color = LocalMaterialTheme.current.onSurface
                                        )
                                    }
                                }

                                // 2. Save to Playlist
                                Surface(
                                    onClick = {
                                        showSongInfoBottomSheet = false
                                        showPlaylistBottomSheet = true
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(88.dp),
                                    shape = AbsoluteSmoothCornerShape(22.dp, 50),
                                    color = LocalMaterialTheme.current.surfaceContainerLow
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(horizontal = 4.dp, vertical = 6.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                                            contentDescription = null,
                                            tint = LocalMaterialTheme.current.onSurface,
                                            modifier = Modifier.size(24.dp)
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = stringResource(R.string.player_save_to_playlist),
                                            fontFamily = GoogleSansRounded,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 11.5.sp,
                                            lineHeight = 13.5.sp,
                                            textAlign = TextAlign.Center,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            color = LocalMaterialTheme.current.onSurface
                                        )
                                    }
                                }

                                // Kinetic layout: its toolbar has no sleep timer, so it lives here.
                                if (kineticStyle) {
                                    val sleepOn = playerViewModel.activeTimerValueDisplay.collectAsStateWithLifecycle().value != null ||
                                        playerViewModel.isEndOfTrackTimerActive.collectAsStateWithLifecycle().value
                                    Surface(
                                        onClick = {
                                            showSongInfoBottomSheet = false
                                            showSleepTimerSheet = true
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(88.dp),
                                        shape = AbsoluteSmoothCornerShape(22.dp, 50),
                                        color = if (sleepOn) LocalMaterialTheme.current.secondaryContainer
                                            else LocalMaterialTheme.current.surfaceContainerLow
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .padding(horizontal = 4.dp, vertical = 6.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.Center
                                        ) {
                                            Icon(
                                                imageVector = androidx.compose.material.icons.Icons.Rounded.Timer,
                                                contentDescription = null,
                                                tint = LocalMaterialTheme.current.onSurface,
                                                modifier = Modifier.size(24.dp)
                                            )
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text(
                                                text = if (sleepOn) "Sleep timer on" else "Sleep timer",
                                                fontFamily = GoogleSansRounded,
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 11.5.sp,
                                                lineHeight = 13.5.sp,
                                                textAlign = TextAlign.Center,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                                color = LocalMaterialTheme.current.onSurface
                                            )
                                        }
                                    }
                                }

                                // 3. Share
                                Surface(
                                    onClick = {
                                        showSongInfoBottomSheet = false
                                        showShareSheet = true
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(88.dp),
                                    shape = AbsoluteSmoothCornerShape(22.dp, 50),
                                    color = LocalMaterialTheme.current.surfaceContainerLow
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(horizontal = 4.dp, vertical = 6.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Share,
                                            contentDescription = null,
                                            tint = LocalMaterialTheme.current.onSurface,
                                            modifier = Modifier.size(24.dp)
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = stringResource(R.string.action_share),
                                            fontFamily = GoogleSansRounded,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 11.5.sp,
                                            lineHeight = 13.5.sp,
                                            textAlign = TextAlign.Center,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            color = LocalMaterialTheme.current.onSurface
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            // HERO M3 EXPRESSIVE CTA: Start Mix from this
                            Surface(
                                onClick = {
                                    showSongInfoBottomSheet = false
                                    playerViewModel.startMixFromSong(song)
                                },
                                shape = AbsoluteSmoothCornerShape(24.dp, 60),
                                color = LocalMaterialTheme.current.primaryContainer,
                                contentColor = LocalMaterialTheme.current.onPrimaryContainer,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 3.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = LocalMaterialTheme.current.primary,
                                        contentColor = LocalMaterialTheme.current.onPrimary,
                                        modifier = Modifier.size(40.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                            Icon(
                                                imageVector = Icons.Rounded.Shuffle,
                                                contentDescription = null,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = stringResource(R.string.player_start_mix_from_this),
                                        fontFamily = GoogleSansRounded,
                                        fontWeight = FontWeight.Bold,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = LocalMaterialTheme.current.onPrimaryContainer
                                    )
                                }
                            }

                            // Go to Album (Fetches YouTube album if online/yt song)
                            Surface(
                                onClick = {
                                    showSongInfoBottomSheet = false
                                    val resolvedAlbumIdStr = song.albumBrowseId ?: song.albumId.toString()
                                    playerViewModel.triggerAlbumNavigationFromPlayer(resolvedAlbumIdStr)
                                },
                                shape = AbsoluteSmoothCornerShape(20.dp, 50),
                                color = LocalMaterialTheme.current.surfaceContainerLow,
                                contentColor = LocalMaterialTheme.current.onSurface,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 3.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = LocalMaterialTheme.current.surfaceContainerHighest,
                                        contentColor = LocalMaterialTheme.current.onSurfaceVariant,
                                        modifier = Modifier.size(38.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                            Icon(
                                                imageVector = Icons.Rounded.Album,
                                                contentDescription = null,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = stringResource(R.string.player_go_to_album),
                                        fontFamily = GoogleSansRounded,
                                        fontWeight = FontWeight.SemiBold,
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = LocalMaterialTheme.current.onSurface
                                    )
                                }
                            }

                            // Go to Artist
                            Surface(
                                onClick = {
                                    showSongInfoBottomSheet = false
                                    if (currentSongArtists.size > 1) {
                                        // Several artists: let the user pick which one to open.
                                        showArtistPicker = true
                                    } else {
                                        val artistTarget = song.artists.firstOrNull()?.id?.takeIf { it != 0L && it != -1L }?.toString()
                                            ?: song.artists.firstOrNull()?.name
                                            ?: song.artist
                                        playerViewModel.triggerArtistNavigationFromPlayer(artistTarget)
                                    }
                                },
                                shape = AbsoluteSmoothCornerShape(20.dp, 50),
                                color = LocalMaterialTheme.current.surfaceContainerLow,
                                contentColor = LocalMaterialTheme.current.onSurface,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 3.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = LocalMaterialTheme.current.surfaceContainerHighest,
                                        contentColor = LocalMaterialTheme.current.onSurfaceVariant,
                                        modifier = Modifier.size(38.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                            Icon(
                                                imageVector = Icons.Rounded.Person,
                                                contentDescription = null,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = stringResource(R.string.player_go_to_artist),
                                        fontFamily = GoogleSansRounded,
                                        fontWeight = FontWeight.SemiBold,
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = LocalMaterialTheme.current.onSurface
                                    )
                                }
                            }

                            // Download Song
                            val downloadText = when {
                                isDownloaded -> stringResource(R.string.song_info_available_offline)
                                isDownloading -> stringResource(R.string.song_info_downloading)
                                else -> stringResource(R.string.song_info_download_for_offline)
                            }
                            val downloadIcon = if (isDownloaded) Icons.Rounded.CheckCircle else Icons.Rounded.Download
                            val downloadTint = if (isDownloaded) LocalMaterialTheme.current.primary else LocalMaterialTheme.current.onSurfaceVariant

                            Surface(
                                onClick = {
                                    if (!isDownloaded && !isDownloading) {
                                        songInfoViewModel.downloadYoutubeSong(song)
                                        Toast.makeText(context, "Starting download...", Toast.LENGTH_SHORT).show()
                                    } else if (isDownloaded) {
                                        Toast.makeText(context, "Song already downloaded", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                shape = AbsoluteSmoothCornerShape(20.dp, 50),
                                color = LocalMaterialTheme.current.surfaceContainerLow,
                                contentColor = LocalMaterialTheme.current.onSurface,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 3.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = LocalMaterialTheme.current.surfaceContainerHighest,
                                        contentColor = downloadTint,
                                        modifier = Modifier.size(38.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                            Icon(
                                                imageVector = downloadIcon,
                                                contentDescription = null,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = downloadText,
                                        fontFamily = GoogleSansRounded,
                                        fontWeight = FontWeight.SemiBold,
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = if (isDownloaded) LocalMaterialTheme.current.primary else LocalMaterialTheme.current.onSurface
                                    )
                                }
                            }


                            // Dismiss Queue / Close Menu
                            Surface(
                                onClick = {
                                    showSongInfoBottomSheet = false
                                },
                                shape = AbsoluteSmoothCornerShape(20.dp, 50),
                                color = LocalMaterialTheme.current.surfaceContainerLow,
                                contentColor = LocalMaterialTheme.current.onSurface,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 3.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = LocalMaterialTheme.current.surfaceContainerHighest,
                                        contentColor = LocalMaterialTheme.current.error,
                                        modifier = Modifier.size(38.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                            Icon(
                                                imageVector = Icons.Rounded.DeleteForever,
                                                contentDescription = null,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = stringResource(R.string.player_clear_queue),
                                        fontFamily = GoogleSansRounded,
                                        fontWeight = FontWeight.SemiBold,
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = LocalMaterialTheme.current.onSurface
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}


@SuppressLint("UnusedBoxWithConstraintsScope")
@Composable
private fun FullPlayerAlbumCoverSection(
    song: Song,
    currentPlaybackQueue: ImmutableList<Song>,
    currentMediaItemIndex: Int,
    carouselStyle: String,
    loadingTweaks: FullPlayerLoadingTweaks,
    isSheetDragGestureActive: Boolean,
    expansionFractionProvider: () -> Float,
    currentSheetState: PlayerSheetState,
    isPlayingProvider: () -> Boolean,
    playWhenReadyProvider: () -> Boolean,
    placeholderColor: Color,
    placeholderOnColor: Color,
    albumArtQuality: AlbumArtQuality,
    requestedScrollIndex: Int?,
    onSongSelected: (Song) -> Unit,
    onAlbumClick: (Song) -> Unit,
    modifier: Modifier = Modifier
) {
    val shouldDelay = loadingTweaks.delayAll || loadingTweaks.delayAlbumCarousel
    val shouldApplyPausedScale = !isPlayingProvider() && !playWhenReadyProvider()
    // Use a short deterministic tween instead of spring(StiffnessLow). The original
    // spring took ~1s to settle, producing ~60 frames of graphicsLayer invalidations
    // that overlapped with any subsequent sheet-collapse gesture. A 260 ms tween
    // finishes well before the user can start the next gesture, keeping the album
    // art's "pause squish" visible but removing the long tail of frame work.
    val albumArtScale by animateFloatAsState(
        targetValue = if (shouldApplyPausedScale) 0.95f else 1f,
        animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
        label = "AlbumArtScale"
    )

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
    ) {
        val carouselHeight = when (carouselStyle) {
            CarouselStyle.NO_PEEK -> maxWidth
            CarouselStyle.ONE_PEEK -> maxWidth * 0.8f
            CarouselStyle.TWO_PEEK -> maxWidth * 0.6f
            else -> maxWidth * 0.8f
        }

        DelayedContent(
            shouldDelay = shouldDelay,
            showPlaceholders = loadingTweaks.showPlaceholders,
            applyPlaceholderDelayOnClose = loadingTweaks.applyPlaceholdersOnClose,
            switchOnDragRelease = loadingTweaks.switchOnDragRelease,
            isSheetDragGestureActive = isSheetDragGestureActive,
            sharedBoundsModifier = Modifier.fillMaxWidth().height(carouselHeight),
            expansionFractionProvider = expansionFractionProvider,
            isExpandedOverride = currentSheetState == PlayerSheetState.EXPANDED,
            normalStartThreshold = 0.08f,
            delayAppearThreshold = loadingTweaks.contentAppearThresholdPercent / 100f,
            delayCloseThreshold = 1f - (loadingTweaks.contentCloseThresholdPercent / 100f),
            placeholder = {
                if (loadingTweaks.transparentPlaceholders) {
                    Box(
                        Modifier
                            .height(carouselHeight)
                            .fillMaxWidth()
                            .graphicsLayer {
                                scaleX = albumArtScale
                                scaleY = albumArtScale
                            }
                    )
                } else {
                    AlbumPlaceholder(
                        height = carouselHeight,
                        color = placeholderColor,
                        onColor = placeholderOnColor,
                        modifier = Modifier.graphicsLayer {
                            scaleX = albumArtScale
                            scaleY = albumArtScale
                        }
                    )
                }
            }
        ) {
            AlbumCarouselSection(
                currentSong = song,
                queue = currentPlaybackQueue,
                expansionFraction = 1f,
                currentMediaItemIndex = currentMediaItemIndex,
                requestedScrollIndex = requestedScrollIndex,
                onSongSelected = { newSong ->
                    if (newSong.id != song.id) {
                        onSongSelected(newSong)
                    }
                },
                onAlbumClick = onAlbumClick,
                carouselStyle = carouselStyle,
                modifier = Modifier
                    .height(carouselHeight)
                    .graphicsLayer {
                        scaleX = albumArtScale
                        scaleY = albumArtScale
                    },
                albumArtQuality = albumArtQuality,
                playbackStartedProvider = isPlayingProvider
            )
        }
    }
}

@Composable
private fun FullPlayerControlsSection(
    loadingTweaks: FullPlayerLoadingTweaks,
    isSheetDragGestureActive: Boolean,
    expansionFractionProvider: () -> Float,
    currentSheetState: PlayerSheetState,
    placeholderColor: Color,
    placeholderOnColor: Color,
    isPlayingProvider: () -> Boolean,
    isBufferingProvider: () -> Boolean = { false },
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    transportPlayPauseColors: TransportButtonColors,
    transportSkipColors: TransportButtonColors,
    isShuffleEnabledProvider: () -> Boolean,
    shuffleTransitionInProgress: Boolean,
    repeatModeProvider: () -> Int,
    isFavoriteProvider: () -> Boolean,
    onShuffleToggle: () -> Unit,
    onRepeatToggle: () -> Unit,
    onFavoriteToggle: () -> Unit,
    isGradientTheme: Boolean = false,
    isBlurActive: Boolean = false,
    onLyricsClick: () -> Unit = {},
    onAddToPlaylistClick: () -> Unit = {},
    morphTracker: ArtworkMorphTracker? = null,
    rootCoordsHolder: LayoutCoordsHolder? = null
) {
    val stableControlAnimationSpec = remember {
        tween<Float>(durationMillis = 240, easing = FastOutSlowInEasing)
    }
    val shouldDelay = if (morphTracker != null) false else (loadingTweaks.delayAll || loadingTweaks.delayControls)

    DelayedContent(
        shouldDelay = shouldDelay,
        showPlaceholders = loadingTweaks.showPlaceholders,
        applyPlaceholderDelayOnClose = loadingTweaks.applyPlaceholdersOnClose,
        switchOnDragRelease = loadingTweaks.switchOnDragRelease,
        isSheetDragGestureActive = isSheetDragGestureActive,
        // Height follows the controls (they auto-size to the display), never squashed.
        sharedBoundsModifier = Modifier.fillMaxWidth().heightIn(min = 182.dp),
        expansionFractionProvider = expansionFractionProvider,
        isExpandedOverride = currentSheetState == PlayerSheetState.EXPANDED,
        // Stay opaque from expansion = 0 when morphing so transport buttons fly straight out of MiniPlayer.
        normalStartThreshold = if (morphTracker != null) 0f else 0.42f,
        disableBaseFade = morphTracker != null,
        delayAppearThreshold = loadingTweaks.contentAppearThresholdPercent / 100f,
        delayCloseThreshold = 1f - (loadingTweaks.contentCloseThresholdPercent / 100f),
        placeholder = {
            if (loadingTweaks.transparentPlaceholders) {
                Box(Modifier.fillMaxWidth().height(182.dp))
            } else {
                ControlsPlaceholder(placeholderColor, placeholderOnColor)
            }
        }
    ) {
        ExpressivePlayerControls(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp, bottom = 4.dp),
            isPlayingProvider = isPlayingProvider,
            isBufferingProvider = isBufferingProvider,
            onPlayPause = onPlayPause,
            onPrevious = onPrevious,
            onNext = onNext,
            isShuffleEnabled = isShuffleEnabledProvider(),
            repeatMode = repeatModeProvider(),
            onShuffleToggle = onShuffleToggle,
            onRepeatToggle = onRepeatToggle,
            onLyricsClick = onLyricsClick,
            onAddToPlaylistClick = onAddToPlaylistClick,
            playPauseContainer = transportPlayPauseColors.container,
            playPauseContent = transportPlayPauseColors.content,
            skipContainer = transportSkipColors.container,
            skipContent = transportSkipColors.content,
            isBlurActive = isBlurActive,
            morphTracker = morphTracker,
            expansionFractionProvider = expansionFractionProvider,
            rootCoordsHolder = rootCoordsHolder
        )
    }
}

@Composable
private fun FullPlayerProgressSection(
    song: Song,
    playbackMetadataMediaId: String?,
    playbackMetadataMimeType: String?,
    playbackMetadataBitrate: Int?,
    playbackMetadataSampleRate: Int?,
    playbackMetadataBitDepth: Int? = null,
    playbackMetadataFormatTag: String? = null,
    onFormatBadgeClick: () -> Unit = {},
    currentPositionProvider: () -> Long,
    totalDurationValue: Long,
    showPlayerFileInfo: Boolean,
    onSeek: (Long) -> Unit,
    expansionFractionProvider: () -> Float,
    isPlayingProvider: () -> Boolean,
    currentSheetState: PlayerSheetState,
    progressActiveColor: Color,
    playerOnBaseColor: Color,
    allowRealtimeUpdates: Boolean,
    isSheetDragGestureActive: Boolean,
    loadingTweaks: FullPlayerLoadingTweaks,
    morphTracker: ArtworkMorphTracker? = null
) {
    val isMetadataForCurrentSong = playbackMetadataMediaId == null ||
        playbackMetadataMediaId == song.id ||
        playbackMetadataMediaId == song.youtubeId ||
        playbackMetadataMediaId.removePrefix("youtube_") == song.id.removePrefix("youtube_") ||
        (playbackMetadataMediaId.isNotEmpty() && (
            song.contentUriString.contains(playbackMetadataMediaId) ||
            song.contentUriString.contains(playbackMetadataMediaId.removePrefix("monochrome_"))
        ))
    val local = song.takeIf { it.isLocal }
    val audioMimeType = if (isMetadataForCurrentSong) playbackMetadataMimeType ?: local?.mimeType else local?.mimeType
    val audioBitrate = if (isMetadataForCurrentSong) playbackMetadataBitrate ?: local?.bitrate else local?.bitrate
    val audioSampleRate = if (isMetadataForCurrentSong) playbackMetadataSampleRate ?: local?.sampleRate else local?.sampleRate
    val audioBitDepth = if (isMetadataForCurrentSong) playbackMetadataBitDepth else null
    val audioFormatTag = if (isMetadataForCurrentSong) playbackMetadataFormatTag else null

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                alpha = morphTracker?.evaluate(expansionFractionProvider())?.nonArtAlpha ?: 1f
                compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
            }
    ) {
        PlayerProgressBarSection(
            songId = song.id,
            currentPositionProvider = currentPositionProvider,
            totalDurationValue = totalDurationValue,
            songDurationHintMs = song.duration,
            audioMimeType = audioMimeType,
            audioBitrate = audioBitrate,
            audioSampleRate = audioSampleRate,
            audioBitDepth = audioBitDepth,
            audioFormatTag = audioFormatTag,
            onFormatBadgeClick = onFormatBadgeClick,
            showAudioFileInfo = showPlayerFileInfo,
            onSeek = onSeek,
            expansionFractionProvider = expansionFractionProvider,
            isPlayingProvider = isPlayingProvider,
            currentSheetState = currentSheetState,
            activeTrackColor = progressActiveColor,
            inactiveTrackColor = playerOnBaseColor.copy(alpha = 0.2f),
            thumbColor = progressActiveColor,
            timeTextColor = playerOnBaseColor,
            allowRealtimeUpdates = allowRealtimeUpdates,
            isSheetDragGestureActive = isSheetDragGestureActive,
            loadingTweaks = loadingTweaks
        )
    }
}

private fun resolveQueueIndex(
    queue: ImmutableList<Song>,
    songId: String,
    currentMediaItemIndex: Int
): Int? {
    if (currentMediaItemIndex in queue.indices && queue[currentMediaItemIndex].id == songId) {
        return currentMediaItemIndex
    }
    return queue.indexOfFirst { it.id == songId }.takeIf { it >= 0 }
}

private fun predictSkipNextCarouselIndex(
    currentIndex: Int?,
    queue: ImmutableList<Song>,
    repeatMode: Int,
    isRemotePlaybackActive: Boolean
): Int? {
    if (isRemotePlaybackActive || queue.size <= 1) return null
    val safeCurrentIndex = currentIndex?.takeIf { it in queue.indices } ?: return null

    return when {
        safeCurrentIndex < queue.lastIndex -> safeCurrentIndex + 1
        repeatMode == Player.REPEAT_MODE_ALL -> 0
        else -> null
    }
}

private fun predictSkipPreviousCarouselIndex(
    currentIndex: Int?,
    queue: ImmutableList<Song>,
    currentPositionMs: Long,
    repeatMode: Int,
    isRemotePlaybackActive: Boolean
): Int? {
    if (isRemotePlaybackActive || queue.size <= 1) return null
    if (currentPositionMs > PREVIOUS_TRACK_RESTART_THRESHOLD_MS) return null
    val safeCurrentIndex = currentIndex?.takeIf { it in queue.indices } ?: return null

    return when {
        safeCurrentIndex > 0 -> safeCurrentIndex - 1
        repeatMode == Player.REPEAT_MODE_ALL -> queue.lastIndex
        else -> null
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun FullPlayerSongMetadataSection(
    song: Song,
    currentSongArtists: List<Artist>,
    loadingTweaks: FullPlayerLoadingTweaks,
    isSheetDragGestureActive: Boolean,
    expansionFractionProvider: () -> Float,
    currentSheetState: PlayerSheetState,
    placeholderColor: Color,
    placeholderOnColor: Color,
    isLandscape: Boolean,
    onLyricsClick: () -> Unit,
    onShareClick: () -> Unit,
    playerOnBaseColor: Color,
    playerViewModel: PlayerViewModel,
    gradientEdgeColor: Color,
    chipColor: Color,
    chipContentColor: Color,
    onQueueClick: () -> Unit,
    onArtistClick: () -> Unit,
    isGradientTheme: Boolean = false,
    isFavoriteProvider: () -> Boolean = { false },
    onFavoriteToggle: () -> Unit = {},
    morphTracker: ArtworkMorphTracker? = null,
    rootCoordsHolder: LayoutCoordsHolder? = null
) {
    val shouldDelay = if (morphTracker != null) false else (loadingTweaks.delayAll || loadingTweaks.delaySongMetadata)

    DelayedContent(
        shouldDelay = shouldDelay,
        showPlaceholders = loadingTweaks.showPlaceholders,
        applyPlaceholderDelayOnClose = loadingTweaks.applyPlaceholdersOnClose,
        switchOnDragRelease = loadingTweaks.switchOnDragRelease,
        isSheetDragGestureActive = isSheetDragGestureActive,
        sharedBoundsModifier = Modifier.fillMaxWidth().heightIn(min = 70.dp),
        expansionFractionProvider = expansionFractionProvider,
        isExpandedOverride = currentSheetState == PlayerSheetState.EXPANDED,
        // Stay opaque from expansion = 0 when morphing so title & artist fly straight out of MiniPlayer.
        normalStartThreshold = if (morphTracker != null) 0f else 0.20f,
        disableBaseFade = morphTracker != null,
        delayAppearThreshold = loadingTweaks.contentAppearThresholdPercent / 100f,
        delayCloseThreshold = 1f - (loadingTweaks.contentCloseThresholdPercent / 100f),
        placeholder = {
            if (loadingTweaks.transparentPlaceholders) {
                Box(Modifier.fillMaxWidth().height(70.dp))
            } else {
                MetadataPlaceholder(
                    expansionFractionProvider = expansionFractionProvider,
                    color = placeholderColor,
                    onColor = placeholderOnColor,
                    showQueueButtons = isLandscape
                )
            }
        }
    ) {
        SongMetadataDisplaySection(
            modifier = Modifier
                .padding(start = 0.dp),
            onClickLyrics = onLyricsClick,
            onClickShare = onShareClick,
            song = song,
            currentSongArtists = currentSongArtists,
            expansionFractionProvider = expansionFractionProvider,
            textColor = playerOnBaseColor,
            artistTextColor = playerOnBaseColor.copy(alpha = 0.7f),
            playerViewModel = playerViewModel,
            gradientEdgeColor = gradientEdgeColor,
            chipColor = chipColor,
            chipContentColor = chipContentColor,
            showQueueButton = isLandscape,
            onClickQueue = onQueueClick,
            onClickArtist = onArtistClick,
            isGradientTheme = isGradientTheme,
            isFavoriteProvider = isFavoriteProvider,
            onFavoriteToggle = onFavoriteToggle,
            morphTracker = morphTracker,
            rootCoordsHolder = rootCoordsHolder
        )
    }
}

@Composable
private fun FullPlayerPortraitContent(
    paddingValues: PaddingValues,
    artworkModel: String?,
    albumArtQuality: AlbumArtQuality,
    canvasVideoUrl: String? = null,
    onSwipeNext: () -> Unit,
    onSwipePrevious: () -> Unit,
    albumCoverSection: @Composable (Modifier) -> Unit,
    songMetadataSection: @Composable () -> Unit,
    playerProgressSection: @Composable () -> Unit,
    controlsSection: @Composable () -> Unit,
    morphTracker: ArtworkMorphTracker? = null,
    expansionFractionProvider: (() -> Float)? = null,
    rootCoordsHolder: LayoutCoordsHolder? = null
) {
    val latestNext by rememberUpdatedState(onSwipeNext)
    val latestPrev by rememberUpdatedState(onSwipePrevious)
    val density = LocalDensity.current
    val artBounds = remember(morphTracker) { morphTracker?.artBounds ?: MorphElementBounds() }
    val miniArtSizePx = remember(density) { with(density) { MiniPlayerMorphMetrics.ArtSize.toPx() } }
    val miniArtLeftPx = remember(density) { with(density) { MiniPlayerMorphMetrics.ArtLeft.toPx() } }
    val miniArtTopPx = remember(density) { with(density) { MiniPlayerMorphMetrics.ArtTop.toPx() } }
    // Measured heights of the info block (title + progress) and the controls block.
    var infoHeightPx by remember { mutableIntStateOf(0) }
    var controlsHeightPx by remember { mutableIntStateOf(0) }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        // Auto layout for any display: the cover is the full square poster at the top; the
        // title overlaps its faded bottom edge; any extra height goes above the controls.
        // On short screens the cover is trimmed so everything still fits.
        val padTop = paddingValues.calculateTopPadding()
        val padBottom = paddingValues.calculateBottomPadding()
        val overlap = 64.dp
        val infoH = with(density) { infoHeightPx.toDp() }
        val controlsH = with(density) { controlsHeightPx.toDp() }
        val squareTopSpace = (maxWidth - overlap - padTop).coerceAtLeast(0.dp)
        // On phones with 3-button navigation, padBottom is large (~48dp). Adding extra fixed bottom
        // space pushes the toggle row unnaturally far up above the buttons. We adjust the bottom
        // spacing dynamically: for gesture nav (~16-24dp or less), keep ~16-20dp breathing room;
        // for 3-button nav (>32dp), taper the bottom space down to avoid a double gap.
        val extraBottomSpace = (22.dp - (padBottom - 16.dp).coerceAtLeast(0.dp)).coerceIn(4.dp, 22.dp)
        val availableTopSpace = (maxHeight - padTop - padBottom - extraBottomSpace - infoH - controlsH - 18.dp).coerceAtLeast(0.dp)
        val topSpace = when {
            infoHeightPx == 0 || controlsHeightPx == 0 -> squareTopSpace
            // Tall screens: the cover takes all spare height, so there is no gap between the
            // audio details and the controls.
            availableTopSpace > squareTopSpace -> availableTopSpace
            // Short screens: trim the cover so everything fits.
            else -> availableTopSpace
        }
        val coverHeight = padTop + topSpace + overlap

        ImmersiveCoverBackdrop(
            artworkModel = artworkModel,
            albumArtQuality = albumArtQuality,
            visibleProvider = { true },
            canvasVideoUrl = canvasVideoUrl,
            morphTracker = morphTracker,
            expansionFractionProvider = expansionFractionProvider,
            modifier = Modifier
                .fillMaxWidth()
                .height(coverHeight)
                .captureUntransformedBounds(rootCoordsHolder, artBounds)
                .graphicsLayer {
                    if (morphTracker == null || expansionFractionProvider == null || !artBounds.hasBounds || size.width <= 0f || size.height <= 0f) {
                        androidx.compose.ui.graphics.TransformOrigin.Center.let { transformOrigin = it }
                        scaleX = 1f
                        scaleY = 1f
                        translationX = 0f
                        translationY = 0f
                        clip = false
                        return@graphicsLayer
                    }
                    val s = morphTracker.evaluate(expansionFractionProvider())
                    if (s.rawFraction >= 0.999f) {
                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin.Center
                        scaleX = 1f
                        scaleY = 1f
                        translationX = 0f
                        translationY = 0f
                        clip = false
                        return@graphicsLayer
                    }
                    val destX = artBounds.offset.x
                    val destY = artBounds.offset.y
                    val curW = androidx.compose.ui.util.lerp(miniArtSizePx, size.width, s.sizeT)
                    val curH = androidx.compose.ui.util.lerp(miniArtSizePx, size.height, s.sizeT)
                    val sx = (curW / size.width).coerceAtLeast(0.01f)
                    val sy = (curH / size.height).coerceAtLeast(0.01f)
                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0f)
                    scaleX = sx
                    scaleY = sy
                    translationX = (miniArtLeftPx - destX) * (1f - s.posT)
                    translationY = (miniArtTopPx - destY) * (1f - s.posT)
                    val miniCornerPx = miniArtSizePx * 0.5f
                    val targetVisualR = androidx.compose.ui.util.lerp(miniCornerPx, 0f, s.sizeT)
                    val rx = (targetVisualR / sx).coerceIn(0f, size.width * 0.5f)
                    val ry = (targetVisualR / sy).coerceIn(0f, size.height * 0.5f)
                    clip = true
                    shape = DynamicMorphRoundedShape(rxPx = rx, ryPx = ry)
                }
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Area over the cover: swipe it to change tracks.
            Spacer(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(topSpace)
                    .pointerInput(Unit) {
                        var total = 0f
                        detectHorizontalDragGestures(
                            onDragStart = { total = 0f },
                            onDragEnd = {
                                val threshold = 72.dp.toPx()
                                if (total < -threshold) latestNext() else if (total > threshold) latestPrev()
                                total = 0f
                            },
                            onDragCancel = { total = 0f }
                        ) { change, dragAmount ->
                            change.consume()
                            total += dragAmount
                        }
                    }
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .onGloballyPositioned { if (it.size.height != infoHeightPx) infoHeightPx = it.size.height },
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(Modifier.align(Alignment.Start)) {
                    songMetadataSection()
                }
                playerProgressSection()
            }

            Spacer(Modifier.weight(1f).heightIn(min = 18.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .onGloballyPositioned { if (it.size.height != controlsHeightPx) controlsHeightPx = it.size.height }
            ) {
                controlsSection()
            }
            Spacer(Modifier.height(extraBottomSpace))
        }
    }
}

@Composable
private fun FullPlayerLandscapeContent(
    paddingValues: PaddingValues,
    albumCoverSection: @Composable (Modifier) -> Unit,
    songMetadataSection: @Composable () -> Unit,
    playerProgressSection: @Composable () -> Unit,
    controlsSection: @Composable () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(paddingValues)
            .padding(
                horizontal = 24.dp,
                vertical = 0.dp
            ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        albumCoverSection(
            Modifier
                .fillMaxHeight()
                .weight(1f)
        )
        Spacer(Modifier.width(9.dp))
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .weight(1f)
                .padding(
                    horizontal = 0.dp,
                    vertical = 0.dp
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceEvenly
        ) {
            songMetadataSection()
            playerProgressSection()
            controlsSection()
        }
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun SongMetadataDisplaySection(
    song: Song?,
    currentSongArtists: List<Artist>,
    expansionFractionProvider: () -> Float,
    textColor: Color,
    artistTextColor: Color,
    gradientEdgeColor: Color,
    playerViewModel: PlayerViewModel,
    chipColor: Color,
    chipContentColor: Color,
    onClickLyrics: () -> Unit,
    onClickShare: () -> Unit,
    showQueueButton: Boolean,
    onClickQueue: () -> Unit,
    onClickArtist: () -> Unit,
    modifier: Modifier = Modifier,
    isGradientTheme: Boolean = false,
    isFavoriteProvider: () -> Boolean = { false },
    onFavoriteToggle: () -> Unit = {},
    morphTracker: ArtworkMorphTracker? = null,
    rootCoordsHolder: LayoutCoordsHolder? = null
) {
    val actionButtonGradientBrush = remember(chipColor) {
        Brush.verticalGradient(
            listOf(
                chipColor.copy(alpha = 0.65f),
                chipColor.copy(alpha = 0.45f)
            )
        )
    }

    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 70.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        song?.let { currentSong ->
            PlayerSongInfo(
                title = currentSong.title,
                artist = currentSong.displayArtist,
                artistId = currentSong.artistId,
                artists = currentSongArtists,
                expansionFractionProvider = expansionFractionProvider,
                textColor = textColor,
                artistTextColor = artistTextColor,
                gradientEdgeColor = gradientEdgeColor,
                playerViewModel = playerViewModel,
                onClickArtist = onClickArtist,
                morphTracker = morphTracker,
                rootCoordsHolder = rootCoordsHolder,
                modifier = Modifier
                    .weight(1f)
                    .align(Alignment.CenterVertically)
            )
        }
        
        val stablePlayerState by playerViewModel.stablePlayerState.collectAsStateWithLifecycle()
        val isBuffering = stablePlayerState.isBuffering


        // Portrait shows its loader inside the play button; only landscape keeps this chip.
        AnimatedVisibility(
            visible = isBuffering && showQueueButton,
            enter = scaleIn(
                initialScale = 0.85f,
                animationSpec = tween(
                    durationMillis = 400,
                    delayMillis = 80,
                    easing = FastOutSlowInEasing
                )
            ) + fadeIn(
                animationSpec = tween(
                    durationMillis = 300,
                    delayMillis = 80
                )
            ),
            exit = scaleOut(
                targetScale = 0.85f,
                animationSpec = tween(
                    durationMillis = 300,
                    easing = FastOutSlowInEasing
                )
            ) + fadeOut(
                animationSpec = tween(
                    durationMillis = 200
                )
            )
        ) {
            val bufferShape = CircleShape
            Surface(
                shape = bufferShape,
                color = if (isGradientTheme) Color.Transparent else chipColor,
                modifier = Modifier
                    .padding(end = 8.dp)
                    .then(
                        if (isGradientTheme) {
                            Modifier.background(brush = actionButtonGradientBrush, shape = bufferShape)
                        } else {
                            Modifier
                        }
                    )
            ) {
                Box(
                    modifier = Modifier.padding(10.dp), 
                    contentAlignment = Alignment.Center
                ) {
                    LoadingIndicator(
                        modifier = Modifier.size(28.dp),
                        color = chipContentColor
                    )
                }
            }
        }

        val lyricsShape = RoundedCornerShape(
            topStart = 50.dp, topEnd = 6.dp,
            bottomStart = 50.dp, bottomEnd = 6.dp
        )
        val moreShape = RoundedCornerShape(
            topStart = 6.dp, topEnd = 6.dp,
            bottomStart = 6.dp, bottomEnd = 6.dp
        )
        val queueShape = RoundedCornerShape(
            topStart = 6.dp, topEnd = 50.dp,
            bottomStart = 6.dp, bottomEnd = 50.dp
        )

        if (showQueueButton) {
            // Landscape mode: [Lyrics] [Theme] [⋮] [Queue]
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Lyrics button
                Box(
                    modifier = Modifier
                        .size(height = 42.dp, width = 44.dp)
                        .clip(lyricsShape)
                        .then(
                            if (isGradientTheme) {
                                Modifier.background(brush = actionButtonGradientBrush)
                            } else {
                                Modifier.background(chipColor)
                            }
                        )
                        .clickable { onClickLyrics() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(R.drawable.rounded_lyrics_24),
                        contentDescription = stringResource(R.string.presentation_batch_g_player_cd_lyrics),
                        tint = chipContentColor
                    )
                }
                // Share / More options button
                Box(
                    modifier = Modifier
                        .size(height = 42.dp, width = 44.dp)
                        .clip(moreShape)
                        .then(
                            if (isGradientTheme) {
                                Modifier.background(brush = actionButtonGradientBrush)
                            } else {
                                Modifier.background(chipColor)
                            }
                        )
                        .clickable { onClickShare() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(R.drawable.rounded_more_vert_24),
                        contentDescription = stringResource(R.string.cd_player_more_options),
                        tint = chipContentColor
                    )
                }
                // Queue button
                Box(
                    modifier = Modifier
                        .size(height = 42.dp, width = 44.dp)
                        .clip(queueShape)
                        .then(
                            if (isGradientTheme) {
                                Modifier.background(brush = actionButtonGradientBrush)
                            } else {
                                Modifier.background(chipColor)
                            }
                        )
                        .clickable { onClickQueue() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(R.drawable.rounded_queue_music_24),
                        contentDescription = stringResource(R.string.presentation_batch_g_player_cd_queue),
                        tint = chipContentColor
                    )
                }
            }
        } else {
            // Portrait Mode: like button (lyrics live in the bottom toolbar, more options in its menu)
            val isFav = isFavoriteProvider()
            val heartScale by animateFloatAsState(
                targetValue = if (isFav) 1.12f else 1f,
                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
                label = "heartScale"
            )
            Box(
                modifier = Modifier
                    .size(58.dp)
                    .graphicsLayer {
                        alpha = morphTracker?.evaluate(expansionFractionProvider())?.nonArtAlpha ?: 1f
                    }
                    .clip(CircleShape)
                    .background(textColor.copy(alpha = 0.12f))
                    .clickable(onClick = onFavoriteToggle),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isFav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = "Like",
                    tint = if (isFav) LocalMaterialTheme.current.primary else textColor,
                    modifier = Modifier
                        .size(30.dp)
                        .graphicsLayer {
                            scaleX = heartScale
                            scaleY = heartScale
                        }
                )
            }
        }
    }
}

@Composable
private fun PlayerProgressBarSection(
    songId: String,
    currentPositionProvider: () -> Long,
    totalDurationValue: Long,
    songDurationHintMs: Long,
    audioMimeType: String?,
    audioBitrate: Int?,
    audioSampleRate: Int?,
    audioBitDepth: Int? = null,
    audioFormatTag: String? = null,
    onFormatBadgeClick: () -> Unit = {},
    showAudioFileInfo: Boolean,
    onSeek: (Long) -> Unit,
    expansionFractionProvider: () -> Float,
    isPlayingProvider: () -> Boolean,
    currentSheetState: PlayerSheetState,
    activeTrackColor: Color,
    inactiveTrackColor: Color,
    thumbColor: Color,
    timeTextColor: Color,
    allowRealtimeUpdates: Boolean = true,
    isSheetDragGestureActive: Boolean = false,
    loadingTweaks: FullPlayerLoadingTweaks? = null,
    modifier: Modifier = Modifier
) {
    val progressSectionHorizontalInset = 0.dp
    val isVisible by remember(expansionFractionProvider) {
        // Start smooth-progress sampling at 40% expansion — not at 1%.
        // The seekbar is fully transparent below this point, so sampling early
        // wastes CPU and causes the old stale-jump artifact when realtime updates enable.
        derivedStateOf { expansionFractionProvider() > 0.40f }
    }
    val isExpanded by remember(currentSheetState, expansionFractionProvider) {
        derivedStateOf {
            currentSheetState == PlayerSheetState.EXPANDED && expansionFractionProvider() >= 0.995f
        }
    }
    val shouldRunRealtimeUpdates = allowRealtimeUpdates && isVisible

    val reportedDuration = totalDurationValue.coerceAtLeast(0L)
    val hintDuration = songDurationHintMs.coerceAtLeast(0L)
    val displayDurationValue = when {
        reportedDuration <= 0L && hintDuration <= 0L -> 0L
        reportedDuration <= 0L -> hintDuration
        hintDuration <= 0L -> reportedDuration
        kotlin.math.abs(reportedDuration - hintDuration) <= 1500L -> reportedDuration
        else -> minOf(reportedDuration, hintDuration)
    }
    val displayAudioMetaLabel = rememberPlayerAudioDetails(
        showAudioFileInfo, audioMimeType, audioBitrate, audioSampleRate, audioBitDepth, audioFormatTag
    )
    val durationForCalc = displayDurationValue.coerceAtLeast(1L)
    
    // Pass isVisible to rememberSmoothProgress
    val (smoothProgressState, _) = rememberSmoothProgress(
        isPlayingProvider = isPlayingProvider,
        currentPositionProvider = currentPositionProvider,
        totalDuration = displayDurationValue,
        songId = songId,
        // 120ms @ expanded matches the 120Hz display interval for silky smooth motion.
        // 280ms while collapsing/collapseda — saves battery, seekbar not visible anyway.
        sampleWhilePlayingMs = if (isExpanded) 120L else 280L,
        sampleWhilePausedMs = 800L,
        isVisible = shouldRunRealtimeUpdates
    )

    var sliderDragValue by remember(songId) { mutableStateOf<Float?>(null) }
    // Held seek target (fraction) — mirrors PlayerSeekBar so the slider stays where the user
    // dropped it until real playback catches up. Fraction-based so it survives duration drift.
    var targetSeekFraction by remember(songId) { mutableFloatStateOf(-1f) }
    var lastSeekFinishedTime by remember(songId) { mutableLongStateOf(0L) }

    // Reset seek state on song change to avoid stale position from previous song.
    LaunchedEffect(songId) {
        sliderDragValue = null
        targetSeekFraction = -1f
        lastSeekFinishedTime = 0L
    }

    // Release the held target once smooth progress catches up (within 4%) or after a 5 s
    // safety net — same thresholds as the LyricsSheet PlayerSeekBar. Re-keying on songId
    // restarts the snapshotFlow so the new song's progress drives the catch-up cleanly.
    LaunchedEffect(songId) {
        snapshotFlow { smoothProgressState.value }.collect { progress ->
            if (sliderDragValue != null) return@collect
            val target = targetSeekFraction
            if (target < 0f) return@collect
            val timeSinceSeek = System.currentTimeMillis() - lastSeekFinishedTime
            val diff = kotlin.math.abs(progress - target)
            if (timeSinceSeek > 5000L || diff < 0.04f) {
                targetSeekFraction = -1f
            }
        }
    }

    val interactionSource = remember { MutableInteractionSource() }
    val shouldAnimateWavyProgress by remember(shouldRunRealtimeUpdates, isPlayingProvider) {
        derivedStateOf { shouldRunRealtimeUpdates && isPlayingProvider() }
    }

    // Always drive the thumb from smoothed progress to avoid visual jumps from 500ms raw ticks.
    val animatedProgressState = remember(smoothProgressState) {
        derivedStateOf {
            when {
                sliderDragValue != null -> sliderDragValue!!
                targetSeekFraction >= 0f -> targetSeekFraction
                else -> smoothProgressState.value
            }
        }
    }

    // No LaunchedEffect/snapshotFlow needed anymore. 
    // smoothProgressState is already 60fps animated.

    val effectivePositionState = remember(durationForCalc, animatedProgressState, isVisible, displayDurationValue) {
        derivedStateOf {
             val progress = animatedProgressState.value
             (progress * durationForCalc).roundToLong().coerceIn(0L, displayDurationValue)
        }
    }

    val shouldDelay = loadingTweaks?.let { it.delayAll || it.delayProgressBar } ?: false

    val placeholderColor = LocalMaterialTheme.current.onPrimaryContainer.copy(alpha = 0.25f)
    val placeholderOnColor = LocalMaterialTheme.current.onPrimaryContainer.copy(alpha = 0.2f)

    DelayedContent(
        shouldDelay = shouldDelay,
        showPlaceholders = loadingTweaks?.showPlaceholders ?: false,
        applyPlaceholderDelayOnClose = loadingTweaks?.applyPlaceholdersOnClose ?: true,
        switchOnDragRelease = loadingTweaks?.switchOnDragRelease ?: false,
        isSheetDragGestureActive = isSheetDragGestureActive,
        sharedBoundsModifier = Modifier.fillMaxWidth().heightIn(min = 70.dp),
        expansionFractionProvider = expansionFractionProvider,
        isExpandedOverride = currentSheetState == PlayerSheetState.EXPANDED,
        normalStartThreshold = 0.34f,
        delayAppearThreshold = (loadingTweaks?.contentAppearThresholdPercent ?: 0) / 100f,
        delayCloseThreshold = 1f - ((loadingTweaks?.contentCloseThresholdPercent ?: 0) / 100f),
        placeholder = {
             if (loadingTweaks?.transparentPlaceholders == true) {
                 Box(Modifier.fillMaxWidth().heightIn(min = 70.dp))
             } else {
                 ProgressPlaceholder(
                     color = placeholderColor,
                     onColor = placeholderOnColor,
                     showAudioMetaChip = showAudioFileInfo && !displayAudioMetaLabel.isNullOrBlank()
                 )
             }
        }
    ) {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .heightIn(min = 70.dp)
        ) {
            // Isolated Slider Component
            // Wrapped in a Box with detectVerticalDragGestures to prevent the outer
            // playerSheetVerticalDragGesture from intercepting slider touches. If the
            // user's drag has a vertical component, the inner handler absorbs it (consuming
            // the events) so the sheet-collapse gesture never activates in this area.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .pointerInput(Unit) {
                        detectVerticalDragGestures(onVerticalDrag = { _, _ -> })
                    }
            ) {
                EfficientSlider(
                    valueState = animatedProgressState,
                    onValueChange = { sliderDragValue = it },
                    onValueCommit = { finalValue ->
                        val targetMs = (finalValue * durationForCalc).roundToLong()
                        targetSeekFraction = finalValue
                        lastSeekFinishedTime = System.currentTimeMillis()
                        onSeek(targetMs)
                        sliderDragValue = null
                    },
                    thumbColor = thumbColor,
                    activeTrackColor = activeTrackColor,
                    inactiveTrackColor = inactiveTrackColor,
                    interactionSource = interactionSource,
                    isPlaying = shouldAnimateWavyProgress,
                    trackEdgePadding = progressSectionHorizontalInset,
                    transitionKey = songId
                )
            }

            // Isolated Time Labels
            EfficientTimeLabels(
                positionState = effectivePositionState,
                duration = displayDurationValue,
                isVisible = isVisible,
                textColor = timeTextColor,
                audioMetaLabel = displayAudioMetaLabel,
                horizontalTrackInset = progressSectionHorizontalInset,
                onBadgeClick = onFormatBadgeClick
            )
        }
    }
}

@Composable
private fun EfficientSlider(
    valueState: androidx.compose.runtime.State<Float>,
    onValueChange: (Float) -> Unit,
    onValueCommit: (Float) -> Unit,
    thumbColor: Color,
    activeTrackColor: Color,
    inactiveTrackColor: Color,
    interactionSource: MutableInteractionSource,
    isPlaying: Boolean,
    trackEdgePadding: Dp,
    transitionKey: Any? = null
) {
    val haptics = LocalHapticFeedback.current
    val currentOnValueChange = rememberUpdatedState(onValueChange)
    val currentHaptics = rememberUpdatedState(haptics)
    val lastHapticStep = remember { intArrayOf(-1) }
    val onValueChangeWithHaptics = remember {
        { newValue: Float ->
            val quantized = (newValue.coerceIn(0f, 1f) * 20f).toInt()
            if (quantized != lastHapticStep[0]) {
                lastHapticStep[0] = quantized
                currentHaptics.value.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
            currentOnValueChange.value(newValue)
        }
    }

    WavySliderExpressive(
        value = valueState.value,
        onValueChange = onValueChangeWithHaptics,
        onValueCommit = onValueCommit,
        interactionSource = interactionSource,
        activeTrackColor = activeTrackColor,
        inactiveTrackColor = inactiveTrackColor,
        thumbColor = thumbColor,
        isPlaying = isPlaying,
        trackEdgePadding = trackEdgePadding,
        semanticsLabel = "Playback position",
        transitionKey = transitionKey,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp, horizontal = 0.dp)
    )
}

@Composable
private fun EfficientTimeLabels(
    positionState: androidx.compose.runtime.State<Long>,
    duration: Long,
    isVisible: Boolean,
    textColor: Color,
    audioMetaLabel: String?,
    horizontalTrackInset: Dp,
    onBadgeClick: (() -> Unit)? = null
) {
    val coarsePositionMs by remember(isVisible, positionState) {
        derivedStateOf {
            if (!isVisible) 0L
            else (positionState.value.coerceAtLeast(0L) / 1000L) * 1000L
        }
    }
    val posStr by remember(isVisible, coarsePositionMs) {
        derivedStateOf { if (isVisible) formatDuration(coarsePositionMs) else "--:--" }
    }
    val durStr = remember(isVisible, duration) {
        if (isVisible) formatDuration(duration.coerceAtLeast(0L)) else "--:--"
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 28.dp)
            .padding(horizontal = horizontalTrackInset)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.Center),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                posStr,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                fontWeight = FontWeight.SemiBold,
                color = textColor
            )
            Text(
                durStr,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                fontWeight = FontWeight.SemiBold,
                color = textColor
            )
        }

        if (audioMetaLabel != null) {
            PlayerAudioDetailsBadge(
                label = audioMetaLabel,
                color = textColor,
                onClick = onBadgeClick,
                modifier = Modifier.align(Alignment.Center).padding(horizontal = 48.dp),
            )
        }
    }
}

@Composable
private fun DelayedContent(
    shouldDelay: Boolean,
    showPlaceholders: Boolean,
    applyPlaceholderDelayOnClose: Boolean,
    switchOnDragRelease: Boolean,
    isSheetDragGestureActive: Boolean,
    sharedBoundsModifier: Modifier = Modifier,
    expansionFractionProvider: () -> Float,
    isExpandedOverride: Boolean = false,
    normalStartThreshold: Float,
    disableBaseFade: Boolean = false,
    delayAppearThreshold: Float,
    delayCloseThreshold: Float,
    placeholder: @Composable () -> Unit,
    content: @Composable () -> Unit
) {
    val appearThreshold = delayAppearThreshold.coerceIn(0f, 1f)
    val closeThreshold = delayCloseThreshold.coerceIn(0f, 1f)
    var isDelayGateOpen by remember(shouldDelay) { mutableStateOf(!shouldDelay) }

    LaunchedEffect(
        shouldDelay,
        appearThreshold,
        closeThreshold,
        applyPlaceholderDelayOnClose,
        switchOnDragRelease,
        isSheetDragGestureActive,
        isExpandedOverride,
        expansionFractionProvider
    ) {
        if (!shouldDelay) {
            isDelayGateOpen = true
            return@LaunchedEffect
        }

        if (switchOnDragRelease) {
            if (isSheetDragGestureActive) {
                return@LaunchedEffect
            }

            if (isExpandedOverride) {
                isDelayGateOpen = true
            } else {
                snapshotFlow { expansionFractionProvider().coerceIn(0f, 1f) }
                    .first { fraction -> fraction <= 0.001f }
                isDelayGateOpen = false
            }
            return@LaunchedEffect
        }

        var previousExpansionFraction = expansionFractionProvider().coerceIn(0f, 1f)
        var previousExpandedOverride = isExpandedOverride

        snapshotFlow {
            val rawExpansionFraction = expansionFractionProvider().coerceIn(0f, 1f)
            val effectiveExpansionFraction =
                if (isExpandedOverride && rawExpansionFraction >= 0.985f) 1f else rawExpansionFraction
            DelayedContentFrame(
                rawExpansionFraction = rawExpansionFraction,
                effectiveExpansionFraction = effectiveExpansionFraction,
                isExpandedOverride = isExpandedOverride
            )
        }.collect { frame ->
            val isCollapsingByFraction =
                frame.rawExpansionFraction < previousExpansionFraction - 0.001f
            val isExpandingByFraction =
                frame.rawExpansionFraction > previousExpansionFraction + 0.001f
            val justStartedCollapsing =
                previousExpandedOverride && !frame.isExpandedOverride
            val justStartedExpanding =
                !previousExpandedOverride && frame.isExpandedOverride
            val isCollapsing = isCollapsingByFraction || justStartedCollapsing
            val isExpanding = isExpandingByFraction || justStartedExpanding
            val isFullyExpanded =
                frame.isExpandedOverride && frame.effectiveExpansionFraction >= 0.985f

            if (frame.effectiveExpansionFraction <= 0.001f && !frame.isExpandedOverride) {
                isDelayGateOpen = false
            } else if (isFullyExpanded) {
                isDelayGateOpen = true
            } else if (isDelayGateOpen) {
                if (applyPlaceholderDelayOnClose &&
                    isCollapsing &&
                    frame.effectiveExpansionFraction <= closeThreshold
                ) {
                    isDelayGateOpen = false
                }
            } else if (
                frame.effectiveExpansionFraction >= appearThreshold &&
                    (!applyPlaceholderDelayOnClose || isExpanding || frame.isExpandedOverride)
            ) {
                isDelayGateOpen = true
            }

            previousExpansionFraction = frame.rawExpansionFraction
            previousExpandedOverride = frame.isExpandedOverride
        }
    }

    val baseAlphaProvider = remember(normalStartThreshold, expansionFractionProvider) {
        {
            ((expansionFractionProvider().coerceIn(0f, 1f) - normalStartThreshold) /
                (1f - normalStartThreshold).coerceAtLeast(0.001f))
                .coerceIn(0f, 1f)
        }
    }
    val contentBlendAlpha by animateFloatAsState(
        targetValue = if (isDelayGateOpen) 1f else 0f,
        animationSpec = if (isDelayGateOpen) {
            tween(durationMillis = 260, easing = FastOutSlowInEasing)
        } else {
            tween(durationMillis = 140, easing = FastOutSlowInEasing)
        },
        label = "DelayedContentBlendAlpha"
    )
    val placeholderBlendAlpha by animateFloatAsState(
        targetValue = if (isDelayGateOpen) 0f else 1f,
        animationSpec = if (isDelayGateOpen) {
            tween(durationMillis = 360, easing = FastOutSlowInEasing)
        } else {
            tween(durationMillis = 140, easing = FastOutSlowInEasing)
        },
        label = "DelayedPlaceholderBlendAlpha"
    )

    if (shouldDelay) {
        Box(modifier = sharedBoundsModifier) {
            val shouldComposeContent = isDelayGateOpen

            if (shouldComposeContent) {
                Box(
                    modifier = Modifier.graphicsLayer {
                        alpha = if (disableBaseFade) contentBlendAlpha else contentBlendAlpha * baseAlphaProvider()
                    }
                ) {
                    content()
                }
            }
            if (showPlaceholders && placeholderBlendAlpha > 0.001f) {
                Box(
                    modifier = Modifier.graphicsLayer { alpha = placeholderBlendAlpha }
                ) {
                    placeholder()
                }
            }
        }
    } else if (disableBaseFade) {
        Box(modifier = sharedBoundsModifier) {
            content()
        }
    } else {
        Box(
            modifier = sharedBoundsModifier.graphicsLayer { alpha = baseAlphaProvider() }
        ) {
            content()
        }
    }
}

private data class DelayedContentFrame(
    val rawExpansionFraction: Float,
    val effectiveExpansionFraction: Float,
    val isExpandedOverride: Boolean
)

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun PlayerSongInfo(
    title: String,
    artist: String,
    artistId: Long,
    artists: List<Artist>,
    expansionFractionProvider: () -> Float,
    textColor: Color,
    artistTextColor: Color,
    gradientEdgeColor: Color,
    playerViewModel: PlayerViewModel,
    onClickArtist: () -> Unit,
    modifier: Modifier = Modifier,
    morphTracker: ArtworkMorphTracker? = null,
    rootCoordsHolder: LayoutCoordsHolder? = null
) {
    val coroutineScope = rememberCoroutineScope()
    val density = LocalDensity.current
    val miniSongInfoLeftPx = remember(density) { with(density) { MiniPlayerMorphMetrics.SongInfoLeft.toPx() } }
    val miniSongInfoTopPx = remember(density) { with(density) { (MiniPlayerMorphMetrics.SongInfoTop - 4.dp).toPx() } }
    val miniArtTopPx = remember(density) { with(density) { MiniPlayerMorphMetrics.ArtTop.toPx() } }
    val miniArtSizePx = remember(density) { with(density) { MiniPlayerMorphMetrics.ArtSize.toPx() } }
    val titleArtGapPx = remember(density) { with(density) { 12.dp.toPx() } }
    val songInfoBounds = remember { MorphElementBounds() }
    var isNavigatingToArtist by remember { mutableStateOf(false) }
    val resolvedArtistId by remember(artists, artistId) {
        derivedStateOf { artists.firstOrNull { it.id != 0L && it.id != -1L }?.id ?: artistId }
    }
    val titleStyle = MaterialTheme.typography.headlineMedium.copy(
        fontWeight = FontWeight.Bold,
        fontFamily = GoogleSansRounded,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        color = textColor
    )

    val artistStyle = MaterialTheme.typography.titleMedium.copy(
        letterSpacing = 0.sp,
        color = artistTextColor
    )

    Column(
        horizontalAlignment = Alignment.Start,
        modifier = modifier
            .padding(vertical = 4.dp)
            .fillMaxWidth()
            .captureUntransformedBounds(rootCoordsHolder, songInfoBounds)
            .graphicsLayer {
                val fraction = expansionFractionProvider()
                if (morphTracker == null || !songInfoBounds.hasBounds) {
                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin.Center
                    scaleX = 1f
                    scaleY = 1f
                    alpha = fraction
                    translationX = 0f
                    translationY = (1f - fraction) * 24f
                    return@graphicsLayer
                }
                morphTracker.applyTitleMorph(
                    scope = this,
                    fraction = fraction,
                    titleBounds = songInfoBounds,
                    miniSongInfoLeftPx = miniSongInfoLeftPx,
                    miniSongInfoTopPx = miniSongInfoTopPx,
                    miniArtTopPx = miniArtTopPx,
                    miniArtSizePx = miniArtSizePx,
                    artGapPx = titleArtGapPx,
                    miniScale = 0.58f
                )
            }
    ) {
        // We pass 1f to AutoScrollingTextOnDemand because the alpha/translation is now handled by the parent Column graphicsLayer
        // and we want it "fully rendered" but hidden/moved by the layer.
        // Actually, AutoScrollingTextOnDemand uses expansionFraction to start scrolling only when fully expanded?
        // Let's check AutoScrollingTextOnDemand. Assuming it uses it for scrolling trigger.
        // If we want to avoid recomposition, we might need to pass the provider or just 1f if scrolling logic handles itself.
        // For now, let's pass the current value from provider for logic correctness, but ideally this component should be optimized too.
        AutoScrollingTextOnDemand(
            title,
            titleStyle,
            gradientEdgeColor,
            expansionFractionProvider,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(2.dp))



        AutoScrollingTextOnDemand(
            text = artist,
            style = artistStyle,
            gradientEdgeColor = gradientEdgeColor,
            expansionFractionProvider = expansionFractionProvider,
            modifier = Modifier
                .fillMaxWidth()
                .combinedClickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {
                        if (isNavigatingToArtist) return@combinedClickable
                        coroutineScope.launch {
                            isNavigatingToArtist = true
                            try {
                                onClickArtist()
                            } finally {
                                isNavigatingToArtist = false
                            }
                        }
                    },

                onLongClick = {
                    if (isNavigatingToArtist) return@combinedClickable
                    coroutineScope.launch {
                        isNavigatingToArtist = true
                        try {
                            playerViewModel.triggerArtistNavigationFromPlayer(resolvedArtistId)
                        } finally {
                            isNavigatingToArtist = false
                        }
                    }
                }
            )
        )
    }
}

@Composable
private fun PlaceholderBox(
    modifier: Modifier,
    cornerRadius: Dp = 12.dp,
    color: Color
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(cornerRadius),
        color = color,
        tonalElevation = 0.dp
    ) {}
}

@Composable
private fun AlbumPlaceholder(
    height: Dp,
    color: Color,
    onColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(height),
        shape = RoundedCornerShape(18.dp),
        color = color,
        tonalElevation = 0.dp
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
            Icon(
                modifier = Modifier.size(86.dp),
                painter = painterResource(R.drawable.pixelmusic_base_monochrome),
                contentDescription = null,
                tint = onColor
            )
        }
    }
}

@Composable
private fun MetadataPlaceholder(
    expansionFractionProvider: () -> Float,
    color: Color,
    onColor: Color,
    showQueueButtons: Boolean
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 70.dp)
            .graphicsLayer {
                val expansionFraction = expansionFractionProvider().coerceIn(0f, 1f)
                alpha = expansionFraction.coerceIn(0f, 1f)
                translationY = (1f - expansionFraction.coerceIn(0f, 1f)) * 24f
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .align(Alignment.CenterVertically),
            verticalArrangement = Arrangement.spacedBy(6.dp) //2.dp
        ) {
            PlaceholderBox(
                modifier = Modifier
                    .fillMaxWidth(0.72f)
                    .height(27.dp), //30.dp
                cornerRadius = 8.dp,
                color = color
            )
            PlaceholderBox(
                modifier = Modifier
                    .fillMaxWidth(0.46f)
                    .height(17.dp), //20.dp
                cornerRadius = 8.dp,
                color = onColor
            )
        }

        if (showQueueButtons) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    modifier = Modifier.size(height = 42.dp, width = 50.dp),
                    shape = RoundedCornerShape(
                        topStart = 50.dp,
                        topEnd = 6.dp,
                        bottomStart = 50.dp,
                        bottomEnd = 6.dp
                    ),
                    color = onColor,
                    tonalElevation = 0.dp
                ) {}
                Surface(
                    modifier = Modifier.size(height = 42.dp, width = 50.dp),
                    shape = RoundedCornerShape(
                        topStart = 6.dp,
                        topEnd = 50.dp,
                        bottomStart = 6.dp,
                        bottomEnd = 50.dp
                    ),
                    color = onColor,
                    tonalElevation = 0.dp
                ) {}
            }
        } else {
            PlaceholderBox(
                modifier = Modifier.size(width = 48.dp, height = 48.dp),
                cornerRadius = 24.dp,
                color = onColor
            )
        }
    }
}

@Composable
private fun ProgressPlaceholder(
    color: Color,
    onColor: Color,
    showAudioMetaChip: Boolean
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 70.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            PlaceholderBox(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp),
                cornerRadius = 3.dp,
                color = onColor.copy(alpha = 0.15f)
            )
            // Keep active segment in the layout tree but invisible to avoid visual noise.
            PlaceholderBox(
                modifier = Modifier
                    .fillMaxWidth(0.34f)
                    .height(6.dp)
                    .graphicsLayer { alpha = 0f },
                cornerRadius = 3.dp,
                color = color
            )
            // Keep thumb slot aligned but fully transparent.
            PlaceholderBox(
                modifier = Modifier
                    .padding(start = 92.dp)
                    .size(14.dp)
                    .graphicsLayer { alpha = 0f },
                cornerRadius = 7.dp,
                color = onColor
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 0.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.Center),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                PlaceholderBox(
                    modifier = Modifier
                        .width(34.dp)
                        .height(12.dp),
                    cornerRadius = 2.dp,
                    color = onColor
                )
                PlaceholderBox(
                    modifier = Modifier
                        .width(34.dp)
                        .height(12.dp),
                    cornerRadius = 2.dp,
                    color = onColor
                )
            }

            if (showAudioMetaChip) {
                PlaceholderBox(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .widthIn(min = 96.dp, max = 180.dp)
                        .height(18.dp),
                    cornerRadius = 999.dp,
                    color = onColor.copy(alpha = 0.15f)
                )
            }
        }
    }
}

@Composable
private fun ControlsPlaceholder(color: Color, onColor: Color) {
    val rowCorners = 60.dp

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .fillMaxWidth()
                .height(80.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PlaceholderBox(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    cornerRadius = 60.dp,
                    color = onColor
                )
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    shape = AbsoluteSmoothCornerShape(
                        cornerRadiusTL = rowCorners,
                        smoothnessAsPercentTR = 60,
                        cornerRadiusBL = rowCorners,
                        smoothnessAsPercentTL = 60,
                        cornerRadiusTR = rowCorners,
                        smoothnessAsPercentBL = 60,
                        cornerRadiusBR = rowCorners,
                        smoothnessAsPercentBR = 60
                    ),
                    color = color,
                    tonalElevation = 0.dp
                ) {}
                PlaceholderBox(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    cornerRadius = 60.dp,
                    color = onColor
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 66.dp, max = 86.dp)
                .padding(horizontal = 26.dp)
                .padding(bottom = 6.dp)
                .background(
                    color = onColor.copy(alpha = 0.1f),
                    shape = RoundedCornerShape(rowCorners)
                ),
            contentAlignment = Alignment.Center
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                repeat(3) {
                    PlaceholderBox(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        cornerRadius = rowCorners,
                        color = onColor.copy(alpha = 0.1f)
                    )
                }
            }
        }
    }
}

private data class TransportButtonColors(
    val container: Color,
    val content: Color
)

private fun expressivePlayPauseButtonColors(colorScheme: ColorScheme): TransportButtonColors {
    return TransportButtonColors(
        container = colorScheme.tertiaryFixedDim,
        content = colorScheme.onTertiaryFixed
    )
}

private fun expressiveSkipButtonColors(colorScheme: ColorScheme): TransportButtonColors {
    return TransportButtonColors(
        container = colorScheme.secondaryFixedDim,
        content = colorScheme.onSecondaryFixed
    )
}


