package com.unshoo.pixelmusic.presentation.components

import com.unshoo.pixelmusic.presentation.viewmodel.PlayerSheetState.COLLAPSED
import com.unshoo.pixelmusic.presentation.viewmodel.PlayerSheetState.EXPANDED
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlayerWindowTest {
    @Test fun dragAndReleaseDoNotSwitchBarsMidway() {
        assertEquals(true, settledFullscreen(EXPANDED, 1f, false))
        assertNull(settledFullscreen(EXPANDED, 0.5f, true))
        assertNull(settledFullscreen(COLLAPSED, 0.5f, false))
        assertNull(settledFullscreen(COLLAPSED, 0.1f, true))
        assertNull(settledFullscreen(COLLAPSED, 0f, true))
        assertEquals(false, settledFullscreen(COLLAPSED, 0f, false))
    }

    @Test fun cancelledDragKeepsFullscreenUntilReturningToExpandedAnchor() {
        assertNull(settledFullscreen(EXPANDED, 0f, true))
        assertNull(settledFullscreen(EXPANDED, 0f, false))
        assertNull(settledFullscreen(EXPANDED, 0.99f, false))
        assertEquals(true, settledFullscreen(EXPANDED, 1f, false))
        assertNull(settledFullscreen(COLLAPSED, 1f, false))
    }
}
