package com.unshoo.pixelmusic.presentation.screens

import com.unshoo.pixelmusic.R
import androidx.compose.ui.res.stringResource
import android.widget.Toast
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavController
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.unshoo.pixelmusic.presentation.components.MiniPlayerHeight
import com.unshoo.pixelmusic.presentation.components.resolveNavBarOccupiedHeight
import com.unshoo.pixelmusic.presentation.navigation.Screen
import com.unshoo.pixelmusic.presentation.viewmodel.PlayerViewModel
import com.unshoo.pixelmusic.presentation.navigation.navigateSafelyReplacing
import com.unshoo.pixelmusic.presentation.viewmodel.SmartMixViewModel
import com.unshoo.pixelmusic.presentation.viewmodel.SmartMixUiState
import com.unshoo.pixelmusic.data.listenbrainz.MixTrack
import com.unshoo.pixelmusic.presentation.utils.itemsUnique
import com.unshoo.pixelmusic.ui.theme.GoogleSansRounded

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SmartMixScreen(
    navController: NavController,
    playerViewModel: com.unshoo.pixelmusic.presentation.viewmodel.PlayerViewModel,
    viewModel: SmartMixViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    // Observe navigation and toast events
    LaunchedEffect(uiState.generatedPlaylistId) {
        uiState.generatedPlaylistId?.let { playlistId ->
            viewModel.clearGeneratedPlaylistId()
            // Navigate replacing the SmartMix screen so back goes to Explore
            navController.navigateSafelyReplacing(Screen.PlaylistDetail.createRoute(playlistId), Screen.SmartMix.route)
        }
    }

    LaunchedEffect(uiState.toastMessage) {
        uiState.toastMessage?.let { msg ->
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            viewModel.clearToast()
        }
    }

    val primaryColor = MaterialTheme.colorScheme.primary
    val surfaceColor = MaterialTheme.colorScheme.surface
    val backgroundBrush = remember(surfaceColor, primaryColor) {
        Brush.verticalGradient(
            colors = listOf(
                primaryColor.copy(alpha = 0.12f),
                surfaceColor.copy(alpha = 0.8f),
                surfaceColor
            ),
            endY = 1200f
        )
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.ui_label_smart_mix),
                        fontFamily = GoogleSansRounded,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.ui_label_back))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent,
                    scrolledContainerColor = Color.Transparent
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(backgroundBrush)
                .padding(innerPadding)
        ) {
            val offlineSmartMixViewModel: com.unshoo.pixelmusic.presentation.viewmodel.OfflineSmartMixViewModel = hiltViewModel()
            com.unshoo.pixelmusic.presentation.components.SmartMixEntry(
                onClick = {
                    offlineSmartMixViewModel.open(
                        com.unshoo.pixelmusic.presentation.viewmodel.SmartMixTarget.Library
                    )
                },
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                if (!uiState.isListenBrainzLoggedIn) {
                    ListenBrainzLoggedOutState(
                        onConnectClick = {
                            navController.navigate(Screen.Accounts.route)
                        }
                    )
                } else {
                    SmartMixConfigurator(
                        uiState = uiState,
                        viewModel = viewModel,
                        playerViewModel = playerViewModel
                    )
                }

                if (uiState.isGenerating) {
                    GenerationProgressDialog(progress = uiState.generationProgress)
                }
            }
        }
    }
}

@Composable
private fun ListenBrainzLoggedOutState(
    onConnectClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        val shape = remember { RoundedCornerShape(24.dp) }
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = shape,
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.6f)
            )
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(64.dp)
                )
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = stringResource(R.string.ui_label_connect_listenbrainz_account),
                    style = MaterialTheme.typography.titleLarge.copy(fontFamily = GoogleSansRounded, fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.ui_label_smart_mix_uses_your_listenbrainz_listening_history_top_tracks_rec),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(24.dp))
                Button(
                    onClick = onConnectClick,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Link, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.ui_label_go_to_linked_accounts), fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@OptIn(ExperimentalAnimationApi::class)
