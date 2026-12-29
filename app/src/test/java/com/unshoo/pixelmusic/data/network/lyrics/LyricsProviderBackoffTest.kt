package com.unshoo.pixelmusic.data.network.lyrics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsProviderBackoffTest {

    @Test
    fun suppressesKeyUntilTtlExpires() {
        var now = 1_000L
        val backoff = LyricsProviderBackoff(nowMs = { now })

        backoff.markFailed("betterlyrics", 10_000L)
        assertTrue(backoff.isSuppressed("betterlyrics"))

        now = 10_999L
        assertTrue(backoff.isSuppressed("betterlyrics"))

        now = 11_000L
        assertFalse(backoff.isSuppressed("betterlyrics"))
    }

    @Test
    fun markSucceededClearsActiveBackoff() {
        var now = 0L
        val backoff = LyricsProviderBackoff(nowMs = { now })

        backoff.markFailed("amlldb:42", LyricsProviderBackoff.TTL_NOT_FOUND_MS)
        assertTrue(backoff.isSuppressed("amlldb:42"))

        backoff.markSucceeded("amlldb:42")
        assertFalse(backoff.isSuppressed("amlldb:42"))
    }

    @Test
    fun keepsKeysIndependent() {
        val backoff = LyricsProviderBackoff(nowMs = { 0L })

        backoff.markFailed("amlldb:1", LyricsProviderBackoff.TTL_NOT_FOUND_MS)
        assertTrue(backoff.isSuppressed("amlldb:1"))
        assertFalse(backoff.isSuppressed("amlldb:2"))
        assertFalse(backoff.isSuppressed("lrcred:hello"))
    }

    @Test
    fun mapsHttpStatusCodesToExpectedTtls() {
        assertEquals(LyricsProviderBackoff.TTL_UNAUTHORIZED_MS, LyricsProviderBackoff.ttlForHttpStatus(401))
        assertEquals(LyricsProviderBackoff.TTL_UNAUTHORIZED_MS, LyricsProviderBackoff.ttlForHttpStatus(403))
        assertEquals(LyricsProviderBackoff.TTL_NOT_FOUND_MS, LyricsProviderBackoff.ttlForHttpStatus(404))
        assertEquals(LyricsProviderBackoff.TTL_TRANSIENT_MS, LyricsProviderBackoff.ttlForHttpStatus(429))
        assertEquals(LyricsProviderBackoff.TTL_TRANSIENT_MS, LyricsProviderBackoff.ttlForHttpStatus(500))
        assertEquals(LyricsProviderBackoff.TTL_TRANSIENT_MS, LyricsProviderBackoff.ttlForHttpStatus(503))
        assertNull(LyricsProviderBackoff.ttlForHttpStatus(400))
        assertNull(LyricsProviderBackoff.ttlForHttpStatus(200))
    }

    @Test
    fun prunesExpiredEntriesWhenCapacityReached() {
        var now = 0L
        val backoff = LyricsProviderBackoff(nowMs = { now })

        repeat(512) { i ->
            backoff.markFailed("expired:$i", 1_000L)
        }
        now = 2_000L
        backoff.markFailed("fresh", 5_000L)

        assertFalse(backoff.isSuppressed("expired:0"))
        assertTrue(backoff.isSuppressed("fresh"))
    }

    @Test
    fun boundsCacheWhenAllEntriesAreLive() {
        val backoff = LyricsProviderBackoff(nowMs = { 0L })

        repeat(512) { i ->
            backoff.markFailed("live:$i", 60_000L)
        }
        backoff.markFailed("overflow", 60_000L)

        assertFalse(backoff.isSuppressed("live:0"))
        assertTrue(backoff.isSuppressed("overflow"))
    }
}
