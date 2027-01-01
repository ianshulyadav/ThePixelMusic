package com.unshoo.pixelmusic.presentation.screens

import com.unshoo.pixelmusic.presentation.navigation.navigateSafely
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.Lifecycle
import com.unshoo.pixelmusic.presentation.components.BackupModuleSelectionDialog
import com.unshoo.pixelmusic.data.preferences.AiPreferencesRepository
import com.unshoo.pixelmusic.data.preferences.StreamingAudioQuality
import com.unshoo.pixelmusic.data.preferences.AlbumArtQuality
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.Date
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.draw.rotate

import android.content.Context
import android.content.Intent
import android.app.Activity
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.SystemClock
import android.provider.Settings
import android.text.format.Formatter
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ClearAll
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.unshoo.pixelmusic.data.preferences.ProxyType
import com.unshoo.pixelmusic.presentation.viewmodel.ProxyTestUiState
import androidx.compose.material3.OutlinedButton
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.BlurOn
import androidx.compose.material.icons.outlined.Style
import androidx.compose.material.icons.outlined.Album
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.LinearScale
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.MovieFilter
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.automirrored.outlined.QueueMusic
import androidx.compose.material.icons.outlined.FilterAlt
import androidx.compose.material.icons.outlined.TravelExplore
import androidx.compose.material.icons.outlined.Explicit
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.automirrored.outlined.TrendingUp
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomAppBar
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextGeometricTransform
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.media3.common.util.UnstableApi
import androidx.navigation.NavController
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.Fullscreen
import com.unshoo.pixelmusic.presentation.components.drawStyledSeeker
import com.unshoo.pixelmusic.presentation.components.setBooleanPreference
import com.unshoo.pixelmusic.data.preferences.SeekerStyle
import com.unshoo.pixelmusic.R
import com.unshoo.pixelmusic.data.backup.model.BackupHistoryEntry
import com.unshoo.pixelmusic.data.backup.model.BackupOperationType
import com.unshoo.pixelmusic.data.backup.model.BackupSection
import com.unshoo.pixelmusic.data.backup.model.BackupTransferProgressUpdate
import com.unshoo.pixelmusic.data.backup.model.ModuleRestoreDetail
import com.unshoo.pixelmusic.data.backup.model.RestorePlan
import com.unshoo.pixelmusic.data.preferences.AppLanguage
import com.unshoo.pixelmusic.data.preferences.AppThemeMode
import com.unshoo.pixelmusic.data.preferences.AppFontMode
import com.unshoo.pixelmusic.data.preferences.CollagePattern
import com.unshoo.pixelmusic.data.preferences.CarouselStyle
import com.unshoo.pixelmusic.data.preferences.LaunchTab
import com.unshoo.pixelmusic.data.preferences.LibraryNavigationMode
import com.unshoo.pixelmusic.data.preferences.NavBarStyle
import com.unshoo.pixelmusic.data.preferences.ThemePreference
import com.unshoo.pixelmusic.data.preferences.PlayerBackgroundStyle
import com.unshoo.pixelmusic.data.preferences.PlayerStreamClient
import com.unshoo.pixelmusic.presentation.screens.lossless.playbackClientOptions
import com.unshoo.pixelmusic.data.model.Song
import com.unshoo.pixelmusic.data.model.LyricsSourcePreference
import com.unshoo.pixelmusic.data.model.OnlineLyricsProvider
import com.unshoo.pixelmusic.presentation.components.CollapsibleCommonTopBar
import com.unshoo.pixelmusic.presentation.components.ReorderOnlineLyricsSheet
import com.unshoo.pixelmusic.presentation.components.ExpressiveTopBarContent
import com.unshoo.pixelmusic.presentation.components.FileExplorerDialog
import com.unshoo.pixelmusic.presentation.components.MiniPlayerHeight
import com.unshoo.pixelmusic.presentation.model.SettingsCategory
import com.unshoo.pixelmusic.presentation.model.AppLauncherIcon
import com.unshoo.pixelmusic.presentation.navigation.Screen
import com.unshoo.pixelmusic.presentation.viewmodel.LyricsRefreshProgress
import com.unshoo.pixelmusic.presentation.viewmodel.PlayerViewModel
import com.unshoo.pixelmusic.presentation.viewmodel.SettingsViewModel
import com.unshoo.pixelmusic.presentation.utils.itemsUnique
import com.unshoo.pixelmusic.ui.theme.GoogleSansRounded

