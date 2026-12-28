package com.unshoo.pixelmusic.presentation.components

import android.os.SystemClock
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import coil.size.Size
import coil.size.SizeResolver
import kotlinx.coroutines.delay
import kotlin.math.abs

internal val LocalFeedArtworkMotion = staticCompositionLocalOf<FeedArtworkMotion?> { null }

/**
 * One observer for the entire feed, including nested rows, grids and carousels.
 * Read only when starting work. Scroll events never invalidate a composition or consume a delta.
 */
internal class FeedArtworkMotion(
    private val density: Float,
    private val clock: () -> Long = SystemClock::uptimeMillis,
) : NestedScrollConnection {
    private var lastScrollMs = -1L
    private var quietAtMs = 0L

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        recordScroll(consumed.x, consumed.y)
        return Offset.Zero
    }

    internal fun recordScroll(dx: Float, dy: Float) {
        val distance = maxOf(abs(dx), abs(dy))
        if (distance == 0f) return
        val now = clock()
        val dt = if (lastScrollMs < 0 || now - lastScrollMs > 48) 16L
            else (now - lastScrollMs).coerceIn(6L, 32L)
        lastScrollMs = now
        // About 600 dp/s at either 60 or 120 Hz. Slow drags still load immediately.
        if (distance >= density * dt * 0.6f) quietAtMs = now + 96L
    }

    fun isFastScroll(): Boolean = clock() < quietAtMs

    suspend fun awaitPaletteWindow() {
        while (true) {
            val remaining = quietAtMs - clock()
            if (remaining <= 0) return
            delay(remaining)
        }
    }
}

/**
 * Coil cancels size resolution when a lazy item is disposed. Give a cold request a few
 * frames to scroll out of view before fetching, without blocking visible art until idle.
 */
internal class FlingArtworkSize(private val target: Size) : SizeResolver {
    override suspend fun size(): Size {
        delay(48L)
        return target
    }
}
