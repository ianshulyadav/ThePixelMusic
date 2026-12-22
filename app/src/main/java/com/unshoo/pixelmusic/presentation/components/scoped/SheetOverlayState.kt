package com.unshoo.pixelmusic.presentation.components.scoped

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.Density
import kotlin.math.max

internal data class SheetOverlayState(
    val internalIsKeyboardVisible: Boolean,
    val bottomSheetOpenFraction: State<Float>,
    val queueScrimAlpha: State<Float>
)

@Composable
internal fun rememberSheetOverlayState(
    density: Density,
    showQueueSheet: Boolean,
    screenHeightPx: Float,
    castSheetOpenFraction: State<Float>
): SheetOverlayState {
    val ime = WindowInsets.ime
    val keyboardVisible = remember(ime, density) {
        derivedStateOf { ime.getBottom(density) > 0 }
    }

    // Keep animation samples out of the sheet composition. Only the layers that
    // draw the scrim and scale the player need to observe every frame.
    val queueFraction = animateFloatAsState(
        targetValue = if (showQueueSheet && screenHeightPx > 0f) 1f else 0f,
        animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
        label = "queueVisualOpenFraction"
    )
    val openFraction = remember(queueFraction, castSheetOpenFraction) {
        derivedStateOf { max(queueFraction.value, castSheetOpenFraction.value) }
    }
    val scrimAlpha = remember(queueFraction) {
        derivedStateOf { (queueFraction.value * 0.45f).coerceIn(0f, 0.45f) }
    }
    return SheetOverlayState(keyboardVisible.value, openFraction, scrimAlpha)
}
