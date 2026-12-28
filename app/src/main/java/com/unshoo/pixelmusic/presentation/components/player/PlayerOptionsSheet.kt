@file:OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class,
    ExperimentalLayoutApi::class
)

package com.unshoo.pixelmusic.presentation.components.player

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.unshoo.pixelmusic.R
import com.unshoo.pixelmusic.data.model.Artist
import com.unshoo.pixelmusic.data.model.Song
import com.unshoo.pixelmusic.presentation.components.*
import com.unshoo.pixelmusic.presentation.viewmodel.PlayerViewModel
import com.unshoo.pixelmusic.presentation.viewmodel.PlaylistViewModel
import com.unshoo.pixelmusic.presentation.viewmodel.SongInfoBottomSheetViewModel
import com.unshoo.pixelmusic.ui.theme.GoogleSansRounded
import com.unshoo.pixelmusic.ui.theme.LocalPerformanceModeEnabled
import kotlinx.coroutines.launch

// Pure flat Material 3 Expressive tonal hierarchy — zero shadows or elevation halos.
private val ColorScheme.lightOptions: Boolean get() = surface.luminance() > 0.5f
private val ColorScheme.optionSheet: Color
    get() = if (lightOptions) surfaceContainerLow else surfaceContainerLow
private val ColorScheme.optionCard: Color
    get() = if (lightOptions) surfaceContainerLowest else surfaceContainerHigh
private val ColorScheme.optionHero: Color
    get() = if (lightOptions) surfaceContainerHigh else surfaceContainerHighest

