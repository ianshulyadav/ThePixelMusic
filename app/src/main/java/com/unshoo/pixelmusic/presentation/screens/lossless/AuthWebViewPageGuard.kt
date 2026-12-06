package com.unshoo.pixelmusic.presentation.screens.lossless

import android.net.Uri
import java.util.Locale
import java.util.concurrent.atomic.AtomicReference

/**
 * Login WebViews expose a JavaScript bridge that hands credentials to the app. The bridge is
 * visible to every page the WebView ends up on, so it only accepts calls while the top-level
 * page belongs to the service being signed into. WebViewClient callbacks record the page URL
 * on the main thread; bridge methods read it from the JavaBridge thread.
 */
internal class AuthWebViewPageGuard(private vararg val trustedDomains: String) {
    private val currentUrl = AtomicReference<String?>(null)

    fun onPage(url: String?) {
        if (!url.isNullOrBlank()) currentUrl.set(url)
    }

    fun isTrustedPage(): Boolean {
        val host = runCatching { Uri.parse(currentUrl.get()).host }.getOrNull()
            ?.lowercase(Locale.ROOT)
            ?: return false
        return trustedDomains.any { domain -> host == domain || host.endsWith(".$domain") }
    }
}
