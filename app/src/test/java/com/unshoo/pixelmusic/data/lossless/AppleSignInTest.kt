package com.unshoo.pixelmusic.data.lossless

import com.unshoo.pixelmusic.data.lossless.applemusic.AppleMusicAudioProvider.StorefrontCheck
import com.unshoo.pixelmusic.data.lossless.applemusic.AppleSignIn
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class AppleSignInTest {
    @Test
    fun playerAndPopupOriginsAreSeparate() {
        assertTrue(AppleSignIn.isPlayer(AppleSignIn.START))
        assertTrue(AppleSignIn.canNavigate("https://idmsa.apple.com/login"))
        assertTrue(AppleSignIn.canNavigate("https://authorize.music.apple.com/"))
        assertTrue(AppleSignIn.isMusicApi("https://amp-api.music.apple.com/v1/me/storefront"))
        assertFalse(AppleSignIn.isPlayer("https://idmsa.apple.com/"))
        assertFalse(AppleSignIn.isMusicApi("https://amp-api.music.apple.com.example.org/"))
        listOf("https://music.apple.com.example.org/", "https://music.apple.com@other.test/",
            "http://music.apple.com", "https://music.apple.com:8443", "file:///tmp/page").forEach {
            assertFalse(AppleSignIn.canNavigate(it))
            assertFalse(AppleSignIn.isPlayer(it))
        }
    }

    @Test
    fun opaqueTokensDoNotRequireLegacyPrefix() {
        val token = "an-opaque-value+with=padding=="
        assertEquals(token, AppleSignIn.userToken(token))
        assertNull(AppleSignIn.userToken("null"))
        assertNull(AppleSignIn.userToken("bad\r\nheader-value-with-padding"))
    }

    @Test
    fun liveDeveloperTokenWinsAndRotationRetriesOnce() = runBlocking {
        val requests = mutableListOf<String>()
        val result = AppleSignIn.verify("user", "live", current = { error("Used stale override") },
            refresh = { "rotated" }, check = { _, dev ->
                requests.add(dev)
                if (dev == "live") StorefrontCheck(rejected = true) else StorefrontCheck("in")
            })
        assertEquals(listOf("live", "rotated"), requests)
        assertEquals("rotated", result)
    }

    @Test
    fun networkFailureCannotValidateAnAccountOrTriggerRefresh() = runBlocking {
        val result = AppleSignIn.verify("user", null, current = { "current" },
            refresh = { error("unexpected refresh") }, check = { _, _ -> StorefrontCheck() })
        assertNull(result)
    }
}
