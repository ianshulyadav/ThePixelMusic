@file:OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class,
    ExperimentalLayoutApi::class
)

package com.unshoo.pixelmusic.presentation.components.player

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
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
import androidx.compose.ui.platform.LocalDensity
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
import com.unshoo.pixelmusic.ui.theme.defaultEffects
import com.unshoo.pixelmusic.ui.theme.fastEffects
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

// Let the sheet carry the album tint and separate light action cards with white.
private val ColorScheme.lightOptions: Boolean get() = surface.luminance() > 0.5f
private val ColorScheme.optionSheet: Color
    get() = if (lightOptions) lerp(surfaceContainer, primaryContainer, 0.30f) else surfaceContainerLow
private val ColorScheme.optionCard: Color
    get() = if (lightOptions) Color.White else surfaceContainerHighest

internal enum class OptionPage(val usesMenuHeight: Boolean = false) {
    Actions(true), Artists, Timer, Playlist, Share, Clear;

    val fillsSheet: Boolean get() = this == Playlist || this == Share
}

// Both Playlist and Share animate height cleanly once ModalBottomSheet's popup entry settles.
internal fun OptionPage.animateHeightTo(next: OptionPage): Boolean =
    this != next && !(this.fillsSheet && next.fillsSheet)

// Wait until ModalBottomSheet.show() finishes before resizing so the expanded anchor never jumps mid-popup.
internal fun OptionPage.visibleDuringEntry(entryComplete: Boolean): OptionPage =
    if (this.fillsSheet && !entryComplete) OptionPage.Actions else this

// Critically damped spatial scheme for PlayerOptionsSheet so ModalBottomSheet.show() stops cleanly
// without a trailing bounce tail that delays Share taps. Uses SpringSpec for Material 3 1.5 casts.
private class NoBounceSheetMotionScheme(private val delegate: MotionScheme) : MotionScheme {
    private val spatialSpring: SpringSpec<Any> = spring(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = 800f,
    )

    @Suppress("UNCHECKED_CAST")
    private fun <T> spatialSpec(): FiniteAnimationSpec<T> = spatialSpring as FiniteAnimationSpec<T>

    override fun <T> defaultSpatialSpec(): FiniteAnimationSpec<T> = spatialSpec()
    override fun <T> fastSpatialSpec(): FiniteAnimationSpec<T> = spatialSpec()
    override fun <T> slowSpatialSpec(): FiniteAnimationSpec<T> = spatialSpec()
    override fun <T> defaultEffectsSpec(): FiniteAnimationSpec<T> = delegate.defaultEffectsSpec()
    override fun <T> fastEffectsSpec(): FiniteAnimationSpec<T> = delegate.fastEffectsSpec()
    override fun <T> slowEffectsSpec(): FiniteAnimationSpec<T> = delegate.slowEffectsSpec()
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
    var page by remember { mutableStateOf(OptionPage.Actions) }
    // Expanding the content while ModalBottomSheet.show() is still running retargets
    // its spring. Keep the requested page for Back, but change height only after entry.
    // Latch once so dragging or dismissing Share cannot bring Actions back underneath.
    var entryComplete by remember(sheet) { mutableStateOf(false) }
    LaunchedEffect(sheet) {
        snapshotFlow {
            sheet.currentValue == SheetValue.Expanded &&
                sheet.targetValue == SheetValue.Expanded && !sheet.isAnimationRunning
        }.first { it }
        entryComplete = true
    }
    val openedSongId = remember { song.id }
    // Close the whole options/share sheet when the track changes while open.
    LaunchedEffect(song.id) {
        if (song.id != openedSongId) {
            onDismiss()
        }
    }
    val density = LocalDensity.current
    val handleClearance = with(density) { 20.dp.roundToPx() }
    val topClearance = maxOf(
        WindowInsets.statusBarsIgnoringVisibility.getTop(density),
        WindowInsets.displayCutout.getTop(density),
    ) + handleClearance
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

    val baseMotionScheme = MaterialTheme.motionScheme
    val sheetMotionScheme = remember(baseMotionScheme, reduced) {
        if (reduced) baseMotionScheme else NoBounceSheetMotionScheme(baseMotionScheme)
    }

