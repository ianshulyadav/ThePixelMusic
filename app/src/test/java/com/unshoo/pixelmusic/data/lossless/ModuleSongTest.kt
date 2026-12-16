package com.unshoo.pixelmusic.data.lossless

import android.content.Context
import com.unshoo.pixelmusic.data.lossless.SourceCheckService.testQuality
import com.unshoo.pixelmusic.data.lossless.applemusic.AppleMusicAudioProvider
import com.unshoo.pixelmusic.data.lossless.audiosource.DirectStream
import com.unshoo.pixelmusic.data.lossless.constants.AudioSourceType
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkObject
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class ModuleSongTest {
    private val flac = DirectStream(
        uri = "https://example.org/audio", mimeType = "audio/flac", codecs = "flac",
        contentLength = null, label = "FLAC", source = AudioSourceType.MONOCHROME,
    )

    @Test
    fun reportsActualStreamQualityWithoutInventingMissingValues() {
        assertEquals("FLAC", flac.testQuality())
        assertEquals("Hi-Res FLAC · 24-bit · 44.1 kHz", flac.copy(bitDepth = 24, sampleRate = 44100).testQuality())
        val apple = flac.copy(source = AudioSourceType.APPLE, label = "Apple Music ctrp256", codecs = "mp4a.40.2")
        assertEquals("AAC · 256 kbps", apple.testQuality())
        assertEquals("HE-AAC · 64 kbps", apple.copy(label = "Apple Music ctrp64", codecs = "mp4a.40.5").testQuality())
    }

    @Test
    fun selectedSongIsMatchedAgainstAppleWithoutFallbackOrFalsePlaybackSuccess() = runBlocking {
        val context = mockk<Context>()
        val settings = mockk<LosslessStreamResolver.SourceSettings>()
        mockkObject(LosslessStreamResolver, AppleMusicAudioProvider)
        try {
            coEvery { LosslessStreamResolver.readSettings(context) } returns settings
            every { AppleMusicAudioProvider.mediaUserToken() } returns "test"
            coEvery { LosslessStreamResolver.resolveAppleStream(context, any(), settings, false) } returns null
            val result = SourceCheckService.testSong(context, AudioSourceType.APPLE,
                "Selected title", "Artist", "Album", 123000L) { fail<Unit>("No stream was available") }
            coVerify(exactly = 1) {
                LosslessStreamResolver.resolveAppleStream(context, match {
                    it.title == "Selected title" && it.artists == listOf("Artist") && it.album == "Album" &&
                        it.durationMs == 123000L && it.mediaId.startsWith("test-")
                }, settings, false)
            }
            assertFalse(result.played)
            assertNull(result.quality)
            assertNotNull(result.error)
        } finally {
            unmockkObject(LosslessStreamResolver, AppleMusicAudioProvider)
        }
    }
}
