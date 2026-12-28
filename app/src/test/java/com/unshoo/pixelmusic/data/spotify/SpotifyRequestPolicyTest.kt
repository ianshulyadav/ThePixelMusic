package com.unshoo.pixelmusic.data.spotify

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpotifyRequestPolicyTest {
    @Test
    fun retriesOnlyTransientReadsAndStopsAfterTwoRetries() {
        assertTrue(canRetrySpotifyRead("GET", null, 0))
        assertTrue(canRetrySpotifyRead("GET", 503, 1))
        assertFalse(canRetrySpotifyRead("GET", 503, 2))
        assertFalse(canRetrySpotifyRead("POST", 500, 0))
        for (status in listOf(400, 401, 403, 404, 429)) {
            assertFalse(canRetrySpotifyRead("GET", status, 0))
        }
    }

    @Test
    fun retryAfterSupportsSecondsAndDatesWithoutShorteningServerWait() {
        assertEquals(7200L, spotifyRetrySeconds(" 7200 ", 0L))
        assertEquals(90L, spotifyRetrySeconds("Thu, 1 Jan 1970 00:01:30 GMT", 500L))
        assertNull(spotifyRetrySeconds(null, 0L))
        assertNull(spotifyRetrySeconds("-1", 0L))
        assertNull(spotifyRetrySeconds("invalid", 0L))
    }

    @Test
    fun youtubeCooldownClearsWhenIpChangesAcrossWifiMobileOrVpn() {
        val now = 1_000_000L
        val hashA = hashIpLiteral("203.0.113.10")
        val hashB = hashIpLiteral("198.51.100.25")
        val state = YoutubeCooldownState(
            untilMs = now + 600_000L,
            networkKey = "101:WIFI",
            proxyKey = "DIRECT",
            ipHash = hashA,
        )

        // Same Wi-Fi, same IP -> stay paused.
        assertEquals(
            YoutubeCooldownDecision.Blocked(remainingMinutes = 10L, sameIp = true),
            evaluateYoutubeCooldown(state, now, "101:WIFI", "DIRECT", hashA),
        )
        // Switched Wi-Fi -> cellular, new IP -> allow immediately.
        assertTrue(evaluateYoutubeCooldown(state, now, "102:CELLULAR", "DIRECT", hashB) is YoutubeCooldownDecision.ClearAndAllow)
        // VPN enabled, but exit IP stayed the same -> keep paused.
        assertEquals(
            YoutubeCooldownDecision.Blocked(remainingMinutes = 10L, sameIp = true),
            evaluateYoutubeCooldown(state, now, "103:CELLULAR+VPN", "DIRECT", hashA),
        )
        // VPN enabled, exit IP changed -> allow immediately.
        assertTrue(evaluateYoutubeCooldown(state, now, "103:CELLULAR+VPN", "DIRECT", hashB) is YoutubeCooldownDecision.ClearAndAllow)
        // Same network interface, VPN server IP rotated -> allow immediately.
        assertTrue(evaluateYoutubeCooldown(state, now, "101:WIFI", "DIRECT", hashB) is YoutubeCooldownDecision.ClearAndAllow)
        // IP check unavailable, but network changed -> allow.
        assertTrue(evaluateYoutubeCooldown(state, now, "102:CELLULAR", "DIRECT", null) is YoutubeCooldownDecision.ClearAndAllow)
        // IP check unavailable, same network -> keep paused.
        assertEquals(
            YoutubeCooldownDecision.Blocked(remainingMinutes = 10L, sameIp = false),
            evaluateYoutubeCooldown(state, now, "101:WIFI", "DIRECT", null),
        )
        // Legacy unscoped cooldown clears once.
        val legacy = YoutubeCooldownState(untilMs = now + 600_000L)
        assertTrue(evaluateYoutubeCooldown(legacy, now, "101:WIFI", "DIRECT", null) is YoutubeCooldownDecision.ClearAndAllow)
    }

    @Test
    fun ipCheckRespectsThrottleAndValidatesLiterals() {
        val now = 1_000_000L
        val hashA = hashIpLiteral("203.0.113.10")
        val state = YoutubeCooldownState(now + 600_000L, "101:WIFI", "DIRECT", hashA)
        assertFalse(shouldFetchIpForCooldownCheck(state, now, "101:WIFI", "DIRECT", forceCheck = false, ipCheckRecentlyDone = true))
        assertTrue(shouldFetchIpForCooldownCheck(state, now, "101:WIFI", "DIRECT", forceCheck = true, ipCheckRecentlyDone = true))
        assertTrue(shouldFetchIpForCooldownCheck(state, now, "102:CELLULAR", "DIRECT", forceCheck = false, ipCheckRecentlyDone = true))
        assertTrue(shouldFetchIpForCooldownCheck(state, now, "101:WIFI", "HTTP:1.2.3.4:8080", forceCheck = false, ipCheckRecentlyDone = true))

        assertEquals("203.0.113.10", normalizeIpLiteral(" 203.0.113.10\n"))
        assertEquals("2001:db8::1", normalizeIpLiteral("2001:DB8::1"))
        assertNull(normalizeIpLiteral("<html>captive portal</html>"))
        assertNull(normalizeIpLiteral("999.0.0.1"))
        assertNull(normalizeIpLiteral("2001:db8:::1"))
    }
}