@Composable
private fun SmartMixConfigurator(
    uiState: SmartMixUiState,
    viewModel: SmartMixViewModel,
    playerViewModel: PlayerViewModel
) {
    val keyboardController = LocalSoftwareKeyboardController.current
    val playerStableState by playerViewModel.stablePlayerState.collectAsStateWithLifecycle()
    val navBarCompactMode by playerViewModel.navBarCompactMode.collectAsStateWithLifecycle()
    val isPlayerActive = playerStableState.currentSong != null

    val systemNavBarInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bottomBarHeightDp = systemNavBarInset

    val fabAreaHeight = 56.dp + 20.dp + (if (isPlayerActive) MiniPlayerHeight else 0.dp) + bottomBarHeightDp
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f

    // Each mode gets its own tonal family (container / accent), so the list stays colourful
    // even when the theme comes from a black-and-white artwork.
    // Material harmonization: every hue leans up to 15° towards the theme's primary, so the
    // pastels stay distinct but belong to the current dynamic theme.
    val primaryArgb = MaterialTheme.colorScheme.primary.toArgb()
    val primaryHue = remember(primaryArgb) {
        FloatArray(3).also { androidx.core.graphics.ColorUtils.colorToHSL(primaryArgb, it) }[0]
    }
    val modeTones = remember(isDark, primaryHue) {
        SmartMixModeHues.mapValues { (_, hue) -> modeTone(harmonizeHue(hue, primaryHue), isDark) }
    }
    val trackCountTone = remember(isDark, primaryHue) { modeTone(primaryHue, isDark) }
    // The inputs inside a card take (on-accent, accent).
    val modeColors = remember(modeTones) { modeTones.mapValues { (_, t) -> t.onAccent to t.accent } }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 8.dp, bottom = fabAreaHeight + 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Slider Card
            item {
                TrackCountSliderCard(
                    tone = trackCountTone,
                    count = uiState.trackCount,
                    onCountChange = { viewModel.setTrackCount(it) }
                )
            }

            // Section heading
            item {
                Text(
                    text = stringResource(R.string.ui_label_generation_mode),
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 0.8.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp, top = 12.dp, bottom = 4.dp)
                )
            }

            // 2. Mode items — same expressive list style as Settings
            val modes = listOf(
                ModeItemData("top",             "Top Tracks",       "Your most played tracks for a chosen period",      Icons.Rounded.Leaderboard),
                ModeItemData("recent",          "Recent Tracks",    "What you've been listening to lately",     Icons.Rounded.History),
                ModeItemData("similar-tracks",  "Similar Tracks",   "Tracks similar to one you love",           Icons.Rounded.MusicNote),
                ModeItemData("similar-artists", "Similar Artists",  "Discover artists like your favourites",    Icons.Rounded.People),
                ModeItemData("tag",             "By Tag / Genre",   "Browse by genre like rock, lofi, jazz",    Icons.Rounded.Sell),
                ModeItemData("mix",             "My Mix",           "Smart blend of top, recent & similar",     Icons.Rounded.Shuffle),
                ModeItemData("recommendations", "My Recommendations","Fresh tracks tailored for you",       Icons.Rounded.AutoAwesome),
                ModeItemData("library",         "My Library",       "Re-discover the sounds of your past",      Icons.Rounded.LibraryMusic)
            )

            val total = modes.size
            modes.forEachIndexed { idx, mode ->
                item(key = mode.id) {
                    val isSelected = uiState.selectedMode == mode.id
                    val colors = modeColors[mode.id]!!
                    val tone = modeTones[mode.id]!!

                    // Dynamic scale bounce micro-interaction on selection
                    val cardScale by animateFloatAsState(
                        targetValue = if (isSelected) 1.02f else 1.0f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessLow
                        ),
                        label = "card_scale"
                    )

                    // Expressive shape morph: the card gets rounder when it opens.
                    val cardCorner by animateDpAsState(
                        targetValue = if (isSelected) 32.dp else 24.dp,
                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                        label = "card_corner"
                    )
                    val cardBgColor by animateColorAsState(
                        targetValue = if (isSelected) tone.containerHigh else tone.container,
                        label = "card_bg"
                    )

                    Surface(
                        onClick = {
                            if (isSelected) viewModel.setSelectedMode(null)
                            else viewModel.setSelectedMode(mode.id)
                        },
                        shape = RoundedCornerShape(cardCorner),
                        color = cardBgColor,
                        contentColor = tone.onContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .graphicsLayer {
                                scaleX = cardScale
                                scaleY = cardScale
                            }
                    ) {
                        Column {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp)
                            ) {
                                // Accent icon bubble: a squircle that morphs into a circle when open.
                                val bubbleCorner by animateDpAsState(
                                    targetValue = if (isSelected) 26.dp else 16.dp,
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioMediumBouncy,
                                        stiffness = Spring.StiffnessMediumLow
                                    ),
                                    label = "bubble_corner"
                                )
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(52.dp)
                                        .clip(RoundedCornerShape(bubbleCorner))
                                        .background(tone.accent)
                                ) {
                                    Icon(
                                        imageVector = mode.icon,
                                        contentDescription = null,
                                        modifier = Modifier.size(24.dp),
                                        tint = tone.onAccent
                                    )
                                }

                                Spacer(modifier = Modifier.width(16.dp))

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = mode.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                                        fontFamily = GoogleSansRounded,
                                        color = tone.onContainer,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = mode.desc,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = tone.onContainer.copy(alpha = 0.78f),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Spacer(modifier = Modifier.width(8.dp))

                                // Animated chevron / collapse icon matching the dynamic color scheme
                                val iconRotation by animateFloatAsState(
                                    targetValue = if (isSelected) 90f else 0f,
                                    animationSpec = tween(200),
                                    label = "chevron_rotation"
                                )
                                Icon(
                                    imageVector = Icons.Rounded.ChevronRight,
                                    contentDescription = null,
                                    modifier = Modifier
                                        .size(22.dp)
                                        .graphicsLayer { rotationZ = iconRotation },
                                    tint = tone.onContainer.copy(alpha = if (isSelected) 1f else 0.7f)
                                )
                            }

                            // Inline expanded options styled symmetrically
                            AnimatedVisibility(
                                visible = isSelected,
                                enter = expandVertically(tween(220)) + fadeIn(tween(220)),
                                exit  = shrinkVertically(tween(180)) + fadeOut(tween(180))
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 20.dp, end = 20.dp, bottom = 20.dp)
                                ) {
                                    HorizontalDivider(
                                        color = tone.onContainer.copy(alpha = 0.12f),
                                        modifier = Modifier.padding(bottom = 16.dp)
                                    )
                                    when (mode.id) {
                                        "top", "library" -> PeriodSelectionSection(
                                            selectedPeriod = uiState.timePeriod,
                                            onPeriodSelect = { viewModel.setTimePeriod(it) },
                                            colors = colors
                                        )
                                        "recent" -> Text(
                                            text = stringResource(R.string.ui_label_fetches_what_you_have_listened_to_recently_as_recorded_on_listenb),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        "similar-tracks" -> SimilarTracksInputs(
                                            uiState = uiState, viewModel = viewModel,
                                            keyboardController = keyboardController,
                                            colors = colors
                                        )
                                        "similar-artists" -> SimilarArtistsInputs(
                                            uiState = uiState, viewModel = viewModel,
                                            keyboardController = keyboardController,
                                            colors = colors
                                        )
                                        "tag" -> TagInputs(
                                            uiState = uiState, viewModel = viewModel,
                                            keyboardController = keyboardController,
                                            colors = colors
                                        )
                                        "mix" -> Text(
                                            text = stringResource(R.string.ui_label_a_smart_blend_of_your_top_tracks_recent_plays_and_tracks_similar),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        "recommendations" -> Text(
                                            text = stringResource(R.string.ui_label_uses_your_listenbrainz_profile_to_score_filter_and_balance_famili),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // FAB — sticky bottom glass panel to prevent overlapping raw cards text
        val isGenerateEnabled = uiState.selectedMode != null && when (uiState.selectedMode) {
            "similar-tracks"  -> uiState.seedTrackName.isNotBlank() && uiState.seedArtistName.isNotBlank()
            "similar-artists" -> uiState.seedArtistInput.isNotBlank()
            "tag"             -> uiState.tagInput.isNotBlank()
            else              -> true
        }

        AnimatedVisibility(
            visible = uiState.selectedMode != null,
            enter = slideInVertically(
                initialOffsetY = { it },
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioLowBouncy,
                    stiffness = Spring.StiffnessMedium
                )
            ) + fadeIn(),
            exit = slideOutVertically(
                targetOffsetY = { it },
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMedium
                )
            ) + fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                MaterialTheme.colorScheme.surface.copy(alpha = 0.95f),
                                MaterialTheme.colorScheme.surface
                            )
                        )
                    )
                    .padding(horizontal = 24.dp)
                    .padding(
                        top = 16.dp,
                        bottom = (if (isPlayerActive) MiniPlayerHeight else 0.dp) + bottomBarHeightDp + 16.dp
                    ),
                contentAlignment = Alignment.Center
            ) {
                Button(
                    onClick = { keyboardController?.hide(); viewModel.generatePlaylist() },
                    enabled = isGenerateEnabled,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp),
                    shape = RoundedCornerShape(28.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                        disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
                    ),
                    elevation = ButtonDefaults.buttonElevation(
                        defaultElevation = 6.dp,
                        pressedElevation = 2.dp,
                        disabledElevation = 0.dp
                    )
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = stringResource(R.string.ui_label_generate_mix),
                        fontFamily = GoogleSansRounded,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                }
            }
        }
    }
}

