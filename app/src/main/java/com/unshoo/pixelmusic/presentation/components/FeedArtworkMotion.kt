package com.unshoo.pixelmusic.presentation.components

import android.os.SystemClock
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.layout.LazyLayoutCacheWindow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.unshoo.pixelmusic.utils.DevicePerformanceUtils
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import coil.size.Size
import coil.size.SizeResolver
import kotlinx.coroutines.delay
import kotlin.math.abs

internal val LocalFeedColors = androidx.compose.runtime.compositionLocalOf<com.unshoo.pixelmusic.data.preferences.FeedColors?> { null }
internal enum class FeedTint { Disabled, Blend, Default }
internal val LocalFeedTint = staticCompositionLocalOf { FeedTint.Default }

// Only cold loads enter this group. Recycled cards with a cached palette skip it entirely.
@Composable
internal fun rememberFeedTintProgress(artwork: String, variant: Any, theme: Any): Float =
    rememberFeedTintProgressState(artwork, variant, theme).value

@Composable
internal fun rememberFeedTintProgressState(artwork: String, variant: Any, theme: Any): androidx.compose.runtime.State<Float> {
    val progress = remember(artwork, variant, theme) { androidx.compose.animation.core.Animatable(0f) }
    androidx.compose.runtime.LaunchedEffect(progress) {
        progress.animateTo(1f, androidx.compose.animation.core.tween(340, easing = androidx.compose.animation.core.FastOutSlowInEasing))
    }
    return progress.asState()
}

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

/** Keep nested shelves out of the retained window on memory-constrained phones. */
@Composable
@OptIn(ExperimentalFoundationApi::class)
internal fun rememberFeedListState(): LazyListState {
    val context = LocalContext.current
    val window = remember(context) {
        if (DevicePerformanceUtils.isConstrainedDevice(context)) {
            LazyLayoutCacheWindow(ahead = 72.dp, behind = 0.dp)
        } else {
            LazyLayoutCacheWindow(ahead = 200.dp, behind = 160.dp)
        }
    }
    return rememberLazyListState(cacheWindow = window)
}
