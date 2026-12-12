package com.unshoo.pixelmusic.data.worker

import com.unshoo.pixelmusic.utils.normalizeMetadataText
import com.unshoo.pixelmusic.utils.normalizeMetadataTextOrEmpty
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class MetadataRecoveryTest {
    @Test
    fun preservesPortugueseTitlesAndMixedLanguageLyrics() {
        listOf(
            "PERFEIÇÃO", "JAPÃO X FRANÇA", "JAPÃO X NIGÉRIA", "Perfeição",
            "Amanhã, às três\nSão Paulo — 東京 🎵", "Ângela e João", "Ã© 🎵",
            "ð Ÿ â Ã", "JAP�O", "JAPÃO — हिंदी"
        ).forEach { assertEquals(it, it.normalizeMetadataText()) }
    }

    @Test
    fun stillRepairsReversibleEncodingErrors() {
        assertEquals("Perfeição", "PerfeiÃ§Ã£o".normalizeMetadataText())
        assertEquals("Don’t", "Donâ€™t".normalizeMetadataText())
        assertEquals("JAPÃO", "  JAPA\u0303O\u0000 ".normalizeMetadataText())
        assertNull(null.normalizeMetadataText())
        assertEquals("", null.normalizeMetadataTextOrEmpty())
    }

    @Test
    fun restoresMatchingBrokenTagsAndKeepsUserEdits() {
        assertEquals("PERFEIÇÃO", preferredLocalTag("PERFEI��O", "PERFEIÇÃO"))
        assertEquals("JAPÃO X FRANÇA", preferredLocalTag("JAP�O X FRAN�A", "JAPÃO X FRANÇA"))
        assertEquals("JAPÃO X NIGÉRIA", preferredLocalTag("JAP�O X NIG�RIA", "JAPÃO X NIGÉRIA"))
        assertEquals("My title", preferredLocalTag("My title", "Original"))
        assertEquals("A�B", preferredLocalTag("A�B", "DÉB"))
        assertEquals("Why?", preferredLocalTag("Why?", "Why!"))
        assertEquals("JOÃO", choosePreferredArtistName("JO�O", "JOÃO", listOf(",")))
    }
}
