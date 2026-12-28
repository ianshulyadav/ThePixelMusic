package com.unshoo.pixelmusic.data.playlist

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.IOException

class SpotifyImportTest {
    private fun embed(entries: Int, total: Int? = null): String {
        val items = JSONArray()
        repeat(entries) { i ->
            items.put(JSONObject().put("title", "Song $i").put("subtitle", "Singer").put("duration", 180000))
        }
        val entity = JSONObject().put("trackList", items).put("trackCount", total)
        return """<script type='application/json' nonce="a" id="__NEXT_DATA__">
          {"props":{"pageProps":{"state":{"data":{"entity":$entity}}}}}
        </script>"""
    }

    private fun candidate(id: String, title: String, artist: String = "Singer", duration: Int = 180) =
        SpotifyCandidate(id, title, listOf(artist), duration, id)

    private suspend fun parse(n: Int) =
        SpotifyPlaylistParser.parseEmbed("id", embed(n)) { _, _ -> error("Unexpected page") }

    @Test
    fun fortyTracksResolveInSourceOrderAndReportAllProgress() = runBlocking {
        val progress = mutableListOf<Pair<Int, Int>>()
        val checkpoints = mutableListOf<List<String>>()
        val matches = SpotifyTrackMatcher.resolve(parse(40), { i, n -> progress.add(i to n) },
            checkpoint = { checkpoints.add(it) }) {
            val title = it.removeSuffix(" Singer")
            listOf(candidate("wrong", "Other"), candidate(title, title))
        }
        assertEquals((0..39).map { "Song $it" }, matches.songs)
        assertEquals(listOf(matches.songs.take(5), matches.songs.take(25)), checkpoints)
        assertEquals((1..40).map { it to 40 }, progress)
        assertEquals(0, matches.unmatched)
    }

    @Test
    fun shortPreviewWithDeclaredTotalFetchesRemainingSongs() = runBlocking {
        val playlist = SpotifyPlaylistParser.parseEmbed("id", embed(20, 40)) { offset, _ ->
            assertEquals(20, offset)
            val items = JSONArray()
            for (i in 20..39) items.put(JSONObject().put("item", JSONObject().put("name", "Song $i")))
            JSONObject().put("total", 40).put("items", items)
        }
        assertEquals(40, playlist.sourceCount)
        assertEquals((0..39).map { "Song $it" }, playlist.tracks.map { it.title })
    }

    @Test
    fun unavailableItemsCountTowardsOffsetsAndMissingTotalUsesNext() = runBlocking {
        val offsets = mutableListOf<Int>()
        val playlist = SpotifyPlaylistParser.parseEmbed("id", embed(100).replace("Song 0\"", "\"")) { offset, _ ->
            offsets.add(offset)
            if (offset == 100) JSONObject("""{"items":[{"track":null},{"is_local":true}],"next":"page"}""")
            else JSONObject("""{"items":[{"track":{"name":"End","artists":[{"name":"A"}]}}],"next":null}""")
        }
        assertEquals(listOf(100, 102), offsets)
        assertEquals(103, playlist.sourceCount)
        assertEquals(100, playlist.tracks.size)
        assertEquals("A", playlist.tracks.last().artist)
    }

    @Test
    fun truncatedPagesFailInsteadOfReportingSuccess() {
        assertThrows(IllegalStateException::class.java) {
            runBlocking {
                SpotifyPlaylistParser.parseEmbed("id", embed(20, 40)) { _, _ ->
                    JSONObject("""{"items":[],"total":40}""")
                }
            }
        }
        assertThrows(IOException::class.java) {
            runBlocking {
                SpotifyPlaylistParser.parseEmbed("id", embed(100)) { _, _ -> throw IOException("HTTP 403") }
            }
        }
    }

    @Test
    fun artistAndTitleOutrankDurationAndMissesHaveNoFakeIds() = runBlocking {
        val matches = SpotifyTrackMatcher.resolve(parse(4), { _, _ -> }) {
            val title = it.removeSuffix(" Singer")
            when (title) {
                "Song 0" -> listOf(
                    candidate("wrong artist", title, "Other"),
                    candidate("wrong title", "Another"),
                    candidate("real", title, "Sínger", 183)
                )
                "Song 1" -> listOf(candidate("real", title))
                "Song 2" -> listOf(candidate("different length", title, duration = 290))
                else -> emptyList()
            }
        }
        assertEquals(listOf("real"), matches.songs)
        assertEquals(2, matches.unmatched)
        assertEquals(1, matches.duplicates)
    }

    @Test
    fun featuredArtistsRetryWithSimplerSearchButKeepTitleNumbers() = runBlocking {
        val source = parse(1).copy(tracks = listOf(SpotifyParsedTrack("Part 2 (feat. Guest)", "Singer, Guest", 180000)))
        val queries = mutableListOf<String>()
        val matches = SpotifyTrackMatcher.resolve(source, { _, _ -> }) {
            queries.add(it)
            if (queries.size == 1) listOf(candidate("wrong", "Part 1")) else listOf(candidate("right", "Part 2"))
        }
        assertEquals(listOf("Part 2 (feat. Guest) Singer, Guest", "Part 2 Singer"), queries)
        assertEquals(listOf("right"), matches.songs)
    }

    @Test
    fun transientFailureRetriesSameTrackOnce() = runBlocking {
        var calls = 0
        val matches = SpotifyTrackMatcher.resolve(parse(1), { _, _ -> }) {
            if (++calls == 1) throw IOException("timeout")
            listOf(candidate("matched", "Song 0"))
        }
        assertEquals(2, calls)
        assertEquals(listOf("matched"), matches.songs)
    }

