@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.unshoo.pixelmusic.presentation.screens

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.statusBars
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import coil.compose.AsyncImage
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.TextButton
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.clickable
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.unshoo.pixelmusic.R
import com.unshoo.pixelmusic.presentation.components.CollapsibleCommonTopBar
import com.unshoo.pixelmusic.presentation.components.MiniPlayerHeight
import com.unshoo.pixelmusic.presentation.telegram.auth.TelegramLoginActivity
import com.unshoo.pixelmusic.presentation.components.QuickImportCard
import com.unshoo.pixelmusic.data.spotify.SpotifySyncProgress
import com.unshoo.pixelmusic.presentation.viewmodel.AccountsViewModel
import com.unshoo.pixelmusic.presentation.viewmodel.ExternalAccountUiModel
import com.unshoo.pixelmusic.presentation.viewmodel.ExternalServiceAccount
import com.unshoo.pixelmusic.presentation.viewmodel.PlaylistViewModel
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import androidx.compose.foundation.shape.RoundedCornerShape

@Composable
fun AccountsScreen(
    onBackClick: () -> Unit,
    onOpenYoutubeAuth: () -> Unit = {},
    onOpenListenBrainzSettings: () -> Unit = {},
    onOpenSpotifyAuth: () -> Unit = {},
    viewModel: AccountsViewModel = hiltViewModel(),
    playlistViewModel: PlaylistViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val isSyncing by viewModel.isSyncing.collectAsStateWithLifecycle(initialValue = false)

    val nonYoutubeConnected = remember(uiState.connectedAccounts) {
        uiState.connectedAccounts.filter {
            it.service != ExternalServiceAccount.YOUTUBE && it.service != ExternalServiceAccount.SPOTIFY
        }
    }
    val nonYoutubeDisconnected = remember(uiState.disconnectedServices) {
        uiState.disconnectedServices.filter {
            it != ExternalServiceAccount.YOUTUBE && it != ExternalServiceAccount.SPOTIFY
        }
    }
    val youtubeAccount = remember(uiState.connectedAccounts) {
        uiState.connectedAccounts.firstOrNull { it.service == ExternalServiceAccount.YOUTUBE }
    }
    val spotifyAccount = remember(uiState.connectedAccounts) {
        uiState.connectedAccounts.firstOrNull { it.service == ExternalServiceAccount.SPOTIFY }
    }

    val density = LocalDensity.current
    val coroutineScope = rememberCoroutineScope()
    val lazyListState = rememberLazyListState()

    val statusBarHeight = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val minTopBarHeight = 64.dp + statusBarHeight
    val maxTopBarHeight = 180.dp
    val minTopBarHeightPx = with(density) { minTopBarHeight.toPx() }
    val maxTopBarHeightPx = with(density) { maxTopBarHeight.toPx() }
    val topBarHeight = remember { Animatable(maxTopBarHeightPx) }
    var collapseFraction by remember { mutableStateOf(0f) }

    LaunchedEffect(topBarHeight.value) {
        collapseFraction =
            1f - (
                (topBarHeight.value - minTopBarHeightPx) /
                    (maxTopBarHeightPx - minTopBarHeightPx)
                ).coerceIn(0f, 1f)
    }

    val nestedScrollConnection = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val delta = available.y
                val isScrollingDown = delta < 0

                if (!isScrollingDown &&
                    (
                        lazyListState.firstVisibleItemIndex > 0 ||
                            lazyListState.firstVisibleItemScrollOffset > 0
                        )
                ) {
                    return Offset.Zero
                }

                val previousHeight = topBarHeight.value
                val newHeight = (previousHeight + delta).coerceIn(minTopBarHeightPx, maxTopBarHeightPx)
                val consumed = newHeight - previousHeight

                if (consumed.roundToInt() != 0) {
                    coroutineScope.launch { topBarHeight.snapTo(newHeight) }
                }

                val canConsumeScroll = !(isScrollingDown && newHeight == minTopBarHeightPx)
                return if (canConsumeScroll) Offset(0f, consumed) else Offset.Zero
            }
        }
    }

    LaunchedEffect(lazyListState.isScrollInProgress) {
        if (!lazyListState.isScrollInProgress) {
            val shouldExpand = topBarHeight.value > (minTopBarHeightPx + maxTopBarHeightPx) / 2
            val canExpand =
                lazyListState.firstVisibleItemIndex == 0 &&
                    lazyListState.firstVisibleItemScrollOffset == 0
            val targetValue = if (shouldExpand && canExpand) maxTopBarHeightPx else minTopBarHeightPx
            if (topBarHeight.value != targetValue) {
                coroutineScope.launch {
                    topBarHeight.animateTo(targetValue, spring(stiffness = Spring.StiffnessMedium))
                }
            }
        }
    }

    Box(modifier = Modifier.nestedScroll(nestedScrollConnection).fillMaxSize()) {
        val currentTopBarHeightDp = with(density) { topBarHeight.value.toDp() }

        LazyColumn(
            state = lazyListState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                top = currentTopBarHeightDp + 8.dp,
                start = 16.dp,
                end = 16.dp,
                bottom = MiniPlayerHeight + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 16.dp
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                AccountsHeroSection(
                    connectedCount = uiState.connectedAccounts.size,
                    disconnectedCount = uiState.disconnectedServices.size
                )
            }

            item {
                val syncPlaylistsAndLikes by viewModel.youtubeSyncPlaylistsAndLikes.collectAsStateWithLifecycle()
                val syncListeningActivity by viewModel.youtubeSyncListeningActivity.collectAsStateWithLifecycle()
                val personalizedExplore by viewModel.youtubePersonalizedExplore.collectAsStateWithLifecycle()
                val personalizedQueue by viewModel.youtubePersonalizedQueue.collectAsStateWithLifecycle()

                YouTubeAccountCard(
                    account = youtubeAccount,
                    isSyncing = isSyncing,
                    syncPlaylistsAndLikes = syncPlaylistsAndLikes,
                    syncListeningActivity = syncListeningActivity,
                    personalizedExplore = personalizedExplore,
                    personalizedQueue = personalizedQueue,
                    onToggleSyncPlaylistsAndLikes = { viewModel.toggleYoutubeSyncPlaylistsAndLikes(it) },
                    onToggleSyncListeningActivity = { viewModel.toggleYoutubeSyncListeningActivity(it) },
                    onTogglePersonalizedExplore = { viewModel.toggleYoutubePersonalizedExplore(it) },
                    onTogglePersonalizedQueue = { viewModel.toggleYoutubePersonalizedQueue(it) },
                    onSignIn = {
                        openService(
                            context = context,
                            service = ExternalServiceAccount.YOUTUBE,
                            onOpenYoutubeAuth = onOpenYoutubeAuth
                        )
                    },
                    onSync = {
                        viewModel.syncLibrary()
                    },
                    onLogout = {
                        viewModel.logout(ExternalServiceAccount.YOUTUBE)
                    }
                )
            }

            item {
                val spotifyStatus by playlistViewModel.spotifySyncStatus.collectAsStateWithLifecycle()
                val spotifySyncProgress by playlistViewModel.spotifyProgress.collectAsStateWithLifecycle()
                val isSpotifySyncing by playlistViewModel.isSyncingSpotifyLibrary.collectAsStateWithLifecycle()
                val syncPlaylistsAndLikes by viewModel.spotifySyncPlaylistsAndLikes.collectAsStateWithLifecycle()
                val seedingEnabled by viewModel.spotifySeedingEnabled.collectAsStateWithLifecycle()
                val lyricsEnabled by viewModel.spotifyLyricsEnabled.collectAsStateWithLifecycle()
                val canvasEnabled by viewModel.spotifyCanvasEnabled.collectAsStateWithLifecycle()

                SpotifyAccountCard(
                    account = spotifyAccount,
                    isSyncing = isSpotifySyncing,
                    syncStatus = spotifyStatus,
                    syncProgress = spotifySyncProgress,
                    syncPlaylistsAndLikes = syncPlaylistsAndLikes,
                    seedingEnabled = seedingEnabled,
                    lyricsEnabled = lyricsEnabled,
                    canvasEnabled = canvasEnabled,
                    onToggleSyncPlaylistsAndLikes = { viewModel.toggleSpotifySyncPlaylistsAndLikes(it) },
                    onToggleSeedingEnabled = { viewModel.toggleSpotifySeedingEnabled(it) },
                    onToggleLyricsEnabled = { viewModel.toggleSpotifyLyricsEnabled(it) },
                    onToggleCanvasEnabled = { viewModel.toggleSpotifyCanvasEnabled(it) },
                    onSignIn = { onOpenSpotifyAuth() },
                    onSync = { playlistViewModel.syncSpotifyLibrary() },
                    onLogout = { viewModel.logout(ExternalServiceAccount.SPOTIFY) }
                )
            }

            if (com.unshoo.pixelmusic.BuildConfig.DISCORD_ENABLED) {
                item {
                    com.unshoo.pixelmusic.presentation.components.DiscordAccountCard()
                }
            }

            item {
                QuickImportCard(
                    onImportSpotify = playlistViewModel::importFromSpotifyUrl,
                    onImportYouTube = { url, onDone ->
                        playlistViewModel.importFromYouTubeUrl(url, onDone)
                    },
                    onImportAppleMusic = playlistViewModel::importFromAppleMusicUrl
                )
            }

            if (nonYoutubeConnected.isNotEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.presentation_batch_b_accounts_linked_services),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(start = 4.dp, top = 4.dp)
                    )
                }

                items(
                    items = nonYoutubeConnected,
                    key = { it.service.name }
                ) { account ->
                    ConnectedAccountCard(
                        account = account,
                        onManage = {
                            openService(
                                context = context,
                                service = account.service,
                                onOpenYoutubeAuth = onOpenYoutubeAuth,
                                onOpenListenBrainzSettings = onOpenListenBrainzSettings,
                                onOpenSpotifyAuth = onOpenSpotifyAuth
                            )
                        },
                        onLogout = { viewModel.logout(account.service) },
                        painter = when (account.service) {
                            ExternalServiceAccount.TELEGRAM -> painterResource(R.drawable.telegram)
                            ExternalServiceAccount.SPOTIFY -> painterResource(R.drawable.ic_spotify)
                            else -> null
                        }
                    )
                }
            }

            if (nonYoutubeDisconnected.isNotEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.accounts_available_services),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(start = 4.dp, top = 4.dp)
                    )
                }

                item {
                    EmptyAccountsCard(
                        disconnectedServices = nonYoutubeDisconnected,
                        onConnect = { service ->
                            openService(
                                context = context,
                                service = service,
                                onOpenYoutubeAuth = onOpenYoutubeAuth,
                                onOpenListenBrainzSettings = onOpenListenBrainzSettings,
                                onOpenSpotifyAuth = onOpenSpotifyAuth
                            )
                        },
                        title = stringResource(R.string.presentation_batch_b_accounts_no_linked_title),
                        body = stringResource(R.string.presentation_batch_b_accounts_no_linked_body)
                    )
                }
            }
        }

        CollapsibleCommonTopBar(
            title = stringResource(R.string.settings_accounts_row_title),
            collapseFraction = collapseFraction,
            headerHeight = currentTopBarHeightDp,
            onBackClick = onBackClick,
            expandedTitleStartPadding = 20.dp,
            collapsedTitleStartPadding = 68.dp
        )
    }
}

