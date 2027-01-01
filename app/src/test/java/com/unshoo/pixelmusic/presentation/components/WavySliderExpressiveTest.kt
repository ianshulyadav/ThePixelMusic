package com.unshoo.pixelmusic.presentation.components

import com.unshoo.pixelmusic.data.preferences.DEFAULT_SEEKER_ANIMATION_DURATION_MS
import com.unshoo.pixelmusic.data.preferences.SeekerStyle
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class WavySliderExpressiveTest {

    @Test
    fun `seeker animation defaults off so song switches snap until enabled`() {
        assertFalse(SeekerAnimationConfig().enabled)
        assertEquals(
            SliderProgressAnimationMode.SNAP,
            resolveSliderProgressAnimationMode(
                enabled = true,
                isInteracting = false,
                performanceModeEnabled = false,
                keyChanged = true,
                isTransitionGlideActive = false,
                currentProgress = 0.43f,
                targetProgress = 0.0f,
            )
        )
    }

    @Test
    fun `song switch from mid-song or end-of-song uses smooth spring transition when enabled`() {
        assertEquals(
            SliderProgressAnimationMode.SPRING_TRANSITION,
            resolveSliderProgressAnimationMode(
                enabled = true,
                isInteracting = false,
                performanceModeEnabled = false,
                keyChanged = true,
                isTransitionGlideActive = false,
                currentProgress = 0.43f,
                targetProgress = 0.0f,
                seekerAnimationEnabled = true,
            )
        )
        assertEquals(
            SliderProgressAnimationMode.SPRING_TRANSITION,
            resolveSliderProgressAnimationMode(
                enabled = true,
                isInteracting = false,
                performanceModeEnabled = false,
                keyChanged = true,
                isTransitionGlideActive = false,
                currentProgress = 0.99f,
                targetProgress = 0.0f,
                seekerAnimationEnabled = true,
            )
        )
        // Even switching very early in a song (e.g. 0:04 -> 0:00) glides cleanly instead of snapping.
        assertEquals(
            SliderProgressAnimationMode.SPRING_TRANSITION,
            resolveSliderProgressAnimationMode(
                enabled = true,
                isInteracting = false,
                performanceModeEnabled = false,
                keyChanged = true,
                isTransitionGlideActive = false,
                currentProgress = 0.02f,
                targetProgress = 0.0f,
                seekerAnimationEnabled = true,
            )
        )
    }

    @Test
    fun `ongoing transition glide stays in spring mode while new track begins advancing`() {
        assertEquals(
            SliderProgressAnimationMode.SPRING_TRANSITION,
            resolveSliderProgressAnimationMode(
                enabled = true,
                isInteracting = false,
                performanceModeEnabled = false,
                keyChanged = false,
                isTransitionGlideActive = true,
                currentProgress = 0.20f,
                targetProgress = 0.002f,
                seekerAnimationEnabled = true,
            )
        )
    }

    @Test
    fun `same song repeat-one or previous-to-start restart uses spring transition when enabled`() {
        assertEquals(
            SliderProgressAnimationMode.SPRING_TRANSITION,
            resolveSliderProgressAnimationMode(
                enabled = true,
                isInteracting = false,
                performanceModeEnabled = false,
                keyChanged = false,
                isTransitionGlideActive = false,
                currentProgress = 0.30f,
                targetProgress = 0.0f,
                seekerAnimationEnabled = true,
            )
        )
    }

    @Test
    fun `steady forward playback ticks keep linear or sub-pixel snap behavior`() {
        assertEquals(
            SliderProgressAnimationMode.LINEAR_TICK,
            resolveSliderProgressAnimationMode(
                enabled = true,
                isInteracting = false,
                performanceModeEnabled = false,
                keyChanged = false,
                isTransitionGlideActive = false,
                currentProgress = 0.250f,
                targetProgress = 0.256f,
                seekerAnimationEnabled = true,
            )
        )
        assertEquals(
            SliderProgressAnimationMode.SNAP,
            resolveSliderProgressAnimationMode(
                enabled = true,
                isInteracting = false,
                performanceModeEnabled = false,
                keyChanged = false,
                isTransitionGlideActive = false,
                currentProgress = 0.2500f,
                targetProgress = 0.2510f,
                seekerAnimationEnabled = true,
            )
        )
    }

    @Test
    fun `user drag, disabled slider, or performance mode snaps immediately`() {
        assertEquals(
            SliderProgressAnimationMode.SNAP,
            resolveSliderProgressAnimationMode(
                enabled = true,
                isInteracting = true,
                performanceModeEnabled = false,
                keyChanged = true,
                isTransitionGlideActive = true,
                currentProgress = 0.40f,
                targetProgress = 0.65f,
                seekerAnimationEnabled = true,
            )
        )
        assertEquals(
            SliderProgressAnimationMode.SNAP,
            resolveSliderProgressAnimationMode(
                enabled = false,
                isInteracting = false,
                performanceModeEnabled = false,
                keyChanged = true,
                isTransitionGlideActive = false,
                currentProgress = 0.40f,
                targetProgress = 0.0f,
                seekerAnimationEnabled = true,
            )
        )
        assertEquals(
            SliderProgressAnimationMode.SNAP,
            resolveSliderProgressAnimationMode(
                enabled = true,
                isInteracting = false,
                performanceModeEnabled = true,
                keyChanged = true,
                isTransitionGlideActive = false,
                currentProgress = 0.40f,
                targetProgress = 0.0f,
                seekerAnimationEnabled = true,
            )
        )
    }

    @Test
    fun `disabled seeker animation snaps on song switches while preserving forward ticks`() {
        assertEquals(
            SliderProgressAnimationMode.SNAP,
            resolveSliderProgressAnimationMode(
                enabled = true,
                isInteracting = false,
                performanceModeEnabled = false,
                keyChanged = true,
                isTransitionGlideActive = false,
                currentProgress = 0.43f,
                targetProgress = 0.0f,
                seekerAnimationEnabled = false,
            )
        )
        assertEquals(
            SliderProgressAnimationMode.SNAP,
            resolveSliderProgressAnimationMode(
                enabled = true,
                isInteracting = false,
                performanceModeEnabled = false,
                keyChanged = false,
                isTransitionGlideActive = false,
                currentProgress = 0.30f,
                targetProgress = 0.0f,
                seekerAnimationEnabled = false,
            )
        )
        assertEquals(
            SliderProgressAnimationMode.LINEAR_TICK,
            resolveSliderProgressAnimationMode(
                enabled = true,
                isInteracting = false,
                performanceModeEnabled = false,
                keyChanged = false,
                isTransitionGlideActive = false,
                currentProgress = 0.250f,
                targetProgress = 0.256f,
                seekerAnimationEnabled = false,
            )
        )
    }

    @Test
    fun `custom duration selects timed transition while untouched default keeps spring transition`() {
        assertEquals(
            SliderProgressAnimationMode.SPRING_TRANSITION,
            resolveSliderProgressAnimationMode(
                enabled = true,
                isInteracting = false,
                performanceModeEnabled = false,
                keyChanged = true,
                isTransitionGlideActive = false,
                currentProgress = 0.60f,
                targetProgress = 0.0f,
                seekerAnimationEnabled = true,
                seekerAnimationDurationMs = DEFAULT_SEEKER_ANIMATION_DURATION_MS,
            )
        )
        assertEquals(
            SliderProgressAnimationMode.TIMED_TRANSITION,
            resolveSliderProgressAnimationMode(
                enabled = true,
                isInteracting = false,
                performanceModeEnabled = false,
                keyChanged = true,
                isTransitionGlideActive = false,
                currentProgress = 0.60f,
                targetProgress = 0.0f,
                seekerAnimationEnabled = true,
                seekerAnimationDurationMs = 750,
            )
        )
    }

    @Test
    fun `seeker style defaults to wavy and only exposes wavy plus styles 1, 2, 4, and 7`() {
        assertEquals(SeekerStyle.WAVY, SeekerAnimationConfig().style)
        assertEquals(
            listOf(
                SeekerStyle.WAVY,
                SeekerStyle.THIN_DOT,
                SeekerStyle.THICK_BAR,
                SeekerStyle.CAPSULE,
                SeekerStyle.DOTTED_RING,
            ),
            SeekerStyle.entries,
        )
        assertEquals(SeekerStyle.WAVY, SeekerStyle.fromKey(null))
        assertEquals(SeekerStyle.WAVY, SeekerStyle.fromKey("slim_bar"))
        assertEquals(SeekerStyle.WAVY, SeekerStyle.fromKey("glow_pill"))
        assertEquals(SeekerStyle.WAVY, SeekerStyle.fromKey("unknown_style"))
        SeekerStyle.entries.forEach { style ->
            assertEquals(style, SeekerStyle.fromKey(style.key))
        }
    }

    @Test
    fun `bar and dotted ring styles gap around thumb while thin dot meets at center and capsule spans full track`() {
        val thick = computeSeekerTrackGeometry(
            style = SeekerStyle.THICK_BAR,
            canvasWidth = 200f,
            edgePaddingPx = 10f,
            progress = 0.5f,
            thumbWidth = 12f,
            thumbHeight = 40f,
            gapPx = 7f,
        )
        assertEquals(100f, thick.thumbX, 0.001f)
        assertEquals(87f, thick.activeEnd, 0.001f)
        assertEquals(113f, thick.inactiveStart, 0.001f)

        val dotted = computeSeekerTrackGeometry(
            style = SeekerStyle.DOTTED_RING,
            canvasWidth = 200f,
            edgePaddingPx = 10f,
            progress = 0.5f,
            thumbWidth = 26f,
            thumbHeight = 26f,
            gapPx = 2f,
        )
        assertEquals(100f, dotted.thumbX, 0.001f)
        assertEquals(85f, dotted.activeEnd, 0.001f)
        assertEquals(115f, dotted.inactiveStart, 0.001f)

        val dot = computeSeekerTrackGeometry(
            style = SeekerStyle.THIN_DOT,
            canvasWidth = 200f,
            edgePaddingPx = 10f,
            progress = 0.5f,
            thumbWidth = 22f,
            thumbHeight = 22f,
            gapPx = 8f,
        )
        assertEquals(100f, dot.activeEnd, 0.001f)
        assertEquals(100f, dot.inactiveStart, 0.001f)

        val capsule = computeSeekerTrackGeometry(
            style = SeekerStyle.CAPSULE,
            canvasWidth = 200f,
            edgePaddingPx = 10f,
            progress = 0.5f,
            thumbWidth = 0f,
            thumbHeight = 20f,
            gapPx = 0f,
        )
        assertEquals(100f, capsule.activeEnd, 0.001f)
        assertEquals(10f, capsule.inactiveStart, 0.001f)
    }

    @Test
    fun `seeker track geometry clamps thumb and segments safely at track edges`() {
        val start = computeSeekerTrackGeometry(
            style = SeekerStyle.THICK_BAR,
            canvasWidth = 200f,
            edgePaddingPx = 4f,
            progress = -0.25f,
            thumbWidth = 14f,
            thumbHeight = 40f,
            gapPx = 8f,
        )
        assertEquals(7f, start.thumbX, 0.001f)
        assertEquals(start.trackStart, start.activeEnd, 0.001f)
        assertTrue(start.inactiveStart >= start.trackStart)
        assertTrue(start.inactiveStart <= start.trackEnd)

        val end = computeSeekerTrackGeometry(
            style = SeekerStyle.DOTTED_RING,
            canvasWidth = 200f,
            edgePaddingPx = 4f,
            progress = 1.5f,
            thumbWidth = 26f,
            thumbHeight = 26f,
            gapPx = 2f,
        )
        assertEquals(187f, end.thumbX, 0.001f)
        assertEquals(172f, end.activeEnd, 0.001f)
        assertEquals(end.trackEnd, end.inactiveStart, 0.001f)
    }
}
