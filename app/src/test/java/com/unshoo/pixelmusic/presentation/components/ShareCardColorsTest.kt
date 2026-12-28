package com.unshoo.pixelmusic.presentation.components

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ShareCardColorsTest {
    @Test fun lightCardsKeepTheAlbumHueAndReadableInkWithAndWithoutBlur() {
        val warm = lightColorScheme(
            primaryContainer = Color(0xFFFFDDB8),
            primaryFixedDim = Color(0xFFF8BB71),
            onSurface = Color(0xFF211A13),
        )
        val cool = lightColorScheme(
            primaryContainer = Color(0xFFD4E3FF),
            primaryFixedDim = Color(0xFFA5C8FE),
            onSurface = Color(0xFF191C20),
        )
        for (blur in listOf(false, true)) {
            for (scheme in listOf(warm, cool)) {
                val colors = lightShareCardColors(scheme, blur)
                val surface = if (blur) {
                    Color.Black.copy(alpha = LightArtworkAlpha).compositeOver(colors.primaryContainer)
                } else colors.primaryContainer
                assertTrue(surface.luminance() < scheme.primaryContainer.luminance())
                assertTrue((surface.luminance() + 0.05f) / (colors.onPrimaryContainer.luminance() + 0.05f) >= 4.5f)
                assertEquals(scheme.primaryContainer.red > scheme.primaryContainer.blue, surface.red > surface.blue)
            }
        }
    }

    @Test fun darkCardKeepsWhiteLyricsReadableOverBrightArtwork() {
        for (tone in listOf(Color(0xFF713800), Color(0xFF004F55), Color(0xFF244679))) {
            val base = darkShareBase(darkColorScheme(primaryContainer = tone))
            val surface = Color.White.copy(alpha = DarkArtworkAlpha).compositeOver(base)
            assertTrue(1.05f / (surface.luminance() + 0.05f) >= 4.5f)
            assertEquals(tone.red > tone.blue, base.red > base.blue)
        }
    }

    @Test fun artworkRetainsLocalColorDifferencesInBothThemes() {
        val light = lightShareCardColors(lightColorScheme(), blur = true).primaryContainer
        for ((base, alpha) in listOf(light to LightArtworkAlpha, darkShareBase(darkColorScheme()) to DarkArtworkAlpha)) {
            val warm = Color.Red.copy(alpha = alpha).compositeOver(base)
            val cool = Color.Blue.copy(alpha = alpha).compositeOver(base)
            assertTrue(warm.red - cool.red > 0.35f)
            assertTrue(cool.blue - warm.blue > 0.35f)
        }
    }

    @Test fun neutralArtworkStaysNeutral() {
        val scheme = lightColorScheme(primaryContainer = Color.LightGray, primaryFixedDim = Color.Gray)
        for (blur in listOf(false, true)) {
            val surface = lightShareCardColors(scheme, blur).primaryContainer
            assertEquals(surface.red, surface.blue, 0.005f)
            assertEquals(surface.red, surface.green, 0.005f)
        }
    }
}
