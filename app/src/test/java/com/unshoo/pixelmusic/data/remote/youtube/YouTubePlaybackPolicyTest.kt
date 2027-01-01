package com.unshoo.pixelmusic.data.remote.youtube

import com.unshoo.pixelmusic.data.preferences.StreamingAudioQuality
import com.unshoo.pixelmusic.data.remote.youtube.YouTubePlaybackPolicy.Mode
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import unshoo.ianshulyadav.pixelmusic.innertube.PlaybackAuthState
import unshoo.ianshulyadav.pixelmusic.innertube.models.response.PlayerResponse
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class YouTubePlaybackPolicyTest {
    private val policy = YouTubePlaybackPolicy
    private val account = PlaybackAuthState(cookie = "SAPISID=test", dataSyncId = "channel")
    private val json = Json { explicitNulls = false }

    @Test
    fun earlyStartRequiresSupportedAudioAndStableUnmeteredBandwidth() {
        val url = "https://rr1.googlevideo.com/videoplayback?itag=774&expire=123"
        assertTrue(policy.canStartEarly(url, false, false, 3500))
        assertTrue(policy.canStartEarly(url.replace("774", "141"), false, false, 5000))
        assertFalse(policy.canStartEarly(url, true, false, 6000))
        assertFalse(policy.canStartEarly(url, false, true, 6000))
        assertFalse(policy.canStartEarly(url, false, false, 3499))
        for (itag in listOf("251", "140")) {
            val standard = url.replace("774", itag)
            assertTrue(policy.canStartEarly(standard, false, false, 3500))
            assertFalse(policy.canStartEarly(standard, false, true, 6000))
            assertFalse(policy.canStartEarly(standard, true, false, 6000))
            assertFalse(policy.canStartEarly(standard, false, false, 3499))
            assertFalse(policy.isPremiumUrl(standard))
        }
        assertFalse(policy.canStartEarly(url.replace("774", "250"), false, false, 6000))
        assertFalse(policy.canStartEarly(null, false, false, 6000))
    }

    @Test
    fun onlyUncappedSignedInHighAndAutoTryMusic() {
        for (quality in StreamingAudioQuality.entries) {
            val expected = when (quality) {
                StreamingAudioQuality.HIGH, StreamingAudioQuality.LOSSLESS -> Mode.HIGH
                StreamingAudioQuality.AUTO -> Mode.AUTO
                else -> Mode.STANDARD
            }
            assertEquals(expected, policy.mode(quality, 0, false, account))
            assertEquals(Mode.STANDARD, policy.mode(quality, 0, false, PlaybackAuthState.EMPTY))
            assertEquals(Mode.STANDARD, policy.mode(quality, 0, false, account.copy(cookie = "SAPISID=")))
            assertEquals(Mode.STANDARD, policy.mode(quality, 64, true, account))
            assertEquals(Mode.STANDARD, policy.mode(quality, 128, false, account))
            assertEquals(Mode.STANDARD, policy.mode(quality, 0, true, account))
        }
        // The player can send the login cookie even if a channel id was not supplied.
        assertEquals(Mode.HIGH, policy.mode(StreamingAudioQuality.HIGH, 0, false,
            PlaybackAuthState(cookie = "__Secure-3PAPISID=test")))
        assertEquals(Mode.STANDARD, policy.mode(null, 0, false, account))
        // Inactive or expired Premium skips Music probing and falls straight to standard YT Music.
        assertEquals(Mode.STANDARD, policy.mode(StreamingAudioQuality.HIGH, 0, false, account, usePremium = false))
        assertEquals(Mode.STANDARD, policy.mode(StreamingAudioQuality.AUTO, 0, false, account, usePremium = false))
        assertTrue(policy.isPremiumItag(YouTubePlaybackPolicy.OPUS_HIGH))
        assertTrue(policy.isPremiumItag(YouTubePlaybackPolicy.AAC_HIGH))
        assertFalse(policy.isPremiumItag(251))
        assertTrue(policy.isPremiumUrl("https://rr1.googlevideo.com/videoplayback?itag=774&expire=123"))
        assertTrue(policy.isPremiumUrl("https://rr1.googlevideo.com/videoplayback?itag=141&expire=123"))
        assertFalse(policy.isPremiumUrl("https://rr1.googlevideo.com/videoplayback?itag=251&expire=123"))
    }

    @Test
    fun sessionRefreshIsDistinctFromAccountChange() {
        assertTrue(account.sameAccountAs(account.copy(visitorData = "new")))
        assertFalse(account.sameAccountAs(account.copy(dataSyncId = "different")))
        assertFalse(account.sameAccountAs(account.copy(cookie = "SAPISID=changed")))
        assertFalse(account.sameAccountAs(PlaybackAuthState.EMPTY))
    }

    @Test
    fun musicPrefersHighOpusThenHighAacBeforeStandardEvenWithCipheredVbr() {
        val stream = json.decodeFromString<PlayerResponse.StreamingData>(
            """
            {"adaptiveFormats":[
              {"itag":251,"mimeType":"audio/webm; codecs=\"opus\"","bitrate":163000,"quality":"tiny","url":"https://cdn/standard"},
              {"itag":141,"mimeType":"audio/mp4; codecs=\"mp4a.40.2\"","bitrate":280000,"quality":"tiny","url":"https://cdn/aac"},
              {"itag":774,"mimeType":"audio/webm; codecs=\"opus\"","bitrate":278746,"averageBitrate":255840,"quality":"tiny","signatureCipher":"fixture"},
              {"itag":140,"mimeType":"audio/mp4","bitrate":128000,"quality":"tiny","url":"https://cdn/normal"},
              {"itag":137,"mimeType":"video/mp4","bitrate":2800000,"quality":"hd1080","url":"https://cdn/video"},
              {"itag":774,"mimeType":"audio/webm","bitrate":300000,"quality":"tiny","url":""}
            ]}
            """.trimIndent()
        )
        val ranked = policy.musicCandidates(stream.adaptiveFormats)
        assertEquals(listOf(774, 141, 251, 140), ranked.map { it.itag })
        assertEquals(255840, ranked.first().averageBitrate)
        assertEquals(141, policy.musicCandidates(ranked.filterNot { it.itag == 774 }).first().itag)
        assertEquals(251, policy.musicCandidates(ranked.filter { it.itag in listOf(140, 251) }).first().itag)
        assertTrue(policy.musicCandidates(emptyList()).isEmpty())
        assertEquals(256000, policy.highFormat("774")?.first)
        assertTrue(policy.highFormat("141")!!.second.contains("mp4a"))
        assertNull(policy.highFormat("251"))
    }

    @Test
    fun highStartsWithOneRequestWhenMusicIsFast() = runTest {
        var directCalls = 0
        val winner = policy.resolve(Mode.HIGH,
            music = { delay(120); 774 },
            direct = { directCalls++; 251 },
        )
        assertEquals(774, winner)
        assertEquals(120L, testScheduler.currentTime)
        assertEquals(0, directCalls)
    }

    @Test
    fun highKeepsMusicWhenGuestFinishesFirst() = runTest {
        var guestReady = false
        val winner = policy.resolve(Mode.HIGH,
            music = { delay(1_900); 774 },
            direct = { delay(80); guestReady = true; 251 },
        )
        assertTrue(guestReady)
        assertEquals(774, winner)
        assertEquals(1_900L, testScheduler.currentTime)
    }

    @Test
    fun highLimitsWaitingForMusicAndUsesAlreadyReadyGuest() = runTest {
        val winner = policy.resolve(Mode.HIGH,
            music = { awaitCancellation() },
            direct = { delay(100); 251 },
        )
        assertEquals(251, winner)
        assertEquals(
            YouTubePlaybackPolicy.HIGH_HEAD_START_MS + 100L + YouTubePlaybackPolicy.READY_FALLBACK_GRACE_MS,
            testScheduler.currentTime,
        )
    }

    @Test
    fun failedGuestDoesNotCutOffSlowMusic() = runTest {
        val winner = policy.resolve(Mode.HIGH,
            music = { delay(3_000L); 774 },
            direct = { delay(50L); null },
        )
        assertEquals(774, winner)
        assertEquals(3_000L, testScheduler.currentTime)
    }

    @Test
    fun emergencyAudioNeverFillsHigherQualitySlots() {
        assertEquals(listOf("vid_low", "vid_low"), policy.cacheKeys("vid", "vid_low", low = true, fallback = false))
        assertEquals(listOf("vid_low"), policy.cacheKeys("vid", "vid_high", low = false, fallback = true))
        assertEquals(listOf("vid_low"), policy.cacheKeys("vid", "vid_q128", low = false, fallback = true))
        assertEquals(listOf("vid_high"), policy.cacheKeys("vid", "vid_high", low = false, fallback = false))
        assertEquals(listOf("vid_q128"), policy.cacheKeys("vid", "vid_q128", low = false, fallback = false))
    }

    @Test
    fun fallbackUsesNominalKbpsAcrossCodecsAndIgnoresUnknownRates() {
        data class Stream(val id: String, val kbps: Int)
        val streams = listOf(
            Stream("opus_unknown", 0),
            Stream("opus_134", 134), // within 5% VBR tolerance of 128 kbps (134 <= 134)
            Stream("m4a_128", 128),
            Stream("opus_160", 160),
            Stream("m4a_64", 64),
        )
        assertEquals("m4a_64", policy.selectFallback(streams, low = true, ceilingKbps = 0) { it.kbps }?.id)
        assertEquals("opus_160", policy.selectFallback(streams, low = false, ceilingKbps = 0) { it.kbps }?.id)
        assertEquals("opus_134", policy.selectFallback(streams, low = false, ceilingKbps = 128) { it.kbps }?.id)
        assertEquals("m4a_64", policy.selectFallback(streams, low = false, ceilingKbps = 48) { it.kbps }?.id)
        assertEquals(
            "first_unknown",
            policy.selectFallback(listOf(Stream("first_unknown", 0), Stream("second_unknown", -1)), low = false, ceilingKbps = 128) { it.kbps }?.id,
        )
    }

    @Test
    fun musicHealthPausesAfterConsecutiveFailuresAndRecovers() {
        var now = 1_000L
        val health = YouTubePlaybackPolicy.MusicHealth(
            failureThreshold = 3,
            pauseDurationMs = 20_000L,
            nowMs = { now },
        )
        assertTrue(health.shouldPreferMusic())
        health.recordFailure()
        health.recordFailure()
        assertTrue(health.shouldPreferMusic())
        health.recordSuccess()
        health.recordFailure()
        health.recordFailure()
        assertTrue(health.shouldPreferMusic())
        health.recordFailure()
        assertFalse(health.shouldPreferMusic())
        now += 19_999L
        assertFalse(health.shouldPreferMusic())
        now += 1L
        assertTrue(health.shouldPreferMusic())
        health.recordFailure()
        health.recordFailure()
        health.recordFailure()
        assertFalse(health.shouldPreferMusic())
        health.reset()
        assertTrue(health.shouldPreferMusic())
    }

    @Test
    fun highWaitsFullHeadStartBeforeLaunchingFallback() = runTest {
        var directStartedAt = -1L
        val winner = policy.resolve(Mode.HIGH,
            music = { delay(1_200L); 774 },
            direct = { directStartedAt = testScheduler.currentTime; 251 },
        )
        assertEquals(774, winner)
        assertEquals(-1L, directStartedAt)
        val slower = policy.resolve(Mode.HIGH,
            music = { delay(1_700L); 774 },
            direct = { directStartedAt = testScheduler.currentTime; 251 },
        )
        assertEquals(774, slower)
        assertEquals(1_200L + YouTubePlaybackPolicy.HIGH_HEAD_START_MS, directStartedAt)
    }

    @Test
    fun authNormalizationKeepsDelegatedIdAndNeverFakesPoTokens() {
        val brand = PlaybackAuthState(
            cookie = "SAPISID=test",
            dataSyncId = "delegated123||user456",
        ).normalized()
        assertEquals("delegated123", brand.dataSyncId)
        val trailing = PlaybackAuthState(
            cookie = "SAPISID=test",
            dataSyncId = "onlyUser||",
        ).normalized()
        assertEquals("onlyUser", trailing.dataSyncId)
        assertNull(brand.resolvePlayerPoToken(unshoo.ianshulyadav.pixelmusic.innertube.models.YouTubeClient.WEB_REMIX))
        assertNull(brand.resolveGvsPoToken(unshoo.ianshulyadav.pixelmusic.innertube.models.YouTubeClient.WEB_REMIX))
    }

    @Test
    fun autoAcceptsEitherWinnerAndCancelsTheOtherRequest() = runTest {
        var cancelled = false
        val first = policy.resolve(Mode.AUTO,
            music = { try { awaitCancellation() } finally { cancelled = true } },
            direct = { delay(75); 251 },
        )
        assertTrue(cancelled)
        assertEquals(251, first)
        assertEquals(75L, testScheduler.currentTime)
        val second = policy.resolve(Mode.AUTO,
            music = { delay(45); 774 },
            direct = { awaitCancellation() },
        )
        assertEquals(774, second)
        assertEquals(120L, testScheduler.currentTime)
    }

    @Test
    fun failuresDoNotWinAndMissingFormatsDoNotWaitForHeadStart() = runTest {
        assertEquals(251, policy.resolve(Mode.HIGH,
            music = { null },
            direct = { delay(10); 251 },
        ))
        assertEquals(10L, testScheduler.currentTime)
        assertEquals(141, policy.resolve(Mode.AUTO,
            music = { delay(120); 141 },
            direct = { throw IOException("unavailable") },
        ))
        assertNull(policy.resolve<Int>(Mode.HIGH, music = { throw IOException() }, direct = { null }))
        assertEquals(130L, testScheduler.currentTime)
    }

    @Test
    fun guestAndDataSaverNeverStartAccountWork() = runTest {
        assertEquals(249, policy.resolve(Mode.STANDARD, music = { error("unexpected account call") }, direct = { 249 }))
    }

    @Test
    fun cancellingPlaybackCancelsBothLookups() = runTest {
        var stopped = 0
        val resolve = async {
            policy.resolve<Int>(Mode.AUTO,
                music = { try { awaitCancellation() } finally { stopped++ } },
                direct = { try { awaitCancellation() } finally { stopped++ } },
            )
        }
        runCurrent()
        resolve.cancelAndJoin()
        assertEquals(2, stopped)
    }

    @Test
    fun refusedProfileOnlyAffectsTheMatchingTrackAndSurvivesUrlInvalidation() {
        val id = "refusedTest"
        try {
            YoutubeHelper.noteRefusedMusicStream(id, "https://rr1.googlevideo.com/video?c=ANDROID_VR&itag=251")
            assertFalse(YoutubeHelper.isMusicStreamRefused(id))
            YoutubeHelper.noteRefusedMusicStream(id, "https://rr1.googlevideo.com/video?c=WEB_REMIX&itag=774")
            YoutubeHelper.invalidateStreamCache(id)
            assertTrue(YoutubeHelper.isMusicStreamRefused(id))
            assertFalse(YoutubeHelper.isMusicStreamRefused("unrelated"))
        } finally {
            YoutubeHelper.clearStreamCache()
        }
        assertFalse(YoutubeHelper.isMusicStreamRefused(id))
    }
}