/** One tonal colour family, built like an M3 palette from a single hue. */
private data class ModeTone(
    val container: Color,
    val containerHigh: Color,
    val onContainer: Color,
    val accent: Color,
    val onAccent: Color,
)

private val SmartMixModeHues = mapOf(
    "top" to 265f,             // violet
    "recent" to 205f,          // blue
    "similar-tracks" to 168f,  // teal
    "similar-artists" to 12f,  // coral
    "tag" to 38f,              // amber
    "mix" to 325f,             // pink
    "recommendations" to 125f, // green
    "library" to 232f,         // indigo
)
/** Rotates [hue] towards [target] by half the gap, at most 15°, like M3 colour harmonization. */
private fun harmonizeHue(hue: Float, target: Float): Float {
    val diff = ((target - hue + 540f) % 360f) - 180f
    val shift = (diff * 0.5f).coerceIn(-15f, 15f)
    return (hue + shift + 360f) % 360f
}

private fun hsl(h: Float, s: Float, l: Float): Color =
    Color(androidx.core.graphics.ColorUtils.HSLToColor(floatArrayOf(h, s, l)))

/** Container tone ~90 / accent tone ~40 in light; container tone ~20 / accent tone ~80 in dark. */
private fun modeTone(hue: Float, isDark: Boolean): ModeTone = if (isDark) {
    ModeTone(
        container = hsl(hue, 0.28f, 0.17f),
        containerHigh = hsl(hue, 0.32f, 0.21f),
        onContainer = hsl(hue, 0.55f, 0.90f),
        accent = hsl(hue, 0.60f, 0.78f),
        onAccent = hsl(hue, 0.55f, 0.16f),
    )
} else {
    ModeTone(
        container = hsl(hue, 0.70f, 0.94f),
        containerHigh = hsl(hue, 0.72f, 0.90f),
        onContainer = hsl(hue, 0.55f, 0.14f),
        accent = hsl(hue, 0.48f, 0.42f),
        onAccent = Color.White,
    )
}