    MaterialTheme(
        colorScheme = LocalMaterialTheme.current,
        motionScheme = sheetMotionScheme,
    ) {
        ModalBottomSheet(
            sheetState = sheet,
            onDismissRequest = onDismiss,
            properties = ModalBottomSheetProperties(shouldDismissOnBackPress = page == OptionPage.Actions),
            containerColor = MaterialTheme.colorScheme.optionSheet,
            contentColor = MaterialTheme.colorScheme.onSurface,
            shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp),
            dragHandle = null,
            contentWindowInsets = {
                // The modal consumes top insets according to its animated offset. Feeding
                // the remainder back into its height can oscillate between two anchors.
                BottomSheetDefaults.modalWindowInsets.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)
            },
        ) {
            PlayerDialogBars()
            BackHandler(enabled = page != OptionPage.Actions) { page = OptionPage.Actions }
            // Keep one drag handle pinned above the morphing page content so it rides the sheet edge smoothly.
            Box(
                Modifier.align(Alignment.CenterHorizontally).padding(top = 12.dp, bottom = 4.dp)
                    .size(34.dp, 4.dp)
                    .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f), CircleShape)
            )
            val motionScheme = MaterialTheme.motionScheme
            AnimatedContent(
                targetState = page.visibleDuringEntry(entryComplete),
                modifier = Modifier.fillMaxWidth().layout { measurable, constraints ->
                    val cap = (constraints.maxHeight - topClearance).coerceAtLeast(constraints.minHeight)
                    val child = measurable.measure(constraints.copy(maxHeight = cap))
                    layout(child.width, child.height) { child.placeRelative(0, 0) }
                }.clipToBounds(),
                contentAlignment = Alignment.BottomCenter,
                transitionSpec = {
                    if (reduced) (EnterTransition.None togetherWith ExitTransition.None).using(null)
                    else {
                        val enter = fadeIn(motionScheme.defaultEffects())
                        val exit = fadeOut(motionScheme.fastEffects())
                        val resize = if (initialState.animateHeightTo(targetState)) {
                            SizeTransform(clip = true) { _, _ ->
                                spring(
                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                    stiffness = Spring.StiffnessMediumLow,
                                )
                            }
                        } else null
                        (enter togetherWith exit).using(resize)
                    }
                },
                label = "songOptionsPage",
            ) { target ->
                val pageSize = if (target.fillsSheet) Modifier.fillMaxHeight() else Modifier
                Column(Modifier.fillMaxWidth().then(pageSize)) {
                    if (!target.fillsSheet && target != OptionPage.Actions) {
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
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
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
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            QuickAction(Icons.AutoMirrored.Filled.QueueMusic, R.string.player_play_next, onPlayNext)
            QuickAction(Icons.AutoMirrored.Rounded.PlaylistAdd, R.string.player_save_to_playlist) { onPage(OptionPage.Playlist) }
            QuickAction(Icons.Rounded.Share, R.string.action_share) { onPage(OptionPage.Share) }
        }
        PlayerMixPill(stringResource(R.string.player_start_mix_from_this), Icons.Rounded.Shuffle, onMix)
        val timerIsPill = timer != null || endOfTrack
        val downloadIsPill = downloaded || downloading
        Column(Modifier.clip(RoundedCornerShape(22.dp)), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            ActionRow(Icons.Rounded.Album, stringResource(R.string.player_go_to_album),
                navigate = true, busy = resolving, onClick = onAlbum)
            ActionRow(Icons.Rounded.Person, stringResource(R.string.player_go_to_artist),
                navigate = true, bottomCorner = if (timerIsPill) 22.dp else 6.dp, onClick = onArtist)
            ActionRow(Icons.Rounded.Timer, stringResource(R.string.sleep_timer_ui_title), navigate = true,
                active = timerIsPill,
                detail = timer ?: if (endOfTrack) stringResource(R.string.sleep_timer_display_eot) else null,
                bottomCorner = if (downloadIsPill) 22.dp else 6.dp,
            ) { onPage(OptionPage.Timer) }
            ActionRow(
                if (downloaded) Icons.Rounded.CheckCircle else Icons.Rounded.Download,
                stringResource(when {
                    downloaded -> R.string.song_info_available_offline
                    downloading -> R.string.song_info_downloading
                    else -> R.string.song_info_download_for_offline
                }),
                busy = downloading, active = downloaded, enabled = !downloaded,
                topCorner = if (timerIsPill) 22.dp else 6.dp,
            ) { info.downloadYoutubeSong(song) }
        }
        ActionRow(Icons.Rounded.DeleteForever, stringResource(R.string.player_clear_queue), danger = true) {
            onPage(OptionPage.Clear)
        }
    }
}

@Composable
private fun RowScope.QuickAction(icon: ImageVector, label: Int, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier.weight(1f).fillMaxHeight().heightIn(min = 68.dp)
            .optionPress(colors.primary, restingCorner = 19.dp, onClick = onClick)
            .background(colors.optionCard).padding(horizontal = 4.dp, vertical = 9.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
    ) {
        Icon(icon, null, Modifier.size(21.dp), tint = colors.primary)
        Text(stringResource(label), fontFamily = GoogleSansRounded, fontWeight = FontWeight.SemiBold,
            fontSize = 12.sp, lineHeight = 15.sp, textAlign = TextAlign.Center, color = colors.onSurface)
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
        colors.lightOptions -> colors.onPrimaryContainer
        else -> colors.primary
    }
    val card = when {
        danger -> colors.error.copy(alpha = 0.09f)
        colors.lightOptions -> Color.White
        else -> colors.surfaceContainerHigh
    }
    val badge = if (colors.lightOptions && !danger) colors.primaryContainer else ink.copy(alpha = 0.11f)
    val baseCorner = if (danger) null else 6.dp
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp)
            .optionPress(
                ink,
                restingCorner = baseCorner,
                restingTopCorner = topCorner ?: baseCorner,
                restingBottomCorner = bottomCorner ?: baseCorner,
                active = active || busy,
                enabled = enabled && !busy,
                onClick = onClick
            )
            .background(card)
            .padding(start = 10.dp, end = 14.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(34.dp).background(badge, CircleShape), contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(18.dp), tint = ink)
        }
        Column(Modifier.weight(1f)) {
            Text(label, fontFamily = GoogleSansRounded, fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp, lineHeight = 18.sp, color = if (danger) ink else colors.onSurface)
            if (detail != null) Text(detail, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
        if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
        else if (navigate) {
            val arrow = if (colors.lightOptions) Modifier.size(26.dp).background(colors.optionSheet, CircleShape)
                .padding(4.dp) else Modifier.size(20.dp)
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, arrow, tint = colors.onSurfaceVariant)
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
        color = MaterialTheme.colorScheme.optionCard,
        contentColor = MaterialTheme.colorScheme.onSurface,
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
