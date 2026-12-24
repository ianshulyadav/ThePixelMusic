package com.unshoo.pixelmusic.data.service.player

import com.unshoo.pixelmusic.data.preferences.AlbumArtQuality
import com.unshoo.pixelmusic.presentation.components.effectiveAlbumArtQuality
import org.junit.Assert.assertEquals
import org.junit.Test

class LowEndBudgetTest {

    private val mib = 1024L * 1024L

    @Test
    fun playbackBufferBudget_capsLargeHeapOnConstrainedAndLowRamDevices() {
        val largeHeap = 512L * mib
        assertEquals((8L * mib).toInt(), PlaybackBuffer.budgetBytes(largeHeap, isLowRam = true, isConstrained = true))
        assertEquals((12L * mib).toInt(), PlaybackBuffer.budgetBytes(largeHeap, isLowRam = false, isConstrained = true))
        assertEquals((32L * mib).toInt(), PlaybackBuffer.budgetBytes(largeHeap, isLowRam = false, isConstrained = false))
    }

    @Test
    fun playbackBufferBudget_keepsMinimumFloorOnTinyHeaps() {
        val tinyHeap = 48L * mib
        assertEquals((8L * mib).toInt(), PlaybackBuffer.budgetBytes(tinyHeap, isLowRam = false, isConstrained = true))
    }

    @Test
    fun effectiveAlbumArtQuality_capsHighAndOriginalOnConstrainedAndLowRamDevices() {
        assertEquals(
            AlbumArtQuality.LOW,
            effectiveAlbumArtQuality(AlbumArtQuality.ORIGINAL, performanceModeEnabled = false, isLowRamDevice = true, isConstrainedDevice = true)
        )
        assertEquals(
            AlbumArtQuality.LOW,
            effectiveAlbumArtQuality(AlbumArtQuality.MEDIUM, performanceModeEnabled = true, isLowRamDevice = false, isConstrainedDevice = false)
        )
        assertEquals(
            AlbumArtQuality.MEDIUM,
            effectiveAlbumArtQuality(AlbumArtQuality.ORIGINAL, performanceModeEnabled = false, isLowRamDevice = false, isConstrainedDevice = true)
        )
        assertEquals(
            AlbumArtQuality.MEDIUM,
            effectiveAlbumArtQuality(AlbumArtQuality.HIGH, performanceModeEnabled = false, isLowRamDevice = false, isConstrainedDevice = true)
        )
        assertEquals(
            AlbumArtQuality.LOW,
            effectiveAlbumArtQuality(AlbumArtQuality.LOW, performanceModeEnabled = false, isLowRamDevice = false, isConstrainedDevice = true)
        )
        assertEquals(
            AlbumArtQuality.ORIGINAL,
            effectiveAlbumArtQuality(AlbumArtQuality.ORIGINAL, performanceModeEnabled = false, isLowRamDevice = false, isConstrainedDevice = false)
        )
    }
}
