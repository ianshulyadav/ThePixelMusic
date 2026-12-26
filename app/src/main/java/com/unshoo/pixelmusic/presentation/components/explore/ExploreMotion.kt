package com.unshoo.pixelmusic.presentation.components.explore

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlin.math.abs

/**
 * ============================================================================
 *  ExploreMotion — zero-recomposition motion toolkit
 * ============================================================================
 *
 *  Every effect in this file is applied through [graphicsLayer] and every
 *  animated value is read **inside** the layer lambda. Reading snapshot state
 *  inside `graphicsLayer { }` is a *deferred* read: it invalidates the render
 *  layer only, never triggers recomposition and never re-runs measure/layout.
 *
 *  That is the whole point. Naive scroll effects (`animateFloatAsState` read in
 *  composition) recompose every visible row on every scroll frame; at ~10
 *  visible rows that is ~600 recompositions/second for something that only
 *  needed to move pixels. This file moves pixels.
 *
 *  Rules for callers:
 *   1. Never read `state.x` in composition — pass the [Stable] holder down and
 *      read it inside a `graphicsLayer`/`drawWithContent` block.
 *   2. Lambdas (`() -> Float`) are fine to read in composition only when they
 *      are wrapped in `derivedStateOf` — still prefer the layer.
 * ============================================================================
 */

// ---------------------------------------------------------------------------
// 3. Press feedback
// ---------------------------------------------------------------------------

/**
 * Spring-damped press scale. Respects Material's "respond on touch-down" rule:
 * the card shrinks while the finger is down, before onClick fires, so the tap
 * feels registered.
 *
 * The animation state is read inside `graphicsLayer`, so pressing/releasing
 * never recomposes the card — only its render layer.
 */
@Composable
fun Modifier.pressScale(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.955f,
    bouncy: Boolean = true
): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale: State<Float> = animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = if (bouncy) {
            spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMediumLow
            )
        } else {
            spring(stiffness = Spring.StiffnessMedium)
        },
        label = "pressScale"
    )
    return this.graphicsLayer {
        scaleX = scale.value
        scaleY = scale.value
    }
}

/**
 * Depth-tilts an element toward the viewer while pressed. Used on genre chips
 * and the hero cards so a press reads as "pressing into" the surface.
 */
@Composable
fun Modifier.tiltOnPress(
    interactionSource: MutableInteractionSource,
    maxDegrees: Float = 5f,
    squash: Float = 0.018f
): Modifier {
    val density = androidx.compose.ui.platform.LocalDensity.current.density
    val pressed by interactionSource.collectIsPressedAsState()
    val progress: State<Float> = animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "tiltProgress"
    )
    return this.graphicsLayer {
        cameraDistance = 22f * density
        val p = progress.value
        rotationX = -p * maxDegrees
        scaleX = 1f + p * squash
        scaleY = 1f - p * squash
    }
}

/**
 * Fires a single light haptic on touch-down. `LocalHapticFeedback` is already
 * swapped for a no-op when the user disables haptics in Settings (see
 * `MainActivity.MainUI`), so this respects that preference for free.
 */
@Composable
fun Modifier.hapticPress(
    interactionSource: MutableInteractionSource,
    enabled: Boolean = true
): Modifier {
    val haptics = LocalHapticFeedback.current
    val pressed by interactionSource.collectIsPressedAsState()
    LaunchedEffect(pressed) {
        if (pressed && enabled) {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }
    return this
}

// ---------------------------------------------------------------------------
// 5. Skeleton shimmer
// ---------------------------------------------------------------------------

/**
 * A single shimmer surface. The sweep is driven by an [androidx.compose.animation.core.InfiniteTransition]
 * whose value is read inside `graphicsLayer` — no recomposition per frame.
 *
 * Use this instead of a spinner for first paint: an instant layout that
 * *implies* content feels far faster than a centred `CircularProgressIndicator`,
 * because the layout never jumps when the data arrives.
 */
@Composable
fun ShimmerBox(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(12.dp),
    baseColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    highlightColor: Color = MaterialTheme.colorScheme.surfaceContainerHighest
) {
    if (com.unshoo.pixelmusic.ui.theme.LocalPerformanceModeEnabled.current) {
        Box(
            modifier = modifier
                .clip(shape)
                .background(baseColor)
        )
        return
    }
    val transition = rememberInfiniteTransition(label = "shimmer")
    val sweep: State<Float> = transition.animateFloat(
        initialValue = -1.2f,
        targetValue = 1.2f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmerSweep"
    )
    Box(
        modifier = modifier
            .clip(shape)
            .background(baseColor)
    ) {
        Box(
            Modifier
                .matchParentSize()
                .graphicsLayer {
                    translationX = sweep.value * size.width
                }
                .background(
                    Brush.horizontalGradient(
                        0f to Color.Transparent,
                        0.5f to highlightColor.copy(alpha = 0.55f),
                        1f to Color.Transparent
                    )
                )
        )
    }
}
