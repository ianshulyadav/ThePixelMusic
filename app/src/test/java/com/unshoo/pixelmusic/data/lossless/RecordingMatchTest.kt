package com.unshoo.pixelmusic.data.lossless

import com.unshoo.pixelmusic.data.addons.AddonTrackCandidate
import com.unshoo.pixelmusic.data.addons.AddonTrackMatcher
import com.unshoo.pixelmusic.data.lossless.audiosource.TitleMatch
import com.unshoo.pixelmusic.data.remote.saavn.SaavnAlbum
import com.unshoo.pixelmusic.data.remote.saavn.SaavnArtistItem
import com.unshoo.pixelmusic.data.remote.saavn.SaavnArtists
import com.unshoo.pixelmusic.data.remote.saavn.SaavnService
import com.unshoo.pixelmusic.data.remote.saavn.SaavnSong
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class RecordingMatchTest {
    private val lead = "Sidhu Moose Wala"
    private val song = AddonTrackCandidate(
        "studio", "0008", listOf(lead, "Jenny Johal", "The Kidd"), "Moose Print", 180_000L,
    )

    private fun force(vararg candidates: AddonTrackCandidate) = AddonTrackMatcher.rankCandidates(
        song.title, song.artists, song.album, song.durationMs, null, candidates.toList(), strictMatch = true,
    )

    @Test
    fun forcedProviderDoesNotTrustSearchOrderOrSharedCredits() {
        val hits = force(
            song.copy(id = "other", title = "0009"),
            song.copy(id = "cover", artists = listOf("Someone Else", lead)),
            song.copy(id = "guest", artists = listOf("The Kidd")),
            song.copy(id = "edit", durationMs = 155_000),
            song.copy(id = "wrong", title = "0008 (Remix)"),
            song.copy(title = "0008 (Official Music Video)"),
        )
        assertEquals("studio", hits.single().candidate.id)
        assertTrue(force(song.copy(artists = emptyList()), song.copy(durationMs = null)).isEmpty())
    }

    @Test
    fun forcedProviderRequiresNinetyPercentOfEachCompleteField() {
        fun match(title: String, artist: String = lead) = TitleMatch.recording(
            "Never Fold", listOf(lead), null, 180_000, title, artist, null, 181_000,
        )
        assertTrue(match("Never Fuld").accepted)
        assertFalse(match("Never Falds").accepted)
        assertFalse(match("Never Fold - Another Song").accepted)
        assertFalse(match("Never Fold", "Sidhu").accepted)
        assertFalse(match("Never Fold feat. Artist (Live)").accepted)
        assertTrue(match("Never Fold", "$lead - Topic").accepted)
    }

    @Test
    fun pinCannotBypassVersionOrConflictingRecordingIds() {
        val candidates = listOf(song.copy(isrc = "USQX91300109"), song.copy(title = "0008 (Live)", isrc = "USQX91300108"))
        assertTrue(AddonTrackMatcher.rankCandidates(
            song.title, song.artists, null, song.durationMs, "USQX91300108", candidates, strictMatch = true,
        ).isEmpty())
    }

    @Test
    fun keepsIndicVowelsAndToleratesLatinAccentDifferences() {
        fun matches(title: String, candidate: String) = TitleMatch.recording(
            title, listOf("Beyonc\u00e9"), null, 180_000,
            candidate, "Beyonce", null, 180_000, saavn = true,
        ).accepted
        assertTrue(matches("\u0a26\u0a3f\u0a32", "\u0a26\u0a3f\u0a32"))
        assertFalse(matches("\u0a26\u0a3f\u0a32", "\u0a26\u0a47\u0a32"))
        assertFalse(matches("\u0926\u093f\u0932", "\u0926\u0947\u0932"))
    }

    private val original = SaavnSong(
        id = "right", name = "Never Fold", duration = 181,
        artists = SaavnArtists(primary = listOf(SaavnArtistItem(name = lead))),
        album = SaavnAlbum(name = "No Name"),
    )

    private fun select(vararg options: SaavnSong) = SaavnService.selectRecording(
        options.toList(), original.name, listOf(lead), "No Name", 181, false,
    )

    @Test
    fun saavnRejectsWrongVersionsDurationsAndNonPrimaryCredits() {
        val wrong = original.copy(artists = SaavnArtists(
            primary = listOf(SaavnArtistItem(name = "Other Singer")), all = original.artists.primary,
        ))
        assertNull(select(wrong, original.copy(duration = null), original.copy(duration = 185),
            original.copy(name = "Never Fold (Acoustic)"), original.copy(name = "Never Fuld"),
            original.copy(isProOnly = true), original.copy(artists = SaavnArtists())))
    }

    @Test
    fun saavnRanksTheClosestRecordingBeforeAlbumTieBreaks() {
        val other = original.copy(id = "another", album = SaavnAlbum(name = "Compilation"))
        assertEquals("right", select(other, original)?.id)
        assertEquals("another", select(original.copy(duration = 184), other)?.id)
    }
}
