package com.unshoo.pixelmusic.data.spotify

import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class SpotifyMembershipTest {
    @Test fun libraryShowsUnopenedRowsAndPreservesSavedEdits() {
        val saved = SpotifyUserPlaylistSummary("a", "Local name", coverUrl = "custom")
            .asPlaylist(100L).copy(songIds = listOf("1"))
        val summaries = listOf(
            SpotifyUserPlaylistSummary("a", "Remote name", coverUrl = "remote", trackCount = 5),
            SpotifyUserPlaylistSummary("b", "New", trackCount = 12),
        ).associateBy { it.id }
        val rows = mergeSpotifyLibrary(listOf(saved), summaries)
        assertEquals(listOf("spotify_a", "spotify_b"), rows.map { it.id })
        assertEquals(saved.copy(displaySongCount = 5), rows.first())
        assertTrue(rows.last().songIds.isEmpty())
        assertEquals(12, rows.last().displaySongCount)
        assertEquals(listOf(saved), mergeSpotifyLibrary(listOf(saved), emptyMap()))
    }

    @Test fun libraryRefreshDoesNotScheduleTrackDownloads() {
        val queue = SpotifySyncQueue()
        queue.refreshLibrary()
        assertEquals(SpotifySyncQueue.LIBRARY, queue.poll())
        assertNull(queue.poll())
    }

    @Test fun tapsQueueOnlyRequestedPlaylistsAndCoalesceUntilFinished() {
        val queue = SpotifySyncQueue()
        queue.refreshLibrary()
        assertEquals(SpotifySyncQueue.LIBRARY, queue.poll())
        queue.open("a")
        queue.open("b")
        queue.open("b")
        assertEquals("b", queue.poll())
        queue.open("b")
        assertEquals("a", queue.poll())
        assertNull(queue.poll())
        queue.open("a")
        assertEquals("a", queue.poll())
        assertNull(queue.poll())
    }

    @Test fun sharedTracksKeepSourceOrderAndUnchangedResyncDoesNoWork() = runBlocking {
        val links = mutableMapOf("b" to "2")
        val members = mutableListOf<String>()
        val requests = mutableListOf<Int>()
        val keys = listOf("a", "b", "a", "c")
        var writes = 0
        repeat(2) {
            syncSpotifyMembership(keys, links, members, 1,
                resolve = { index -> requests.add(index); (index + 1).toString() },
                save = { batch, ids -> links.putAll(batch); members.addAll(ids); writes++ },
                report = {})
        }
        assertEquals(listOf(0, 3), requests)
        assertEquals(listOf("1", "2", "4"), members)
        assertEquals(2, writes)
    }

    @Test fun cachedPrefixIsPlayableBeforeNextSearch() = runBlocking {
        val saved = mutableListOf<String>()
        val progress = mutableListOf<Int>()
        syncSpotifyMembership(
            keys = listOf("a", "b", "c"),
            validMatches = mapOf("a" to "1", "b" to "2"),
            members = emptyList(),
            batchSize = 10,
            resolve = {
                assertEquals(listOf("1", "2"), saved)
                assertEquals(2, progress.last())
                "3"
            },
            save = { _, ids -> saved.addAll(ids) },
            report = { progress.add(it) },
        )
        assertEquals(listOf("1", "2", "3"), saved)
        assertEquals(listOf(2, 3), progress)
    }

    @Test fun retryAfterRateLimitOnlyLooksUpMissingTracks() = runBlocking {
        val links = mutableMapOf<String, String>()
        val saved = mutableListOf("existing")
        val keys = listOf("a", "b", "b")
        val save: suspend (Map<String, String>, List<String>) -> Unit = { matches, ids ->
            links.putAll(matches)
            saved.addAll(ids)
        }
        val failure = runCatching {
            syncSpotifyMembership(keys, links, saved, 10,
                resolve = { if (it == 0) "first" else error("rate limited") },
                save = save, report = {})
        }
        assertTrue(failure.isFailure)
        assertEquals(listOf("existing", "first"), saved)
        val requests = mutableListOf<Int>()
        val missed = syncSpotifyMembership(keys, links, saved, 10,
            resolve = { requests.add(it); "second" }, save = save, report = {})
        assertEquals(0, missed)
        assertEquals(listOf(1), requests)
        assertEquals(listOf("existing", "first", "second"), saved)
    }
}
