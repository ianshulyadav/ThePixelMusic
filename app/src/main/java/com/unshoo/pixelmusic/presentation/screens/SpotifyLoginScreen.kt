@file:OptIn(
    ExperimentalMaterial3ExpressiveApi::class,
    ExperimentalMaterial3Api::class,
    ExperimentalLayoutApi::class,
)

package com.unshoo.pixelmusic.presentation.screens

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imeAnimationTarget
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.unshoo.pixelmusic.R
import com.unshoo.pixelmusic.data.spotify.SpotifyLoginUrls
import com.unshoo.pixelmusic.presentation.viewmodel.SpotifyLoginViewModel

private val SpotifyGreen = Color(0xFF1DB954)

private fun clearSpotifyWebViewCookies() {
    runCatching {
        val cm = CookieManager.getInstance()
        for (domain in listOf("https://spotify.com", "https://accounts.spotify.com", "https://open.spotify.com")) {
            val cookies = cm.getCookie(domain) ?: continue
            for (cookie in cookies.split(";")) {
                val name = cookie.substringBefore("=").trim()
                if (name.isNotEmpty()) {
                    cm.setCookie(domain, "$name=; Expires=Thu, 01 Jan 1970 00:00:00 GMT; path=/")
                }
            }
        }
        cm.flush()
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun SpotifyLoginScreen(
    onBackClick: () -> Unit,
    onConnected: () -> Unit = onBackClick,
    viewModel: SpotifyLoginViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current
    val isConnected by viewModel.isConnected.collectAsStateWithLifecycle()
    val step by viewModel.step.collectAsStateWithLifecycle()

    var isLoading by remember { mutableStateOf(true) }
    var loadProgress by remember { mutableIntStateOf(0) }
    var isVerifying by remember { mutableStateOf(false) }
    var captured by remember { mutableStateOf(false) }
    var automaticCheckAttempted by remember { mutableStateOf(false) }
    var showManualDialog by remember { mutableStateOf(false) }
    var manualCookie by remember { mutableStateOf("") }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    fun handleOutcome(outcome: SpotifyLoginViewModel.Outcome) {
        isVerifying = false
        when (outcome) {
            SpotifyLoginViewModel.Outcome.CONNECTED -> Unit
            is SpotifyLoginViewModel.Outcome.Stopped -> {
                captured = false
                Toast.makeText(context, outcome.reason, Toast.LENGTH_LONG).show()
            }
            SpotifyLoginViewModel.Outcome.SESSION_REFUSED -> {
                captured = false
                Toast.makeText(
                    context,
                    "Spotify refused this session cookie. Please sign in again.",
                    Toast.LENGTH_LONG,
                ).show()
            }
            SpotifyLoginViewModel.Outcome.FAILED -> {
                captured = false
                Toast.makeText(
                    context,
                    "Could not complete Spotify sign-in.",
                    Toast.LENGTH_LONG,
                ).show()
            }
        }
    }

    fun useAnotherAccount() {
        automaticCheckAttempted = false
        captured = false
        isVerifying = false
        isLoading = true
        loadProgress = 0
        clearSpotifyWebViewCookies()
        viewModel.resetToBrowser(clearSession = true)
    }

    BackHandler(enabled = step != SpotifyLoginViewModel.Step.Browser) {
        when (step) {
            SpotifyLoginViewModel.Step.Checking -> Unit
            is SpotifyLoginViewModel.Step.Confirm -> useAnotherAccount()
            SpotifyLoginViewModel.Step.Browser -> onBackClick()
        }
    }

    fun extractSpDcFromCookies(): String? {
        val cookieManager = CookieManager.getInstance()
        val candidates = listOf(
            "https://accounts.spotify.com",
            "https://open.spotify.com",
            "https://.spotify.com",
        )
        for (url in candidates) {
            val raw = cookieManager.getCookie(url) ?: continue
            val match = Regex("""(?:^|;\s*)sp_dc=([^;]+)""").find(raw)
            val value = match?.groupValues?.get(1)?.trim()
            if (!value.isNullOrBlank()) return value
        }
        return null
    }

    fun tryCaptureSpDc(sourceUrl: String? = null, force: Boolean = false) {
        if (captured || isVerifying) return
        if (!force && (automaticCheckAttempted || !SpotifyLoginUrls.isPostAuth(sourceUrl))) return
        val value = extractSpDcFromCookies()
        if (value.isNullOrBlank()) {
            if (force) {
                Toast.makeText(
                    context,
                    "No Spotify session found yet. Complete sign-in first.",
                    Toast.LENGTH_SHORT,
                ).show()
            }
            return
        }
        automaticCheckAttempted = true
        captured = true
        isVerifying = true
        viewModel.saveSpdc(value, ::handleOutcome)
    }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.stopLoading()
            webViewRef?.destroy()
            webViewRef = null
        }
    }

    val density = LocalDensity.current
    val imeTargetPx = WindowInsets.imeAnimationTarget.getBottom(density)
    var restingHeightPx by remember { mutableIntStateOf(0) }
    var restingWidthPx by remember { mutableIntStateOf(0) }
    var currentHeightPx by remember { mutableIntStateOf(0) }
    var keyboardClearancePx by remember { mutableIntStateOf(0) }
    LaunchedEffect(imeTargetPx, currentHeightPx, restingHeightPx) {
        val alreadyResizedPx = (restingHeightPx - currentHeightPx).coerceAtLeast(0)
        val wanted = (imeTargetPx - alreadyResizedPx).coerceAtLeast(0)
        if (wanted != keyboardClearancePx) {
            kotlinx.coroutines.delay(if (wanted == 0) 0L else 90L)
            keyboardClearancePx = wanted
        }
    }

    if (step != SpotifyLoginViewModel.Step.Browser) {
        val checking = step == SpotifyLoginViewModel.Step.Checking
        Scaffold(contentWindowInsets = WindowInsets.safeDrawing) { insets ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(insets),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    IconButton(
                        onClick = { if (!checking) useAnotherAccount() },
                        enabled = !checking,
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.auth_cd_back),
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    Icon(
                        painter = painterResource(R.drawable.pm_logo),
                        contentDescription = null,
                        modifier = Modifier.size(32.dp),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = stringResource(R.string.yt_login_brand),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.weight(1f))
                    Spacer(Modifier.width(48.dp))
                }
                when (val current = step) {
                    is SpotifyLoginViewModel.Step.Confirm -> {
                        ConfirmSpotifyAccount(
                            state = current,
                            onContinue = {
                                Toast.makeText(
                                    context,
                                    R.string.spotify_login_connected,
                                    Toast.LENGTH_SHORT,
                                ).show()
                                onConnected()
                            },
                            onUseAnotherAccount = ::useAnotherAccount,
                        )
                    }
                    else -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
                        ) {
                            CircularProgressIndicator()
                            Text(
                                text = stringResource(R.string.spotify_login_checking),
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            }
        }
        return
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { size ->
                if (size.width != restingWidthPx) {
                    restingWidthPx = size.width
                    restingHeightPx = size.height
                } else if (size.height > restingHeightPx) {
                    restingHeightPx = size.height
                }
                currentHeightPx = size.height
            }
            .padding(bottom = with(density) { keyboardClearancePx.toDp() }),
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_spotify),
                            contentDescription = null,
                            tint = SpotifyGreen,
                            modifier = Modifier.size(22.dp),
                        )
                        Text(
                            text = "Connect Spotify",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(SpotifyLoginUrls.LOGIN_URL))
                            runCatching { context.startActivity(intent) }
                        },
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = "Open in browser",
                        )
                    }
                    IconButton(onClick = { webViewRef?.reload() }) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Reload",
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
                windowInsets = WindowInsets.statusBars,
            )
        },
        bottomBar = {
            Surface(
                tonalElevation = 3.dp,
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (isVerifying) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.5.dp,
                                color = SpotifyGreen,
                            )
                            Text(
                                text = "Verifying Spotify session…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Button(
                                onClick = { tryCaptureSpDc(force = true) },
                                shape = RoundedCornerShape(18.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = SpotifyGreen,
                                    contentColor = Color.Black,
                                ),
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Check login", fontWeight = FontWeight.SemiBold)
                            }
                            FilledTonalButton(
                                onClick = {
                                    manualCookie = ""
                                    showManualDialog = true
                                },
                                shape = RoundedCornerShape(18.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ContentPaste,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Paste")
                            }
                        }
                        if (isConnected) {
                            OutlinedButton(
                                onClick = {
                                    viewModel.clearConnection()
                                    automaticCheckAttempted = false
                                    captured = false
                                    clearSpotifyWebViewCookies()
                                    webViewRef?.loadUrl(SpotifyLoginUrls.LOGIN_URL)
                                    Toast.makeText(context, "Spotify disconnected", Toast.LENGTH_SHORT).show()
                                },
                                shape = RoundedCornerShape(18.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Logout,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Disconnect Spotify")
                            }
                        }
                    }
                }
            }
        },
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    WebView(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT,
                        )
                        isFocusable = true
                        isFocusableInTouchMode = true
                        setBackgroundColor(android.graphics.Color.parseColor("#121212"))
                        webViewRef = this
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.databaseEnabled = true
                        settings.javaScriptCanOpenWindowsAutomatically = true
                        settings.loadWithOverviewMode = true
                        settings.useWideViewPort = true
                        settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                        settings.userAgentString =
                            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"

                        val cm = CookieManager.getInstance()
                        cm.setAcceptCookie(true)
                        cm.setAcceptThirdPartyCookies(this, true)

                        webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                loadProgress = newProgress
                                isLoading = newProgress < 100
                            }
                        }

                        webViewClient = object : WebViewClient() {
                            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                super.onPageStarted(view, url, favicon)
                                isLoading = true
                                tryCaptureSpDc(sourceUrl = url)
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                super.onPageFinished(view, url)
                                isLoading = false
                                cm.flush()
                                tryCaptureSpDc(sourceUrl = url)
                            }

                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                request: WebResourceRequest?,
                            ): Boolean {
                                val target = request?.url?.toString()
                                tryCaptureSpDc(sourceUrl = target)
                                return false
                            }
                        }

                        // WebView cookies are shared with other sign-in screens.
                        loadUrl(SpotifyLoginUrls.LOGIN_URL)
                    }
                },
                onRelease = {
                    if (webViewRef === it) webViewRef = null
                    it.stopLoading()
                    it.destroy()
                },
            )

            if (isLoading && loadProgress in 1..99) {
                LinearProgressIndicator(
                    progress = { loadProgress / 100f },
                    color = SpotifyGreen,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .align(Alignment.TopCenter),
                )
            }
        }
    }

    if (showManualDialog) {
        AlertDialog(
            onDismissRequest = { showManualDialog = false },
            title = { Text("Paste Spotify sp_dc cookie") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Sign in to open.spotify.com in a browser, copy the sp_dc cookie value, and paste it below. It is encrypted on-device using Android Keystore.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = manualCookie,
                        onValueChange = { manualCookie = it },
                        label = { Text("sp_dc value") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    TextButton(
                        onClick = {
                            val clip = clipboard.getText()?.text.orEmpty().trim()
                            if (clip.isNotBlank()) manualCookie = clip
                        },
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContentPaste,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Paste from clipboard")
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val trimmed = manualCookie.trim()
                        if (trimmed.isNotBlank()) {
                            showManualDialog = false
                            captured = true
                            isVerifying = true
                            viewModel.saveSpdc(trimmed, ::handleOutcome)
                        }
                    },
                    enabled = manualCookie.isNotBlank(),
                ) {
                    Text("Connect")
                }
            },
            dismissButton = {
                TextButton(onClick = { showManualDialog = false }) {
                    Text("Cancel")
                }
            },
        )
    }
}

