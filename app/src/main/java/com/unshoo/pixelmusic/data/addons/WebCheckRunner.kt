// Adapted from Mochy Music 10.2.2 (87696b2), GPL-3.0. See THIRD_PARTY_NOTICES.md.
package com.unshoo.pixelmusic.data.addons

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import timber.log.Timber
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

internal object WebCheckRunner {
    private const val PAGE = "https://monochrome.st/challenge"
    private const val FIELD = "cf-turnstile-response"
    // long enough to open the app and tap once the card shows, the module itself only waits a few seconds for it
    private const val TimeoutMs = 90_000L
    // with no screen to show the card on, a check that hasn't passed by itself by now won't
    private const val QuietTimeoutMs = 20_000L
    private const val PollMs = 400L
    // Measure the live Turnstile container, never the browser viewport or an error page.
    private const val ShownHeightPx = 8

    // the size of cloudflare's check box, so the page lays out the same with or without a screen showing it
    const val CardWidthDp = 300
    const val CardHeightDp = 70

    /** the check running now; the card shows its view while [needsTap] */
    class Running(val view: WebView) {
        var needsTap by mutableStateOf(false)
            internal set
    }

    private val current = MutableStateFlow<Running?>(null)
    val running: StateFlow<Running?> = current.asStateFlow()

    // how many screens can show the card right now, set by the card's host while its activity is started
    private val screensCount = AtomicInteger(0)
    private val screens: Int get() = screensCount.get()

    private val main = Handler(Looper.getMainLooper())
    private val oneAtATime = Any()

    fun screenShowing(showing: Boolean) {
        screensCount.updateAndGet { (it + if (showing) 1 else -1).coerceAtLeast(0) }
    }

    /** blocks until the challenge gives its token, fails or runs out of time; never on the main thread, which the webview runs on */
    fun run(context: Context): String? {
        if (Looper.myLooper() == Looper.getMainLooper()) return null
        synchronized(oneAtATime) {
            val token = CompletableFuture<String?>()
            main.post { start(context.applicationContext, token) }
            val result = runCatching { token.get(TimeoutMs, TimeUnit.MILLISECONDS) }.getOrNull()
            main.post(::finish)
            Timber.tag(Tag).i("Monochrome check %s", if (result != null) "passed" else "didn't pass")
            return result
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun start(context: Context, token: CompletableFuture<String?>) {
        val view = runCatching { WebView(context) }.getOrNull()
        if (view == null) {
            token.complete(null)
            return
        }
        view.settings.allowFileAccess = false
        view.settings.allowContentAccess = false
        view.settings.useWideViewPort = false
        view.settings.loadWithOverviewMode = false
        view.settings.javaScriptEnabled = true
        view.settings.domStorageEnabled = true
        view.settings.userAgentString += " " + MonochromeInstancePool.USER_AGENT
        view.setBackgroundColor(Color.TRANSPARENT)
        // cloudflare's box is a frame from its own site, which keeps its cookie like it would in a browser
        CookieManager.getInstance().setAcceptThirdPartyCookies(view, true)
        // a link on the check (cloudflare's privacy page) stays out of this little view
        view.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView, url: String?) {
                if (url != PAGE || token.isDone) return
                // The challenge page has no viewport declaration. Prevent mobile browsers from
                // shrinking a 980px desktop layout into the 300dp Turnstile slot.
                view.evaluateJavascript(
                    """(function(){
                        if (document.querySelector('meta[name=viewport]')) return;
                        var m=document.createElement('meta');
                        m.name='viewport';
                        m.content='width=device-width,initial-scale=1';
                        document.head.appendChild(m);
                    })()""", null
                )
            }

            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                if (request.isForMainFrame) token.complete(null)
            }

            override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, response: android.webkit.WebResourceResponse) {
                if (request.isForMainFrame) token.complete(null)
            }

            override fun onRenderProcessGone(view: WebView, detail: android.webkit.RenderProcessGoneDetail): Boolean {
                token.complete(null)
                return true
            }

            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = request.isForMainFrame
        }
        // laid out at the card's size before any screen shows it, so the check runs with the app closed too
        val density = context.resources.displayMetrics.density
        val width = (CardWidthDp * density).toInt()
        val height = (CardHeightDp * density).toInt()
        view.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY))
        view.layout(0, 0, width, height)

        val running = Running(view)
        current.value = running
        view.loadUrl(PAGE)
        poll(running, token, SystemClock.elapsedRealtime())
    }

    private fun poll(running: Running, token: CompletableFuture<String?>, startedAt: Long) {
        if (token.isDone || current.value !== running) return
        running.view.evaluateJavascript(readScript(FIELD)) { result ->
            if (token.isDone || current.value !== running) return@evaluateJavascript
            val reading = runCatching { JSONArray(result) }.getOrNull()
            val found = reading?.optString(0).orEmpty()
            if (found.isNotEmpty() && running.view.url == PAGE) {
                token.complete(found)
                return@evaluateJavascript
            }
            if (reading != null && running.view.url == PAGE) {
                running.needsTap = reading.optInt(1) > ShownHeightPx
            }
            val waited = SystemClock.elapsedRealtime() - startedAt
            // nobody can tap it with the app out of sight, so the module tries again later instead of holding a webview
            if (screens == 0 && waited > QuietTimeoutMs) {
                token.complete(null)
                return@evaluateJavascript
            }
            main.postDelayed({ poll(running, token, startedAt) }, PollMs)
        }
    }

    // the token field's value and how tall the page is, as [token, height]
    private fun readScript(field: String): String {
        val name = JSONObject.quote(field)
        return "(function(){var f=document.getElementsByName($name)[0];var w=document.getElementById('w');return [f?f.value:'',w?w.getBoundingClientRect().height:0];})()"
    }

    // the card lets go of the view first, then it's destroyed, a webview kept around costs tens of megabytes
    private fun finish() {
        val running = current.value ?: return
        current.value = null
        main.postDelayed({
            (running.view.parent as? ViewGroup)?.removeView(running.view)
            running.view.destroy()
        }, 300)
    }

    private const val Tag = "WebCheck"
}