@Composable
private fun AccountsHeroSection(
    connectedCount: Int,
    disconnectedCount: Int
) {
    val connectedHeroTitle = stringResource(R.string.presentation_batch_b_accounts_connected_hero_title)
    val connectedHeroBody = stringResource(R.string.presentation_batch_b_accounts_connected_hero_body)
    val statActive = stringResource(R.string.presentation_batch_b_accounts_stat_active)
    val statAvailable = stringResource(R.string.presentation_batch_b_accounts_stat_available)
    val sectionShape = RoundedCornerShape(30.dp)
    Card(
        shape = sectionShape,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = connectedHeroTitle,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = connectedHeroBody,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                HeroStatTile(
                    title = statActive,
                    value = connectedCount.toString(),
                    modifier = Modifier.weight(1f)
                )
                HeroStatTile(
                    title = statAvailable,
                    value = (connectedCount + disconnectedCount).toString(),
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun HeroStatTile(
    title: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun ConnectedAccountCard(
    account: ExternalAccountUiModel,
    onManage: () -> Unit,
    onLogout: () -> Unit,
    painter: androidx.compose.ui.graphics.painter.Painter? = null
) {
    val statusSoon = stringResource(R.string.presentation_batch_b_accounts_status_soon)
    val statusConnected = stringResource(R.string.presentation_batch_b_accounts_status_connected)
    val openService = stringResource(R.string.presentation_batch_b_accounts_open_service)
    val comingSoonShort = stringResource(R.string.presentation_batch_b_accounts_coming_soon_short)
    val loggingOut = stringResource(R.string.presentation_batch_b_accounts_logging_out)
    val logOut = stringResource(R.string.cd_logout)
    val palette = servicePalette(account.service)
    val isComingSoon = account.service == ExternalServiceAccount.GOOGLE_DRIVE
    val cardShape = RoundedCornerShape(28.dp)

    Card(
        shape = cardShape,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically
) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = palette.iconContainer
        ) {
            if (painter != null) {
                Icon(
                    painter = painter,
                    contentDescription = null,
                    tint = palette.iconTint,
                    modifier = Modifier
                        .padding(10.dp)
                        .size(20.dp)
                )
            } else {
                ServiceIcon(
                    service = account.service,
                    tint = palette.iconTint,
                    modifier = Modifier
                        .padding(10.dp)
                        .size(20.dp)
                )
            }
        }

    Spacer(Modifier.size(12.dp))

    Column(modifier = Modifier.weight(1f)) {
        Text(
            text = account.title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = account.accountLabel,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (isComingSoon) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            palette.statusContainer
        }
    ) {
        Text(
            text = if (isComingSoon) statusSoon else statusConnected,
            style = MaterialTheme.typography.labelMedium,
            color = if (isComingSoon) {
                MaterialTheme.colorScheme.onSecondaryContainer
            } else {
                palette.statusTint
            },
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        )
    }
}

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Sync,
                        contentDescription = null,
                        tint = palette.iconTint,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.size(8.dp))
                    Text(
                        text = account.syncedContentLabel,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f))

            FilledTonalButton(
                onClick = onManage,
                enabled = !account.isLoggingOut && !isComingSoon,
                shape = RoundedCornerShape(18.dp),
                colors = androidx.compose.material3.ButtonDefaults.filledTonalButtonColors(
                    containerColor = palette.primaryActionContainer,
                    contentColor = palette.primaryActionTint,
                    disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                ),
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                Icon(
                    imageVector = if (isComingSoon) Icons.Rounded.Link else Icons.AutoMirrored.Rounded.OpenInNew,
                    contentDescription = null
                )
                Spacer(modifier = Modifier.size(8.dp))
                Text(
                    text = if (isComingSoon) comingSoonShort else openService,
                    fontWeight = FontWeight.SemiBold
                )
            }

            OutlinedButton(
                onClick = onLogout,
                enabled = !account.isLoggingOut,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, palette.primaryActionTint.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                if (account.isLoggingOut) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp
                    )
                } else {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Logout,
                        contentDescription = null
                    )
                }
                Spacer(modifier = Modifier.size(8.dp))
                Text(
                    text = if (account.isLoggingOut) loggingOut else logOut,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun EmptyAccountsCard(
    disconnectedServices: List<ExternalServiceAccount>,
    onConnect: (ExternalServiceAccount) -> Unit,
    title: String = stringResource(R.string.presentation_batch_b_accounts_no_linked_title),
    body: String = stringResource(R.string.presentation_batch_b_accounts_no_linked_body)
) {
    val connectTemplate = stringResource(R.string.presentation_batch_b_accounts_connect_service)
    val serviceSoonTemplate = stringResource(R.string.presentation_batch_b_accounts_service_paren_coming_soon)
    Card(
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            disconnectedServices.forEach { service ->
                val isComingSoon = service == ExternalServiceAccount.GOOGLE_DRIVE
                val painter = when (service) {
                    ExternalServiceAccount.TELEGRAM -> painterResource(R.drawable.telegram)
                    ExternalServiceAccount.GOOGLE_DRIVE -> painterResource(R.drawable.rounded_drive_export_24)
                    ExternalServiceAccount.YOUTUBE -> null
                    ExternalServiceAccount.LISTENBRAINZ -> null
                    ExternalServiceAccount.SPOTIFY -> painterResource(R.drawable.ic_spotify)
                }
                FilledTonalButton(
                    onClick = { if (!isComingSoon) onConnect(service) },
                    enabled = !isComingSoon,
                    shape = RoundedCornerShape(18.dp),
                    colors = androidx.compose.material3.ButtonDefaults.filledTonalButtonColors(
                        disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                    ),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    if (painter != null) {
                        Icon(
                            painter = painter,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    } else {
                        Icon(
                            imageVector = accountIcon(service),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.size(8.dp))
                    Text(
                        text = if (isComingSoon) {
                            serviceSoonTemplate.format(serviceDisplayName(service))
                        } else {
                            connectTemplate.format(serviceDisplayName(service))
                        }
                    )
                }
            }
        }
    }
}

private data class ServicePalette(
    val iconContainer: Color,
    val iconTint: Color,
    val statusContainer: Color,
    val statusTint: Color,
    val primaryActionContainer: Color,
    val primaryActionTint: Color
)

@Composable
private fun servicePalette(service: ExternalServiceAccount): ServicePalette {
    return when (service) {
        ExternalServiceAccount.TELEGRAM -> ServicePalette(
            iconContainer = MaterialTheme.colorScheme.primaryContainer,
            iconTint = MaterialTheme.colorScheme.onPrimaryContainer,
            statusContainer = Color(0xFFC9F8E6),
            statusTint = Color(0xFF035C43),
            primaryActionContainer = MaterialTheme.colorScheme.primaryContainer,
            primaryActionTint = MaterialTheme.colorScheme.onPrimaryContainer
        )
        ExternalServiceAccount.GOOGLE_DRIVE -> ServicePalette(
            iconContainer = MaterialTheme.colorScheme.secondaryContainer,
            iconTint = MaterialTheme.colorScheme.onSecondaryContainer,
            statusContainer = Color(0xFFD7F4D0),
            statusTint = Color(0xFF1E5E18),
            primaryActionContainer = MaterialTheme.colorScheme.secondaryContainer,
            primaryActionTint = MaterialTheme.colorScheme.onSecondaryContainer
        )
        ExternalServiceAccount.YOUTUBE -> ServicePalette(
            iconContainer = MaterialTheme.colorScheme.errorContainer,
            iconTint = MaterialTheme.colorScheme.onErrorContainer,
            statusContainer = Color(0xFFFFE3E1),
            statusTint = Color(0xFF7A1D16),
            primaryActionContainer = MaterialTheme.colorScheme.errorContainer,
            primaryActionTint = MaterialTheme.colorScheme.onErrorContainer
        )
        ExternalServiceAccount.LISTENBRAINZ -> ServicePalette(
            iconContainer = Color(0xFFFFDBCB),
            iconTint = Color(0xFF6B2E0E),
            statusContainer = Color(0xFFFFDBCB),
            statusTint = Color(0xFF6B2E0E),
            primaryActionContainer = Color(0xFF6B2E0E),
            primaryActionTint = Color(0xFFFFDBCB)
        )
        ExternalServiceAccount.SPOTIFY -> ServicePalette(
            iconContainer = Color(0xFFD7F5DF),
            iconTint = Color(0xFF0E6027),
            statusContainer = Color(0xFFC8F7D6),
            statusTint = Color(0xFF0E6027),
            primaryActionContainer = Color(0xFF1DB954),
            primaryActionTint = Color.Black
        )
    }
}

private fun accountIcon(service: ExternalServiceAccount): ImageVector {
    return when (service) {
        ExternalServiceAccount.TELEGRAM -> Icons.AutoMirrored.Rounded.Send
        ExternalServiceAccount.GOOGLE_DRIVE -> Icons.Rounded.CloudQueue
        ExternalServiceAccount.YOUTUBE -> Icons.Rounded.MusicNote
        ExternalServiceAccount.LISTENBRAINZ -> Icons.Rounded.MusicNote
        ExternalServiceAccount.SPOTIFY -> Icons.Rounded.MusicNote
    }
}

@Composable
private fun ServiceIcon(service: ExternalServiceAccount, tint: Color, modifier: Modifier = Modifier) {
    Icon(
        imageVector = accountIcon(service),
        contentDescription = null,
        tint = tint,
        modifier = modifier
    )
}

@Composable
private fun serviceDisplayName(service: ExternalServiceAccount): String {
    return when (service) {
        ExternalServiceAccount.TELEGRAM -> stringResource(R.string.presentation_batch_b_service_telegram)
        ExternalServiceAccount.GOOGLE_DRIVE -> stringResource(R.string.auth_gdrive_title)
        ExternalServiceAccount.YOUTUBE -> "YouTube Client"
        ExternalServiceAccount.LISTENBRAINZ -> "ListenBrainz"
        ExternalServiceAccount.SPOTIFY -> "Spotify"
    }
}

private fun openService(
    context: Context,
    service: ExternalServiceAccount,
    onOpenYoutubeAuth: () -> Unit,
    onOpenListenBrainzSettings: () -> Unit = {},
    onOpenSpotifyAuth: () -> Unit = {}
) {
    when (service) {
        ExternalServiceAccount.TELEGRAM -> {
            safeStartActivity(
                context = context,
                intent = Intent(context, TelegramLoginActivity::class.java)
            )
        }
        ExternalServiceAccount.GOOGLE_DRIVE -> {
            Toast.makeText(context, context.getString(R.string.accounts_google_drive_soon), Toast.LENGTH_SHORT).show()
        }
        ExternalServiceAccount.YOUTUBE -> {
            onOpenYoutubeAuth()
        }
        ExternalServiceAccount.LISTENBRAINZ -> {
            onOpenListenBrainzSettings()
        }
        ExternalServiceAccount.SPOTIFY -> {
            onOpenSpotifyAuth()
        }
    }
}

private fun safeStartActivity(
    context: Context,
    intent: Intent
) {
    runCatching { context.startActivity(intent) }
        .onFailure {
            Toast.makeText(context, context.getString(R.string.accounts_unable_open_screen), Toast.LENGTH_SHORT).show()
        }
}

@Composable
private fun YouTubeAccountCard(
    account: ExternalAccountUiModel?,
    isSyncing: Boolean,
    syncPlaylistsAndLikes: Boolean,
    syncListeningActivity: Boolean,
    personalizedExplore: Boolean,
    personalizedQueue: Boolean,
    onToggleSyncPlaylistsAndLikes: (Boolean) -> Unit,
    onToggleSyncListeningActivity: (Boolean) -> Unit,
    onTogglePersonalizedExplore: (Boolean) -> Unit,
    onTogglePersonalizedQueue: (Boolean) -> Unit,
    onSignIn: () -> Unit,
    onSync: () -> Unit,
    onLogout: () -> Unit
) {
    val cardShape = RoundedCornerShape(28.dp)
    val isConnected = account != null
    var isExpanded by remember { mutableStateOf(false) }

    Card(
        shape = cardShape,
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        modifier = Modifier
            .fillMaxWidth()
            .background(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color(0xFF4A0E17),
                        Color(0xFF8C1D24)
                    )
                ),
                shape = cardShape
            ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = isConnected) {
                        isExpanded = !isExpanded
                    },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color.Transparent
                ) {
                    val logo = painterResource(R.drawable.ic_youtube)
                    AsyncImage(
                        model = account?.avatarUrl?.takeIf { it.isNotBlank() },
                        placeholder = logo, fallback = logo, error = logo,
                        contentDescription = null,
                        modifier = Modifier.size(40.dp).clip(androidx.compose.foundation.shape.CircleShape)
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = account?.accountLabel ?: stringResource(R.string.ui_label_youtube_client),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Text(
                        text = if (isConnected) {
                            account.handle.ifBlank { stringResource(R.string.accounts_sync_personalization) }
                        } else {
                            "Sync your online music library"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.7f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (isConnected) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color.White.copy(alpha = 0.2f)
                    ) {
                        Text(
                            text = if (isExpanded) stringResource(R.string.ui_state_options_expanded) else stringResource(R.string.ui_state_linked_collapsed),
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            if (isConnected) {
                TextButton(onClick = onSignIn) {
                    Text(stringResource(R.string.yt_manage), color = Color.White)
                }
                androidx.compose.animation.AnimatedVisibility(
                    visible = isExpanded,
                    enter = androidx.compose.animation.expandVertically() + androidx.compose.animation.fadeIn(),
                    exit = androidx.compose.animation.shrinkVertically() + androidx.compose.animation.fadeOut()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        HorizontalDivider(color = Color.White.copy(alpha = 0.15f))

                        Text(
                            text = stringResource(R.string.accounts_sync_personalization),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = Color.White.copy(alpha = 0.9f)
                        )

                        YouTubeOptionToggleRow(
                            title = stringResource(R.string.accounts_sync_playlists_likes_title),
                            subtitle = stringResource(R.string.accounts_sync_playlists_likes_desc),
                            checked = syncPlaylistsAndLikes,
                            onCheckedChange = onToggleSyncPlaylistsAndLikes
                        )

                        YouTubeOptionToggleRow(
                            title = stringResource(R.string.accounts_sync_listening_activity_title),
                            subtitle = stringResource(R.string.accounts_sync_listening_activity_desc),
                            checked = syncListeningActivity,
                            onCheckedChange = onToggleSyncListeningActivity
                        )

                        YouTubeOptionToggleRow(
                            title = stringResource(R.string.accounts_personalized_explore_title),
                            subtitle = stringResource(R.string.accounts_personalized_explore_desc),
                            checked = personalizedExplore,
                            onCheckedChange = onTogglePersonalizedExplore
                        )

                        YouTubeOptionToggleRow(
                            title = stringResource(R.string.accounts_personalized_queue_title),
                            subtitle = stringResource(R.string.accounts_personalized_queue_desc),
                            checked = personalizedQueue,
                            onCheckedChange = onTogglePersonalizedQueue
                        )
                    }
                }

                HorizontalDivider(color = Color.White.copy(alpha = 0.15f))

                FilledTonalButton(
                    onClick = onSync,
                    enabled = !isSyncing,
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = Color.White,
                        contentColor = Color(0xFF8C1D24),
                        disabledContainerColor = Color.White.copy(alpha = 0.3f),
                        disabledContentColor = Color.White.copy(alpha = 0.6f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    if (isSyncing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            color = Color(0xFF8C1D24),
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.accounts_syncing_library),
                            fontWeight = FontWeight.SemiBold
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Sync,
                            contentDescription = null
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.accounts_sync_library_now),
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                OutlinedButton(
                    onClick = onLogout,
                    enabled = !account.isLoggingOut,
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.4f)),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    if (account.isLoggingOut) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            color = Color.White,
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Logout,
                            contentDescription = null
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.dash_action_disconnect),
                        fontWeight = FontWeight.SemiBold
                    )
                }
            } else {
                FilledTonalButton(
                    onClick = onSignIn,
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = Color.White,
                        contentColor = Color(0xFF8C1D24)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Link,
                        contentDescription = null
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.accounts_sign_in_youtube),
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun YouTubeOptionToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.72f),
                lineHeight = 14.sp
            )
        }

        androidx.compose.material3.Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = androidx.compose.material3.SwitchDefaults.colors(
                checkedThumbColor = Color(0xFF8C1D24),
                checkedTrackColor = Color.White,
                uncheckedThumbColor = Color.White,
                uncheckedTrackColor = Color.White.copy(alpha = 0.3f)
            )
        )
    }
}

