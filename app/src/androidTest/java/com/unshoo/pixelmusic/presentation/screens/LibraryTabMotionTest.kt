package com.unshoo.pixelmusic.presentation.screens

import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import org.junit.Rule
import org.junit.Test

class LibraryTabMotionTest {
    @get:Rule val compose = createComposeRule()

    @Test fun swipeAndReverseKeepsSelectionVisible() {
        val tabs = listOf("Downloads", "Cached", "Songs", "Playlists", "Liked")
        compose.setContent {
            MaterialTheme {
                val pager = rememberPagerState(initialPage = 2) { tabs.size }
                Column {
                    LibraryTabRow(
                        labels = tabs,
                        pagerState = pager,
                        dragging = pager.interactionSource.collectIsDraggedAsState().value,
                        tapTargetIndex = null,
                        reducedMotion = false,
                        onTabSelected = {},
                        modifier = Modifier.width(220.dp),
                    )
                    HorizontalPager(pager, Modifier.fillMaxSize().testTag("pages")) { Text("Page $it") }
                }
            }
        }
        compose.onNodeWithText("Songs").assertIsSelected().assertIsDisplayed()
        var previous = 2
        for (index in listOf(3, 4, 3, 2, 1, 0, 1)) {
            compose.onNodeWithTag("pages").performTouchInput {
                if (index < previous) swipeRight() else swipeLeft()
            }
            previous = index
            compose.onNodeWithText(tabs[index]).assertIsSelected().assertIsDisplayed()
        }
    }
}
