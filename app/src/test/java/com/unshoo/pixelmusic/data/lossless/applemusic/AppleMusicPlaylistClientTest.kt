package com.unshoo.pixelmusic.data.lossless.applemusic

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AppleMusicPlaylistClientTest {

    @Test
    fun extractsPublicCatalogPlaylistReferencesAndRejectsPrivateLibraryLinks() {
        val catalog = AppleMusicPlaylistClient.extractPlaylistReference(
            "https://music.apple.com/in/playlist/late-night-mix/pl.u-aB12cd34EF?l=en"
        )
        assertEquals("in", catalog?.storefront)
        assertEquals("pl.u-aB12cd34EF", catalog?.playlistId)

        val bareCatalog = AppleMusicPlaylistClient.extractPlaylistReference("pl.u-XYZ987")
        assertNull(bareCatalog?.storefront)
        assertEquals("pl.u-XYZ987", bareCatalog?.playlistId)

        assertNull(AppleMusicPlaylistClient.extractPlaylistReference("https://music.apple.com/library/playlist/p.AbCdEf12345"))
        assertNull(AppleMusicPlaylistClient.extractPlaylistReference("p.XYZ987"))
        assertNull(AppleMusicPlaylistClient.extractPlaylistReference("https://open.spotify.com/playlist/123"))
        assertNull(AppleMusicPlaylistClient.extractPlaylistReference(""))
    }

    @Test
    fun parsesPlaylistMetadataTracksAndSafePagination() {
        val json = JSONObject(
            """
            {
              "data": [{
                "id": "pl.u-ABC",
                "attributes": {
                  "name": "Drive Vibes",
                  "artwork": { "url": "https://is1-ssl.mzstatic.com/image/thumb/{w}x{h}bb.jpg" }
                },
                "relationships": {
                  "tracks": {
                    "meta": { "total": 2 },
                    "next": "/v1/catalog/in/playlists/pl.u-ABC/tracks?offset=1",
                    "data": [
                      {
                        "type": "songs",
                        "attributes": { "name": "Chosen", "artistName": "Sidhu Moose Wala", "durationInMillis": 264000 }
                      },
                      {
                        "type": "episodes",
                        "attributes": { "name": "Skip Me", "artistName": "Podcast", "durationInMillis": 900000 }
                      }
                    ]
                  }
                }
              }]
            }
            """.trimIndent()
        )
        val parsed = AppleMusicPlaylistClient.parsePlaylistResponse("pl.u-ABC", json)
        assertEquals("Drive Vibes", parsed.title)
        assertEquals("https://is1-ssl.mzstatic.com/image/thumb/600x600bb.jpg", parsed.coverUrl)
        assertEquals(1, parsed.tracks.size)
        assertEquals("Chosen", parsed.tracks[0].title)
        assertEquals("Sidhu Moose Wala", parsed.tracks[0].artist)
        assertEquals(264000L, parsed.tracks[0].durationMs)
        assertEquals("/v1/catalog/in/playlists/pl.u-ABC/tracks?offset=1", parsed.nextPath)
        assertNull(AppleMusicPlaylistClient.safeNextPath("https://evil.example/v1/steal"))
    }
}
