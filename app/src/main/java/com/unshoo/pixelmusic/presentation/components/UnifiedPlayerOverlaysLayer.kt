package com.unshoo.pixelmusic.presentation.components

import android.util.Log
import android.widget.Toast
import androidx.annotation.OptIn
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.unshoo.pixelmusic.R
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import com.unshoo.pixelmusic.data.model.Song
import com.unshoo.pixelmusic.presentation.viewmodel.PlayerViewModel
import com.unshoo.pixelmusic.presentation.viewmodel.PlaylistViewModel
import com.unshoo.pixelmusic.presentation.viewmodel.StablePlayerState
import kotlinx.collections.immutable.ImmutableList
import kotlinx.coroutines.flow.map

internal data class SaveQueueOverlayData(
    val songs: List<Song>,
    val defaultName: String,
    val onConfirm: (String, Set<String>, String) -> Unit
)

@Composable
internal fun UnifiedPlayerQueueLayer(
    playerViewModel: PlayerViewModel,
    albumColorScheme: ColorScheme,
    queueSheetOffset: Animatable<Float, AnimationVector1D>,
    currentPlaybackQueue: ImmutableList<Song>,
    currentQueueSourceName: String,
    currentMediaItemIndex: Int,
    infrequentPlayerState: StablePlayerState,
    activeTimerValueDisplay: State<String?>,
    activeTimerDurationMinutes: State<Int?>,
    playCount: State<Float>,
    isEndOfTrackTimerActive: State<Boolean>,
    onDismissQueue: () -> Unit,
    onSongInfoClick: (Song) -> Unit,
    onPlaySong: (Int, Song) -> Unit,
    onRemoveSong: (String) -> Unit,
    onReorder: (Int, Int) -> Unit,
    onToggleRepeat: () -> Unit,
    onToggleShuffle: () -> Unit,
    onClearQueue: () -> Unit,
    onSetPredefinedTimer: (Int) -> Unit,
    onSetEndOfTrackTimer: (Boolean) -> Unit,
    onOpenCustomTimePicker: () -> Unit,
    onCancelTimer: () -> Unit,
    onCancelCountedPlay: () -> Unit,
    onPlayCounter: (Int) -> Unit,
    onRequestSaveAsPlaylist: (List<Song>, String, (String, Set<String>, String) -> Unit) -> Unit,
    onQueueDragStart: () -> Unit,
    onQueueDrag: (Float) -> Unit,
    onQueueRelease: (Float, Float) -> Unit
) {
    MaterialTheme(
        colorScheme = albumColorScheme,
        typography = MaterialTheme.typography,
        shapes = MaterialTheme.shapes
    ) {
        QueueBottomSheet(
            viewModel = playerViewModel,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationY = queueSheetOffset.value
                },
            queue = currentPlaybackQueue,
            currentQueueSourceName = currentQueueSourceName,
            currentSongId = infrequentPlayerState.currentSong?.id,
            currentMediaItemIndex = currentMediaItemIndex,
            onDismiss = onDismissQueue,
            onSongInfoClick = onSongInfoClick,
            onPlaySong = onPlaySong,
            onRemoveSong = onRemoveSong,
            onReorder = onReorder,
            repeatMode = infrequentPlayerState.repeatMode,
            isShuffleOn = infrequentPlayerState.isShuffleEnabled,
            onToggleRepeat = onToggleRepeat,
            onToggleShuffle = onToggleShuffle,
            onClearQueue = onClearQueue,
            activeTimerValueDisplay = activeTimerValueDisplay,
            activeTimerDurationMinutes = activeTimerDurationMinutes,
            playCount = playCount,
            isEndOfTrackTimerActive = isEndOfTrackTimerActive,
            onSetPredefinedTimer = onSetPredefinedTimer,
            onSetEndOfTrackTimer = onSetEndOfTrackTimer,
            onOpenCustomTimePicker = onOpenCustomTimePicker,
            onCancelTimer = onCancelTimer,
            onCancelCountedPlay = onCancelCountedPlay,
            onPlayCounter = onPlayCounter,
            onRequestSaveAsPlaylist = onRequestSaveAsPlaylist,
            onQueueDragStart = onQueueDragStart,
            onQueueDrag = onQueueDrag,
            onQueueRelease = onQueueRelease
        )
    }
}