@Composable
private fun TrackCountSliderCard(
    tone: ModeTone,
    count: Int,
    onCountChange: (Int) -> Unit
) {
    val shape = remember { RoundedCornerShape(28.dp) }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = shape,
        color = tone.container,
        contentColor = tone.onContainer
    ) {
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = stringResource(R.string.ui_label_track_count),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        fontFamily = GoogleSansRounded,
                        color = tone.onContainer
                    )
                    Text(
                        text = stringResource(R.string.ui_label_how_many_songs_to_generate),
                        style = MaterialTheme.typography.bodySmall,
                        color = tone.onContainer.copy(alpha = 0.75f)
                    )
                }
                
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = tone.accent,
                    modifier = Modifier.padding(start = 8.dp)
                ) {
                    Text(
                        text = "$count",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = GoogleSansRounded,
                        color = tone.onAccent,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
            Slider(
                value = count.toFloat(),
                onValueChange = { onCountChange(it.toInt()) },
                valueRange = 5f..35f,
                steps = 30,
                colors = SliderDefaults.colors(
                    thumbColor = tone.accent,
                    activeTrackColor = tone.accent, activeTickColor = tone.onAccent.copy(alpha = 0.6f), inactiveTickColor = tone.accent,
                    inactiveTrackColor = tone.accent.copy(alpha = 0.22f)
                )
            )
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                listOf("5", "15", "25", "35").forEach { label ->
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        color = tone.onContainer.copy(alpha = 0.75f),
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun PeriodSelectionSection(
    selectedPeriod: String,
    onPeriodSelect: (String) -> Unit,
    colors: Pair<Color, Color>
) {
    val periods = listOf(
        "overall" to "All Time",
        "12month" to "12 Months",
        "6month" to "6 Months",
        "3month" to "3 Months",
        "1month" to "1 Month",
        "7day" to "7 Days"
    )

    Text(
        text = stringResource(R.string.ui_label_select_time_period),
        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
        color = colors.second,
        modifier = Modifier.padding(bottom = 8.dp)
    )

    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        itemsUnique(periods, key = { it.first }) { (id, label) ->
            val active = selectedPeriod == id
            FilterChip(
                selected = active,
                onClick = { onPeriodSelect(id) },
                label = { Text(label, fontFamily = GoogleSansRounded) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = colors.second,
                    selectedLabelColor = colors.first,
                    containerColor = colors.second.copy(alpha = 0.15f),
                    labelColor = colors.second
                ),
                shape = RoundedCornerShape(12.dp),
                border = null
            )
        }
    }
}

@Composable
private fun SimilarTracksInputs(
    uiState: SmartMixUiState,
    viewModel: SmartMixViewModel,
    keyboardController: androidx.compose.ui.platform.SoftwareKeyboardController?,
    colors: Pair<Color, Color>
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        OutlinedTextField(
            value = uiState.seedTrackName,
            onValueChange = { viewModel.setSeedTrackName(it) },
            label = { Text(stringResource(R.string.ui_label_seed_track_name), fontFamily = GoogleSansRounded) },
            placeholder = { Text(stringResource(R.string.ui_label_enter_track_name), fontFamily = GoogleSansRounded) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = {
                keyboardController?.hide()
                viewModel.searchSeedTrack()
            }),
            trailingIcon = {
                IconButton(onClick = {
                    keyboardController?.hide()
                    viewModel.searchSeedTrack()
                }) {
                    Icon(Icons.Rounded.Search, contentDescription = stringResource(R.string.ui_label_search), tint = colors.second)
                }
            },
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = colors.second,
                unfocusedBorderColor = colors.second.copy(alpha = 0.35f),
                focusedLabelColor = colors.second,
                unfocusedLabelColor = colors.second.copy(alpha = 0.8f),
                cursorColor = colors.second,
                focusedTextColor = MaterialTheme.colorScheme.onSurface,
                unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                focusedContainerColor = colors.second.copy(alpha = 0.10f),
                unfocusedContainerColor = colors.second.copy(alpha = 0.06f)
            )
        )

        OutlinedTextField(
            value = uiState.seedArtistName,
            onValueChange = { viewModel.setSeedArtistName(it) },
            label = { Text(stringResource(R.string.ui_label_seed_artist_name_optional), fontFamily = GoogleSansRounded) },
            placeholder = { Text(stringResource(R.string.ui_label_enter_artist_name), fontFamily = GoogleSansRounded) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = colors.second,
                unfocusedBorderColor = colors.second.copy(alpha = 0.35f),
                focusedLabelColor = colors.second,
                unfocusedLabelColor = colors.second.copy(alpha = 0.8f),
                cursorColor = colors.second,
                focusedTextColor = MaterialTheme.colorScheme.onSurface,
                unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                focusedContainerColor = colors.second.copy(alpha = 0.10f),
                unfocusedContainerColor = colors.second.copy(alpha = 0.06f)
            )
        )

        Button(
            onClick = {
                keyboardController?.hide()
                viewModel.loadTopTracksForSeed()
            },
            colors = ButtonDefaults.buttonColors(
                containerColor = colors.second,
                contentColor = colors.first
            ),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Rounded.LibraryMusic, contentDescription = null, tint = colors.first)
            Spacer(modifier = Modifier.width(8.dp))
            Text(stringResource(R.string.ui_label_pick_from_my_top_tracks), fontFamily = GoogleSansRounded, fontWeight = FontWeight.Bold)
        }

        if (uiState.isSearchingTopSeeds || uiState.isSearchingSeed) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(60.dp),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = colors.second, modifier = Modifier.size(24.dp))
            }
        }

        if (uiState.searchTrackResults.isNotEmpty()) {
            Text(
                text = stringResource(R.string.ui_label_search_results),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = colors.second
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                for (track in uiState.searchTrackResults) {
                    SeedSearchResultItem(
                        title = track.name,
                        subtitle = track.artist,
                        onClick = {
                            viewModel.selectSeedTrack(track)
                        },
                        colors = colors
                    )
                }
            }
        }

        if (uiState.topTracksForSeed.isNotEmpty()) {
            Text(
                text = stringResource(R.string.ui_label_my_top_tracks),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = colors.second
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                for (track in uiState.topTracksForSeed) {
                    SeedSearchResultItem(
                        title = track.name,
                        subtitle = track.artist,
                        onClick = {
                            viewModel.selectSeedTrack(track)
                        },
                        colors = colors
                    )
                }
            }
        }
    }
}

