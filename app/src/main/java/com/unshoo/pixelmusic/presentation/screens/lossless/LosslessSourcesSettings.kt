@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
)

package com.unshoo.pixelmusic.presentation.screens.lossless

import com.unshoo.pixelmusic.presentation.screens.AiApiKeyItem
import com.unshoo.pixelmusic.presentation.screens.SettingsItem
import com.unshoo.pixelmusic.BuildConfig
import com.unshoo.pixelmusic.R
import com.unshoo.pixelmusic.data.preferences.PlayerStreamClient
import androidx.compose.ui.res.stringResource
import androidx.compose.material.icons.outlined.PlayCircle

import android.view.HapticFeedbackConstants
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.*
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.HighQuality
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.toShape
import androidx.compose.ui.graphics.Shape
import android.content.Intent
import com.unshoo.pixelmusic.presentation.telegram.auth.TelegramLoginActivity
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.unshoo.pixelmusic.data.addons.AddonCheckReport
import com.unshoo.pixelmusic.data.addons.AddonHealthTracker
import com.unshoo.pixelmusic.data.addons.InstalledAddon
import com.unshoo.pixelmusic.data.addons.UnifiedSourceId
import com.unshoo.pixelmusic.data.lossless.LosslessStreamResolver
import com.unshoo.pixelmusic.data.lossless.SourceCheckResult
import com.unshoo.pixelmusic.data.lossless.SourceCheckStatus
import com.unshoo.pixelmusic.data.lossless.audiosource.AudioSourceConfig
import com.unshoo.pixelmusic.data.lossless.constants.AudioSourceType
import com.unshoo.pixelmusic.data.lossless.pool.PoolAccountManager
import com.unshoo.pixelmusic.presentation.model.SettingsCategory
import com.unshoo.pixelmusic.presentation.utils.LocalAppHapticsConfig
import com.unshoo.pixelmusic.presentation.utils.performAppCompatHapticFeedback
import com.unshoo.pixelmusic.presentation.viewmodel.LosslessSourcesUiState
import com.unshoo.pixelmusic.presentation.viewmodel.LosslessSourcesViewModel
import com.unshoo.pixelmusic.presentation.viewmodel.PoolCounts
import com.unshoo.pixelmusic.ui.theme.GoogleSansRounded
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

private enum class LosslessSubScreen {
    HUB,
    INNERTUBE_X,
    APPLE_MUSIC,
    MONOCHROME,
    ARCHIVETUNE_POOL,
    JIOSAAVN,
    ADDONS
}

