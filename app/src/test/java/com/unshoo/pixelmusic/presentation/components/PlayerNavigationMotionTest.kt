package com.unshoo.pixelmusic.presentation.components

import com.unshoo.pixelmusic.presentation.components.player.OptionPage
import com.unshoo.pixelmusic.presentation.screens.libraryTabFill
import com.unshoo.pixelmusic.presentation.screens.libraryTabPulse
import com.unshoo.pixelmusic.utils.YouTubeIdUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerNavigationMotionTest {
    @Test fun libraryHighlightsNeverOverlap() {
        for (step in 0..100) {
            val offset = step / 100f
            val left = libraryTabFill(offset)
            val right = libraryTabFill(offset - 1f)
            assertEquals(0f, left * right, 0f)
            assertEquals(left, libraryTabFill(-offset), 0f)
        }
        assertEquals(1f, libraryTabFill(0f), 0f)
        assertEquals(0f, libraryTabFill(1f), 0f)
    }

    @Test fun playlistBackThenShareExpandsBeyondTheMenu() {
        val route = listOf(OptionPage.Actions, OptionPage.Playlist, OptionPage.Actions, OptionPage.Share)
        assertEquals(listOf(true, true, true, false), route.map { it.usesMenuHeight })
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

    @Test fun swipeMotionIsSymmetricContinuousAndStopsAtRest() {
        assertEquals(0f, libraryTabPulse(0f), 0f)
        assertEquals(1f, libraryTabPulse(0.5f), 0f)
        assertEquals(0f, libraryTabPulse(1f), 0f)
        assertEquals(0f, libraryTabPulse(-2f), 0f)
        for (i in 0..100) {
            val offset = i / 100f
            val progress = libraryTabPulse(offset)
            assertTrue(progress in 0f..1f)
            assertEquals(progress, libraryTabPulse(-offset), 0.00001f)
            assertEquals(progress, libraryTabPulse(offset - 1f), 0.00001f)
        }
    }
}
