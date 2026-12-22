package com.unshoo.pixelmusic.presentation.components

import com.unshoo.pixelmusic.data.model.Song
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class MixCoverSongsTest {
    private fun song(id: String, cover: String?) = Song(
        id = id, title = id, artist = "Artist", artistId = 1L,
        album = "Album", albumId = 2L, path = "", contentUriString = "content://songs/$id",
        albumArtUriString = cover, duration = 180000L, mimeType = null, bitrate = null, sampleRate = null
    )

    @Test
    fun emptyAndSmallMixesNeverDuplicateTracks() {
        val single = song("one", null)
        assertEquals(emptyList<Song>(), mixCoverSongs(emptyList()))
        assertEquals(listOf(single), mixCoverSongs(listOf(single, single)))
    }

    @Test
    fun distinctCoversComeBeforeSharedAndMissingArtwork() {
        val songs = listOf(
            song("a", null), song("b", "red"), song("c", "red"), song("d", "blue"),
            song("e", " "), song("d", "green"), song("f", "green")
        )
        assertEquals(listOf("b", "d", "f", "c", "a", "e"), mixCoverSongs(songs).map { it.id })
    }

    @Test
    fun previewsAreLimitedToSixWithoutChangingPlaybackOrder() {
        val songs = listOf(song("missing", null)) + (1..10).map { song("$it", "art-$it") }
        assertEquals(songs.subList(1, 7), mixCoverSongs(songs))
        assertEquals("missing", songs.first().id)
    }
}
