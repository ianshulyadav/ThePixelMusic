package com.unshoo.pixelmusic.presentation.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Laptop
import androidx.compose.material.icons.rounded.Launch
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.unshoo.pixelmusic.data.sync.relay.CloudflareInstaller
import com.unshoo.pixelmusic.data.sync.relay.RelayAccount
import com.unshoo.pixelmusic.presentation.components.CollapsibleCommonTopBar
import com.unshoo.pixelmusic.presentation.components.MiniPlayerHeight
import com.unshoo.pixelmusic.presentation.jam.Corners
import com.unshoo.pixelmusic.presentation.jam.JamViewModel
import com.unshoo.pixelmusic.presentation.jam.QrCodeUtils
import com.unshoo.pixelmusic.presentation.jam.StyledButton
import com.unshoo.pixelmusic.presentation.jam.StyledCircularProgress
import com.unshoo.pixelmusic.presentation.jam.StyledOutlinedButton
import com.unshoo.pixelmusic.ui.theme.GoogleSansRounded
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private val SuccessGreen = Color(0xFF2E7D32)
private val WarningOrange = Color(0xFFED6C02)
private const val CLOUDFLARE_TOKENS_URL = "https://dash.cloudflare.com/profile/api-tokens"

@Composable
fun JamSetupScreen(
    navController: NavController,
    jamViewModel: JamViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val coroutineScope = rememberCoroutineScope()
    val lazyListState = rememberLazyListState()

    val config by jamViewModel.relayConfig.collectAsStateWithLifecycle()
    val linkState by jamViewModel.relayLinkState.collectAsStateWithLifecycle()
    val relayError by jamViewModel.relayError.collectAsStateWithLifecycle()
    val devices by jamViewModel.linkedDevices.collectAsStateWithLifecycle()

    var tokenText by remember { mutableStateOf("") }
    var linkText by remember { mutableStateOf("") }
    var installStep by remember { mutableStateOf<CloudflareInstaller.Step?>(null) }
    var result by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var showLinkCode by remember { mutableStateOf(false) }

    // Collapsible top bar
    val density = LocalDensity.current
    val statusBarHeight = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val minTopBarHeight = 64.dp + statusBarHeight
    val maxTopBarHeight = 175.dp
    val minTopBarHeightPx = with(density) { minTopBarHeight.toPx() }
    val maxTopBarHeightPx = with(density) { maxTopBarHeight.toPx() }
    val topBarHeight = remember { Animatable(maxTopBarHeightPx) }
    var collapseFraction by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(topBarHeight.value) {
        collapseFraction = 1f - ((topBarHeight.value - minTopBarHeightPx) / (maxTopBarHeightPx - minTopBarHeightPx)).coerceIn(0f, 1f)
    }
    val nestedScrollConnection = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val delta = available.y
                val isScrollingDown = delta < 0
                if (!isScrollingDown && (lazyListState.firstVisibleItemIndex > 0 || lazyListState.firstVisibleItemScrollOffset > 0)) return Offset.Zero
                val previousHeight = topBarHeight.value
                val newHeight = (previousHeight + delta).coerceIn(minTopBarHeightPx, maxTopBarHeightPx)
                val consumed = newHeight - previousHeight
                if (consumed.roundToInt() != 0) coroutineScope.launch { topBarHeight.snapTo(newHeight) }
                val canConsumeScroll = !(isScrollingDown && newHeight == minTopBarHeightPx)
                return if (canConsumeScroll) Offset(0f, consumed) else Offset.Zero
            }
        }
    }
    LaunchedEffect(lazyListState.isScrollInProgress) {
        if (!lazyListState.isScrollInProgress) {
            val shouldExpand = topBarHeight.value > (minTopBarHeightPx + maxTopBarHeightPx) / 2
            val canExpand = lazyListState.firstVisibleItemIndex == 0 && lazyListState.firstVisibleItemScrollOffset == 0
            val target = if (shouldExpand && canExpand) maxTopBarHeightPx else minTopBarHeightPx
            if (topBarHeight.value != target) coroutineScope.launch { topBarHeight.animateTo(target, spring(stiffness = Spring.StiffnessMedium)) }
        }
    }
    val currentTopBarHeightDp = with(density) { topBarHeight.value.toDp() }

    fun install(token: String) {
        result = null
        installStep = CloudflareInstaller.Step.CHECKING_TOKEN
        coroutineScope.launch {
            val r = jamViewModel.installRelay(token) { step -> installStep = step }
            installStep = null
            result = r.fold(
                onSuccess = { tokenText = ""; true to "Your relay is installed. Online Jam is ready!" },
                onFailure = { false to (it.message ?: "Install failed") }
            )
        }
    }

    Box(
        modifier = Modifier
            .nestedScroll(nestedScrollConnection)
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        LazyColumn(
            state = lazyListState,
            contentPadding = PaddingValues(
                top = currentTopBarHeightDp + 8.dp,
                start = 16.dp,
                end = 16.dp,
                bottom = MiniPlayerHeight + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 24.dp
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            item(key = "status") { StatusCard(linkState, relayError, config?.baseUrl) }

            item(key = "guests") {
                InfoRow(
                    title = "Joining a Jam needs ZERO setup",
                    body = "Friends just open your invite link or scan your QR code. Only the host needs a relay, and it's free."
                )
            }

            if (config == null) {
                // ---------------- Install on this device ----------------
                item(key = "install") {
                    Card {
                        Text("Set up your free relay", fontFamily = GoogleSansRounded, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Your relay is a tiny program on your own free Cloudflare account. It passes Jam messages between you and your friends. No card, nothing to maintain.",
                            fontFamily = GoogleSansRounded, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, lineHeight = 17.sp
                        )
                        GuideStep("1", "Open Cloudflare", "Tap the button below. Sign in, or create a free account (no card).")
                        GuideStep("2", "Create a token", "Tap \"Create Token\" → next to \"Edit Cloudflare Workers\" tap \"Use template\". Under Account Resources pick your account, under Zone Resources pick \"All zones\". Tap \"Continue to summary\" → \"Create Token\" → \"Copy\".")
                        GuideStep("3", "Paste & install", "Come back here, tap Paste, then Install. PixelMusic does the rest in about a minute.")
                        StyledOutlinedButton(
                            onClick = {
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(CLOUDFLARE_TOKENS_URL)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                }
                            },
                            shape = Corners.smooth(14.dp, 60),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.Launch, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Open Cloudflare", fontFamily = GoogleSansRounded, fontWeight = FontWeight.Bold)
                        }
                        OutlinedTextField(
                            value = tokenText,
                            onValueChange = { tokenText = it.trim(); result = null },
                            placeholder = { Text("Cloudflare API token", fontSize = 13.sp) },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            shape = Corners.smooth(16.dp, 60),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = MaterialTheme.colorScheme.primary,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            StyledOutlinedButton(
                                onClick = {
                                    val clip = clipboardManager.getText()?.text?.trim()
                                    if (clip.isNullOrBlank()) Toast.makeText(context, "Clipboard is empty", Toast.LENGTH_SHORT).show()
                                    else { tokenText = clip; result = null }
                                },
                                enabled = installStep == null,
                                shape = Corners.smooth(14.dp, 60),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.ContentPaste, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Paste", fontFamily = GoogleSansRounded, fontWeight = FontWeight.Bold)
                            }
                            StyledButton(
                                onClick = { install(tokenText) },
                                enabled = installStep == null && tokenText.isNotBlank(),
                                shape = Corners.smooth(14.dp, 60),
                                modifier = Modifier.weight(1.3f)
                            ) {
                                if (installStep != null) {
                                    StyledCircularProgress(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Installing…", fontFamily = GoogleSansRounded)
                                } else {
                                    Icon(Icons.Rounded.CloudDone, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Install", fontFamily = GoogleSansRounded, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                        installStep?.let { Text(stepLabel(it), fontFamily = GoogleSansRounded, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary) }
                        result?.let { (ok, msg) -> ResultBanner(ok, msg) }
                        Text(
                            "Your token is only used for this install and is never stored or sent anywhere except to Cloudflare. You can delete it in Cloudflare afterwards.",
                            fontFamily = GoogleSansRounded, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // ---------------- Link to an existing relay ----------------
                item(key = "link") {
                    Card {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.Link, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                            Text("Already set up on another device?", fontFamily = GoogleSansRounded, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                        }
                        Text(
                            "On that device open Jam Setup → \"Link another device\" and copy the link code. Paste it here to use the same account on both.",
                            fontFamily = GoogleSansRounded, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, lineHeight = 17.sp
                        )
                        OutlinedTextField(
                            value = linkText,
                            onValueChange = { linkText = it.trim(); result = null },
                            placeholder = { Text("pmlink:…", fontSize = 13.sp) },
                            singleLine = true,
                            shape = Corners.smooth(16.dp, 60),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            StyledOutlinedButton(
                                onClick = { clipboardManager.getText()?.text?.trim()?.let { linkText = it } },
                                shape = Corners.smooth(14.dp, 60),
                                modifier = Modifier.weight(1f)
                            ) { Text("Paste", fontFamily = GoogleSansRounded, fontWeight = FontWeight.Bold) }
                            StyledButton(
                                onClick = {
                                    jamViewModel.linkWithCode(linkText).onFailure { result = false to (it.message ?: "Invalid code") }
                                        .onSuccess { linkText = ""; result = true to "Linked! This device now uses your relay." }
                                },
                                enabled = linkText.isNotBlank(),
                                shape = Corners.smooth(14.dp, 60),
                                modifier = Modifier.weight(1.3f)
                            ) { Text("Link", fontFamily = GoogleSansRounded, fontWeight = FontWeight.Bold) }
                        }
                    }
                }
            } else {
                result?.let { (ok, msg) -> item(key = "result") { ResultBanner(ok, msg) } }

                // ---------------- Devices ----------------
                item(key = "devices") {
                    Card {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.Devices, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                            Text("Your devices", fontFamily = GoogleSansRounded, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                        }
                        if (devices.isEmpty()) {
                            Text("Connecting…", fontFamily = GoogleSansRounded, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        devices.forEach { d ->
                            val isMe = d.id == jamViewModel.myDeviceId
                            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Icon(if (d.platform == "android") Icons.Rounded.PhoneAndroid else Icons.Rounded.Laptop, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                Column(Modifier.weight(1f)) {
                                    Text(d.name + if (isMe) " (this device)" else "", fontFamily = GoogleSansRounded, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(if (d.online) "Online" else "Offline", fontFamily = GoogleSansRounded, style = MaterialTheme.typography.labelSmall, color = if (d.online) SuccessGreen else MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (!isMe && !d.online) {
                                    IconButton(onClick = { jamViewModel.forgetDevice(d.id) }) {
                                        Icon(Icons.Rounded.Delete, contentDescription = "Remove ${d.name}", tint = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                        StyledButton(
                            onClick = { showLinkCode = !showLinkCode },
                            shape = Corners.smooth(14.dp, 60),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondaryContainer, contentColor = MaterialTheme.colorScheme.onSecondaryContainer),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.Link, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(if (showLinkCode) "Hide link code" else "Link another device", fontFamily = GoogleSansRounded, fontWeight = FontWeight.Bold)
                        }
                        AnimatedVisibility(visible = showLinkCode, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                            LinkCodePanel(jamViewModel.linkCode().orEmpty()) {
                                clipboardManager.setText(AnnotatedString(it))
                                Toast.makeText(context, "Link code copied. Paste it in PixelMusic on your other device.", Toast.LENGTH_LONG).show()
                            }
                        }
                    }
                }
            }

            item(key = "faq") {
                Card {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Info, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                        Text("Frequently asked questions", fontFamily = GoogleSansRounded, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                    }
                    Faq("Do friends need anything to join?", "No. They open your invite link or scan your QR code. Their app connects to your relay.")
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    Faq("Is it really free?", "Yes. Cloudflare's free plan gives 100,000 requests a day with no card, so it can never charge you. If a day's limit is ever reached, online Jam pauses until the next day.")
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    Faq("Who can see my data?", "Only you own the relay. Jam rooms are deleted when the Jam ends. Guests only get your relay's address, never your key.")
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    Faq("What if I don't want to set this up?", "Wi-Fi Jam works without any setup: anyone on the same Wi-Fi can find and join your Jam.")
                }
            }

            if (config != null) {
                item(key = "remove") {
                    StyledOutlinedButton(
                        onClick = {
                            jamViewModel.removeRelay()
                            result = null
                            Toast.makeText(context, "Relay disconnected from this device.", Toast.LENGTH_SHORT).show()
                        },
                        shape = Corners.smooth(16.dp, 60),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Delete, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Disconnect relay from this device", fontFamily = GoogleSansRounded, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        CollapsibleCommonTopBar(
            title = "Jam Setup",
            collapseFraction = collapseFraction,
            headerHeight = currentTopBarHeightDp,
            onBackClick = { navController.popBackStack() },
            expandedTitleStartPadding = 20.dp,
            collapsedTitleStartPadding = 68.dp,
            maxLines = 1
        )
    }
}

private fun stepLabel(step: CloudflareInstaller.Step): String = when (step) {
    CloudflareInstaller.Step.CHECKING_TOKEN -> "Checking your token…"
    CloudflareInstaller.Step.FINDING_ACCOUNT -> "Finding your Cloudflare account…"
    CloudflareInstaller.Step.PREPARING_ADDRESS -> "Preparing your free workers.dev address…"
    CloudflareInstaller.Step.UPLOADING -> "Installing the relay…"
    CloudflareInstaller.Step.SECURING -> "Securing it with your private key…"
    CloudflareInstaller.Step.WAITING_ONLINE -> "Waiting for it to come online (can take a minute)…"
    CloudflareInstaller.Step.DONE -> "Done"
}

@Composable
private fun LinkCodePanel(code: String, onCopy: (String) -> Unit) {
    var qr by remember(code) { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
    LaunchedEffect(code) { qr = withContext(Dispatchers.Default) { QrCodeUtils.generateQrBitmap(code, 512) } }
    Column(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Surface(shape = Corners.smooth(14.dp, 60), color = WarningOrange.copy(alpha = 0.12f), modifier = Modifier.fillMaxWidth()) {
            Text(
                "This code gives full access to your relay. Only use it on your own devices; never send it to friends (they use the Jam invite instead).",
                fontFamily = GoogleSansRounded, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(12.dp)
            )
        }
        qr?.let { Image(it, contentDescription = "Link code QR", modifier = Modifier.size(200.dp).clip(Corners.round(16.dp))) }
        StyledOutlinedButton(onClick = { onCopy(code) }, shape = Corners.smooth(14.dp, 60), modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Rounded.ContentCopy, null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(8.dp))
            Text("Copy link code", fontFamily = GoogleSansRounded, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun StatusCard(state: RelayAccount.LinkState, error: String?, url: String?) {
    val (color, title, body) = when (state) {
        RelayAccount.LinkState.LINKED -> Triple(SuccessGreen, "Online Jam is ready", "Connected to your relay ${url?.removePrefix("https://").orEmpty()}. Host Jams anywhere and switch between your devices.")
        RelayAccount.LinkState.CONNECTING -> Triple(MaterialTheme.colorScheme.primary, "Connecting to your relay…", "Hang on a second.")
        RelayAccount.LinkState.ERROR -> Triple(MaterialTheme.colorScheme.error, "Relay needs attention", error ?: "Couldn't connect. Check your internet connection.")
        RelayAccount.LinkState.NOT_CONFIGURED -> Triple(WarningOrange, "Set up online Jam", "Install your own free relay (about 1 minute). Wi-Fi Jam always works without setup.")
    }
    Surface(shape = Corners.smooth(22.dp, 60), color = color.copy(alpha = 0.12f), modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(Modifier.size(46.dp).background(color, CircleShape), contentAlignment = Alignment.Center) {
                Icon(
                    when (state) {
                        RelayAccount.LinkState.LINKED -> Icons.Rounded.CloudDone
                        RelayAccount.LinkState.CONNECTING -> Icons.Rounded.HourglassTop
                        RelayAccount.LinkState.ERROR -> Icons.Rounded.Error
                        RelayAccount.LinkState.NOT_CONFIGURED -> Icons.Rounded.Lock
                    },
                    contentDescription = null, tint = Color.White, modifier = Modifier.size(24.dp)
                )
            }
            Column(Modifier.weight(1f)) {
                Text(title, fontFamily = GoogleSansRounded, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium, color = color)
                Spacer(Modifier.height(4.dp))
                Text(body, fontFamily = GoogleSansRounded, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, lineHeight = 18.sp)
            }
        }
    }
}

@Composable
private fun Card(content: @Composable () -> Unit) {
    Surface(shape = Corners.smooth(22.dp, 60), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { content() }
    }
}

@Composable
private fun ResultBanner(ok: Boolean, message: String) {
    Surface(shape = Corners.smooth(14.dp, 60), color = if (ok) SuccessGreen.copy(alpha = 0.12f) else MaterialTheme.colorScheme.errorContainer, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.Error, null, tint = if (ok) SuccessGreen else MaterialTheme.colorScheme.error, modifier = Modifier.size(20.dp))
            Text(message, fontFamily = GoogleSansRounded, style = MaterialTheme.typography.bodySmall, color = if (ok) SuccessGreen else MaterialTheme.colorScheme.onErrorContainer)
        }
    }
}

@Composable
private fun InfoRow(title: String, body: String) {
    Surface(shape = Corners.smooth(18.dp, 60), color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(Icons.Rounded.People, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontFamily = GoogleSansRounded, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
                Text(body, fontFamily = GoogleSansRounded, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun GuideStep(number: String, title: String, desc: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
        Box(Modifier.size(26.dp).background(MaterialTheme.colorScheme.primary, CircleShape), contentAlignment = Alignment.Center) {
            Text(number, fontFamily = GoogleSansRounded, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = MaterialTheme.colorScheme.onPrimary)
        }
        Column(Modifier.weight(1f)) {
            Text(title, fontFamily = GoogleSansRounded, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(2.dp))
            Text(desc, fontFamily = GoogleSansRounded, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, lineHeight = 17.sp)
        }
    }
}

@Composable
private fun Faq(question: String, answer: String) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(question, fontFamily = GoogleSansRounded, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
        Text(answer, fontFamily = GoogleSansRounded, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, lineHeight = 17.sp)
    }
}
