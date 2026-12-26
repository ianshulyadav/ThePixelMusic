package com.unshoo.pixelmusic.presentation.screens.lossless

import com.unshoo.pixelmusic.data.update.AppUpdateDownloadManager
import com.unshoo.pixelmusic.presentation.viewmodel.ExploreViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AuditFixesTest {

    @Test
    fun authWebViewPageGuard_allowsHttpsExactAndSubdomains() {
        val guard = AuthWebViewPageGuard("tidal.com")

        guard.onPage("https://tidal.com/login")
        assertTrue(guard.isTrustedPage())

        guard.onPage("https://login.tidal.com/oauth2/authorize")
        assertTrue(guard.isTrustedPage())

        guard.onPage("https://LOGIN.TIDAL.COM/callback")
        assertTrue(guard.isTrustedPage())
    }

    @Test
    fun authWebViewPageGuard_rejectsLookalikeHostsAndHttpDowngrade() {
        val guard = AuthWebViewPageGuard("tidal.com")

        guard.onPage("https://login.tidal.com.evil.example/login")
        assertFalse(guard.isTrustedPage())

        guard.onPage("https://eviltidal.com/login")
        assertFalse(guard.isTrustedPage())

        guard.onPage("http://login.tidal.com/login")
        assertFalse(guard.isTrustedPage())

        guard.onPage("javascript:alert(1)")
        assertFalse(guard.isTrustedPage())
    }

    @Test
    fun authWebViewPageGuard_startsUntrustedBeforeAnyNavigation() {
        val guard = AuthWebViewPageGuard("qobuz.com")
        assertFalse(guard.isTrustedPage())
    }

    @Test
    fun sanitizeApkFileName_stripsPathTraversalAndEnsuresApkSuffix() {
        assertEquals(
            "PixelMusic-2.0.apk",
            AppUpdateDownloadManager.sanitizeApkFileName("../../PixelMusic-2.0")
        )
        assertEquals(
            "update.apk",
            AppUpdateDownloadManager.sanitizeApkFileName("..\\..\\update.apk")
        )
        assertEquals(
            "PixelMusic-update.apk",
            AppUpdateDownloadManager.sanitizeApkFileName("...")
        )
    }

    @Test
    fun exploreCacheFile_pointsToV3Cache() {
        assertEquals("explore_cache_v3.json", ExploreViewModel.EXPLORE_CACHE_FILE)
    }
}
