// Adapted from Mochy Music 10.2.2 (87696b2), GPL-3.0. See THIRD_PARTY_NOTICES.md.
package com.unshoo.pixelmusic.presentation.screens.lossless

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.net.Uri
import android.os.Message
import android.webkit.*
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.datastore.preferences.core.edit
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.unshoo.pixelmusic.R
import com.unshoo.pixelmusic.data.lossless.LosslessStreamResolver
import com.unshoo.pixelmusic.data.lossless.SourceCheckService
import com.unshoo.pixelmusic.data.lossless.applemusic.AppleMusicAudioProvider
import com.unshoo.pixelmusic.data.lossless.applemusic.AppleMusicProvider
import com.unshoo.pixelmusic.data.lossless.applemusic.AppleSignIn
import com.unshoo.pixelmusic.data.lossless.constants.*
import com.unshoo.pixelmusic.data.preferences.dataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException

private const val PLAYER_STATE = """
(function() {
  if (location.origin !== 'https://music.apple.com') return null;
  try {
    var m = window.MusicKit && MusicKit.getInstance();
    return m ? {dev: m.developerToken || '', user: m.musicUserToken || ''} : null;
  } catch (e) { return null; }
})()
"""

@SuppressLint("SetJavaScriptEnabled")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AppleMusicLoginSheet(switchAccount: Boolean, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var player by remember { mutableStateOf<WebView?>(null) }
    var popup by remember { mutableStateOf<WebView?>(null) }
    var host by remember { mutableStateOf("music.apple.com") }
    var media by remember { mutableStateOf<String?>(null) }
    var developer by remember { mutableStateOf<String?>(null) }
    var verifying by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    var retry by remember { mutableIntStateOf(0) }

    fun accept(user: String?, dev: String?) {
        dev?.takeIf(AppleMusicProvider::isLiveDeveloperToken)?.let { developer = it }
        AppleSignIn.userToken(user)?.let { media = it }
    }

    LaunchedEffect(media, developer, retry) {
        val user = media ?: return@LaunchedEffect
        error = false
        verifying = true
        try {
            // Give the web player time to publish its own developer token before a network refresh.
            if (developer == null) delay(1800)
            val live = developer
            val verified = withContext(Dispatchers.IO) { AppleSignIn.verify(user, live) }
            if (verified == null) {
                error = true
                return@LaunchedEffect
            }
            context.dataStore.edit {
                it[AppleMusicMediaUserTokenKey] = user
                it[AppleMusicDevTokenKey] = verified
                it[AppleMusicSourceEnabledKey] = true
                it[LosslessStreamingEnabledKey] = true
            }
            SourceCheckService.invalidate(AudioSourceType.APPLE)
            AppleMusicAudioProvider.clearStorefrontCache()
            LosslessStreamResolver.clearAll()
            Toast.makeText(context, R.string.lossless_applemusic_login_success, Toast.LENGTH_SHORT).show()
            onDismiss()
        } catch (_: IOException) {
            error = true
        } finally {
            verifying = false
        }
    }

    fun WebView.configure(child: Boolean) {
        settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            setSupportMultipleWindows(true)
            useWideViewPort = true
            builtInZoomControls = true
            displayZoomControls = false
            userAgentString = userAgentString.replace("; wv", "").replace(Regex("""\s?Version/\d+(\.\d+)*"""), "")
        }
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
        webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
                request.isForMainFrame && !AppleSignIn.canNavigate(request.url.toString())

            override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                if (child || popup == null) host = url?.let { Uri.parse(it).host } ?: "apple.com"
            }

            override fun onReceivedError(view: WebView, request: WebResourceRequest, failure: WebResourceError) {
                if (request.isForMainFrame) error = true
            }

            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                if (child || !AppleSignIn.isMusicApi(request.url.toString())) return null
                val headers = request.requestHeaders
                val user = headers.entries.firstOrNull { it.key.equals("media-user-token", true) }?.value
                val dev = headers.entries.firstOrNull { it.key.equals("authorization", true) }
                    ?.value?.substringAfter(' ')
                if (user != null || dev != null) view.post {
                    if (player === view && AppleSignIn.isPlayer(view.url)) accept(user, dev)
                }
                return null
            }
        }
        webChromeClient = object : WebChromeClient() {
            override fun onCreateWindow(view: WebView, dialog: Boolean, gesture: Boolean, message: Message): Boolean {
                if (!gesture || child || popup != null || !AppleSignIn.isPlayer(view.url)) return false
                val transport = message.obj as? WebView.WebViewTransport ?: return false
                val window = WebView(view.context).apply { configure(true) }
                popup = window
                transport.webView = window
                message.sendToTarget()
                return true
            }

            override fun onCloseWindow(window: WebView) {
                if (window === popup) {
                    host = player?.url?.let { Uri.parse(it).host } ?: "music.apple.com"
                    popup = null
                }
            }

            override fun onPermissionRequest(request: PermissionRequest) {
                val mediaId = PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID
                if (!child && AppleSignIn.isPlayer(request.origin.toString()) && mediaId in request.resources) {
                    request.grant(arrayOf(mediaId))
                } else request.deny()
            }
        }
    }

    LaunchedEffect(player, lifecycle) {
        val view = player ?: return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                delay(1500)
                if (!AppleSignIn.isPlayer(view.url) || popup != null || verifying) continue
                view.evaluateJavascript(PLAYER_STATE) { raw ->
                    if (player !== view || !AppleSignIn.isPlayer(view.url)) return@evaluateJavascript
                    val state = runCatching { JSONObject(raw) }.getOrNull()
                    val cookie = CookieManager.getInstance().getCookie(AppleSignIn.ORIGIN)?.split(';')
                        ?.firstOrNull { it.substringBefore('=').trim().equals("media-user-token", true) }
                        ?.substringAfter('=')?.let { Uri.decode(it) }
                    accept(AppleSignIn.userToken(state?.optString("user")) ?: cookie, state?.optString("dev"))
                }
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        sheetGesturesEnabled = false,
        dragHandle = null,
    ) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.94f).imePadding()) {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.lossless_applemusic_login), style = MaterialTheme.typography.titleMedium)
                    Text(host, style = MaterialTheme.typography.bodySmall)
                }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.module_close)) }
            }
            if (verifying) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (error) {
                Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.apple_check_failed), Modifier.weight(1f))
                    TextButton(onClick = {
                        error = false
                        if (media == null) (popup ?: player)?.reload() else retry++
                    }) { Text(stringResource(R.string.module_retry)) }
                }
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                AndroidView(
                    factory = { ctx -> WebView(ctx).apply {
                        player = this
                        configure(false)
                        if (switchAccount) AppleSignIn.clearWebSession()
                        loadUrl(AppleSignIn.START)
                    } },
                    modifier = Modifier.fillMaxSize(),
                    onRelease = { player = null; it.stopLoading(); it.destroy() },
                )
                popup?.let { window ->
                    key(window) {
                        AndroidView(
                            factory = { window },
                            modifier = Modifier.fillMaxSize(),
                            onRelease = { it.stopLoading(); it.destroy() },
                        )
                    }
                }
            }
        }
        BackHandler {
            val active = popup ?: player
            when {
                active?.canGoBack() == true -> active.goBack()
                popup != null -> {
                    host = player?.url?.let { Uri.parse(it).host } ?: "music.apple.com"
                    popup = null
                }
                else -> onDismiss()
            }
        }
    }
}
