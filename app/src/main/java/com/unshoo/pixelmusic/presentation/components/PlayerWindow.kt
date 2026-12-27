package com.unshoo.pixelmusic.presentation.components

import android.view.View
import android.view.Window
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.union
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
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsAnimationCompat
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

private fun patchStatusBarInsets(insets: WindowInsetsCompat): WindowInsetsCompat {
    val stableStatusBar = insets.getInsetsIgnoringVisibility(WindowInsetsCompat.Type.statusBars())
    return WindowInsetsCompat.Builder(insets)
        .setInsets(WindowInsetsCompat.Type.statusBars(), stableStatusBar)
        .build()
}

/**
 * Pin statusBars insets to their physical height on both static applies and
 * hide/show animations so content never jumps vertically when entering or
 * leaving fullscreen mode (including inside ModalBottomSheet dialog windows).
 */
internal fun pinStatusBarInsetsIgnoringVisibility(window: Window) {
    val contentRoot = window.decorView.findViewById<View>(android.R.id.content) ?: return
    ViewCompat.setOnApplyWindowInsetsListener(contentRoot) { view, insets ->
        ViewCompat.onApplyWindowInsets(view, patchStatusBarInsets(insets))
    }
    ViewCompat.setWindowInsetsAnimationCallback(
        contentRoot,
        object : WindowInsetsAnimationCompat.Callback(DISPATCH_MODE_CONTINUE_ON_SUBTREE) {
            override fun onProgress(
                insets: WindowInsetsCompat,
                runningAnimations: MutableList<WindowInsetsAnimationCompat>
            ): WindowInsetsCompat = patchStatusBarInsets(insets)
        }
    )
    ViewCompat.requestApplyInsets(contentRoot)
}

// A Material modal owns a separate window. Pin its status bar insets and hide
// the bar synchronously before the first draw so the sheet never flashes or jumps.
@Composable
internal fun PlayerDialogBars() {
    val fullscreen = LocalPlayerFullscreen.current
    val view = LocalView.current
    val appliedState = remember(view) { arrayOfNulls<Pair<Window, Boolean>>(1) }
    SideEffect {
        val window = generateSequence(view.parent) { it.parent }
            .filterIsInstance<DialogWindowProvider>().firstOrNull()?.window ?: return@SideEffect
        val key = window to fullscreen
        if (appliedState[0] != key) {
            val previousWindow = appliedState[0]?.first
            appliedState[0] = key
            if (previousWindow !== window) {
                pinStatusBarInsetsIgnoringVisibility(window)
            }
            if (fullscreen) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                controller.hide(WindowInsetsCompat.Type.statusBars())
            }
        }
    }
}

// The same picker can run standalone or as a page in the player's existing modal.
internal val LocalPlayerOptionPage = compositionLocalOf { false }

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
internal fun PlayerChildSheet(
    onDismissRequest: () -> Unit,
    sheetState: SheetState,
    shape: Shape = BottomSheetDefaults.ExpandedShape,
    containerColor: Color = BottomSheetDefaults.ContainerColor,
    dragHandle: @Composable (() -> Unit)? = { BottomSheetDefaults.DragHandle() },
    contentWindowInsets: @Composable () -> WindowInsets = {
        BottomSheetDefaults.modalWindowInsets.union(
            WindowInsets.statusBarsIgnoringVisibility.only(WindowInsetsSides.Top)
        )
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