@Composable
private fun SimilarArtistsInputs(
    uiState: SmartMixUiState,
    viewModel: SmartMixViewModel,
    keyboardController: androidx.compose.ui.platform.SoftwareKeyboardController?,
    colors: Pair<Color, Color>
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        OutlinedTextField(
            value = uiState.seedArtistInput,
            onValueChange = { viewModel.setSeedArtistInput(it) },
            label = { Text(stringResource(R.string.ui_label_seed_artist_name), fontFamily = GoogleSansRounded) },
            placeholder = { Text(stringResource(R.string.ui_label_enter_artist_name), fontFamily = GoogleSansRounded) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = {
                keyboardController?.hide()
                viewModel.searchSeedArtist()
            }),
            trailingIcon = {
                IconButton(onClick = {
                    keyboardController?.hide()
                    viewModel.searchSeedArtist()
                }) {
                    Icon(Icons.Rounded.Search, contentDescription = stringResource(R.string.ui_label_search), tint = colors.second)
                }
            },
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = colors.second,
                unfocusedBorderColor = colors.second.copy(alpha = 0.35f),
                focusedLabelColor = colors.second,
                unfocusedLabelColor = colors.second.copy(alpha = 0.8f),
                cursorColor = colors.second,
                focusedTextColor = MaterialTheme.colorScheme.onSurface,
                unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                focusedContainerColor = colors.second.copy(alpha = 0.10f),
                unfocusedContainerColor = colors.second.copy(alpha = 0.06f)
            )
        )

        Button(
            onClick = {
                keyboardController?.hide()
                viewModel.loadTopArtistsForSeed()
            },
            colors = ButtonDefaults.buttonColors(
                containerColor = colors.second,
                contentColor = colors.first
            ),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Rounded.People, contentDescription = null, tint = colors.first)
            Spacer(modifier = Modifier.width(8.dp))
            Text(stringResource(R.string.ui_label_pick_from_my_top_artists), fontFamily = GoogleSansRounded, fontWeight = FontWeight.Bold)
        }

        if (uiState.isSearchingTopSeeds || uiState.isSearchingSeed) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(60.dp),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = colors.second, modifier = Modifier.size(24.dp))
            }
        }

        if (uiState.searchArtistResults.isNotEmpty()) {
            Text(
                text = stringResource(R.string.ui_label_search_results),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = colors.second
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                for (artist in uiState.searchArtistResults) {
                    SeedSearchResultItem(
                        title = artist,
                        subtitle = stringResource(R.string.ui_label_artist),
                        onClick = {
                            viewModel.setSeedArtistInput(artist)
                        },
                        colors = colors
                    )
                }
            }
        }

        if (uiState.topArtistsForSeed.isNotEmpty()) {
            Text(
                text = stringResource(R.string.ui_label_my_top_artists),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.primary
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                for (artist in uiState.topArtistsForSeed) {
                    SeedSearchResultItem(
                        title = artist,
                        subtitle = stringResource(R.string.ui_label_artist),
                        onClick = {
                            viewModel.setSeedArtistInput(artist)
                        },
                        colors = colors
                    )
                }
            }
        }
    }
}

