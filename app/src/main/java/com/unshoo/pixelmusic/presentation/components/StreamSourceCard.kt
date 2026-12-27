package com.unshoo.pixelmusic.presentation.components

import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.unshoo.pixelmusic.R
import com.unshoo.pixelmusic.ui.theme.GoogleSansRounded
import kotlinx.coroutines.CancellationException

/** Keep the outer surface in place, including while the saved provider order loads. */
@Composable
internal fun StreamSourceCard(
    mediaId: String?,
    activeName: String?,
    choosing: Boolean,
    reducedMotion: Boolean,
    onCancel: () -> Unit,
    onSelect: (String?) -> Unit,
    badge: @Composable (StreamSourceOption, Int, State<Float>) -> Unit,
    pipeline: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    var options by remember(mediaId, choosing) { mutableStateOf<StreamSourceOptions?>(null) }
    LaunchedEffect(mediaId, choosing) {
        if (!choosing || mediaId == null) return@LaunchedEffect
        try {
            options = loadStreamSources(context.applicationContext, mediaId)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            onCancel()
            Toast.makeText(context, R.string.stream_source_error, Toast.LENGTH_SHORT).show()
        }
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = colors.surfaceContainerHigh,
        tonalElevation = 0.dp,
    ) {
        AnimatedContent(
            targetState = options,
            contentAlignment = Alignment.TopCenter,
            transitionSpec = {
                if (reducedMotion) {
                    (EnterTransition.None togetherWith ExitTransition.None).using(null)
                } else {
                    val direction = if (targetState == null) -1 else 1
                    val enter = fadeIn(tween(230, 80)) + slideInVertically(tween(320, 50)) { direction * it / 12 }
                    val exit = fadeOut(tween(130)) + slideOutVertically(tween(180)) { -direction * it / 14 }
                    (enter togetherWith exit).using(SizeTransform { _, _ -> tween(370) })
                }
            },
            label = "streamSourceCard",
        ) { menu ->
            if (menu == null) {
                pipeline()
            } else {
                val activeId = menu.activeId(activeName)
                // Automatic has a null ID, so keep the whole choice until the morph finishes.
                var pending by remember(menu) { mutableStateOf<StreamSourceOption?>(null) }
                val selection = remember(menu) {
                    val pinned = menu.entries.firstOrNull { it.id == menu.pinnedId }
                    MutableTransitionState(if (reducedMotion) pinned else null).apply { targetState = pinned }
                }
                val morph = rememberTransition(selection, label = "sourceSelection")
                LaunchedEffect(choosing, pending, selection.isIdle) {
                    val choice = pending
                    if (choosing && choice != null && selection.isIdle && selection.currentState == choice) {
                        onSelect(choice.id)
                    }
                }
                val passage = transition.animateFloat(
                    transitionSpec = { tween(if (reducedMotion) 0 else 430) },
                    label = "sourceBadges",
                ) { state ->
                    if (reducedMotion || state == EnterExitState.Visible) PipelineMotion.REST
                    else -PipelineMotion.REST
                }
                // Let the sheet's existing scroll column handle even a long addon list.
                Column(
                    modifier = Modifier.fillMaxWidth().padding(12.dp).selectableGroup(),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Text(
                        text = stringResource(R.string.stream_play_from),
                        modifier = Modifier.padding(start = 6.dp, top = 4.dp, bottom = 7.dp).semantics { heading() },
                        style = MaterialTheme.typography.labelMedium,
                        fontFamily = GoogleSansRounded,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp,
                        color = colors.onSurfaceVariant,
                    )
                    menu.entries.forEachIndexed { index, option ->
                        val selected = option == selection.targetState
                        val playing = activeId != null && option.id == activeId
                        val fraction by morph.animateFloat(
                            transitionSpec = { tween(if (reducedMotion) 0 else 300) },
                            label = "sourcePill$index",
                        ) { if (it == option) 1f else 0f }
                        val background = lerp(colors.surfaceContainerHighest, colors.primaryContainer, fraction)
                        val foreground = lerp(colors.onSurface, colors.onPrimaryContainer, fraction)
                        val top = PillCorner(if (index == 0) 20.dp else 7.dp, fraction)
                        val bottom = PillCorner(if (index == menu.entries.lastIndex) 20.dp else 7.dp, fraction)
                        val shape = RoundedCornerShape(top, top, bottom, bottom)
                        Row(
                            modifier = Modifier.fillMaxWidth().clip(shape).background(background)
                                .selectable(
                                    selected = selected,
                                    interactionSource = null,
                                    indication = ripple(bounded = true, color = colors.primary),
                                    enabled = choosing && pending == null,
                                    role = Role.RadioButton,
                                    onClick = {
                                        pending = option
                                        selection.targetState = option
                                    },
                                )
                                .heightIn(min = 62.dp)
                                .padding(start = 8.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            badge(option, index, passage)
                            Column(Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = option.title,
                                        modifier = Modifier.weight(1f, fill = false),
                                        fontFamily = GoogleSansRounded,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = foreground,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (playing) {
                                        Text(
                                            text = stringResource(R.string.stream_playing),
                                            modifier = Modifier.background(colors.primary, CircleShape)
                                                .padding(horizontal = 7.dp, vertical = 2.dp),
                                            color = colors.onPrimary,
                                            fontFamily = GoogleSansRounded,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                }
                                Text(
                                    text = option.detail,
                                    fontFamily = GoogleSansRounded,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = foreground.copy(alpha = 0.78f),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            RadioButton(selected = selected, onClick = null)
                        }
                    }
                }
            }
        }
    }
}

// Resolve against the measured row so wrapped labels still get semicircular ends.
private data class PillCorner(val resting: Dp, val fraction: Float) : CornerSize {
    override fun toPx(shapeSize: Size, density: Density): Float {
        val start = with(density) { resting.toPx() }
        return start + (shapeSize.minDimension / 2f - start) * fraction
    }
}
