package com.unshoo.pixelmusic.presentation.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.unshoo.pixelmusic.presentation.viewmodel.PlayerSheetState
import kotlinx.coroutines.flow.filterNotNull

private val LocalPlayerFullscreen = compositionLocalOf { false }

// Keep ownership above the full-player subtree, including while dragging or changing layouts.
@Composable
internal fun PlayerWindow(
    state: PlayerSheetState,
    expansion: Animatable<Float, AnimationVector1D>,
    dragging: Boolean,
    content: @Composable () -> Unit,
) {
    val enabled by rememberBooleanPreference(LocalContext.current, UiEffectPreferenceKeys.FULL_PLAYER_FULLSCREEN, true)
    var hidden by remember { mutableStateOf(false) }
    val latestState by rememberUpdatedState(state)
    val inDrag by rememberUpdatedState(dragging)
    LaunchedEffect(enabled, expansion) {
        if (!enabled) {
            hidden = false
            return@LaunchedEffect
        }
        snapshotFlow {
            settledFullscreen(latestState, expansion.value, inDrag || expansion.isRunning)
        }.filterNotNull().collect { hidden = it }
    }
    FullscreenSystemBarsEffect(hidden)
    CompositionLocalProvider(LocalPlayerFullscreen provides hidden, content = content)
}

internal fun settledFullscreen(state: PlayerSheetState, fraction: Float, moving: Boolean): Boolean? = when {
    moving -> null
    state == PlayerSheetState.EXPANDED && fraction >= 0.999f -> true
    state == PlayerSheetState.COLLAPSED && fraction <= 0.001f -> false
    else -> null
}

// A Material modal owns a separate window. Never show the activity bars as that window leaves.
@Composable
internal fun PlayerDialogBars() {
    val fullscreen = LocalPlayerFullscreen.current
    val view = LocalView.current
    DisposableEffect(view, fullscreen) {
        val window = generateSequence(view.parent) { it.parent }
            .filterIsInstance<DialogWindowProvider>().firstOrNull()?.window
        if (fullscreen && window != null) {
            val controller = WindowCompat.getInsetsController(window, view)
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.statusBars())
        }
        onDispose { }
    }
}

// The same picker can run standalone or as a page in the player's existing modal.
internal val LocalPlayerOptionPage = compositionLocalOf { false }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlayerChildSheet(
    onDismissRequest: () -> Unit,
    sheetState: SheetState,
    shape: Shape = BottomSheetDefaults.ExpandedShape,
    containerColor: Color = BottomSheetDefaults.ContainerColor,
    dragHandle: @Composable (() -> Unit)? = { BottomSheetDefaults.DragHandle() },
    contentWindowInsets: @Composable () -> WindowInsets = {
        BottomSheetDefaults.modalWindowInsets
    },
    content: @Composable ColumnScope.() -> Unit,
) {
    if (LocalPlayerOptionPage.current) {
        Column(content = content)
    } else {
        ModalBottomSheet(
            onDismissRequest = onDismissRequest, sheetState = sheetState, shape = shape,
            containerColor = containerColor, dragHandle = dragHandle, contentWindowInsets = contentWindowInsets,
        ) {
            PlayerDialogBars()
            content()
        }
    }
}
