package com.unshoo.pixelmusic.presentation.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import kotlin.math.PI
import kotlin.math.sin
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp

@Composable
fun PlayingWaveBars(
    modifier: Modifier = Modifier,
    waveColor: Color = MaterialTheme.colorScheme.onPrimaryContainer,
    containerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    shape: Shape = CircleShape,
) {
    // One shared linear phase animator drives all 3 bars (1/3 the animator overhead vs. 3 separate
    // transitions) and is read solely inside Canvas draw so it never triggers recomposition.
    val transition = rememberInfiniteTransition(label = "waveBarsTransition")
    val phaseState = transition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "wavePhase",
    )

    val content: @Composable () -> Unit = {
        Box(
            modifier = Modifier
                .padding(horizontal = 5.dp, vertical = 5.dp)
                .size(16.dp, 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.fillMaxSize()) {
                if (size.width <= 0f || size.height <= 0f) return@Canvas
                val barCount = 3
                val barWidth = (size.width / 5.2f).coerceAtLeast(1.5f)
                val barGap = barWidth * 0.9f
                val totalContentWidth = barCount * barWidth + (barCount - 1) * barGap
                val startX = ((size.width - totalContentWidth) / 2f).coerceAtLeast(0f)

                val phase = phaseState.value
                repeat(barCount) { index ->
                    val offset = when (index) {
                        0 -> 0f
                        1 -> 2.1f
                        else -> 4.2f
                    }
                    val fraction = 0.28f + 0.68f * ((sin((phase + offset).toDouble()).toFloat() + 1f) * 0.5f)
                    val barHeight = (size.height * fraction).coerceIn(minOf(barWidth, size.height), size.height)
                    drawRoundRect(
                        color = waveColor,
                        topLeft = Offset(
                            x = startX + index * (barWidth + barGap),
                            y = size.height - barHeight,
                        ),
                        size = Size(barWidth, barHeight),
                        cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
                    )
                }
            }
        }
    }

    if (containerColor == Color.Transparent) {
        Box(
            modifier = modifier.defaultMinSize(minWidth = 24.dp, minHeight = 18.dp),
            contentAlignment = Alignment.Center,
        ) {
            content()
        }
    } else {
        Surface(
            shape = shape,
            color = containerColor,
            modifier = modifier.defaultMinSize(minWidth = 26.dp, minHeight = 22.dp),
        ) {
            content()
        }
    }
}
