package com.unshoo.pixelmusic.data.service.player

import com.unshoo.pixelmusic.data.model.Curve
import com.unshoo.pixelmusic.data.model.TransitionMode
import com.unshoo.pixelmusic.data.model.TransitionSettings
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoCrossfadePlannerTest {

    private fun track(
        id: String = "1",
        title: String = "Track",
        artist: String = "Artist",
        album: String = "Album A",
        genre: String? = null,
        trackNumber: Int = 0,
        durationMs: Long = 210_000L,
        isPodcast: Boolean = false,
    ) = AutoTrackMetadata(id, title, artist, album, genre, trackNumber, durationMs, isPodcast)

    @Test
    fun skipsSpokenAndShortTracks() {
        val podcastPlan = AutoCrossfadePlanner.plan(
            track(isPodcast = true),
            track(id = "2"),
        )
        assertEquals(TransitionMode.NONE, podcastPlan.effectiveSettings.mode)
        assertEquals("spoken_content", podcastPlan.reason)

        val genrePodcast = AutoCrossfadePlanner.plan(
            track(genre = "Podcast"),
            track(id = "2"),
        )
        assertEquals(TransitionMode.NONE, genrePodcast.effectiveSettings.mode)

        val shortPlan = AutoCrossfadePlanner.plan(
            track(durationMs = 15_000L),
            track(id = "2", durationMs = 200_000L),
        )
        assertEquals(TransitionMode.NONE, shortPlan.effectiveSettings.mode)
        assertEquals("short_track", shortPlan.reason)
    }

    @Test
    fun keepsConsecutiveRealAlbumTracksGaplessButBlendsPlaceholderAlbums() {
        val albumPlan = AutoCrossfadePlanner.plan(
            track(id = "1", album = "After Hours", trackNumber = 3),
            track(id = "2", album = "After Hours", trackNumber = 4),
        )
        assertEquals(TransitionMode.NONE, albumPlan.effectiveSettings.mode)
        assertEquals("consecutive_album_track", albumPlan.reason)

        // Placeholder streaming albums must not disable crossfade.
        val ytPlan = AutoCrossfadePlanner.plan(
            track(id = "1", album = "YouTube Music", trackNumber = 1),
            track(id = "2", album = "YouTube Music", trackNumber = 2),
        )
        assertEquals(TransitionMode.OVERLAP, ytPlan.effectiveSettings.mode)

        // Non-consecutive tracks on the same album should still crossfade.
        val shuffledAlbum = AutoCrossfadePlanner.plan(
            track(id = "1", album = "After Hours", trackNumber = 2),
            track(id = "2", album = "After Hours", trackNumber = 7),
        )
        assertEquals(TransitionMode.OVERLAP, shuffledAlbum.effectiveSettings.mode)
    }

    @Test
    fun usesShortSmoothBlendForInterludes() {
        val plan = AutoCrossfadePlanner.plan(
            track(id = "1", title = "Midnight (Interlude)", durationMs = 95_000L),
            track(id = "2", title = "Dawn", durationMs = 210_000L),
            analysis = TailHeadAnalysis(incomingLeadingSilenceMs = 600L),
        )
        assertEquals(TransitionMode.OVERLAP, plan.effectiveSettings.mode)
        assertEquals(1_500, plan.effectiveSettings.durationMs)
        assertEquals(Curve.S_CURVE, plan.effectiveSettings.curveIn)
        assertEquals(Curve.S_CURVE, plan.effectiveSettings.curveOut)
        assertEquals(600L, plan.incomingStartPositionMs)
        assertEquals("interlude_transition", plan.reason)
    }

    @Test
    fun scalesDurationByLengthAndGenreMood() {
        val shortTrack = AutoCrossfadePlanner.plan(
            track(durationMs = 70_000L),
            track(id = "2", durationMs = 200_000L),
        )
        assertEquals(2_000, shortTrack.effectiveSettings.durationMs)

        val ambient = AutoCrossfadePlanner.plan(
            track(genre = "Ambient", durationMs = 360_000L),
            track(id = "2", genre = "Electronic", durationMs = 320_000L),
        )
        assertEquals(8_000, ambient.effectiveSettings.durationMs)
        assertEquals(Curve.S_CURVE, ambient.effectiveSettings.curveOut)
        assertEquals(Curve.S_CURVE, ambient.effectiveSettings.curveIn)

        val extendedCapped = AutoCrossfadePlanner.plan(
            track(genre = "Ambient", durationMs = 600_000L),
            track(id = "2", genre = "Chill", durationMs = 600_000L),
            maxDurationMs = 9_000L,
        )
        assertEquals(9_000, extendedCapped.effectiveSettings.durationMs)

        val energetic = AutoCrossfadePlanner.plan(
            track(genre = "Hip-Hop", durationMs = 210_000L),
            track(id = "2", genre = "Rap", durationMs = 200_000L),
        )
        assertEquals(3_500, energetic.effectiveSettings.durationMs)
        assertEquals(Curve.EXP, energetic.effectiveSettings.curveOut)
        assertEquals(Curve.LOG, energetic.effectiveSettings.curveIn)
    }

    @Test
    fun refinesPlanWithSilenceTrimAndAbruptEndingDetection() {
        val trimmed = AutoCrossfadePlanner.plan(
            track(id = "1", durationMs = 200_000L),
            track(id = "2", durationMs = 200_000L),
            analysis = TailHeadAnalysis(
                outgoingTrailingSilenceMs = 2_400L,
                outgoingAbruptEnd = false,
                incomingLeadingSilenceMs = 1_100L,
            ),
        )
        assertEquals(2_400L, trimmed.transitionEndOffsetMs)
        assertEquals(1_100L, trimmed.incomingStartPositionMs)
        assertEquals(3_500, trimmed.effectiveSettings.durationMs)

        val abrupt = AutoCrossfadePlanner.plan(
            track(id = "1", genre = "Rock", durationMs = 200_000L),
            track(id = "2", genre = "Rock", durationMs = 200_000L),
            analysis = TailHeadAnalysis(outgoingAbruptEnd = true),
        )
        assertEquals(5_000, abrupt.effectiveSettings.durationMs)
        assertEquals(Curve.S_CURVE, abrupt.effectiveSettings.curveOut)

        // Sub-threshold noise/pauses are ignored.
        val tinyPause = AutoCrossfadePlanner.plan(
            track(id = "1", durationMs = 200_000L),
            track(id = "2", durationMs = 200_000L),
            analysis = TailHeadAnalysis(outgoingTrailingSilenceMs = 200L, incomingLeadingSilenceMs = 150L),
        )
        assertEquals(0L, tinyPause.transitionEndOffsetMs)
        assertEquals(0L, tinyPause.incomingStartPositionMs)
    }

    @Test
    fun computesLeadingTrailingSilenceAndAbruptEndingFromRmsWindows() {
        // 10 quiet windows (500ms), 1 click spike, 2 quiet windows, then sustained audio.
        val head = floatArrayOf(
            0.002f, 0.003f, 0.001f, 0.004f, 0.002f,
            0.05f, // single-window click ignored
            0.002f, 0.002f,
            0.12f, 0.15f, 0.18f,
        )
        assertEquals(400L, AutoCrossfadePlanner.computeLeadingSilenceMs(head, windowMs = 50L))

        val tailWithSilence = floatArrayOf(0.2f, 0.18f, 0.1f, 0.01f, 0.004f, 0.002f, 0.001f)
        assertEquals(200L, AutoCrossfadePlanner.computeTrailingSilenceMs(tailWithSilence, windowMs = 50L))
        assertFalse(AutoCrossfadePlanner.isAbruptEnding(floatArrayOf(0.2f, 0.05f, 0.03f, 0.02f), windowMs = 50L))

        val allSilent = FloatArray(10) { 0.001f }
        assertEquals(0L, AutoCrossfadePlanner.computeTrailingSilenceMs(allSilent, windowMs = 50L))

        val loudAbrupt = floatArrayOf(0.18f, 0.22f, 0.25f, 0.21f, 0.20f, 0.24f, 0.23f, 0.22f)
        assertTrue(AutoCrossfadePlanner.isAbruptEnding(loudAbrupt, windowMs = 50L))
    }

    @Test
    fun transitionSettingsSerializesAutoModeWithKotlinxJson() {
        assertEquals(TransitionMode.AUTO, TransitionSettings().mode)
        val original = TransitionSettings(
            mode = TransitionMode.AUTO,
            durationMs = 4500,
            curveIn = Curve.LOG,
            curveOut = Curve.EXP,
        )
        val encoded = Json.encodeToString(original)
        val decoded = Json.decodeFromString<TransitionSettings>(encoded)
        assertEquals(original, decoded)
    }
}