@Composable
fun LosslessSourcesSettings(
    navController: NavController,
    playbackClient: PlayerStreamClient,
    onSelectClient: (PlayerStreamClient) -> Unit,
    onToggleInnerTubeX: (Boolean) -> Unit,
    viewModel: LosslessSourcesViewModel = hiltViewModel(),
    onSubNavChange: (onSubBack: (() -> Unit)?) -> Unit = {},
    onResetScroll: () -> Unit = {}
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val poolCounts by viewModel.poolCounts.collectAsStateWithLifecycle()
    val poolReport by viewModel.poolStatusReport.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val checkResults by viewModel.checkResults.collectAsStateWithLifecycle()
    val poolCheck by viewModel.poolCheckResult.collectAsStateWithLifecycle()
    val message by viewModel.lastMessage.collectAsStateWithLifecycle()
    val installedAddons by viewModel.installedAddons.collectAsStateWithLifecycle()
    val checkReports by viewModel.checkReports.collectAsStateWithLifecycle()
    val monochromeSessionState by viewModel.monochromeSessionState.collectAsStateWithLifecycle()

    var activeSubScreen by remember { mutableStateOf(LosslessSubScreen.HUB) }
    var configureAddon by remember { mutableStateOf<InstalledAddon?>(null) }
    var showOrderBottomSheet by remember { mutableStateOf(false) }
    var showPoolUrlDialog by remember { mutableStateOf(false) }
    var showAppleLogin by remember { mutableStateOf(false) }
    var showAppleTokensDialog by remember { mutableStateOf(false) }
    var showMonochromeServersDialog by remember { mutableStateOf(false) }
    var removeConfirmAddon by remember { mutableStateOf<InstalledAddon?>(null) }
    var resultDialog by remember { mutableStateOf<Pair<String, SourceCheckResult>?>(null) }

    LaunchedEffect(message) {
        message?.let {
            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
            viewModel.consumeMessage()
        }
    }

    LaunchedEffect(activeSubScreen) {
        onResetScroll()
        if (activeSubScreen != LosslessSubScreen.HUB) {
            onSubNavChange {
                activeSubScreen = LosslessSubScreen.HUB
                onResetScroll()
            }
        } else {
            onSubNavChange(null)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            onSubNavChange(null)
        }
    }

    BackHandler(enabled = activeSubScreen != LosslessSubScreen.HUB) {
        activeSubScreen = LosslessSubScreen.HUB
        onResetScroll()
    }

    AnimatedContent(
        targetState = activeSubScreen,
        transitionSpec = {
            if (targetState != LosslessSubScreen.HUB) {
                (slideInHorizontally { it } + fadeIn()) togetherWith (slideOutHorizontally { -it / 3 } + fadeOut())
            } else {
                (slideInHorizontally { -it / 3 } + fadeIn()) togetherWith (slideOutHorizontally { it } + fadeOut())
            }
        },
        label = "LosslessScreenTransition"
    ) { subScreen ->
        when (subScreen) {
            LosslessSubScreen.HUB -> {
                ModulesHubScreen(
                    navController = navController,
                    playbackClient = playbackClient,
                    state = state,
                    poolCounts = poolCounts,
                    installedAddons = installedAddons,
                    checkReports = checkReports,
                    monochromeSessionState = monochromeSessionState,
                    busy = busy,
                    onOpenSubScreen = { activeSubScreen = it },
                    onOpenOrderSheet = { showOrderBottomSheet = true },
                    onToggleLossless = viewModel::setLosslessEnabled,
                    onToggleMonochrome = viewModel::setMonochromeEnabled,
                    onVerifyMonochrome = viewModel::verifyMonochromeSession,
                    onToggleAddon = viewModel::setAddonEnabled,
                    onTestAddon = viewModel::testAddon,
                    onRefreshAddon = viewModel::refreshAddon,
                    onConfigureAddon = { configureAddon = it },
                    onRemoveAddon = { removeConfirmAddon = it },
                    onClearCache = viewModel::clearResolvedCache
                )
            }

            LosslessSubScreen.INNERTUBE_X -> InnerTubeXModuleScreen(
                selected = playbackClient,
                onSelect = onSelectClient,
                onToggleEnabled = onToggleInnerTubeX,
                onOpenOrder = { showOrderBottomSheet = true },
            )

            LosslessSubScreen.APPLE_MUSIC -> {
                AppleMusicModuleScreen(
                    search = viewModel::searchTestSongs,
                    state = state,
                    poolCounts = poolCounts,
                    isBusy = AudioSourceType.APPLE.name in busy,
                    checkResult = checkResults[AudioSourceType.APPLE],
                    onToggleEnabled = viewModel::setAppleEnabled,
                    onSelectQuality = viewModel::setAppleQuality,
                    onCheckServer = { viewModel.checkSource(AudioSourceType.APPLE) },
                    onSignInWeb = { showAppleLogin = true },
                    onOrder = { showOrderBottomSheet = true },
                    onSignOut = viewModel::signOutApple,
                    onOpenTokensDialog = { showAppleTokensDialog = true },
                    onOpenPoolSettings = { activeSubScreen = LosslessSubScreen.ARCHIVETUNE_POOL }
                )
            }

            LosslessSubScreen.MONOCHROME -> {
                MonochromeModuleScreen(
                    search = viewModel::searchTestSongs,
                    state = state,
                    isBusy = AudioSourceType.MONOCHROME.name in busy,
                    checkResult = checkResults[AudioSourceType.MONOCHROME],
                    onToggleEnabled = viewModel::setMonochromeEnabled,
                    onCheckServer = { viewModel.checkSource(AudioSourceType.MONOCHROME) },
                    onOrder = { showOrderBottomSheet = true },
                    onOpenServersDialog = { showMonochromeServersDialog = true }
                )
            }

            LosslessSubScreen.ARCHIVETUNE_POOL -> {
                ArchiveTunePoolScreen(
                    state = state,
                    poolCounts = poolCounts,
                    poolReport = poolReport,
                    poolCheck = poolCheck,
                    busy = busy,
                    onTogglePoolEnabled = viewModel::setPoolEnabled,
                    onSaveApiKey = viewModel::savePoolApiKey,
                    onOpenPoolUrlDialog = { showPoolUrlDialog = true },
                    onCheckFeed = { viewModel.checkPool() },
                    onFetchHealth = { viewModel.fetchPoolStatus() },
                )
            }

            LosslessSubScreen.JIOSAAVN -> {
                JioSaavnModuleScreen(
                    state = state,
                    isBusy = AudioSourceType.JIOSAAVN.name in busy,
                    checkResult = checkResults[AudioSourceType.JIOSAAVN],
                    onToggleEnabled = viewModel::setSaavnEnabled,
                    onCheckServer = { viewModel.checkSource(AudioSourceType.JIOSAAVN) }
                )
            }

            LosslessSubScreen.ADDONS -> {
                com.unshoo.pixelmusic.presentation.screens.addons.AddonsSettingsScreen(
                    navController = navController,
                    onBackClick = {
                        activeSubScreen = LosslessSubScreen.HUB
                        onResetScroll()
                    }
                )
            }
        }
    }

    configureAddon?.let { addon ->
        com.unshoo.pixelmusic.presentation.screens.addons.AddonSettingsBottomSheet(
            addon = addon,
            onDismiss = { configureAddon = null },
            onSaveSetting = { key, value ->
                viewModel.updateAddonSetting(addon.id, key, value)
            }
        )
    }

    if (showAppleLogin) AppleMusicLoginSheet(state.appleMediaUserToken.isNotBlank()) { showAppleLogin = false }

    if (showOrderBottomSheet) {
        ProviderOrderBottomSheet(
            state = state,
            installedAddons = installedAddons,
            onDismiss = { showOrderBottomSheet = false },
            onToggleLocal = viewModel::setLocalEnabled,
            onToggleMonochrome = viewModel::setMonochromeEnabled,
            onToggleApple = viewModel::setAppleEnabled,
            onToggleTelegram = viewModel::setTelegramEnabled,
            onToggleSaavn = viewModel::setSaavnEnabled,
            onToggleAddon = viewModel::setAddonEnabled,
            onSaveOrder = viewModel::saveUnifiedOrder
        )
    }

    removeConfirmAddon?.let { addon ->
        AlertDialog(
            onDismissRequest = { removeConfirmAddon = null },
            title = { Text(stringResource(R.string.ui_label_dynamic_uninstall_1_s, addon.name), fontFamily = GoogleSansRounded, fontWeight = FontWeight.Bold) },
            text = { Text(stringResource(R.string.ui_label_this_removes_the_module_and_its_saved_settings_from_your_app)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.removeAddon(addon.id)
                        removeConfirmAddon = null
                    }
                ) {
                    Text(stringResource(R.string.ui_label_uninstall), color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { removeConfirmAddon = null }) {
                    Text(stringResource(R.string.ui_label_cancel))
                }
            },
            shape = RoundedCornerShape(24.dp)
        )
    }

    if (showMonochromeServersDialog) {
        MonochromeServersDialog(
            currentCustomInstances = state.monochromeCustomInstances,
            onDismiss = { showMonochromeServersDialog = false },
            onSave = {
                viewModel.saveMonochromeCustomInstances(it)
                showMonochromeServersDialog = false
            }
        )
    }

    if (showPoolUrlDialog) {
        PoolUrlSimpleDialog(
            currentUrl = state.poolBaseUrl,
            effectiveUrl = state.poolEffectiveBaseUrl,
            onDismiss = { showPoolUrlDialog = false },
            onSave = { viewModel.savePoolBaseUrl(it); showPoolUrlDialog = false }
        )
    }

    if (showAppleTokensDialog) {
        AppleTokensSimpleDialog(
            mediaToken = state.appleMediaUserToken,
            devToken = state.appleDevToken,
            busy = AudioSourceType.APPLE.name in busy,
            onDismiss = { showAppleTokensDialog = false },
            onSave = { media, dev -> viewModel.saveAppleTokens(media, dev); showAppleTokensDialog = false }
        )
    }
}

// ---------------------------------------------------------------------------------------------
// 1. MODULES HUB SCREEN
// ---------------------------------------------------------------------------------------------

