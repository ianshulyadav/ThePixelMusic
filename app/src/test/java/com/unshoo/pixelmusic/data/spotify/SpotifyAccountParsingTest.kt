package com.unshoo.pixelmusic.data.spotify

import com.unshoo.pixelmusic.data.playlist.SpotifyParsedTrack
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class SpotifyAccountParsingTest {
    @Test fun playlistCountsHandleNestedFieldsAndDistinguishZeroFromUnknown() {
        assertEquals(0, JSONObject("""{"content":{"totalCount":0},"totalCount":42}""").spotifyPlaylistCount())
        assertEquals(7, JSONObject("""{"tracks":{"totalCount":7}}""").spotifyPlaylistCount())
        assertEquals(9, JSONObject("""{"tracks":{"total":9}}""").spotifyPlaylistCount())
        assertEquals(12, JSONObject("""{"totalCount":12}""").spotifyPlaylistCount())
        assertNull(JSONObject("""{"content":{},"totalCount":null}""").spotifyPlaylistCount())
    }

    @Test
    fun radioMatchesDurationAndSkipsIncompleteRows() {
        val rows = org.json.JSONArray("""[
            {"id":"long","name":"Title","duration_ms":360000,"artists":[{"name":"Artist"}]},
            {"uri":"spotify:track:correct","name":"Title","durationMs":180000,"artists":[{"name":"Artist"}]},
            {"id":"unknown"}
        ]""")
        val candidates = JSONObject().put("items", rows).radioTracks()
        assertEquals(2, candidates.size)
        assertEquals(candidates, JSONObject().put("tracks", rows).radioTracks())
        val seed = com.unshoo.pixelmusic.data.playlist.SpotifyTrackMatcher.best(
            SpotifyParsedTrack("Title", "Artist", 180000), candidates
        )
        assertEquals("correct", seed?.id)
        assertEquals("Artist", seed?.value?.artist)
    }

    @Test
    fun queryPostsJsonAndKeepsTokensOutOfUrlAndBody() {
        val payload = JSONObject("""{"operationName":"libraryV3","variables":{"offset":50},"extensions":{}}""")
        val request = SpotifyAccountRepository.spotifyQueryRequest(payload, "sample-personal", "sample-client")
        assertEquals("POST", request.method)
        assertEquals("/pathfinder/v1/query", request.url.encodedPath)
        assertNull(request.url.query)
        val buffer = okio.Buffer()
        request.body!!.writeTo(buffer)
        val body = buffer.readUtf8()
        assertEquals(false, body.contains("sample-"))
        val posted = JSONObject(body)
        assertEquals("libraryV3", posted.getString("operationName"))
        assertEquals(50, posted.getJSONObject("variables").getInt("offset"))
        assertEquals(0, posted.getJSONObject("extensions").length())
        assertEquals("Bearer sample-personal", request.header("Authorization"))
        assertEquals("sample-client", request.header("Client-Token"))
        assertEquals(false, request.url.toString().contains("sample-"))
        assertNull(SpotifyAccountRepository.spotifyQueryRequest(payload, "token", null).header("Client-Token"))
    }

    @Test
    fun rejectTruncatedRepeatedOrChangedPages() {
        val page = JSONObject("""{"totalCount":2,"pagingInfo":{"offset":1},"items":[{}]}""")
        assertEquals(1, page.checkedItems(1, 2).length())
        assertThrows(IllegalStateException::class.java) { page.checkedItems(0, 2) }
        assertThrows(IllegalStateException::class.java) { page.checkedItems(1, 3) }
        page.put("items", org.json.JSONArray())
        assertThrows(IllegalStateException::class.java) { page.checkedItems(1, 2) }
    }

    @Test
    fun playlistAndLikesRetainMatchingMetadata() {
        val track = JSONObject("""{"name":"Title","uri":"spotify:track:abc",
            "artists":{"items":[{"profile":{"name":"Artist"}},{"name":"Guest"}]},
            "trackDuration":{"totalMilliseconds":170000}}""")
        val expected = SpotifyParsedTrack("Title", "Artist, Guest", 170000L)
        assertEquals(expected, parseSpotifyTrack(JSONObject().put("itemV2", JSONObject().put("data", track))))
        track.put("duration", track.remove("trackDuration"))
        assertEquals(expected, parseSpotifyTrack(JSONObject().put("track", JSONObject().put("data", track))))
        assertEquals(expected, parseSpotifyTrack(JSONObject().put("track", track)))
        track.put("uri", "spotify:episode:abc")
        assertNull(parseSpotifyTrack(JSONObject().put("track", track)))
    }

    @Test
    fun parseSpotifyCanvasUrlExtractsHttpsVideoLoopOnly() {
        val valid = JSONObject("""{"data":{"trackUnion":{"canvas":{"type":"VIDEO_LOOPING","url":"https://canvaz.scdn.co/upload/artist/video.cnvs.mp4"}}}}""")
        assertEquals("https://canvaz.scdn.co/upload/artist/video.cnvs.mp4", parseSpotifyCanvasUrl(valid))

        val imageOnly = JSONObject("""{"data":{"trackUnion":{"canvas":{"type":"IMAGE","url":"https://canvaz.scdn.co/upload/artist/still.jpg"}}}}""")
        assertNull(parseSpotifyCanvasUrl(imageOnly))

        val insecure = JSONObject("""{"data":{"trackUnion":{"canvas":{"type":"VIDEO_LOOPING","url":"http://canvaz.scdn.co/video.mp4"}}}}""")
        assertNull(parseSpotifyCanvasUrl(insecure))

        val withErrors = JSONObject("""{"errors":[{"message":"PersistedQueryNotFound"}],"data":{"trackUnion":{"canvas":{"url":"https://canvaz.scdn.co/video.mp4"}}}}""")
        assertNull(parseSpotifyCanvasUrl(withErrors))

        assertNull(parseSpotifyCanvasUrl(JSONObject("""{"data":{"trackUnion":{}}}""")))
    }
}
