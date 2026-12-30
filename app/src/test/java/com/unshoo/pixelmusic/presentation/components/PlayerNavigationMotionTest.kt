package com.unshoo.pixelmusic.presentation.components

import com.unshoo.pixelmusic.presentation.components.player.OptionPage
import com.unshoo.pixelmusic.presentation.components.player.animateHeightTo
import com.unshoo.pixelmusic.presentation.components.player.visibleDuringEntry
import com.unshoo.pixelmusic.presentation.screens.CapsuleBounds
import com.unshoo.pixelmusic.presentation.screens.computeLibraryCapsuleGoal
import com.unshoo.pixelmusic.presentation.screens.computeLibraryCapsuleTransform
import com.unshoo.pixelmusic.presentation.screens.computeLibraryTabScrollOffset
import com.unshoo.pixelmusic.presentation.screens.libraryHighlightIndex
import com.unshoo.pixelmusic.presentation.screens.libraryPillBaseAlpha
import com.unshoo.pixelmusic.utils.YouTubeIdUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerNavigationMotionTest {
    @Test fun morphHidesTheFixedPillBeforeTheSpringSettles() {
        val slot = CapsuleBounds(20f, 120f)
        assertEquals(0f, libraryPillBaseAlpha(slot, 24f, 115f), .001f)
        assertEquals(0f, libraryPillBaseAlpha(slot, 125f, 16f), .001f)
        assertEquals(1f, libraryPillBaseAlpha(slot, 120f, 220f), .001f)
        assertTrue(libraryPillBaseAlpha(slot, 50f, 150f) in 0.1f..0.9f)
    }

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

    @Test fun libraryCapsuleStretchesSymmetricallyInLtrAndRtl() {
        val ltr = listOf(CapsuleBounds(16f, 110f), CapsuleBounds(118f, 218f))
        val ltrStart = computeLibraryCapsuleGoal(0f, ltr)!!
        val ltrEnd = computeLibraryCapsuleGoal(1f, ltr)!!
        assertEquals(16f, ltrStart.left, 0.01f)
        assertEquals(110f, ltrStart.right, 0.01f)
        assertEquals(118f, ltrEnd.left, 0.01f)
        assertEquals(218f, ltrEnd.right, 0.01f)

        val ltrMid = computeLibraryCapsuleGoal(0.5f, ltr)!!
        assertTrue(ltrMid.width > ltrEnd.width)
        assertTrue(ltrMid.right > (ltrStart.right + ltrEnd.right) * 0.5f)
        assertTrue(ltrMid.left < (ltrStart.left + ltrEnd.left) * 0.5f)

        val rtl = listOf(CapsuleBounds(218f, 312f), CapsuleBounds(110f, 210f))
        val rtlMid = computeLibraryCapsuleGoal(0.5f, rtl)!!
        assertTrue(rtlMid.width > 100f)
        assertTrue(rtlMid.left < (rtl[0].left + rtl[1].left) * 0.5f)
        assertTrue(rtlMid.right > (rtl[0].right + rtl[1].right) * 0.5f)
    }

    @Test fun libraryCapsuleKeepsFullPillEndsAndResetsAtRest() {
        val rest = computeLibraryCapsuleTransform(
            liveWidthPx = 100f,
            restWidthPx = 100f,
            baseHeightPx = 48f,
            maxSquashPx = 2f,
            maxBloomPx = 1f,
            maxCornerMorphPx = 0f,
            reducedMotion = false,
        )
        assertEquals(0f, rest.verticalInsetPx, 0.001f)
        assertEquals(24f, rest.cornerRadiusPx, 0.001f)

        val stretched = computeLibraryCapsuleTransform(
            liveWidthPx = 130f,
            restWidthPx = 100f,
            baseHeightPx = 48f,
            maxSquashPx = 2f,
            maxBloomPx = 1f,
            maxCornerMorphPx = 0f,
            reducedMotion = false,
        )
        assertEquals(2f, stretched.verticalInsetPx, 0.001f)
        assertEquals(22f, stretched.cornerRadiusPx, 0.001f)

        val compressed = computeLibraryCapsuleTransform(
            liveWidthPx = 94f,
            restWidthPx = 100f,
            baseHeightPx = 48f,
            maxSquashPx = 2f,
            maxBloomPx = 1f,
            maxCornerMorphPx = 0f,
            reducedMotion = false,
        )
        assertTrue(compressed.verticalInsetPx < 0f)
        assertEquals((48f - 2f * compressed.verticalInsetPx) * 0.5f, compressed.cornerRadiusPx, 0.001f)

        val reduced = computeLibraryCapsuleTransform(
            liveWidthPx = 130f,
            restWidthPx = 100f,
            baseHeightPx = 48f,
            maxSquashPx = 2f,
            maxBloomPx = 1f,
            maxCornerMorphPx = 0f,
            reducedMotion = true,
        )
        assertEquals(0f, reduced.verticalInsetPx, 0.001f)
        assertEquals(24f, reduced.cornerRadiusPx, 0.001f)

        assertEquals(0f, computeLibraryTabScrollOffset(200f, 400f, 800f, isRtl = false), 0.01f)
        assertEquals(400f, computeLibraryTabScrollOffset(200f, 400f, 800f, isRtl = true), 0.01f)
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