@Composable
private fun ModulesHubScreen(
    navController: NavController,
    playbackClient: PlayerStreamClient,
    state: LosslessSourcesUiState,
    poolCounts: PoolCounts,
    installedAddons: List<InstalledAddon>,
    checkReports: Map<String, AddonCheckReport>,
    monochromeSessionState: com.unshoo.pixelmusic.data.addons.MonochromeSessionUiState,
    busy: Set<String> = emptySet(),
    onOpenSubScreen: (LosslessSubScreen) -> Unit,
    onOpenOrderSheet: () -> Unit,
    onToggleLossless: (Boolean) -> Unit,
    onToggleMonochrome: (Boolean) -> Unit,
    onVerifyMonochrome: () -> Unit,
    onToggleAddon: (String, Boolean) -> Unit,
    onTestAddon: (String) -> Unit,
    onRefreshAddon: (String) -> Unit,
    onConfigureAddon: (InstalledAddon) -> Unit,
    onRemoveAddon: (InstalledAddon) -> Unit,
    onClearCache: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        val context = LocalContext.current
        // Master Toggle Hero Card (M3 Expressive container + morphing Cookie9Sided badge)
        val masterContainer = if (state.losslessEnabled) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        }
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(28.dp),
            color = masterContainer,
            tonalElevation = 0.dp,
            shadowElevation = 0.dp,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(MaterialShapes.Cookie9Sided.toShape())
                        .background(
                            if (state.losslessEnabled) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.surfaceContainerHighest
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.HighQuality,
                        contentDescription = null,
                        tint = if (state.losslessEnabled) MaterialTheme.colorScheme.onPrimary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(26.dp)
                    )
                }
                Spacer(Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.ui_label_lossless_audio),
                        style = MaterialTheme.typography.titleMedium,
                        fontFamily = GoogleSansRounded,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (state.losslessEnabled) stringResource(R.string.ui_state_lossless_streams_enabled) else stringResource(R.string.ui_state_fallback_to_standard_stream),
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = GoogleSansRounded,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = state.losslessEnabled,
                    onCheckedChange = onToggleLossless,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                        checkedTrackColor = MaterialTheme.colorScheme.primary
                    )
                )
            }
        }

        // Provider Fallback Order + Add more sources grouped M3 Expressive cards
        val activeSourcesPreview = remember(
            state.unifiedOrder,
            state.localEnabled,
            state.monochromeEnabled,
            state.appleEnabled,
            state.telegramEnabled,
            state.saavnEnabled,
            installedAddons
        ) {
            val orderedIds = state.unifiedOrder.ifEmpty { UnifiedSourceId.DEFAULT_BUILTIN_ORDER }
            val labels = orderedIds.mapNotNull { id ->
                when {
                    UnifiedSourceId.isAddon(id) -> {
                        val addonId = UnifiedSourceId.addonIdOrNull(id)
                        installedAddons.firstOrNull { it.id == addonId && it.enabled }?.name
                    }
                    id == UnifiedSourceId.LOCAL && state.localEnabled -> "Local"
                    id == UnifiedSourceId.MONOCHROME && state.monochromeEnabled -> "Monochrome"
                    id == UnifiedSourceId.APPLE && state.appleEnabled -> "Apple"
                    id == UnifiedSourceId.TELEGRAM && state.telegramEnabled -> "Telegram"
                    id == UnifiedSourceId.JIOSAAVN && state.saavnEnabled -> "JioSaavn"
                    id == UnifiedSourceId.YOUTUBE -> "YouTube"
                    else -> null
                }
            }
            labels.take(4).joinToString(" → ") + if (labels.size > 4) "…" else ""
        }

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp, bottomStart = 10.dp, bottomEnd = 10.dp))
                    .clickable { onOpenOrderSheet() },
                shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp, bottomStart = 10.dp, bottomEnd = 10.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                tonalElevation = 0.dp,
                shadowElevation = 0.dp,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(MaterialShapes.Clover4Leaf.toShape())
                            .background(MaterialTheme.colorScheme.secondaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.SwapVert,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.ui_label_playback_provider_order),
                            style = MaterialTheme.typography.titleSmall,
                            fontFamily = GoogleSansRounded,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = activeSourcesPreview,
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = GoogleSansRounded,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp, bottomStart = 24.dp, bottomEnd = 24.dp))
                    .clickable { onOpenSubScreen(LosslessSubScreen.ADDONS) },
                shape = RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp, bottomStart = 24.dp, bottomEnd = 24.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                tonalElevation = 0.dp,
                shadowElevation = 0.dp,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(MaterialShapes.Cookie6Sided.toShape())
                            .background(MaterialTheme.colorScheme.tertiaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Extension,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.ui_label_add_more_sources),
                            style = MaterialTheme.typography.titleSmall,
                            fontFamily = GoogleSansRounded,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.ui_label_add_a_module_from_the_catalog_or_from_a_link),
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = GoogleSansRounded,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        // Section Title: MODULES
        Text(
            text = stringResource(R.string.ui_label_modules),
            style = MaterialTheme.typography.labelLarge,
            fontFamily = GoogleSansRounded,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 8.dp, top = 8.dp, bottom = 2.dp)
        )

        // 1. Installed Addons (addon First, with full options matching Image 4!)
        installedAddons.forEach { addon ->
            val report = checkReports[addon.id]
            val isBusy = "addon_${addon.id}" in busy
            InstalledAddonModuleCard(
                addon = addon,
                report = report,
                isBusy = isBusy,
                onToggleEnabled = { onToggleAddon(addon.id, it) },
                onTest = { onTestAddon(addon.id) },
                onRefresh = { onRefreshAddon(addon.id) },
                onConfigure = { onConfigureAddon(addon) },
                onRemove = { onRemoveAddon(addon) }
            )
        }

        // 2. Monochrome (default built-in with live session verification like Test-1343)
        val monoActive = monochromeSessionState is com.unshoo.pixelmusic.data.addons.MonochromeSessionUiState.Active
        val monoVerifying = monochromeSessionState is com.unshoo.pixelmusic.data.addons.MonochromeSessionUiState.Verifying ||
            AudioSourceType.MONOCHROME.name in busy
        val monoWarning = state.monochromeEnabled && (
            monochromeSessionState is com.unshoo.pixelmusic.data.addons.MonochromeSessionUiState.Required ||
                monochromeSessionState is com.unshoo.pixelmusic.data.addons.MonochromeSessionUiState.Failed
            )
        val monoStatusText = when {
            !state.monochromeEnabled -> "FLAC • 16-bit / 44.1 kHz • Turned off"
            monoVerifying -> "FLAC • Verifying playback session…"
            monoActive -> "FLAC • 16-bit / 44.1 kHz • Session active"
            monochromeSessionState is com.unshoo.pixelmusic.data.addons.MonochromeSessionUiState.Required ->
                "Quick check required for FLAC streaming"
            monochromeSessionState is com.unshoo.pixelmusic.data.addons.MonochromeSessionUiState.Failed ->
                "Session check failed • Tap Verify to retry"
            else -> "FLAC • 16-bit / 44.1 kHz • Tap Verify to activate"
        }
        LosslessSourceVerifyCard(
            icon = Icons.Rounded.GraphicEq,
            iconContainerColor = Color(0xFF1E1E1E),
            iconColor = Color.White,
            title = stringResource(R.string.ui_label_monochrome),
            providerLabel = "Built-in · v3.0",
            statusText = monoStatusText,
            isWarning = monoWarning,
            enabled = state.monochromeEnabled,
            isVerifying = monoVerifying,
            showVerifyButton = state.monochromeEnabled && !monoActive && !monoVerifying,
            onToggleEnabled = onToggleMonochrome,
            onVerifyClick = onVerifyMonochrome,
            onClick = { onOpenSubScreen(LosslessSubScreen.MONOCHROME) }
        )

        // 3. Apple Music
        val appleConnected = state.appleMediaUserToken.isNotBlank()
        val appleSubtitle = if (appleConnected) "Account connected · AAC / HE-AAC" else "Not signed in"
        val moduleStackTop = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp, bottomStart = 10.dp, bottomEnd = 10.dp)
        val moduleStackMid = RoundedCornerShape(10.dp)
        val moduleStackBottom = RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp, bottomStart = 24.dp, bottomEnd = 24.dp)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            ModuleCard(
                icon = null,
                iconShape = RoundedCornerShape(14.dp),
                iconContainerColor = Color.Transparent,
                iconColor = Color.White,
                title = "Apple Music",
                subtitle = appleSubtitle,
                pillTag = if (appleConnected) "Connected" else "Built in",
                pillAccent = appleConnected,
                versionTag = "v1.0",
                cardShape = moduleStackTop,
                onClick = { onOpenSubScreen(LosslessSubScreen.APPLE_MUSIC) }
            )

            ModuleCard(
                icon = Icons.Outlined.PlayCircle,
                iconShape = MaterialShapes.Cookie6Sided.toShape(),
                iconContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                iconColor = MaterialTheme.colorScheme.onSecondaryContainer,
                title = stringResource(R.string.ui_label_innertubex),
                subtitle = "YouTube · " + playbackClientOptions().getValue(playbackClient.name),
                pillTag = "Built in",
                versionTag = "Fallback",
                cardShape = moduleStackMid,
                onClick = { onOpenSubScreen(LosslessSubScreen.INNERTUBE_X) }
            )

            // ArchiveTune Pool (Apple Music pooled accounts)
            val isPoolConfigured = state.poolApiKey.isNotBlank() || state.poolBuildTimeKeyPresent
            val poolSubtitle = if (isPoolConfigured) {
                "${poolCounts.apple} pooled Apple Music account(s)"
            } else {
                "Multi-source pool · Tidal, Qobuz, Deezer…"
            }
            ModuleCard(
                icon = Icons.Outlined.Cloud,
                iconShape = MaterialShapes.Clover4Leaf.toShape(),
                iconContainerColor = MaterialTheme.colorScheme.tertiaryContainer,
                iconColor = MaterialTheme.colorScheme.onTertiaryContainer,
                title = stringResource(R.string.ui_label_archivetune_pool),
                subtitle = poolSubtitle,
                pillTag = if (isPoolConfigured) "Active" else "Multi-Source",
                pillAccent = isPoolConfigured,
                versionTag = if (isPoolConfigured) "API v2.0" else "Key required",
                cardShape = moduleStackMid,
                onClick = { onOpenSubScreen(LosslessSubScreen.ARCHIVETUNE_POOL) }
            )

            // 5. JioSaavn
            ModuleCard(
                icon = Icons.Rounded.GraphicEq,
                iconShape = MaterialShapes.Cookie9Sided.toShape(),
                iconContainerColor = Color(0xFF2BC5B4),
                iconColor = Color.White,
                title = "JioSaavn",
                subtitle = if (state.saavnEnabled) "On · AAC up to 320 kbps" else "Off · No account needed",
                pillTag = if (state.saavnEnabled) "Enabled" else "Built in",
                pillAccent = state.saavnEnabled,
                versionTag = "v1.0",
                cardShape = moduleStackMid,
                onClick = { onOpenSubScreen(LosslessSubScreen.JIOSAAVN) }
            )

            // 6. Telegram Connections
            val tgSubtitle = when {
                state.telegramConnected && state.telegramChannelCount > 0 ->
                    "Connected · ${state.telegramChannelCount} synced channel(s)"
                state.telegramConnected ->
                    "Connected · Cloud library ready"
                else -> "Not signed in · Tap to connect"
            }
            ModuleCard(
                icon = Icons.Rounded.Send,
                iconShape = MaterialShapes.Cookie12Sided.toShape(),
                iconContainerColor = Color(0xFF26A5E4),
                iconColor = Color.White,
                title = "Telegram Connections",
                subtitle = tgSubtitle,
                pillTag = if (state.telegramConnected) "Connected" else "Cloud",
                pillAccent = state.telegramConnected,
                versionTag = if (state.telegramEnabled) "In order" else "Muted",
                cardShape = moduleStackBottom,
                onClick = {
                    context.startActivity(Intent(context, TelegramLoginActivity::class.java))
                }
            )
        }

        // Cache reset button (compact expressive pill, no huge gap)
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp)
                .clip(CircleShape)
                .clickable { onClearCache() },
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 0.dp,
            shadowElevation = 0.dp,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 14.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Outlined.Refresh,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.ui_label_clear_resolved_streams_cache),
                    style = MaterialTheme.typography.labelLarge,
                    fontFamily = GoogleSansRounded,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// INSTALLED ADDON MODULE CARD (Matches Image 4 with Test, Settings, Refresh, Delete)