@OptIn(UnstableApi::class)
@Composable
internal fun UnifiedPlayerSongInfoLayer(
    selectedSongForInfo: Song?,
    albumColorScheme: ColorScheme,
    playerViewModel: PlayerViewModel,
    currentPlaybackQueueProvider: () -> ImmutableList<Song>,
    currentQueueSourceNameProvider: () -> String,
    onDismissSongInfo: () -> Unit,
    onNavigateToAlbum: (Song) -> Unit,
    onNavigateToArtist: (String) -> Unit,
    onNavigateToGenre: (Song) -> Unit
) {
    var showPlaylistBottomSheet by remember { mutableStateOf(false) }
    var songForPlaylist by remember { mutableStateOf<Song?>(null) }

    selectedSongForInfo?.let { staticSong ->
        val context = LocalContext.current
        val playlistViewModel: PlaylistViewModel = hiltViewModel()
        val playlistUiState by playlistViewModel.uiState.collectAsStateWithLifecycle()
        val favoriteSongIds by playerViewModel.favoriteSongIds.collectAsStateWithLifecycle()
        val liveSongState by remember(playerViewModel, staticSong.id) {
            playerViewModel.observeSong(staticSong.id).map { it ?: staticSong }
        }.collectAsStateWithLifecycle(initialValue = staticSong)

        val liveSong = remember(liveSongState, favoriteSongIds) {
            liveSongState.copy(isFavorite = favoriteSongIds.contains(liveSongState.id))
        }

        MaterialTheme(
            colorScheme = albumColorScheme,
            typography = MaterialTheme.typography,
            shapes = MaterialTheme.shapes
        ) {
            SongInfoBottomSheet(
                song = liveSong,
                playerViewModel = playerViewModel,
                isFavorite = liveSong.isFavorite,
                onToggleFavorite = { playerViewModel.toggleFavoriteSpecificSong(liveSong) },
                onDismiss = {
                    onDismissSongInfo()
                },
                onPlaySong = {
                    playerViewModel.showAndPlaySong(
                        song = liveSong,
                        contextSongs = currentPlaybackQueueProvider(),
                        queueName = currentQueueSourceNameProvider()
                    )
                    onDismissSongInfo()
                },
                onAddToQueue = {
                    playerViewModel.addSongToQueue(liveSong)
                    onDismissSongInfo()
                    Toast.makeText(context, context.getString(R.string.toast_added_to_queue), Toast.LENGTH_SHORT).show()
                },
                onAddNextToQueue = {
                    playerViewModel.addSongNextToQueue(liveSong)
                    onDismissSongInfo()
                    Toast.makeText(context, context.getString(R.string.toast_playing_next), Toast.LENGTH_SHORT).show()
                },
                onAddToPlayList = {
                    songForPlaylist = liveSong
                    showPlaylistBottomSheet = true
                    onDismissSongInfo()
                },
                onDeleteFromDevice = { activity, songToDelete, onResult ->
                    playerViewModel.deleteFromDevice(activity, songToDelete, onResult)
                    onDismissSongInfo()
                },
                onNavigateToAlbum = { onNavigateToAlbum(liveSong) },
                onNavigateToArtist = { liveSong.playerArtistRoute()?.let(onNavigateToArtist) },
                onNavigateToArtistById = onNavigateToArtist,
                onNavigateToGenre = { onNavigateToGenre(liveSong) },
                onEditSong = { title, artist, album, albumArtist, composer, genre, lyrics, trackNumber, discNumber, replayGainTrackGainDb, replayGainAlbumGainDb, coverArtUpdate ->
                    playerViewModel.editSongMetadata(
                        liveSong,
                        title,
                        artist,
                        album,
                        albumArtist,
                        composer,
                        genre,
                        lyrics,
                        trackNumber,
                        discNumber,
                        replayGainTrackGainDb,
                        replayGainAlbumGainDb,
                        coverArtUpdate
                    )
                    onDismissSongInfo()
                },
                generateAiMetadata = { fields ->
                    playerViewModel.generateAiMetadata(liveSong, fields)
                },
                removeFromListTrigger = {
                    playerViewModel.removeSongFromQueue(liveSong.id)
                    onDismissSongInfo()
                }
            )
        }
    }

    if (showPlaylistBottomSheet && songForPlaylist != null) {
        val playlistViewModel: PlaylistViewModel = hiltViewModel()
        val playlistUiState by playlistViewModel.uiState.collectAsStateWithLifecycle()
        MaterialTheme(
            colorScheme = albumColorScheme,
            typography = MaterialTheme.typography,
            shapes = MaterialTheme.shapes
        ) {
            PlaylistBottomSheet(
                playlistUiState = playlistUiState,
                songs = listOf(songForPlaylist!!),
                onDismiss = {
                    showPlaylistBottomSheet = false
                    songForPlaylist = null
                },
                bottomBarHeight = 0.dp,
                playerViewModel = playerViewModel,
            )
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
internal fun UnifiedPlayerQueueAndSongInfoHost(
    albumColorScheme: ColorScheme,
    queueScrimAlpha: State<Float>,
    showQueueSheet: Boolean,
    queueSheetOffset: Animatable<Float, AnimationVector1D>,
    onQueueSheetHeightPxChange: (Float) -> Unit,
    currentQueueSourceName: String,
    infrequentPlayerState: StablePlayerState,
    playerViewModel: PlayerViewModel,
    selectedSongForInfo: Song?,
    onSelectedSongForInfoChange: (Song?) -> Unit,
    onAnimateQueueSheet: (Boolean) -> Unit,
    onBeginQueueDrag: () -> Unit,
    onDragQueueBy: (Float) -> Unit,
    onEndQueueDrag: (Float, Float) -> Unit,
    onLaunchSaveQueueOverlay: (List<Song>, String, (String, Set<String>, String) -> Unit) -> Unit,
    onNavigateToAlbum: (Song) -> Unit,
    onNavigateToArtist: (String) -> Unit,
    onNavigateToGenre: (Song) -> Unit
) {
    // The queue fills this host. Measure it without composing an invisible
    // list or subscribing to queue updates on every mini-player appearance.
    val scrim = MaterialTheme.colorScheme.scrim
    Box(
        Modifier.fillMaxSize()
            .onSizeChanged { onQueueSheetHeightPxChange(it.height.toFloat()) }
            .drawBehind {
                val alpha = queueScrimAlpha.value
                if (alpha > 0f) drawRect(scrim, alpha = alpha)
            }
    )
    if (!showQueueSheet && selectedSongForInfo == null) return

    // Scoped queue collection: only the queue sheet / song-info host observes
    // the queue. The outer player sheet no longer recomposes on queue changes.
    val currentPlaybackQueue by playerViewModel.queueFlow.collectAsStateWithLifecycle()
    val latestPlaybackQueue = rememberUpdatedState(currentPlaybackQueue)
    val latestQueueSourceName = rememberUpdatedState(currentQueueSourceName)
    CompositionLocalProvider(
        LocalMaterialTheme provides albumColorScheme
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            val playbackQueueProvider = remember {
                { latestPlaybackQueue.value }
            }
            val queueSourceNameProvider = remember {
                { latestQueueSourceName.value }
            }

            if (showQueueSheet) {
                val onDismissQueueRequest = remember(onAnimateQueueSheet) { { onAnimateQueueSheet(false) } }
                val onQueueSongInfoClick = remember(onSelectedSongForInfoChange) {
                    { song: Song -> onSelectedSongForInfoChange(song) }
                }
                val onPlayQueueSong = remember(playerViewModel) { playerViewModel::playQueueItem }
                val onRemoveQueueSong = remember(playerViewModel) {
                    { id: String -> playerViewModel.removeSongFromQueue(id) }
                }
                val onReorderQueue = remember(playerViewModel) {
                    { from: Int, to: Int -> playerViewModel.reorderQueueItem(from, to) }
                }
                val onToggleRepeat = remember(playerViewModel) { { playerViewModel.cycleRepeatMode() } }
                val onToggleShuffle = remember(playerViewModel) { { playerViewModel.toggleShuffle() } }
                val onClearQueue = remember(playerViewModel) { { playerViewModel.clearQueueExceptCurrent() } }
                val onSetPredefinedTimer = remember(playerViewModel) {
                    { minutes: Int -> playerViewModel.setSleepTimer(minutes) }
                }
                val onSetEndOfTrackTimer = remember(playerViewModel) {
                    { enable: Boolean -> playerViewModel.setEndOfTrackTimer(enable) }
                }
                val onOpenCustomTimePicker: () -> Unit = remember {
                    { Log.d("TimerOptions", "OpenCustomTimePicker clicked") }
                }
                val onCancelTimer = remember(playerViewModel) { { playerViewModel.cancelSleepTimer() } }
                val onCancelCountedPlay = remember(playerViewModel) { playerViewModel::cancelCountedPlay }
                val onPlayCounter = remember(playerViewModel) { playerViewModel::playCounted }
                val onRequestSavePlaylist = remember(onLaunchSaveQueueOverlay) {
                    { songs: List<Song>, defName: String, onConf: (String, Set<String>, String) -> Unit ->
                        onLaunchSaveQueueOverlay(songs, defName, onConf)
                    }
                }
                val onQueueStartDrag = remember(onBeginQueueDrag) { { onBeginQueueDrag() } }
                val onQueueDrag = remember(onDragQueueBy) { { drag: Float -> onDragQueueBy(drag) } }
                val onQueueRelease = remember(onEndQueueDrag) {
                    { drag: Float, vel: Float -> onEndQueueDrag(drag, vel) }
                }
                UnifiedPlayerQueueLayer(
                    playerViewModel = playerViewModel,
                    albumColorScheme = albumColorScheme,
                    queueSheetOffset = queueSheetOffset,
                    currentPlaybackQueue = currentPlaybackQueue,
                    currentQueueSourceName = currentQueueSourceName,
                    currentMediaItemIndex = infrequentPlayerState.currentMediaItemIndex,
                    infrequentPlayerState = infrequentPlayerState,
                    activeTimerValueDisplay = playerViewModel.activeTimerValueDisplay.collectAsStateWithLifecycle(),
                    activeTimerDurationMinutes = playerViewModel.activeTimerDurationMinutes.collectAsStateWithLifecycle(),
                    playCount = playerViewModel.playCount.collectAsStateWithLifecycle(),
                    isEndOfTrackTimerActive = playerViewModel.isEndOfTrackTimerActive.collectAsStateWithLifecycle(),
                    onDismissQueue = onDismissQueueRequest,
                    onSongInfoClick = onQueueSongInfoClick,
                    onPlaySong = onPlayQueueSong,
                    onRemoveSong = onRemoveQueueSong,
                    onReorder = onReorderQueue,
                    onToggleRepeat = onToggleRepeat,
                    onToggleShuffle = onToggleShuffle,
                    onClearQueue = onClearQueue,
                    onSetPredefinedTimer = onSetPredefinedTimer,
                    onSetEndOfTrackTimer = onSetEndOfTrackTimer,
                    onOpenCustomTimePicker = onOpenCustomTimePicker,
                    onCancelTimer = onCancelTimer,
                    onCancelCountedPlay = onCancelCountedPlay,
                    onPlayCounter = onPlayCounter,
                    onRequestSaveAsPlaylist = onRequestSavePlaylist,
                    onQueueDragStart = onQueueStartDrag,
                    onQueueDrag = onQueueDrag,
                    onQueueRelease = onQueueRelease
                )
            }

            UnifiedPlayerSongInfoLayer(
                selectedSongForInfo = selectedSongForInfo,
                albumColorScheme = albumColorScheme,
                playerViewModel = playerViewModel,
                currentPlaybackQueueProvider = playbackQueueProvider,
                currentQueueSourceNameProvider = queueSourceNameProvider,
                onDismissSongInfo = { onSelectedSongForInfoChange(null) },
                onNavigateToAlbum = onNavigateToAlbum,
                onNavigateToArtist = onNavigateToArtist,
                onNavigateToGenre = onNavigateToGenre
            )
        }
    }
}

@Composable
internal fun UnifiedPlayerSaveQueueLayer(
    pendingOverlay: SaveQueueOverlayData?,
    onDismissOverlay: () -> Unit
) {
    pendingOverlay?.let { overlay ->
        SaveQueueAsPlaylistSheet(
            songs = overlay.songs,
            defaultName = overlay.defaultName,
            onDismiss = onDismissOverlay,
            onConfirm = { name, selectedIds, privacyStatus ->
                overlay.onConfirm(name, selectedIds, privacyStatus)
                onDismissOverlay()
            }
        )
    }
}

@OptIn(UnstableApi::class)
@Composable
internal fun UnifiedPlayerCastLayer(
    showCastSheet: Boolean,
    internalIsKeyboardVisible: Boolean,
    albumColorScheme: ColorScheme,
    playerViewModel: PlayerViewModel,
    onDismiss: () -> Unit,
) {
    if (!showCastSheet || internalIsKeyboardVisible) return

    CompositionLocalProvider(
        LocalMaterialTheme provides albumColorScheme
    ) {
        MaterialTheme(
            colorScheme = LocalMaterialTheme.current,
            typography = MaterialTheme.typography,
            shapes = MaterialTheme.shapes
        ) {
            CastBottomSheet(
                playerViewModel = playerViewModel,
                onDismiss = onDismiss,
            )
        }
    }
}
