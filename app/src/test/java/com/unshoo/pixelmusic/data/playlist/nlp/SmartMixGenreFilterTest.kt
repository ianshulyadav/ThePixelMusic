package com.unshoo.pixelmusic.data.playlist.nlp

import com.unshoo.pixelmusic.data.DailyMixManager.SongEngagementStats
import com.unshoo.pixelmusic.data.model.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartMixGenreFilterTest {

    private fun song(id: String, title: String, artist: String, genre: String?) = Song(
        id = id,
        title = title,
        artist = artist,
        artistId = id.hashCode().toLong(),
        album = title,
        albumId = id.hashCode().toLong(),
        path = "",
        contentUriString = "youtube://$id",
        albumArtUriString = null,
        duration = 200_000L,
        genre = genre,
        mimeType = "audio/mpeg",
        bitrate = 320,
        sampleRate = 44100,
    )

    @Test
    fun punjabiSearchExcludesHaryanviBollywoodAndGenericIndianGenres() {
        val library = listOf(
            song("p1", "295", "Sidhu Moose Wala", "Punjabi Pop"),
            song("p2", "Main Tainu Yaad Aawanga", "Surinder Kaur", "Punjabi Folk"),
            song("p3", "Brown Munde", "AP Dhillon", "Punjabi Rap"),
            song("h1", "Jaat", "Khasa Aala Chahar", "Haryanvi"),
            song("h2", "Badnam Gaam", "Amanraj Gill", "Indian Pop"),
            song("h3", "My Definition", "Billa Sonipat Ala", "Regional Indian"),
            song("b1", "Befikra", "Meet Bros", "Bollywood"),
            song("i1", "Ishq", "Faheem Abdullah", "Indian"),
            song("w1", "Global Track", "Unknown Act", "Worldwide"),
        )
        val index = LibraryIndex.build(library)
        val ids = PlaylistIntentEngine.generate(
            query = "Punjabi",
            minLength = 25,
            maxLength = 25,
            index = index,
            engagements = emptyMap(),
            context = MixContext(nowMs = 1_700_000_000_000L),
        ).toSet()

        assertEquals(setOf("p1", "p2", "p3"), ids)
    }

    @Test
    fun punjabiSearchHidesUnrequestedAcousticAndInstrumentalUnlessRecentlyPlayed() {
        val now = 1_700_000_000_000L
        val library = listOf(
            song("normal", "So High", "Sidhu Moose Wala", "Punjabi Pop"),
            song("inst", "So High (Instrumental)", "Sidhu Moose Wala", "Punjabi Pop"),
            song("acou", "Lover (Acoustic)", "Diljit Dosanjh", "Punjabi Pop"),
        )
        val index = LibraryIndex.build(library)

        val defaultIds = PlaylistIntentEngine.generate(
            query = "Punjabi",
            minLength = 25,
            maxLength = 25,
            index = index,
            engagements = emptyMap(),
            context = MixContext(nowMs = now),
        ).toSet()
        assertEquals(setOf("normal"), defaultIds)

        val recentEngagements = mapOf(
            "acou" to SongEngagementStats(playCount = 2, totalPlayDurationMs = 400_000L, lastPlayedTimestamp = now - 86_400_000L),
        )
        val withRecentIds = PlaylistIntentEngine.generate(
            query = "Punjabi",
            minLength = 25,
            maxLength = 25,
            index = index,
            engagements = recentEngagements,
            context = MixContext(nowMs = now),
        ).toSet()
        assertTrue("acou" in withRecentIds)
        assertFalse("inst" in withRecentIds)

        val explicitIds = PlaylistIntentEngine.generate(
            query = "Punjabi instrumental",
            minLength = 25,
            maxLength = 25,
            index = index,
            engagements = emptyMap(),
            context = MixContext(nowMs = now),
        ).toSet()
        assertTrue("inst" in explicitIds)
    }

    @Test
    fun loveMatchesRomanticMoodInsteadOfTitleKeyword() {
        val library = listOf(
            song("kol", "Why This Kolaveri Di? (The Soup of Love)", "Dhanush", "Tamil"),
            song("sick", "Love Sick", "Sidhu Moose Wala", "Punjabi Pop"),
            song("ghazal", "Chupke Chupke", "Ghulam Ali", "Ghazal"),
            song("rnb", "Best Part", "Daniel Caesar", "R&B"),
        )
        val index = LibraryIndex.build(library)
        val ids = PlaylistIntentEngine.generate(
            query = "love",
            minLength = 25,
            maxLength = 25,
            index = index,
            engagements = emptyMap(),
            context = MixContext(nowMs = 1_700_000_000_000L),
        ).toSet()
        assertEquals(setOf("ghazal", "rnb"), ids)
    }

    @Test
    fun studyExcludesAggressiveAndBhajanAndUntaggedSongsAtSimilarBpm() {
        val library = listOf(
            song("sidhu", "Sidhu Son", "Sidhu Moose Wala", "Punjabi Pop"),
            song("bhajan", "Parvati Boli Shankar Se", "Hansraj Raghuwanshi", "Bhajan"),
            song("unknown", "Untagged Track", "Unknown", null),
            song("lofi", "Rainy Desk", "Study Beats", "Lo-fi"),
            song("ambient", "Quiet Hours", "Drift", "Ambient"),
        )
        val index = LibraryIndex.build(library)
        val ids = PlaylistIntentEngine.generate(
            query = "Music to study",
            minLength = 25,
            maxLength = 25,
            index = index,
            engagements = emptyMap(),
            bpmBySongId = mapOf("unknown" to 85f, "sidhu" to 85f),
            context = MixContext(nowMs = 1_700_000_000_000L),
        ).toSet()
        assertEquals(setOf("lofi", "ambient"), ids)
    }
}