// ---------------------------------------------------------------------------------------------

@Composable
private fun InstalledAddonModuleCard(
    addon: InstalledAddon,
    report: AddonCheckReport?,
    isBusy: Boolean = false,
    onToggleEnabled: (Boolean) -> Unit,
    onTest: () -> Unit,
    onRefresh: () -> Unit,
    onConfigure: () -> Unit,
    onRemove: () -> Unit
) {
    val initial = addon.name.firstOrNull()?.uppercaseChar()?.toString() ?: "M"

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Monogram avatar (Matches Addons screen)
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(46.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = initial,
                            style = MaterialTheme.typography.titleMedium,
                            fontFamily = GoogleSansRounded,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }

                Spacer(Modifier.width(14.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = addon.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontFamily = GoogleSansRounded,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = if (addon.enabled) stringResource(R.string.ui_state_on_no_account_needed) else stringResource(R.string.ui_state_off),
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = GoogleSansRounded,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Spacer(Modifier.width(8.dp))

                Switch(
                    checked = addon.enabled,
                    onCheckedChange = onToggleEnabled,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                        checkedTrackColor = MaterialTheme.colorScheme.primary,
                    ),
                )
            }

            // Tag badges
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    Text(
                        text = "${addon.protocol.displayLabel} v${addon.version}",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = GoogleSansRounded,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
                if (addon.settingsSchema.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ) {
                        Text(
                            text = "${addon.settingsSchema.size} setting(s)",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = GoogleSansRounded,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }
            }

            // Rich 2-line quality status banner (Image 3 style)
            if (report != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (report.ok) {
                        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)
                    } else {
                        MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f)
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = if (report.ok) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = if (report.ok) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onErrorContainer
                        )
                        Text(
                            text = report.summary,
                            style = MaterialTheme.typography.labelMedium,
                            fontFamily = GoogleSansRounded,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Action row: Check server, Configure, Delete (Exact match to Addons screen)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val addonSpinTransition = rememberInfiniteTransition(label = "addon_card_spin_${addon.id}")
                val addonSpinAngle by addonSpinTransition.animateFloat(
                    initialValue = 0f,
                    targetValue = 360f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(800, easing = LinearEasing),
                        repeatMode = RepeatMode.Restart
                    ),
                    label = "addon_card_spin_angle_${addon.id}"
                )

                FilledTonalButton(
                    onClick = onTest,
                    enabled = !isBusy,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Refresh,
                        contentDescription = null,
                        modifier = Modifier
                            .size(16.dp)
                            .then(if (isBusy) Modifier.graphicsLayer { rotationZ = addonSpinAngle } else Modifier)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(if (isBusy) "Checking…" else "Check server", fontFamily = GoogleSansRounded, style = MaterialTheme.typography.labelMedium)
                }

                if (addon.settingsSchema.isNotEmpty()) {
                    FilledTonalButton(
                        onClick = onConfigure,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        Icon(Icons.Outlined.Settings, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.ui_label_configure), fontFamily = GoogleSansRounded, style = MaterialTheme.typography.labelMedium)
                    }
                }

                Spacer(Modifier.weight(1f))

                IconButton(
                    onClick = onRemove,
                    modifier = Modifier.size(36.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = stringResource(R.string.ui_label_delete),
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// 2. PROVIDER ORDER BOTTOM SHEET
// ---------------------------------------------------------------------------------------------

private data class OrderItemData(
    val id: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector?,
    val iconBg: Color,
    val iconColor: Color,
    val iconShape: Shape,
    val isEnabled: Boolean,
    val onToggle: (Boolean) -> Unit,
    val monogram: String? = null
)

@Composable
private fun ProviderOrderBottomSheet(
    state: LosslessSourcesUiState,
    installedAddons: List<InstalledAddon>,
    onDismiss: () -> Unit,
    onToggleLocal: (Boolean) -> Unit,
    onToggleMonochrome: (Boolean) -> Unit,
    onToggleApple: (Boolean) -> Unit,
    onToggleTelegram: (Boolean) -> Unit,
    onToggleSaavn: (Boolean) -> Unit,
    onToggleAddon: (String, Boolean) -> Unit,
    onSaveOrder: (List<String>) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val view = LocalView.current
    val haptics = LocalAppHapticsConfig.current
    val primaryContainer = MaterialTheme.colorScheme.primaryContainer
    val onPrimaryContainer = MaterialTheme.colorScheme.onPrimaryContainer
    val secondaryContainer = MaterialTheme.colorScheme.secondaryContainer
    val onSecondaryContainer = MaterialTheme.colorScheme.onSecondaryContainer

    val resources = androidx.compose.ui.platform.LocalResources.current
    val locales = androidx.compose.ui.platform.LocalConfiguration.current.locales
    val localShape = MaterialShapes.Clover4Leaf.toShape()
    val monoShape = MaterialShapes.SoftBurst.toShape()
    val telegramShape = MaterialShapes.Cookie12Sided.toShape()
    val saavnShape = MaterialShapes.Cookie9Sided.toShape()
    val ytShape = MaterialShapes.Cookie6Sided.toShape()
    val addonShape = MaterialShapes.Cookie6Sided.toShape()
    val initialItems = remember(
        locales,
        installedAddons,
        state.localEnabled,
        state.monochromeEnabled,
        state.appleEnabled,
        state.telegramEnabled,
        state.telegramConnected,
        state.saavnEnabled,
        state.unifiedOrder
    ) {
        val candidates = mutableListOf<OrderItemData>()

        // 1. Installed addons
        installedAddons.forEach { addon ->
            candidates.add(
                OrderItemData(
                    id = UnifiedSourceId.forAddon(addon.id),
                    title = addon.name,
                    subtitle = "${addon.protocol.displayLabel} · v${addon.version}",
                    icon = Icons.Outlined.Extension,
                    iconBg = primaryContainer,
                    iconColor = onPrimaryContainer,
                    iconShape = addonShape,
                    isEnabled = addon.enabled,
                    onToggle = { onToggleAddon(addon.id, it) },
                    monogram = addon.name.firstOrNull()?.uppercaseChar()?.toString() ?: "M"
                )
            )
        }

        // 2. Local files
        candidates.add(
            OrderItemData(
                id = UnifiedSourceId.LOCAL,
                title = "Local files",
                subtitle = "On-device FLAC, WAV, MP3, M4A",
                icon = Icons.Rounded.Folder,
                iconBg = secondaryContainer,
                iconColor = onSecondaryContainer,
                iconShape = localShape,
                isEnabled = state.localEnabled,
                onToggle = onToggleLocal
            )
        )

        // 3. Monochrome
        candidates.add(
            OrderItemData(
                id = UnifiedSourceId.MONOCHROME,
                title = resources.getString(R.string.ui_label_monochrome),
                subtitle = resources.getString(R.string.ui_label_hi_res_flac_up_to_24_bit_192_khz),
                icon = Icons.Rounded.GraphicEq,
                iconBg = Color(0xFF1E1E1E),
                iconColor = Color.White,
                iconShape = monoShape,
                isEnabled = state.monochromeEnabled,
                onToggle = onToggleMonochrome
            )
        )

        // 4. Apple Music
        candidates.add(
            OrderItemData(
                id = UnifiedSourceId.APPLE,
                title = "Apple Music",
                subtitle = resources.getString(R.string.ui_label_aac_he_aac_stream),
                icon = null,
                iconBg = Color.Transparent,
                iconColor = Color.White,
                iconShape = RoundedCornerShape(12.dp),
                isEnabled = state.appleEnabled,
                onToggle = onToggleApple
            )
        )

        // 5. Telegram
        candidates.add(
            OrderItemData(
                id = UnifiedSourceId.TELEGRAM,
                title = "Telegram",
                subtitle = if (state.telegramConnected) "Cloud library & channel streams" else "Not connected · Sign in to enable",
                icon = Icons.Rounded.Send,
                iconBg = Color(0xFF26A5E4),
                iconColor = Color.White,
                iconShape = telegramShape,
                isEnabled = state.telegramEnabled,
                onToggle = onToggleTelegram
            )
        )

        // 6. JioSaavn
        candidates.add(
            OrderItemData(
                id = UnifiedSourceId.JIOSAAVN,
                title = "JioSaavn",
                subtitle = resources.getString(R.string.ui_label_aac_up_to_320_kbps_indian_catalog),
                icon = Icons.Rounded.GraphicEq,
                iconBg = Color(0xFF2BC5B4),
                iconColor = Color.White,
                iconShape = saavnShape,
                isEnabled = state.saavnEnabled,
                onToggle = onToggleSaavn
            )
        )

        // 7. YouTube Music (Terminal fallback)
        candidates.add(
            OrderItemData(
                id = UnifiedSourceId.YOUTUBE,
                title = "YouTube Music",
                subtitle = resources.getString(R.string.ui_label_opus_aac_terminal_fallback),
                icon = Icons.Rounded.PlayArrow,
                iconBg = Color(0xFFFF0000),
                iconColor = Color.White,
                iconShape = ytShape,
                isEnabled = true,
                onToggle = { }
            )
        )

        if (state.unifiedOrder.isNotEmpty()) {
            val orderMap = state.unifiedOrder.withIndex().associate { it.value to it.index }
            candidates.sortedBy { orderMap[it.id] ?: (100 + candidates.indexOf(it)) }
        } else {
            candidates
        }
    }

    var orderList by remember(initialItems) { mutableStateOf(initialItems) }
    val listState = rememberLazyListState()

    val reorderableState = rememberReorderableLazyListState(
        onMove = { from, to ->
            orderList = orderList.toMutableList().apply {
                add(to.index, removeAt(from.index))
            }
            performAppCompatHapticFeedback(view, haptics, HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING)
            onSaveOrder(orderList.map { it.id })
        },
        lazyListState = listState
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        dragHandle = null,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(top = 24.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(R.string.ui_label_playback_provider_order),
                style = MaterialTheme.typography.titleLarge,
                fontFamily = GoogleSansRounded,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = stringResource(R.string.ui_label_drag_a_handle_to_change_priority_songs_play_from_the_first_availa),
                style = MaterialTheme.typography.bodySmall,
                fontFamily = GoogleSansRounded,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 4.dp)
            ) {
                itemsIndexed(orderList, key = { _, item -> item.id }) { index, item ->
                    ReorderableItem(reorderableState, key = item.id) { isDragging ->
                        val elevation = if (isDragging) 8.dp else 0.dp
                        val bgColor = if (isDragging) {
                            MaterialTheme.colorScheme.surfaceContainerHighest
                        } else {
                            MaterialTheme.colorScheme.surfaceContainer
                        }

                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            color = bgColor,
                            shadowElevation = elevation
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(item.iconShape)
                                        .background(item.iconBg),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (item.icon == null) {
                                        AppleMusicIcon(Modifier.size(40.dp))
                                    } else if (item.monogram != null) {
                                        Text(
                                            text = item.monogram,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontFamily = GoogleSansRounded,
                                            fontWeight = FontWeight.Bold,
                                            color = item.iconColor
                                        )
                                    } else {
                                        Icon(
                                            imageVector = item.icon,
                                            contentDescription = null,
                                            tint = item.iconColor,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }

                                Spacer(Modifier.width(12.dp))

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontFamily = GoogleSansRounded,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = item.subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontFamily = GoogleSansRounded,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Spacer(Modifier.width(8.dp))

                                if (item.id != UnifiedSourceId.YOUTUBE) {
                                    Switch(
                                        checked = item.isEnabled,
                                        onCheckedChange = item.onToggle,
                                        modifier = Modifier.scale(0.85f),
                                        colors = SwitchDefaults.colors(
                                            checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                                            checkedTrackColor = MaterialTheme.colorScheme.primary
                                        )
                                    )
                                    Spacer(Modifier.width(8.dp))
                                }

                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .draggableHandle(
                                            onDragStarted = {
                                                performAppCompatHapticFeedback(view, haptics, HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING)
                                            }
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DragHandle,
                                        contentDescription = stringResource(R.string.ui_label_drag_to_reorder),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// 3. ARCHIVETUNE POOL MODULE SCREEN
// ---------------------------------------------------------------------------------------------

@Composable
private fun ArchiveTunePoolScreen(
    state: LosslessSourcesUiState,
    poolCounts: PoolCounts,
    poolReport: PoolAccountManager.PoolStatusReport?,
    poolCheck: SourceCheckResult?,
    busy: Set<String>,
    onTogglePoolEnabled: (Boolean) -> Unit,
    onSaveApiKey: (String) -> Unit,
    onOpenPoolUrlDialog: () -> Unit,
    onCheckFeed: () -> Unit,
    onFetchHealth: () -> Unit,
) {
    val isKeyEntered = state.poolApiKey.isNotBlank() || state.poolBuildTimeKeyPresent

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Master Toggle for ArchiveTune Pool
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainer
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.ui_label_use_archivetune_pool),
                        style = MaterialTheme.typography.titleMedium,
                        fontFamily = GoogleSansRounded,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (state.poolEnabled) stringResource(R.string.ui_state_lossless_playback_routed_through_pooled_instances) else stringResource(R.string.ui_state_pool_instances_disabled),
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = GoogleSansRounded,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(16.dp))
                Switch(
                    checked = state.poolEnabled,
                    onCheckedChange = onTogglePoolEnabled,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                        checkedTrackColor = MaterialTheme.colorScheme.primary
                    )
                )
            }
        }

        // Header Summary Card
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainer
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(54.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Outlined.Cloud,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }
                    Spacer(Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.ui_label_archivetune_pool),
                            style = MaterialTheme.typography.titleLarge,
                            fontFamily = GoogleSansRounded,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${poolCounts.apple} pooled Apple Music account(s)",
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = GoogleSansRounded,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SourceBadge(label = "Pool")
                    SourceBadge(label = "Apple Music")
                }
            }
        }

        // Pool API Key (Using authentic AiApiKeyItem with rounded container)
        AiApiKeyItem(
            apiKey = state.poolApiKey,
            onApiKeySave = onSaveApiKey,
            title = stringResource(R.string.ui_label_pool_api_key),
            subtitle = buildString {
                append("Read key from the pool dashboard (atp_…), sent as Authorization: Bearer. ")
                append(
                    if (state.poolBuildTimeKeyPresent) {
                        "A build-time key is baked in; a key entered here overrides it."
                    } else {
                        "No build-time key in this build — paste yours here (or set SOURCE_PROVIDER_KEY in local.properties)."
                    }
                )
            },
            shape = RoundedCornerShape(20.dp)
        )

        // Pool URL Card
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .clickable { onOpenPoolUrlDialog() },
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Outlined.Dns,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = if (state.poolBaseUrl.isNotBlank()) state.poolBaseUrl else "Default Pool URL active (Tap to override)",
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = GoogleSansRounded,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // Source Pool Health & Feed Card with responsive buttons
        PoolHealthAndFeedCard(
            poolCounts = poolCounts,
            poolReport = poolReport,
            poolCheck = poolCheck,
            busy = busy,
            onCheckFeed = onCheckFeed,
            onFetchHealth = onFetchHealth,
            onViewDetails = null
        )

        // Conditional display of pooled sources
        if (isKeyEntered) {
            Text(
                text = stringResource(R.string.ui_label_pooled_sources),
                style = MaterialTheme.typography.labelLarge,
                fontFamily = GoogleSansRounded,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = 4.dp, top = 8.dp)
            )

            // Pooled Apple Music Summary Card
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainer
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AppleMusicIcon(Modifier.size(42.dp))
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.ui_label_apple_music_pool),
                            style = MaterialTheme.typography.titleMedium,
                            fontFamily = GoogleSansRounded,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${poolCounts.apple} active pooled account(s). Provides fallback streams for Apple Music.",
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = GoogleSansRounded,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            // Explanatory card when API key is not entered
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = stringResource(R.string.ui_label_enter_api_key_to_unlock_sources),
                        style = MaterialTheme.typography.titleMedium,
                        fontFamily = GoogleSansRounded,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.ui_label_enter_your_archivetune_pool_api_key_above_to_unlock_pooled_apple),
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = GoogleSansRounded,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun PoolHealthAndFeedCard(
    poolCounts: PoolCounts,
    poolReport: PoolAccountManager.PoolStatusReport?,
    poolCheck: SourceCheckResult?,
    busy: Set<String>,
    onCheckFeed: () -> Unit,
    onFetchHealth: () -> Unit,
    onViewDetails: (() -> Unit)?,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(36.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.Cloud,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.ui_label_source_pool_health),
                        style = MaterialTheme.typography.titleMedium,
                        fontFamily = GoogleSansRounded,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.ui_label_live_status_of_pooled_accounts),
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = GoogleSansRounded,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Accounts breakdown
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val services = listOf(
                    "apple" to "Apple Music"
                )
                services.forEach { (key, name) ->
                    val cachedCount = when (key) {
                        "apple" -> poolCounts.apple
                        else -> 0
                    }
                    val cat = poolReport?.categories?.firstOrNull { it.service.equals(key, ignoreCase = true) }
                    val alive = cat?.alive ?: 0
                    val prem = cat?.premium ?: 0
                    val dead = cat?.dead ?: 0

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val dotColor = if (alive > 0 || cachedCount > 0) Color(0xFF4CAF50) else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(dotColor)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = name,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.width(96.dp)
                        )
                        Text(
                            text = "$cachedCount cached",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (poolReport != null) {
                            Spacer(Modifier.width(6.dp))
                            val parts = buildList {
                                if (alive > 0) add("$alive alive" + if (prem > 0) " ($prem prem)" else "")
                                if (dead > 0) add("$dead dead")
                                if (alive == 0 && dead == 0) add("offline")
                            }
                            Text(
                                text = "· " + parts.joinToString(", "),
                                style = MaterialTheme.typography.bodySmall,
                                color = if (alive > 0) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            if (poolCheck != null) {
                Text(
                    text = "${poolCheck.status.name}: ${poolCheck.summary.lineSequence().firstOrNull() ?: ""}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.secondary
                )
            }

            // Balanced Action Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val feedSpinTransition = rememberInfiniteTransition(label = "pool_feed_spin")
                val feedSpinAngle by feedSpinTransition.animateFloat(
                    initialValue = 0f,
                    targetValue = 360f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(800, easing = LinearEasing),
                        repeatMode = RepeatMode.Restart
                    ),
                    label = "pool_feed_spin_angle"
                )
                val isFeedBusy = "pool" in busy
                val isHealthBusy = "pool_status" in busy

                FilledTonalButton(
                    onClick = onCheckFeed,
                    enabled = !isFeedBusy,
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(
                        imageVector = if (isFeedBusy) Icons.Outlined.Refresh else Icons.Outlined.Cloud,
                        contentDescription = null,
                        modifier = Modifier
                            .size(16.dp)
                            .then(if (isFeedBusy) Modifier.graphicsLayer { rotationZ = feedSpinAngle } else Modifier)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(if (isFeedBusy) "Checking…" else "Check feed", style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }

                FilledTonalButton(
                    onClick = onFetchHealth,
                    enabled = !isHealthBusy,
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Refresh,
                        contentDescription = null,
                        modifier = Modifier
                            .size(16.dp)
                            .then(if (isHealthBusy) Modifier.graphicsLayer { rotationZ = feedSpinAngle } else Modifier)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(if (isHealthBusy) "Refreshing…" else "Refresh health", style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }

                if (onViewDetails != null) {
                    OutlinedButton(
                        onClick = onViewDetails,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(stringResource(R.string.ui_label_details), style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// 7. JIOSAAVN MODULE SCREEN
// ---------------------------------------------------------------------------------------------

@Composable
private fun JioSaavnModuleScreen(
    state: LosslessSourcesUiState,
    isBusy: Boolean,
    checkResult: SourceCheckResult?,
    onToggleEnabled: (Boolean) -> Unit,
    onCheckServer: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header Card (Matching Image 6)
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainer
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFF2BC5B4),
                        modifier = Modifier.size(54.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = stringResource(R.string.ui_label_j),
                                style = MaterialTheme.typography.titleLarge,
                                fontFamily = GoogleSansRounded,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }
                    Spacer(Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "JioSaavn",
                            style = MaterialTheme.typography.titleLarge,
                            fontFamily = GoogleSansRounded,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (state.saavnEnabled) stringResource(R.string.ui_state_on_no_account_needed) else stringResource(R.string.ui_state_off_no_account_needed),
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = GoogleSansRounded,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Text(
                    text = stringResource(R.string.ui_label_jiosaavn_s_catalog_in_aac_up_to_320_kbps_no_account_needed_strong),
                    style = MaterialTheme.typography.bodyMedium,
                    fontFamily = GoogleSansRounded,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    
                    Text(
                        text = stringResource(R.string.ui_label_built_in_v1_0),
                        style = MaterialTheme.typography.labelMedium,
                        fontFamily = GoogleSansRounded,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        modifier = Modifier.padding(start = 4.dp, top = 2.dp)
                    )
                }

                val saavnSpinTransition = rememberInfiniteTransition(label = "saavn_card_spin")
                val saavnSpinAngle by saavnSpinTransition.animateFloat(
                    initialValue = 0f,
                    targetValue = 360f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(800, easing = LinearEasing),
                        repeatMode = RepeatMode.Restart
                    ),
                    label = "saavn_card_spin_angle"
                )

                FilledTonalButton(
                    onClick = onCheckServer,
                    enabled = !isBusy,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Refresh,
                        contentDescription = null,
                        modifier = Modifier
                            .size(18.dp)
                            .then(if (isBusy) Modifier.graphicsLayer { rotationZ = saavnSpinAngle } else Modifier)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(if (isBusy) "Checking…" else "Check server", fontFamily = GoogleSansRounded, fontWeight = FontWeight.SemiBold)
                }

                if (checkResult != null) {
                    val isOk = checkResult.healthy
                    val bg = if (isOk) Color(0xFF1B5E20).copy(alpha = 0.14f) else MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f)
                    val fg = if (isOk) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = bg,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (isOk) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = fg,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = checkResult.summary,
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = GoogleSansRounded,
                                fontWeight = FontWeight.Medium,
                                color = fg
                            )
                        }
                    }
                }
            }
        }

        // Toggle Card
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainer
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.ui_label_use_jiosaavn),
                        style = MaterialTheme.typography.titleMedium,
                        fontFamily = GoogleSansRounded,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.ui_label_songs_play_from_jiosaavn_when_it_has_them_in_the_order_set_under),
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = GoogleSansRounded,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(16.dp))
                Switch(
                    checked = state.saavnEnabled,
                    onCheckedChange = onToggleEnabled,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                        checkedTrackColor = MaterialTheme.colorScheme.primary
                    )
                )
            }
        }

        // Stream Quality Selector (Vertical cards matching Monochrome & Tidal for High DPI)
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainer
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = stringResource(R.string.ui_label_stream_quality),
                    style = MaterialTheme.typography.labelMedium,
                    fontFamily = GoogleSansRounded,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                QualityOptionsSelector(
                    options = listOf(
                        QualityOptionItem("320", "AAC 320 kbps", "JioSaavn's best, highest available bitrate"),
                        QualityOptionItem("160", "AAC 160 kbps", "Standard high quality stream"),
                        QualityOptionItem("96", "AAC 96 kbps", "Data saver stream"),
                    ),
                    selectedKey = "320",
                    onSelect = { }
                )
            }
        }

        // Test Playback Card (Image 6 style)
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainer
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = stringResource(R.string.ui_label_test_playback),
                    style = MaterialTheme.typography.labelMedium,
                    fontFamily = GoogleSansRounded,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = stringResource(R.string.ui_label_runs_every_step_on_this_phone_with_espresso_finding_the_song_open),
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = GoogleSansRounded,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FilledTonalButton(
                    onClick = onCheckServer,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.ui_label_run_the_test), fontFamily = GoogleSansRounded, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// HELPER COMPONENTS
