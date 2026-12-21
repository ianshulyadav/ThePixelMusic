package com.unshoo.pixelmusic.data.service.cast

internal enum class NextAction { FADE, DIRECT, REQUEST_REFILL, NONE }

/** A fade waits for a different track to start. Never start one without a destination. */
internal fun nextAction(
    count: Int,
    hasNext: Boolean,
    isLive: Boolean,
    casting: Boolean,
): NextAction = when {
    count == 0 -> NextAction.NONE
    casting || isLive -> NextAction.DIRECT
    hasNext && count > 1 -> NextAction.FADE
    hasNext -> NextAction.DIRECT // Repeat-all wraps to the same item.
    else -> NextAction.REQUEST_REFILL
}
