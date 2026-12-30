package com.unshoo.pixelmusic.ui.theme

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShadowsTest {

    @Test
    fun resolveShadowsEnabled_enabledOnCapableDeviceWithoutPerformanceMode() {
        assertTrue(
            resolveShadowsEnabled(
                performanceMode = false,
                isLowEndDevice = false,
                isConstrainedDevice = false,
            )
        )
    }

    @Test
    fun resolveShadowsEnabled_disabledWhenPerformanceModeEnabled() {
        assertFalse(
            resolveShadowsEnabled(
                performanceMode = true,
                isLowEndDevice = false,
                isConstrainedDevice = false,
            )
        )
    }

    @Test
    fun resolveShadowsEnabled_disabledOnLowEndDevice() {
        assertFalse(
            resolveShadowsEnabled(
                performanceMode = false,
                isLowEndDevice = true,
                isConstrainedDevice = false,
            )
        )
    }

    @Test
    fun resolveShadowsEnabled_disabledOnConstrainedDevice() {
        assertFalse(
            resolveShadowsEnabled(
                performanceMode = false,
                isLowEndDevice = false,
                isConstrainedDevice = true,
            )
        )
    }

    @Test
    fun resolveShadowElevation_returnsZeroWhenDisabled() {
        assertEquals(0.dp, resolveShadowElevation(MinimalShadows.Subtle, shadowsEnabled = false))
        assertEquals(0.dp, resolveShadowElevation(MinimalShadows.Card, shadowsEnabled = false))
        assertEquals(0.dp, resolveShadowElevation(MinimalShadows.Floating, shadowsEnabled = false))
        assertEquals(0.dp, resolveShadowElevation(MinimalShadows.Overlay, shadowsEnabled = false))
    }

    @Test
    fun resolveShadowElevation_returnsMinimalElevationWhenEnabled() {
        assertEquals(0.3.dp, resolveShadowElevation(MinimalShadows.Subtle, shadowsEnabled = true))
        assertEquals(0.6.dp, resolveShadowElevation(MinimalShadows.Card, shadowsEnabled = true))
        assertEquals(1.2.dp, resolveShadowElevation(MinimalShadows.Floating, shadowsEnabled = true))
        assertEquals(2.dp, resolveShadowElevation(MinimalShadows.Overlay, shadowsEnabled = true))
    }

    @Test
    fun resolveShadowElevation_respectsDarkThemeFlagAndNegativeValues() {
        assertEquals(
            0.dp,
            resolveShadowElevation(
                elevation = MinimalShadows.Floating,
                shadowsEnabled = true,
                isDarkTheme = true,
                allowInDarkTheme = false,
            )
        )
        assertEquals(
            MinimalShadows.Floating,
            resolveShadowElevation(
                elevation = MinimalShadows.Floating,
                shadowsEnabled = true,
                isDarkTheme = true,
                allowInDarkTheme = true,
            )
        )
        assertEquals(0.dp, resolveShadowElevation((-2).dp, shadowsEnabled = true))
    }

    @Test
    fun minimalShadows_stayWhisperMinimalAndSoft() {
        assertTrue(MinimalShadows.Subtle > 0.dp)
        assertTrue(MinimalShadows.Subtle < MinimalShadows.Card)
        assertTrue(MinimalShadows.Card < MinimalShadows.Floating)
        assertTrue(MinimalShadows.Floating < MinimalShadows.Overlay)
        assertTrue(MinimalShadows.Card <= 1.dp)
        assertTrue(MinimalShadows.Overlay <= 2.dp)
        assertTrue(SoftAmbientColor.alpha in 0f..0.3f)
        assertTrue(SoftSpotColor.alpha in 0f..0.35f)
    }
}
