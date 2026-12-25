package com.unshoo.pixelmusic.data.remote.youtube

import com.unshoo.pixelmusic.data.preferences.DownloadAudioQuality
import org.junit.Assert.assertEquals
import org.junit.Test

class Mp3TranscoderHelpersTest {

    @Test
    fun `bitrateFor maps download quality tiers to valid MP3 CBR bitrates`() {
        assertEquals(320, Mp3Transcoder.bitrateFor(DownloadAudioQuality.MAX))
        assertEquals(320, Mp3Transcoder.bitrateFor(DownloadAudioQuality.HIGH))
        assertEquals(160, Mp3Transcoder.bitrateFor(DownloadAudioQuality.MEDIUM))
        assertEquals(128, Mp3Transcoder.bitrateFor(DownloadAudioQuality.LOW))
    }

    @Test
    fun `resolveOutSampleRate keeps supported MPEG rates and resamples hi-res`() {
        assertEquals(44100, Mp3Transcoder.resolveOutSampleRate(44100))
        assertEquals(48000, Mp3Transcoder.resolveOutSampleRate(48000))
        assertEquals(32000, Mp3Transcoder.resolveOutSampleRate(32000))
        assertEquals(48000, Mp3Transcoder.resolveOutSampleRate(96000))
        assertEquals(48000, Mp3Transcoder.resolveOutSampleRate(192000))
        assertEquals(44100, Mp3Transcoder.resolveOutSampleRate(88200))
        assertEquals(44100, Mp3Transcoder.resolveOutSampleRate(0))
    }
}
