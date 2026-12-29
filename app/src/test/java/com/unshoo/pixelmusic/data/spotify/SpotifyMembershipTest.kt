package com.unshoo.pixelmusic.data.spotify

import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class SpotifyMembershipTest {
    @Test fun repeatedOpenPromotesOnlyPendingWork() {
        val queue = SpotifySyncQueue()
        queue.offer(listOf(SpotifySyncQueue.LIBRARY))
        assertEquals(SpotifySyncQueue.LIBRARY, queue.poll())
        queue.promote("b", false)
        queue.offer(listOf("a", "b", "b", "c"))
        assertEquals("b", queue.poll())
        queue.promote("b", true)
        queue.promote("c", false)
        assertEquals("c", queue.poll())
        assertEquals("a", queue.poll())
        assertNull(queue.poll())
        queue.promote("a", false)
        assertNull(queue.poll())
        queue.promote("a", true)
        assertEquals("a", queue.poll())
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
