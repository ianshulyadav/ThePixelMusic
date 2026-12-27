package com.unshoo.pixelmusic.presentation.components.scoped

import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
import com.unshoo.pixelmusic.R
import com.unshoo.pixelmusic.presentation.components.playerAlbumRoute

import androidx.annotation.OptIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.media3.common.util.UnstableApi
import com.unshoo.pixelmusic.data.model.Song
import com.unshoo.pixelmusic.presentation.viewmodel.PlayerViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

internal data class SheetActionHandlers(
    val openQueueSheet: () -> Unit,
    val animateQueueSheet: (Boolean) -> Unit,
    val beginQueueDrag: () -> Unit,
    val dragQueueBy: (Float) -> Unit,
    val endQueueDrag: (Float, Float) -> Unit,
    val onSelectedSongForInfoChange: (Song?) -> Unit,
    val onLaunchSaveQueueOverlay: (List<Song>, String, (String, Set<String>, String) -> Unit) -> Unit,
    val onNavigateToAlbum: (Song) -> Unit,
    val onNavigateToArtist: (String) -> Unit,
    val onNavigateToGenre: (Song) -> Unit
)

@OptIn(UnstableApi::class)
@Composable
internal fun rememberSheetActionHandlers(
    scope: CoroutineScope,
    playerViewModel: PlayerViewModel,
    queueSheetController: QueueSheetController,
    sheetModalOverlayController: SheetModalOverlayController,
): SheetActionHandlers {
    val queueSheetControllerState = rememberUpdatedState(queueSheetController)
    val sheetModalOverlayControllerState = rememberUpdatedState(sheetModalOverlayController)
    val playerViewModelState = rememberUpdatedState(playerViewModel)

    val openQueueSheet = remember {
        { queueSheetControllerState.value.animate(true) }
    }
    val animateQueueSheet = remember {
        { expanded: Boolean -> queueSheetControllerState.value.animate(expanded) }
    }
    val beginQueueDrag = remember {
        { queueSheetControllerState.value.beginDrag() }
    }
    val dragQueueBy = remember {
        { dragAmount: Float -> queueSheetControllerState.value.dragBy(dragAmount) }
    }
    val endQueueDrag = remember {
        { totalDrag: Float, velocity: Float ->
            queueSheetControllerState.value.endDrag(totalDrag, velocity)
        }
    }
    val onSelectedSongForInfoChange = remember {
        { song: Song? -> sheetModalOverlayControllerState.value.updateSelectedSongForInfo(song) }
    }
    val onLaunchSaveQueueOverlay = remember {
        { songs: List<Song>, defaultName: String, onConfirm: (String, Set<String>, String) -> Unit ->
            sheetModalOverlayControllerState.value.launchSaveQueueOverlay(
                songs = songs,
                defaultName = defaultName,
                onConfirm = onConfirm
            )
        }
    }
    val context = LocalContext.current
    // Only leave the queue once the destination is known. Finish its slide before
    // collapsing the player so neither controller has to snap the other's surface.
    val onNavigateToAlbum: (Song) -> Unit = remember(scope, context) {
        { song ->
            scope.launch {
                val route = song.playerAlbumRoute(context)
                if (sheetModalOverlayControllerState.value.selectedSongForInfo?.id != song.id) return@launch
                if (route == null) {
                    Toast.makeText(context, R.string.album_not_found, Toast.LENGTH_SHORT).show()
                    return@launch
                }
                sheetModalOverlayControllerState.value.updateSelectedSongForInfo(null)
                queueSheetControllerState.value.animateTo(false)
                playerViewModelState.value.triggerAlbumNavigationFromPlayer(route)
            }
            Unit
        }
    }
    val onNavigateToArtist: (String) -> Unit = remember(scope) {
        { route ->
            scope.launch {
                sheetModalOverlayControllerState.value.updateSelectedSongForInfo(null)
                queueSheetControllerState.value.animateTo(false)
                playerViewModelState.value.triggerArtistNavigationFromPlayer(route)
            }
            Unit
        }
    }
    val onNavigateToGenre = remember {
        { _: Song -> }
    }

    return SheetActionHandlers(
        openQueueSheet = openQueueSheet,
        animateQueueSheet = animateQueueSheet,
        beginQueueDrag = beginQueueDrag,
        dragQueueBy = dragQueueBy,
        endQueueDrag = endQueueDrag,
        onSelectedSongForInfoChange = onSelectedSongForInfoChange,
        onLaunchSaveQueueOverlay = onLaunchSaveQueueOverlay,
        onNavigateToAlbum = onNavigateToAlbum,
        onNavigateToArtist = onNavigateToArtist,
        onNavigateToGenre = onNavigateToGenre
    )
}
