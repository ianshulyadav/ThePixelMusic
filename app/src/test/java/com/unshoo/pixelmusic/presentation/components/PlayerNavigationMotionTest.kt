package com.unshoo.pixelmusic.presentation.components

import com.unshoo.pixelmusic.presentation.components.player.OptionPage
import com.unshoo.pixelmusic.presentation.components.player.animateHeightTo
import com.unshoo.pixelmusic.presentation.components.player.visibleDuringEntry
import com.unshoo.pixelmusic.presentation.screens.libraryHighlightIndex
import com.unshoo.pixelmusic.presentation.screens.libraryTabCorner
import com.unshoo.pixelmusic.utils.YouTubeIdUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerNavigationMotionTest {
    @Test fun earlyShareTapWaitsForOptionsAndThenMatchesReopenAfterBack() {
        val early = OptionPage.Share.visibleDuringEntry(entryComplete = false)
        assertEquals(OptionPage.Actions, early)
        val firstOpen = OptionPage.Share.visibleDuringEntry(entryComplete = true)
        val back = OptionPage.Actions.visibleDuringEntry(entryComplete = true)
        val reopen = OptionPage.Share.visibleDuringEntry(entryComplete = true)
        assertEquals(OptionPage.Share, firstOpen)
        assertEquals(firstOpen, reopen)
        assertEquals(early, back)
        assertEquals(false, early.animateHeightTo(firstOpen))
        assertEquals(false, firstOpen.animateHeightTo(back))
        assertEquals(false, back.animateHeightTo(reopen))
        assertTrue(OptionPage.Actions.animateHeightTo(OptionPage.Playlist))
    }

    @Test fun backBeforeEntryFinishesCancelsTheRequestedSharePage() {
        assertEquals(OptionPage.Actions, OptionPage.Share.visibleDuringEntry(false))
        assertEquals(OptionPage.Actions, OptionPage.Actions.visibleDuringEntry(true))
        assertEquals(OptionPage.Playlist, OptionPage.Playlist.visibleDuringEntry(false))
    }

    @Test fun longTabJumpHighlightsOnlyTheTappedDestination() {
        for (page in 0..5) {
            assertEquals(5, libraryHighlightIndex(page, 5, dragging = false))
            assertEquals(0, libraryHighlightIndex(page, 0, dragging = false))
            assertEquals(page, libraryHighlightIndex(page, 5, dragging = true))
        }
    }

    @Test fun playlistAndShareBothExpandBeyondTheMenu() {
        val route = listOf(OptionPage.Actions, OptionPage.Playlist, OptionPage.Actions, OptionPage.Share)
        assertEquals(listOf(true, false, true, false), route.map { it.usesMenuHeight })
        assertTrue(listOf(OptionPage.Artists, OptionPage.Timer, OptionPage.Clear).none { it.usesMenuHeight })
    }

    @Test fun playlistLookupRecognizesAllStoredVideoIdForms() {
        val video = "abc123"
        val expected = setOf(video, "youtube_$video", YouTubeIdUtils.toUnifiedSongId(video).toString())
        assertEquals(expected, playlistSongIds("youtube_$video", null, ""))
        assertEquals(expected, playlistSongIds(video, null, "youtube://$video"))
        assertEquals(expected + "local", playlistSongIds("local", video, "content://audio/1"))
        assertEquals(setOf("local"), playlistSongIds("local", null, "content://audio/1"))
    }

    @Test fun tabCornersStayBoundedDuringSpringOvershootAndReducedMotion() {
        assertEquals(12f, libraryTabCorner(12f, false), 0f)
        assertEquals(24f, libraryTabCorner(27f, false), 0f)
        assertEquals(0f, libraryTabCorner(-1f, false), 0f)
        assertEquals(24f, libraryTabCorner(12f, true), 0f)
    }
}
