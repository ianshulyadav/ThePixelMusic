package com.unshoo.pixelmusic.data.announcement

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MusicInboxTest {
    private val album = MusicUpdate("a", "New record", listOf("Artist A"), "", false, false)

    @Test fun creditsAreExactAndCollaboratorsCount() {
        val song = album.copy(id = "b", song = true, artists = listOf("Other", " ARTIST B "))
        val ranked = rankReleases(listOf(album, song, song), setOf("artist b", "artist"))
        assertEquals(listOf("song:b", "album:a"), ranked.map { it.key })
        assertTrue(ranked.first().personal)
        assertFalse(ranked.last().personal)
    }

    @Test fun coldStartKeepsGeneralReleasesAndRejectsInvalidDestinations() {
        val ranked = rankReleases(listOf(album.copy(id = ""), album, album.copy(song = true)), emptySet())
        assertEquals(listOf("album:a", "song:a"), ranked.map { it.key })
        assertFalse(ranked.any { it.personal })
    }

    @Test fun hidingAnArtistAlsoHidesNewCollaborationsButNotTheOtherArtist() {
        val hidden = setOf("id:abc", "name:artist a")
        assertTrue(album.hiddenBy(hidden))
        assertTrue(album.copy(artists = listOf("Other", "A new name"), artistIds = listOf("x", "abc")).hiddenBy(hidden))
        assertFalse(album.copy(artists = listOf("Other")).hiddenBy(hidden))
        assertFalse(album.copy(artists = listOf("Artist AB")).hiddenBy(hidden))
    }
}
