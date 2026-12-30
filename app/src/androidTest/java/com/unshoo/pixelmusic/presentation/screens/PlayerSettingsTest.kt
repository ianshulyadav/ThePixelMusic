package com.unshoo.pixelmusic.presentation.screens

import android.content.Context
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.core.app.ApplicationProvider
import com.unshoo.pixelmusic.R
import com.unshoo.pixelmusic.data.preferences.AlbumArtPaletteStyle
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class PlayerSettingsTest {
    @get:Rule val compose = createComposeRule()
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private fun text(id: Int) = context.getString(id)

    @Test fun eachPlayerCanBePreviewedBeforeApplying() {
        val applied = mutableStateOf(PlayerVariant.DEFAULT)
        compose.setContent {
            MaterialTheme {
                PlayerLayoutPicker(applied.value, MaterialTheme.colorScheme, false, {}) { applied.value = it }
            }
        }
        var previous = PlayerVariant.DEFAULT
        for (variant in listOf(PlayerVariant.EXPRESSIVE, PlayerVariant.KINETIC, PlayerVariant.DEFAULT)) {
            compose.onNodeWithText(text(variant.detail)).performScrollTo().performClick().assertIsSelected()
            compose.runOnIdle { assertEquals(previous, applied.value) }
            compose.onNodeWithText(text(R.string.presentation_batch_f_apply)).performClick()
            compose.runOnIdle { assertEquals(variant, applied.value) }
            previous = variant
        }
    }

    @Test fun palettePreviewIsIndependentOfApply() {
        val dark = mutableStateOf(false)
        val style = mutableStateOf(AlbumArtPaletteStyle.TONAL_SPOT)
        var applied: AlbumArtPaletteStyle? = null
        compose.setContent {
            MaterialTheme {
                val scheme = if (dark.value) darkColorScheme() else lightColorScheme()
                PaletteStylePicker(PlayerVariant.KINETIC, true, false, scheme,
                    AlbumArtPaletteStyle.entries.associateWith { scheme }, dark.value, style.value,
                    4, false, style.value != AlbumArtPaletteStyle.TONAL_SPOT,
                    { dark.value = it }, { style.value = it }, {}, {}, { applied = style.value })
            }
        }
        compose.onNodeWithText(text(R.string.ui_label_dark)).performScrollTo().performClick().assertIsSelected()
        compose.onNode(hasText(text(R.string.presentation_batch_f_palette_style_expressive_desc)) and hasClickAction())
            .performScrollTo().performClick().assertIsSelected()
        compose.runOnIdle { assertEquals(null, applied) }
        compose.onNodeWithText(text(R.string.presentation_batch_f_apply)).performClick()
        compose.runOnIdle { assertEquals(AlbumArtPaletteStyle.EXPRESSIVE, applied) }
    }
}
