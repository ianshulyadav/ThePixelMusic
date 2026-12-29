package com.unshoo.pixelmusic.data.spotify

import com.unshoo.pixelmusic.data.playlist.SpotifyCandidate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal fun youtubePauseUntil(now: Long, previous: Long, retryAfter: String?): Long {
    val serverWait = (spotifyRetrySeconds(retryAfter, now) ?: 0L) * 1000L
    return maxOf(previous, now + maxOf(15 * 60_000L, serverWait))
}

internal fun minutesRemaining(ms: Long) = 1L + (ms - 1L) / 60_000L

enum class YoutubeSearchSpacing(val minSpacingMs: Long) {
    /** Explicit user tap: skip routine pacing while still respecting error backoff. */
    USER_TAP(0L),

    /** Bounded in-queue lookahead: faster resolution without parallel bursts. */
    QUEUE_LOOKAHEAD(700L),

    /** Bulk playlist imports and URL matching: conservative pacing. */
    BACKGROUND(2_000L),
}

/** Shared by playlist opens, pasted links and recommendations. Only cache completed searches. */
internal class YoutubeMatchSearch<T>(
    private val now: () -> Long,
    private val sleep: suspend (Long) -> Unit = { delay(it) },
) {
    private class Entry<T>(val results: List<SpotifyCandidate<T>>, val expires: Long)

    private val mutex = Mutex()
    private val cache = LinkedHashMap<String, Entry<T>>(256, 0.75f, true)
    private val spaces = Regex("\\s+")
    private var lastStartAt: Long? = null
    private var errorBackoffUntil = 0L
    private var backoff = 5_000L

    suspend fun run(
        query: String,
        spacing: YoutubeSearchSpacing = YoutubeSearchSpacing.BACKGROUND,
        fetch: suspend () -> List<SpotifyCandidate<T>>,
    ): List<SpotifyCandidate<T>> = mutex.withLock {
        val key = query.trim().lowercase().replace(spaces, " ")
        if (key.isEmpty()) return emptyList()
        cache[key]?.takeIf { it.expires > now() }?.let { return it.results }
        val pacingUntil = lastStartAt?.let { it + spacing.minSpacingMs } ?: Long.MIN_VALUE
        val earliest = if (spacing == YoutubeSearchSpacing.USER_TAP) {
            errorBackoffUntil
        } else {
            maxOf(pacingUntil, errorBackoffUntil)
        }
        val wait = earliest - now()
        if (wait > 0) sleep(wait)
        lastStartAt = now()
        val results = try {
            fetch()
        } catch (e: CancellationException) {
            throw e
        } catch (e: SpotifySyncStopped) {
            throw e
        } catch (e: Exception) {
            errorBackoffUntil = now() + backoff
            backoff = (backoff * 2).coerceAtMost(60_000L)
            throw e
        }
        errorBackoffUntil = 0L
        backoff = 5_000L
        val ttl = if (results.isEmpty()) 5 * 60_000L else 30 * 60_000L
        cache[key] = Entry(results, now() + ttl)
        if (cache.size > 256) cache.remove(cache.keys.first())
        results
    }
}