    @Test
    fun cancellationStopsSearchImmediately() {
        var calls = 0
        assertThrows(CancellationException::class.java) {
            runBlocking {
                SpotifyTrackMatcher.resolve<String>(parse(40), { _, _ -> }) {
                    calls++
                    throw CancellationException()
                }
            }
        }
        assertEquals(1, calls)
    }

    @Test
    fun pathfinderPaginationRetrievesAllTracksPast100AndPreservesOffsets() = runBlocking {
        fun pathfinderPage(offset: Int, total: Int, items: JSONArray) = JSONObject().put(
            "data",
            JSONObject().put(
                "playlistV2",
                JSONObject().put(
                    "content",
                    JSONObject()
                        .put("totalCount", total)
                        .put("pagingInfo", JSONObject().put("offset", offset).put("limit", 100))
                        .put("items", items)
                )
            )
        )

        fun pfTrack(name: String, artists: List<String>, durationMs: Long) = JSONObject().put(
            "itemV2",
            JSONObject().put(
                "data",
                JSONObject()
                    .put("__typename", "Track")
                    .put("uri", "spotify:track:abc")
                    .put("name", name)
                    .put("trackDuration", JSONObject().put("totalMilliseconds", durationMs))
                    .put(
                        "artists",
                        JSONObject().put(
                            "items",
                            JSONArray().apply {
                                artists.forEach { put(JSONObject().put("profile", JSONObject().put("name", it))) }
                            }
                        )
                    )
            )
        )

        val seenOffsets = mutableListOf<Int>()
        val playlist = SpotifyPlaylistParser.parseEmbed("pl1", embed(100)) { offset, _ ->
            seenOffsets.add(offset)
            val items = JSONArray()
            if (offset == 100) {
                for (i in 100..147) items.put(pfTrack("Song $i", listOf("Artist A", "Artist B"), 200_000L))
                // Include a local track and an episode to ensure offsets stay aligned.
                items.put(JSONObject().put("itemV2", JSONObject().put("data", JSONObject().put("__typename", "LocalTrack").put("uri", "spotify:local:foo"))))
                items.put(JSONObject().put("itemV2", JSONObject().put("data", JSONObject().put("__typename", "Episode").put("uri", "spotify:episode:bar"))))
                SpotifyPlaylistParser.normalizePathfinderPage(pathfinderPage(100, 152, items), 100)
            } else {
                for (i in 150..151) items.put(pfTrack("Song $i", listOf("Final Artist"), 185_000L))
                SpotifyPlaylistParser.normalizePathfinderPage(pathfinderPage(150, 152, items), 150)
            }
        }

        assertEquals(listOf(100, 150), seenOffsets)
        assertEquals(152, playlist.sourceCount)
        assertEquals(150, playlist.tracks.size)
        assertEquals("Song 100", playlist.tracks[100].title)
        assertEquals("Artist A, Artist B", playlist.tracks[100].artist)
        assertEquals(200_000L, playlist.tracks[100].durationMs)
        assertEquals("Song 151", playlist.tracks.last().title)
        assertEquals("Final Artist", playlist.tracks.last().artist)
    }

    @Test
    fun pathfinderExact100TrackPlaylistEndsCleanly() = runBlocking {
        val playlist = SpotifyPlaylistParser.parseEmbed("pl100", embed(100)) { offset, _ ->
            assertEquals(100, offset)
            val root = JSONObject(
                """{"data":{"playlistV2":{"content":{"totalCount":100,"pagingInfo":{"offset":100,"limit":100},"items":[]}}}}"""
            )
            SpotifyPlaylistParser.normalizePathfinderPage(root, offset)
        }
        assertEquals(100, playlist.sourceCount)
        assertEquals(100, playlist.tracks.size)
    }

    @Test
    fun pathfinderErrorsFailInsteadOfTruncating() {
        assertThrows(IOException::class.java) {
            SpotifyPlaylistParser.normalizePathfinderPage(
                JSONObject("""{"errors":[{"message":"PersistedQueryNotFound"}]}"""),
                100,
            )
        }
    }

    @Test
    fun matcherCleansSpotifyTitlesVetoesWrongTakesAndSupportsRuntimeFallback() = runBlocking {
        assertEquals("Song (feat. Guest)", SpotifyTrackMatcher.youTubeStyleTitle("Song (with Guest)"))
        assertEquals("Song (Live)", SpotifyTrackMatcher.youTubeStyleTitle("Song - Live"))

        val studio = SpotifyParsedTrack("Midnight", "Artist", 200_000L)
        assertEquals(
            "studio",
            SpotifyTrackMatcher.best(
                studio,
                listOf(
                    candidate("slowed", "Midnight (Slowed)", "Artist", 200),
                    candidate("remix", "Midnight Remix", "Artist", 200),
                    candidate("studio", "Midnight", "Artist", 201),
                )
            )?.id
        )

        val soundtrack = SpotifyParsedTrack("Kesariya", "Pritam", 268_000L)
        assertEquals(
            "ost",
            SpotifyTrackMatcher.best(
                soundtrack,
                listOf(candidate("ost", "Kesariya", "Arijit Singh", 273))
            )?.id
        )
    }

    @Test
    fun concurrentResolvePreservesSourceOrder() = runBlocking {
        val matches = SpotifyTrackMatcher.resolve(parse(12), { _, _ -> }, concurrency = 3) { query ->
            val title = query.removeSuffix(" Singer")
            listOf(candidate(title, title))
        }
        assertEquals((0..11).map { "Song $it" }, matches.songs)
        assertEquals(0, matches.unmatched)
    }
}
