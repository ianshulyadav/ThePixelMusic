package com.unshoo.pixelmusic.presentation.components

import com.unshoo.pixelmusic.presentation.components.player.OptionPage
import com.unshoo.pixelmusic.presentation.components.player.animateHeightTo
import com.unshoo.pixelmusic.presentation.components.player.visibleDuringEntry
import com.unshoo.pixelmusic.presentation.screens.libraryHighlightIndex
import com.unshoo.pixelmusic.presentation.screens.libraryTabNeighborOffsetDp
import com.unshoo.pixelmusic.utils.YouTubeIdUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerNavigationMotionTest {
    @Test fun earlyShareAndPlaylistWaitForEntryThenSmoothlyMorphHeight() {
        val earlyShare = OptionPage.Share.visibleDuringEntry(entryComplete = false)
        val earlyPlaylist = OptionPage.Playlist.visibleDuringEntry(entryComplete = false)
        assertEquals(OptionPage.Actions, earlyShare)
        assertEquals(OptionPage.Actions, earlyPlaylist)
        assertEquals(OptionPage.Share, OptionPage.Share.visibleDuringEntry(entryComplete = true))
        assertEquals(OptionPage.Playlist, OptionPage.Playlist.visibleDuringEntry(entryComplete = true))
        assertTrue(OptionPage.Actions.animateHeightTo(OptionPage.Share))
        assertTrue(OptionPage.Share.animateHeightTo(OptionPage.Actions))
        assertTrue(OptionPage.Actions.animateHeightTo(OptionPage.Playlist))
        assertTrue(OptionPage.Playlist.animateHeightTo(OptionPage.Actions))
        assertFalse(OptionPage.Share.animateHeightTo(OptionPage.Playlist))
        assertFalse(OptionPage.Playlist.animateHeightTo(OptionPage.Share))
    }

    @Test fun backBeforeEntryFinishesCancelsQueuedShareAndPlaylist() {
        assertEquals(OptionPage.Actions, OptionPage.Share.visibleDuringEntry(false))
        assertEquals(OptionPage.Actions, OptionPage.Playlist.visibleDuringEntry(false))
        assertEquals(OptionPage.Actions, OptionPage.Actions.visibleDuringEntry(true))
    }

    @Test fun longTabJumpHighlightsOnlyTheTappedDestination() {
        for (page in 0..5) {
            assertEquals(5, libraryHighlightIndex(page, 5, dragging = false, tapTarget = 5))
            assertEquals(0, libraryHighlightIndex(page, 0, dragging = false, tapTarget = 0))
            assertEquals(page, libraryHighlightIndex(page, 5, dragging = true, tapTarget = 5))
            assertEquals(5, libraryHighlightIndex(page, 5, dragging = false, tapTarget = null))
        }
    }

    @Test fun libraryTabNeighborOffsetNudgesOnlyDirectNeighbors() {
        assertEquals(0f, libraryTabNeighborOffsetDp(5, 5, isRtl = false), 0f)
        assertEquals(-4f, libraryTabNeighborOffsetDp(4, 5, isRtl = false), 0f)
        assertEquals(4f, libraryTabNeighborOffsetDp(6, 5, isRtl = false), 0f)
        assertEquals(4f, libraryTabNeighborOffsetDp(4, 5, isRtl = true), 0f)
        assertEquals(-4f, libraryTabNeighborOffsetDp(6, 5, isRtl = true), 0f)
        // Passed intermediate tabs never nudge.
        for (intermediate in 0..3) {
            assertEquals(0f, libraryTabNeighborOffsetDp(intermediate, 5, isRtl = false), 0f)
        }
    }

    @Test fun playlistAndShareBothExpandBeyondTheMenu() {
        val route = listOf(OptionPage.Actions, OptionPage.Playlist, OptionPage.Actions, OptionPage.Share)
        assertEquals(listOf(true, false, true, false), route.map { it.usesMenuHeight })
        assertEquals(listOf(false, true, false, true), route.map { it.fillsSheet })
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
}
