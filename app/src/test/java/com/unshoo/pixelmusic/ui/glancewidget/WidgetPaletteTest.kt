package com.unshoo.pixelmusic.ui.glancewidget

import com.unshoo.pixelmusic.data.model.WidgetThemeColors
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetPaletteTest {
    private val artwork = WidgetThemeColors(
        lightSurfaceContainer = 0xFFFFF0E0.toInt(),
        lightTitle = 0xFF2B1805.toInt(),
        lightArtist = 0xFF6B4C30.toInt(),
        lightPlayPauseBackground = 0xFFD97B29.toInt(),
        lightPlayPauseIcon = 0xFFFFFFFF.toInt(),
        lightPrevNextBackground = 0xFF7D5836.toInt(),
        lightPrevNextIcon = 0xFFFFFFFF.toInt(),
        darkSurfaceContainer = 0xFF23160A.toInt(),
        darkSurfaceContainerLowest = 0xFF150C05.toInt(),
        darkTitle = 0xFFFFEBDC.toInt(),
        darkArtist = 0xFFD7BCA4.toInt(),
        darkPlayPauseBackground = 0xFFFFB870.toInt(),
        darkPlayPauseIcon = 0xFF472500.toInt(),
        darkPrevNextBackground = 0xFF5A3F26.toInt(),
        darkPrevNextIcon = 0xFFFFDDBB.toInt(),
        darkTertiaryFixedDim = 0xFFB9D9B0.toInt(),
        darkOnTertiaryFixed = 0xFF0E2911.toInt(),
        darkSecondaryFixedDim = 0xFFF2BF80.toInt(),
        darkOnSecondaryFixed = 0xFF2E1A00.toInt(),
    )

    private val appTheme = WidgetThemeColors(
        lightSurfaceContainer = 0xFFF4F0FA.toInt(),
        lightSurfaceContainerLow = 0xFFECE6F6.toInt(),
        lightTitle = 0xFF1C1624.toInt(),
        lightArtist = 0xFF5A5168.toInt(),
        lightPlayPauseBackground = 0xFF6B4BC3.toInt(),
        lightPlayPauseIcon = 0xFFFFFFFF.toInt(),
        lightPrevNextBackground = 0xFFE3D8F5.toInt(),
        lightPrevNextIcon = 0xFF2A1952.toInt(),
        darkSurfaceContainer = 0xFF1D1726.toInt(),
        darkSurfaceContainerLowest = 0xFF100C17.toInt(),
        darkTitle = 0xFFEDE6F8.toInt(),
        darkArtist = 0xFFBEB4CF.toInt(),
        darkPlayPauseBackground = 0xFFCFBCFF.toInt(),
        darkPlayPauseIcon = 0xFF341E6B.toInt(),
        darkPrevNextBackground = 0xFF493A6D.toInt(),
        darkPrevNextIcon = 0xFFEADDFF.toInt(),
    )

    @Test fun artworkModeUsesArtworkWhenPlayingAndThemeWhenIdle() {
        val playing = resolveWidgetPalette(
            mode = WidgetColorMode.ARTWORK,
            hasSong = true,
            isDark = true,
            artworkColors = artwork,
            appThemeColors = appTheme,
        )
        assertEquals(0xFFB9D9B0.toInt(), playing.playBg)
        assertEquals(0xFFF2BF80.toInt(), playing.nextBg)
        assertEquals(0xFF150C05.toInt(), playing.cardBg)

        val idleLight = resolveWidgetPalette(
            mode = WidgetColorMode.ARTWORK,
            hasSong = false,
            isDark = false,
            artworkColors = artwork,
            appThemeColors = appTheme,
        )
        assertFalse(idleLight.isDark)
        assertEquals(0xFF6B4BC3.toInt(), idleLight.playBg)
        assertEquals(0xFFECE6F6.toInt(), idleLight.cardBg)
    }

    @Test fun forceDarkOverlayKeepsFullArtReadableInLightMode() {
        val overlay = resolveWidgetPalette(
            mode = WidgetColorMode.ARTWORK,
            hasSong = true,
            isDark = false,
            artworkColors = artwork,
            appThemeColors = appTheme,
            forceDarkOverlay = true,
        )
        assertTrue(overlay.isDark)
        assertEquals(0xFFFFEBDC.toInt(), overlay.title)
    }

    @Test fun designConfigRoundTripsJsonCleanly() {
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        val config = WidgetDesignConfig(
            style = "Deck",
            shape = WidgetShape.PILL,
            colorMode = WidgetColorMode.THEME,
            showArtist = false,
            showBranding = true,
            showDeviceBadge = false,
        )
        val decoded = json.decodeFromString<WidgetDesignConfig>(json.encodeToString(config))
        assertEquals(config, decoded)
    }
}
