package com.unshoo.pixelmusic.presentation.screens.youtube

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.net.Uri
import android.webkit.*
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.webkit.WebViewCompat
import com.unshoo.pixelmusic.data.remote.youtube.ChannelLabel
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewFeature
import coil.compose.AsyncImage
import com.unshoo.pixelmusic.R
import com.unshoo.pixelmusic.ui.theme.ActualGoogleSansRounded
import com.unshoo.pixelmusic.data.remote.youtube.Constants
import org.json.JSONObject
import kotlinx.coroutines.launch
import unshoo.ianshulyadav.pixelmusic.innertube.PlaybackAuthState

@Composable
fun AuthScreen(onBack: () -> Unit, authViewModel: AuthViewModel = hiltViewModel()) {
    val step by authViewModel.login.collectAsStateWithLifecycle()
    val channels by authViewModel.channels.collectAsStateWithLifecycle(initialValue = null)
    var adding by rememberSaveable { mutableStateOf(false) }
    val hasAccounts = !channels.isNullOrEmpty()
    val signingIn = step == LoginStep.Browser && channels != null && (!hasAccounts || adding)
    val chooseAccount = {
        adding = false
        authViewModel.returnToBrowser()
    }
    val context = LocalContext.current
    var browser by remember { mutableStateOf<WebView?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    val saving = step == LoginStep.Saving || step == LoginStep.Connected
    val back = {
        val web = browser
        if (!saving) {
            when {
                signingIn && web?.canGoBack() == true -> web.goBack()
                authViewModel.backToChannels() -> Unit
                hasAccounts && (adding || step != LoginStep.Browser) -> chooseAccount()
                else -> onBack()
            }
        }
    }
    BackHandler { back() }
    LaunchedEffect(step) {
        if (step == LoginStep.Connected) {
            Toast.makeText(context, R.string.ui_message_successfully_logged_in, Toast.LENGTH_SHORT).show()
            onBack()
        }
    }

    Scaffold(modifier = Modifier.imePadding(), contentWindowInsets = WindowInsets.safeDrawing) { insets ->
        Column(Modifier.fillMaxSize().padding(insets)) {
            if (signingIn) {
                Column(
                    Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer)
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(stringResource(R.string.yt_login_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontFamily = ActualGoogleSansRounded, fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary, textAlign = TextAlign.Center)
                    Text(stringResource(R.string.yt_login_note),
                        style = MaterialTheme.typography.bodyMedium,
                        fontFamily = ActualGoogleSansRounded, fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                }
            } else Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                IconButton(onClick = back, enabled = !saving) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.auth_cd_back))
                }
                Spacer(Modifier.weight(1f))
                Icon(painterResource(R.drawable.pm_logo), null, Modifier.size(32.dp),
                    tint = MaterialTheme.colorScheme.primary)
                Text(stringResource(R.string.yt_login_brand), style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold)
                Spacer(Modifier.weight(1f))
                Spacer(Modifier.width(48.dp))
            }
            when (val current = step) {
                LoginStep.Browser -> if (channels == null) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                } else if (!signingIn) {
                    ChannelPicker(channels.orEmpty(), authViewModel::selectChannel,
                        authViewModel::forgetChannel, onAdd = { adding = true })
                } else key(attempt) {
                    LoginBrowser(
                        onBrowser = { browser = it },
                        onVerify = authViewModel::verify,
                        onRetry = { attempt++ }
                    )
                }
                is LoginStep.PickChannel -> YouTubeChannelPicker(current, authViewModel::chooseChannel, chooseAccount)
                is LoginStep.Confirm -> ConfirmChannel(current, authViewModel::connect) {
                    if (!authViewModel.backToChannels()) chooseAccount()
                }
                else -> Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically)
                ) {
                    if (current == LoginStep.VerificationFailed) {
                        Text(stringResource(R.string.yt_login_profile_error), textAlign = TextAlign.Center)
                        Button(onClick = authViewModel::checkProfile) { Text(stringResource(R.string.action_try_again)) }
                        TextButton(onClick = { if (!authViewModel.backToChannels()) chooseAccount() }) {
                            Text(stringResource(R.string.auth_cd_back))
                        }
                    } else {
                        CircularProgressIndicator()
                        Text(stringResource(if (saving) R.string.auth_connecting else R.string.yt_login_checking),
                            textAlign = TextAlign.Center)
                    }
                }
            }
        }
    }
}

