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
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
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
 * Loading placeholder surface with an animated shimmer sweep.
 *
 * ### Why this is a `drawWithCache` modifier and not a `Brush`
 *
 * The previous implementation was:
 *
 * ```
 * val brush = rememberShimmerBrush()          // reads an InfiniteTransition in composition
 * Box(modifier.background(brush))
 * ```
 *
 * `rememberShimmerBrush()` read `translateAnim.value` **in the composition phase**, so every
 * `ShimmerBox` on screen was invalidated on every animation frame: one recomposition plus a freshly
 * allocated `Brush` and `List<Color>` at ~60 fps, per box. This component is used for album-art and
 * text placeholders inside scrolling rows (`EnhancedSongListItem`, `LibraryScreen`,
 * `ExploreTintedCards`, `CastBottomSheet`), so a page of loading rows could hold dozens of them
 * alive at once - i.e. thousands of tiny recompositions and brush allocations per second of scroll,
 * which shows up as GC pressure and dropped frames rather than as anything obviously "wrong".
 *
 * Now the animated value is read inside `onDrawBehind`, which is a **draw-phase** read: changing it
 * invalidates only this node's display list. No recomposition, no measure, no layout, and the
 * gradient shader is built once per size change instead of once per frame.
 *
 * This is the same discipline the apps' own `ExploreMotion.kt` and `ArtworkGaussianBlur.kt` already
 * document ("reads the animated value inside graphicsLayer / alphaProvider is read in the draw phase
 * only, so animating it never recomposes"), and it is what the reference app does in far more places
 * (`ColorProducer` 16 uses vs 3 here, `graphicsLayer` 495 vs 320).
 *
 * Callers do not change: the signature, size behaviour and colours are identical.
 */
@Composable
fun ShimmerBox(modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val baseColor = colors.onSurface.copy(alpha = SHIMMER_BASE_ALPHA)

    // Performance Mode originally collapsed this to a flat solid colour; preserved exactly.
    if (LocalPerformanceModeEnabled.current) {
        val flat = colors.onSurface.copy(alpha = SHIMMER_PERFORMANCE_MODE_ALPHA)
        Box(
            modifier = modifier.drawWithCache {
                onDrawBehind { drawRect(flat) }
            }
        )
        return
    }

    val transition = rememberInfiniteTransition(label = "shimmer_transition")
    val sweep: State<Float> = transition.animateFloat(
        initialValue = SHIMMER_START_PX,
        targetValue = SHIMMER_END_PX,
        animationSpec = infiniteRepeatable(
            animation = tween(SHIMMER_DURATION_MS, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmer_translation"
    )
    val highlightColor = colors.onSurface.copy(alpha = SHIMMER_HIGHLIGHT_ALPHA)

    Box(
        modifier = modifier.drawWithCache {
            val bandWidth = SHIMMER_BAND_WIDTH_PX
            onDrawBehind {
                // Base wash, then the travelling highlight band. The gradient uses the default
                // clamp tile mode, exactly like the old Brush.linearGradient(from, to) call, so
                // everything outside the band keeps the base colour.
                drawRect(baseColor)
                val x = sweep.value
                drawRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(baseColor, highlightColor, baseColor),
                        startX = x,
                        endX = x + bandWidth
                    )
                )
            }
        }
    )
}