@Composable
private fun TagInputs(
    uiState: SmartMixUiState,
    viewModel: SmartMixViewModel,
    keyboardController: androidx.compose.ui.platform.SoftwareKeyboardController?,
    colors: Pair<Color, Color>
) {
    val suggestions = listOf("pop", "rock", "hip-hop", "electronic", "jazz", "lofi", "metal", "indie", "classical", "r&b", "ambient", "punk")

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        OutlinedTextField(
            value = uiState.tagInput,
            onValueChange = { viewModel.setTagInput(it) },
            label = { Text(stringResource(R.string.ui_label_genre_tag), fontFamily = GoogleSansRounded) },
            placeholder = { Text(stringResource(R.string.ui_label_e_g_lofi_rock), fontFamily = GoogleSansRounded) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { keyboardController?.hide() }),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = colors.second,
                unfocusedBorderColor = colors.second.copy(alpha = 0.35f),
                focusedLabelColor = colors.second,
                unfocusedLabelColor = colors.second.copy(alpha = 0.8f),
                cursorColor = colors.second,
                focusedTextColor = MaterialTheme.colorScheme.onSurface,
                unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                focusedContainerColor = colors.second.copy(alpha = 0.10f),
                unfocusedContainerColor = colors.second.copy(alpha = 0.06f)
            )
        )

        Text(
            text = stringResource(R.string.ui_label_suggested_genres),
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = colors.second
        )

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            mainAxisSpacing = 8.dp,
            crossAxisSpacing = 8.dp
        ) {
            for (tag in suggestions) {
                val active = uiState.tagInput.lowercase() == tag
                FilterChip(
                    selected = active,
                    onClick = { viewModel.setTagInput(tag) },
                    label = { Text(tag, fontFamily = GoogleSansRounded) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = colors.second,
                        selectedLabelColor = colors.first,
                        containerColor = colors.second.copy(alpha = 0.15f),
                        labelColor = colors.second
                    ),
                    shape = RoundedCornerShape(12.dp),
                    border = null
                )
            }
        }
    }
}