@Composable
private fun ChannelPicker(
    channels: List<ChannelLabel>,
    onSelect: (String) -> Unit,
    onForget: (String) -> Unit,
    onAdd: () -> Unit,
) {
    var removing by remember { mutableStateOf<ChannelLabel?>(null) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(stringResource(R.string.yt_accounts), style = MaterialTheme.typography.headlineMedium)
        Text(stringResource(R.string.yt_shared_library), style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        channels.forEach { channel ->
            val active = channel.id == "active"
            Surface(onClick = { onSelect(channel.id) },
                shape = MaterialTheme.shapes.large,
                color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer) {
                Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    val logo = painterResource(R.drawable.ic_youtube_music)
                    AsyncImage(channel.avatar.ifBlank { null }, null, Modifier.size(48.dp).clip(CircleShape),
                        fallback = logo, error = logo, contentScale = ContentScale.Crop)
                    Column(Modifier.weight(1f)) {
                        Text(channel.name.ifBlank { stringResource(R.string.yt_login_ready) },
                            style = MaterialTheme.typography.titleMedium)
                        if (channel.handle.isNotBlank()) Text(channel.handle, style = MaterialTheme.typography.bodyMedium)
                        if (active) Text(stringResource(R.string.yt_switch_channel),
                            style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    }
                    if (active) Icon(Icons.AutoMirrored.Rounded.ArrowForward, stringResource(R.string.yt_switch_channel))
                    else IconButton(onClick = { removing = channel }) {
                        Icon(Icons.Rounded.Close, stringResource(R.string.yt_remove))
                    }
                }
            }
        }
        Button(onClick = onAdd, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
            Icon(Icons.Rounded.PersonAdd, null)
            Spacer(Modifier.width(10.dp))
            Text(stringResource(R.string.yt_add))
        }
    }
    removing?.let { channel ->
        AlertDialog(onDismissRequest = { removing = null },
            title = { Text(stringResource(R.string.yt_remove)) },
            text = { Text(stringResource(R.string.yt_remove_detail, channel.name)) },
            confirmButton = { TextButton(onClick = { removing = null; onForget(channel.id) }) {
                Text(stringResource(R.string.yt_remove))
            } },
            dismissButton = { TextButton(onClick = { removing = null }) {
                Text(stringResource(android.R.string.cancel))
            } })
    }
}

@Composable
private fun YouTubeChannelPicker(
    options: LoginStep.PickChannel,
    onSelect: (Int) -> Unit,
    onCancel: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(stringResource(R.string.yt_choose_channel), style = MaterialTheme.typography.headlineMedium,
            fontFamily = ActualGoogleSansRounded, fontWeight = FontWeight.Bold)
        Text(stringResource(if (options.channels.size == 1) R.string.yt_only_channel else R.string.yt_channel_hint),
            color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        options.channels.forEachIndexed { index, channel ->
            val current = options.current == index
            Surface(onClick = { if (current) onCancel() else onSelect(index) },
                color = if (current) colors.primaryContainer else colors.surfaceContainer,
                shape = MaterialTheme.shapes.large) {
                Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    val logo = painterResource(R.drawable.ic_youtube_music)
                    AsyncImage(channel.avatar, null, Modifier.size(52.dp).clip(CircleShape),
                        placeholder = logo, fallback = logo, error = logo, contentScale = ContentScale.Crop)
                    Column(Modifier.weight(1f)) {
                        Text(channel.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        channel.handle?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                        Text(stringResource(if (channel.pageId == null) R.string.yt_personal else R.string.yt_brand),
                            style = MaterialTheme.typography.labelMedium, color = colors.primary)
                    }
                    if (current) Icon(Icons.Rounded.Check, stringResource(R.string.yt_current))
                    else Icon(Icons.AutoMirrored.Rounded.ArrowForward, null)
                }
            }
        }
        TextButton(onClick = onCancel) { Text(stringResource(R.string.yt_login_another)) }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ConfirmChannel(state: LoginStep.Confirm, connect: () -> Unit, changeAccount: () -> Unit) {
    val profile = state.profile
    val colors = MaterialTheme.colorScheme
    val fallback = painterResource(R.drawable.ic_youtube_music)
    val rosette = MaterialShapes.Cookie9Sided.toShape()
    Column(
        Modifier.fillMaxSize().padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            Modifier.weight(1f).widthIn(max = 440.dp).fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Box(Modifier.size(156.dp).background(colors.primaryContainer, rosette))
                AsyncImage(
                    model = profile.thumbnailUrl, contentDescription = null, contentScale = ContentScale.Crop,
                    fallback = fallback, error = fallback, placeholder = fallback,
                    modifier = Modifier.size(116.dp).clip(CircleShape)
                )
                Box(Modifier.align(Alignment.BottomEnd).padding(8.dp).size(42.dp)
                    .background(colors.surface, CircleShape).padding(4.dp).background(colors.primary, CircleShape),
                    contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Check, null, tint = colors.onPrimary)
                }
            }
            Text(stringResource(R.string.yt_login_ready), color = colors.primary,
                style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            Text(profile.name, style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center)
            profile.channelHandle?.takeUnless { it == profile.name }?.let {
                Text(it, style = MaterialTheme.typography.titleMedium, color = colors.onSurfaceVariant)
            }
            Text(
                stringResource(if (state.saveFailed) R.string.ui_message_couldn_t_save_your_youtube_music_sign_in else R.string.yt_login_confirm),
                textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge,
                color = if (state.saveFailed) colors.error else colors.onSurfaceVariant
            )
        }
        Button(onClick = connect, modifier = Modifier.widthIn(max = 440.dp).fillMaxWidth().heightIn(min = 56.dp)) {
            Text(stringResource(R.string.yt_login_continue), style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.width(12.dp))
            Icon(Icons.AutoMirrored.Rounded.ArrowForward, null)
        }
        TextButton(onClick = changeAccount, modifier = Modifier.padding(vertical = 8.dp)) {
            Text(stringResource(R.string.yt_login_another))
        }
    }
}

private fun isMusicPage(url: String?): Boolean {
    val page = url?.let(Uri::parse) ?: return false
    return page.scheme == "https" && page.host == "music.youtube.com" && page.port in listOf(-1, 443)
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun ColumnScope.LoginBrowser(
    onBrowser: (WebView?) -> Unit,
    onVerify: (String, String?) -> Unit,
    onRetry: () -> Unit,
) {
    var web by remember { mutableStateOf<WebView?>(null) }
    var progress by remember { mutableIntStateOf(0) }
    var failed by remember { mutableStateOf(false) }
    var revision by remember { mutableIntStateOf(0) }
    var freshProfile by remember { mutableStateOf(false) }
    val isolated = remember { WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE) }

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(web, lifecycle, failed, freshProfile) {
        val view = web ?: return@LaunchedEffect
        if (failed || (isolated && !freshProfile)) return@LaunchedEffect
        val cookies = if (isolated) WebViewCompat.getProfile(view).cookieManager else CookieManager.getInstance()
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            if (freshProfile) launch {
                watchFreshYouTubeSession(
                    sessionReady = {
                        view === web && !failed &&
                            PlaybackAuthState(cookie = cookies.getCookie(Constants.Auth.END_URL)).hasLoginCookie
                    },
                    onStalledRedirect = {
                        // Prefer the channel ID from Music. If redirects keep restarting,
                        // let the account endpoint identify and verify the fresh session.
                        if (view === web && !failed) onVerify("", cookies.getCookie(Constants.Auth.END_URL))
                    }
                )
            }
            watchMusicSignIn(isMusicPage = {
                isMusicPage(view.url)
            }) { allowAccountLookup ->
                val url = view.url
                val request = revision
                view.evaluateJavascript(
                    """
                    (function() {
                      if (location.origin !== 'https://music.youtube.com') return null;
                      function config(key) {
                        var value = window.ytcfg && window.ytcfg.get && window.ytcfg.get(key);
                        return value == null && window.yt && window.yt.config_ ? window.yt.config_[key] : value;
                      }
                      var signedIn = config('LOGGED_IN');
                      return {ready: signedIn === true || signedIn === 'true', dataSyncId: config('DATASYNC_ID') || ''};
                    })()
                    """.trimIndent()
                ) { result ->
                    if (view !== web || request != revision || view.url != url || failed ||
                        !lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
                    ) return@evaluateJavascript
                    val config = runCatching { JSONObject(result.orEmpty()) }.getOrNull()
                    if (config != null) {
                        loginChannelId(config.optBoolean("ready"), config.optString("dataSyncId"),
                            allowAccountLookup)?.let { channel ->
                            onVerify(channel, cookies.getCookie(Constants.Auth.END_URL))
                        }
                    }
                }
            }
        }
    }

    if (failed) {
        Column(Modifier.fillMaxWidth().weight(1f).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text(stringResource(R.string.yt_login_browser_error), textAlign = TextAlign.Center)
            Button(onClick = onRetry, modifier = Modifier.padding(top = 16.dp)) {
                Text(stringResource(R.string.action_try_again))
            }
        }
        return
    }
    if (progress < 100) LinearProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth())
    AndroidView(
        modifier = Modifier.fillMaxWidth().weight(1f),
        factory = { ctx ->
            WebView(ctx).apply {
                if (isolated) WebViewCompat.setProfile(this, "PixelMusicYouTubeLogin")
                web = this
                onBrowser(this)
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
                    WebSettingsCompat.setAlgorithmicDarkeningAllowed(settings, true)
                }
                webChromeClient = object : WebChromeClient() {
                    override fun onProgressChanged(view: WebView, value: Int) { progress = value }
                }
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                        if (!request.isForMainFrame) return false
                        val uri = request.url
                        val host = uri.host.orEmpty()
                        return uri.scheme != "https" || uri.port !in listOf(-1, 443) || !isLoginHost(host)
                    }
                    override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                        revision++
                    }
                    override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                        if (request.isForMainFrame && error.errorCode != ERROR_UNSUPPORTED_SCHEME) failed = true
                    }
                    override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                        failed = true
                        return true
                    }
                }
                if (isolated) {
                    // A new sign-in must not silently reuse the last Google account.
                    val jar = WebViewCompat.getProfile(this).cookieManager
                    // Google and YouTube use different sites during the post-2FA handoff.
                    jar.setAcceptThirdPartyCookies(this, true)
                    jar.removeAllCookies {
                        if (web === this) {
                            freshProfile = !PlaybackAuthState(cookie = jar.getCookie(Constants.Auth.END_URL)).hasLoginCookie
                            if (freshProfile) loadUrl(Constants.Auth.START_URL) else failed = true
                        }
                    }
                } else loadUrl(Constants.Auth.START_URL)
            }
        },
        onRelease = {
            web = null
            onBrowser(null)
            it.destroy()
        }
    )
}
