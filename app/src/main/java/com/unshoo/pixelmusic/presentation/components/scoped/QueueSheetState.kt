package com.unshoo.pixelmusic.presentation.components.scoped

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.unshoo.pixelmusic.presentation.viewmodel.PlayerSheetState
import kotlinx.coroutines.CoroutineScope

internal data class QueueSheetState(
    val showQueueSheet: Boolean,
    val allowQueueSheetInteraction: Boolean,
    val queueSheetOffset: Animatable<Float, AnimationVector1D>,
    val queueHiddenOffsetPx: Float,
    val queueSheetController: QueueSheetController,
    val onQueueSheetHeightPxChange: (Float) -> Unit
)

@Composable
internal fun rememberQueueSheetState(
    scope: CoroutineScope,
    screenHeightPx: Float,
    density: Density,
    currentBottomPadding: Dp,
    showPlayerContentArea: Boolean,
    currentSheetContentState: PlayerSheetState
): QueueSheetState {
    var showQueueSheet by remember { mutableStateOf(false) }
    val allowQueueSheetInteraction = showPlayerContentArea && currentSheetContentState == PlayerSheetState.EXPANDED
    val queueSheetOffset = remember(screenHeightPx) { Animatable(screenHeightPx) }
    var queueSheetHeightPx by remember { mutableFloatStateOf(0f) }
    val queueHiddenOffsetPx = if (queueSheetHeightPx == 0f) 0f else {
        queueSheetHeightPx + with(density) { currentBottomPadding.toPx() }
    }
    val queueDragThresholdPx = with(density) {
        (queueHiddenOffsetPx * 0.05f).coerceIn(14.dp.toPx(), 56.dp.toPx())
    }
    val queueMinFlingTravelPx = with(density) { 12.dp.toPx() }

    val queueHiddenOffsetPxState = rememberUpdatedState(queueHiddenOffsetPx)
    val allowQueueSheetInteractionState = rememberUpdatedState(allowQueueSheetInteraction)
    val queueMinFlingTravelPxState = rememberUpdatedState(queueMinFlingTravelPx)
    val queueDragThresholdPxState = rememberUpdatedState(queueDragThresholdPx)
    val showQueueSheetState = rememberUpdatedState(showQueueSheet)
    val queueSheetController = remember(
        scope,
        queueSheetOffset
    ) {
        QueueSheetController(
            scope = scope,
            queueSheetOffset = queueSheetOffset,
            hiddenOffsetProvider = { queueHiddenOffsetPxState.value },
            allowInteractionProvider = { allowQueueSheetInteractionState.value },
            minFlingTravelPxProvider = { queueMinFlingTravelPxState.value },
            dragThresholdPxProvider = { queueDragThresholdPxState.value },
            showQueueSheetProvider = { showQueueSheetState.value },
            onShowQueueSheetChange = { showQueueSheet = it }
        )
    }

    return QueueSheetState(
        showQueueSheet = showQueueSheet,
        allowQueueSheetInteraction = allowQueueSheetInteraction,
        queueSheetOffset = queueSheetOffset,
        queueHiddenOffsetPx = queueHiddenOffsetPx,
        queueSheetController = queueSheetController,
        onQueueSheetHeightPxChange = { queueSheetHeightPx = it }
    )
}