@Composable
private fun SeedSearchResultItem(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    colors: Pair<Color, Color>
) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = colors.second,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun GenerationProgressDialog(
    progress: String
) {
    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false)
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
            modifier = Modifier
                .width(280.dp)
                .padding(16.dp)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                CircularProgressIndicator(
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(48.dp)
                )
                Spacer(modifier = Modifier.height(24.dp))
                Text(
                    text = stringResource(R.string.ui_label_generating_mix),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = GoogleSansRounded,
                        fontWeight = FontWeight.Bold
                    ),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = progress,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

// Custom flow row layout
@Composable
private fun FlowRow(
    modifier: Modifier = Modifier,
    mainAxisSpacing: androidx.compose.ui.unit.Dp = 0.dp,
    crossAxisSpacing: androidx.compose.ui.unit.Dp = 0.dp,
    content: @Composable () -> Unit
) {
    androidx.compose.ui.layout.Layout(
        content = content,
        modifier = modifier
    ) { measurables, constraints ->
        val placeables = measurables.map { it.measure(constraints.copy(minWidth = 0)) }
        val layoutWidth = constraints.maxWidth

        val rows = mutableListOf<List<androidx.compose.ui.layout.Placeable>>()
        var currentRow = mutableListOf<androidx.compose.ui.layout.Placeable>()
        var currentRowWidth = 0

        placeables.forEach { placeable ->
            if (currentRowWidth + placeable.width > layoutWidth && currentRow.isNotEmpty()) {
                rows.add(currentRow)
                currentRow = mutableListOf()
                currentRowWidth = 0
            }
            currentRow.add(placeable)
            currentRowWidth += placeable.width + mainAxisSpacing.roundToPx()
        }
        if (currentRow.isNotEmpty()) {
            rows.add(currentRow)
        }

        var height = 0
        rows.forEachIndexed { index, row ->
            val rowHeight = row.maxOfOrNull { it.height } ?: 0
            height += rowHeight
            if (index < rows.size - 1) {
                height += crossAxisSpacing.roundToPx()
            }
        }

        layout(layoutWidth, height.coerceAtLeast(0)) {
            var y = 0
            rows.forEach { row ->
                var x = 0
                val rowHeight = row.maxOfOrNull { it.height } ?: 0
                row.forEach { placeable ->
                    placeable.placeRelative(x, y + (rowHeight - placeable.height) / 2)
                    x += placeable.width + mainAxisSpacing.roundToPx()
                }
                y += rowHeight + crossAxisSpacing.roundToPx()
            }
        }
    }
}

private data class ModeItemData(
    val id: String,
    val title: String,
    val desc: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector
)
