package com.unshoo.pixelmusic.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.DefaultShadowColor
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Whether minimal hardware-accelerated elevation shadows should be drawn.
 * Automatically disabled on low-end / memory-constrained devices and whenever
 * Performance Mode is enabled for lag-free rendering.
 */
val LocalShadowsEnabled = staticCompositionLocalOf { true }

/**
 * Pure policy helper deciding whether shadows should be enabled for the current device/mode.
 */
internal fun resolveShadowsEnabled(
    performanceMode: Boolean,
    isLowEndDevice: Boolean,
    isConstrainedDevice: Boolean,
): Boolean = !performanceMode && !isLowEndDevice && !isConstrainedDevice

/**
 * Very minimal elevation tokens so Home, Library, Explore, and floating chrome gain subtle
 * visual separation without heavy GPU blur/overdraw.
 */
object MinimalShadows {
    /** Compact cards, song pills, and grouped list rows. */
    val Subtle: Dp = 1.dp

    /** Featured cards, album/playlist cards, and showcase tiles. */
    val Card: Dp = 2.dp

    /** Floating buttons, navigation bars, rails, and transient chrome. */
    val Floating: Dp = 3.dp

    /** Modal overlays and full-player focal artwork. */
    val Overlay: Dp = 4.dp
}

/**
 * Resolves [elevation] when shadows are enabled, or `0.dp` when disabled on
 * low-end / constrained devices or when Performance Mode is active.
 */
internal fun resolveShadowElevation(
    elevation: Dp,
    shadowsEnabled: Boolean,
    isDarkTheme: Boolean = false,
    allowInDarkTheme: Boolean = true,
): Dp {
    if (!shadowsEnabled || elevation <= 0.dp) return 0.dp
    if (isDarkTheme && !allowInDarkTheme) return 0.dp
    return elevation
}

@Composable
@ReadOnlyComposable
fun rememberMinimalShadow(
    elevation: Dp,
    allowInDarkTheme: Boolean = true,
): Dp = resolveShadowElevation(
    elevation = elevation,
    shadowsEnabled = LocalShadowsEnabled.current,
    isDarkTheme = LocalPixelMusicDarkTheme.current,
    allowInDarkTheme = allowInDarkTheme,
)

/**
 * Applies a hardware-accelerated shadow only when [elevation] is positive, avoiding any
 * extra graphicsLayer node allocation on low-end devices or in Performance Mode.
 */
fun Modifier.optionalShadow(
    elevation: Dp,
    shape: Shape,
    clip: Boolean = false,
    ambientColor: Color = DefaultShadowColor,
    spotColor: Color = DefaultShadowColor,
): Modifier = if (elevation > 0.dp) {
    this.shadow(
        elevation = elevation,
        shape = shape,
        clip = clip,
        ambientColor = ambientColor,
        spotColor = spotColor,
    )
} else {
    this
}