@androidx.annotation.OptIn(UnstableApi::class)
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SettingsCategoryScreen(
    categoryId: String,
    navController: NavController,
    playerViewModel: PlayerViewModel,
    settingsViewModel: SettingsViewModel = hiltViewModel(),
    statsViewModel: com.unshoo.pixelmusic.presentation.viewmodel.StatsViewModel = hiltViewModel(),
    onBackClick: () -> Unit
) {
    val category = SettingsCategory.fromId(categoryId) ?: return
    val context = LocalContext.current
    
    // State Collection (Duplicated from SettingsScreen for now to ensure functionality)
    val uiState by settingsViewModel.uiState.collectAsStateWithLifecycle()
    val currentAiApiKey by settingsViewModel.currentAiApiKey.collectAsStateWithLifecycle()
    val currentAiModel by settingsViewModel.currentAiModel.collectAsStateWithLifecycle()
    val currentAiSystemPrompt by settingsViewModel.currentAiSystemPrompt.collectAsStateWithLifecycle()
    val aiProvider by settingsViewModel.aiProvider.collectAsStateWithLifecycle()
    val currentPath by settingsViewModel.currentPath.collectAsStateWithLifecycle()
    val directoryChildren by settingsViewModel.currentDirectoryChildren.collectAsStateWithLifecycle()
    val availableStorages by settingsViewModel.availableStorages.collectAsStateWithLifecycle()
    val selectedStorageIndex by settingsViewModel.selectedStorageIndex.collectAsStateWithLifecycle()
    val isLoadingDirectories by settingsViewModel.isLoadingDirectories.collectAsStateWithLifecycle()
    val isExplorerPriming by settingsViewModel.isExplorerPriming.collectAsStateWithLifecycle()
    val isExplorerReady by settingsViewModel.isExplorerReady.collectAsStateWithLifecycle()
    val isCurrentDirectoryResolved by settingsViewModel.isCurrentDirectoryResolved.collectAsStateWithLifecycle()
    val isSyncing by settingsViewModel.isSyncing.collectAsStateWithLifecycle()
    val syncProgress by settingsViewModel.syncProgress.collectAsStateWithLifecycle()
    val dataTransferProgress by settingsViewModel.dataTransferProgress.collectAsStateWithLifecycle()
    val paletteRegenerateTargets by remember(category, playerViewModel) {
        if (category == SettingsCategory.DEVELOPER) {
            playerViewModel.paletteRegenerationTargets
        } else {
            kotlinx.coroutines.flow.flowOf(emptyList())
        }
    }.collectAsStateWithLifecycle(initialValue = emptyList())
    val explorerRoot = settingsViewModel.explorerRoot()

    // Local State keyed to categoryId to prevent state leaking when switching categories
    var showExplorerSheet by remember(categoryId) { mutableStateOf(false) }
    var refreshRequested by remember(categoryId) { mutableStateOf(false) }
    var syncRequestObservedRunning by remember(categoryId) { mutableStateOf(false) }
    var syncIndicatorLabel by remember(categoryId) { mutableStateOf<String?>(null) }
    var showClearLyricsDialog by remember(categoryId) { mutableStateOf(false) }
    var showReorderLyricsSheet by remember(categoryId) { mutableStateOf(false) }
    var showRebuildDatabaseWarning by remember(categoryId) { mutableStateOf(false) }
    var showRegenerateDailyMixDialog by remember(categoryId) { mutableStateOf(false) }
    var showRegenerateStatsDialog by remember(categoryId) { mutableStateOf(false) }
    var showProxyDialog by remember(categoryId) { mutableStateOf(false) }
    var editProxyEnabled by remember(categoryId, showProxyDialog) { mutableStateOf(uiState.proxyEnabled) }
    var editProxyType by remember(categoryId, showProxyDialog) { mutableStateOf(uiState.proxyType) }
    var editProxyHost by remember(categoryId, showProxyDialog) { mutableStateOf(uiState.proxyHost) }
    var editProxyPort by remember(categoryId, showProxyDialog) { mutableStateOf(uiState.proxyPort.toString()) }
    var editProxyUsername by remember(categoryId, showProxyDialog) { mutableStateOf(uiState.proxyUsername) }
    var editProxyPassword by remember(categoryId, showProxyDialog) { mutableStateOf(uiState.proxyPassword) }
    var showRegenerateAllPalettesDialog by remember(categoryId) { mutableStateOf(false) }
    var showExportDataDialog by remember(categoryId) { mutableStateOf(false) }
    var showImportFlow by remember(categoryId) { mutableStateOf(false) }
    var exportSections by remember(categoryId) { mutableStateOf(BackupSection.defaultSelection) }
    var importFileUri by remember(categoryId) { mutableStateOf<Uri?>(null) }
    var minSongDurationDraft by remember(categoryId, uiState.minSongDuration) {
        mutableStateOf(uiState.minSongDuration.toFloat())
    }
    var minTracksPerAlbumDraft by remember(categoryId, uiState.minTracksPerAlbum) {
        mutableStateOf(uiState.minTracksPerAlbum.toFloat())
    }
    var albumArtCacheLimitDraft by remember(categoryId, uiState.albumArtCacheLimitMb) {
        mutableStateOf(uiState.albumArtCacheLimitMb.toFloat())
    }
    var storageLimitDraft by remember(categoryId, uiState.storageLimitMb) {
        mutableStateOf(uiState.storageLimitMb.toFloat())
    }

    // Reset all overlays / dialogs immediately when category changes or screen exits
    DisposableEffect(categoryId) {
        onDispose {
            showExplorerSheet = false
            refreshRequested = false
            syncRequestObservedRunning = false
            syncIndicatorLabel = null
            showClearLyricsDialog = false
            showReorderLyricsSheet = false
            showRebuildDatabaseWarning = false
            showRegenerateDailyMixDialog = false
            showRegenerateStatsDialog = false
            showRegenerateAllPalettesDialog = false
            showExportDataDialog = false
            showImportFlow = false
            exportSections = BackupSection.defaultSelection
            importFileUri = null
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        if (uri != null) {
            settingsViewModel.exportAppData(uri, exportSections)
        }
    }

    val importFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            importFileUri = uri
            settingsViewModel.inspectBackupFile(uri)
        }
    }

    val downloadDirPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            val flags = android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            runCatching { context.contentResolver.takePersistableUriPermission(uri, flags) }
            settingsViewModel.setCustomDownloadPath(uri.toString())
        }
    }

    LaunchedEffect(Unit) {
        settingsViewModel.dataTransferEvents.collectLatest { message ->
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }

    LaunchedEffect(isSyncing, refreshRequested) {
        if (!refreshRequested) return@LaunchedEffect

        if (isSyncing) {
            syncRequestObservedRunning = true
        } else if (syncRequestObservedRunning) {
            Toast.makeText(context, context.getString(R.string.toast_library_sync_finished), Toast.LENGTH_SHORT).show()
            refreshRequested = false
            syncRequestObservedRunning = false
            syncIndicatorLabel = null
        }
    }

    var showPaletteRegenerateSheet by remember(categoryId) { mutableStateOf(false) }
    var isPaletteRegenerateRunning by remember(categoryId) { mutableStateOf(false) }
    var isPaletteBulkRegenerateRunning by remember(categoryId) { mutableStateOf(false) }
    var paletteBulkCompletedCount by remember(categoryId) { mutableStateOf(0) }
    var paletteBulkTotalCount by remember(categoryId) { mutableStateOf(0) }
    var paletteSongSearchQuery by remember(categoryId) { mutableStateOf("") }
    val paletteRegenerateSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isAnyPaletteRegenerateRunning = isPaletteRegenerateRunning || isPaletteBulkRegenerateRunning
    val filteredPaletteSongs = remember(paletteRegenerateTargets, paletteSongSearchQuery) {
        val query = paletteSongSearchQuery.trim()
        if (query.isBlank()) {
            paletteRegenerateTargets
        } else {
            paletteRegenerateTargets.filter { song ->
                song.title.contains(query, ignoreCase = true) ||
                    song.displayArtist.contains(query, ignoreCase = true) ||
                    song.album.contains(query, ignoreCase = true)
            }
        }
    }

    // Auto-load models when entering the AI settings page or when provider/key changes
    LaunchedEffect(category, aiProvider) {
        if (category == SettingsCategory.AI_INTEGRATION) {
            // Small delay to let StateFlows settle after navigation
            kotlinx.coroutines.delay(200)
            settingsViewModel.loadModelsForCurrentProvider()
        }
    }

    // TopBar Animations (identical to SettingsScreen)
    // TopBar Animations (identical to SettingsScreen)
    val density = LocalDensity.current
    val coroutineScope = rememberCoroutineScope()
    val lazyListState = remember(categoryId) { LazyListState() }
    
    var customCategoryTitle by remember(categoryId) { mutableStateOf<String?>(null) }
    var customCategoryOnBack by remember(categoryId) { mutableStateOf<(() -> Unit)?>(null) }
    var scrollResetTrigger by remember(categoryId) { mutableStateOf(0) }

    BackHandler(enabled = customCategoryOnBack != null) {
        customCategoryOnBack?.invoke()
    }

    val categoryTitle = customCategoryTitle ?: stringResource(category.titleRes)
    val isLongTitle = categoryTitle.length > 13
    
    val statusBarHeight = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val minTopBarHeight = 64.dp + statusBarHeight
    val maxTopBarHeight = if (isLongTitle) 200.dp else 180.dp //for 2 lines use 220 and make text use \n

    val minTopBarHeightPx = with(density) { minTopBarHeight.toPx() }
    val maxTopBarHeightPx = with(density) { maxTopBarHeight.toPx() }
    
    val titleMaxLines = if (isLongTitle) 2 else 1

    val topBarHeight = remember(maxTopBarHeightPx) { Animatable(maxTopBarHeightPx) }
    val collapseFraction by remember(minTopBarHeightPx, maxTopBarHeightPx) {
        androidx.compose.runtime.derivedStateOf {
            1f - ((topBarHeight.value - minTopBarHeightPx) /
                (maxTopBarHeightPx - minTopBarHeightPx)).coerceIn(0f, 1f)
        }
    }

    LaunchedEffect(customCategoryTitle) {
        topBarHeight.snapTo(maxTopBarHeightPx)
        lazyListState.scrollToItem(0)
    }

    LaunchedEffect(scrollResetTrigger) {
        if (scrollResetTrigger > 0) {
            topBarHeight.snapTo(maxTopBarHeightPx)
            lazyListState.scrollToItem(0)
        }
    }

    val nestedScrollConnection = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val delta = available.y
                val isScrollingDown = delta < 0

                if (!isScrollingDown &&
                                (lazyListState.firstVisibleItemIndex > 0 ||
                                        lazyListState.firstVisibleItemScrollOffset > 0)
                ) {
                    return Offset.Zero
                }

                val previousHeight = topBarHeight.value
                val newHeight =
                        (previousHeight + delta).coerceIn(minTopBarHeightPx, maxTopBarHeightPx)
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

            val targetValue =
                    if (shouldExpand && canExpand) maxTopBarHeightPx else minTopBarHeightPx

            if (topBarHeight.value != targetValue) {
                coroutineScope.launch {
                    topBarHeight.animateTo(targetValue, spring(stiffness = Spring.StiffnessMedium))
                }
            }
        }
    }

    // Force-reset all dialogs, bottom sheets, and overlays on category change / unmount
    DisposableEffect(categoryId) {
        showExplorerSheet = false
        showClearLyricsDialog = false
        showReorderLyricsSheet = false
        showRebuildDatabaseWarning = false
        showRegenerateDailyMixDialog = false
        showRegenerateStatsDialog = false
        showRegenerateAllPalettesDialog = false
        showExportDataDialog = false
        showImportFlow = false
        showPaletteRegenerateSheet = false
        onDispose {
            showExplorerSheet = false
            showClearLyricsDialog = false
            showReorderLyricsSheet = false
            showRebuildDatabaseWarning = false
            showRegenerateDailyMixDialog = false
            showRegenerateStatsDialog = false
            showRegenerateAllPalettesDialog = false
            showExportDataDialog = false
            showImportFlow = false
            showPaletteRegenerateSheet = false
        }
    }

    Box(
        modifier = Modifier
            .nestedScroll(nestedScrollConnection)
            .fillMaxSize()
    ) {
        val currentTopBarHeightDp = with(density) { topBarHeight.value.toDp() }
        
        LazyColumn(
            state = lazyListState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                top = currentTopBarHeightDp + 8.dp,
                start = 16.dp,
                end = 16.dp,
                bottom = MiniPlayerHeight + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 16.dp
            )
        ) {
            item {
               // Use a simple Column for now, or ExpressiveSettingsGroup if preferred strictly for items
               Column(
                    modifier = Modifier.background(Color.Transparent)
               ) {
                     when (category) {
                        SettingsCategory.CONTENT -> {
                            SettingsSubsection(title = stringResource(R.string.settings_content_customization_section)) {
                                ThemeSelectorItem(
                                    label = stringResource(R.string.settings_content_language_title),
                                    description = stringResource(R.string.settings_content_language_desc),
                                    options = com.unshoo.pixelmusic.data.preferences.LanguageCodeToName,
                                    selectedKey = uiState.contentLanguage,
                                    onSelectionChanged = { key ->
                                        settingsViewModel.setContentLanguage(key)
                                    },
                                    leadingIcon = { Icon(Icons.Outlined.Translate, null, tint = MaterialTheme.colorScheme.secondary) }
                                )
                                ThemeSelectorItem(
                                    label = stringResource(R.string.settings_content_country_title),
                                    description = stringResource(R.string.settings_content_country_desc),
                                    options = com.unshoo.pixelmusic.data.preferences.CountryCodeToName,
                                    selectedKey = uiState.contentCountry,
                                    onSelectionChanged = { key ->
                                        settingsViewModel.setContentCountry(key)
                                    },
                                    leadingIcon = { Icon(Icons.Outlined.Public, null, tint = MaterialTheme.colorScheme.secondary) }
                                )
                                ThemeSelectorItem(
                                    label = stringResource(R.string.settings_playlist_suggestion_title),
                                    description = stringResource(R.string.settings_playlist_suggestion_desc),
                                    options = mapOf(
                                        com.unshoo.pixelmusic.data.preferences.PlaylistSuggestionSource.PLAYLIST_TITLE.name to "Playlist Title",
                                        com.unshoo.pixelmusic.data.preferences.PlaylistSuggestionSource.PLAYLIST_CONTENT.name to "Playlist Content",
                                        com.unshoo.pixelmusic.data.preferences.PlaylistSuggestionSource.BOTH.name to "Both"
                                    ),
                                    selectedKey = uiState.playlistSuggestionSource.name,
                                    onSelectionChanged = { key ->
                                        settingsViewModel.setPlaylistSuggestionSource(
                                            com.unshoo.pixelmusic.data.preferences.PlaylistSuggestionSource.valueOf(key)
                                        )
                                    },
                                    leadingIcon = { Icon(Icons.AutoMirrored.Outlined.QueueMusic, null, tint = MaterialTheme.colorScheme.secondary) }
                                )
                                SwitchSettingItem(
                                    title = stringResource(R.string.settings_hide_explicit_title),
                                    subtitle = stringResource(R.string.settings_hide_explicit_desc),
                                    checked = uiState.hideExplicit,
                                    onCheckedChange = { settingsViewModel.setHideExplicit(it) },
                                    leadingIcon = { Icon(Icons.Outlined.Explicit, null, tint = MaterialTheme.colorScheme.secondary) }
                                )
                                SwitchSettingItem(
                                    title = stringResource(R.string.settings_hide_video_title),
                                    subtitle = stringResource(R.string.settings_hide_video_desc),
                                    checked = uiState.hideVideo,
                                    onCheckedChange = { settingsViewModel.setHideVideo(it) },
                                    leadingIcon = { Icon(Icons.Outlined.VideoLibrary, null, tint = MaterialTheme.colorScheme.secondary) }
                                )
                                SwitchSettingItem(
                                    title = stringResource(R.string.settings_filter_cover_lofi_title),
                                    subtitle = stringResource(R.string.settings_filter_cover_lofi_desc),
                                    checked = uiState.filterCoverAndLofi,
                                    onCheckedChange = { settingsViewModel.setFilterCoverAndLofi(it) },
                                    leadingIcon = { Icon(Icons.Outlined.FilterAlt, null, tint = MaterialTheme.colorScheme.secondary) }
                                )
                                ThemeSelectorItem(
                                    label = stringResource(R.string.settings_my_top_size_title),
                                    description = stringResource(R.string.settings_my_top_size_desc),
                                    options = mapOf(
                                        "20" to "20 songs",
                                        "50" to "50 songs",
                                        "100" to "100 songs"
                                    ),
                                    selectedKey = uiState.topSize,
                                    onSelectionChanged = { key ->
                                        settingsViewModel.setTopSize(key)
                                    },
                                    leadingIcon = { Icon(Icons.AutoMirrored.Outlined.TrendingUp, null, tint = MaterialTheme.colorScheme.secondary) }
                                )
                            }
                        }
                        SettingsCategory.LIBRARY -> {
                            SettingsSubsection(title = stringResource(R.string.setcat_library_structure)) {
                                SettingsItem(
                                    title = stringResource(R.string.setcat_excluded_directories_title),
                                    subtitle = stringResource(R.string.setcat_excluded_directories_subtitle),
                                    leadingIcon = { Icon(Icons.Outlined.Folder, null, tint = MaterialTheme.colorScheme.secondary) },
                                    trailingIcon = { Icon(Icons.Rounded.ChevronRight, stringResource(R.string.cd_open), tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                                    onClick = {
                                        showExplorerSheet = true
                                        settingsViewModel.openExplorer()
                                    }
                                )
                                SettingsItem(
                                    title = stringResource(R.string.setcat_artists_title),
                                    subtitle = stringResource(R.string.setcat_artists_subtitle),
                                    leadingIcon = { Icon(Icons.Outlined.Person, null, tint = MaterialTheme.colorScheme.secondary) },
                                    trailingIcon = { Icon(Icons.Rounded.ChevronRight, stringResource(R.string.cd_open), tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                                    onClick = { navController.navigateSafely(Screen.ArtistSettings.route) }
                                )
                                val customDownloadPath by settingsViewModel.customDownloadPath.collectAsStateWithLifecycle()
                                val downloadDirLabel = remember(customDownloadPath) {
                                    customDownloadPath.takeIf { it.isNotBlank() }?.let { raw ->
                                        runCatching {
                                            android.provider.DocumentsContract.getTreeDocumentId(android.net.Uri.parse(raw))
                                                .replace("primary:", "Internal storage/")
                                        }.getOrNull() ?: raw
                                    }
                                }
                                SettingsItem(
                                    title = stringResource(R.string.settings_download_directory_title),
                                    subtitle = downloadDirLabel ?: stringResource(R.string.settings_download_directory_default),
                                    leadingIcon = { Icon(Icons.Outlined.Folder, null, tint = MaterialTheme.colorScheme.secondary) },
                                    trailingIcon = {
                                        if (customDownloadPath.isNotBlank()) {
                                            val resetDoneMsg = stringResource(R.string.settings_download_directory_reset_done)
                                            IconButton(onClick = {
                                                settingsViewModel.resetDownloadPathToDefault()
                                                Toast.makeText(context, resetDoneMsg, Toast.LENGTH_SHORT).show()
                                            }) {
                                                Icon(
                                                    Icons.Rounded.Restore,
                                                    contentDescription = stringResource(R.string.settings_download_directory_reset),
                                                    tint = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        } else {
                                            Icon(Icons.Rounded.ChevronRight, stringResource(R.string.cd_open), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    },
                                    onClick = { downloadDirPickerLauncher.launch(null) }
                                )
                                ThemeSelectorItem(
                                    label = stringResource(R.string.settings_download_audio_quality_title),
                                    description = stringResource(R.string.settings_download_audio_quality_desc),
                                    options = buildMap {
                                        if (uiState.isLosslessAvailable) put(com.unshoo.pixelmusic.data.preferences.DownloadAudioQuality.MAX.name, com.unshoo.pixelmusic.data.preferences.DownloadAudioQuality.MAX.label)
                                        put(com.unshoo.pixelmusic.data.preferences.DownloadAudioQuality.HIGH.name, com.unshoo.pixelmusic.data.preferences.DownloadAudioQuality.HIGH.label)
                                        put(com.unshoo.pixelmusic.data.preferences.DownloadAudioQuality.MEDIUM.name, com.unshoo.pixelmusic.data.preferences.DownloadAudioQuality.MEDIUM.label)
                                        put(com.unshoo.pixelmusic.data.preferences.DownloadAudioQuality.LOW.name, com.unshoo.pixelmusic.data.preferences.DownloadAudioQuality.LOW.label)
                                    },
                                    selectedKey = uiState.downloadAudioQuality.name,
                                    onSelectionChanged = { key ->
                                        settingsViewModel.setDownloadAudioQuality(com.unshoo.pixelmusic.data.preferences.DownloadAudioQuality.valueOf(key))
                                    },
                                    leadingIcon = { Icon(painterResource(R.drawable.outline_high_quality_24), null, tint = MaterialTheme.colorScheme.secondary) }
                                )
                            }

                            SettingsSubsection(title = stringResource(R.string.setcat_filtering)) {
                                SliderSettingsItem(
                                    label = stringResource(R.string.setcat_min_song_duration),
                                    value = minSongDurationDraft,
                                    valueRange = 0f..120000f,
                                    steps = 23,
                                    onValueChange = { minSongDurationDraft = it },
                                    onValueChangeFinished = {
                                        val selectedDuration = minSongDurationDraft.toInt()
                                        if (selectedDuration != uiState.minSongDuration) {
                                            settingsViewModel.setMinSongDuration(selectedDuration)
                                        }
                                    },
                                    valueText = { value -> "${(value / 1000).toInt()}s" }
                                )
                                SliderSettingsItem(
                                    label = stringResource(R.string.setcat_min_tracks_per_album),
                                    value = minTracksPerAlbumDraft,
                                    valueRange = 1f..5f,
                                    steps = 3, // 1, 2, 3, 4, 5
                                    onValueChange = { minTracksPerAlbumDraft = it },
                                    onValueChangeFinished = {
                                        val selectedTracks = minTracksPerAlbumDraft.toInt()
                                        if (selectedTracks != uiState.minTracksPerAlbum) {
                                            settingsViewModel.setMinTracksPerAlbum(selectedTracks)
                                        }
                                    },
                                    valueText = { value -> "${value.toInt()}" }
                                )
                                SliderSettingsItem(
                                    label = stringResource(R.string.setcat_album_art_cache_limit),
                                    value = albumArtCacheLimitDraft,
                                    valueRange = 50f..1500f,
                                    steps = 28, // 50, 100, 150, ... 1500 (30 stops)
                                    onValueChange = { albumArtCacheLimitDraft = it },
                                    onValueChangeFinished = {
                                        val selectedLimit = albumArtCacheLimitDraft.toInt()
                                        if (selectedLimit != uiState.albumArtCacheLimitMb) {
                                            settingsViewModel.setAlbumArtCacheLimitMb(selectedLimit)
                                        }
                                    },
                                    valueText = { value -> "${value.toInt()} MB" }
                                )
                                SliderSettingsItem(
                                    label = stringResource(R.string.setcat_music_storage_limit_title),
                                    value = storageLimitDraft,
                                    valueRange = 0f..20480f,
                                    steps = 39,
                                    onValueChange = { storageLimitDraft = it },
                                    onValueChangeFinished = {
                                        val selectedLimit = storageLimitDraft.toInt()
                                        if (selectedLimit != uiState.storageLimitMb) {
                                            settingsViewModel.setStorageLimitMb(selectedLimit)
                                        }
                                    },
                                    valueText = { value ->
                                        if (value.toInt() == 0) "Unlimited"
                                        else if (value >= 1024) {
                                            val gb = value / 1024f
                                            if (gb % 1f == 0f) "${gb.toInt()} GB" else "%.1f GB".format(gb)
                                        }
                                        else "${value.toInt()} MB"
                                    }
                                )
                            }

                            SettingsSubsection(title = stringResource(R.string.setcat_sync_scanning)) {
                                RefreshLibraryItem(
                                    isSyncing = isSyncing,
                                    syncProgress = syncProgress,
                                    activeOperationLabel = if (isSyncing) syncIndicatorLabel else null,
                                    onFullSync = {
                                        if (isSyncing) return@RefreshLibraryItem
                                        refreshRequested = true
                                        syncRequestObservedRunning = false
                                        syncIndicatorLabel = context.getString(R.string.setcat_sync_full_rescan_label)
                                        Toast.makeText(context, context.getString(R.string.toast_full_rescan_started), Toast.LENGTH_SHORT).show()
                                        settingsViewModel.fullSyncLibrary()
                                    },
                                    onRebuild = {
                                        if (isSyncing) return@RefreshLibraryItem
                                        showRebuildDatabaseWarning = true
                                    }
                                )
                                SwitchSettingItem(
                                    title = stringResource(R.string.setcat_auto_scan_lrc_title),
                                    subtitle = stringResource(R.string.setcat_auto_scan_lrc_subtitle),
                                    checked = uiState.autoScanLrcFiles,
                                    onCheckedChange = { settingsViewModel.setAutoScanLrcFiles(it) },
                                    leadingIcon = { Icon(Icons.Outlined.Folder, null, tint = MaterialTheme.colorScheme.secondary) }
                                )
                            }

                            SettingsSubsection(
                                title = stringResource(R.string.setcat_lyrics_management),
                                addBottomSpace = false
                            ) {
                                ThemeSelectorItem(
                                    label = stringResource(R.string.setcat_lyrics_source_priority_label),
                                    description = stringResource(R.string.setcat_lyrics_source_priority_desc),
                                    options = mapOf(
                                        LyricsSourcePreference.EMBEDDED_FIRST.name to stringResource(R.string.setcat_lyrics_embedded_first),
                                        LyricsSourcePreference.API_FIRST.name to stringResource(R.string.setcat_lyrics_online_first),
                                        LyricsSourcePreference.LOCAL_FIRST.name to stringResource(R.string.setcat_lyrics_local_first)
                                    ),
                                    selectedKey = uiState.lyricsSourcePreference.name,
                                    onSelectionChanged = { key ->
                                        settingsViewModel.setLyricsSourcePreference(
                                            LyricsSourcePreference.fromName(key)
                                        )
                                    },
                                    leadingIcon = { Icon(painterResource(R.drawable.rounded_lyrics_24), null, tint = MaterialTheme.colorScheme.secondary) }
                                )
                                SettingsItem(
                                    title = stringResource(R.string.online_lyrics_order),
                                    subtitle = OnlineLyricsProvider.formatSummary(uiState.onlineLyricsOrder),
                                    leadingIcon = { Icon(painterResource(R.drawable.rounded_lyrics_24), null, tint = MaterialTheme.colorScheme.secondary) },
                                    onClick = { showReorderLyricsSheet = true }
                                )
                                SettingsItem(
                                    title = stringResource(R.string.setcat_reset_imported_lyrics_title),
                                    subtitle = stringResource(R.string.setcat_reset_imported_lyrics_subtitle),
                                    leadingIcon = { Icon(Icons.Outlined.ClearAll, null, tint = MaterialTheme.colorScheme.secondary) },
                                    onClick = { showClearLyricsDialog = true }
                                )
                            }

                            SettingsSubsection(title = stringResource(R.string.presentation_batch_f_exp_visual_quality)) {
                                ThemeSelectorItem(
                                    label = stringResource(R.string.setcat_album_art_quality_wifi_title),
                                    description = stringResource(R.string.setcat_album_art_quality_wifi_desc),
                                    options = mapOf(
                                        AlbumArtQuality.LOW.name to stringResource(R.string.presentation_batch_f_album_art_quality_low_line),
                                        AlbumArtQuality.MEDIUM.name to stringResource(R.string.presentation_batch_f_album_art_quality_medium_line),
                                        AlbumArtQuality.HIGH.name to stringResource(R.string.presentation_batch_f_album_art_quality_high_line),
                                        AlbumArtQuality.ORIGINAL.name to stringResource(R.string.presentation_batch_f_album_art_quality_original_line)
                                    ),
                                    selectedKey = uiState.albumArtQuality.name,
                                    onSelectionChanged = { key ->
                                        settingsViewModel.setAlbumArtQuality(AlbumArtQuality.valueOf(key))
                                    },
                                    leadingIcon = { Icon(painterResource(R.drawable.rounded_wifi_24), null, tint = MaterialTheme.colorScheme.secondary) }
                                )
                                ThemeSelectorItem(
                                    label = stringResource(R.string.setcat_album_art_quality_mobile_title),
                                    description = stringResource(R.string.setcat_album_art_quality_mobile_desc),
                                    options = mapOf(
                                        AlbumArtQuality.LOW.name to stringResource(R.string.presentation_batch_f_album_art_quality_low_line),
                                        AlbumArtQuality.MEDIUM.name to stringResource(R.string.presentation_batch_f_album_art_quality_medium_line),
                                        AlbumArtQuality.HIGH.name to stringResource(R.string.presentation_batch_f_album_art_quality_high_line),
                                        AlbumArtQuality.ORIGINAL.name to stringResource(R.string.presentation_batch_f_album_art_quality_original_line)
                                    ),
                                    selectedKey = uiState.albumArtQualityMobile.name,
                                    onSelectionChanged = { key ->
                                        settingsViewModel.setAlbumArtQualityMobile(AlbumArtQuality.valueOf(key))
                                    },
                                    leadingIcon = { Icon(painterResource(R.drawable.rounded_mobile_speaker_24), null, tint = MaterialTheme.colorScheme.secondary) }
                                )
                            }
                        }
                        SettingsCategory.NOW_PLAYING -> {
                            val seekerStyle by settingsViewModel.seekerStyle.collectAsStateWithLifecycle()
                            val seekerAnimationEnabled by settingsViewModel.seekerAnimationEnabled.collectAsStateWithLifecycle()
                            val seekerAnimationDurationMs by settingsViewModel.seekerAnimationDurationMs.collectAsStateWithLifecycle()
                            var seekerDurationDraft by remember(categoryId, seekerAnimationDurationMs) {
                                mutableStateOf(seekerAnimationDurationMs.toFloat())
                            }

                            SettingsSubsection(title = stringResource(R.string.player_style_group)) {
                                ThemeSelectorItem(
                                    label = stringResource(R.string.setcat_player_theme_label),
                                    description = stringResource(R.string.setcat_player_theme_desc),
                                    options = mapOf(
                                        ThemePreference.ALBUM_ART to stringResource(R.string.setcat_player_theme_album_art),
                                        ThemePreference.GLOBAL to stringResource(R.string.setcat_player_theme_global),
                                        ThemePreference.DYNAMIC to stringResource(R.string.setcat_player_theme_dynamic)
                                    ),
                                    selectedKey = uiState.playerThemePreference,
                                    onSelectionChanged = { settingsViewModel.setPlayerThemePreference(it) },
                                    leadingIcon = { Icon(Icons.Outlined.PlayCircle, null, tint = MaterialTheme.colorScheme.secondary) }
                                )
                                SettingsItem(
                                    title = stringResource(R.string.setcat_album_art_palette_title),
                                    subtitle = stringResource(R.string.setcat_album_art_palette_subtitle, uiState.albumArtPaletteStyle.label),
                                    leadingIcon = { Icon(Icons.Outlined.Style, null, tint = MaterialTheme.colorScheme.secondary) },
                                    trailingIcon = { Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                                    onClick = { navController.navigateSafely(Screen.PaletteStyle.route) }
                                )
                                PlayerLayoutItem {
                                    navController.navigateSafely(Screen.PlayerLayoutStyle.route)
                                }
                            }
                            SettingsSubsection(title = stringResource(R.string.player_art_group)) {
                                ThemeSelectorItem(
                                    label = stringResource(R.string.setcat_carousel_style_label),
                                    description = stringResource(R.string.setcat_carousel_style_desc),
                                    options = mapOf(
                                        CarouselStyle.NO_PEEK to stringResource(R.string.setcat_carousel_no_peek),
                                        CarouselStyle.ONE_PEEK to stringResource(R.string.setcat_carousel_one_peek)
                                    ),
                                    selectedKey = uiState.carouselStyle,
                                    onSelectionChanged = { settingsViewModel.setCarouselStyle(it) },
                                    leadingIcon = { Icon(painterResource(R.drawable.rounded_view_carousel_24), null, tint = MaterialTheme.colorScheme.secondary) }
                                )
                                SwitchSettingItem(
                                    title = stringResource(R.string.setcat_show_player_file_info_title),
                                    subtitle = stringResource(R.string.setcat_show_player_file_info_subtitle),
                                    checked = uiState.showPlayerFileInfo,
                                    onCheckedChange = { settingsViewModel.setShowPlayerFileInfo(it) },
                                    leadingIcon = { Icon(painterResource(R.drawable.rounded_attach_file_24), null, tint = MaterialTheme.colorScheme.secondary) }
                                )
                                SwitchSettingItem(
                                    title = stringResource(R.string.setcat_telegram_artwork_title),
                                    subtitle = stringResource(R.string.setcat_telegram_artwork_desc),
                                    checked = uiState.telegramUseOnlineAlbumArt,
                                    onCheckedChange = settingsViewModel::setTelegramUseOnlineAlbumArt,
                                    leadingIcon = { Icon(Icons.Outlined.Album, null, tint = MaterialTheme.colorScheme.secondary) }
                                )
                            }
                            SettingsSubsection(title = stringResource(R.string.player_controls_group)) {
                                run {
                                    val ctx = LocalContext.current
                                    val prefScope = rememberCoroutineScope()
                                    val morphControls by com.unshoo.pixelmusic.presentation.components.rememberBooleanPreference(
                                        ctx, com.unshoo.pixelmusic.presentation.components.UiEffectPreferenceKeys.FULL_PLAYER_MORPH_CONTROLS, true
                                    )
                                    SwitchSettingItem(
                                        title = stringResource(R.string.ui_label_animate_controls_on_open),
                                        subtitle = stringResource(R.string.ui_label_smoothly_morph_album_art_title_and_playback_controls_from_the_min),
                                        checked = morphControls,
                                        onCheckedChange = { enabled ->
                                            prefScope.launch {
                                                ctx.applicationContext.setBooleanPreference(
                                                    com.unshoo.pixelmusic.presentation.components.UiEffectPreferenceKeys.FULL_PLAYER_MORPH_CONTROLS,
                                                    enabled
                                                )
                                            }
                                        },
                                        leadingIcon = { Icon(Icons.Rounded.GraphicEq, null, tint = MaterialTheme.colorScheme.secondary) }
                                    )
                                }
                                run {
                                    val ctx = LocalContext.current
                                    val prefScope = rememberCoroutineScope()
                                    val fullscreen by com.unshoo.pixelmusic.presentation.components.rememberBooleanPreference(
                                        ctx, com.unshoo.pixelmusic.presentation.components.UiEffectPreferenceKeys.FULL_PLAYER_FULLSCREEN, true
                                    )
                                    SwitchSettingItem(
                                        title = stringResource(R.string.setcat_fullscreen_player_title),
                                        subtitle = stringResource(R.string.setcat_fullscreen_player_subtitle),
                                        checked = fullscreen,
                                        onCheckedChange = { enabled ->
                                            prefScope.launch {
                                                ctx.applicationContext.setBooleanPreference(
                                                    com.unshoo.pixelmusic.presentation.components.UiEffectPreferenceKeys.FULL_PLAYER_FULLSCREEN,
                                                    enabled
                                                )
                                            }
                                        },
                                        leadingIcon = { Icon(Icons.Rounded.Fullscreen, null, tint = MaterialTheme.colorScheme.secondary) }
                                    )
                                }
                                SeekerStyleSelectorItem(
                                    selectedStyle = seekerStyle,
                                    onSelectStyle = settingsViewModel::setSeekerStyle,
                                )
                                SwitchSettingItem(
                                    title = stringResource(R.string.settings_seeker_animation_title),
                                    subtitle = stringResource(R.string.settings_seeker_animation_desc),
                                    checked = seekerAnimationEnabled,
                                    onCheckedChange = settingsViewModel::setSeekerAnimationEnabled,
                                    leadingIcon = { Icon(Icons.Rounded.LinearScale, null, tint = MaterialTheme.colorScheme.secondary) }
                                )
                                AnimatedVisibility(
                                    visible = seekerAnimationEnabled,
                                    enter = expandVertically(animationSpec = spring(dampingRatio = 0.8f, stiffness = 400f)) +
                                        fadeIn(animationSpec = spring(stiffness = 400f)),
                                    exit = shrinkVertically(animationSpec = spring(stiffness = 500f)) +
                                        fadeOut(animationSpec = spring(stiffness = 500f))
                                ) {
                                    SliderSettingsItem(
                                        label = stringResource(R.string.settings_seeker_animation_duration_label),
                                        value = seekerDurationDraft,
                                        valueRange = com.unshoo.pixelmusic.data.preferences.MIN_SEEKER_ANIMATION_DURATION_MS.toFloat()..
                                            com.unshoo.pixelmusic.data.preferences.MAX_SEEKER_ANIMATION_DURATION_MS.toFloat(),
                                        steps = 20,
                                        onValueChange = { raw ->
                                            seekerDurationDraft = (((raw / 50f).roundToInt()) * 50)
                                                .coerceIn(
                                                    com.unshoo.pixelmusic.data.preferences.MIN_SEEKER_ANIMATION_DURATION_MS,
                                                    com.unshoo.pixelmusic.data.preferences.MAX_SEEKER_ANIMATION_DURATION_MS
                                                )
                                                .toFloat()
                                        },
                                        onValueChangeFinished = {
                                            val selected = seekerDurationDraft.toInt()
                                            if (selected != seekerAnimationDurationMs) {
                                                settingsViewModel.setSeekerAnimationDurationMs(selected)
                                            }
                                        },
                                        valueText = { value ->
                                            val ms = value.toInt()
                                            if (ms == com.unshoo.pixelmusic.data.preferences.DEFAULT_SEEKER_ANIMATION_DURATION_MS) {
                                                "${ms}ms (${context.getString(R.string.settings_seeker_animation_duration_default)})"
                                            } else {
                                                "${ms}ms"
                                            }
                                        }
                                    )
                                }
                            }
                        }
                        SettingsCategory.APPEARANCE -> {
                            val useSmoothCorners by settingsViewModel.useSmoothCorners.collectAsStateWithLifecycle()
                            val highRefreshRate by settingsViewModel.highRefreshRate.collectAsStateWithLifecycle()
                            val showScrollbar by settingsViewModel.showScrollbar.collectAsStateWithLifecycle()
                            SettingsSubsection(title = stringResource(R.string.tab_home)) {
                                SettingsItem(
                                    title = stringResource(R.string.customize_home_title),
                                    subtitle = stringResource(R.string.customize_home_desc),
                                    leadingIcon = { Icon(Icons.Outlined.GridView, null, tint = MaterialTheme.colorScheme.secondary) },
                                    trailingIcon = { Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                                    onClick = { navController.navigateSafely(Screen.CustomizeHome.route) }
                                )
                                SettingsItem(
                                    title = stringResource(R.string.widget_studio_title),
                                    subtitle = stringResource(R.string.pm_desc),
                                    leadingIcon = { Icon(Icons.Outlined.Widgets, null, tint = MaterialTheme.colorScheme.secondary) },
                                    trailingIcon = { Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                                    onClick = { navController.navigateSafely(Screen.WidgetStudio.route) }
                                )
                            }

                            SettingsSubsection(title = stringResource(R.string.setcat_global_theme)) {
                                ThemeSelectorItem(
                                    label = stringResource(R.string.setcat_language_label),
                                    description = stringResource(R.string.setcat_language_desc),
                                    options = AppLanguage.getLanguageOptions(context),
                                    selectedKey = uiState.appLanguageTag,
                                    onSelectionChanged = {
                                        settingsViewModel.setAppLanguage(it)
                                        (context as? Activity)?.recreate()
                                    },
                                    leadingIcon = { Icon(Icons.Outlined.Language, null, tint = MaterialTheme.colorScheme.secondary) }
                                )
                                ThemeSelectorItem(
                                    label = stringResource(R.string.setcat_app_theme_label),
                                    description = stringResource(R.string.setcat_app_theme_desc),
                                    options = mapOf(
                                        AppThemeMode.LIGHT to stringResource(R.string.setcat_theme_light),
                                        AppThemeMode.DARK to stringResource(R.string.setcat_theme_dark),
                                        AppThemeMode.FOLLOW_SYSTEM to stringResource(R.string.setcat_theme_follow_system)
                                    ),
                                    selectedKey = uiState.appThemeMode,
                                    onSelectionChanged = { settingsViewModel.setAppThemeMode(it) },
                                    leadingIcon = { Icon(Icons.Outlined.LightMode, null, tint = MaterialTheme.colorScheme.secondary) }
                                )
                                val isSystemInDarkTheme = isSystemInDarkTheme()
                                val isDarkActive = remember(uiState.appThemeMode, isSystemInDarkTheme) {
                                    uiState.appThemeMode == AppThemeMode.DARK ||
                                            (uiState.appThemeMode == AppThemeMode.FOLLOW_SYSTEM && isSystemInDarkTheme)
                                }
                                if (isDarkActive) {
                                    SwitchSettingItem(
                                        title = stringResource(R.string.settings_pitch_black_title),
                                        subtitle = stringResource(R.string.settings_pitch_black_desc),
                                        checked = uiState.pitchBlackEnabled,
                                        onCheckedChange = { settingsViewModel.setPitchBlackEnabled(it) },
                                        leadingIcon = { Icon(Icons.Rounded.DarkMode, null, tint = MaterialTheme.colorScheme.secondary) }
                                    )
                                }
                                ThemeSelectorItem(
                                    label = stringResource(R.string.setcat_app_font_label),
                                    description = stringResource(R.string.setcat_app_font_desc),
                                    options = mapOf(
                                        AppFontMode.APP_DEFAULT to stringResource(R.string.setcat_font_pixelmusic),
                                        AppFontMode.SYSTEM to stringResource(R.string.setcat_font_system)
                                    ),
                                    selectedKey = uiState.appFontMode,
                                    onSelectionChanged = { settingsViewModel.setAppFontMode(it) },
                                    leadingIcon = { Icon(Icons.Outlined.Style, null, tint = MaterialTheme.colorScheme.secondary) }
                                )
                                AppIconStyleItem(
                                    selectedIcon = AppLauncherIcon.fromId(uiState.appLauncherIcon),
                                    onIconSelected = { icon ->
                                        settingsViewModel.setAppLauncherIcon(context, icon)
                                    },
                                    useSmoothCorners = useSmoothCorners
                                )
                                ThemePresetSelectorItem(
                                    selectedKey = uiState.colorPalette,
                                    onPresetSelected = settingsViewModel::setColorPalette,
                                    useSmoothCorners = useSmoothCorners
                                )
                                SwitchSettingItem(
                                    title = stringResource(R.string.setcat_smooth_corners_title),
                                    subtitle = stringResource(R.string.setcat_smooth_corners_subtitle),
                                    checked = useSmoothCorners,
                                    onCheckedChange = settingsViewModel::setUseSmoothCorners,
                                    leadingIcon = { Icon(painterResource(R.drawable.rounded_rounded_corner_24), null, tint = MaterialTheme.colorScheme.secondary) }
                                )
                                SwitchSettingItem(
                                    title = stringResource(R.string.settings_high_refresh_rate_title),
                                    subtitle = stringResource(R.string.settings_high_refresh_rate_subtitle),
                                    checked = highRefreshRate,
                                    onCheckedChange = settingsViewModel::setHighRefreshRate,
                                    leadingIcon = { Icon(Icons.Outlined.Speed, null, tint = MaterialTheme.colorScheme.secondary) }
                                )
                                SwitchSettingItem(
                                    title = stringResource(R.string.settings_show_scrollbar_title),
                                    subtitle = stringResource(R.string.settings_show_scrollbar_desc),
                                    checked = showScrollbar,
                                    onCheckedChange = settingsViewModel::setShowScrollbar,
                                    leadingIcon = { Icon(Icons.Rounded.UnfoldMore, null, tint = MaterialTheme.colorScheme.secondary) }
                                )
                                SettingsItem(
                                    title = stringResource(R.string.blur_settings_title),
                                    subtitle = stringResource(R.string.blur_settings_desc),
                                    leadingIcon = { Icon(Icons.Outlined.BlurOn, null, tint = MaterialTheme.colorScheme.secondary) },
                                    trailingIcon = { Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                                    onClick = { navController.navigateSafely(Screen.BlurSettings.route) }
                                )
                            }

                            SettingsItem(
                                title = stringResource(R.string.setcat_now_playing),
                                subtitle = stringResource(R.string.player_settings_summary),
                                leadingIcon = { Icon(Icons.Outlined.PlayCircle, null, tint = MaterialTheme.colorScheme.secondary) },
                                trailingIcon = { Icon(Icons.Rounded.ChevronRight, null) },
                                shape = RoundedCornerShape(24.dp),
                                onClick = { navController.navigateSafely(Screen.SettingsCategory.createRoute(SettingsCategory.NOW_PLAYING.id)) }
                            )
                            Spacer(Modifier.height(14.dp))
                            SettingsSubsection(title = stringResource(R.string.setcat_navigation_bar)) {
                                val isExpressiveNav = uiState.navBarStyle == NavBarStyle.FLOATING_PILL
                                val collapseOnScroll by settingsViewModel.navBarCollapseOnScroll.collectAsStateWithLifecycle()
                                val alwaysCollapsed by settingsViewModel.navBarAlwaysCollapsed.collectAsStateWithLifecycle()

                                NavBarStyleItem(
                                    style = uiState.navBarStyle,
                                    onClick = { navController.navigateSafely(Screen.NavBarStyle.route) },
                                )
                                SwitchSettingItem(
                                    title = stringResource(R.string.setcat_compact_mode_title),
                                    subtitle = stringResource(R.string.setcat_compact_mode_subtitle),
                                    checked = uiState.navBarCompactMode,
                                    enabled = true,
                                    onCheckedChange = { settingsViewModel.setNavBarCompactMode(it) },
                                    leadingIcon = {
                                        Icon(
                                            painterResource(R.drawable.rounded_view_week_24),
                                            null,
                                            tint = MaterialTheme.colorScheme.secondary,
                                        )
                                    },
                                )
                                Surface(
                                    onClick = { if (!isExpressiveNav) navController.navigateSafely("nav_bar_corner_radius") },
                                    enabled = !isExpressiveNav,
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    shape = RoundedCornerShape(4.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .settingsHighlight(stringResource(R.string.setcat_navbar_corner_title)),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(16.dp).fillMaxWidth(),
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .size(48.dp)
                                                .clip(androidx.compose.foundation.shape.CircleShape)
                                                .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f)),
                                        ) {
                                            Icon(
                                                painterResource(R.drawable.rounded_rounded_corner_24),
                                                null,
                                                tint = MaterialTheme.colorScheme.secondary,
                                            )
                                        }
                                        Spacer(Modifier.width(16.dp))
                                        Column(
                                            modifier = Modifier.weight(1f).padding(end = 8.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            Text(
                                                text = stringResource(R.string.setcat_navbar_corner_title),
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (!isExpressiveNav) MaterialTheme.colorScheme.onSurface
                                                    else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                                            )
                                            Text(
                                                text = stringResource(R.string.setcat_navbar_corner_subtitle),
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = if (!isExpressiveNav) MaterialTheme.colorScheme.onSurfaceVariant
                                                    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                            )
                                        }
                                        Box(modifier = Modifier.size(24.dp), contentAlignment = Alignment.Center) {
                                            Icon(
                                                Icons.Rounded.ChevronRight,
                                                null,
                                                tint = if (!isExpressiveNav) MaterialTheme.colorScheme.onSurfaceVariant
                                                    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                                            )
                                        }
                                    }
                                }
                                if (isExpressiveNav) {
                                    SwitchSettingItem(
                                        title = stringResource(R.string.navbar_collapse_on_scroll_title),
                                        subtitle = stringResource(R.string.navbar_collapse_on_scroll_desc),
                                        checked = collapseOnScroll,
                                        enabled = !alwaysCollapsed,
                                        onCheckedChange = { settingsViewModel.setNavBarCollapseOnScroll(it) },
                                        leadingIcon = {
                                            Icon(
                                                painterResource(R.drawable.rounded_view_week_24),
                                                null,
                                                tint = MaterialTheme.colorScheme.secondary,
                                            )
                                        },
                                    )
                                    SwitchSettingItem(
                                        title = stringResource(R.string.navbar_always_collapsed_title),
                                        subtitle = stringResource(R.string.navbar_always_collapsed_desc),
                                        checked = alwaysCollapsed,
                                        onCheckedChange = { settingsViewModel.setNavBarAlwaysCollapsed(it) },
                                        leadingIcon = {
                                            Icon(
                                                painterResource(R.drawable.rounded_view_week_24),
                                                null,
                                                tint = MaterialTheme.colorScheme.secondary,
                                            )
                                        },
                                    )
                                }
                            }

                            SettingsSubsection(title = stringResource(R.string.setcat_animated_canvas_section)) {
                                val animatedCanvasEnabled by settingsViewModel.animatedCanvasEnabled.collectAsStateWithLifecycle()
                                SwitchSettingItem(
                                    title = stringResource(R.string.setcat_animated_canvas_title),
                                    subtitle = stringResource(R.string.setcat_animated_canvas_subtitle),
                                    checked = animatedCanvasEnabled,
                                    onCheckedChange = { settingsViewModel.setAnimatedCanvasEnabled(it) },
                                    leadingIcon = { Icon(Icons.Rounded.MovieFilter, null, tint = MaterialTheme.colorScheme.secondary) }
                                )
                                if (animatedCanvasEnabled) {
                                    val canvasSourceMode by settingsViewModel.canvasSourceMode.collectAsStateWithLifecycle()
                                    ThemeSelectorItem(
                                        label = stringResource(R.string.setcat_canvas_source_mode_label),
                                        description = stringResource(
                                            if (canvasSourceMode == com.unshoo.pixelmusic.data.preferences.CANVAS_MODE_ACCOUNT)
                                                R.string.setcat_canvas_account_desc else R.string.setcat_canvas_source_mode_desc
                                        ),
                                        options = linkedMapOf(
                                            com.unshoo.pixelmusic.data.preferences.CANVAS_MODE_BOTH to stringResource(R.string.setcat_canvas_mode_both),
                                            com.unshoo.pixelmusic.data.preferences.CANVAS_MODE_APPLE_ONLY to stringResource(R.string.setcat_canvas_mode_apple_only),
                                            com.unshoo.pixelmusic.data.preferences.CANVAS_MODE_SPOTIFY_ONLY to stringResource(R.string.setcat_canvas_mode_spotify_only),
                                            com.unshoo.pixelmusic.data.preferences.CANVAS_MODE_ACCOUNT to stringResource(R.string.setcat_canvas_mode_account)
                                        ),
                                        selectedKey = canvasSourceMode,
                                        onSelectionChanged = { settingsViewModel.setCanvasSourceMode(it) },
                                        leadingIcon = { Icon(Icons.Rounded.MovieFilter, null, tint = MaterialTheme.colorScheme.secondary) }
                                    )
                                    if (canvasSourceMode == com.unshoo.pixelmusic.data.preferences.CANVAS_MODE_BOTH) {
                                        val canvasSourceOrder by settingsViewModel.canvasSourceOrder.collectAsStateWithLifecycle()
                                        ThemeSelectorItem(
                                            label = stringResource(R.string.setcat_canvas_source_order_label),
                                            description = stringResource(R.string.setcat_canvas_source_order_desc),
                                            options = linkedMapOf(
                                                com.unshoo.pixelmusic.data.preferences.CANVAS_ORDER_APPLE_FIRST to stringResource(R.string.setcat_canvas_order_apple_first),
                                                com.unshoo.pixelmusic.data.preferences.CANVAS_ORDER_SPOTIFY_FIRST to stringResource(R.string.setcat_canvas_order_spotify_first)
                                            ),
                                            selectedKey = canvasSourceOrder,
                                            onSelectionChanged = { settingsViewModel.setCanvasSourceOrder(it) },
                                            leadingIcon = { Icon(Icons.Rounded.SwapVert, null, tint = MaterialTheme.colorScheme.secondary) }
                                        )
                                    }
                                }
                            }

                            SettingsSubsection(title = stringResource(R.string.setcat_lyrics_screen)) {
                                SwitchSettingItem(
                                    title = stringResource(R.string.setcat_immersive_lyrics_title),
                                    subtitle = stringResource(R.string.setcat_immersive_lyrics_subtitle),
                                    checked = uiState.immersiveLyricsEnabled,
                                    onCheckedChange = { settingsViewModel.setImmersiveLyricsEnabled(it) },
                                    leadingIcon = { Icon(painterResource(R.drawable.rounded_lyrics_24), null, tint = MaterialTheme.colorScheme.secondary) }
                                )

                                if (uiState.immersiveLyricsEnabled) {
                                    ThemeSelectorItem(
                                        label = stringResource(R.string.setcat_auto_hide_delay_label),
                                        description = stringResource(R.string.setcat_auto_hide_delay_desc),
                                        options = mapOf(
                                            "3000" to stringResource(R.string.setcat_lyrics_delay_3s),
                                            "4000" to stringResource(R.string.setcat_lyrics_delay_4s),
                                            "5000" to stringResource(R.string.setcat_lyrics_delay_5s),
                                            "6000" to stringResource(R.string.setcat_lyrics_delay_6s)
                                        ),
                                        selectedKey = uiState.immersiveLyricsTimeout.toString(),
                                        onSelectionChanged = { settingsViewModel.setImmersiveLyricsTimeout(it.toLong()) },
                                        leadingIcon = { Icon(Icons.Rounded.Timer, null, tint = MaterialTheme.colorScheme.secondary) }
                                    )
                                }

                                val jpDownloadState by com.unshoo.pixelmusic.utils.JapaneseDictionaryManager.downloadState.collectAsStateWithLifecycle()
                                val isJpInstalled = jpDownloadState is com.unshoo.pixelmusic.utils.JapaneseDictionaryManager.DownloadState.Installed
                                val isJpDownloading = jpDownloadState is com.unshoo.pixelmusic.utils.JapaneseDictionaryManager.DownloadState.Downloading
                                val jpPercent = (jpDownloadState as? com.unshoo.pixelmusic.utils.JapaneseDictionaryManager.DownloadState.Downloading)?.progressPercent ?: 0

                                ActionSettingsItem(
                                    title = stringResource(R.string.settings_kanji_dict_title),
                                    subtitle = when (jpDownloadState) {
                                        is com.unshoo.pixelmusic.utils.JapaneseDictionaryManager.DownloadState.Installed -> "Installed (~13 MB) • High accuracy offline Kanji parsing active"
                                        is com.unshoo.pixelmusic.utils.JapaneseDictionaryManager.DownloadState.Downloading -> "Downloading dictionary: $jpPercent%"
                                        is com.unshoo.pixelmusic.utils.JapaneseDictionaryManager.DownloadState.Error -> "Download failed: ${(jpDownloadState as com.unshoo.pixelmusic.utils.JapaneseDictionaryManager.DownloadState.Error).message}"
                                        else -> stringResource(R.string.settings_kanji_dict_default_desc)
                                    },
                                    icon = { Icon(painterResource(R.drawable.rounded_lyrics_24), null, tint = MaterialTheme.colorScheme.secondary) },
                                    primaryActionLabel = when {
                                        isJpDownloading -> "$jpPercent%"
                                        isJpInstalled -> "Delete"
                                        else -> "Download"
                                    },
                                    onPrimaryAction = {
                                        if (isJpInstalled) {
                                            com.unshoo.pixelmusic.utils.JapaneseDictionaryManager.deleteDictionary(context)
                                            Toast.makeText(context, context.getString(R.string.ui_message_japanese_dictionary_removed), Toast.LENGTH_SHORT).show()
                                        } else if (!isJpDownloading) {
                                            Toast.makeText(context, context.getString(R.string.ui_message_downloading_japanese_dictionary), Toast.LENGTH_SHORT).show()
                                            coroutineScope.launch {
                                                val success = com.unshoo.pixelmusic.utils.JapaneseDictionaryManager.downloadDictionary(context)
                                                if (success) {
                                                    Toast.makeText(context, context.getString(R.string.ui_message_japanese_dictionary_installed_successfully), Toast.LENGTH_LONG).show()
                                                }
                                            }
                                        }
                                    },
                                    enabled = !isJpDownloading
                                )
                            }

                            SettingsSubsection(
                                title = stringResource(R.string.setcat_app_navigation_section),
                                addBottomSpace = false
                            ) {
                                ThemeSelectorItem(
                                    label = stringResource(R.string.setcat_default_tab_label),
                                    description = stringResource(R.string.setcat_default_tab_desc),
                                    options = mapOf(
                                        LaunchTab.HOME to stringResource(R.string.tab_home),
                                        LaunchTab.EXPLORE to stringResource(R.string.tab_explore),
                                        LaunchTab.SEARCH to stringResource(R.string.search),
                                        LaunchTab.LIBRARY to stringResource(R.string.tab_library),
                                    ),
                                    selectedKey = uiState.launchTab,
                                    onSelectionChanged = { settingsViewModel.setLaunchTab(it) },
                                    leadingIcon = { Icon(painterResource(R.drawable.tab_24), null, tint = MaterialTheme.colorScheme.secondary) }
                                )
                                ThemeSelectorItem(
                                    label = stringResource(R.string.setcat_library_navigation_label),
                                    description = stringResource(R.string.setcat_library_navigation_desc),
                                    options = mapOf(
                                        LibraryNavigationMode.TAB_ROW to stringResource(R.string.setcat_library_nav_tab_row),
                                        LibraryNavigationMode.COMPACT_PILL to stringResource(R.string.setcat_library_nav_compact_pill)
                                    ),
                                    selectedKey = uiState.libraryNavigationMode,
                                    onSelectionChanged = { settingsViewModel.setLibraryNavigationMode(it) },
                                    leadingIcon = { Icon(painterResource(R.drawable.rounded_library_music_24), null, tint = MaterialTheme.colorScheme.secondary) }
                                )
                            }

                            SettingsSubsection(title = stringResource(R.string.settings_perf_battery_section)) {
                                SwitchSettingItem(
                                    title = stringResource(R.string.settings_perf_mode_title),
                                    subtitle = stringResource(R.string.settings_perf_mode_desc),
                                    checked = uiState.performanceModeEnabled,
                                    onCheckedChange = { settingsViewModel.setPerformanceModeEnabled(it) },
                                    leadingIcon = { Icon(Icons.Outlined.Speed, null, tint = MaterialTheme.colorScheme.secondary) }
                                )
                                val feedColors by settingsViewModel.feedColors.collectAsStateWithLifecycle(initialValue = null)
                                feedColors?.let { prefs ->
                                    for (home in listOf(true, false)) {
                                        SwitchSettingItem(
                                            title = stringResource(if (home) R.string.home_card_colors else R.string.explore_card_colors),
                                            subtitle = stringResource(if (prefs.performance) R.string.feed_colors_paused else R.string.feed_colors_desc),
                                            checked = prefs.enabled(home),
                                            enabled = !prefs.performance,
                                            onCheckedChange = { settingsViewModel.setFeedColors(home, it) },
                                            leadingIcon = { Icon(androidx.compose.material.icons.Icons.Rounded.Palette, null,
                                                tint = MaterialTheme.colorScheme.secondary) }
                                        )
                                    }
                                }
                                SwitchSettingItem(
                                    title = stringResource(R.string.settings_hardware_audio_offload_title),
                                    subtitle = stringResource(R.string.settings_hardware_audio_offload_desc),
                                    checked = uiState.audioOffloadEnabled,
                                    onCheckedChange = { settingsViewModel.setAudioOffloadEnabled(it) },
                                    leadingIcon = { Icon(Icons.Outlined.BatteryChargingFull, null, tint = MaterialTheme.colorScheme.secondary) }
                                )
                            }
                        }
                        SettingsCategory.PLAYBACK -> {
                            SettingsSubsection(title = stringResource(R.string.settings_device_library_section)) {
                                SwitchSettingItem(
                                    title = stringResource(R.string.settings_local_mode_title),
                                    subtitle = stringResource(R.string.settings_local_mode_desc),
                                    checked = uiState.localModeEnabled,
                                    onCheckedChange = { settingsViewModel.setLocalModeEnabled(it) },
                                    leadingIcon = { Icon(Icons.Outlined.Folder, null, tint = MaterialTheme.colorScheme.secondary) }
                                )
                                SwitchSettingItem(
                                    title = stringResource(R.string.settings_use_device_library_matches_title),
                                    subtitle = stringResource(R.string.settings_use_device_library_matches_desc),
                                    // One switch for "play a copy you already have": phone files and Telegram.
                                    checked = uiState.useDeviceLibraryMatches || uiState.preferTelegramAlternative,
                                    onCheckedChange = { settingsViewModel.setUseExistingCopies(it) },
                                    leadingIcon = { Icon(Icons.Rounded.MusicNote, null, tint = MaterialTheme.colorScheme.secondary) }
                                )
                            }
                            SettingsSubsection(title = stringResource(R.string.setcat_background_playback)) {
                                ThemeSelectorItem(
                                    label = stringResource(R.string.setcat_keep_playing_label),
                                    description = stringResource(R.string.setcat_keep_playing_desc),
                                    options = mapOf("true" to stringResource(R.string.label_on), "false" to stringResource(R.string.label_off)),
                                    selectedKey = if (uiState.keepPlayingInBackground) "true" else "false",
                                    onSelectionChanged = { settingsViewModel.setKeepPlayingInBackground(it.toBoolean()) },
                                    leadingIcon = { Icon(Icons.Rounded.MusicNote, null, tint = MaterialTheme.colorScheme.secondary) }
                                )
                                SettingsItem(
                                    title = stringResource(R.string.setcat_battery_optimization_title),
                                    subtitle = stringResource(R.string.setcat_battery_optimization_subtitle),
                                    onClick = {
                                        val powerManager = context.getSystemService(android.content.Context.POWER_SERVICE) as android.os.PowerManager
                                        if (powerManager.isIgnoringBatteryOptimizations(context.packageName)) {
                                            Toast.makeText(context, context.getString(R.string.toast_battery_already_disabled), Toast.LENGTH_SHORT).show()
                                            return@SettingsItem
                                        }
                                        try {
                                            val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                                                data = "package:${context.packageName}".toUri()
                                            }
                                            context.startActivity(intent)
                                        } catch (e: Exception) {
                                            try {
                                                val fallbackIntent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                                                context.startActivity(fallbackIntent)
                                            } catch (e2: Exception) {
                                                Toast.makeText(context, context.getString(R.string.toast_battery_settings_unavailable), Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    },
                                    leadingIcon = { Icon(painterResource(R.drawable.rounded_all_inclusive_24), null, tint = MaterialTheme.colorScheme.secondary) }
                                )
                            }

                            SettingsSubsection(title = stringResource(R.string.setcat_replaygain_section)) {
                                SwitchSettingItem(
                                    title = stringResource(R.string.setcat_replaygain_enable_title),
                                    subtitle = stringResource(R.string.setcat_replaygain_enable_subtitle),
                                    checked = uiState.replayGainEnabled,
                                    onCheckedChange = { settingsViewModel.setReplayGainEnabled(it) },
                                    leadingIcon = { Icon(painterResource(R.drawable.rounded_volume_down_24), null, tint = MaterialTheme.colorScheme.secondary) }
                                )
                                AnimatedVisibility(
                                    visible = uiState.replayGainEnabled,
                                    enter = expandVertically(animationSpec = spring(dampingRatio = 0.8f, stiffness = 400f)) + fadeIn(animationSpec = spring(stiffness = 400f)),
                                    exit = shrinkVertically(animationSpec = spring(stiffness = 500f)) + fadeOut(animationSpec = spring(stiffness = 500f))
                                ) {
                                    ThemeSelectorItem(
                                        label = stringResource(R.string.setcat_gain_mode_label),
                                        description = stringResource(R.string.setcat_gain_mode_desc),
                                        options = mapOf("track" to stringResource(R.string.setcat_gain_mode_track), "album" to stringResource(R.string.setcat_gain_mode_album)),
                                        selectedKey = if (uiState.replayGainUseAlbumGain) "album" else "track",
                                        onSelectionChanged = { settingsViewModel.setReplayGainUseAlbumGain(it == "album") },
                                        leadingIcon = { Icon(painterResource(R.drawable.rounded_volume_down_24), null, tint = MaterialTheme.colorScheme.secondary) }
                                    )
                                }
                            }

                            SettingsSubsection(title = stringResource(R.string.setcat_cast)) {
                                ThemeSelectorItem(
                                    label = stringResource(R.string.setcat_cast_autoplay_label),
                                    description = stringResource(R.string.setcat_cast_autoplay_desc),
                                    options = mapOf("false" to stringResource(R.string.label_enabled), "true" to stringResource(R.string.label_disabled)),
                                    selectedKey = if (uiState.disableCastAutoplay) "true" else "false",
                                    onSelectionChanged = { settingsViewModel.setDisableCastAutoplay(it.toBoolean()) },
                                    leadingIcon = { Icon(painterResource(R.drawable.rounded_cast_24), null, tint = MaterialTheme.colorScheme.secondary) }
                                )
                            }

                            SettingsSubsection(title = stringResource(R.string.setcat_headphones)) {
                                SwitchSettingItem(
                                    title = stringResource(R.string.setcat_headphones_resume_title),
                                    subtitle = stringResource(R.string.setcat_headphones_resume_subtitle),
                                    checked = uiState.resumeOnHeadsetReconnect,
                                    onCheckedChange = { settingsViewModel.setResumeOnHeadsetReconnect(it) },
                                    leadingIcon = { Icon(painterResource(R.drawable.rounded_headphones_24), null, tint = MaterialTheme.colorScheme.secondary) }
                                )
                            }

                            SettingsSubsection(title = stringResource(R.string.setcat_queue_transitions)) {
                                val selectedCrossfadeKey = when {
                                    !uiState.isCrossfadeEnabled -> "false"
                                    uiState.globalTransitionMode == com.unshoo.pixelmusic.data.model.TransitionMode.AUTO -> "auto"
                                    else -> "true"
                                }
                                ThemeSelectorItem(
                                    label = stringResource(R.string.setcat_crossfade_label),
                                    description = if (selectedCrossfadeKey == "auto") {
                                        stringResource(R.string.setcat_crossfade_auto_desc)
                                    } else {
                                        stringResource(R.string.setcat_crossfade_desc)
                                    },
                                    options = mapOf(
                                        "false" to stringResource(R.string.label_disabled),
                                        "true" to stringResource(R.string.label_enabled),
                                        "auto" to stringResource(R.string.setcat_crossfade_auto),
                                    ),
                                    selectedKey = selectedCrossfadeKey,
                                    onSelectionChanged = { settingsViewModel.setCrossfadeOption(it) },
                                    leadingIcon = { Icon(painterResource(R.drawable.rounded_align_justify_space_even_24), null, tint = MaterialTheme.colorScheme.secondary) }
                                )
                                if (selectedCrossfadeKey == "true") {
                                    SliderSettingsItem(
                                        label = stringResource(R.string.setcat_crossfade_duration),
                                        value = uiState.crossfadeDuration.toFloat(),
                                        valueRange = 1000f..12000f,
                                        steps= 10,
                                        onValueChange = { settingsViewModel.setCrossfadeDuration(it.toInt()) },
                                        valueText = { value -> "${(value / 1000).toInt()}s" }
                                    )
                                }
                                SwitchSettingItem(
                                    title = stringResource(R.string.setcat_hifi_mode_title),
                                    subtitle = if (uiState.hiFiModeDeviceSupported)
                                        stringResource(R.string.setcat_hifi_mode_subtitle_supported)
                                    else
                                        stringResource(R.string.setcat_hifi_mode_subtitle_unsupported),
                                    checked = uiState.hiFiModeEnabled,
                                    onCheckedChange = { settingsViewModel.setHiFiModeEnabled(it) },
                                    enabled = uiState.hiFiModeDeviceSupported,
                                    leadingIcon = { Icon(painterResource(R.drawable.outline_high_quality_24), null, tint = MaterialTheme.colorScheme.secondary) }
                                )
                                SwitchSettingItem(
                                    title = stringResource(R.string.setcat_persistent_shuffle_title),
                                    subtitle = stringResource(R.string.setcat_persistent_shuffle_subtitle),
                                    checked = uiState.persistentShuffleEnabled,
                                    onCheckedChange = { settingsViewModel.setPersistentShuffleEnabled(it) },
                                    leadingIcon = { Icon(painterResource(R.drawable.rounded_shuffle_24), null, tint = MaterialTheme.colorScheme.secondary) }
                                )
                                SwitchSettingItem(
                                    title = stringResource(R.string.setcat_show_queue_history_title),
                                    subtitle = stringResource(R.string.setcat_show_queue_history_subtitle),
                                    checked = uiState.showQueueHistory,
                                    onCheckedChange = { settingsViewModel.setShowQueueHistory(it) },
                                    leadingIcon = { Icon(painterResource(R.drawable.rounded_queue_music_24), null, tint = MaterialTheme.colorScheme.secondary) }
                                )
                                SwitchSettingItem(
                                    title = stringResource(R.string.setcat_auto_queue_enabled_title),
                                    subtitle = stringResource(R.string.setcat_auto_queue_enabled_desc),
                                    checked = uiState.autoQueueEnabled,
                                    onCheckedChange = { settingsViewModel.setAutoQueueEnabled(it) },
                                    leadingIcon = { Icon(painterResource(R.drawable.rounded_queue_music_24), null, tint = MaterialTheme.colorScheme.secondary) }
                                )
                                SwitchSettingItem(
                                    title = stringResource(R.string.setcat_avoid_repetitive_songs_title),
                                    subtitle = stringResource(R.string.setcat_avoid_repetitive_songs_desc),
                                    checked = uiState.avoidRepetitiveSongs,
                                    onCheckedChange = { settingsViewModel.setAvoidRepetitiveSongs(it) },
                                    leadingIcon = { Icon(painterResource(R.drawable.rounded_shuffle_24), null, tint = MaterialTheme.colorScheme.secondary) }
                                )
                                SwitchSettingItem(
                                    title = stringResource(R.string.setcat_deduplicate_queue_title),
                                    subtitle = stringResource(R.string.setcat_deduplicate_queue_desc),
                                    checked = uiState.deduplicateQueueEntries,
                                    onCheckedChange = { settingsViewModel.setDeduplicateQueueEntries(it) },
                                    leadingIcon = { Icon(painterResource(R.drawable.rounded_filter_list_24), null, tint = MaterialTheme.colorScheme.secondary) }
                                )
                                SwitchSettingItem(
                                    title = stringResource(R.string.setcat_preload_queue_enabled_title),
                                    subtitle = stringResource(R.string.setcat_preload_queue_enabled_desc),
                                    checked = uiState.preloadQueueEnabled,
                                    onCheckedChange = { settingsViewModel.setPreloadQueueEnabled(it) },
                                    leadingIcon = { Icon(painterResource(R.drawable.rounded_queue_music_24), null, tint = MaterialTheme.colorScheme.secondary) }
                                )
                                AnimatedVisibility(
                                    visible = uiState.preloadQueueEnabled,
                                    enter = expandVertically() + fadeIn(),
                                    exit = shrinkVertically() + fadeOut()
                                ) {
                                    ThemeSelectorItem(
                                        label = stringResource(R.string.setcat_preload_queue_size_title),
                                        description = stringResource(R.string.setcat_preload_queue_size_desc),
                                        options = mapOf(
                                            "5" to "5 songs",
                                            "10" to "10 songs",
                                            "15" to "15 songs",
                                            "20" to "20 songs",
                                            "25" to "25 songs",
                                            "30" to "30 songs"
                                        ),
                                        selectedKey = uiState.preloadQueueSize.toString(),
                                        onSelectionChanged = { key ->
                                            settingsViewModel.setPreloadQueueSize(key.toInt())
                                        },
                                        leadingIcon = { Icon(painterResource(R.drawable.rounded_queue_music_24), null, tint = MaterialTheme.colorScheme.secondary) }
                                    )
                                }
                            }

                            SettingsSubsection(title = stringResource(R.string.setcat_streaming_title)) {
                                val qualityOptions = StreamingAudioQuality.entries.filter {
                                    it != StreamingAudioQuality.LOSSLESS || uiState.losslessStreamingEnabled
                                }.associate { quality ->
                                    quality.name to when (quality) {
                                        StreamingAudioQuality.LOSSLESS -> stringResource(R.string.setcat_quality_lossless)
                                        else -> quality.label
                                    }
                                }
                                ThemeSelectorItem(
                                    label = stringResource(R.string.setcat_streaming_audio_quality_wifi_title),
                                    description = stringResource(
                                        if (!uiState.isLosslessAvailable && uiState.streamingAudioQualityWifi == StreamingAudioQuality.LOSSLESS)
                                            R.string.setcat_lossless_unavailable
                                        else R.string.setcat_streaming_audio_quality_wifi_desc
                                    ),
                                    options = qualityOptions,
                                    selectedKey = uiState.streamingAudioQualityWifi.name,
                                    onSelectionChanged = { key ->
                                        settingsViewModel.setStreamingAudioQualityWifi(StreamingAudioQuality.valueOf(key))
                                    },
                                    leadingIcon = { Icon(painterResource(R.drawable.rounded_wifi_24), null, tint = MaterialTheme.colorScheme.secondary) }
                                )
                                ThemeSelectorItem(
                                    label = stringResource(R.string.setcat_streaming_audio_quality_mobile_title),
                                    description = stringResource(
                                        when {
                                            uiState.forceHighQualityOnMobile -> R.string.setcat_mobile_quality_forced
                                            !uiState.isLosslessAvailable && uiState.streamingAudioQualityMobile == StreamingAudioQuality.LOSSLESS ->
                                                R.string.setcat_lossless_unavailable
                                            else -> R.string.setcat_streaming_audio_quality_mobile_desc
                                        }
                                    ),
                                    options = qualityOptions,
                                    selectedKey = uiState.streamingAudioQualityMobile.name,
                                    onSelectionChanged = { key ->
                                        settingsViewModel.setStreamingAudioQualityMobile(StreamingAudioQuality.valueOf(key))
                                    },
                                    leadingIcon = { Icon(painterResource(R.drawable.rounded_mobile_speaker_24), null, tint = MaterialTheme.colorScheme.secondary) }
                                )
                                SwitchSettingItem(
                                    title = stringResource(R.string.setcat_force_high_quality_mobile_title),
                                    subtitle = stringResource(R.string.setcat_force_high_quality_mobile_desc),
                                    checked = uiState.forceHighQualityOnMobile,
                                    onCheckedChange = { settingsViewModel.setForceHighQualityOnMobile(it) },
                                    leadingIcon = { Icon(painterResource(R.drawable.outline_high_quality_24), null, tint = MaterialTheme.colorScheme.secondary) }
                                )
                                SwitchSettingItem(
                                    title = stringResource(R.string.settings_saavn_hq_title),
                                    subtitle = stringResource(R.string.settings_saavn_hq_desc),
                                    checked = uiState.enableSaavnStreaming,
                                    onCheckedChange = { settingsViewModel.setEnableSaavnStreaming(it) },
                                    leadingIcon = { Icon(painterResource(R.drawable.outline_high_quality_24), null, tint = MaterialTheme.colorScheme.secondary) }
                                )
                                SwitchSettingItem(
                                    title = stringResource(R.string.settings_cache_liked_songs_title),
                                    subtitle = stringResource(R.string.settings_cache_liked_songs_desc),
                                    checked = uiState.cacheLikedSongsOffline,
                                    onCheckedChange = { settingsViewModel.setCacheLikedSongsOffline(it) },
                                    leadingIcon = { Icon(painterResource(R.drawable.round_favorite_border_24), null, tint = MaterialTheme.colorScheme.secondary) }
                                )
                                SwitchSettingItem(
                                    title = stringResource(R.string.settings_cache_most_played_title),
                                    subtitle = stringResource(R.string.settings_cache_most_played_desc),
                                    checked = uiState.cacheMostPlayedSongsOffline,
                                    onCheckedChange = { settingsViewModel.setCacheMostPlayedSongsOffline(it) },
                                    leadingIcon = { Icon(painterResource(R.drawable.rounded_auto_delete_24), null, tint = MaterialTheme.colorScheme.secondary) }
                                )
                                ThemeSelectorItem(
                                    label = stringResource(R.string.setcat_playback_client_title),
                                    description = stringResource(R.string.setcat_playback_client_desc),
                                    options = playbackClientOptions(),
                                    selectedKey = uiState.playerStreamClient.name,
                                    onSelectionChanged = { key ->
                                        settingsViewModel.onPlayerStreamClientChange(PlayerStreamClient.valueOf(key))
                                    },
                                    leadingIcon = { Icon(Icons.Outlined.PlayCircle, null, tint = MaterialTheme.colorScheme.secondary) }
                                )
                            }

                            SettingsSubsection(title = stringResource(R.string.settings_recommendations_section)) {
                                SwitchSettingItem(
                                    title = stringResource(R.string.settings_pure_yt_music_title),
                                    subtitle = stringResource(R.string.settings_pure_yt_music_desc),
                                    checked = uiState.pureYtMusicOnly,
                                    onCheckedChange = { settingsViewModel.setPureYtMusicOnly(it) },
                                    leadingIcon = { Icon(Icons.Rounded.MusicNote, null, tint = MaterialTheme.colorScheme.secondary) }
                                )
                            }
                        }
                        SettingsCategory.BEHAVIOR -> {
                            SettingsSubsection(
                                title = stringResource(R.string.settings_yt_link_integration_section)
                            ) {
                                ActionSettingsItem(
                                    title = stringResource(R.string.settings_yt_link_intercept_title),
                                    subtitle = stringResource(R.string.settings_yt_link_intercept_desc),
                                    icon = {
                                        Icon(
                                            painterResource(R.drawable.rounded_touch_app_24),
                                            null,
                                            tint = MaterialTheme.colorScheme.secondary
                                        )
                                    },
                                    primaryActionLabel = stringResource(R.string.settings_open_system_settings),
                                    onPrimaryAction = {
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                            try {
                                                val intent = Intent(
                                                    Settings.ACTION_APP_OPEN_BY_DEFAULT_SETTINGS,
                                                    Uri.parse("package:${context.packageName}")
                                                )
                                                context.startActivity(intent)
                                            } catch (e: Exception) {
                                                val intent = Intent(
                                                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                                    Uri.parse("package:${context.packageName}")
                                                )
                                                context.startActivity(intent)
                                            }
                                        } else {
                                            val intent = Intent(
                                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                                Uri.parse("package:${context.packageName}")
                                            )
                                            context.startActivity(intent)
                                        }
                                    }
                                )
                            }
                            SettingsSubsection(
                                title = stringResource(R.string.setcat_folders)
                            ) {
                                SwitchSettingItem(
                                    title = stringResource(R.string.setcat_folder_back_gesture_title),
                                    subtitle = stringResource(R.string.setcat_folder_back_gesture_subtitle),
                                    checked = uiState.folderBackGestureNavigation,
                                    onCheckedChange = { settingsViewModel.setFolderBackGestureNavigation(it) },
                                    leadingIcon = {
                                        Icon(
                                            painterResource(R.drawable.rounded_touch_app_24),
                                            null,
                                            tint = MaterialTheme.colorScheme.secondary
                                        )
                                    }
                                )
                            }
                            SettingsSubsection(
                                title = stringResource(R.string.setcat_player_gestures)
                            ) {
                                SwitchSettingItem(
                                    title = stringResource(R.string.setcat_tap_bg_closes_title),
                                    subtitle = stringResource(R.string.setcat_tap_bg_closes_subtitle),
                                    checked = uiState.tapBackgroundClosesPlayer,
                                    onCheckedChange = { settingsViewModel.setTapBackgroundClosesPlayer(it) },
                                    leadingIcon = { Icon(painterResource(R.drawable.rounded_touch_app_24), null, tint = MaterialTheme.colorScheme.secondary) }
                                )
                            }
                            SettingsSubsection(
                                title = stringResource(R.string.setcat_haptics),
                                addBottomSpace = false
                            ) {
                                SwitchSettingItem(
                                    title = stringResource(R.string.setcat_haptic_feedback_title),
                                    subtitle = stringResource(R.string.setcat_haptic_feedback_subtitle),
                                    checked = uiState.hapticsEnabled,
                                    onCheckedChange = { settingsViewModel.setHapticsEnabled(it) },
                                    leadingIcon = { Icon(painterResource(R.drawable.rounded_touch_app_24), null, tint = MaterialTheme.colorScheme.secondary) }
                                )
                            }
                        }
                        SettingsCategory.AI_INTEGRATION -> {
                            // AI Provider Selection
                            SettingsSubsection(title = stringResource(R.string.setcat_ai_provider_section)) {
                                ThemeSelectorItem(
                                    label = stringResource(R.string.setcat_ai_provider_label),
                                    description = stringResource(R.string.setcat_ai_provider_desc),
                                    options = com.unshoo.pixelmusic.data.ai.provider.AiProvider.entries.associate { it.name to it.displayName },
                                    selectedKey = aiProvider,
                                    onSelectionChanged = { settingsViewModel.onAiProviderChange(it) },
                                    leadingIcon = { Icon(Icons.Rounded.Science, null, tint = MaterialTheme.colorScheme.secondary) }
                                )
                                SwitchSettingItem(
                                    title = stringResource(R.string.setcat_safe_token_title),
                                    subtitle = if (uiState.isSafeTokenLimitEnabled) {
                                        stringResource(R.string.setcat_safe_token_on)
                                    } else {
                                        stringResource(R.string.setcat_safe_token_off)
                                    },
                                    checked = uiState.isSafeTokenLimitEnabled,
                                    onCheckedChange = { settingsViewModel.setSafeTokenLimitEnabled(it) },
                                    leadingIcon = {
                                        Icon(
                                            painterResource(R.drawable.rounded_monitoring_24),
                                            null,
                                            tint = if (uiState.isSafeTokenLimitEnabled) MaterialTheme.colorScheme.primary
                                                   else MaterialTheme.colorScheme.tertiary,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }
                                )
                            }
                            
                            // Consolidated API Key Section
                            SettingsSubsection(title = stringResource(R.string.setcat_credentials)) {
                                val provider = com.unshoo.pixelmusic.data.ai.provider.AiProvider.fromString(aiProvider)
                                val sourceLabel = when(provider) {
                                    com.unshoo.pixelmusic.data.ai.provider.AiProvider.GEMINI -> stringResource(R.string.setcat_ai_source_gemini)
                                    com.unshoo.pixelmusic.data.ai.provider.AiProvider.DEEPSEEK -> stringResource(R.string.setcat_ai_source_deepseek)
                                    com.unshoo.pixelmusic.data.ai.provider.AiProvider.GROQ -> stringResource(R.string.setcat_ai_source_groq)
                                    com.unshoo.pixelmusic.data.ai.provider.AiProvider.MISTRAL -> stringResource(R.string.setcat_ai_source_mistral)
                                    com.unshoo.pixelmusic.data.ai.provider.AiProvider.NVIDIA -> stringResource(R.string.setcat_ai_source_nvidia)
                                    com.unshoo.pixelmusic.data.ai.provider.AiProvider.KIMI -> stringResource(R.string.setcat_ai_source_kimi)
                                    com.unshoo.pixelmusic.data.ai.provider.AiProvider.GLM -> stringResource(R.string.setcat_ai_source_glm)
                                    com.unshoo.pixelmusic.data.ai.provider.AiProvider.OPENAI -> stringResource(R.string.setcat_ai_source_openai)
                                    com.unshoo.pixelmusic.data.ai.provider.AiProvider.OPENROUTER -> "OpenRouter (openrouter.ai)"
                                }
                                
                                AiApiKeyItem(
                                    apiKey = currentAiApiKey,
                                    onApiKeySave = { settingsViewModel.onAiApiKeyChange(it) },
                                    title = stringResource(R.string.setcat_ai_api_key_title, provider.displayName),
                                    subtitle = stringResource(R.string.setcat_ai_api_key_subtitle, sourceLabel)
                                )
                            }

                            // Model Selection Section
                            if (currentAiApiKey.isNotBlank()) {
                                SettingsSubsection(title = stringResource(R.string.setcat_model_selection)) {
                                    if (uiState.isLoadingModels) {
                                        Surface(
                                            color = MaterialTheme.colorScheme.surfaceContainer,
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(16.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                                            ) {
                                                CircularProgressIndicator(
                                                    modifier = Modifier.size(24.dp),
                                                    strokeWidth = 2.dp
                                                )
                                                Text(
                                                    text = stringResource(R.string.setcat_loading_models),
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    } else if (uiState.modelsFetchError != null) {
                                        Surface(
                                            color = MaterialTheme.colorScheme.errorContainer,
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(
                                                text = uiState.modelsFetchError ?: stringResource(R.string.models_fetch_failed),
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onErrorContainer,
                                                modifier = Modifier.padding(16.dp)
                                            )
                                        }
                                    } else if (uiState.availableModels.isNotEmpty()) {
                                        ThemeSelectorItem(
                                            label = stringResource(R.string.setcat_ai_model_label),
                                            description = stringResource(R.string.setcat_ai_model_desc),
                                            options = uiState.availableModels.associate { it.name to it.displayName },
                                            selectedKey = currentAiModel.ifEmpty { uiState.availableModels.firstOrNull()?.name ?: "" },
                                            onSelectionChanged = { settingsViewModel.onAiModelChange(it) },
                                            leadingIcon = { Icon(Icons.Rounded.Science, null, tint = MaterialTheme.colorScheme.secondary) }
                                        )
                                    }
                                }
                            }

                            // Prompt Behavior Section
                            SettingsSubsection(
                                title = stringResource(R.string.setcat_prompt_behavior),
                                addBottomSpace = false
                            ) {
                                AiSystemPromptItem(
                                    systemPrompt = currentAiSystemPrompt,
                                    defaultPrompt = com.unshoo.pixelmusic.data.preferences.AiPreferencesRepository.DEFAULT_SYSTEM_PROMPT,
                                    onSystemPromptSave = { settingsViewModel.onAiSystemPromptChange(it) },
                                    onReset = { settingsViewModel.resetAiSystemPrompt() },
                                    title = stringResource(R.string.setcat_system_prompt_title),
                                    subtitle = stringResource(R.string.setcat_system_prompt_subtitle)
                                )
                            }

                            Spacer(modifier = Modifier.height(16.dp))

                            SettingsSubsection(title = stringResource(R.string.setcat_ai_usage_report)) {
                                val recentAiUsage by settingsViewModel.recentAiUsage.collectAsStateWithLifecycle()
                                val totalPromptTokens by settingsViewModel.totalPromptTokens.collectAsStateWithLifecycle()
                                val totalOutputTokens by settingsViewModel.totalOutputTokens.collectAsStateWithLifecycle()
                                val totalThoughtTokens by settingsViewModel.totalThoughtTokens.collectAsStateWithLifecycle()

                                val totalTokens = totalPromptTokens + totalOutputTokens + totalThoughtTokens
                                val totalTokStr = String.format(Locale.US, "%,d", totalTokens)
                                val promptTokStr = String.format(Locale.US, "%,d", totalPromptTokens)
                                val outputTokStr = String.format(Locale.US, "%,d", totalOutputTokens)
                                val thoughtTokStr = String.format(Locale.US, "%,d", totalThoughtTokens)

                                ActionSettingsItem(
                                    title = stringResource(R.string.setcat_total_consumption_title),
                                    subtitle = stringResource(
                                        R.string.setcat_ai_usage_tokens_subtitle,
                                        totalTokStr,
                                        promptTokStr,
                                        outputTokStr,
                                        thoughtTokStr
                                    ),
                                    icon = {
                                        Icon(
                                            painter = painterResource(R.drawable.rounded_monitoring_24),
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.tertiary
                                        )
                                    },
                                    primaryActionLabel = stringResource(R.string.setcat_ai_clear_logs),
                                    onPrimaryAction = { settingsViewModel.clearAiUsageData() }
                                )

                                if (recentAiUsage.isNotEmpty()) {
                                    Spacer(modifier = Modifier.height(12.dp))
                                    var expanded by remember { mutableStateOf(false) }
                                    val rotation by animateFloatAsState(targetValue = if (expanded) 180f else 0f)
                                    
                                    Surface(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { expanded = !expanded },
                                        color = Color.Transparent
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Icon(
                                                    painter = painterResource(R.drawable.rounded_monitoring_24),
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                                Spacer(modifier = Modifier.width(12.dp))
                                                Text(
                                                    text = stringResource(R.string.setcat_ai_activity_log_title, recentAiUsage.size),
                                                    style = MaterialTheme.typography.titleMedium.copy(fontFamily = GoogleSansRounded),
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                            }
                                            Icon(
                                                imageVector = Icons.Rounded.ExpandMore,
                                                contentDescription = if (expanded) stringResource(R.string.cd_hide) else stringResource(R.string.cd_show),
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.rotate(rotation)
                                            )
                                        }
                                    }

                                    AnimatedVisibility(
                                        visible = expanded,
                                        enter = expandVertically() + fadeIn(),
                                        exit = shrinkVertically() + fadeOut()
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(top = 8.dp, bottom = 8.dp)
                                        ) {
                                            val dateFormat = SimpleDateFormat("MMMM d, yyyy", Locale.getDefault())
                                            val groupedUsage = recentAiUsage.groupBy { 
                                                dateFormat.format(Date(it.timestamp)) 
                                            }

                                            groupedUsage.forEach { (date, items) ->
                                                AiUsageDateHeader(date = date)
                                                items.forEach { usage ->
                                                    AiUsageLogItem(usage = usage)
                                                }
                                                Spacer(modifier = Modifier.height(8.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        SettingsCategory.BACKUP_RESTORE -> {
                            if (!uiState.backupInfoDismissed) {
                                BackupInfoNoticeCard(
                                    onDismiss = { settingsViewModel.setBackupInfoDismissed(true) }
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                            }

                            SettingsSubsection(title = stringResource(R.string.setcat_create_backup)) {
                                ActionSettingsItem(
                                    title = stringResource(R.string.setcat_export_backup_title),
                                    subtitle = stringResource(
                                        R.string.setcat_export_backup_subtitle,
                                        buildBackupSelectionSummary(context, exportSections)
                                    ),
                                    icon = {
                                        Icon(
                                            painter = painterResource(R.drawable.outline_save_24),
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.secondary
                                        )
                                    },
                                    primaryActionLabel = stringResource(R.string.setcat_select_export),
                                    onPrimaryAction = { showExportDataDialog = true },
                                    enabled = !uiState.isDataTransferInProgress
                                )
                            }

                            SettingsSubsection(
                                title = stringResource(R.string.setcat_restore_backup_section),
                                addBottomSpace = false
                            ) {
                                ActionSettingsItem(
                                    title = stringResource(R.string.setcat_import_backup_title),
                                    subtitle = stringResource(R.string.setcat_import_backup_subtitle),
                                    icon = {
                                        Icon(
                                            imageVector = Icons.Rounded.Restore,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.secondary
                                        )
                                    },
                                    primaryActionLabel = stringResource(R.string.setcat_select_restore),
                                    onPrimaryAction = { showImportFlow = true },
                                    enabled = !uiState.isDataTransferInProgress
                                )
                            }
                        }
                        SettingsCategory.DEVELOPER -> {
                            SettingsSubsection(title = stringResource(R.string.settings_lossless_audio_sources_title)) {
                                SettingsItem(
                                    title = stringResource(R.string.settings_lossless_streaming_sources_title),
                                    subtitle = stringResource(R.string.settings_lossless_streaming_sources_desc),
                                    leadingIcon = { Icon(Icons.Rounded.GraphicEq, null, tint = MaterialTheme.colorScheme.primary) },
                                    trailingIcon = { Icon(Icons.Rounded.ChevronRight, stringResource(R.string.cd_open), tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                                    onClick = {
                                        navController.navigateSafely(Screen.SettingsCategory.createRoute(SettingsCategory.LOSSLESS_SOURCES.id))
                                    }
                                )
                            }

                            SettingsSubsection(title = stringResource(R.string.setcat_experiments)) {
                                SettingsItem(
                                    title = stringResource(R.string.setcat_experimental_title),
                                    subtitle = stringResource(R.string.setcat_experimental_subtitle),
                                    leadingIcon = { Icon(Icons.Rounded.Science, null, tint = MaterialTheme.colorScheme.secondary) },
                                    trailingIcon = { Icon(Icons.Rounded.ChevronRight, stringResource(R.string.cd_open), tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                                    onClick = { navController.navigateSafely(Screen.Experimental.route) }
                                )
                                SettingsItem(
                                    title = stringResource(R.string.setcat_test_setup_title),
                                    subtitle = stringResource(R.string.setcat_test_setup_subtitle),
                                    leadingIcon = { Icon(Icons.Rounded.Science, null, tint = MaterialTheme.colorScheme.tertiary) },
                                    onClick = {
                                        settingsViewModel.resetSetupFlow()
                                    }
                                )
                            }

                            SettingsSubsection(title = stringResource(R.string.setcat_maintenance)) {
                                ActionSettingsItem(
                                    title = stringResource(R.string.setcat_force_daily_mix_title),
                                    subtitle = stringResource(R.string.setcat_force_daily_mix_subtitle),
                                    icon = { Icon(painterResource(R.drawable.rounded_instant_mix_24), null, tint = MaterialTheme.colorScheme.secondary) },
                                    primaryActionLabel = stringResource(R.string.setcat_regenerate_daily_mix_action),
                                    onPrimaryAction = { showRegenerateDailyMixDialog = true }
                                )
                                ActionSettingsItem(
                                    title = stringResource(R.string.setcat_force_stats_title),
                                    subtitle = stringResource(R.string.setcat_force_stats_subtitle),
                                    icon = { Icon(painterResource(R.drawable.rounded_monitoring_24), null, tint = MaterialTheme.colorScheme.secondary) },
                                    primaryActionLabel = stringResource(R.string.setcat_regenerate_stats_action),
                                    onPrimaryAction = { showRegenerateStatsDialog = true }
                                )
                                ActionSettingsItem(
                                    title = stringResource(R.string.setcat_force_palette_title),
                                    subtitle = if (paletteRegenerateTargets.isEmpty()) {
                                        stringResource(R.string.setcat_force_palette_empty)
                                    } else {
                                        stringResource(R.string.setcat_force_palette_subtitle)
                                    },
                                    icon = { Icon(Icons.Outlined.Style, null, tint = MaterialTheme.colorScheme.secondary) },
                                    primaryActionLabel = if (isPaletteBulkRegenerateRunning) stringResource(R.string.setcat_regenerating) else stringResource(R.string.setcat_regenerate_all),
                                    onPrimaryAction = { showRegenerateAllPalettesDialog = true },
                                    secondaryActionLabel = stringResource(R.string.setcat_choose_song),
                                    onSecondaryAction = { showPaletteRegenerateSheet = true },
                                    enabled = paletteRegenerateTargets.isNotEmpty() && !isAnyPaletteRegenerateRunning
                                )
                            }

                            SettingsSubsection(
                                title = stringResource(R.string.setcat_diagnostics),
                                addBottomSpace = false
                            ) {
                                SettingsItem(
                                    title = stringResource(R.string.setcat_trigger_crash_title),
                                    subtitle = stringResource(R.string.setcat_trigger_crash_subtitle),
                                    leadingIcon = { Icon(Icons.Outlined.Warning, null, tint = MaterialTheme.colorScheme.error) },
                                    onClick = { settingsViewModel.triggerTestCrash() }
                                )
                            }
                        }
                        SettingsCategory.ABOUT -> {
                            SettingsSubsection(
                                title = stringResource(R.string.setcat_application),
                                addBottomSpace = false
                            ) {
                                SettingsItem(
                                    title = stringResource(R.string.setcat_about_pixelmusicer_title),
                                    subtitle = stringResource(R.string.setcat_about_pixelmusicer_subtitle),
                                    leadingIcon = { Icon(Icons.Outlined.Info, null, tint = MaterialTheme.colorScheme.secondary) },
                                    trailingIcon = { Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                                    onClick = { navController.navigateSafely("about") }
                                )
                            }
                        }
                        SettingsCategory.EQUALIZER -> {
                             // Equalizer has its own screen, so this block is unreachable via standard navigation
                             // but required for exhaustiveness.
                        }
                        SettingsCategory.DEVICE_CAPABILITIES -> {
                             // Device Capabilities has its own screen
                        }
                        SettingsCategory.LISTENBRAINZ -> {
                            var showLoginDialog by remember { mutableStateOf(false) }

                            SettingsSubsection(title = stringResource(R.string.settings_accounts_row_title)) {
                                val isLoggedIn = uiState.listenBrainzToken.isNotEmpty()
                                SettingsItem(
                                    title = if (isLoggedIn) {
                                        stringResource(R.string.listenbrainz_logged_in_as, uiState.listenBrainzUsername)
                                    } else {
                                        stringResource(R.string.listenbrainz_not_logged_in)
                                    },
                                    subtitle = stringResource(
                                        if (isLoggedIn) R.string.listenbrainz_tap_to_unlink else R.string.listenbrainz_tap_to_link
                                    ),
                                    leadingIcon = { 
                                        Icon(
                                            imageVector = Icons.Outlined.Person, 
                                            contentDescription = null, 
                                            tint = MaterialTheme.colorScheme.secondary
                                        ) 
                                    },
                                    trailingIcon = { 
                                        Icon(
                                            imageVector = Icons.Rounded.ChevronRight, 
                                            contentDescription = null, 
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        ) 
                                    },
                                    onClick = {
                                        if (isLoggedIn) {
                                            settingsViewModel.setListenBrainzAccount("", "")
                                            Toast.makeText(context, context.getString(R.string.listenbrainz_logged_out), Toast.LENGTH_SHORT).show()
                                        } else {
                                            showLoginDialog = true
                                        }
                                    }
                                )
                            }

                            SettingsSubsection(title = stringResource(R.string.settings_options_section)) {
                                SwitchSettingItem(
                                    title = stringResource(R.string.listenbrainz_enable_scrobbling),
                                    subtitle = stringResource(R.string.listenbrainz_enable_scrobbling_desc),
                                    checked = uiState.listenBrainzScrobblingEnabled,
                                    onCheckedChange = { settingsViewModel.setListenBrainzScrobblingEnabled(it) },
                                    leadingIcon = { 
                                        Icon(
                                            imageVector = Icons.Rounded.MusicNote, 
                                            contentDescription = null, 
                                            tint = MaterialTheme.colorScheme.secondary
                                        ) 
                                    }
                                )
                                SwitchSettingItem(
                                    title = stringResource(R.string.listenbrainz_now_playing),
                                    subtitle = stringResource(R.string.listenbrainz_now_playing_desc),
                                    checked = uiState.listenBrainzUseNowPlaying,
                                    onCheckedChange = { settingsViewModel.setListenBrainzUseNowPlaying(it) },
                                    leadingIcon = { 
                                        Icon(
                                            painter = painterResource(R.drawable.rounded_touch_app_24), 
                                            contentDescription = null, 
                                            tint = MaterialTheme.colorScheme.secondary
                                        ) 
                                    }
                                )
                                SwitchSettingItem(
                                    title = stringResource(R.string.settings_explore_listenbrainz_title),
                                    subtitle = stringResource(R.string.settings_explore_listenbrainz_desc),
                                    checked = uiState.exploreListenBrainzEnabled,
                                    onCheckedChange = { settingsViewModel.setExploreListenBrainzEnabled(it) },
                                    leadingIcon = { 
                                        Icon(
                                            imageVector = Icons.Outlined.TravelExplore, 
                                            contentDescription = null, 
                                            tint = MaterialTheme.colorScheme.secondary
                                        ) 
                                    }
                                )
                            }

                            SettingsSubsection(title = stringResource(R.string.settings_smart_mix_playlists_section)) {
                                SwitchSettingItem(
                                    title = stringResource(R.string.settings_listenbrainz_smart_mix_title),
                                    subtitle = stringResource(R.string.settings_listenbrainz_smart_mix_desc),
                                    checked = uiState.listenBrainzSmartMixEnabled,
                                    onCheckedChange = { settingsViewModel.setListenBrainzSmartMixEnabled(it) },
                                    leadingIcon = { Icon(Icons.Outlined.AutoAwesome, null, tint = MaterialTheme.colorScheme.secondary) }
                                )
                                SwitchSettingItem(
                                    title = stringResource(R.string.settings_show_smart_mix_in_library_title),
                                    subtitle = stringResource(R.string.settings_show_smart_mix_in_library_desc),
                                    checked = uiState.showSmartMixPlaylists,
                                    onCheckedChange = { settingsViewModel.setShowSmartMixPlaylists(it) },
                                    leadingIcon = { Icon(Icons.AutoMirrored.Outlined.QueueMusic, null, tint = MaterialTheme.colorScheme.secondary) }
                                )
                                SwitchSettingItem(
                                    title = stringResource(R.string.settings_sync_local_playlists_yt_title),
                                    subtitle = stringResource(R.string.settings_sync_local_playlists_yt_desc),
                                    checked = uiState.youtubePlaylistUploadSyncEnabled,
                                    onCheckedChange = { settingsViewModel.setYoutubePlaylistUploadSyncEnabled(it) },
                                    leadingIcon = { Icon(Icons.Outlined.Public, null, tint = MaterialTheme.colorScheme.secondary) }
                                )
                                ThemeSelectorItem(
                                    label = stringResource(R.string.settings_generated_retention_label),
                                    description = stringResource(R.string.settings_generated_retention_desc),
                                    options = mapOf(
                                        "permanent" to "Permanently Store",
                                        "24_hours" to "Delete after 24 hours",
                                        "7_days" to "Delete after 7 days",
                                        "30_days" to "Delete after 30 days"
                                    ),
                                    selectedKey = uiState.generatedPlaylistsRetentionPeriod,
                                    onSelectionChanged = { key ->
                                        settingsViewModel.setGeneratedPlaylistsRetentionPeriod(key)
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.Timer,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.secondary
                                        )
                                    }
                                )
                            }

                            SettingsSubsection(title = stringResource(R.string.listenbrainz_scrobbling_configuration)) {
                                SliderSettingsItem(
                                    label = stringResource(R.string.listenbrainz_scrobble_min_track_duration, uiState.scrobbleMinSongDuration),
                                    value = uiState.scrobbleMinSongDuration.toFloat(),
                                    valueRange = 10f..120f,
                                    steps = 11,
                                    onValueChange = { settingsViewModel.setScrobbleMinSongDuration(it.toInt()) },
                                    valueText = { "${it.toInt()}s" }
                                )
                                SliderSettingsItem(
                                    label = stringResource(R.string.listenbrainz_scrobble_delay_percent, (uiState.scrobbleDelayPercent * 100).toInt()),
                                    value = uiState.scrobbleDelayPercent,
                                    valueRange = 0.3f..0.95f,
                                    steps = 13,
                                    onValueChange = { settingsViewModel.setScrobbleDelayPercent(it) },
                                    valueText = { "${(it * 100).toInt()}%" }
                                )
                                SliderSettingsItem(
                                    label = stringResource(R.string.listenbrainz_scrobble_delay_seconds, uiState.scrobbleDelaySeconds),
                                    value = uiState.scrobbleDelaySeconds.toFloat(),
                                    valueRange = 30f..360f,
                                    steps = 11,
                                    onValueChange = { settingsViewModel.setScrobbleDelaySeconds(it.toInt()) },
                                    valueText = { "${it.toInt()}s" }
                                )
                            }

                            if (showLoginDialog) {
                                var token by remember { mutableStateOf("") }
                                var isLoggingIn by remember { mutableStateOf(false) }
                                var loginError by remember { mutableStateOf<String?>(null) }
                                val coroutineScope = rememberCoroutineScope()
                                val uriHandler = androidx.compose.ui.platform.LocalUriHandler.current
                                val tokenUrl = stringResource(R.string.listenbrainz_token_url)
                                val tokenRequired = stringResource(R.string.listenbrainz_token_required)

                                AlertDialog(
                                    onDismissRequest = { if (!isLoggingIn) showLoginDialog = false },
                                    title = { Text(text = stringResource(R.string.listenbrainz_login_dialog_title)) },
                                    text = {
                                        Column(
                                            verticalArrangement = Arrangement.spacedBy(8.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(
                                                text = stringResource(R.string.listenbrainz_login_dialog_desc),
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            TextButton(onClick = { runCatching { uriHandler.openUri(tokenUrl) } }) {
                                                Text(stringResource(R.string.listenbrainz_get_token))
                                            }
                                            OutlinedTextField(
                                                value = token,
                                                onValueChange = { token = it.trim(); loginError = null },
                                                label = { Text(stringResource(R.string.listenbrainz_token)) },
                                                singleLine = true,
                                                visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                                                modifier = Modifier.fillMaxWidth(),
                                                enabled = !isLoggingIn
                                            )
                                            if (loginError != null) {
                                                Text(
                                                    text = loginError!!,
                                                    color = MaterialTheme.colorScheme.error,
                                                    style = MaterialTheme.typography.bodySmall
                                                )
                                            }
                                        }
                                    },
                                    confirmButton = {
                                        TextButton(
                                            onClick = {
                                                if (token.isBlank()) {
                                                    loginError = tokenRequired
                                                    return@TextButton
                                                }
                                                isLoggingIn = true
                                                loginError = null
                                                coroutineScope.launch {
                                                    com.unshoo.pixelmusic.data.listenbrainz.ListenBrainz.validateToken(token).fold(
                                                        onSuccess = { name ->
                                                            settingsViewModel.setListenBrainzAccount(token, name)
                                                            isLoggingIn = false
                                                            showLoginDialog = false
                                                            Toast.makeText(context, context.getString(R.string.listenbrainz_login_success), Toast.LENGTH_SHORT).show()
                                                        },
                                                        onFailure = { throwable ->
                                                            isLoggingIn = false
                                                            loginError = context.getString(
                                                                R.string.listenbrainz_login_failed,
                                                                throwable.localizedMessage ?: "Unknown error"
                                                            )
                                                        }
                                                    )
                                                }
                                            },
                                            enabled = !isLoggingIn
                                        ) {
                                            if (isLoggingIn) {
                                                CircularProgressIndicator(
                                                    modifier = Modifier.size(16.dp),
                                                    strokeWidth = 2.dp
                                                )
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Text(stringResource(R.string.listenbrainz_checking_token))
                                            } else {
                                                Text(stringResource(R.string.listenbrainz_action_login))
                                            }
                                        }
                                    },
                                    dismissButton = {
                                        TextButton(
                                            onClick = { showLoginDialog = false },
                                            enabled = !isLoggingIn
                                        ) {
                                            Text(stringResource(android.R.string.cancel))
                                        }
                                    }
                                )
                            }
                        }
                        SettingsCategory.LOSSLESS_SOURCES -> {
                            com.unshoo.pixelmusic.presentation.screens.lossless.LosslessSourcesSettings(
                                navController = navController,
                                playbackClient = uiState.playerStreamClient,
                                onSelectClient = settingsViewModel::onPlayerStreamClientChange,
                                onToggleInnerTubeX = settingsViewModel::setInnerTubeXEnabled,
                                onSubNavChange = { onSubBack ->
                                    customCategoryOnBack = onSubBack
                                },
                                onResetScroll = {
                                    scrollResetTrigger++
                                }
                            )
                        }
                        SettingsCategory.STORAGE -> {
                            com.unshoo.pixelmusic.presentation.screens.storage.SmartStorageScreen(
                                navController = navController,
                            )
                        }
                    }
                }
            }

            item {
                // Spacer handled by contentPadding
                Spacer(Modifier.height(1.dp))
            }
        }

        CollapsibleCommonTopBar(
            collapseFraction = collapseFraction,
            headerHeight = currentTopBarHeightDp,
            onBackClick = customCategoryOnBack ?: onBackClick,
            title = categoryTitle,
            maxLines = titleMaxLines,
            containerColor = if (collapseFraction > 0.05f) MaterialTheme.colorScheme.surfaceContainer else Color.Transparent
        )


    }

    BackupTransferProgressDialogHost(progress = dataTransferProgress)

    // Dialogs
    FileExplorerDialog(
        visible = showExplorerSheet,
        currentPath = currentPath,
        directoryChildren = directoryChildren,
        availableStorages = availableStorages,
        selectedStorageIndex = selectedStorageIndex,
        isLoading = isLoadingDirectories,
        isPriming = isExplorerPriming,
        isReady = isExplorerReady,
        isCurrentDirectoryResolved = isCurrentDirectoryResolved,
        isAtRoot = settingsViewModel.isAtRoot(),
        rootDirectory = explorerRoot,
        onNavigateTo = settingsViewModel::loadDirectory,
        onNavigateUp = settingsViewModel::navigateUp,
        onNavigateHome = { settingsViewModel.loadDirectory(explorerRoot) },
        onToggleAllowed = settingsViewModel::toggleDirectoryAllowed,
        onRefresh = settingsViewModel::refreshExplorer,
        onStorageSelected = settingsViewModel::selectStorage,
        onDone = {
            settingsViewModel.applyPendingDirectoryRuleChanges()
            showExplorerSheet = false
        },
        onDismiss = {
            settingsViewModel.applyPendingDirectoryRuleChanges()
            showExplorerSheet = false
        }
    )

    if (showPaletteRegenerateSheet) {
        ModalBottomSheet(
            onDismissRequest = {
                if (!isAnyPaletteRegenerateRunning) {
                    showPaletteRegenerateSheet = false
                    paletteSongSearchQuery = ""
                }
            },
            sheetState = paletteRegenerateSheetState
        ) {
            PaletteRegenerateSongSheetContent(
                songs = filteredPaletteSongs,
                isRunning = isPaletteRegenerateRunning,
                searchQuery = paletteSongSearchQuery,
                onSearchQueryChange = { paletteSongSearchQuery = it },
                onClearSearch = { paletteSongSearchQuery = "" },
                onSongClick = { song ->
                    if (isAnyPaletteRegenerateRunning) return@PaletteRegenerateSongSheetContent
                    isPaletteRegenerateRunning = true
                    coroutineScope.launch {
                        val success = playerViewModel.forceRegenerateAlbumPaletteForSong(song)
                        isPaletteRegenerateRunning = false
                        if (success) {
                            showPaletteRegenerateSheet = false
                            paletteSongSearchQuery = ""
                            Toast.makeText(
                                context,
                                context.getString(R.string.dialog_palette_regenerated, song.title),
                                Toast.LENGTH_SHORT
                            ).show()
                        } else {
                            Toast.makeText(
                                context,
                                context.getString(R.string.dialog_palette_regenerate_failed, song.title),
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                }
            )
        }
    }

    if (showProxyDialog) {
        AlertDialog(
            onDismissRequest = {
                settingsViewModel.resetProxyTestState()
                showProxyDialog = false
            },
            icon = { Icon(Icons.Outlined.Dns, null, tint = MaterialTheme.colorScheme.secondary) },
            title = { Text(stringResource(R.string.proxy_dialog_title)) },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.proxy_enabled),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Switch(
                            checked = editProxyEnabled,
                            onCheckedChange = { editProxyEnabled = it }
                        )
                    }
                    
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = editProxyType == ProxyType.HTTP,
                            onClick = {
                                editProxyType = ProxyType.HTTP
                                settingsViewModel.resetProxyTestState()
                            },
                            label = { Text(stringResource(R.string.ui_label_http)) }
                        )
                        FilterChip(
                            selected = editProxyType == ProxyType.SOCKS,
                            onClick = {
                                editProxyType = ProxyType.SOCKS
                                settingsViewModel.resetProxyTestState()
                            },
                            label = { Text(stringResource(R.string.ui_label_socks5)) }
                        )
                    }
                    
                    OutlinedTextField(
                        value = editProxyHost,
                        onValueChange = {
                            editProxyHost = it
                            settingsViewModel.resetProxyTestState()
                        },
                        label = { Text(stringResource(R.string.proxy_host)) },
                        placeholder = { Text(stringResource(R.string.ui_label_e_g_127_0_0_1)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    
                    OutlinedTextField(
                        value = editProxyPort,
                        onValueChange = {
                            editProxyPort = it.filter { ch -> ch.isDigit() }
                            settingsViewModel.resetProxyTestState()
                        },
                        label = { Text(stringResource(R.string.proxy_port)) },
                        placeholder = { Text("8080") },
                        singleLine = true,
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                    
                    OutlinedTextField(
                        value = editProxyUsername,
                        onValueChange = {
                            editProxyUsername = it
                            settingsViewModel.resetProxyTestState()
                        },
                        label = { Text(stringResource(R.string.proxy_username)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    
                    OutlinedTextField(
                        value = editProxyPassword,
                        onValueChange = {
                            editProxyPassword = it
                            settingsViewModel.resetProxyTestState()
                        },
                        label = { Text(stringResource(R.string.proxy_password)) },
                        singleLine = true,
                        visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    val isTesting = uiState.proxyTestState is ProxyTestUiState.Testing
                    val canTest = editProxyHost.isNotBlank() && (editProxyPort.toIntOrNull() ?: 0) > 0 && !isTesting

                    OutlinedButton(
                        onClick = {
                            val portInt = editProxyPort.toIntOrNull() ?: 8080
                            settingsViewModel.testProxyConnection(
                                type = editProxyType,
                                host = editProxyHost.trim(),
                                port = portInt,
                                username = editProxyUsername.trim(),
                                password = editProxyPassword
                            )
                        },
                        enabled = canTest,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (isTesting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.proxy_testing))
                        } else {
                            Text(stringResource(R.string.proxy_test_connection))
                        }
                    }

                    when (val state = uiState.proxyTestState) {
                        is ProxyTestUiState.Success -> {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = stringResource(R.string.proxy_test_success, state.latencyMs),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        is ProxyTestUiState.Error -> {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ErrorOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = stringResource(R.string.proxy_test_failed, state.message),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                        else -> {}
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val portInt = editProxyPort.toIntOrNull() ?: 8080
                        settingsViewModel.updateProxySettings(
                            enabled = editProxyEnabled,
                            type = editProxyType,
                            host = editProxyHost.trim(),
                            port = portInt,
                            username = editProxyUsername.trim(),
                            password = editProxyPassword
                        )
                        settingsViewModel.resetProxyTestState()
                        showProxyDialog = false
                    }
                ) {
                    Text(stringResource(R.string.proxy_save))
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    settingsViewModel.resetProxyTestState()
                    showProxyDialog = false
                }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    if (showRegenerateAllPalettesDialog) {
        AlertDialog(
            icon = {
                Icon(
                    Icons.Outlined.Style,
                    null,
                    tint = if (isPaletteBulkRegenerateRunning) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.secondary
                    }
                )
            },
            title = {
                Text(
                    if (isPaletteBulkRegenerateRunning) {
                        stringResource(R.string.dialog_regenerating_palettes_title)
                    } else {
                        stringResource(R.string.dialog_regenerate_palettes_title)
                    }
                )
            },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = if (isPaletteBulkRegenerateRunning) {
                            stringResource(R.string.dialog_regenerate_palettes_progress_body, paletteBulkTotalCount)
                        } else {
                            stringResource(R.string.dialog_regenerate_palettes_confirm_body, paletteRegenerateTargets.size)
                        }
                    )

                    if (isPaletteBulkRegenerateRunning) {
                        val progress = if (paletteBulkTotalCount > 0) {
                            paletteBulkCompletedCount.toFloat() / paletteBulkTotalCount.toFloat()
                        } else {
                            0f
                        }

                        LinearWavyProgressIndicator(
                            progress = { progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(50)),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                        )

                        Text(
                            text = stringResource(R.string.dialog_palette_progress_format, paletteBulkCompletedCount, paletteBulkTotalCount),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            },
            onDismissRequest = {
                if (!isPaletteBulkRegenerateRunning) {
                    showRegenerateAllPalettesDialog = false
                }
            },
            confirmButton = {
                if (isPaletteBulkRegenerateRunning) {
                    TextButton(
                        onClick = {},
                        enabled = false
                    ) {
                        Text(stringResource(R.string.working_ellipsis), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                } else {
                    TextButton(
                        onClick = {
                            isPaletteBulkRegenerateRunning = true
                            paletteBulkCompletedCount = 0
                            paletteBulkTotalCount = paletteRegenerateTargets.size

                            coroutineScope.launch {
                                var successCount = 0
                                paletteRegenerateTargets.forEachIndexed { index, song ->
                                    if (playerViewModel.forceRegenerateAlbumPaletteForSong(song)) {
                                        successCount++
                                    }
                                    paletteBulkCompletedCount = index + 1
                                }

                                isPaletteBulkRegenerateRunning = false
                                showRegenerateAllPalettesDialog = false

                                val totalCount = paletteRegenerateTargets.size
                                Toast.makeText(
                                    context,
                                    if (successCount == totalCount) {
                                        context.getString(R.string.toast_regenerated_palettes_all, successCount)
                                    } else {
                                        context.getString(R.string.toast_regenerated_palettes_partial, successCount, totalCount)
                                    },
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        }
                    ) {
                        Text(stringResource(R.string.dialog_regenerate))
                    }
                }
            },
            dismissButton = {
                if (!isPaletteBulkRegenerateRunning) {
                    TextButton(
                        onClick = { showRegenerateAllPalettesDialog = false }
                    ) {
                        Text(stringResource(R.string.cancel), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        )
    }
    
     // Dialogs logic (copied)
    if (showReorderLyricsSheet) {
        ReorderOnlineLyricsSheet(
            currentOrder = uiState.onlineLyricsOrder,
            onSave = { settingsViewModel.setOnlineLyricsOrder(it) },
            onDismiss = { showReorderLyricsSheet = false }
        )
    }

    if (showClearLyricsDialog) {
        AlertDialog(
            icon = { Icon(Icons.Outlined.Warning, null) },
            title = { Text(stringResource(R.string.dialog_reset_lyrics_title)) },
            text = { Text(stringResource(R.string.dialog_cannot_undo)) },
            onDismissRequest = { showClearLyricsDialog = false },
            confirmButton = { TextButton(onClick = { showClearLyricsDialog = false; playerViewModel.resetAllLyrics() }) { Text(stringResource(R.string.confirm), maxLines = 1, overflow = TextOverflow.Ellipsis) } },
            dismissButton = { TextButton(onClick = { showClearLyricsDialog = false }) { Text(stringResource(R.string.cancel), maxLines = 1, overflow = TextOverflow.Ellipsis) } }
        )
    }

    
    if (showRebuildDatabaseWarning) {
        AlertDialog(
            icon = { Icon(Icons.Outlined.Warning, null, tint = MaterialTheme.colorScheme.error) },
            title = { Text(stringResource(R.string.dialog_rebuild_database_title)) },
            text = { Text(stringResource(R.string.dialog_rebuild_database_message)) },
            onDismissRequest = { showRebuildDatabaseWarning = false },
            confirmButton = { 
                TextButton(
                    onClick = { 
                        showRebuildDatabaseWarning = false
                        refreshRequested = true
                        syncRequestObservedRunning = false
                        syncIndicatorLabel = context.getString(R.string.sync_indicator_rebuilding)
                        Toast.makeText(context, context.getString(R.string.toast_rebuilding_database), Toast.LENGTH_SHORT).show()
                        settingsViewModel.rebuildDatabase() 
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) { 
                    Text(stringResource(R.string.rebuild)) 
                } 
            },
            dismissButton = { TextButton(onClick = { showRebuildDatabaseWarning = false }) { Text(stringResource(R.string.cancel), maxLines = 1, overflow = TextOverflow.Ellipsis) } }
        )
    }

    if (showRegenerateDailyMixDialog) {
        AlertDialog(
            icon = { Icon(painterResource(R.drawable.rounded_instant_mix_24), null, tint = MaterialTheme.colorScheme.primary) },
            title = { Text(stringResource(R.string.dialog_regenerate_daily_mix_title)) },
            text = { Text(stringResource(R.string.dialog_regenerate_daily_mix_body)) },
            onDismissRequest = { showRegenerateDailyMixDialog = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        showRegenerateDailyMixDialog = false
                        playerViewModel.forceUpdateDailyMix()
                        Toast.makeText(context, context.getString(R.string.toast_daily_mix_regeneration_started), Toast.LENGTH_SHORT).show()
                    }
                ) {
                    Text(stringResource(R.string.dialog_regenerate), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            },
            dismissButton = { TextButton(onClick = { showRegenerateDailyMixDialog = false }) { Text(stringResource(R.string.cancel), maxLines = 1, overflow = TextOverflow.Ellipsis) } }
        )
    }

    if (showRegenerateStatsDialog) {
        AlertDialog(
            icon = { Icon(painterResource(R.drawable.rounded_monitoring_24), null, tint = MaterialTheme.colorScheme.primary) },
            title = { Text(stringResource(R.string.dialog_regenerate_stats_title)) },
            text = { Text(stringResource(R.string.dialog_regenerate_stats_body)) },
            onDismissRequest = { showRegenerateStatsDialog = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        showRegenerateStatsDialog = false
                        statsViewModel.forceRegenerateStats()
                        Toast.makeText(context, context.getString(R.string.toast_stats_regeneration_started), Toast.LENGTH_SHORT).show()
                    }
                ) {
                    Text(stringResource(R.string.dialog_regenerate), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            },
            dismissButton = { TextButton(onClick = { showRegenerateStatsDialog = false }) { Text(stringResource(R.string.cancel), maxLines = 1, overflow = TextOverflow.Ellipsis) } }
        )
    }

    if (showExportDataDialog) {
        BackupSectionSelectionDialog(
            operation = BackupOperationType.EXPORT,
            title = stringResource(R.string.setcat_export_backup_title),
            supportingText = stringResource(R.string.backup_dialog_supporting_export),
            selectedSections = exportSections,
            confirmLabel = stringResource(R.string.backup_confirm_export_pxpl),
            inProgress = uiState.isDataTransferInProgress,
            onDismiss = { showExportDataDialog = false },
            onSelectionChanged = { exportSections = it },
            onConfirm = {
                showExportDataDialog = false
                val fileName = context.getString(R.string.backup_file_name_format, System.currentTimeMillis())
                exportLauncher.launch(fileName)
            }
        )
    }

    if (showImportFlow) {
        val restorePlan = uiState.restorePlan
        if (restorePlan != null && importFileUri != null) {
            // Step 2: Module selection from inspected backup
            ImportModuleSelectionDialog(
                plan = restorePlan,
                inProgress = uiState.isDataTransferInProgress,
                onDismiss = {
                    showImportFlow = false
                    importFileUri = null
                    settingsViewModel.clearRestorePlan()
                },
                onBack = {
                    importFileUri = null
                    settingsViewModel.clearRestorePlan()
                },
                onSelectionChanged = { settingsViewModel.updateRestorePlanSelection(it) },
                onConfirm = {
                    settingsViewModel.restoreFromPlan(importFileUri!!)
                    showImportFlow = false
                    importFileUri = null
                }
            )
        } else {
            // Step 1: File selection with backup history
            ImportFileSelectionDialog(
                backupHistory = uiState.backupHistory,
                isInspecting = uiState.isInspectingBackup,
                onDismiss = {
                    showImportFlow = false
                    importFileUri = null
                    settingsViewModel.clearRestorePlan()
                },
                onBrowseFile = { importFilePicker.launch("*/*") },
                onHistoryItemSelected = { entry ->
                    val uri = entry.uri.toUri()
                    importFileUri = uri
                    settingsViewModel.inspectBackupFile(uri)
                },
                onRemoveHistoryEntry = { settingsViewModel.removeBackupHistoryEntry(it) }
            )
        }
    }
}

private fun buildBackupSelectionSummary(context: Context, selected: Set<BackupSection>): String {
    if (selected.isEmpty()) return context.getString(R.string.backup_summary_none)
    val total = BackupSection.entries.size
    return if (selected.size == total) {
        context.getString(R.string.backup_summary_all)
    } else {
        context.getString(R.string.backup_summary_partial, selected.size, total)
    }
}

private fun backupSectionIconRes(section: BackupSection): Int {
    return section.iconRes
}

@Composable
private fun BackupInfoNoticeCard(
    onDismiss: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                painter = painterResource(R.drawable.rounded_upload_file_24),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(20.dp)
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = stringResource(R.string.backup_how_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = stringResource(R.string.backup_how_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.9f)
                )
            }

            IconButton(
                onClick = onDismiss,
                modifier = Modifier.size(28.dp)
            ) {
                Icon(
                    painter = painterResource(R.drawable.rounded_close_24),
                    contentDescription = stringResource(R.string.cd_close_notice),
                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }
    }
}


@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun BackupSectionSelectionDialog(
    operation: BackupOperationType,
    title: String,
    supportingText: String,
    selectedSections: Set<BackupSection>,
    confirmLabel: String,
    inProgress: Boolean,
    onDismiss: () -> Unit,
    onSelectionChanged: (Set<BackupSection>) -> Unit,
    onConfirm: () -> Unit
) {
    val listState = rememberLazyListState()
    val selectedCount = selectedSections.size
    val totalCount = BackupSection.entries.size
    val transitionState = remember { MutableTransitionState(false) }
    var shouldShowDialog by remember { mutableStateOf(true) }
    var onDialogHiddenAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    transitionState.targetState = shouldShowDialog

    fun closeDialog(afterClose: () -> Unit) {
        if (!shouldShowDialog) return
        onDialogHiddenAction = afterClose
        shouldShowDialog = false
    }

    LaunchedEffect(transitionState.currentState, transitionState.targetState) {
        if (!transitionState.currentState && !transitionState.targetState) {
            onDialogHiddenAction?.let { action ->
                onDialogHiddenAction = null
                action()
            }
        }
    }

    if (transitionState.currentState || transitionState.targetState) {
        Dialog(
            onDismissRequest = { closeDialog(onDismiss) },
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false
            )
        ) {
            AnimatedVisibility(
                visibleState = transitionState,
                enter = slideInVertically(initialOffsetY = { it / 6 }) + fadeIn(animationSpec = tween(220)),
                exit = slideOutVertically(targetOffsetY = { it / 6 }) + fadeOut(animationSpec = tween(200)),
                label = "backup_section_dialog"
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest
                ) {
                    Scaffold(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                        contentWindowInsets = WindowInsets.systemBars,
                        topBar = {
                            CenterAlignedTopAppBar(
                                title = {
                                    Text(
                                        text = title,
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontSize = 24.sp,
                                            textGeometricTransform = TextGeometricTransform(scaleX = 1.2f),
                                        ),
                                        fontFamily = GoogleSansRounded,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                },
                                navigationIcon = {
                                    FilledIconButton(
                                        modifier = Modifier.padding(start = 6.dp),
                                        onClick = { closeDialog(onDismiss) },
                                        colors = IconButtonDefaults.filledIconButtonColors(
                                            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                                            contentColor = MaterialTheme.colorScheme.onSurface
                                        )
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = stringResource(R.string.cd_close)
                                        )
                                    }
                                },
                                colors = TopAppBarDefaults.topAppBarColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainer
                                )
                            )
                        },
                        bottomBar = {
                            BottomAppBar(
                                windowInsets = WindowInsets.navigationBars,
                                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.Absolute.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        modifier = Modifier.padding(start = 10.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        FilledIconButton(
                                            onClick = { onSelectionChanged(BackupSection.entries.toSet()) },
                                            enabled = !inProgress,
                                            colors = IconButtonDefaults.filledIconButtonColors(
                                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                            )
                                        ) {
                                            Icon(
                                                painter = painterResource(R.drawable.round_select_all_24),
                                                contentDescription = stringResource(R.string.cd_select_all)
                                            )
                                        }
                                        FilledIconButton(
                                            onClick = { onSelectionChanged(emptySet()) },
                                            enabled = !inProgress,
                                            colors = IconButtonDefaults.filledIconButtonColors(
                                                containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                                contentColor = MaterialTheme.colorScheme.onSurface
                                            )
                                        ) {
                                            Icon(
                                                painter = painterResource(R.drawable.baseline_deselect_24),
                                                contentDescription = stringResource(R.string.cd_clear_selection)
                                            )
                                        }
                                    }

                                    ExtendedFloatingActionButton(
                                        onClick = { closeDialog(onConfirm) },
                                        modifier = Modifier
                                            .padding(end = 6.dp)
                                            .height(48.dp),
                                        shape = RoundedCornerShape(16.dp),
                                        containerColor = if (operation == BackupOperationType.EXPORT) {
                                            MaterialTheme.colorScheme.tertiaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.primaryContainer
                                        },
                                        contentColor = if (operation == BackupOperationType.EXPORT) {
                                            MaterialTheme.colorScheme.onTertiaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        }
                                    ) {
                                        if (inProgress) {
                                            LoadingIndicator(modifier = Modifier.height(20.dp))
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = if (operation == BackupOperationType.EXPORT) stringResource(R.string.backup_exporting) else stringResource(R.string.backup_importing),
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        } else {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Icon(
                                                    painter = painterResource(
                                                        if (operation == BackupOperationType.EXPORT) {
                                                            R.drawable.outline_save_24
                                                        } else {
                                                            R.drawable.rounded_upload_file_24
                                                        }
                                                    ),
                                                    contentDescription = confirmLabel
                                                )

                                                Text(
                                                    text = if (operation == BackupOperationType.EXPORT) {
                                                        stringResource(R.string.setcat_export_backup_title)
                                                    } else {
                                                        stringResource(R.string.setcat_import_backup_title)
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    ) { innerPadding ->
                        Column(
                            modifier = Modifier
                                .padding(innerPadding)
                                .fillMaxSize()
                                .padding(horizontal = 18.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.62f),
                                shape = RoundedCornerShape(18.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 12.dp)
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = supportingText,
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = stringResource(R.string.backup_sections_selected_format, selectedCount, totalCount),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    if (inProgress) {
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            LoadingIndicator(modifier = Modifier.height(24.dp))
                                            Text(
                                                text = stringResource(R.string.backup_transfer_in_progress),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }

                            LazyColumn(
                                state = listState,
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(bottom = 18.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                items(BackupSection.entries, key = { it.key }) { section ->
                                    val isSelected = section in selectedSections
                                    BackupSectionSelectableCard(
                                        section = section,
                                        selected = isSelected,
                                        enabled = !inProgress,
                                        onToggle = {
                                            onSelectionChanged(
                                                if (isSelected) selectedSections - section else selectedSections + section
                                            )
                                        }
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
@Composable
private fun BackupSectionSelectableCard(
    section: BackupSection,
    selected: Boolean,
    enabled: Boolean,
    detail: ModuleRestoreDetail? = null,
    onToggle: () -> Unit
) {
    val borderColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.8f)
        } else {
            Color.Transparent
        },
        label = "backup_section_border"
    )
    val borderWidth by animateDpAsState(
        targetValue = if (selected) 2.5.dp else 1.dp,
        label = "backup_section_border_width"
    )
    val iconContainerColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHighest
        },
        label = "backup_section_icon_bg"
    )
    val iconTint by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        label = "backup_section_icon_tint"
    )

    Surface(
        onClick = onToggle,
        enabled = enabled,
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(width = borderWidth, color = borderColor),
        tonalElevation = if (selected) 2.dp else 0.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    color = iconContainerColor,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.size(48.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            painter = painterResource(backupSectionIconRes(section)),
                            contentDescription = null,
                            tint = iconTint,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = section.label,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = GoogleSansRounded
                        ),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = section.description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (detail != null && detail.entryCount > 0) {
                        Text(
                            text = stringResource(R.string.backup_entries_will_replace, detail.entryCount),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                    }
                }

                Switch(
                    checked = selected,
                    onCheckedChange = { onToggle() },
                    enabled = enabled,
                    thumbContent = {
                        AnimatedContent(
                            targetState = selected,
                            transitionSpec = { fadeIn(tween(100)) togetherWith fadeOut(tween(100)) },
                            label = "switch_thumb_icon"
                        ) { isSelected ->
                            Icon(
                                imageVector = if (isSelected) Icons.Rounded.Check else Icons.Rounded.Close,
                                contentDescription = null,
                                modifier = Modifier.size(SwitchDefaults.IconSize)
                            )
                        }
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                        checkedTrackColor = MaterialTheme.colorScheme.primary,
                        checkedIconColor = MaterialTheme.colorScheme.primary,
                        uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        uncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant,
                        uncheckedIconColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                )
            }
        }
    }
}

private const val BackupTransferDialogMinimumVisibilityMs = 1500L

@Composable
private fun BackupTransferProgressDialogHost(progress: BackupTransferProgressUpdate?) {
    var visibleProgress by remember { mutableStateOf<BackupTransferProgressUpdate?>(null) }
    var visibleSinceMs by remember { mutableStateOf(0L) }
    var isHoldingForMinimumTime by remember { mutableStateOf(false) }

    LaunchedEffect(progress) {
        if (progress != null) {
            if (visibleProgress == null || isHoldingForMinimumTime) {
                visibleSinceMs = SystemClock.elapsedRealtime()
            }
            isHoldingForMinimumTime = false
            visibleProgress = progress
            return@LaunchedEffect
        }

        val currentVisibleProgress = visibleProgress ?: return@LaunchedEffect
        isHoldingForMinimumTime = true
        val elapsed = SystemClock.elapsedRealtime() - visibleSinceMs
        val remaining = BackupTransferDialogMinimumVisibilityMs - elapsed
        if (remaining > 0) {
            delay(remaining)
        }
        if (visibleProgress == currentVisibleProgress) {
            visibleProgress = null
            visibleSinceMs = 0L
        }
        isHoldingForMinimumTime = false
    }

    visibleProgress?.let { currentProgress ->
        BackupTransferProgressDialog(progress = currentProgress)
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun BackupTransferProgressDialog(progress: BackupTransferProgressUpdate) {
    val animatedProgress by animateFloatAsState(
        targetValue = progress.progress.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 300),
        label = "BackupTransferProgress"
    )
    val progressPercent = (animatedProgress * 100f).roundToInt().coerceIn(0, 100)
    val statusText = when (progress.operation) {
        BackupOperationType.EXPORT -> stringResource(R.string.backup_exporting)
        else -> stringResource(R.string.backup_importing)
    }
    val stepText = stringResource(
        R.string.backup_step_format,
        progress.step.coerceAtLeast(1),
        progress.totalSteps
    )

    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false
        )
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            tonalElevation = 6.dp,
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = if (progress.operation == BackupOperationType.EXPORT) {
                        stringResource(R.string.backup_dialog_creating)
                    } else {
                        stringResource(R.string.backup_dialog_restoring)
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.SemiBold
                )

                Box(
                    modifier = Modifier
                        .size(96.dp)
                        .padding(vertical = 20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    LoadingIndicator(
                        modifier = Modifier
                            .fillMaxSize()
                            .scale(1.84f),
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = stringResource(R.string.presentation_batch_f_percent, progressPercent),
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontSize = MaterialTheme.typography.labelLarge.fontSize * 1.4f
                        ),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                }

                LinearWavyProgressIndicator(
                    progress = { animatedProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(50)),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                )

                Text(
                    text = progress.title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center
                )

                Text(
                    text = stringResource(R.string.presentation_batch_f_status_bullet_step, statusText, stepText),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                AnimatedContent(
                    targetState = progress.detail,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "BackupStepDetail"
                ) { animatedDetail ->
                    Text(
                        text = animatedDetail,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }

                progress.section?.let { section ->
                    Text(
                        text = section.label,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ImportFileSelectionDialog(
    backupHistory: List<BackupHistoryEntry>,
    isInspecting: Boolean,
    onDismiss: () -> Unit,
    onBrowseFile: () -> Unit,
    onHistoryItemSelected: (BackupHistoryEntry) -> Unit,
    onRemoveHistoryEntry: (BackupHistoryEntry) -> Unit
) {
    val context = LocalContext.current
    val transitionState = remember { MutableTransitionState(false) }
    var shouldShowDialog by remember { mutableStateOf(true) }
    var onDialogHiddenAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    transitionState.targetState = shouldShowDialog

    fun closeDialog(afterClose: () -> Unit) {
        if (!shouldShowDialog) return
        onDialogHiddenAction = afterClose
        shouldShowDialog = false
    }

    LaunchedEffect(transitionState.currentState, transitionState.targetState) {
        if (!transitionState.currentState && !transitionState.targetState) {
            onDialogHiddenAction?.let { action ->
                onDialogHiddenAction = null
                action()
            }
        }
    }

    if (transitionState.currentState || transitionState.targetState) {
        Dialog(
            onDismissRequest = { closeDialog(onDismiss) },
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false
            )
        ) {
            AnimatedVisibility(
                visibleState = transitionState,
                enter = slideInVertically(initialOffsetY = { it / 6 }) + fadeIn(animationSpec = tween(220)),
                exit = slideOutVertically(targetOffsetY = { it / 6 }) + fadeOut(animationSpec = tween(200)),
                label = "import_file_selection_dialog"
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest
                ) {
                    Scaffold(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                        contentWindowInsets = WindowInsets.systemBars,
                        topBar = {
                            CenterAlignedTopAppBar(
                                title = {
                                    Text(
                                        text = stringResource(R.string.import_backup_toolbar_title),
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontSize = 24.sp,
                                            textGeometricTransform = TextGeometricTransform(scaleX = 1.2f),
                                        ),
                                        fontFamily = GoogleSansRounded,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                },
                                navigationIcon = {
                                    FilledIconButton(
                                        modifier = Modifier.padding(start = 6.dp),
                                        onClick = { closeDialog(onDismiss) },
                                        colors = IconButtonDefaults.filledIconButtonColors(
                                            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                                            contentColor = MaterialTheme.colorScheme.onSurface
                                        )
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = stringResource(R.string.cd_close)
                                        )
                                    }
                                },
                                colors = TopAppBarDefaults.topAppBarColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainer
                                )
                            )
                        },
                        bottomBar = {
                            BottomAppBar(
                                windowInsets = WindowInsets.navigationBars,
                                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    ExtendedFloatingActionButton(
                                        onClick = onBrowseFile,
                                        modifier = Modifier.height(48.dp),
                                        shape = RoundedCornerShape(16.dp),
                                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                    ) {
                                        if (isInspecting) {
                                            LoadingIndicator(modifier = Modifier.height(20.dp))
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = stringResource(R.string.import_inspecting),
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        } else {
                                            Icon(
                                                painter = painterResource(R.drawable.rounded_upload_file_24),
                                                contentDescription = null
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = stringResource(R.string.import_browse_file),
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    ) { innerPadding ->
                        Column(
                            modifier = Modifier
                                .padding(innerPadding)
                                .fillMaxSize()
                                .padding(horizontal = 18.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.62f),
                                shape = RoundedCornerShape(18.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 12.dp)
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = stringResource(R.string.import_backup_hint),
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            if (backupHistory.isNotEmpty()) {
                                Text(
                                    text = stringResource(R.string.import_recent_backups),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(start = 4.dp, top = 4.dp)
                                )
                            }

                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(bottom = 18.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                if (backupHistory.isEmpty()) {
                                    item {
                                        Surface(
                                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                                            shape = RoundedCornerShape(18.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(24.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Restore,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(36.dp),
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                                )
                                                Text(
                                                    text = stringResource(R.string.import_no_recent_title),
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                Text(
                                                    text = stringResource(R.string.import_no_recent_subtitle),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                                                )
                                            }
                                        }
                                    }
                                } else {
                                    itemsUnique(backupHistory, key = { it.uri }) { entry ->
                                        BackupHistoryCard(
                                            entry = entry,
                                            context = context,
                                            onSelect = { onHistoryItemSelected(entry) },
                                            onRemove = { onRemoveHistoryEntry(entry) }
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
}

@Composable
private fun BackupHistoryCard(
    entry: BackupHistoryEntry,
    context: Context,
    onSelect: () -> Unit,
    onRemove: () -> Unit
) {
    val unknownShort = stringResource(R.string.presentation_batch_f_unknown_short)
    val dateText = remember(entry.createdAt) {
        val sdf = java.text.SimpleDateFormat("MMM d, yyyy 'at' h:mm a", java.util.Locale.getDefault())
        sdf.format(java.util.Date(entry.createdAt))
    }
    val sizeText = remember(entry.sizeBytes) {
        if (entry.sizeBytes > 0) Formatter.formatShortFileSize(context, entry.sizeBytes) else ""
    }
    val moduleCount = entry.modules.size

    Surface(
        onClick = onSelect,
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            painter = painterResource(R.drawable.rounded_upload_file_24),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = entry.displayName,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontFamily = GoogleSansRounded
                        ),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = dateText +
                            if (sizeText.isNotEmpty()) {
                                stringResource(R.string.presentation_batch_f_dot_space_suffix, sizeText)
                            } else {
                                ""
                            },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }

                IconButton(
                    onClick = onRemove,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Delete,
                        contentDescription = stringResource(R.string.cd_remove_from_history),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = stringResource(
                        R.string.backup_history_modules_line,
                        moduleCount,
                        entry.appVersion.ifEmpty { unknownShort },
                        entry.schemaVersion
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                )
            }
        }
    }
}


@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ImportModuleSelectionDialog(
    plan: RestorePlan,
    inProgress: Boolean,
    onDismiss: () -> Unit,
    onBack: () -> Unit,
    onSelectionChanged: (Set<BackupSection>) -> Unit,
    onConfirm: () -> Unit
) {
    BackupModuleSelectionDialog(
        plan = plan,
        inProgress = inProgress,
        onDismiss = onDismiss,
        onBack = onBack,
        onSelectionChanged = onSelectionChanged,
        onConfirm = onConfirm
    )
}
@Composable
private fun PaletteRegenerateSongSheetContent(
    songs: List<Song>,
    isRunning: Boolean,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onClearSearch: () -> Unit,
    onSongClick: (Song) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = stringResource(R.string.palette_force_regenerate_title),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = stringResource(R.string.palette_force_regenerate_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchQueryChange,
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            enabled = !isRunning,
            placeholder = { Text(stringResource(R.string.search_songs_by_title_artist_album)) },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            trailingIcon = {
                if (searchQuery.isNotBlank()) {
                    IconButton(
                        onClick = onClearSearch,
                        enabled = !isRunning
                    ) {
                        Icon(Icons.Outlined.ClearAll, contentDescription = stringResource(R.string.cd_clear_search))
                    }
                }
            },
            colors = TextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                disabledContainerColor = MaterialTheme.colorScheme.surfaceContainer
            )
        )

        if (isRunning) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp
                )
                Text(
                    text = stringResource(R.string.palette_regenerating_progress),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 120.dp, max = 460.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (songs.isEmpty()) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = stringResource(R.string.search_no_songs_match),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                items(songs.distinctBy { it.id }, key = { song -> song.id }) { song ->
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(enabled = !isRunning) { onSongClick(song) }
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = song.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = song.displayArtist,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (song.album.isNotBlank()) {
                                Text(
                                    text = song.album,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsSubsectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 12.dp, top = 12.dp, bottom = 6.dp)
    )
}

@Composable
private fun SettingsSubsection(
    title: String,
    addBottomSpace: Boolean = true,
    itemSpacing: Dp = 2.dp,
    content: @Composable () -> Unit
) {
    SettingsSubsectionHeader(title)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(Color.Transparent),
        verticalArrangement = Arrangement.spacedBy(itemSpacing)
    ) {
        content()
    }
    if (addBottomSpace) {
        Spacer(modifier = Modifier.height(14.dp))
    }
}

@Composable
private fun SeekerStyleSelectorItem(
    selectedStyle: SeekerStyle,
    onSelectStyle: (SeekerStyle) -> Unit,
    shape: androidx.compose.ui.graphics.Shape = RoundedCornerShape(4.dp),
) {
    val colors = MaterialTheme.colorScheme
    val firstRow = remember {
        listOf(
            SeekerStyle.WAVY to R.string.settings_seeker_style_wavy,
            SeekerStyle.THIN_DOT to R.string.settings_seeker_style_thin,
            SeekerStyle.THICK_BAR to R.string.settings_seeker_style_thick_bar,
        )
    }
    val secondRow = remember {
        listOf(
            SeekerStyle.CAPSULE to R.string.settings_seeker_style_capsule,
            SeekerStyle.DOTTED_RING to R.string.settings_seeker_style_dotted_ring,
        )
    }

    Surface(
        color = colors.surfaceContainer,
        shape = shape,
        modifier = Modifier
            .fillMaxWidth()
            .settingsHighlight(stringResource(R.string.settings_seeker_style_title))
            .clip(shape),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(colors.secondaryContainer.copy(alpha = 0.6f)),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.LinearScale,
                        contentDescription = null,
                        tint = colors.secondary,
                    )
                }
                Spacer(modifier = Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.settings_seeker_style_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.onSurface,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = stringResource(R.string.settings_seeker_style_desc),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .selectableGroup(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    firstRow.forEach { (style, labelRes) ->
                        SeekerStylePreviewCard(
                            style = style,
                            label = stringResource(labelRes),
                            selected = selectedStyle == style,
                            onSelect = { onSelectStyle(style) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    secondRow.forEach { (style, labelRes) ->
                        SeekerStylePreviewCard(
                            style = style,
                            label = stringResource(labelRes),
                            selected = selectedStyle == style,
                            onSelect = { onSelectStyle(style) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SeekerStylePreviewCard(
    style: SeekerStyle,
    label: String,
    selected: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val cornerRadius by animateDpAsState(
        targetValue = if (selected) 20.dp else 14.dp,
        animationSpec = spring(
            dampingRatio = 0.72f,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "seekerStyleCorner",
    )
    val containerColor by animateColorAsState(
        targetValue = if (selected) colors.primaryContainer else colors.surfaceContainerHigh,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "seekerStyleBg",
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) colors.onPrimaryContainer else colors.onSurface,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "seekerStyleInk",
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) colors.primary else colors.outlineVariant.copy(alpha = 0.28f),
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "seekerStyleBorder",
    )
    val activeColor = if (selected) colors.primary else colors.onSurface.copy(alpha = 0.85f)
    val inactiveColor = if (selected) {
        colors.onPrimaryContainer.copy(alpha = 0.28f)
    } else {
        colors.onSurfaceVariant.copy(alpha = 0.34f)
    }
    val edgePaddingPx = with(LocalDensity.current) { 4.dp.toPx() }

    Surface(
        selected = selected,
        onClick = onSelect,
        modifier = modifier.heightIn(min = 76.dp),
        shape = RoundedCornerShape(cornerRadius),
        color = containerColor,
        contentColor = contentColor,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, borderColor),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(26.dp),
            ) {
                drawStyledSeeker(
                    style = style,
                    progress = 0.46f,
                    interactionFraction = 0f,
                    edgePaddingPx = edgePaddingPx,
                    activeTrackColor = activeColor,
                    inactiveTrackColor = inactiveColor,
                    thumbColor = activeColor,
                    scale = 0.68f,
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (selected) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = contentColor,
                    )
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = contentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
