package com.unshoo.pixelmusic.presentation.components.subcomps

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.unshoo.pixelmusic.R
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class LibrarySourceMenuTest {
    @get:Rule val compose = createComposeRule()

    @Test fun playlistsMenuKeepsSortInPlace() = checkMenu(playlistTab = true)
    @Test fun likedMenuKeepsSortInPlace() = checkMenu(playlistTab = false)

    private fun checkMenu(playlistTab: Boolean) {
        val context = ApplicationProvider.getApplicationContext<Context>()
        compose.setContent {
            var selected by remember { mutableStateOf("ALL") }
            MaterialTheme {
                LibraryActionRow(
                    onMainActionClick = {},
                    onSortClick = {},
                    showSortButton = true,
                    isPlaylistTab = playlistTab,
                    isFoldersTab = false,
                    currentFolder = null,
                    folderRootPath = "",
                    folderRootLabel = "",
                    onFolderClick = {},
                    onNavigateBack = {},
                    showStorageFilterButton = true,
                    librarySource = selected,
                    onSourceSelected = { selected = it },
                )
            }
        }
        val sort = compose.onNodeWithContentDescription(context.getString(R.string.cd_sort_options))
        val initialBounds = sort.assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        var button = context.getString(R.string.library_storage_filter_all_songs)
        for (label in listOf(
            R.string.liked_source_youtube,
            R.string.library_storage_filter_telegram,
            R.string.liked_source_spotify,
            R.string.liked_source_local,
            R.string.library_storage_filter_all_songs,
        )) {
            compose.onNodeWithContentDescription(button).performClick()
            button = context.getString(label)
            compose.onNodeWithText(button).performClick()
            compose.onNodeWithContentDescription(button).assertIsDisplayed()
            assertEquals(initialBounds, sort.fetchSemanticsNode().boundsInRoot)
        }
    }
}
