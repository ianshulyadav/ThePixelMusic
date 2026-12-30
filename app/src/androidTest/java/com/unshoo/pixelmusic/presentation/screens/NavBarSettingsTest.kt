package com.unshoo.pixelmusic.presentation.screens

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.unshoo.pixelmusic.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class NavBarSettingsTest {
    @get:Rule val compose = createComposeRule()
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private fun text(id: Int) = context.getString(id)

    @Test fun eachNavStyleCanBePreviewedBeforeApplying() {
        val applied = mutableStateOf(NavBarStyleOption.DEFAULT)
        val appliedCompact = mutableStateOf(false)
        val appliedRadius = mutableStateOf(28)
        val appliedCollapse = mutableStateOf(true)
        val appliedAlways = mutableStateOf(false)
        compose.setContent {
            MaterialTheme {
                NavBarStylePicker(
                    active = applied.value,
                    activeCompactMode = appliedCompact.value,
                    activeCornerRadiusDp = appliedRadius.value,
                    activeCollapseOnScroll = appliedCollapse.value,
                    activeAlwaysCollapsed = appliedAlways.value,
                    showExplore = true,
                    onBackClick = {},
                    onApply = { option, compact, radius, collapse, always ->
                        applied.value = option
                        appliedCompact.value = compact
                        appliedRadius.value = radius
                        appliedCollapse.value = collapse
                        appliedAlways.value = always
                    },
                )
            }
        }
        var previous = NavBarStyleOption.DEFAULT
        for (option in listOf(NavBarStyleOption.FULL_WIDTH, NavBarStyleOption.FLOATING_PILL, NavBarStyleOption.DEFAULT)) {
            compose.onNodeWithText(text(option.detail)).performScrollTo().performClick().assertIsSelected()
            compose.runOnIdle { assertEquals(previous, applied.value) }
            compose.onNodeWithText(text(R.string.presentation_batch_f_apply)).performClick()
            compose.runOnIdle { assertEquals(option, applied.value) }
            previous = option
        }
    }

    @Test fun expressiveCompactModeRemainsEnabledAndApplies() {
        val applied = mutableStateOf(NavBarStyleOption.FLOATING_PILL)
        val appliedCompact = mutableStateOf(false)
        compose.setContent {
            MaterialTheme {
                NavBarStylePicker(
                    active = applied.value,
                    activeCompactMode = appliedCompact.value,
                    activeCornerRadiusDp = 28,
                    activeCollapseOnScroll = true,
                    activeAlwaysCollapsed = false,
                    showExplore = true,
                    onBackClick = {},
                    onApply = { option, compact, _, _, _ ->
                        applied.value = option
                        appliedCompact.value = compact
                    },
                )
            }
        }
        compose.onNodeWithText(text(R.string.setcat_compact_mode_title))
            .performScrollTo()
            .assertIsEnabled()
            .performClick()
        compose.onNodeWithText(text(R.string.presentation_batch_f_apply)).performClick()
        compose.runOnIdle { assertTrue(appliedCompact.value) }
    }
}
