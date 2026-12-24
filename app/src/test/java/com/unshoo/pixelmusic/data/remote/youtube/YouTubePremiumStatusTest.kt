package com.unshoo.pixelmusic.data.remote.youtube

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import unshoo.ianshulyadav.pixelmusic.innertube.PlaybackAuthState
import unshoo.ianshulyadav.pixelmusic.innertube.YouTube

class YouTubePremiumStatusTest {

    private val accountA = PlaybackAuthState(cookie = "SAPISID=aaa", dataSyncId = "acct-a")
    private val accountB = PlaybackAuthState(cookie = "SAPISID=bbb", dataSyncId = "acct-b")

    @BeforeEach
    fun setUp() {
        YouTubePremiumStatus.setPersistenceListener(null)
        YouTubePremiumStatus.clear()
    }

    @AfterEach
    fun tearDown() {
        YouTubePremiumStatus.setPersistenceListener(null)
        YouTubePremiumStatus.clear()
    }

    @Test
    fun `login check persists state and skips rechecking until stale or account changes`() {
        val saved = mutableListOf<Triple<String, YouTubePremiumStatus.State, Long>>()
        YouTubePremiumStatus.setPersistenceListener { key, state, at ->
            saved += Triple(key, state, at)
        }

        assertTrue(YouTubePremiumStatus.needsLoginCheck(accountA, nowMs = 1_000L))
        assertTrue(YouTubePremiumStatus.shouldUsePremium(accountA))

        YouTubePremiumStatus.recordChecked(accountA, isPremium = false, nowMs = 1_000L)
        assertEquals(YouTubePremiumStatus.State.INACTIVE, YouTubePremiumStatus.currentState(accountA))
        assertFalse(YouTubePremiumStatus.shouldUsePremium(accountA))
        assertFalse(YouTubePremiumStatus.needsLoginCheck(accountA, nowMs = 1_000L + 60_000L))
        assertTrue(
            YouTubePremiumStatus.needsLoginCheck(
                accountA,
                nowMs = 1_000L + YouTubePremiumStatus.RECHECK_TTL_MS,
            )
        )
        assertEquals(1, saved.size)
        assertEquals(YouTubePremiumStatus.State.INACTIVE, saved.single().second)

        // Switching accounts does not reuse accountA's status.
        assertEquals(YouTubePremiumStatus.State.UNKNOWN, YouTubePremiumStatus.currentState(accountB))
        assertTrue(YouTubePremiumStatus.needsLoginCheck(accountB, nowMs = 2_000L))
        assertTrue(YouTubePremiumStatus.shouldUsePremium(accountB))
    }

    @Test
    fun `expired premium demotes after consecutive standard responses and persists`() {
        val saved = mutableListOf<YouTubePremiumStatus.State>()
        YouTubePremiumStatus.setPersistenceListener { _, state, _ -> saved += state }

        YouTubePremiumStatus.recordChecked(accountA, isPremium = true, nowMs = 1_000L)
        assertTrue(YouTubePremiumStatus.shouldUsePremium(accountA))

        // First standard-only track could legitimately lack 774/141; stay ACTIVE.
        assertEquals(
            YouTubePremiumStatus.State.ACTIVE,
            YouTubePremiumStatus.recordPlaybackResult(accountA, itag = 251, fromAuthenticatedMusic = true),
        )
        // A cipher-skipped track with null itag must not count as expiry.
        assertEquals(
            YouTubePremiumStatus.State.ACTIVE,
            YouTubePremiumStatus.recordPlaybackResult(accountA, itag = null, fromAuthenticatedMusic = true),
        )
        // Second consecutive standard-only track confirms expiry/inactivity.
        assertEquals(
            YouTubePremiumStatus.State.INACTIVE,
            YouTubePremiumStatus.recordPlaybackResult(accountA, itag = 140, fromAuthenticatedMusic = true),
        )
        assertFalse(YouTubePremiumStatus.shouldUsePremium(accountA))
        assertEquals(listOf(YouTubePremiumStatus.State.ACTIVE, YouTubePremiumStatus.State.INACTIVE), saved)

        // Returning a real Premium format restores ACTIVE immediately.
        assertEquals(
            YouTubePremiumStatus.State.ACTIVE,
            YouTubePremiumStatus.recordPlaybackResult(accountA, itag = 774, fromAuthenticatedMusic = true),
        )
        assertTrue(YouTubePremiumStatus.shouldUsePremium(accountA))
    }

    @Test
    fun `logged out sessions never use premium`() {
        assertEquals(YouTubePremiumStatus.State.INACTIVE, YouTubePremiumStatus.currentState(PlaybackAuthState.EMPTY))
        assertFalse(YouTubePremiumStatus.shouldUsePremium(PlaybackAuthState.EMPTY))
        assertFalse(YouTubePremiumStatus.needsLoginCheck(PlaybackAuthState.EMPTY))
    }

    @Test
    fun `detectPremiumFromAccountMenu distinguishes active, upsell, and ambiguous menus`() {
        val activeJson = Json.parseToJsonElement(
            """
            {"actions":[{"openPopupAction":{"popup":{"multiPageMenuRenderer":{
              "header":{"activeAccountHeaderRenderer":{"accountName":{"runs":[{"text":"User"}]}}},
              "sections":[{"multiPageMenuSectionRenderer":{"items":[
                {"compactLinkRenderer":{
                  "title":{"runs":[{"text":"Paid memberships"}]},
                  "icon":{"iconType":"MONETIZATION_ON"},
                  "navigationEndpoint":{"browseEndpoint":{"browseId":"SPunlimited"}}
                }}
              ]}}]
            }}}}]}
            """.trimIndent()
        ).jsonObject
        assertEquals(true, YouTube.detectPremiumFromAccountMenu(activeJson))

        val upsellJson = Json.parseToJsonElement(
            """
            {"actions":[{"openPopupAction":{"popup":{"multiPageMenuRenderer":{
              "header":{"activeAccountHeaderRenderer":{"accountName":{"runs":[{"text":"User"}]}}},
              "sections":[{"multiPageMenuSectionRenderer":{"items":[
                {"compactLinkRenderer":{
                  "title":{"runs":[{"text":"Get Music Premium"}]},
                  "icon":{"iconType":"YOUTUBE_PREMIUM_LOGO"},
                  "navigationEndpoint":{"browseEndpoint":{"browseId":"SPunlimited"}}
                }}
              ]}}]
            }}}}]}
            """.trimIndent()
        ).jsonObject
        assertEquals(false, YouTube.detectPremiumFromAccountMenu(upsellJson))

        val unknownJson = Json.parseToJsonElement(
            """
            {"actions":[{"openPopupAction":{"popup":{"multiPageMenuRenderer":{
              "header":{"activeAccountHeaderRenderer":{"accountName":{"runs":[{"text":"User"}]}}},
              "sections":[]
            }}}}]}
            """.trimIndent()
        ).jsonObject
        assertNull(YouTube.detectPremiumFromAccountMenu(unknownJson))
    }
}
