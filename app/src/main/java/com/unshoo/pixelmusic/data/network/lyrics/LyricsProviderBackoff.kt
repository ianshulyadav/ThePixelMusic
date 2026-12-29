package com.unshoo.pixelmusic.data.network.lyrics

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Short-lived negative cache for lyrics lookups that are known to fail.
 *
 * Without it, a provider that answers 401 for every request (or a song that a mirror answers 404
 * for) was asked again on every track change. Entries expire after a TTL, so a provider that
 * recovers or a lyric that gets added is picked up again without a restart.
 *
 * Only definitive answers are recorded: HTTP status codes and "searched, nothing matched".
 * Network exceptions are never recorded here; those keep going through the existing retry paths.
 *
 * Keys are opaque strings chosen by the caller (for example `"betterlyrics"` or
 * `"amlldb:<neteaseId>"`). Nothing stored here is a secret, token, or IP address.
 */
internal class LyricsProviderBackoff(
    private val nowMs: () -> Long = { TimeUnit.NANOSECONDS.toMillis(System.nanoTime()) },
) {
    private val retryAfterMs = ConcurrentHashMap<String, Long>()

    /** True while [key] is inside a failure window and should not be requested again. */
    fun isSuppressed(key: String): Boolean {
        val until = retryAfterMs[key] ?: return false
        if (nowMs() < until) return true
        retryAfterMs.remove(key, until)
        return false
    }

    /** Starts a failure window of [ttlMs] for [key]. */
    fun markFailed(key: String, ttlMs: Long) {
        if (retryAfterMs.size >= MAX_ENTRIES) prune()
        retryAfterMs[key] = nowMs() + ttlMs
    }

    /** Clears any failure window for [key] after a successful response. */
    fun markSucceeded(key: String) {
        retryAfterMs.remove(key)
    }

    private fun prune() {
        val now = nowMs()
        retryAfterMs.entries.removeIf { it.value <= now }
        if (retryAfterMs.size >= MAX_ENTRIES) retryAfterMs.clear()
    }

    companion object {
        /** Access denied / auth failure: a provider-wide problem, so back off longer. */
        val TTL_UNAUTHORIZED_MS = TimeUnit.MINUTES.toMillis(10)

        /** Song not present on this provider. */
        val TTL_NOT_FOUND_MS = TimeUnit.MINUTES.toMillis(30)

        /** Rate limiting or server errors: recover quickly. */
        val TTL_TRANSIENT_MS = TimeUnit.MINUTES.toMillis(2)

        /** A search returned nothing usable for this query. */
        val TTL_EMPTY_RESULT_MS = TimeUnit.MINUTES.toMillis(10)

        private const val MAX_ENTRIES = 512

        /** TTL to use for an HTTP failure status, or null when the status should not be cached. */
        fun ttlForHttpStatus(code: Int): Long? = when (code) {
            401, 403 -> TTL_UNAUTHORIZED_MS
            404 -> TTL_NOT_FOUND_MS
            429 -> TTL_TRANSIENT_MS
            in 500..599 -> TTL_TRANSIENT_MS
            else -> null
        }
    }
}
