package com.unshoo.pixelmusic.presentation.components.scoped

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter

/**
 * Hosts lifecycle effects for queue sheet synchronization and haptic feedback.
 * Behavior mirrors the previous inline effects in UnifiedPlayerSheet.
 */
@Composable
internal fun QueueSheetRuntimeEffects(
    queueSheetController: QueueSheetController,
    queueSheetOffset: Animatable<Float, AnimationVector1D>,
    queueHiddenOffsetPx: Float,
    showQueueSheet: Boolean,
    allowQueueSheetInteraction: Boolean,
    onTopEdgeReached: () -> Unit
) {
    val onTopEdgeReachedState = rememberUpdatedState(onTopEdgeReached)

    LaunchedEffect(queueHiddenOffsetPx) {
        queueSheetController.syncOffsetToVisibility()
    }

    LaunchedEffect(showQueueSheet, queueHiddenOffsetPx) {
        queueSheetController.syncCollapsedWhenHidden()
    }

    LaunchedEffect(queueHiddenOffsetPx, showQueueSheet) {
        if (!showQueueSheet || queueHiddenOffsetPx == 0f) return@LaunchedEffect
        snapshotFlow { queueSheetOffset.value <= 0.5f }
            .drop(1) // Do not vibrate if the queue was already open.
            .filter { it }
            .collect { onTopEdgeReachedState.value() }
    }

    LaunchedEffect(allowQueueSheetInteraction, queueHiddenOffsetPx) {
        queueSheetController.forceCollapseIfInteractionDisabled()
    }
}
