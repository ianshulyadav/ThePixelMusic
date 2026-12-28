package com.unshoo.pixelmusic.presentation.components.explore

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ExploreTintedTileRailTest {
    @get:Rule val compose = createComposeRule()

    private fun showAlbums(onClick: (Int) -> Unit = {}) {
        val cards = List(24) { ExploreCardItem("id-$it", "Album $it", "", null) }
        compose.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                ExploreTintedTileRail(
                    items = cards,
                    onItemClick = onClick,
                    modifier = Modifier.testTag("albums"),
                )
            }
        }
    }

    @Test
    fun flingSlowsWithoutReversingOrAcceleratingAgain() {
        showAlbums()
        val row = compose.onNodeWithTag("albums")
        // Measure actual scroll distance independently of the animated mask on each card.
        val axis = row.fetchSemanticsNode().config[SemanticsProperties.HorizontalScrollAxisRange]
        compose.mainClock.autoAdvance = false
        val stepPx = with(compose.density) { 14.dp.toPx() }
        fun swipe(moveCount: Int): List<Float> {
            row.performTouchInput {
                down(center)
                repeat(moveCount) { moveBy(Offset(-stepPx, 0f), delayMillis = 16L) }
                up()
            }
            return List(80) {
                compose.mainClock.advanceTimeByFrame()
                compose.waitForIdle()
                axis.value()
            }
        }

        val positions = swipe(8)
        val steps = positions.zipWithNext { a, b -> b - a }
        assertTrue("Expected momentum after release", steps.first() > 0f)
        assertTrue("Hit the end of the shelf", positions.last() < axis.maxValue())
        assertTrue("Reversed direction: $steps", steps.all { it >= 0f })
        // Offsets are rounded to pixels, so adjacent deltas can differ by up to two pixels.
        assertTrue("Accelerated again: $steps", steps.zipWithNext().all { (a, b) -> b <= a + 2f })
        assertTrue("Still moving: $steps", steps.takeLast(5).all { it == 0f })

        // Two extra moves at the same speed shift the release point by exactly two steps.
        // A magnetic finish would round that distance to a card boundary.
        val secondDistance = swipe(10).last() - positions.last()
        assertTrue(axis.value() < axis.maxValue())
        assertEquals(positions.last() + 2f * stepPx, secondDistance, 2f)
    }

    @Test
    fun releasingPartialDragAtRestKeepsPositionAndClickTarget() {
        var selected = -1
        showAlbums { selected = it }
        val row = compose.onNodeWithTag("albums")
        val second = compose.onNodeWithText("Album 1")
        fun left() = second.fetchSemanticsNode().boundsInRoot.left
        val start = left()
        row.performTouchInput {
            down(center)
            moveBy(Offset(-start * 0.4f, 0f))
            // Hold still so release velocity is zero, isolating any automatic settling.
            repeat(10) { moveBy(Offset.Zero, delayMillis = 16L) }
        }
        val held = left()
        assertTrue(held > 0f && held < start)
        row.performTouchInput { up() }
        compose.mainClock.advanceTimeBy(3000L)
        assertEquals(held, left(), 1f)
        second.performClick()
        compose.runOnIdle { assertEquals(1, selected) }
    }
}
