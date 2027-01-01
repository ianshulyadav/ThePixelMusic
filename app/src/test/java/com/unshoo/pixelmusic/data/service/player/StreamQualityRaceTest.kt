package com.unshoo.pixelmusic.data.service.player

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class StreamQualityRaceTest {

    @Test
    fun `fast stream returns immediately without waiting for slow preferred stream`() = runTest {
        val fast = async {
            delay(200L)
            "https://fast.example/audio.mp4"
        }
        val preferred = async {
            delay(6_000L)
            "https://lossless.example/audio.flac"
        }

        val outcome = raceFastAndPreferred(fast, preferred)
        assertEquals(200L, testScheduler.currentTime)
        val withUpgrade = assertInstanceOf(StreamRaceResult.FastWithPendingUpgrade::class.java, outcome)
        assertEquals("https://fast.example/audio.mp4", withUpgrade.fastUrl)
        assertEquals(false, withUpgrade.upgrade.isCompleted)

        advanceTimeBy(6_000L)
        runCurrent()
        assertEquals("https://lossless.example/audio.flac", withUpgrade.upgrade.await())
    }

    @Test
    fun `preferred stream winning first cancels fast lookup`() = runTest {
        var fastCancelled = false
        val fast = async {
            try {
                delay(2_000L)
                "https://fast.example/audio.mp4"
            } catch (e: CancellationException) {
                fastCancelled = true
                throw e
            }
        }
        val preferred = async {
            delay(300L)
            "https://lossless.example/audio.flac"
        }

        val outcome = raceFastAndPreferred(fast, preferred)
        runCurrent()
        assertEquals(300L, testScheduler.currentTime)
        val pref = assertInstanceOf(StreamRaceResult.Preferred::class.java, outcome)
        assertEquals("https://lossless.example/audio.flac", pref.url)
        assertTrue(fastCancelled)
    }

    @Test
    fun `preferred returning null first waits for fast stream`() = runTest {
        val fast = async {
            delay(500L)
            "https://fast.example/audio.mp4"
        }
        val preferred = async {
            delay(100L)
            null
        }

        val outcome = raceFastAndPreferred(fast, preferred)
        assertEquals(500L, testScheduler.currentTime)
        val fastOnly = assertInstanceOf(StreamRaceResult.FastOnly::class.java, outcome)
        assertEquals("https://fast.example/audio.mp4", fastOnly.url)
    }

    @Test
    fun `fast returning null waits for slower preferred stream`() = runTest {
        val fast = async<String?> {
            delay(100L)
            null
        }
        val preferred = async {
            delay(1_200L)
            "https://lossless.example/audio.flac"
        }

        val outcome = raceFastAndPreferred(fast, preferred)
        assertEquals(1_200L, testScheduler.currentTime)
        val pref = assertInstanceOf(StreamRaceResult.Preferred::class.java, outcome)
        assertEquals("https://lossless.example/audio.flac", pref.url)
    }

    @Test
    fun `linear source swap fade sums to rest volume without +3dB swell`() {
        val (outStart, inStart) = sourceSwapFadeGains(0f, 0.8f)
        assertEquals(0.8f, outStart, 1e-5f)
        assertEquals(0f, inStart, 1e-5f)

        val (outMid, inMid) = sourceSwapFadeGains(0.5f, 0.8f)
        assertEquals(0.4f, outMid, 1e-5f)
        assertEquals(0.4f, inMid, 1e-5f)
        assertEquals(0.8f, outMid + inMid, 1e-5f)

        val (outEnd, inEnd) = sourceSwapFadeGains(1f, 0.8f)
        assertEquals(0f, outEnd, 1e-5f)
        assertEquals(0.8f, inEnd, 1e-5f)
    }

    @Test
    fun `source swap fade tapers smoothly as drift widens`() {
        assertEquals(SEAMLESS_SWAP_LOCKED_FADE_MS, sourceSwapFadeDurationMs(0L))
        assertEquals(SEAMLESS_SWAP_LOCKED_FADE_MS, sourceSwapFadeDurationMs(-15L))
        assertEquals(SEAMLESS_SWAP_ALIGNED_FADE_MS, sourceSwapFadeDurationMs(16L))
        assertEquals(SEAMLESS_SWAP_ALIGNED_FADE_MS, sourceSwapFadeDurationMs(-30L))
        assertEquals(SEAMLESS_SWAP_NEAR_ALIGNED_FADE_MS, sourceSwapFadeDurationMs(31L))
        assertEquals(SEAMLESS_SWAP_NEAR_ALIGNED_FADE_MS, sourceSwapFadeDurationMs(-45L))
        assertEquals(SEAMLESS_SWAP_UNALIGNED_FADE_MS, sourceSwapFadeDurationMs(46L))
        assertEquals(SEAMLESS_SWAP_UNALIGNED_FADE_MS, sourceSwapFadeDurationMs(-120L))
    }

    @Test
    fun `auto swap aborts on meaningful duration mismatch and allows unknown durations`() {
        assertEquals(false, shouldAbortAutoSwapForDurationMismatch(-1L, 180_000L))
        assertEquals(false, shouldAbortAutoSwapForDurationMismatch(180_000L, 0L))
        assertEquals(false, shouldAbortAutoSwapForDurationMismatch(180_000L, 181_500L))
        assertTrue(shouldAbortAutoSwapForDurationMismatch(180_000L, 185_000L))
    }

    @Test
    fun `both failing yields FastOnly null`() = runTest {
        val fast = async<String?> {
            delay(100L)
            null
        }
        val preferred = async<String?> {
            delay(200L)
            null
        }

        val outcome = raceFastAndPreferred(fast, preferred)
        val fastOnly = assertInstanceOf(StreamRaceResult.FastOnly::class.java, outcome)
        assertNull(fastOnly.url)
    }

    @Test
    fun upgradeRequiresStableClocksAndEnoughAudioAtPlaybackSpeed() {
        assertEquals(-25L, correctedSourceLeadMs(0, -25))
        assertEquals(15L, correctedSourceLeadMs(-25, 40))
        assertEquals(250L, correctedSourceLeadMs(0, 500))
        assertEquals(490L, correctedSourceLeadMs(0, 490, maxLeadMs = SEAMLESS_SWAP_MAX_LEAD_MS))
        assertEquals(-600L, correctedSourceLeadMs(-200, -400, maxLeadMs = SEAMLESS_SWAP_MAX_LEAD_MS))
        assertEquals(false, sourceClocksAligned(-25, -25))
        assertTrue(sourceClocksAligned(-2, 3))
        assertEquals(false, sourceClocksAligned(12, -12))
        assertEquals(false, sourceClocksAligned(30, 30))
        assertEquals(false, sourceSwapHasBuffer(899, 1f))
        assertEquals(false, sourceSwapHasBuffer(1200, 2f))
        assertTrue(sourceSwapHasBuffer(1800, 2f))
    }

    @Test
    fun slewSpeedFactorNudgesInBothDirectionsAndLocksNearZero() {
        assertEquals(100L, SEAMLESS_SWAP_AUTO_MAX_DRIFT_MS)
        assertEquals(0L, SEAMLESS_SWAP_RENDEZVOUS_LEAD_MS)
        assertEquals(1f, sourceSlewSpeedFactor(0L), 0.0001f)
        assertEquals(1f, sourceSlewSpeedFactor(4L), 0.0001f)
        assertEquals(1f, sourceSlewSpeedFactor(-4L), 0.0001f)
        assertEquals(1.012f, sourceSlewSpeedFactor(10L), 0.0001f)
        assertEquals(0.988f, sourceSlewSpeedFactor(-10L), 0.0001f)
        assertEquals(1.025f, sourceSlewSpeedFactor(25L), 0.0001f)
        assertEquals(0.975f, sourceSlewSpeedFactor(-25L), 0.0001f)
        assertEquals(1.05f, sourceSlewSpeedFactor(80L), 0.0001f)
        assertEquals(0.95f, sourceSlewSpeedFactor(-80L), 0.0001f)
        assertEquals(1.08f, sourceSlewSpeedFactor(150L), 0.0001f)
        assertEquals(0.92f, sourceSlewSpeedFactor(-150L), 0.0001f)
    }

    @Test
    fun skipSourceSlewWhenAlreadyInsideAllowedDriftThreshold() {
        assertTrue(shouldSkipSourceSlew(-10L, SEAMLESS_SWAP_ALIGNED_DRIFT_MS))
        assertTrue(shouldSkipSourceSlew(14L, SEAMLESS_SWAP_ALIGNED_DRIFT_MS))
        assertTrue(shouldSkipSourceSlew(40L, SEAMLESS_SWAP_ALIGNED_DRIFT_MS))
        assertEquals(false, shouldSkipSourceSlew(41L, SEAMLESS_SWAP_ALIGNED_DRIFT_MS))
        assertTrue(shouldSkipSourceSlew(-58L, SEAMLESS_SWAP_AUTO_MAX_DRIFT_MS))
        assertTrue(shouldSkipSourceSlew(23L, SEAMLESS_SWAP_AUTO_MAX_DRIFT_MS))
        assertTrue(shouldSkipSourceSlew(-49L, SEAMLESS_SWAP_AUTO_MAX_DRIFT_MS))
        assertEquals(false, shouldSkipSourceSlew(101L, SEAMLESS_SWAP_AUTO_MAX_DRIFT_MS))
        assertTrue(shouldPauseSyncIncoming(-63L))
        assertTrue(shouldPauseSyncIncoming(-13L))
        assertEquals(false, shouldPauseSyncIncoming(-12L))
        assertEquals(false, shouldPauseSyncIncoming(0L))
        assertEquals(false, shouldPauseSyncIncoming(25L))
        assertEquals(false, shouldPauseSyncIncoming(-500L))
    }

    @Test
    fun pinnedStreamDoesNotHijackExplicitFormatUpgrade() {
        assertTrue(shouldApplyPinnedStream("youtube", "abc12345678#251", "abc12345678#251"))
        assertTrue(shouldApplyPinnedStream("youtube", null, "abc12345678#251"))
        assertTrue(shouldApplyPinnedStream("https", "abc12345678#251", "abc12345678#251"))
        assertEquals(false, shouldApplyPinnedStream("https", "abc12345678#774", "abc12345678#251"))
        assertEquals(false, shouldApplyPinnedStream("https", "abc12345678#saavn", "abc12345678#251"))
    }

    @Test
    fun autoCacheUriDetectionExcludesPermanentDownloads() {
        assertTrue(
            com.unshoo.pixelmusic.data.storage.AutoSongCache.isAutoCachedUri(
                "file:///data/user/0/com.unshoo.pixelmusic.debug/cache/auto_audio/4BrziEPQrOQ.audio"
            )
        )
        assertEquals(
            false,
            com.unshoo.pixelmusic.data.storage.AutoSongCache.isAutoCachedUri(
                "file:///data/user/0/com.unshoo.pixelmusic.debug/files/downloads/audio_files_downloads/4BrziEPQrOQ.opus"
            )
        )
        assertEquals(
            false,
            com.unshoo.pixelmusic.data.storage.AutoSongCache.isAutoCachedUri(
                "file:///data/user/0/com.unshoo.pixelmusic.debug/cache/lossless_cache/4BrziEPQrOQ.flac"
            )
        )
    }

    @Test
    fun swapRendezvousPosScalesWithSpeedAndSkipsTrackEnd() {
        assertEquals(15_500L, computeSwapRendezvousPosMs(10_000L, 180_000L, 1f, SEAMLESS_SWAP_AUTO_PREROLL_MS))
        assertEquals(21_000L, computeSwapRendezvousPosMs(10_000L, 180_000L, 2f, SEAMLESS_SWAP_AUTO_PREROLL_MS))
        assertNull(computeSwapRendezvousPosMs(170_000L, 180_000L, 1f, SEAMLESS_SWAP_AUTO_PREROLL_MS))
        assertEquals(13_500L, computeSwapRendezvousPosMs(10_000L, 0L, 1f, SEAMLESS_SWAP_MANUAL_PREROLL_MS))
    }

    @Test
    fun fadeIsMonotonicAndPreservesDuckedVolume() {
        var previous = 0f
        for (step in 0..100) {
            val (outgoing, incoming) = sourceSwapFadeGains(step / 100f, 0.2f)
            assertTrue(incoming >= previous)
            assertEquals(0.2f, outgoing + incoming, 0.00001f)
            previous = incoming
        }
    }
}
