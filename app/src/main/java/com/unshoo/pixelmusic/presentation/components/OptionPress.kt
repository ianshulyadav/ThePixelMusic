package com.unshoo.pixelmusic.presentation.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.unshoo.pixelmusic.ui.theme.LocalPerformanceModeEnabled
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterIsInstance

/** Keep the touch target fixed while the pressed surface and its bounded ripple morph together. */
@Composable
internal fun Modifier.optionPress(
    ink: Color,
    restingCorner: Dp? = null,
    active: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
): Modifier {
    val source = remember { MutableInteractionSource() }
    val press = remember { Animatable(0f) }
    val reduced = LocalPerformanceModeEnabled.current
    val selection by animateFloatAsState(
        if (active) 1f else 0f,
        animationSpec = if (reduced) snap() else tween(220),
        label = "optionSelection",
    )
    LaunchedEffect(source, reduced, enabled) {
        press.snapTo(0f)
        if (reduced || !enabled) return@LaunchedEffect
        source.interactions.filterIsInstance<PressInteraction>().collectLatest { event ->
            when (event) {
                is PressInteraction.Press -> press.animateTo(1f, tween(100))
                is PressInteraction.Release -> {
                    // A fast tap can emit down and up in one frame. Finish the visual
                    // press without delaying the action, and allow the next tap to interrupt.
                    if (press.value < 0.8f) press.animateTo(1f, tween(65))
                    press.animateTo(0f, tween(200))
                }
                is PressInteraction.Cancel -> press.animateTo(0f, tween(110))
                else -> Unit
            }
        }
    }
    return graphicsLayer {
        val half = size.minDimension / 2f
        val soft = half * 0.56f
        val rest = restingCorner?.toPx()?.coerceAtMost(half) ?: half
        val target = if (restingCorner == null) soft else half
        val corner = lerp(lerp(rest, target, selection), target, press.value)
        shape = RoundedCornerShape(corner)
        clip = true
        val shrink = if (size.width < 80.dp.toPx()) 0.055f else 0.018f
        scaleX = 1f - shrink * press.value
        scaleY = scaleX
    }.clickable(
        interactionSource = source,
        indication = ripple(bounded = true, color = ink),
        enabled = enabled,
        role = Role.Button,
        onClick = onClick,
    )
}