@Composable
private fun SpotifyAccountCard(
    syncStatus: String,
    syncProgress: SpotifySyncProgress? = null,
    account: ExternalAccountUiModel?,
    isSyncing: Boolean,
    syncPlaylistsAndLikes: Boolean,
    seedingEnabled: Boolean,
    lyricsEnabled: Boolean,
    canvasEnabled: Boolean,
    onToggleSyncPlaylistsAndLikes: (Boolean) -> Unit,
    onToggleSeedingEnabled: (Boolean) -> Unit,
    onToggleLyricsEnabled: (Boolean) -> Unit,
    onToggleCanvasEnabled: (Boolean) -> Unit,
    onSignIn: () -> Unit,
    onSync: () -> Unit,
    onLogout: () -> Unit
) {
    val cardShape = RoundedCornerShape(28.dp)
    val isConnected = account != null
    var isExpanded by remember { mutableStateOf(false) }

    Card(
        shape = cardShape,
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        modifier = Modifier
            .fillMaxWidth()
            .background(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color(0xFF0A3D1F),
                        Color(0xFF15883E),
                        Color(0xFF1DB954)
                    )
                ),
                shape = cardShape
            ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = isConnected) { isExpanded = !isExpanded },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    val avatarUrl = account?.avatarUrl?.takeIf { it.isNotBlank() }
                    var avatarLoadFailed by remember(avatarUrl) { mutableStateOf(false) }
                    if (isConnected && avatarUrl != null && !avatarLoadFailed) {
                        AsyncImage(
                            model = avatarUrl,
                            contentDescription = null,
                            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                            onError = { avatarLoadFailed = true },
                            modifier = Modifier
                                .size(44.dp)
                                .clip(androidx.compose.foundation.shape.CircleShape)
                        )
                    } else {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color.White.copy(alpha = 0.18f),
                            modifier = Modifier.size(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_spotify),
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                        }
                    }
                    Column {
                        Text(
                            text = if (isConnected) "Spotify" else "Spotify",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (isConnected) {
                                account.accountLabel
                            } else {
                                "Playlists, Liked Songs, seeding, lyrics & canvas"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.85f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (isConnected) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color.White.copy(alpha = 0.22f)
                    ) {
                        Text(
                            text = if (isExpanded) "Options ▲" else "Linked ▼",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            if (isConnected) {
                androidx.compose.animation.AnimatedVisibility(
                    visible = isExpanded,
                    enter = androidx.compose.animation.expandVertically() + androidx.compose.animation.fadeIn(),
                    exit = androidx.compose.animation.shrinkVertically() + androidx.compose.animation.fadeOut()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        HorizontalDivider(color = Color.White.copy(alpha = 0.2f))
                        Text(
                            text = "Sync, seeding, lyrics & canvas",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        SpotifyOptionToggleRow(
                            title = "Sync Playlists & Liked Songs",
                            subtitle = "Show your Spotify library and load tracks when you open a playlist or select Spotify in Liked Songs.",
                            checked = syncPlaylistsAndLikes,
                            onCheckedChange = onToggleSyncPlaylistsAndLikes
                        )
                        SpotifyOptionToggleRow(
                            title = "Spotify seeding",
                            subtitle = "Use Spotify recommendations for Start mix, Search playback, and AutoQueue (falls back automatically if unavailable).",
                            checked = seedingEnabled,
                            onCheckedChange = onToggleSeedingEnabled
                        )
                        SpotifyOptionToggleRow(
                            title = "Spotify lyrics",
                            subtitle = "Fetch line-synced or plain lyrics using your signed-in Spotify account (priority is set in Settings → Library → Online lyrics order).",
                            checked = lyricsEnabled,
                            onCheckedChange = onToggleLyricsEnabled
                        )
                        SpotifyOptionToggleRow(
                            title = "Spotify canvas",
                            subtitle = "Use your signed-in Spotify account for looping Canvas videos instead of artwork.boidu.dev (when Canvas videos is enabled in Settings).",
                            checked = canvasEnabled,
                            onCheckedChange = onToggleCanvasEnabled
                        )
                        TextButton(onClick = onSignIn) {
                            Text("Manage Spotify session", color = Color.White)
                        }
                    }
                }

                HorizontalDivider(color = Color.White.copy(alpha = 0.15f))

                FilledTonalButton(
                    onClick = onSync,
                    enabled = !isSyncing && syncPlaylistsAndLikes,
                    shape = RoundedCornerShape(18.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = Color.White,
                        contentColor = Color(0xFF0A3D1F),
                        disabledContainerColor = Color.White.copy(alpha = 0.24f),
                        disabledContentColor = if (isSyncing) Color.White.copy(alpha = 0.92f) else Color.White.copy(alpha = 0.6f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    if (isSyncing) {
                        val hasCount = syncProgress != null && syncProgress.total > 0
                        val syncingFallback = stringResource(R.string.accounts_syncing_library)
                        val syncLabel = (if (hasCount) syncStatus.substringBeforeLast(" · ") else syncStatus)
                            .ifBlank { syncingFallback }
                        val spinnerColor = Color.White.copy(alpha = 0.92f)
                        if (hasCount) {
                            CircularProgressIndicator(
                                progress = { (syncProgress.done.toFloat() / syncProgress.total).coerceIn(0f, 1f) },
                                modifier = Modifier.size(16.dp),
                                color = spinnerColor,
                                trackColor = Color.White.copy(alpha = 0.28f),
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = syncLabel,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "${syncProgress.done}/${syncProgress.total}",
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        } else {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                color = spinnerColor,
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = syncLabel,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                        }
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Sync,
                            contentDescription = null
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.accounts_sync_library_now),
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                OutlinedButton(
                    onClick = onLogout,
                    enabled = !account.isLoggingOut,
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.4f)),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    if (account.isLoggingOut) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            color = Color.White,
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Logout,
                            contentDescription = null
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.dash_action_disconnect),
                        fontWeight = FontWeight.SemiBold
                    )
                }
            } else {
                FilledTonalButton(
                    onClick = onSignIn,
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = Color.White,
                        contentColor = Color(0xFF0A3D1F)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Link,
                        contentDescription = null
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Sign in to Spotify",
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun SpotifyOptionToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.78f),
                lineHeight = 14.sp
            )
        }

        androidx.compose.material3.Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = androidx.compose.material3.SwitchDefaults.colors(
                checkedThumbColor = Color(0xFF0A3D1F),
                checkedTrackColor = Color.White,
                uncheckedThumbColor = Color.White,
                uncheckedTrackColor = Color.White.copy(alpha = 0.3f)
            )
        )
    }
}
