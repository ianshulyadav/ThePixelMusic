package com.unshoo.pixelmusic.presentation.screens.lossless

import java.net.URI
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
        val uri = runCatching { URI(currentUrl.get() ?: return false) }.getOrNull()
            ?: return false
        if (!uri.scheme.equals("https", ignoreCase = true)) return false
        val host = uri.host?.lowercase(Locale.ROOT) ?: return false
        return trustedDomains.any { domain ->
            val normalized = domain.lowercase(Locale.ROOT)
            host == normalized || host.endsWith(".$normalized")
        }
    }
}
