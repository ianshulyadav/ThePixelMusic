package com.unshoo.pixelmusic.data.spotify

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/**
 * A match is reusable across playlists, but membership is per playlist. Only trust matches
 * whose backing song still exists. Walk source order so a cached tail never jumps ahead of
 * a missing track, even when an intermediate batch is published.
 */
internal suspend fun syncSpotifyMembership(
    keys: List<String>,
    validMatches: Map<String, String>,
    members: Collection<String>,
    batchSize: Int,
    resolve: suspend (Int) -> String?,
    save: suspend (Map<String, String>, List<String>) -> Unit,
    report: (Int) -> Unit,
): Int {
    val matches = validMatches.toMutableMap()
    val attempted = hashSetOf<String>()
    val seen = members.toHashSet()
    val newMatches = linkedMapOf<String, String>()
    val additions = mutableListOf<String>()
    var missed = 0
    var lastReported = 0
    var published = members.isNotEmpty()

    suspend fun flush() {
        if (newMatches.isEmpty() && additions.isEmpty()) return
        save(newMatches.toMap(), additions.toList())
        if (additions.isNotEmpty()) published = true
        additions.clear()
        newMatches.clear()
    }

    for ((index, key) in keys.withIndex()) {
        currentCoroutineContext().ensureActive()
        if (key !in matches && attempted.add(key)) {
            // Publish a cached prefix before the first slow lookup.
            if (!published && additions.isNotEmpty()) flush()
            if (index > lastReported) report(index)
            val id = try {
                resolve(index)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                // Do not lose completed work if the next lookup hits a rate limit.
                flush()
                throw error
            }
            if (id != null) {
                matches[key] = id
                newMatches[key] = id
            }
        }
        val id = matches[key]
        if (id == null) missed++ else if (seen.add(id)) additions.add(id)
        if ((!published && newMatches.isNotEmpty()) || newMatches.size >= batchSize || index == keys.lastIndex) flush()
        if (key !in validMatches || index == keys.lastIndex) {
            lastReported = index + 1
            report(lastReported)
        }
    }
    return missed
}