// ---------------------------------------------------------------------------------------------

@Composable
private fun LosslessSourceVerifyCard(
    icon: ImageVector,
    iconContainerColor: Color,
    iconColor: Color,
    title: String,
    providerLabel: String,
    statusText: String,
    isWarning: Boolean,
    enabled: Boolean,
    isVerifying: Boolean,
    showVerifyButton: Boolean,
    onToggleEnabled: (Boolean) -> Unit,
    onVerifyClick: () -> Unit,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        color = if (enabled) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(MaterialShapes.SoftBurst.toShape())
                        .background(iconContainerColor),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = iconColor,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium,
                            fontFamily = GoogleSansRounded,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        SourceBadge(label = "Built-in")
                    }
                    Text(
                        text = providerLabel,
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = GoogleSansRounded,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = GoogleSansRounded,
                        color = if (isWarning) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.width(8.dp))
                Switch(
                    checked = enabled,
                    onCheckedChange = onToggleEnabled,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                        checkedTrackColor = MaterialTheme.colorScheme.primary
                    )
                )
            }
            if (isVerifying) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.ui_label_verifying),
                        style = MaterialTheme.typography.labelMedium,
                        fontFamily = GoogleSansRounded,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            } else if (showVerifyButton) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    Button(
                        onClick = onVerifyClick,
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.ui_label_verify),
                            fontFamily = GoogleSansRounded,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ModuleCard(
    icon: ImageVector?,
    iconContainerColor: Color,
    iconColor: Color,
    title: String,
    subtitle: String,
    pillTag: String? = null,
    pillAccent: Boolean = false,
    versionTag: String,
    iconShape: Shape = MaterialShapes.Cookie9Sided.toShape(),
    cardShape: Shape = RoundedCornerShape(22.dp),
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .clickable { onClick() },
        shape = cardShape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(iconShape)
                    .background(iconContainerColor),
                contentAlignment = Alignment.Center
            ) {
                if (icon == null) AppleMusicIcon(Modifier.size(48.dp)) else Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconColor,
                    modifier = Modifier.size(24.dp)
                )
            }

            Spacer(Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontFamily = GoogleSansRounded,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = GoogleSansRounded,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(5.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!pillTag.isNullOrBlank()) {
                        SourceBadge(label = pillTag, accent = pillAccent)
                    }
                    Text(
                        text = versionTag,
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = GoogleSansRounded,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f)
                    )
                }
            }

            Spacer(Modifier.width(8.dp))

            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun SourceBadge(label: String, accent: Boolean = false) {
    Surface(
        shape = CircleShape,
        color = if (accent) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontFamily = GoogleSansRounded,
            fontWeight = FontWeight.SemiBold,
            color = if (accent) MaterialTheme.colorScheme.onPrimaryContainer
            else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
        )
    }
}

