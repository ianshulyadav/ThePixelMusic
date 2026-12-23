package com.unshoo.pixelmusic.data.remote.youtube

import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Timeline
import androidx.media3.exoplayer.LoadControl
import androidx.media3.exoplayer.analytics.PlayerId
import androidx.media3.exoplayer.source.MediaSource
import com.unshoo.pixelmusic.data.service.player.PlaybackLoadControl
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
import com.unshoo.pixelmusic.data.preferences.PlayerStreamClient
import com.unshoo.pixelmusic.data.remote.saavn.SaavnAudioQuality
import com.unshoo.pixelmusic.data.service.player.PlaybackBuffer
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
        assertEquals(PlayerStreamClient.INNERTUBE_X_AUTO, preferences.playerStreamClientFlow.first())
    }

    @Test
    fun existingPlaybackClientChoicesArePreserved() = runTest {
        val store = mockk<DataStore<Preferences>>()
        val key = stringPreferencesKey("player_stream_client")
        for (client in PlayerStreamClient.entries) {
            every { store.data } returns flowOf(preferencesOf(key to client.name))
            assertEquals(client, UserPreferencesRepository(store, Json).playerStreamClientFlow.first())
        }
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
        assertFalse(hasPlaybackReserve(19_999, 60_000, 190_000))
        assertTrue(hasPlaybackReserve(20_000, 20_000, -1))
        assertTrue(hasPlaybackReserve(1_500, 7_000, 7_000))
    }

    @Test
    fun playerStartsBeforeTheRefillTargetAndSuspendsPreloadingWhenReserveDrops() {
        val id = PlayerId.UNSET
        val period = MediaSource.MediaPeriodId("track")
        val timeline = mockk<Timeline>()
        every { timeline.getPeriodByUid("track", any()) } returns Timeline.Period()
        every { timeline.getWindow(0, any()) } returns Timeline.Window().apply { mediaItem = MediaItem.EMPTY }
        var allowed = true
        var mono = false
        val control = PlaybackLoadControl(preloadAllowed = { allowed }, canStartEarly = { mono })
        fun params(ms: Long, rebuffer: Boolean = false) = LoadControl.Parameters(
            id, timeline, period, 0L, ms * 1000L, 1f, true, rebuffer, C.TIME_UNSET, C.TIME_UNSET,
        )
        control.onPrepared(id)
        try {
            // Media3 keeps its previous loading state between the low and high watermarks.
            assertTrue(control.shouldContinueLoading(params(0)))
            assertFalse(control.shouldStartPlayback(params(1_500)))
            assertTrue(control.shouldStartPlayback(params(2_500)))
            mono = true
            assertFalse(control.shouldStartPlayback(params(1_249)))
            assertTrue(control.shouldStartPlayback(params(1_250)))
            assertTrue(control.shouldContinueLoading(params(1_250)))
            assertFalse(control.shouldStartPlayback(params(3_000, rebuffer = true)))
            assertTrue(control.shouldStartPlayback(params(5_000, rebuffer = true)))
            assertTrue(control.shouldContinueLoading(params(30_000)))
            assertTrue(control.shouldContinuePreloading(id, timeline, period, 0))
            allowed = false
            assertFalse(control.shouldContinuePreloading(id, timeline, period, 0))
            allowed = true
            assertFalse(control.shouldContinueLoading(params(90_000)))
            assertFalse(control.shouldContinueLoading(params(21_000)))
            assertTrue(control.shouldContinueLoading(params(19_999)))
            assertFalse(control.shouldContinuePreloading(id, timeline, period, 0))
        } finally {
            control.onReleased(id)
        }
    }

    @Test
    fun nextAudioOnlyLoadsWithHeadroomAndEnoughMemory() {
        val mib = 1024 * 1024
        assertEquals(8 * mib, PlaybackBuffer.budgetBytes(64L * mib))
        assertEquals(16 * mib, PlaybackBuffer.budgetBytes(192L * mib))
        assertEquals(32 * mib, PlaybackBuffer.budgetBytes(1024L * mib))
        assertTrue(PlaybackBuffer.NEXT_US in 15_000_000L..20_000_000L)
        assertFalse(PlaybackBuffer.canPreload(4 * mib, 16 * mib, true, 20_000_000L))
        assertTrue(PlaybackBuffer.canPreload(4 * mib, 16 * mib, true, 30_000_000L))
        assertTrue(PlaybackBuffer.canPreload(4 * mib, 16 * mib, false, 20_000_000L))
        assertFalse(PlaybackBuffer.canPreload(15 * mib, 16 * mib, false, 50_000_000L))
    }

    @Test
    fun freshAacDoesNotEnterTheLosslessCache() {
        val url = "https://aac.saavncdn.com/123/audio.mp4"
        LosslessStreamResolver.markUriFresh(url, 60_000L)
        assertTrue(LosslessStreamResolver.isFreshUri(url))
        assertFalse(LosslessStreamResolver.isLosslessUri(url))
    }
}
