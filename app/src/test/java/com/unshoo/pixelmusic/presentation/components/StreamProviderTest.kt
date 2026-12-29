package com.unshoo.pixelmusic.presentation.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StreamProviderTest {
    @Test
    fun monochromeCodecIsNotPartOfTheName() {
        for (value in listOf("Monochrome (FLAC)", "MONOCHROME", "monochrome.tf")) {
            assertEquals("Monochrome", StreamProvider.from(value)?.displayName)
        }
    }

    @Test
    fun matchesProviderAliasesBeforeChoosingTheIcon() {
        assertEquals(StreamProvider.LOCAL, StreamProvider.from("Local Storage"))
        assertEquals(StreamProvider.LOCAL, StreamProvider.from("Local files"))
        assertEquals(StreamProvider.TELEGRAM, StreamProvider.from("Telegram"))
        assertEquals(StreamProvider.TELEGRAM, StreamProvider.from("Telegram Stream"))
        assertEquals(StreamProvider.TELEGRAM, StreamProvider.from("Telegram Audio"))
        assertEquals(StreamProvider.APPLE, StreamProvider.from("APPLE_MUSIC"))
        assertEquals(StreamProvider.APPLE, StreamProvider.from("Apple Music (Lossless)"))
        assertEquals(StreamProvider.SAAVN, StreamProvider.from("JioSaavn"))
        assertEquals(StreamProvider.YOUTUBE, StreamProvider.from("YouTube Music"))
    }

    @Test
    fun missingAndUnknownProvidersKeepTheFallback() {
        assertNull(StreamProvider.from(null))
        assertNull(StreamProvider.from("Qobuz MAX"))
    }
}