private data class QualityOptionItem<T>(
    val key: T,
    val title: String,
    val subtitle: String
)

@Composable
private fun <T> QualityOptionsSelector(
    options: List<QualityOptionItem<T>>,
    selectedKey: T,
    onSelect: (T) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { item ->
            val isSelected = item.key == selectedKey
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { onSelect(item.key) },
                shape = RoundedCornerShape(16.dp),
                color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontFamily = GoogleSansRounded,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                            color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = item.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = GoogleSansRounded,
                            color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f) else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = stringResource(R.string.ui_label_selected),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// DIALOGS
// ---------------------------------------------------------------------------------------------

@Composable
private fun MonochromeServersDialog(
    currentCustomInstances: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var text by remember(currentCustomInstances) { mutableStateOf(currentCustomInstances) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.ui_label_monochrome_servers), fontFamily = GoogleSansRounded, fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    stringResource(R.string.ui_label_add_custom_mirrors_below_one_url_per_line_built_in_servers_are_in),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text(stringResource(R.string.ui_label_custom_mirror_urls)) },
                    placeholder = { Text("https://my-mirror.example.com") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp),
                    shape = RoundedCornerShape(14.dp)
                )
            }
        },
        confirmButton = { TextButton(onClick = { onSave(text.trim()) }) { Text(stringResource(R.string.ui_label_save), fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.ui_label_cancel)) } },
        shape = RoundedCornerShape(24.dp)
    )
}

