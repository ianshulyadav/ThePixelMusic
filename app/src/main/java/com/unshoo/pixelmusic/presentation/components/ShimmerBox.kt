package com.unshoo.pixelmusic.presentation.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.Brush
import com.unshoo.pixelmusic.ui.theme.LocalPerformanceModeEnabled

// Geometry of the sweep, kept identical to the previous brush-based implementation so the
// visual result is unchanged (a 250 px highlight band travelling from -300 px to 600 px).
private const val SHIMMER_START_PX = -300f
private const val SHIMMER_END_PX = 600f
private const val SHIMMER_BAND_WIDTH_PX = 250f
private const val SHIMMER_DURATION_MS = 1500
private const val SHIMMER_BASE_ALPHA = 0.08f
private const val SHIMMER_HIGHLIGHT_ALPHA = 0.22f
private const val SHIMMER_PERFORMANCE_MODE_ALPHA = 0.10f

/**
 * Shared shimmer source for a screen's placeholders. Holds the animated sweep as a [State] (not its
 * value), so the animation is read only in the draw phase by [Modifier.shimmer]: a placeholder
 * that uses it is never recomposed by the sweep, only redrawn.
 *
 * Create one per screen with [rememberShimmerState] and pass it down. A `null` [sweep] means
 * Performance Mode: the placeholder is a flat, non-animated colour, as before.
 */
@Stable
class ShimmerState internal constructor(
    internal val sweep: State<Float>?,
    internal val baseColor: Color,
    internal val highlightColor: Color,
    internal val flatColor: Color,
)

/**
 * Creates one shared shimmer for a screen. Equivalent to the previous `rememberShimmerBrush()`,
 * but the animated value is never read during composition, so it does not recompose the caller.
 */
@Composable
fun rememberShimmerState(): ShimmerState {
    val colors = MaterialTheme.colorScheme
    val performanceMode = LocalPerformanceModeEnabled.current
    val baseColor = colors.onSurface.copy(alpha = SHIMMER_BASE_ALPHA)
    val highlightColor = colors.onSurface.copy(alpha = SHIMMER_HIGHLIGHT_ALPHA)
    val flatColor = colors.onSurface.copy(alpha = SHIMMER_PERFORMANCE_MODE_ALPHA)
    val sweep: State<Float>? = if (performanceMode) {
        null
    } else {
        val transition = rememberInfiniteTransition(label = "shimmer_transition")
        transition.animateFloat(
            initialValue = SHIMMER_START_PX,
            targetValue = SHIMMER_END_PX,
            animationSpec = infiniteRepeatable(
                animation = tween(SHIMMER_DURATION_MS, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "shimmer_translation"
        )
    }
    return remember(sweep, baseColor, highlightColor, flatColor) {
        ShimmerState(sweep, baseColor, highlightColor, flatColor)
    }
}

/**
 * Draws the shimmer as a background. Everything is built in [drawWithCache] (the colour list and
 * the band gradient are created once per size) and the sweep is applied with a canvas translation
 * in [onDrawBehind], so animation frames do no allocation and no composition work.
 */
fun Modifier.shimmer(state: ShimmerState): Modifier = drawWithCache {
    val sweep = state.sweep
    if (sweep == null) {
        // Performance Mode: flat colour, as before.
        val flat = state.flatColor
        return@drawWithCache onDrawBehind { drawRect(flat) }
    }
    // The band is laid out at x = 0..bandWidth; translate(left = sweep) moves it. The clamp tile
    // mode keeps everything outside the band at baseColor, matching the previous
    // Brush.horizontalGradient(startX = sweep, endX = sweep + bandWidth) exactly.
    val base = state.baseColor
    val bandBrush = Brush.horizontalGradient(
        colors = listOf(base, state.highlightColor, base),
        startX = 0f,
        endX = SHIMMER_BAND_WIDTH_PX
    )
    onDrawBehind {
        drawRect(base)
        translate(left = sweep.value) {
            drawRect(brush = bandBrush)
        }
    }
}

/**
 * Loading placeholder surface with an animated shimmer sweep. Standalone form: it owns its own
 * shimmer. Prefer [shimmer] with a screen-level [rememberShimmerState] when several placeholders
 * share one sweep.
 */
@Composable
fun ShimmerBox(modifier: Modifier = Modifier) {
    val state = rememberShimmerState()
    Box(modifier = modifier.shimmer(state))
}
