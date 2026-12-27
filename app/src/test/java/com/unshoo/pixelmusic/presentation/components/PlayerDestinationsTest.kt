package com.unshoo.pixelmusic.presentation.components

import com.unshoo.pixelmusic.data.model.Artist
import com.unshoo.pixelmusic.data.model.ArtistRef
import com.unshoo.pixelmusic.data.model.Song
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlayerDestinationsTest {
    private val song = Song.emptySong()

    @Test fun existingAlbumMetadataAvoidsNetwork() = runBlocking {
        assertEquals("32", song.copy(albumId = 32).playerAlbumRoute { error("unexpected lookup") })
        val remote = song.copy(youtubeId = "video", albumBrowseId = " MPRE123 ", albumId = -42)
        assertEquals("MPRE123", remote.playerAlbumRoute { error("unexpected lookup") })
    }

    @Test fun missingOnlineBrowseIdResolvesFromTrackInsteadOfAlbumHash() = runBlocking {
        val remote = song.copy(id = "youtube_video", albumBrowseId = " ", albumId = -16000000000001)
        assertEquals("MPRE123", remote.playerAlbumRoute { assertEquals("video", it); "MPRE123" })
        assertNull(remote.playerAlbumRoute { null })
        assertNull(remote.playerAlbumRoute { throw java.io.IOException() })
        assertNull(song.playerAlbumRoute { error("unexpected lookup") })
    }

    @Test fun artistSelectionRetainsChannelAndFallsBackToStreamName() {
        val remote = song.copy(youtubeId = "video", artists = listOf(
            ArtistRef(-5, "A", isPrimary = true), ArtistRef(-6, "B", channelId = "UC123"),
        ))
        assertEquals("A", remote.playerArtistRoute())
        assertEquals("UC123", remote.playerArtistRoute(Artist(-6, "B", 0)))
        assertEquals("23", song.copy(artistId = 23, artist = "X").playerArtistRoute())
        assertNull(song.playerArtistRoute())
    }
}