internal enum class OptionPage(val usesMenuHeight: Boolean = false) {
    Actions(true), Artists, Timer, Playlist(true), Share, Clear
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
internal fun PlayerOptionsSheet(
    song: Song,
    artists: List<Artist>,
    player: PlayerViewModel,
    isFavoriteProvider: () -> Boolean,
    onFavoriteToggle: () -> Unit,
    shareContent: @Composable (onClose: () -> Unit) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val info: SongInfoBottomSheetViewModel = hiltViewModel()
    var page by remember(song.id) { mutableStateOf(OptionPage.Actions) }
    // The picker shares menu bounds. Share needs the available window for a full story preview.
    var menuHeightPx by remember(song.id) { mutableIntStateOf(0) }
    val density = LocalDensity.current
    val topClearance = maxOf(
        WindowInsets.statusBarsIgnoringVisibility.getTop(density),
        WindowInsets.displayCutout.getTop(density),
    )
    var closing by remember { mutableStateOf(false) }
    var resolving by remember(song.id) { mutableStateOf(false) }
    val currentId by rememberUpdatedState(song.id)
    val reduced = LocalPerformanceModeEnabled.current
    val choices = remember(song.artists, artists) {
        if (song.artists.size > 1) song.artists.map { ref ->
            val match = artists.firstOrNull { it.name.equals(ref.name, ignoreCase = true) }
            Artist(ref.id, ref.name, 0, channelId = ref.channelId ?: match?.channelId)
        } else artists
    }
    LaunchedEffect(song.id) { info.loadDownloadState(song) }

    fun finish(action: () -> Unit = {}) {
        if (closing) return
        closing = true
        scope.launch {
            try {
                sheet.hide()
                if (!sheet.isVisible) {
                    onDismiss()
                    action()
                }
            } finally {
                closing = false
            }
        }
    }

    fun openArtist(artist: Artist?) {
        val route = song.playerArtistRoute(artist)
        if (route == null) Toast.makeText(context, R.string.artist_id_not_found, Toast.LENGTH_SHORT).show()
        else finish { player.triggerArtistNavigationFromPlayer(route) }
    }

    MaterialTheme(colorScheme = LocalMaterialTheme.current) {
        ModalBottomSheet(
            sheetState = sheet,
            onDismissRequest = onDismiss,
            properties = ModalBottomSheetProperties(shouldDismissOnBackPress = page == OptionPage.Actions),
            containerColor = MaterialTheme.colorScheme.optionSheet,
            contentColor = MaterialTheme.colorScheme.onSurface,
            tonalElevation = 0.dp,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            dragHandle = null,
            contentWindowInsets = {
                // The modal consumes top insets according to its animated offset. Feeding
                // the remainder back into its height can oscillate between two anchors.
                BottomSheetDefaults.modalWindowInsets.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)
            },
        ) {
            PlayerDialogBars()
            BackHandler(enabled = page != OptionPage.Actions) { page = OptionPage.Actions }
            val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
            AnimatedContent(
                targetState = page,
                modifier = Modifier.fillMaxWidth().layout { measurable, constraints ->
                    val cap = (constraints.maxHeight - topClearance).coerceAtLeast(constraints.minHeight)
                    val child = measurable.measure(constraints.copy(maxHeight = cap))
                    layout(child.width, child.height) { child.placeRelative(0, 0) }
                }.clipToBounds(),
                contentAlignment = Alignment.BottomCenter,
                transitionSpec = {
                    if (reduced) (EnterTransition.None togetherWith ExitTransition.None).using(null)
                    else {
                        val direction = if ((targetState == OptionPage.Actions) xor rtl) -1 else 1
                        val resizingStory = targetState == OptionPage.Share || initialState == OptionPage.Share
                        val enter = fadeIn(tween(165, if (resizingStory) 70 else 35)) + scaleIn(tween(245), initialScale = 0.975f) +
                            slideInHorizontally(tween(245)) { direction * it / 16 }
                        val exit = fadeOut(tween(105)) + scaleOut(tween(140), targetScale = 0.985f) +
                            slideOutHorizontally(tween(140)) { -direction * it / 24 }
                        // The story measures once at its expanded size while the outer sheet grows.
                        val resize = if (initialState.usesMenuHeight && targetState.usesMenuHeight) null
                            else SizeTransform { _, _ -> tween(245) }
                        (enter togetherWith exit).using(resize)
                    }
                },
                label = "songOptionsPage",
            ) { target ->
                val pageSize = when (target) {
                    OptionPage.Actions -> Modifier.onSizeChanged { menuHeightPx = it.height }
                    OptionPage.Share -> Modifier.fillMaxHeight()
                    OptionPage.Playlist -> if (menuHeightPx > 0) {
                        Modifier.height(with(density) { menuHeightPx.toDp() })
                    } else Modifier.fillMaxHeight(0.8f)
                    else -> Modifier
                }
                Column(Modifier.fillMaxWidth().then(pageSize)) {
                    if (target == OptionPage.Playlist || target == OptionPage.Share) {
                        Box(
                            Modifier.align(Alignment.CenterHorizontally).padding(top = 12.dp)
                                .size(34.dp, 4.dp)
                                .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f), CircleShape)
                        )
                    } else if (target != OptionPage.Actions) {
                        val ink = MaterialTheme.colorScheme.primary
                        Row(
                            Modifier.padding(start = 10.dp, top = 6.dp).heightIn(min = 48.dp)
                                .optionPress(ink) { page = OptionPage.Actions }
                                .background(ink.copy(alpha = 0.08f)).padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, null, Modifier.size(18.dp), tint = ink)
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.stream_back), color = ink, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                    CompositionLocalProvider(LocalPlayerOptionPage provides true) {
                        when (target) {
                            OptionPage.Actions -> SongActions(
                                song, player, info, isFavoriteProvider, onFavoriteToggle, resolving,
                                onPage = { page = it },
                                onAlbum = {
                                    if (!resolving) {
                                        resolving = true
                                        scope.launch {
                                            val route = song.playerAlbumRoute(context)
                                            if (currentId != song.id) return@launch
                                            resolving = false
                                            if (page != OptionPage.Actions) return@launch
                                            if (route != null) finish { player.triggerAlbumNavigationFromPlayer(route) }
                                            else Toast.makeText(context, R.string.album_not_found, Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                },
                                onArtist = {
                                    if (choices.size > 1) page = OptionPage.Artists
                                    else openArtist(choices.firstOrNull())
                                },
                                onPlayNext = {
                                    finish {
                                        player.addSongNextToQueue(song)
                                        Toast.makeText(context, R.string.toast_playing_next, Toast.LENGTH_SHORT).show()
                                    }
                                },
                                onMix = { finish { player.startMixFromSong(song) } },
                            )
                            OptionPage.Artists -> Column(
                                Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(stringResource(R.string.artist_picker_title), style = MaterialTheme.typography.titleMedium,
                                    modifier = Modifier.padding(bottom = 8.dp))
                                choices.forEach { artist ->
                                    ActionRow(Icons.Rounded.Person, artist.name, navigate = true) { openArtist(artist) }
                                }
                            }
                            OptionPage.Share -> shareContent { finish() }
                            OptionPage.Playlist -> {
                                val playlist: PlaylistViewModel = hiltViewModel()
                                PlaylistBottomSheet(
                                    playlistUiState = playlist.uiState.collectAsStateWithLifecycle().value,
                                    songs = listOf(song), bottomBarHeight = 0.dp, playerViewModel = player,
                                    playlistViewModel = playlist, onDismiss = { finish() },
                                )
                            }
                            OptionPage.Timer -> Column(Modifier.verticalScroll(rememberScrollState())) {
                                TimerOptionsBottomSheet(
                                    onPlayCounter = player::playCounted,
                                    activeTimerValueDisplay = player.activeTimerValueDisplay.collectAsStateWithLifecycle().value,
                                    activeTimerDurationMinutes = player.activeTimerDurationMinutes.collectAsStateWithLifecycle().value,
                                    playCount = player.playCount.collectAsStateWithLifecycle().value,
                                    isEndOfTrackTimerActive = player.isEndOfTrackTimerActive.collectAsStateWithLifecycle().value,
                                    onDismiss = { finish() }, onCancelCountedPlay = player::cancelCountedPlay,
                                    onSetPredefinedTimer = { player.setSleepTimer(it) },
                                    onSetEndOfTrackTimer = { player.setEndOfTrackTimer(it) },
                                    onOpenCustomTimePicker = {}, onCancelTimer = { player.cancelSleepTimer() },
                                )
                            }
                            OptionPage.Clear -> Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp)) {
                                Text(stringResource(R.string.presentation_batch_e_clear_queue_dialog_message))
                                Spacer(Modifier.height(16.dp))
                                ActionRow(Icons.Rounded.DeleteForever, stringResource(R.string.player_clear_queue), danger = true) {
                                    finish { player.clearQueueExceptCurrent() }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
private fun SongActions(
    song: Song,
    player: PlayerViewModel,
    info: SongInfoBottomSheetViewModel,
    isFavoriteProvider: () -> Boolean,
    onFavoriteToggle: () -> Unit,
    resolving: Boolean,
    onPage: (OptionPage) -> Unit,
    onAlbum: () -> Unit,
    onArtist: () -> Unit,
    onPlayNext: () -> Unit,
    onMix: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val downloaded by info.isSongDownloaded.collectAsStateWithLifecycle()
    val downloading by info.isSongDownloading.collectAsStateWithLifecycle()
    val timer by player.activeTimerValueDisplay.collectAsStateWithLifecycle()
    val endOfTrack by player.isEndOfTrackTimerActive.collectAsStateWithLifecycle()
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.align(Alignment.CenterHorizontally).size(34.dp, 4.dp)
            .background(colors.onSurfaceVariant.copy(alpha = 0.45f), CircleShape))
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SmartImage(
                model = song.albumArtUriString, contentDescription = null, contentScale = ContentScale.Crop,
                isThumbnail = true, targetSize = SmartImageListTargetSize,
                modifier = Modifier.size(50.dp).clip(RoundedCornerShape(15.dp)),
            )
            Column(Modifier.weight(1f)) {
                Text(song.title, fontFamily = GoogleSansRounded, fontWeight = FontWeight.Bold, fontSize = 16.sp,
                    lineHeight = 20.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(song.displayArtist, fontFamily = GoogleSansRounded, fontSize = 13.sp, lineHeight = 17.sp,
                    color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Ratings(song, info, isFavoriteProvider, onFavoriteToggle)
        }
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            QuickAction(Icons.AutoMirrored.Filled.QueueMusic, R.string.player_play_next, onPlayNext)
            QuickAction(Icons.AutoMirrored.Rounded.PlaylistAdd, R.string.player_save_to_playlist) { onPage(OptionPage.Playlist) }
            QuickAction(Icons.Rounded.Timer, R.string.sleep_timer_ui_title) { onPage(OptionPage.Timer) }
            QuickAction(Icons.Rounded.Share, R.string.action_share) { onPage(OptionPage.Share) }
        }
        // Flat M3 Expressive "Start Mix from this" hero pill (no shadow, dark circle shuffle badge)
        val mixBg = colors.optionHero
        val mixBadgeBg = colors.onSurface
        val mixBadgeFg = colors.surface
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 60.dp)
                .optionPress(colors.primary, restingCorner = 30.dp, onClick = onMix)
                .background(mixBg)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(mixBadgeBg, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Shuffle,
                    contentDescription = null,
                    tint = mixBadgeFg,
                    modifier = Modifier.size(20.dp),
                )
            }
            Text(
                text = stringResource(R.string.player_start_mix_from_this),
                fontFamily = GoogleSansRounded,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                color = colors.onSurface,
                modifier = Modifier.weight(1f),
            )
        }
        val timerActive = timer != null || endOfTrack
        if (timerActive) {
            val timerLabel = timer ?: stringResource(R.string.sleep_timer_display_eot)
            ActionRow(
                icon = Icons.Rounded.Timer,
                label = stringResource(R.string.sleep_timer_ui_title),
                detail = timerLabel,
                active = true,
                navigate = true,
                topCorner = 24.dp,
                bottomCorner = 24.dp,
            ) { onPage(OptionPage.Timer) }
        }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            ActionRow(
                Icons.Rounded.Album,
                stringResource(R.string.player_go_to_album),
                busy = resolving,
                topCorner = 24.dp,
                bottomCorner = 24.dp,
                onClick = onAlbum,
            )
            ActionRow(
                Icons.Rounded.Person,
                stringResource(R.string.player_go_to_artist),
                topCorner = 24.dp,
                bottomCorner = 24.dp,
                onClick = onArtist,
            )
            ActionRow(
                if (downloaded) Icons.Rounded.CheckCircle else Icons.Rounded.Download,
                stringResource(when {
                    downloaded -> R.string.song_info_available_offline
                    downloading -> R.string.song_info_downloading
                    else -> R.string.song_info_download_for_offline
                }),
                busy = downloading,
                active = downloaded,
                enabled = !downloaded,
                topCorner = 24.dp,
                bottomCorner = 24.dp,
            ) { info.downloadYoutubeSong(song) }
            ActionRow(
                Icons.Rounded.DeleteOutline,
                stringResource(R.string.player_clear_queue),
                danger = false,
                topCorner = 24.dp,
                bottomCorner = 24.dp,
            ) { onPage(OptionPage.Clear) }
        }
    }
}

@Composable
private fun RowScope.QuickAction(icon: ImageVector, label: Int, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier.weight(1f).fillMaxHeight().heightIn(min = 76.dp)
            .optionPress(colors.onSurface, restingCorner = 20.dp, onClick = onClick)
            .background(colors.optionCard).padding(horizontal = 4.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
    ) {
        Icon(icon, null, Modifier.size(22.dp), tint = colors.onSurface)
        Text(
            stringResource(label),
            fontFamily = GoogleSansRounded,
            fontWeight = FontWeight.SemiBold,
            fontSize = 11.5.sp,
            lineHeight = 14.sp,
            textAlign = TextAlign.Center,
            maxLines = 2,
            color = colors.onSurface,
        )
    }
}

@Composable
private fun ActionRow(
    icon: ImageVector,
    label: String,
    navigate: Boolean = false,
    detail: String? = null,
    danger: Boolean = false,
    busy: Boolean = false,
    active: Boolean = false,
    enabled: Boolean = true,
    topCorner: androidx.compose.ui.unit.Dp? = null,
    bottomCorner: androidx.compose.ui.unit.Dp? = null,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val ink = when {
        danger -> colors.error
        active -> colors.onPrimaryContainer
        else -> colors.onSurface
    }
    val card = when {
        danger -> colors.errorContainer.copy(alpha = 0.72f)
        active -> colors.primaryContainer.copy(alpha = 0.65f)
        else -> colors.optionCard
    }
    val badge = when {
        danger -> colors.error.copy(alpha = 0.14f)
        active -> colors.primary.copy(alpha = 0.16f)
        else -> colors.optionHero
    }
    val baseCorner = 24.dp
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp)
            .optionPress(
                if (danger) colors.error else colors.primary,
                restingCorner = baseCorner,
                restingTopCorner = topCorner ?: baseCorner,
                restingBottomCorner = bottomCorner ?: baseCorner,
                active = active || busy,
                enabled = enabled && !busy,
                onClick = onClick
            )
            .background(card)
            .padding(start = 12.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(Modifier.size(36.dp).background(badge, CircleShape), contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(19.dp), tint = ink)
        }
        Column(Modifier.weight(1f)) {
            Text(label, fontFamily = GoogleSansRounded, fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp, lineHeight = 19.sp, color = if (danger) ink else colors.onSurface)
            if (detail != null) Text(detail, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
        if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
        else if (navigate) {
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, Modifier.size(20.dp), tint = colors.onSurfaceVariant)
        }
    }
}

@Composable
private fun Ratings(
    song: Song,
    songInfoViewModel: SongInfoBottomSheetViewModel,
    isFavoriteProvider: () -> Boolean,
    onFavoriteToggle: () -> Unit,
) {
    val context = LocalContext.current
    var isDisliked by remember(song.isDisliked) { mutableStateOf(song.isDisliked) }
    val isYouTubeSong = remember(song) {
        !song.youtubeId.isNullOrEmpty() ||
                song.contentUriString.startsWith("youtube://") ||
                song.id.startsWith("youtube_")
    }
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.optionHero,
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        modifier = Modifier.height(48.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 2.dp)
        ) {
            // Like Button
            RatingButton(active = isFavoriteProvider(), ink = MaterialTheme.colorScheme.primary,
                onClick = {
                    val targetState = !isFavoriteProvider()
                    onFavoriteToggle()
                    if (isYouTubeSong && songInfoViewModel.isLoggedIn()) {
                        songInfoViewModel.likeOnYouTube(song, targetState) { success ->
                            if (success && targetState) {
                                isDisliked = false
                            }
                        }
                    } else if (targetState && isDisliked) {
                        isDisliked = false
                    }
                },
            ) {
                Icon(
                    imageVector = if (isFavoriteProvider()) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = stringResource(R.string.ui_label_like),
                    tint = if (isFavoriteProvider()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(21.dp)
                )
            }
            Spacer(Modifier.width(2.dp))
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(22.dp)
                    .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.25f))
            )
            Spacer(Modifier.width(2.dp))
            // Dislike Button
            RatingButton(active = isDisliked, ink = MaterialTheme.colorScheme.error,
                onClick = {
                    val targetState = !isDisliked
                    if (isYouTubeSong && songInfoViewModel.isLoggedIn()) {
                        songInfoViewModel.dislikeOnYouTube(song, targetState) { success ->
                            if (success) {
                                isDisliked = targetState
                                if (targetState && isFavoriteProvider()) {
                                    onFavoriteToggle()
                                }
                                Toast.makeText(context, if (targetState) "Disliked on YouTube" else "Removed Dislike", Toast.LENGTH_SHORT).show()
                            }
                        }
                    } else {
                        isDisliked = targetState
                        if (targetState && isFavoriteProvider()) {
                            onFavoriteToggle()
                        }
                        Toast.makeText(context, if (targetState) "Marked as disliked" else "Removed dislike", Toast.LENGTH_SHORT).show()
                    }
                },
            ) {
                Icon(
                    imageVector = if (isDisliked) Icons.Rounded.ThumbDown else Icons.Rounded.ThumbDownOffAlt,
                    contentDescription = stringResource(R.string.ui_label_dislike),
                    tint = if (isDisliked) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun RatingButton(active: Boolean, ink: Color, onClick: () -> Unit, content: @Composable () -> Unit) {
    val background by animateColorAsState(
        ink.copy(alpha = if (active) 0.14f else 0f),
        animationSpec = tween(180),
        label = "ratingBackground",
    )
    Box(
        Modifier.size(44.dp).semantics { selected = active }
            .optionPress(ink, restingCorner = 22.dp, active = active, onClick = onClick)
            .background(background),
        contentAlignment = Alignment.Center,
    ) { content() }
}
