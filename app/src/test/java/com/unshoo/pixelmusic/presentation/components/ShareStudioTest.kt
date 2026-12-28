package com.unshoo.pixelmusic.presentation.components

import com.unshoo.pixelmusic.data.model.Lyrics
import com.unshoo.pixelmusic.data.model.SyncedLine
import com.unshoo.pixelmusic.utils.ShareLinks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import com.unshoo.pixelmusic.presentation.components.player.playerDisplayDuration

class ShareStudioTest {
    @Test fun wrappedLyricsUseTheLargestCommonSizeThatFits() {
        assertEquals(11f, fittingLyricSize(5) { true }, 0f)
        assertEquals(10.25f, fittingLyricSize(5) { it <= 10.4f }, 0f)
        assertEquals(5f, fittingLyricSize(1) { false }, 0f)
    }

    @Test fun previewUsesThePlayerDurationEvenAtASecondBoundary() {
        assertEquals(205999L, playerDisplayDuration(205999L, 206000L))
        assertEquals(206000L, playerDisplayDuration(0L, 206000L))
        assertEquals(0L, playerDisplayDuration(-1L, 0L))
    }

    @Test fun repeatedLinesCanBeSelectedIndependentlyAndStayInOrder() {
        val lines = listOf("A", "B", "A")
        val selected = toggleShareLine(toggleShareLine(listOf(2), 0), 1)
        assertEquals(lines, selected.map(lines::get))
        assertEquals(listOf(1, 2), toggleShareLine(selected, 0))
    }

    @Test fun limitAllowsDeselectingAndReplacingOneLine() {
        val full = listOf(0, 1, 2, 3, 4)
        assertEquals(full, toggleShareLine(full, 6))
        assertEquals(listOf(0, 2, 3, 4, 6), toggleShareLine(toggleShareLine(full, 1), 6))
    }

    @Test fun directLinkRequiresYouTubeMetadata() {
        val id = "abc_123-XYZ"
        val expected = "https://music.youtube.com/watch?v=$id"
        assertEquals(expected, ShareLinks.musicUrl(id, "local", ""))
        assertEquals(expected, ShareLinks.musicUrl(null, "youtube_$id", ""))
        assertEquals(expected, ShareLinks.musicUrl(null, "local", "youtube://$id"))
        assertNull(ShareLinks.musicUrl(null, id, "content://audio/123"))
        assertNull(ShareLinks.musicUrl("invalid", "youtube_12", ""))
    }

    @Test fun lyricsPreferTimedLinesThenPlainThenEmbeddedText() {
        val lyrics = Lyrics(plain = listOf(" plain ", " "), synced = listOf(SyncedLine(0, " timed ")))
        assertEquals(listOf("timed"), LyricCleaner.shareLines(lyrics, "raw"))
        assertEquals(listOf("plain"), LyricCleaner.shareLines(lyrics.copy(synced = emptyList()), "raw"))
        assertEquals(listOf("raw"), LyricCleaner.shareLines(null, "[00:01]raw"))
    }

    @Test fun metadataAndBlankLinesAreOmittedButRepeatedLyricsAreKept() {
        val lines = LyricCleaner.clean("[ar:Test]\n[00:01]A\n\n[00:02.32](B)\n[00:03.456]A")
        assertEquals(listOf("A", "(B)", "A"), lines)
    }
}