@Composable
private fun PoolUrlSimpleDialog(
    currentUrl: String,
    effectiveUrl: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var url by remember { mutableStateOf(currentUrl) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.ui_label_source_pool_base_url), fontFamily = GoogleSansRounded, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    stringResource(R.string.ui_label_dynamic_effective_fallback_url_1_s, effectiveUrl),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text(stringResource(R.string.ui_label_custom_pool_url)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = { TextButton(onClick = { onSave(url.trim()) }) { Text(stringResource(R.string.ui_label_save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.ui_label_cancel)) } },
        shape = RoundedCornerShape(24.dp)
    )
}

@Composable
private fun AppleTokensSimpleDialog(
    mediaToken: String,
    devToken: String,
    busy: Boolean,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit
) {
    var media by remember { mutableStateOf(mediaToken) }
    var dev by remember { mutableStateOf(devToken) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.ui_label_apple_music_tokens), fontFamily = GoogleSansRounded, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    stringResource(R.string.ui_label_enter_your_apple_music_user_token_leave_the_developer_token_blank),
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = media,
                    onValueChange = { media = it },
                    label = { Text(stringResource(R.string.ui_label_media_user_token)) },
                    visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = dev,
                    onValueChange = { dev = it },
                    label = { Text(stringResource(R.string.ui_label_developer_token_jwt)) },
                    visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(media, dev) },
                enabled = !busy && media.isNotBlank()
            ) {
                if (busy) CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                else Text(stringResource(R.string.ui_label_verify_save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.ui_label_cancel)) } },
        shape = RoundedCornerShape(24.dp)
    )
}

private fun SourceCheckStatus.label(): String =
    when (this) {
        SourceCheckStatus.READY -> "Ready"
        SourceCheckStatus.DEGRADED -> "Degraded"
        SourceCheckStatus.NOT_CONFIGURED -> "Not configured"
        SourceCheckStatus.UNSUPPORTED -> "Unsupported"
        SourceCheckStatus.UNREACHABLE -> "Unreachable"
    }
