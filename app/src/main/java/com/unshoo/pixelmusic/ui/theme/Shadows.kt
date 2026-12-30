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
 * Softened shadow colors so minimal elevation reads as a barely-there hairline edge
 * instead of a heavy, lifted drop shadow.
 */
val SoftAmbientColor: Color = DefaultShadowColor.copy(alpha = 0.25f)
val SoftSpotColor: Color = DefaultShadowColor.copy(alpha = 0.30f)

/**
 * Whisper-minimal elevation tokens so Home, Library, Explore, and floating chrome get a
 * barely perceptible sense of separation without looking lifted or hurting performance.
 */
object MinimalShadows {
    /** Compact cards, song pills, and grouped tiles (hairline lift). */
    val Subtle: Dp = 0.3.dp

    /** Featured cards, album/playlist cards, and showcase tiles. */
    val Card: Dp = 0.6.dp

    /** Floating buttons, navigation bars, rails, and transient chrome. */
    val Floating: Dp = 1.2.dp

    /** Modal overlays and focal floating dialogs. */
    val Overlay: Dp = 2.dp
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
 * Applies a soft, hardware-accelerated shadow only when [elevation] is positive, avoiding any
 * extra graphicsLayer node allocation on low-end devices or in Performance Mode.
 */
fun Modifier.optionalShadow(
    elevation: Dp,
    shape: Shape,
    clip: Boolean = false,
    ambientColor: Color = SoftAmbientColor,
    spotColor: Color = SoftSpotColor,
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