@Composable
private fun ConfirmSpotifyAccount(
    state: SpotifyLoginViewModel.Step.Confirm,
    onContinue: () -> Unit,
    onUseAnotherAccount: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val fallback = painterResource(R.drawable.ic_spotify)
    val rosette = MaterialShapes.Cookie9Sided.toShape()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .widthIn(max = 440.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Box(
                    modifier = Modifier
                        .size(156.dp)
                        .background(colors.primaryContainer, rosette),
                )
                AsyncImage(
                    model = state.avatarUrl?.takeIf { it.isNotBlank() },
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    fallback = fallback,
                    error = fallback,
                    placeholder = fallback,
                    modifier = Modifier
                        .size(116.dp)
                        .clip(CircleShape),
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                        .size(42.dp)
                        .background(colors.surface, CircleShape)
                        .padding(4.dp)
                        .background(colors.primary, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        tint = colors.onPrimary,
                    )
                }
            }
            Text(
                text = stringResource(R.string.spotify_login_ready),
                color = colors.primary,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = state.displayName?.takeIf { it.isNotBlank() } ?: "Spotify",
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(R.string.spotify_login_confirm),
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodyLarge,
                color = colors.onSurfaceVariant,
            )
        }
        Button(
            onClick = onContinue,
            modifier = Modifier
                .widthIn(max = 440.dp)
                .fillMaxWidth()
                .heightIn(min = 56.dp),
        ) {
            Text(
                text = stringResource(R.string.yt_login_continue),
                style = MaterialTheme.typography.titleMedium,
            )
            Spacer(Modifier.width(12.dp))
            Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null)
        }
        TextButton(
            onClick = onUseAnotherAccount,
            modifier = Modifier.padding(vertical = 8.dp),
        ) {
            Text(stringResource(R.string.yt_login_another))
        }
    }
}
