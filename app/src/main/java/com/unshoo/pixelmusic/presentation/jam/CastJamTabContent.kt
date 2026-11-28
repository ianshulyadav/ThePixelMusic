package com.unshoo.pixelmusic.presentation.jam

import androidx.compose.ui.graphics.luminance
import com.unshoo.pixelmusic.presentation.jam.StyledAlertDialog

import com.unshoo.pixelmusic.presentation.jam.StyledButton

import com.unshoo.pixelmusic.presentation.jam.StyledTextButton

import com.unshoo.pixelmusic.presentation.jam.StyledFilledTonalButton

import com.unshoo.pixelmusic.presentation.jam.StyledSwitch
import com.unshoo.pixelmusic.presentation.jam.StyledCircularProgress

import com.unshoo.pixelmusic.presentation.jam.Corners

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.QrCode
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.unshoo.pixelmusic.data.jam.model.JamActivityLogItem
import com.unshoo.pixelmusic.data.jam.model.JamAudioOutputMode
import com.unshoo.pixelmusic.data.jam.model.JamParticipant
import com.unshoo.pixelmusic.data.jam.model.JamQueueItem
import com.unshoo.pixelmusic.data.jam.model.JamRole
import com.unshoo.pixelmusic.data.jam.model.JamRoom
import com.unshoo.pixelmusic.data.jam.model.JamRoomSettings
import com.unshoo.pixelmusic.data.jam.wifi.NearbyJamInfo
import com.unshoo.pixelmusic.ui.theme.GoogleSansRounded
import com.unshoo.pixelmusic.utils.shapes.RoundedStarShape
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun CastJamTabContent(
    maxContentHeight: Dp = 560.dp,
    jamViewModel: JamViewModel = hiltViewModel(),
    playerViewModel: com.unshoo.pixelmusic.presentation.viewmodel.PlayerViewModel? = null,
    onNavigateToJamSetup: () -> Unit = {},
    /** When set, the Host (0) / Join (1) choice is driven by the tray's bottom tabs. */
    hostJoinTab: Int? = null
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current

    val currentRoom by jamViewModel.currentRoom.collectAsStateWithLifecycle()
    val currentRole by jamViewModel.currentRole.collectAsStateWithLifecycle()
    val isConnecting by jamViewModel.isConnecting.collectAsStateWithLifecycle()
    val lastError by jamViewModel.lastError.collectAsStateWithLifecycle()
    val nearbyWifiJams by jamViewModel.nearbyWifiJams.collectAsStateWithLifecycle()
    val isWifiDiscovering by jamViewModel.isWifiDiscovering.collectAsStateWithLifecycle()
    val isDirectLocalWifi by jamViewModel.isDirectLocalWifi.collectAsStateWithLifecycle()
    val guestOutputMode by jamViewModel.guestAudioOutputMode.collectAsStateWithLifecycle()
    val participants by jamViewModel.participants.collectAsStateWithLifecycle()
    val hostQueueList by jamViewModel.hostQueueList.collectAsStateWithLifecycle()
    val settings by jamViewModel.settings.collectAsStateWithLifecycle()
    val activityLog by jamViewModel.activityLog.collectAsStateWithLifecycle()
    val displayName by jamViewModel.displayName.collectAsStateWithLifecycle()
    val inviteUrl by jamViewModel.inviteUrl.collectAsStateWithLifecycle()
    val joinCode by jamViewModel.joinCode.collectAsStateWithLifecycle()
    val connectionState by jamViewModel.connectionState.collectAsStateWithLifecycle()

    // Real-time player state for idle preview cards (matching ArchiveTune style)
    val stablePlayerState by (playerViewModel?.stablePlayerState?.collectAsStateWithLifecycle())
        ?: remember { mutableStateOf(null) }
    val playerUiState by (playerViewModel?.playerUiState?.collectAsStateWithLifecycle())
        ?: remember { mutableStateOf(null) }

    val isOnlineConfigured by jamViewModel.isOnlineConfigured.collectAsStateWithLifecycle()

    var internalMainTab by remember { mutableIntStateOf(0) } // 0: Start Jam, 1: Join Jam
    val selectedMainTab = hostJoinTab ?: internalMainTab
    var showStartJamChoiceDialog by remember { mutableStateOf(false) }
    var joinSessionTab by remember { mutableIntStateOf(0) } // 0: Link / Code, 1: Nearby Wi-Fi
    var showQrDialog by remember { mutableStateOf(false) }
    val qrBitmap by jamViewModel.qrBitmap.collectAsStateWithLifecycle()
    var pendingManualJoinCode by remember { mutableStateOf<String?>(null) }
    var pendingNearbyJamToJoin by remember { mutableStateOf<NearbyJamInfo?>(null) }
    val prefs = remember(context) { context.getSharedPreferences("jam_prefs", android.content.Context.MODE_PRIVATE) }
    var showIdleSessionCards by remember { mutableStateOf(prefs.getBoolean("show_idle_session_cards", false)) }

    // Discover Wi-Fi Jams ONLY when Join Jam (main tab 1) is active and Nearby Wi-Fi is selected
    // Keyed on "in a room?" rather than the room itself, which can emit many times per second.
    // Android 17 blocks LAN traffic (beacons, the host's LAN server, direct joins) without
    // ACCESS_LOCAL_NETWORK, so ask as soon as the Jam tab opens.
    var hasLocalNetworkAccess by remember { mutableStateOf(hasLocalNetworkPermission(context)) }
    val localNetworkPermissionLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { granted -> hasLocalNetworkAccess = granted }
    LaunchedEffect(Unit) {
        if (!hasLocalNetworkAccess) localNetworkPermissionLauncher.launch(LOCAL_NETWORK_PERMISSION)
    }

    val isInRoom = currentRoom != null
    LaunchedEffect(selectedMainTab, joinSessionTab, isInRoom, hasLocalNetworkAccess) {
        if (!isInRoom && selectedMainTab == 1 && joinSessionTab == 1) {
            // Restart so a socket opened before the permission was granted is replaced.
            jamViewModel.stopWifiDiscovery()
            jamViewModel.startWifiDiscovery()
        } else {
            jamViewModel.stopWifiDiscovery()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            jamViewModel.stopWifiDiscovery()
        }
    }

    LaunchedEffect(lastError) {
        lastError?.let {
            Toast.makeText(context, it, Toast.LENGTH_LONG).show()
            jamViewModel.clearError()
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = maxContentHeight)
            .padding(horizontal = 20.dp)
            .imePadding(),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        if (currentRoom != null) {
            // ==========================================
            // ACTIVE JAM SESSION (Host or Guest)
            // ==========================================
            item(key = "activeJamHero") {
                ActiveJamHeroCard(
                    room = currentRoom!!,
                    isHost = currentRole == JamRole.HOST,
                    isDirectLocalWifi = isDirectLocalWifi,
                    guestOutputMode = guestOutputMode,
                    onOutputModeChanged = { jamViewModel.setGuestAudioOutputMode(it) },
                    onShareInvite = { jamViewModel.shareInvite(context) },
                    onShowQr = { showQrDialog = true },
                    onLeaveJam = { jamViewModel.leaveJam() },
                    inviteUrl = inviteUrl,
                    joinCode = joinCode
                )
            }

            // Connection status: only shown when something is wrong.
            val statusText = when (connectionState) {
                com.unshoo.pixelmusic.data.jam.JamManager.ConnectionState.RECONNECTING ->
                    if (currentRole == JamRole.HOST) "Reconnecting… guests will catch up automatically" else "Reconnecting to the Jam…"
                com.unshoo.pixelmusic.data.jam.JamManager.ConnectionState.HOST_UNREACHABLE ->
                    "${currentRoom?.hostName ?: "The host"} lost connection. The music keeps playing; they'll catch up when they're back."
                else -> null
            }
            if (statusText != null) {
                item(key = "jamConnectionBanner") {
                    JamStatusBanner(
                        text = statusText,
                        isError = connectionState != com.unshoo.pixelmusic.data.jam.JamManager.ConnectionState.HOST_UNREACHABLE
                    )
                }
            }

            // Guests waiting for host approval see a clear waiting state.
            val myParticipant = jamViewModel.getCurrentUserId()?.let { currentRoom?.participants?.get(it) }
            if (currentRole == JamRole.GUEST && myParticipant?.isPending == true) {
                item(key = "jamPendingApproval") {
                    JamStatusBanner(
                        text = "Waiting for ${currentRoom?.hostName ?: "the host"} to let you in… Playback starts once you're approved.",
                        isError = false
                    )
                }
            }

            // Current Playback Status Card
            val playback = currentRoom?.playback
            if (playback != null) {
                item(key = "currentPlaybackCard") {
                    CurrentPlaybackCard(
                        room = currentRoom!!,
                        playback = playback,
                        currentIndex = currentRoom?.currentIndex ?: 0,
                        totalTracks = hostQueueList.size.coerceAtLeast(1),
                        repeatMode = currentRoom?.repeatMode ?: 0,
                        shuffleEnabled = currentRoom?.shuffleEnabled ?: false
                    )
                }
            }

            // Jam Permissions Card (ONLY SHOWN WHEN SESSION IS ACTIVELY STARTED & USER IS HOST)
            if (currentRole == JamRole.HOST) {
                item(key = "hostRoomSettingsCard") {
                    HostSettingsCard(
                        settings = settings,
                        onUpdateSettings = { jamViewModel.updateSettings(it) },
                        showIdleSessionCards = showIdleSessionCards,
                        onToggleShowIdleCards = {
                            showIdleSessionCards = it
                            prefs.edit().putBoolean("show_idle_session_cards", it).apply()
                        }
                    )
                }
            }

            // Listeners / Participants Card
            item(key = "participantsHeader") {
                SectionHeader(
                    title = "Listeners (${participants.size})",
                    subtitle = if (currentRole == JamRole.HOST) "Friends listening with you" else "Connected listeners"
                )
            }

            val currentUserId = jamViewModel.getCurrentUserId()
            // One colour per person, the same as their "added by" bubbles in the queue.
            val avatarColors = jamQueueAttribution(currentRoom).second
            items(participants, key = { it.userId }) { participant ->
                val isCurrentUser = (currentRole == JamRole.HOST && participant.isHost) ||
                        (currentUserId != null && participant.userId == currentUserId)
                JamParticipantRow(
                    participant = participant,
                    isCurrentUser = isCurrentUser,
                    isHost = currentRole == JamRole.HOST,
                    onApprove = { jamViewModel.approveParticipant(participant.userId) },
                    onReject = { jamViewModel.rejectParticipant(participant.userId) },
                    onKick = { jamViewModel.kickParticipant(participant.userId) },
                    avatarColor = avatarColors[participant.userId]
                )
            }

            // The Jam queue mirrors the player's queue, which already has its own screen,
            // so it isn't repeated here.

            // Activity Log
            if (activityLog.isNotEmpty()) {
                item(key = "activityLogHeader") {
                    SectionHeader(
                        title = "Activity Log (${activityLog.size})",
                        subtitle = "Session & playback events"
                    )
                }

                // Log is stored oldest-first; show the 15 most recent, newest at the top.
                items(activityLog.takeLast(15).asReversed(), key = { it.id }) { logItem ->
                    JamActivityLogRow(logItem)
                }
            }
        } else {
            // ==========================================
            // IDLE SCREEN: 2 SEPARATE OPTIONS (Start & Join)
            // ==========================================

            // Main 2-Option Selector: [ Start Jam ] | [ Join Jam ] (the tray shows it as bottom tabs instead)
            if (hostJoinTab == null) item(key = "mainModeSelector") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val modes = listOf(
                        Pair(0, "Start Jam"),
                        Pair(1, "Join Jam")
                    )
                    modes.forEach { (index, label) ->
                        val isSelected = selectedMainTab == index
                        val tabBg by animateColorAsState(
                            targetValue = if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
                            animationSpec = tween(200),
                            label = "mainTabBg_$index"
                        )
                        val tabColor by animateColorAsState(
                            targetValue = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            animationSpec = tween(200),
                            label = "mainTabColor_$index"
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(40.dp)
                                .clip(CircleShape)
                                .background(tabBg)
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    internalMainTab = index
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = if (index == 0) Icons.Rounded.Headphones else Icons.Rounded.People,
                                    contentDescription = label,
                                    tint = tabColor,
                                    modifier = Modifier.size(17.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = label,
                                    color = tabColor,
                                    fontFamily = GoogleSansRounded,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    maxLines = 1
                                )
                                if (index == 1 && nearbyWifiJams.isNotEmpty()) {
                                    Spacer(Modifier.width(6.dp))
                                    Box(
                                        modifier = Modifier
                                            .size(7.dp)
                                            .background(
                                                if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary,
                                                CircleShape
                                            )
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (selectedMainTab == 0) {
                // ------------------------------------------
                // OPTION 1: START JAM
                // ------------------------------------------

                // 1. Single "Start Jam" Hero Card (Asks Online or Local Wi-Fi on tap)
                item(key = "idleStartJamCard") {
                    SingleStartJamCard(
                        isConnecting = isConnecting,
                        onStartClicked = { showStartJamChoiceDialog = true }
                    )
                }

                // 2. Display Name Card (With full INLINE editing for 100% reliable keyboard input)
                item(key = "idleDisplayNameCard") {
                    EditableDisplayNameCard(
                        displayName = displayName,
                        onSaveName = { newName ->
                            jamViewModel.setDisplayName(newName)
                            Toast.makeText(context, "Name updated to $newName", Toast.LENGTH_SHORT).show()
                        }
                    )
                }

                // 3. Jam Preferences & Setup
                item(key = "idleJamPreferencesCard") {
                    JamPreferencesCard(
                        isOnlineConfigured = isOnlineConfigured,
                        showIdleSessionCards = showIdleSessionCards,
                        onToggleShowIdleSessionCards = {
                            showIdleSessionCards = it
                            prefs.edit().putBoolean("show_idle_session_cards", it).apply()
                        }
                    )
                }

                // Current playback, participants & activity log are ONLY shown if user toggled the option ON
                if (showIdleSessionCards) {
                    item(key = "idleStatusCard") {
                        StatusOverviewCard(
                            statusTitle = "Not in a session",
                            icon = Icons.Rounded.Headphones
                        )
                    }

                    item(key = "idleCurrentPlaybackCard") {
                        val currentSong = stablePlayerState?.currentSong
                        val isPlaying = stablePlayerState?.isPlaying == true
                        val queueSize = playerUiState?.currentPlaybackQueue?.size ?: 0
                        val isShuffle = stablePlayerState?.isShuffleEnabled == true
                        val repeatMode = stablePlayerState?.repeatMode ?: 0

                        PlaybackOverviewCard(
                            songTitle = currentSong?.title,
                            artist = currentSong?.artist,
                            isPlaying = isPlaying,
                            queueSize = queueSize,
                            isShuffle = isShuffle,
                            repeatMode = repeatMode
                        )
                    }

                    item(key = "idleParticipantsCard") {
                        EmptyParticipantsCard()
                    }

                    item(key = "idleActivityLogCard") {
                        EmptyActivityLogCard()
                    }
                }
            } else {
                // ------------------------------------------
                // OPTION 2: JOIN JAM (Separate option)
                // ------------------------------------------

                // 1. Display Name Card (With full INLINE editing)
                item(key = "idleDisplayNameCardJoin") {
                    EditableDisplayNameCard(
                        displayName = displayName,
                        onSaveName = { newName ->
                            jamViewModel.setDisplayName(newName)
                            Toast.makeText(context, "Name updated to $newName", Toast.LENGTH_SHORT).show()
                        }
                    )
                }

                // 2. Join Session Card (Link / Code vs Nearby Wi-Fi)
                item(key = "idleJoinSessionCard") {
                    JoinSessionCard(
                        selectedTab = joinSessionTab,
                        onTabSelected = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            joinSessionTab = it
                        },
                        isConnecting = isConnecting,
                        onJoinCode = { code ->
                            pendingManualJoinCode = code
                        },
                        nearbyWifiJams = nearbyWifiJams,
                        isWifiDiscovering = isWifiDiscovering,
                        onRefreshWifi = { jamViewModel.startWifiDiscovery() },
                        onJoinNearbyJam = { jam ->
                            pendingNearbyJamToJoin = jam
                        }
                    )
                }

                // 3. Jam Setup & Settings on Join Tab
                item(key = "idleJamPreferencesCardJoin") {
                    JamPreferencesCard(
                        isOnlineConfigured = isOnlineConfigured,
                        showIdleSessionCards = showIdleSessionCards,
                        onToggleShowIdleSessionCards = {
                            showIdleSessionCards = it
                            prefs.edit().putBoolean("show_idle_session_cards", it).apply()
                        }
                    )
                }

                if (showIdleSessionCards) {
                    item(key = "idleParticipantsCardJoin") {
                        EmptyParticipantsCard()
                    }

                    item(key = "idleActivityLogCardJoin") {
                        EmptyActivityLogCard()
                    }
                }
            }
        }
    }

    // ==========================================
    // DIALOGS
    // ==========================================

    // Start Jam Choice Dialog (Online vs Local Wi-Fi)
    if (showStartJamChoiceDialog) {
        StyledAlertDialog(
            onDismissRequest = { showStartJamChoiceDialog = false },
            shape = Corners.round(28.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        Icons.Rounded.Headphones,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                    Text(
                        "Start a Jam",
                        fontFamily = GoogleSansRounded,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleLarge
                    )
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        "Choose how you want to listen together:",
                        fontFamily = GoogleSansRounded,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    // Option 1: Online Jam
                    Surface(
                        shape = Corners.round(20.dp),
                        color = if (isOnlineConfigured) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                showStartJamChoiceDialog = false
                                if (isOnlineConfigured) {
                                    jamViewModel.createJam(forceLocalWifiOnly = false)
                                } else {
                                    onNavigateToJamSetup()
                                }
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .background(
                                        if (isOnlineConfigured) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest,
                                        CircleShape
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    if (isOnlineConfigured) Icons.Rounded.Cloud else Icons.Rounded.Lock,
                                    contentDescription = null,
                                    tint = if (isOnlineConfigured) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        "Online Jam",
                                        fontFamily = GoogleSansRounded,
                                        fontWeight = FontWeight.Bold,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = if (isOnlineConfigured) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                                    )
                                    Surface(
                                        shape = CircleShape,
                                        color = if (isOnlineConfigured) Color(0xFF2E7D32).copy(alpha = 0.15f) else MaterialTheme.colorScheme.errorContainer
                                    ) {
                                        Text(
                                            text = if (isOnlineConfigured) "READY" else "DISABLED",
                                            fontFamily = GoogleSansRounded,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 10.sp,
                                            color = if (isOnlineConfigured) Color(0xFF2E7D32) else MaterialTheme.colorScheme.error,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = if (isOnlineConfigured) {
                                        "Listen anywhere over the internet through your own free relay"
                                    } else {
                                        "Setup required: set up your free relay in Jam Setup (1 minute)"
                                    },
                                    fontFamily = GoogleSansRounded,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (isOnlineConfigured) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f) else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    // Option 2: Local Wi-Fi Jam
                    Surface(
                        shape = Corners.round(20.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                showStartJamChoiceDialog = false
                                jamViewModel.createJam(forceLocalWifiOnly = true)
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .background(MaterialTheme.colorScheme.secondary, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Rounded.Wifi,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSecondary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "Local Wi-Fi Jam",
                                    fontFamily = GoogleSansRounded,
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                                Text(
                                    "Ultra-low latency audio sync on your local Wi-Fi • Zero setup needed",
                                    fontFamily = GoogleSansRounded,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f)
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                StyledTextButton(onClick = { showStartJamChoiceDialog = false }) {
                    Text("Cancel", fontFamily = GoogleSansRounded)
                }
            }
        )
    }

    // Join with Code confirmation dialog
    pendingManualJoinCode?.let { code ->
        JoinConfirmationDialog(
            title = "Join Jam Online",
            subtitle = "Connecting to room #$code",
            onConfirm = {
                jamViewModel.joinJam(code)
                pendingManualJoinCode = null
            },
            onDismiss = { pendingManualJoinCode = null }
        )
    }

    // Join Nearby Wi-Fi Jam confirmation dialog
    pendingNearbyJamToJoin?.let { jam ->
        JoinConfirmationDialog(
            title = "Join Local Wi-Fi Jam",
            subtitle = "Hosted by ${jam.hostName} on your Wi-Fi network",
            onConfirm = {
                jamViewModel.joinNearbyJam(jam)
                pendingNearbyJamToJoin = null
            },
            onDismiss = { pendingNearbyJamToJoin = null }
        )
    }

    // QR Code Dialog
    if (showQrDialog && currentRoom != null) {
        StyledAlertDialog(
            onDismissRequest = { showQrDialog = false },
            title = {
                Text(
                    "Scan to Join Jam",
                    fontFamily = GoogleSansRounded,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (qrBitmap != null) {
                        Image(
                            bitmap = qrBitmap!!,
                            contentDescription = "Jam QR Code",
                            modifier = Modifier
                                .size(240.dp)
                                .clip(Corners.round(16.dp))
                        )
                    } else {
                        Box(modifier = Modifier.size(240.dp), contentAlignment = Alignment.Center) {
                            StyledCircularProgress()
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    Text(
                        "Room Code: ${currentRoom!!.roomId}",
                        fontFamily = GoogleSansRounded,
                        fontWeight = FontWeight.Bold,
                        fontSize = 20.sp,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        "Friends can scan this with their camera or PixelMusic",
                        fontFamily = GoogleSansRounded,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            },
            confirmButton = {
                StyledTextButton(onClick = { showQrDialog = false }) {
                    Text("Close", fontFamily = GoogleSansRounded, fontWeight = FontWeight.Bold)
                }
            }
        )
    }
}

// ==========================================
// COMPONENT CARDS (PixelMusic Native Styling)
// ==========================================

@Composable
private fun StatusOverviewCard(
    statusTitle: String,
    icon: ImageVector
) {
    Surface(
        shape = Corners.round(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .background(MaterialTheme.colorScheme.surfaceContainerLow, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
            }
            Column {
                Text(
                    text = "Status",
                    fontFamily = GoogleSansRounded,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = statusTitle,
                    fontFamily = GoogleSansRounded,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
private fun PlaybackOverviewCard(
    songTitle: String?,
    artist: String?,
    isPlaying: Boolean,
    queueSize: Int,
    isShuffle: Boolean,
    repeatMode: Int
) {
    Surface(
        shape = Corners.round(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    Icons.Rounded.MusicNote,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "Current playback",
                    fontFamily = GoogleSansRounded,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            Column {
                Text(
                    text = songTitle?.takeIf { it.isNotBlank() } ?: "Nothing playing",
                    fontFamily = GoogleSansRounded,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = artist?.takeIf { it.isNotBlank() } ?: "—",
                    fontFamily = GoogleSansRounded,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Chips
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                StatusPill(
                    icon = if (isPlaying) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                    label = if (songTitle.isNullOrBlank()) "Nothing playing" else if (isPlaying) "Playing" else "Paused"
                )
                StatusPill(
                    icon = Icons.Rounded.QueueMusic,
                    label = "$queueSize in queue"
                )
                StatusPill(
                    icon = Icons.Rounded.Shuffle,
                    label = if (isShuffle) "Shuffle on" else "Shuffle off"
                )
                StatusPill(
                    icon = Icons.Rounded.Repeat,
                    label = when (repeatMode) {
                        1 -> "Repeat 1"
                        2 -> "Repeat all"
                        else -> "Repeat 0"
                    }
                )
            }
        }
    }
}

@Composable
private fun SingleStartJamCard(
    isConnecting: Boolean,
    onStartClicked: () -> Unit
) {
    val scallopShape = remember { Corners.star(8, 0.10, 0f) }
    val infiniteTransition = rememberInfiniteTransition(label = "startJamScallopRot")
    val scallopRotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 9000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "startJamScallopRotAnim"
    )

    Surface(
        shape = Corners.round(28.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier.size(52.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .graphicsLayer(rotationZ = scallopRotation)
                            .background(MaterialTheme.colorScheme.primary, scallopShape)
                    )
                    Icon(
                        Icons.Rounded.Headphones,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(28.dp)
                    )
                }
                Spacer(Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Start a Jam",
                        fontFamily = GoogleSansRounded,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        text = "Share the music and listen in real-time with friends",
                        fontFamily = GoogleSansRounded,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                    )
                }
            }

            StyledButton(
                onClick = onStartClicked,
                enabled = !isConnecting,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) {
                if (isConnecting) {
                    StyledCircularProgress(
                        modifier = Modifier.size(20.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp
                    )
                } else {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            Icons.Rounded.Headphones,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "START SESSION",
                            fontFamily = GoogleSansRounded,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            letterSpacing = 0.5.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EditableDisplayNameCard(
    displayName: String,
    onSaveName: (String) -> Unit
) {
    var isEditing by remember { mutableStateOf(false) }
    var tempName by remember { mutableStateOf(displayName) }
    val keyboardController = LocalSoftwareKeyboardController.current

    androidx.compose.runtime.LaunchedEffect(isEditing) {
        if (isEditing) {
            tempName = displayName
        }
    }

    androidx.activity.compose.BackHandler(enabled = isEditing) {
        isEditing = false
    }

    Surface(
        shape = Corners.round(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        Icons.Rounded.Person,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "Display Name",
                        fontFamily = GoogleSansRounded,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                if (!isEditing) {
                    IconButton(
                        onClick = { isEditing = true },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            Icons.Filled.Edit,
                            contentDescription = "Edit Display Name",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = !isEditing,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                Surface(
                    shape = Corners.round(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { isEditing = true }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                text = displayName.ifBlank { "Choose Name" },
                                fontFamily = GoogleSansRounded,
                                fontWeight = FontWeight.SemiBold,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Shown to friends in Jam sessions",
                                fontFamily = GoogleSansRounded,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = isEditing,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = tempName,
                        onValueChange = { if (it.length <= 24) tempName = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        shape = Corners.round(16.dp),
                        placeholder = { Text("Enter your name", fontFamily = GoogleSansRounded) },
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Words,
                            keyboardType = KeyboardType.Text,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(
                            onDone = {
                                val clean = tempName.trim()
                                if (clean.isNotBlank()) {
                                    onSaveName(clean)
                                }
                                keyboardController?.hide()
                                isEditing = false
                            }
                        ),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow
                        )
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StyledTextButton(onClick = { isEditing = false }) {
                            Text("Cancel", fontFamily = GoogleSansRounded)
                        }
                        Spacer(Modifier.width(8.dp))
                        StyledButton(
                            onClick = {
                                val clean = tempName.trim()
                                if (clean.isNotBlank()) {
                                    onSaveName(clean)
                                }
                                keyboardController?.hide()
                                isEditing = false
                            },
                            shape = CircleShape
                        ) {
                            Text("Save", fontFamily = GoogleSansRounded, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun JoinSessionCard(
    selectedTab: Int,
    onTabSelected: (Int) -> Unit,
    isConnecting: Boolean,
    onJoinCode: (String) -> Unit,
    nearbyWifiJams: List<NearbyJamInfo>,
    isWifiDiscovering: Boolean,
    onRefreshWifi: () -> Unit,
    onJoinNearbyJam: (NearbyJamInfo) -> Unit
) {
    val clipboardManager = LocalClipboardManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    var codeInput by remember { mutableStateOf("") }

    Surface(
        shape = Corners.round(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    Icons.Rounded.People,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(20.dp)
                )
                Column {
                    Text(
                        text = "Join Session",
                        fontFamily = GoogleSansRounded,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Connect to an existing Jam session",
                        fontFamily = GoogleSansRounded,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Segmented Switcher: [ Link / Code ] | [ Nearby Wi-Fi ]
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                val tabs = listOf("Link / Code", "Nearby Wi-Fi")
                tabs.forEachIndexed { index, title ->
                    val isSelected = selectedTab == index
                    val bg by animateColorAsState(
                        targetValue = if (isSelected) MaterialTheme.colorScheme.secondary else Color.Transparent,
                        label = "joinTabBg_$index"
                    )
                    val fg by animateColorAsState(
                        targetValue = if (isSelected) MaterialTheme.colorScheme.onSecondary else MaterialTheme.colorScheme.onSurfaceVariant,
                        label = "joinTabFg_$index"
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(36.dp)
                            .clip(CircleShape)
                            .background(bg)
                            .clickable { onTabSelected(index) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = title,
                            fontFamily = GoogleSansRounded,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            fontSize = 12.5.sp,
                            color = fg
                        )
                    }
                }
            }

            if (selectedTab == 0) {
                // Link / Code Input
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Paste a join link or enter room code",
                        fontFamily = GoogleSansRounded,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = codeInput,
                            onValueChange = { newText ->
                                // Invite links carry a long guest pass; a 64-char cap silently rejected pastes.
                                if (newText.length <= 2048) {
                                    codeInput = newText.filter { it != '\n' && it != '\r' }
                                }
                            },
                            placeholder = {
                                Text(
                                    "Enter code or link",
                                    fontFamily = GoogleSansRounded,
                                    fontSize = 13.5.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                                )
                            },
                            modifier = Modifier.weight(1f),
                            shape = CircleShape,
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.Characters,
                                keyboardType = KeyboardType.Text,
                                imeAction = ImeAction.Go
                            ),
                            keyboardActions = KeyboardActions(
                                onGo = {
                                    val clean = codeInput.trim()
                                    if (clean.isNotBlank()) {
                                        keyboardController?.hide()
                                        onJoinCode(clean)
                                    }
                                }
                            ),
                            trailingIcon = {
                                if (codeInput.isNotEmpty()) {
                                    IconButton(onClick = { codeInput = "" }) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Clear", modifier = Modifier.size(16.dp))
                                    }
                                } else {
                                    IconButton(
                                        onClick = {
                                            val clip = clipboardManager.getText()?.text?.trim()
                                            if (!clip.isNullOrBlank()) {
                                                // Invite links carry the guest pass; don't truncate them.
                                                codeInput = clip.take(2048)
                                            }
                                        }
                                    ) {
                                        Icon(
                                            Icons.Filled.ContentCopy,
                                            contentDescription = "Paste from clipboard",
                                            modifier = Modifier.size(16.dp),
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = MaterialTheme.colorScheme.secondary,
                                unfocusedBorderColor = Color.Transparent,
                                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow
                            )
                        )

                        StyledButton(
                            onClick = {
                                val clean = codeInput.trim()
                                if (clean.isNotBlank()) {
                                    keyboardController?.hide()
                                    onJoinCode(clean)
                                }
                            },
                            enabled = codeInput.isNotBlank() && !isConnecting,
                            shape = CircleShape,
                            modifier = Modifier.height(52.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.secondary,
                                contentColor = MaterialTheme.colorScheme.onSecondary
                            )
                        ) {
                            Text("JOIN", fontFamily = GoogleSansRounded, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            } else {
                // Nearby Wi-Fi Jams
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (nearbyWifiJams.isNotEmpty()) "${nearbyWifiJams.size} Jam(s) found on Wi-Fi" else "Searching local network...",
                            fontFamily = GoogleSansRounded,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        IconButton(onClick = onRefreshWifi, modifier = Modifier.size(28.dp)) {
                            Icon(
                                Icons.Filled.Refresh,
                                contentDescription = "Refresh",
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    if (nearbyWifiJams.isNotEmpty()) {
                        nearbyWifiJams.forEach { jam ->
                            NearbyWifiJamCard(
                                jam = jam,
                                onJoinClicked = { onJoinNearbyJam(jam) }
                            )
                        }
                    } else {
                        EmptyNearbyJamsCard(isSearching = isWifiDiscovering)
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyParticipantsCard() {
    Surface(
        shape = Corners.round(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    Icons.Rounded.People,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
                Column {
                    Text(
                        text = "Participants",
                        fontFamily = GoogleSansRounded,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "0 connected",
                        fontFamily = GoogleSansRounded,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Surface(
                shape = Corners.round(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .background(MaterialTheme.colorScheme.surfaceContainerHighest, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Rounded.Person,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "No participants yet",
                            fontFamily = GoogleSansRounded,
                            fontWeight = FontWeight.SemiBold,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "People who join this session will appear here.",
                            fontFamily = GoogleSansRounded,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyActivityLogCard() {
    Surface(
        shape = Corners.round(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    Icons.Rounded.History,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
                Column {
                    Text(
                        text = "Activity log",
                        fontFamily = GoogleSansRounded,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Session and playback events",
                        fontFamily = GoogleSansRounded,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Surface(
                shape = Corners.round(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .background(MaterialTheme.colorScheme.surfaceContainerHighest, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Rounded.History,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "No activity yet",
                            fontFamily = GoogleSansRounded,
                            fontWeight = FontWeight.SemiBold,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Session events will appear here as they happen.",
                            fontFamily = GoogleSansRounded,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun JamPreferencesCard(
    isOnlineConfigured: Boolean,
    showIdleSessionCards: Boolean,
    onToggleShowIdleSessionCards: (Boolean) -> Unit
) {
    Surface(
        shape = Corners.round(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    Icons.Rounded.Tune,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "Jam Settings",
                    fontFamily = GoogleSansRounded,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            SettingToggleRow(
                title = "Show session preview when idle",
                subtitle = "Display playback, participants and activity log before starting",
                checked = showIdleSessionCards,
                onCheckedChange = onToggleShowIdleSessionCards
            )
        }
    }
}

@Composable
private fun HostSettingsCard(
    settings: JamRoomSettings,
    onUpdateSettings: (JamRoomSettings) -> Unit,
    showIdleSessionCards: Boolean = false,
    onToggleShowIdleCards: ((Boolean) -> Unit)? = null
) {
    Surface(
        shape = Corners.round(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    Icons.Rounded.Tune,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "Jam Permissions",
                    fontFamily = GoogleSansRounded,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            SettingToggleRow(
                title = "Guests can add songs",
                subtitle = "Allow listeners to queue upcoming tracks",
                checked = settings.allowGuestsToAddTracks,
                onCheckedChange = { onUpdateSettings(settings.copy(allowGuestsToAddTracks = it)) }
            )

            SettingToggleRow(
                title = "Guests can control playback",
                subtitle = "Allow listeners to play, pause, and skip",
                checked = settings.allowGuestsToControlPlayback,
                onCheckedChange = { onUpdateSettings(settings.copy(allowGuestsToControlPlayback = it)) }
            )

            SettingToggleRow(
                title = "Require host approval",
                subtitle = "Approve new listeners before they join",
                checked = settings.requireHostApprovalToJoin,
                onCheckedChange = { onUpdateSettings(settings.copy(requireHostApprovalToJoin = it)) }
            )

            if (onToggleShowIdleCards != null) {
                SettingToggleRow(
                    title = "Show session preview when idle",
                    subtitle = "Display playback, participants and activity log before starting",
                    checked = showIdleSessionCards,
                    onCheckedChange = onToggleShowIdleCards
                )
            }
        }
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                fontFamily = GoogleSansRounded,
                fontWeight = FontWeight.SemiBold,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                fontFamily = GoogleSansRounded,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        StyledSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = MaterialTheme.colorScheme.primary,
                checkedTrackColor = MaterialTheme.colorScheme.primaryContainer
            )
        )
    }
}

@Composable
private fun NearbyWifiJamCard(
    jam: NearbyJamInfo,
    onJoinClicked: () -> Unit
) {
    val scallopShape = remember { Corners.star(8, 0.10, 0f) }

    Surface(
        shape = Corners.round(24.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onJoinClicked() }
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .background(MaterialTheme.colorScheme.secondary, scallopShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Rounded.Wifi,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondary,
                    modifier = Modifier.size(24.dp)
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${jam.hostName}'s Jam",
                    fontFamily = GoogleSansRounded,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
                Text(
                    text = "Nearby on your Wi-Fi network",
                    fontFamily = GoogleSansRounded,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(8.dp))
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.secondary
            ) {
                Text(
                    text = "Join",
                    fontFamily = GoogleSansRounded,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSecondary,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                )
            }
        }
    }
}

@Composable
private fun EmptyNearbyJamsCard(isSearching: Boolean) {
    Surface(
        shape = Corners.round(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Rounded.Wifi,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.size(32.dp)
            )
            Spacer(Modifier.width(16.dp))
            Column {
                Text(
                    text = if (isSearching) "Searching for nearby Jams..." else "No Jams detected nearby",
                    fontFamily = GoogleSansRounded,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Connect to the same Wi-Fi as your friends to see them here automatically",
                    fontFamily = GoogleSansRounded,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                )
            }
        }
    }
}

@Composable
private fun JamStatusBanner(text: String, isError: Boolean) {
    Surface(
        shape = Corners.round(20.dp),
        color = if (isError) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            androidx.compose.material3.CircularProgressIndicator(
                modifier = Modifier.size(16.dp),
                strokeWidth = 2.dp,
                color = if (isError) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer
            )
            Spacer(Modifier.width(12.dp))
            Text(
                text = text,
                fontFamily = GoogleSansRounded,
                style = MaterialTheme.typography.bodyMedium,
                color = if (isError) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer
            )
        }
    }
}

@Composable
private fun ActiveJamHeroCard(
    room: JamRoom,
    isHost: Boolean,
    isDirectLocalWifi: Boolean,
    guestOutputMode: JamAudioOutputMode,
    onOutputModeChanged: (JamAudioOutputMode) -> Unit,
    onShareInvite: () -> Unit,
    onShowQr: () -> Unit,
    onLeaveJam: () -> Unit,
    inviteUrl: String? = null,
    joinCode: String? = null
) {
    val clipboardManager = LocalClipboardManager.current
    val context = LocalContext.current
    val scallopShape = remember { Corners.star(8, 0.10, 0f) }

    Surface(
        shape = Corners.round(28.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Top Row: Status badge and leave button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f, fill = false)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .background(Color(0xFF4CAF50), CircleShape)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = if (isHost) "HOSTING JAM" else "IN JAM",
                            fontFamily = GoogleSansRounded,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onPrimary,
                            maxLines = 1
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (isDirectLocalWifi || !room.isOnline) "• WI-FI" else "• ONLINE",
                            fontFamily = GoogleSansRounded,
                            fontWeight = FontWeight.Bold,
                            fontSize = 9.sp,
                            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f),
                            maxLines = 1
                        )
                    }
                }

                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.clickable { onLeaveJam() }
                ) {
                    Text(
                        text = if (isHost) "End Jam" else "Leave",
                        fontFamily = GoogleSansRounded,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            // Room Code & Host info
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val infiniteHero = rememberInfiniteTransition(label = "heroScallopRotation")
                val heroScallopRot by infiniteHero.animateFloat(
                    initialValue = 0f,
                    targetValue = 360f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(durationMillis = 9000, easing = LinearEasing),
                        repeatMode = RepeatMode.Restart
                    ),
                    label = "heroScallopRotAnim"
                )

                Box(
                    modifier = Modifier.size(54.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .graphicsLayer(rotationZ = heroScallopRot)
                            .background(MaterialTheme.colorScheme.primary, scallopShape)
                    )
                    Icon(
                        Icons.Rounded.Headphones,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(28.dp)
                    )
                }
                Spacer(Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Room ${room.roomId}",
                        fontFamily = GoogleSansRounded,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    if (joinCode != null && joinCode != room.roomId) {
                        Text(
                            text = "Code: $joinCode",
                            fontFamily = GoogleSansRounded,
                            fontWeight = FontWeight.SemiBold,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    Text(
                        text = "Hosted by ${room.hostName} ${if (isHost) "(You)" else ""}",
                        fontFamily = GoogleSansRounded,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                    )
                }

                // Copy code button
                IconButton(
                    onClick = {
                        // The join code works on its own (online it includes the host's relay name).
                        if (joinCode != null) {
                            clipboardManager.setText(AnnotatedString(joinCode))
                            Toast.makeText(context, "Code $joinCode copied!", Toast.LENGTH_SHORT).show()
                        } else {
                            clipboardManager.setText(AnnotatedString(room.roomId))
                            Toast.makeText(context, "Code ${room.roomId} copied!", Toast.LENGTH_SHORT).show()
                        }
                    }
                ) {
                    Icon(
                        Icons.Filled.ContentCopy,
                        contentDescription = "Copy code",
                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }

            // Guest Audio Output Selector (Spotify-style)
            if (!isHost) {
                Surface(
                    shape = Corners.round(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Audio output",
                            fontFamily = GoogleSansRounded,
                            fontWeight = FontWeight.SemiBold,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutputModeOptionPill(
                                title = "Host Device",
                                icon = Icons.Rounded.Speaker,
                                isSelected = guestOutputMode == JamAudioOutputMode.HOST_DEVICE,
                                onClick = { onOutputModeChanged(JamAudioOutputMode.HOST_DEVICE) },
                                modifier = Modifier.weight(1f)
                            )
                            OutputModeOptionPill(
                                title = "This Device",
                                icon = Icons.Rounded.Headphones,
                                isSelected = guestOutputMode == JamAudioOutputMode.THIS_DEVICE,
                                onClick = { onOutputModeChanged(JamAudioOutputMode.THIS_DEVICE) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // Action Buttons: Share Invite & QR Code (Equal 50/50 sizing)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StyledButton(
                    onClick = onShareInvite,
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp),
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Share",
                        fontFamily = GoogleSansRounded,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.5.sp,
                        maxLines = 1,
                        softWrap = false
                    )
                }

                StyledFilledTonalButton(
                    onClick = onShowQr,
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp),
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Icon(Icons.Filled.QrCode, contentDescription = "Show QR Code", modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "QR Code",
                        fontFamily = GoogleSansRounded,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.5.sp,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}

@Composable
private fun CurrentPlaybackCard(
    room: JamRoom,
    playback: com.unshoo.pixelmusic.data.jam.model.JamPlaybackState,
    currentIndex: Int,
    totalTracks: Int,
    repeatMode: Int,
    shuffleEnabled: Boolean
) {
    Surface(
        shape = Corners.round(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    Icons.Rounded.MusicNote,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "Current Playback",
                    fontFamily = GoogleSansRounded,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            Column {
                Text(
                    text = playback.title.ifBlank { "Nothing playing" },
                    fontFamily = GoogleSansRounded,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = playback.artist.ifBlank { "—" },
                    fontFamily = GoogleSansRounded,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Info Pills
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                StatusPill(
                    icon = if (playback.isPlaying) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                    label = if (playback.isPlaying) "Playing" else "Paused"
                )
                StatusPill(
                    icon = Icons.Rounded.QueueMusic,
                    label = "${currentIndex + 1} of $totalTracks"
                )
                if (shuffleEnabled) {
                    StatusPill(icon = Icons.Rounded.Shuffle, label = "Shuffle")
                }
                if (repeatMode > 0) {
                    StatusPill(
                        icon = Icons.Rounded.Repeat,
                        label = if (repeatMode == 1) "Repeat 1" else "Repeat All"
                    )
                }
            }
        }
    }
}

@Composable
private fun StatusPill(
    icon: ImageVector,
    label: String
) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHighest
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(13.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = label,
                fontFamily = GoogleSansRounded,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun OutputModeOptionPill(
    title: String,
    icon: ImageVector,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bgColor by animateColorAsState(
        targetValue = if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
        label = "outputModeBg"
    )
    val contentColor by animateColorAsState(
        targetValue = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
        label = "outputModeContent"
    )

    Surface(
        shape = CircleShape,
        color = bgColor,
        modifier = modifier.clickable { onClick() }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(icon, contentDescription = null, tint = contentColor, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                text = title,
                fontFamily = GoogleSansRounded,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                fontSize = 12.sp,
                color = contentColor
            )
        }
    }
}

@Composable
private fun JamParticipantRow(
    participant: JamParticipant,
    isCurrentUser: Boolean = false,
    isHost: Boolean = false,
    onApprove: () -> Unit = {},
    onReject: () -> Unit = {},
    onKick: () -> Unit = {},
    /** Same colour this person has on their "added by" bubbles in the queue. */
    avatarColor: Color? = null
) {
    val scallopShape = remember { Corners.star(8, 0.10, 0f) }
    val avatarBackground = avatarColor
        ?: if (participant.isHost) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow
    val avatarText = when {
        avatarColor != null -> if (avatarColor.luminance() > 0.5f) Color.Black else Color.White
        participant.isHost -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurface
    }

    Surface(
        shape = Corners.round(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val infiniteParticipant = rememberInfiniteTransition(label = "hostScallopRot")
            val hostRot by infiniteParticipant.animateFloat(
                initialValue = 0f,
                targetValue = 360f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 9000, easing = LinearEasing),
                    repeatMode = RepeatMode.Restart
                ),
                label = "hostRotAnim"
            )
            val participantRotation = if (participant.isHost) hostRot else 0f

            Box(
                modifier = Modifier.size(40.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .graphicsLayer(rotationZ = participantRotation)
                        .background(avatarBackground, scallopShape)
                )
                Text(
                    text = participant.name.take(1).uppercase(),
                    fontFamily = GoogleSansRounded,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    color = avatarText
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = participant.name + if (isCurrentUser) " (You)" else "",
                    fontFamily = GoogleSansRounded,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = when {
                        participant.isPending -> "⏳ Pending approval"
                        participant.isHost -> "👑 Host"
                        else -> "🎧 Listener"
                    },
                    fontFamily = GoogleSansRounded,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (participant.isPending) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (isHost && !participant.isHost) {
                if (participant.isPending) {
                    IconButton(onClick = onApprove) {
                        Icon(Icons.Rounded.Check, contentDescription = "Approve", tint = MaterialTheme.colorScheme.primary)
                    }
                    IconButton(onClick = onReject) {
                        Icon(Icons.Rounded.Close, contentDescription = "Reject", tint = MaterialTheme.colorScheme.error)
                    }
                } else {
                    IconButton(onClick = onKick) {
                        Icon(Icons.Rounded.Block, contentDescription = "Remove", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun JamActivityLogRow(item: JamActivityLogItem) {
    val timeFormat = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }
    val formattedTime = remember(item.timestamp) { timeFormat.format(Date(item.timestamp)) }

    val icon = when (item.iconType) {
        "play" -> Icons.Rounded.PlayArrow
        "pause" -> Icons.Rounded.Pause
        "skip" -> Icons.Rounded.SkipNext
        "queue" -> Icons.Rounded.QueueMusic
        else -> Icons.Rounded.History
    }

    Surface(
        shape = Corners.round(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = item.message,
                fontFamily = GoogleSansRounded,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = formattedTime,
                fontFamily = GoogleSansRounded,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
            )
        }
    }
}

@Composable
private fun SectionHeader(
    title: String,
    subtitle: String,
    action: @Composable (() -> Unit)? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontFamily = GoogleSansRounded,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                fontFamily = GoogleSansRounded,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        action?.invoke()
    }
}

@Composable
private fun JoinConfirmationDialog(
    title: String,
    subtitle: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    StyledAlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = title,
                fontFamily = GoogleSansRounded,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Text(
                text = subtitle,
                fontFamily = GoogleSansRounded,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        confirmButton = {
            StyledButton(
                onClick = onConfirm,
                shape = CircleShape
            ) {
                Text("Join", fontFamily = GoogleSansRounded, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            StyledTextButton(onClick = onDismiss) {
                Text("Cancel", fontFamily = GoogleSansRounded)
            }
        }
    )
}

private const val LOCAL_NETWORK_PERMISSION = "android.permission.ACCESS_LOCAL_NETWORK"

/** ACCESS_LOCAL_NETWORK only exists (and is only enforced) from API 37. */
private fun hasLocalNetworkPermission(context: android.content.Context): Boolean =
    android.os.Build.VERSION.SDK_INT < 37 ||
        androidx.core.content.ContextCompat.checkSelfPermission(context, LOCAL_NETWORK_PERMISSION) ==
        android.content.pm.PackageManager.PERMISSION_GRANTED
