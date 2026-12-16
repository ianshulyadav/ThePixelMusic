package com.unshoo.pixelmusic.data.remote.youtube

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.preferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import com.unshoo.pixelmusic.data.lossless.constants.LosslessStreamingEnabledKey
import com.unshoo.pixelmusic.data.lossless.LosslessStreamResolver
import com.unshoo.pixelmusic.data.preferences.StreamingAudioQuality
import com.unshoo.pixelmusic.data.preferences.StreamingAudioQuality.*
import com.unshoo.pixelmusic.data.preferences.UserPreferencesRepository
import com.unshoo.pixelmusic.data.remote.saavn.SaavnAudioQuality
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class PlaybackPolicyTest {
    @Test
    fun freshInstallKeepsLosslessOffAndBothNetworksOnAuto() = runTest {
        val store = mockk<DataStore<Preferences>>()
        every { store.data } returns flowOf(emptyPreferences())
        val preferences = UserPreferencesRepository(store, Json)

        assertFalse(LosslessStreamResolver.defaultEnabled())
        assertFalse(LosslessStreamResolver.hasAnyActiveLosslessSource(emptyPreferences()))
        assertEquals(AUTO, preferences.streamingAudioQualityWifiFlow.first())
        assertEquals(AUTO, preferences.streamingAudioQualityMobileFlow.first())
        assertFalse(preferences.forceHighQualityOnMobileFlow.first())
    }

    @Test
    fun savedLosslessQualityFollowsTheDeveloperSwitchOnBothNetworks() = runTest {
        val store = mockk<DataStore<Preferences>>()
        for (enabled in listOf(false, true)) {
            every { store.data } returns flowOf(preferencesOf(
                LosslessStreamingEnabledKey to enabled,
                stringPreferencesKey("streaming_audio_quality_wifi") to LOSSLESS.name,
                stringPreferencesKey("streaming_audio_quality_mobile") to LOSSLESS.name,
            ))
            val preferences = UserPreferencesRepository(store, Json)
            val expected = if (enabled) LOSSLESS else AUTO
            assertEquals(enabled, preferences.losslessStreamingEnabledFlow.first())
            assertEquals(expected, preferences.streamingAudioQualityWifiFlow.first())
            assertEquals(expected, preferences.streamingAudioQualityMobileFlow.first())
        }
    }

    @Test
    fun forceHighIsAFloorAndDoesNotOverwriteLossless() {
        for (wifi in StreamingAudioQuality.entries) {
            for (mobile in StreamingAudioQuality.entries) {
                assertEquals(wifi, StreamingAudioQuality.forNetwork(wifi, mobile, false, true))
                assertEquals(mobile, StreamingAudioQuality.forNetwork(wifi, mobile, true, false))
                val expected = if (wifi == LOSSLESS || mobile == LOSSLESS) LOSSLESS else HIGH
                assertEquals(expected, StreamingAudioQuality.forNetwork(wifi, mobile, true, true))
            }
        }
        assertEquals(LOSSLESS, StreamingAudioQuality.fromName("LOSSLESS"))
        assertEquals(AUTO, StreamingAudioQuality.fromName(null))
        assertEquals(SaavnAudioQuality.QUALITY_320, SaavnAudioQuality.fromStreamingQuality(LOSSLESS))
    }

    @Test
    fun currentAudioHasPriorityUntilBufferedOrComplete() {
        assertFalse(hasPlaybackReserve(200, 200, 0))
        assertFalse(hasPlaybackReserve(14_999, 60_000, 190_000))
        assertTrue(hasPlaybackReserve(15_000, 15_000, -1))
        assertTrue(hasPlaybackReserve(1_500, 7_000, 7_000))
    }

    @Test
    fun freshAacDoesNotEnterTheLosslessCache() {
        val url = "https://aac.saavncdn.com/123/audio.mp4"
        LosslessStreamResolver.markUriFresh(url, 60_000L)
        assertTrue(LosslessStreamResolver.isFreshUri(url))
        assertFalse(LosslessStreamResolver.isLosslessUri(url))
    }
}
