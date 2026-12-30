@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)

package com.unshoo.pixelmusic.presentation.screens.wrapped

import kotlin.math.roundToInt
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.unshoo.pixelmusic.R
import com.unshoo.pixelmusic.data.model.Song
import com.unshoo.pixelmusic.presentation.components.SmartImage
import com.unshoo.pixelmusic.presentation.viewmodel.PlayerViewModel
import com.unshoo.pixelmusic.presentation.viewmodel.WrappedAlbum
import com.unshoo.pixelmusic.presentation.viewmodel.WrappedData
import com.unshoo.pixelmusic.presentation.viewmodel.WrappedSlide
import com.unshoo.pixelmusic.presentation.viewmodel.WrappedUiState
import com.unshoo.pixelmusic.presentation.viewmodel.WrappedViewModel
import com.unshoo.pixelmusic.ui.theme.GoogleSansRounded
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.text.NumberFormat
import java.time.format.TextStyle as JavaTextStyle
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

private const val SLIDE_DURATION_SECONDS = 7f
private const val TAG = "PixelWrapped"

/** A bouncy spring used for the expressive entrances. */
private fun <T> bouncy() = spring<T>(dampingRatio = 0.55f, stiffness = Spring.StiffnessLow)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun WrappedScreen(
    navController: NavController,
    playerViewModel: PlayerViewModel,
    viewModel: WrappedViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val prefs by viewModel.settings.collectAsStateWithLifecycle()
    val colors = MaterialTheme.colorScheme

    // Wrapped has its own player. The app's player keeps its song and queue; it is only paused
    // while Wrapped is open (so two songs never play at once) and resumed when Wrapped closes.
    var handedToMainPlayer by remember { mutableStateOf(false) }
    DisposableEffect(Unit) {
        val mainWasPlaying = playerViewModel.stablePlayerState.value.isPlaying
        if (mainWasPlaying) playerViewModel.playPause()
        Log.d(TAG, "opened, main player was playing=$mainWasPlaying")
        onDispose {
            val playingNow = playerViewModel.stablePlayerState.value.isPlaying
            Log.d(TAG, "closed, resume=${mainWasPlaying && !handedToMainPlayer && !playingNow}")
            if (mainWasPlaying && !handedToMainPlayer && !playingNow) playerViewModel.playPause()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.surfaceContainerLowest),
    ) {
        when (val s = state) {
            WrappedUiState.Loading -> CenterMessage {
                LoadingIndicator(modifier = Modifier.size(72.dp))
                Spacer(Modifier.height(16.dp))
                Text(
                    stringResource(R.string.wrapped_loading),
                    style = MaterialTheme.typography.titleMedium.copy(fontFamily = GoogleSansRounded),
                    color = colors.onSurface,
                )
            }

            WrappedUiState.Empty -> CenterMessage {
                ExpressiveBadgeShape(icon = Icons.Rounded.GraphicEq, size = 120.dp)
                Spacer(Modifier.height(24.dp))
                Text(
                    stringResource(R.string.wrapped_empty_title),
                    style = MaterialTheme.typography.headlineSmall.copy(fontFamily = GoogleSansRounded),
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(R.string.wrapped_empty_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(24.dp))
                Button(onClick = { navController.popBackStack() }, shapes = ButtonDefaults.shapes()) {
                    Text(stringResource(R.string.wrapped_close))
                }
            }

            is WrappedUiState.Error -> CenterMessage {
                Text(
                    stringResource(R.string.wrapped_error_title),
                    style = MaterialTheme.typography.headlineSmall.copy(fontFamily = GoogleSansRounded),
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(8.dp))
                Text(s.message, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                Spacer(Modifier.height(24.dp))
                Button(onClick = viewModel::retry, shapes = ButtonDefaults.shapes()) {
                    Text(stringResource(R.string.wrapped_retry))
                }
            }

            is WrappedUiState.Ready -> {
                val scheme = if (prefs.artwork) {
                    com.unshoo.pixelmusic.presentation.screens.rememberListenedColors(s.data.topSongs.firstOrNull()?.artUri)
                } else colors
                MaterialTheme(colorScheme = scheme) {
                    WrappedStory(
                        data = s.data,
                        preferences = prefs,
                        viewModel = viewModel,
                        playerViewModel = playerViewModel,
                        onClose = { navController.popBackStack() },
                        onHandToMainPlayer = { handedToMainPlayer = true }
                    )
                }
            }
        }

        if (state !is WrappedUiState.Ready) {
            IconButton(
                onClick = { navController.popBackStack() },
                modifier = Modifier
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(8.dp)
                    .align(Alignment.TopEnd),
            ) {
                Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.wrapped_close))
            }
        }
    }
}

@Composable
private fun CenterMessage(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
        content = content,
    )
}

// ------------------------------------------------------------------ palette

@Immutable
internal data class SlidePalette(
    val background: Color,
    val content: Color,
    val accent: Color,
    val onAccent: Color,
)

@Composable
internal fun paletteFor(slide: WrappedSlide): SlidePalette {
    val c = MaterialTheme.colorScheme
    return when (slide) {
        WrappedSlide.INTRO -> SlidePalette(c.primaryContainer, c.onPrimaryContainer, c.primary, c.onPrimary)
        WrappedSlide.MINUTES -> SlidePalette(c.tertiaryContainer, c.onTertiaryContainer, c.tertiary, c.onTertiary)
        WrappedSlide.TOP_SONG, WrappedSlide.REPEAT, WrappedSlide.TOP_SONGS -> SlidePalette(c.secondaryContainer, c.onSecondaryContainer, c.secondary, c.onSecondary)
        WrappedSlide.TOP_ARTIST -> SlidePalette(c.primary, c.onPrimary, c.onPrimary, c.primary)
        WrappedSlide.TOP_ALBUMS -> SlidePalette(c.tertiary, c.onTertiary, c.onTertiary, c.tertiary)
        WrappedSlide.GENRES -> SlidePalette(c.surfaceContainerHighest, c.onSurface, c.primary, c.onPrimary)
        WrappedSlide.CLOCK -> SlidePalette(c.inverseSurface, c.inverseOnSurface, c.inversePrimary, c.inverseSurface)
        WrappedSlide.DISCOVERY, WrappedSlide.HABITS -> SlidePalette(c.secondary, c.onSecondary, c.onSecondary, c.secondary)
        WrappedSlide.PERSONALITY -> SlidePalette(c.primaryContainer, c.onPrimaryContainer, c.primary, c.onPrimary)
        WrappedSlide.SUMMARY -> SlidePalette(c.surfaceContainerLow, c.onSurface, c.inverseSurface, c.inverseOnSurface)
    }
}

@Composable
private fun slideLabel(slide: WrappedSlide): String = stringResource(slideLabelId(slide))

internal fun slideLabelId(slide: WrappedSlide): Int =
    when (slide) {
        WrappedSlide.INTRO -> R.string.wrapped_label_intro
        WrappedSlide.MINUTES -> R.string.wrapped_label_minutes
        WrappedSlide.TOP_SONG -> R.string.wrapped_top_song_option
        WrappedSlide.DISCOVERY -> R.string.wrapped_discovery
        WrappedSlide.REPEAT -> R.string.wrapped_repeat
        WrappedSlide.TOP_SONGS -> R.string.wrapped_label_top_songs
        WrappedSlide.TOP_ARTIST -> R.string.wrapped_artists_option
        WrappedSlide.TOP_ALBUMS -> R.string.wrapped_label_top_albums
        WrappedSlide.GENRES -> R.string.wrapped_label_genres
        WrappedSlide.CLOCK -> R.string.wrapped_label_clock
        WrappedSlide.HABITS -> R.string.wrapped_label_habits
        WrappedSlide.PERSONALITY -> R.string.wrapped_label_personality
        WrappedSlide.SUMMARY -> R.string.wrapped_label_summary
    }

// ------------------------------------------------------------------ story host

@Composable
private fun WrappedStory(
    preferences: com.unshoo.pixelmusic.data.preferences.WrappedPreferences,
    data: WrappedData,
    viewModel: WrappedViewModel,
    playerViewModel: PlayerViewModel,
    onClose: () -> Unit,
    onHandToMainPlayer: () -> Unit,
) {
    val slides = remember(data, preferences.hidden) { data.slides.filter { it.name !in preferences.hidden } }
    var index by rememberSaveable { mutableIntStateOf(0) }
    var holding by remember { mutableStateOf(false) }
    var shareStyles by rememberSaveable(data.period) { mutableStateOf(IntArray(WrappedCardType.entries.size)) }
    var shareOpen by rememberSaveable { mutableStateOf(false) }
    var soundOn by rememberSaveable(preferences.music) { mutableStateOf(preferences.music) }
    var replayToken by remember { mutableIntStateOf(0) }
    val slide = slides[index.coerceIn(0, slides.lastIndex)]

    // Wrapped's music plays in its own player: the app's player, queue and mini player keep
    // their song. Whatever was playing is paused while Wrapped is open and resumed afterwards.
    val wrappedPlayer = rememberWrappedAudioPlayer()
    val currentSongId = wrappedPlayer.currentSong?.id
    var picked by remember { mutableStateOf<List<Song>?>(null) }
    val shareVisibility = remember { MutableTransitionState(false) }
    shareVisibility.targetState = shareOpen
    val sharing = shareOpen || shareVisibility.currentState || !shareVisibility.isIdle
    val audioScope = rememberCoroutineScope()

    BackHandler(enabled = shareOpen) { shareOpen = false }

    // ---- auto-advancing progress
    var progress by remember(index, replayToken) { mutableFloatStateOf(0f) }
    val paused = holding || sharing || !preferences.advance
    LaunchedEffect(index, paused, replayToken) {
        if (paused || index == slides.lastIndex) {
            if (index == slides.lastIndex) progress = 1f
            return@LaunchedEffect
        }
        var last = withFrameNanosCompat()
        while (progress < 1f) {
            val now = withFrameNanosCompat()
            progress = (progress + (now - last) / 1_000_000_000f / SLIDE_DURATION_SECONDS).coerceAtMost(1f)
            last = now
        }
        if (index < slides.lastIndex) index++
    }

    fun goTo(target: Int) {
        index = target.coerceIn(0, slides.lastIndex)
    }

    // ---- haptics: a light tick on every new slide, a stronger one when the recap is reached
    val haptics = LocalHapticFeedback.current
    var firstSlide by remember { mutableStateOf(true) }
    LaunchedEffect(index) {
        if (firstSlide) {
            firstSlide = false
            return@LaunchedEffect
        }
        haptics.performHapticFeedback(
            if (slide == WrappedSlide.SUMMARY) HapticFeedbackType.LongPress else HapticFeedbackType.SegmentFrequentTick,
        )
    }

    // ---- soundtrack: each slide plays its own song, unless you tapped one to play
    LaunchedEffect(slide) { picked = null }
    // Sharing removes the playback effect entirely, including while returning from Android's chooser.
    if (soundOn && !sharing) {
        LifecycleStartEffect(wrappedPlayer, picked, slide) {
            val playback = audioScope.launch {
                wrappedPlayer.play(picked ?: viewModel.soundtrackFor(slide))
                slides.getOrNull(index + 1)?.let { wrappedPlayer.prefetch(viewModel.soundtrackFor(it)) }
            }
            onStopOrDispose {
                playback.cancel()
                wrappedPlayer.pause()
            }
        }
    }

    fun playInWrapped(songs: List<Song>) {
        if (songs.isEmpty()) return
        picked = songs
        soundOn = true
    }

    val palette = paletteFor(slide)
    val background by animateColorAsState(palette.background, tween(600), label = "wrappedBg")
    val content by animateColorAsState(palette.content, tween(600), label = "wrappedFg")

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(background)
            .pointerInput(slides.size) {
                detectTapGestures(
                    onPress = {
                        holding = true
                        // A firm buzz once a press turns into a hold, so you feel the story pause.
                        if (withTimeoutOrNull(HOLD_HAPTIC_MS) { tryAwaitRelease() } == null) {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            tryAwaitRelease()
                        }
                        holding = false
                    },
                    onTap = { offset ->
                        val back = offset.x < size.width * 0.3f
                        if (back) goTo(index - 1) else goTo(index + 1)
                    },
                )
            },
    ) {
        FloatingShapesBackdrop(color = content, seed = index)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing),
        ) {
            StoryTopBar(
                count = slides.size,
                index = index,
                progress = progress,
                label = slideLabel(slide),
                color = content,
                soundOn = soundOn,
                onToggleSound = {
                    soundOn = !soundOn
                },
                onShare = { shareOpen = true },
                onClose = onClose,
            )

            AnimatedContent(
                targetState = slide,
                transitionSpec = {
                    (fadeIn(tween(350)) + scaleIn(initialScale = 0.92f, animationSpec = bouncy()))
                        .togetherWith(fadeOut(tween(200)) + scaleOut(targetScale = 1.04f, animationSpec = tween(200)))
                },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                label = "wrappedSlide",
            ) { target ->
                val p = paletteFor(target)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 24.dp),
                ) {
                    when (target) {
                        WrappedSlide.INTRO -> IntroSlide(data, p)
                        WrappedSlide.TOP_SONG, WrappedSlide.REPEAT, WrappedSlide.DISCOVERY -> {
                            val song = data.topSongs.firstOrNull()
                            Column(Modifier.align(Alignment.Center).fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(16.dp)) {
                                Kicker(slideLabel(target), p, Modifier.enter(0))
                                if (target == WrappedSlide.DISCOVERY) {
                                    SlideTitle(stringResource(R.string.wrapped_discovered, data.discoveries), p.content, Modifier.enter(80), true)
                                    TimelineBars(data, p, Modifier.enter(140))
                                } else if (song != null) {
                                    SmartImage(model = song.artUri, contentDescription = song.title,
                                        shape = RoundedCornerShape(32.dp), modifier = Modifier.fillMaxWidth().aspectRatio(1f).enter(70))
                                    SlideTitle(song.title, p.content, Modifier.enter(120), true)
                                    Text(song.artist, color = p.content, style = MaterialTheme.typography.titleLarge)
                                    val detail = if (target == WrappedSlide.REPEAT) {
                                        stringResource(R.string.wrapped_repeat_days, data.repeatDays)
                                    } else com.unshoo.pixelmusic.presentation.components.playCountLabel(song.plays)
                                    InfoChip(detail, p)
                                }
                            }
                        }
                        WrappedSlide.MINUTES -> MinutesSlide(data, p)
                        WrappedSlide.TOP_SONGS -> TopSongsSlide(data, p, currentSongId) { id ->
                            viewModel.playableById(id)?.let { playInWrapped(listOf(it)) }
                        }
                        WrappedSlide.TOP_ARTIST -> TopArtistSlide(data, p, currentSongId, viewModel) { artist ->
                            playInWrapped(viewModel.artistQueue(artist))
                        }
                        WrappedSlide.TOP_ALBUMS -> TopAlbumsSlide(data, p) { album ->
                            playInWrapped(viewModel.albumQueue(album.name, album.artUri))
                        }
                        WrappedSlide.GENRES -> GenresSlide(data, p)
                        WrappedSlide.CLOCK -> ClockSlide(data, p)
                        WrappedSlide.HABITS -> HabitsSlide(data, p)
                        WrappedSlide.PERSONALITY -> PersonalitySlide(data, p)
                        WrappedSlide.SUMMARY -> SummarySlide(
                            data = data,
                            palette = p,
                            viewModel = viewModel,
                            onReplay = {
                                picked = null
                                replayToken++
                                goTo(0)
                            },
                            onShare = { shareOpen = true },
                            onPlayTop = {
                                // An explicit "Play all": this one goes to the app's real player.
                                val queue = viewModel.topSongsQueue()
                                if (queue.isNotEmpty()) {
                                    onHandToMainPlayer()
                                    soundOn = false
                                    playerViewModel.playSongs(queue, queue.first(), queueName = WRAPPED_QUEUE_NAME)
                                }
                            },
                        )
                    }
                }
            }

            if (soundOn && slide != WrappedSlide.SUMMARY && wrappedPlayer.currentSong != null) {
                NowPlayingPill(wrappedPlayer.currentSong, wrappedPlayer.isPlaying, content)
            }
        }

        AnimatedVisibility(
            visibleState = shareVisibility,
            enter = fadeIn() + slideInVertically { it / 6 },
            exit = fadeOut() + slideOutVertically { it / 6 },
        ) {
            WrappedShareOverlay(
                data = data,
                initialCard = cardForSlide(slide),
                styles = shareStyles,
                onStylesChange = { shareStyles = it },
                onDismiss = { shareOpen = false },
            )
        }
    }
}

internal const val WRAPPED_QUEUE_NAME = "Pixel Wrapped"

private suspend fun withFrameNanosCompat(): Long = androidx.compose.runtime.withFrameNanos { it }

// ------------------------------------------------------------------ chrome

@Composable
private fun StoryTopBar(
    count: Int,
    index: Int,
    progress: Float,
    label: String,
    color: Color,
    soundOn: Boolean,
    onToggleSound: () -> Unit,
    onShare: () -> Unit,
    onClose: () -> Unit,
) {
    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            repeat(count) { i ->
                val fill = when {
                    i < index -> 1f
                    i == index -> progress
                    else -> 0f
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(color.copy(alpha = 0.22f)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(fill)
                            .clip(CircleShape)
                            .background(color),
                    )
                }
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                color = color,
                style = MaterialTheme.typography.labelLarge.copy(fontFamily = GoogleSansRounded),
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 4.dp),
            )
            val iconColors = IconButtonDefaults.iconButtonColors(contentColor = color)
            IconButton(onClick = onToggleSound, colors = iconColors) {
                Icon(
                    if (soundOn) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff,
                    contentDescription = stringResource(if (soundOn) R.string.wrapped_sound_off else R.string.wrapped_sound_on),
                )
            }
            IconButton(onClick = onShare, colors = iconColors) {
                Icon(Icons.Rounded.Share, contentDescription = stringResource(R.string.wrapped_share))
            }
            IconButton(onClick = onClose, colors = iconColors) {
                Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.wrapped_close))
            }
        }
    }
}

@Composable
private fun NowPlayingPill(song: Song?, isPlaying: Boolean, color: Color) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(
            targetState = song,
            transitionSpec = { (fadeIn() + slideInVertically { it }).togetherWith(fadeOut() + slideOutVertically { -it }) },
            contentKey = { it?.id },
            label = "nowPlaying",
        ) { current ->
            if (current != null) {
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(color.copy(alpha = 0.12f))
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    EqualizerBars(color = color, animate = isPlaying)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = stringResource(R.string.wrapped_now_playing, "${current.title} · ${current.displayArtist}"),
                        color = color,
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.width(240.dp),
                    )
                }
            } else {
                Spacer(Modifier.height(1.dp))
            }
        }
    }
}

@Composable
internal fun EqualizerBars(color: Color, animate: Boolean, height: Dp = 14.dp) {
    val transition = rememberInfiniteTransition(label = "eq")
    val phases = listOf(0, 180, 90).map { offset ->
        transition.animateFloat(
            initialValue = 0.25f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                tween(520, delayMillis = offset, easing = FastOutSlowInEasing),
                RepeatMode.Reverse,
            ),
            label = "eqBar",
        )
    }
    Row(
        modifier = Modifier.height(height),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        phases.forEach { phase ->
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .fillMaxHeight(if (animate) phase.value else 0.3f)
                    .clip(CircleShape)
                    .background(color),
            )
        }
    }
}

/** Big, slowly turning Material shapes behind every slide. */
@Composable
private fun FloatingShapesBackdrop(color: Color, seed: Int) {
    val transition = rememberInfiniteTransition(label = "backdrop")
    val spin by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(40_000, easing = LinearEasing)),
        label = "spin",
    )
    val shapes = remember {
        listOf(
            MaterialShapes.Cookie9Sided, MaterialShapes.SoftBurst, MaterialShapes.Flower,
            MaterialShapes.Clover8Leaf, MaterialShapes.Sunny, MaterialShapes.Cookie12Sided,
        )
    }
    val first = shapes[seed % shapes.size].toShape()
    val second = shapes[(seed + 3) % shapes.size].toShape()
    Box(Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .size(340.dp)
                .align(Alignment.BottomEnd)
                .offset(x = 120.dp, y = 90.dp)
                .graphicsLayer { rotationZ = spin }
                .clip(first)
                .background(color.copy(alpha = 0.07f)),
        )
        Box(
            modifier = Modifier
                .size(220.dp)
                .align(Alignment.TopStart)
                .offset(x = (-90).dp, y = 140.dp)
                .graphicsLayer { rotationZ = -spin * 1.5f }
                .clip(second)
                .background(color.copy(alpha = 0.05f)),
        )
    }
}

// ------------------------------------------------------------------ building blocks

/** Staggered, springy entrance for slide elements. */
@Composable
private fun Modifier.enter(delayMillis: Int): Modifier {
    val anim = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(delayMillis.toLong())
        anim.animateTo(1f, bouncy())
    }
    return graphicsLayer {
        alpha = anim.value.coerceIn(0f, 1f)
        translationY = (1f - anim.value) * 60.dp.toPx()
        val s = 0.9f + 0.1f * anim.value
        scaleX = s
        scaleY = s
    }
}

@Composable
private fun Kicker(text: String, palette: SlidePalette, modifier: Modifier = Modifier) {
    Text(
        text = text,
        color = palette.onAccent,
        style = MaterialTheme.typography.labelLarge.copy(fontFamily = GoogleSansRounded),
        fontWeight = FontWeight.SemiBold,
        modifier = modifier
            .clip(CircleShape)
            .background(palette.accent)
            .padding(horizontal = 14.dp, vertical = 6.dp),
    )
}

@Composable
private fun SlideTitle(text: String, color: Color, modifier: Modifier = Modifier, center: Boolean = false) {
    Text(
        text = text,
        color = color,
        style = MaterialTheme.typography.displaySmall.copy(
            fontFamily = GoogleSansRounded,
            fontWeight = FontWeight.ExtraBold,
            lineHeight = 1.05.em,
        ),
        textAlign = if (center) TextAlign.Center else TextAlign.Start,
        modifier = modifier,
    )
}

@Composable
private fun InfoChip(text: String, palette: SlidePalette, icon: androidx.compose.ui.graphics.vector.ImageVector? = null) {
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(palette.content.copy(alpha = 0.12f))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, null, tint = palette.content, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(text, color = palette.content, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun ExpressiveBadgeShape(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    size: Dp,
    container: Color = MaterialTheme.colorScheme.primaryContainer,
    contentColor: Color = MaterialTheme.colorScheme.onPrimaryContainer,
) {
    val transition = rememberInfiniteTransition(label = "badge")
    val spin by transition.animateFloat(0f, 360f, infiniteRepeatable(tween(14_000, easing = LinearEasing)), label = "s")
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { rotationZ = spin }
                .clip(MaterialShapes.Cookie9Sided.toShape())
                .background(container),
        )
        Icon(icon, null, tint = contentColor, modifier = Modifier.size(size * 0.4f))
    }
}

internal fun formatNumber(value: Long): String = NumberFormat.getIntegerInstance().format(value)

@Composable
private fun CountUpText(
    target: Long,
    color: Color,
    fontSize: androidx.compose.ui.unit.TextUnit,
    modifier: Modifier = Modifier,
) {
    val anim = remember { Animatable(0f) }
    val context = LocalContext.current
    DisposableEffect(target) {
        // Feel the minutes add up: a buzz that rises from faint to strong with the count.
        val stop = playRisingHaptic(context, COUNT_UP_MS.toLong())
        onDispose { stop() }
    }
    LaunchedEffect(target) { anim.animateTo(target.toFloat(), tween(COUNT_UP_MS, easing = FastOutSlowInEasing)) }
    Text(
        text = formatNumber(anim.value.toLong()),
        color = color,
        fontSize = fontSize,
        fontFamily = GoogleSansRounded,
        fontWeight = FontWeight.Black,
        letterSpacing = (-0.04).em,
        lineHeight = fontSize,
        maxLines = 1,
        modifier = modifier,
    )
}

// ------------------------------------------------------------------ slides

@Composable
private fun BoxScope.IntroSlide(data: WrappedData, palette: SlidePalette) {
    val transition = rememberInfiniteTransition(label = "intro")
    val spin by transition.animateFloat(0f, 360f, infiniteRepeatable(tween(18_000, easing = LinearEasing)), label = "s")
    val pulse by transition.animateFloat(0.96f, 1.04f, infiniteRepeatable(tween(1400), RepeatMode.Reverse), label = "p")
    Column(
        modifier = Modifier.align(Alignment.Center),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            modifier = Modifier
                .enter(0)
                .clip(CircleShape)
                .background(palette.accent)
                .padding(start = 6.dp, end = 14.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painterResource(R.drawable.ic_pixelmusic_logo_monochrome),
                contentDescription = null,
                tint = palette.onAccent,
                modifier = Modifier.size(28.dp),
            )
            Text(
                stringResource(R.string.wrapped_brand),
                color = palette.onAccent,
                style = MaterialTheme.typography.labelLarge.copy(fontFamily = GoogleSansRounded),
                fontWeight = FontWeight.Bold,
            )
        }
        Spacer(Modifier.height(32.dp))
        Box(
            modifier = Modifier
                .enter(150)
                .size(280.dp)
                .graphicsLayer { scaleX = pulse; scaleY = pulse },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { rotationZ = spin }
                    .clip(MaterialShapes.Cookie12Sided.toShape())
                    .background(palette.accent),
            )
            Column(Modifier.fillMaxWidth(0.78f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(data.period.headline(), color = palette.onAccent,
                    fontFamily = WideDisplayFamily, fontWeight = FontWeight.Black, maxLines = 1,
                    autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(24.sp, 62.sp))
                if (data.period.monthly) {
                    Text(data.period.start.year.toString(), color = palette.accent,
                        modifier = Modifier.background(palette.onAccent, CircleShape).padding(16.dp, 4.dp),
                        style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                }
            }
        }
        Spacer(Modifier.height(32.dp))
        SlideTitle(
            text = stringResource(
                R.string.wrapped_intro_line,
                data.period.label,
            ),
            color = palette.content,
            center = true,
            modifier = Modifier.enter(350),
        )
        Spacer(Modifier.height(16.dp))
        Text(
            stringResource(R.string.wrapped_intro_hint),
            color = palette.content.copy(alpha = 0.7f),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.enter(550),
        )
    }
}

@Composable
private fun BoxScope.MinutesSlide(data: WrappedData, palette: SlidePalette) {
    val days = data.totalMinutes / 1440f
    val perDay = (data.totalMinutes / data.daysInRange.coerceAtLeast(1)).toInt()
    Column(
        modifier = Modifier
            .align(Alignment.CenterStart)
            .fillMaxWidth(),
    ) {
        Kicker(stringResource(if (data.period.monthly) R.string.wrapped_month_minutes_kicker else R.string.wrapped_minutes_kicker), palette, Modifier.enter(0))
        Spacer(Modifier.height(16.dp))
        CountUpText(data.totalMinutes, palette.content, 92.sp, Modifier.enter(100))
        Text(
            stringResource(R.string.wrapped_minutes_unit),
            color = palette.content,
            style = MaterialTheme.typography.headlineMedium.copy(fontFamily = GoogleSansRounded),
            fontWeight = FontWeight.Bold,
            modifier = Modifier.enter(200),
        )
        Spacer(Modifier.height(20.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.enter(320),
        ) {
            InfoChip(stringResource(R.string.wrapped_minutes_days, String.format(Locale.getDefault(), "%.1f", days)), palette)
            InfoChip(stringResource(R.string.wrapped_minutes_per_day, perDay), palette)
            data.peakTimelineLabel?.let { InfoChip(stringResource(R.string.wrapped_minutes_peak, it), palette) }
        }
        Spacer(Modifier.height(36.dp))
        TimelineBars(data, palette, Modifier.enter(450))
    }
}

@Composable
private fun TimelineBars(data: WrappedData, palette: SlidePalette, modifier: Modifier = Modifier) {
    val entries = data.timeline.takeLast(12)
    if (entries.isEmpty()) return
    val max = entries.maxOf { it.second }.coerceAtLeast(1L)
    val grow = remember { Animatable(0f) }
    LaunchedEffect(Unit) { grow.animateTo(1f, bouncy()) }
    Column(modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            entries.forEach { (label, minutes) ->
                val isPeak = label == data.peakTimelineLabel
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(((0.06f + 0.94f * minutes / max.toFloat()) * grow.value).coerceIn(0f, 1f))
                        .clip(CircleShape)
                        .background(if (isPeak) palette.accent else palette.content.copy(alpha = 0.25f)),
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth()) {
            Text(entries.first().first, color = palette.content.copy(alpha = 0.7f), style = MaterialTheme.typography.labelSmall)
            Spacer(Modifier.weight(1f))
            Text(entries.last().first, color = palette.content.copy(alpha = 0.7f), style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun BoxScope.TopSongsSlide(
    data: WrappedData,
    palette: SlidePalette,
    currentSongId: String?,
    onPlay: (String) -> Unit,
) {
    Column(
        modifier = Modifier
            .align(Alignment.CenterStart)
            .fillMaxWidth(),
    ) {
        Kicker(stringResource(R.string.wrapped_label_top_songs), palette, Modifier.enter(0))
        Spacer(Modifier.height(12.dp))
        SlideTitle(stringResource(R.string.wrapped_top_songs_title), palette.content, Modifier.enter(80))
        Spacer(Modifier.height(24.dp))
        data.topSongs.forEachIndexed { i, song ->
            val first = i == 0
            val playing = song.id == currentSongId
            Row(
                modifier = Modifier
                    .enter(180 + i * 110)
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
                    .clip(RoundedCornerShape(if (first) 28.dp else 20.dp))
                    .background(if (first) palette.accent else palette.content.copy(alpha = 0.08f))
                    .clickable { onPlay(song.id) }
                    .padding(horizontal = 12.dp, vertical = if (first) 12.dp else 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val fg = if (first) palette.onAccent else palette.content
                Text(
                    "${i + 1}",
                    color = fg,
                    fontFamily = GoogleSansRounded,
                    fontWeight = FontWeight.Black,
                    fontSize = if (first) 28.sp else 20.sp,
                    modifier = Modifier.width(30.dp),
                )
                SmartImage(
                    model = song.artUri,
                    contentDescription = song.title,
                    shape = if (first) MaterialShapes.Cookie9Sided.toShape() else RoundedCornerShape(12.dp),
                    modifier = Modifier.size(if (first) 60.dp else 46.dp),
                )
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        song.title,
                        color = fg,
                        fontWeight = FontWeight.Bold,
                        style = if (first) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        song.artist,
                        color = fg.copy(alpha = 0.75f),
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.width(8.dp))
                if (playing) {
                    EqualizerBars(fg, animate = true)
                } else {
                    Text(
                        stringResource(R.string.wrapped_plays_short, song.plays),
                        color = fg.copy(alpha = 0.8f),
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
        }
    }
}

@Composable
private fun BoxScope.TopArtistSlide(
    data: WrappedData,
    palette: SlidePalette,
    currentSongId: String?,
    viewModel: WrappedViewModel,
    onPlayArtist: (String) -> Unit,
) {
    val top = data.topArtists.first()
    val transition = rememberInfiniteTransition(label = "artist")
    val spin by transition.animateFloat(0f, 360f, infiniteRepeatable(tween(16_000, easing = LinearEasing)), label = "s")
    val playingThisArtist = currentSongId != null &&
        viewModel.songsByArtist(top.name).any { it.songId == currentSongId }
    Column(
        modifier = Modifier
            .align(Alignment.CenterStart)
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
    ) {
        Kicker(stringResource(if (data.period.monthly) R.string.wrapped_month_top_artist_kicker else R.string.wrapped_top_artist_kicker), palette, Modifier.enter(0))
        Spacer(Modifier.height(20.dp))
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.enter(100)) {
            Box(Modifier.size(150.dp), contentAlignment = Alignment.Center) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer { rotationZ = spin }
                        .clip(MaterialShapes.SoftBurst.toShape())
                        .background(palette.accent.copy(alpha = 0.35f)),
                )
                ArtistPhoto(
                    url = top.imageUrl,
                    name = top.name,
                    shape = MaterialShapes.Cookie9Sided.toShape(),
                    palette = palette,
                    size = 124.dp,
                )
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    top.name,
                    color = palette.content,
                    style = MaterialTheme.typography.headlineLarge.copy(
                        fontFamily = GoogleSansRounded,
                        fontWeight = FontWeight.ExtraBold,
                        lineHeight = 1.05.em,
                    ),
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    stringResource(R.string.wrapped_artist_meta, top.minutes.toInt(), top.uniqueSongs),
                    color = palette.content.copy(alpha = 0.8f),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        FilledTonalButton(
            onClick = { onPlayArtist(top.name) },
            shapes = ButtonDefaults.shapes(),
            colors = ButtonDefaults.filledTonalButtonColors(
                containerColor = palette.accent,
                contentColor = palette.onAccent,
            ),
            modifier = Modifier.enter(220),
        ) {
            if (playingThisArtist) EqualizerBars(palette.onAccent, animate = true) else Icon(Icons.Rounded.PlayArrow, null)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.wrapped_play_artist, top.name), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.height(20.dp))
        data.topArtists.drop(1).forEachIndexed { i, artist ->
            Row(
                modifier = Modifier
                    .enter(320 + i * 100)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .clickable { onPlayArtist(artist.name) }
                    .padding(vertical = 6.dp, horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "${i + 2}",
                    color = palette.content,
                    fontFamily = GoogleSansRounded,
                    fontWeight = FontWeight.Black,
                    fontSize = 20.sp,
                    modifier = Modifier.width(28.dp),
                )
                ArtistPhoto(
                    url = artist.imageUrl,
                    name = artist.name,
                    shape = CircleShape,
                    palette = palette,
                    size = 44.dp,
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    artist.name,
                    color = palette.content,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    stringResource(R.string.wrapped_min_short, artist.minutes.toInt()),
                    color = palette.content.copy(alpha = 0.75f),
                    style = MaterialTheme.typography.labelMedium,
                )
            }
        }
    }
}

/** The artist's photo, or their initial on an expressive shape when no photo is known. */
@Composable
private fun ArtistPhoto(
    url: String?,
    name: String,
    shape: androidx.compose.ui.graphics.Shape,
    palette: SlidePalette,
    size: Dp,
) {
    if (!url.isNullOrBlank()) {
        SmartImage(model = url, contentDescription = name, shape = shape, modifier = Modifier.size(size))
    } else {
        Box(
            modifier = Modifier
                .size(size)
                .clip(shape)
                .background(palette.accent),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                name.trim().take(1).uppercase(),
                color = palette.onAccent,
                fontFamily = GoogleSansRounded,
                fontWeight = FontWeight.Black,
                fontSize = (size.value * 0.42f).sp,
            )
        }
    }
}

@Composable
private fun BoxScope.TopAlbumsSlide(data: WrappedData, palette: SlidePalette, onPlayAlbum: (WrappedAlbum) -> Unit) {
    val hero = data.topAlbums.first()
    val smallShapes = listOf(
        MaterialShapes.Clover4Leaf, MaterialShapes.Pentagon, MaterialShapes.Arch, MaterialShapes.Gem,
    )
    Column(
        modifier = Modifier
            .align(Alignment.CenterStart)
            .fillMaxWidth(),
    ) {
        Kicker(stringResource(R.string.wrapped_label_top_albums), palette, Modifier.enter(0))
        Spacer(Modifier.height(12.dp))
        SlideTitle(stringResource(R.string.wrapped_albums_title), palette.content, Modifier.enter(80))
        Spacer(Modifier.height(24.dp))
        Box(
            modifier = Modifier
                .enter(180)
                .fillMaxWidth()
                .aspectRatio(1.15f)
                .clip(RoundedCornerShape(topStart = 48.dp, topEnd = 16.dp, bottomEnd = 48.dp, bottomStart = 16.dp)),
        ) {
            SmartImage(model = hero.artUri, contentDescription = hero.name, modifier = Modifier.fillMaxSize())
            // A small play button, so the rest of the cover still works as a tap-to-advance zone.
            IconButton(
                onClick = { onPlayAlbum(hero) },
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = palette.accent,
                    contentColor = palette.onAccent,
                ),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(12.dp)
                    .size(48.dp),
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = stringResource(R.string.wrapped_play))
            }
            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(12.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.6f))
                    .padding(start = 6.dp, end = 14.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(Color.White),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("1", color = Color.Black, fontWeight = FontWeight.Black, fontSize = 13.sp)
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    hero.name,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            data.topAlbums.drop(1).take(4).forEachIndexed { i, album ->
                SmartImage(
                    model = album.artUri,
                    contentDescription = album.name,
                    shape = smallShapes[i % smallShapes.size].toShape(),
                    modifier = Modifier
                        .enter(320 + i * 90)
                        .weight(1f)
                        .aspectRatio(1f)
                        .clickable { onPlayAlbum(album) },
                )
            }
            repeat((4 - (data.topAlbums.size - 1)).coerceAtLeast(0)) { Spacer(Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun BoxScope.GenresSlide(data: WrappedData, palette: SlidePalette) {
    val top = data.topGenres.first()
    val grow = remember { Animatable(0f) }
    LaunchedEffect(Unit) { delay(250); grow.animateTo(1f, bouncy()) }
    Column(
        modifier = Modifier
            .align(Alignment.CenterStart)
            .fillMaxWidth(),
    ) {
        Kicker(stringResource(R.string.wrapped_label_genres), palette, Modifier.enter(0))
        Spacer(Modifier.height(12.dp))
        SlideTitle(stringResource(if (data.period.monthly) R.string.wrapped_month_genres_title else R.string.wrapped_genres_title, top.name), palette.content, Modifier.enter(80))
        Spacer(Modifier.height(28.dp))
        val max = data.topGenres.maxOf { it.percent }.coerceAtLeast(1f)
        data.topGenres.forEachIndexed { i, genre ->
            val first = i == 0
            Box(
                modifier = Modifier
                    .enter(180 + i * 100)
                    .padding(vertical = 5.dp)
                    .fillMaxWidth(((0.45f + 0.55f * genre.percent / max) * grow.value).coerceIn(0.1f, 1f))
                    .height(if (first) 64.dp else 48.dp)
                    .clip(CircleShape)
                    .background(if (first) palette.accent else palette.content.copy(alpha = 0.12f))
                    .padding(horizontal = 20.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                val fg = if (first) palette.onAccent else palette.content
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        genre.name,
                        color = fg,
                        fontWeight = FontWeight.Bold,
                        fontFamily = GoogleSansRounded,
                        fontSize = if (first) 22.sp else 16.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Text("${genre.percent.toInt()}%", color = fg.copy(alpha = 0.85f), style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

/** The time of day a listener belongs to, from the busiest stretch of their day. */
internal enum class ListeningTime(val title: Int, val type: Int) {
    SUNRISE(R.string.wrapped_clock_sunrise, R.string.wrapped_clock_sunrise_type),
    MORNING(R.string.wrapped_clock_morning, R.string.wrapped_clock_morning_type),
    AFTERNOON(R.string.wrapped_clock_afternoon, R.string.wrapped_clock_afternoon_type),
    EVENING(R.string.wrapped_clock_evening, R.string.wrapped_clock_evening_type),
    NIGHT(R.string.wrapped_clock_night, R.string.wrapped_clock_night_type),
    LATE(R.string.wrapped_clock_late, R.string.wrapped_clock_late_type),
}

/**
 * The listener type, from the part of the day with the most listening (the same split the
 * slide shows), narrowed by which half of that part was busier.
 */
internal fun listeningTimeOf(hourly: List<Long>): ListeningTime {
    fun sum(hours: IntRange) = hours.sumOf { hourly.getOrElse(it % 24) { 0L } }
    val morning = sum(5..11)
    val afternoon = sum(12..16)
    val evening = sum(17..20)
    val night = sum(21..28)
    return when (maxOf(morning, afternoon, evening, night)) {
        night -> if (sum(0..4) > sum(21..23)) ListeningTime.LATE else ListeningTime.NIGHT
        morning -> if (sum(5..8) > sum(9..11)) ListeningTime.SUNRISE else ListeningTime.MORNING
        afternoon -> ListeningTime.AFTERNOON
        else -> ListeningTime.EVENING
    }
}

/** Share of listening per part of the day: morning 5–12, afternoon 12–17, evening 17–21, night 21–5. */
internal fun dayParts(hourly: List<Long>): List<Pair<Int, Float>> {
    val total = hourly.sum().coerceAtLeast(1L).toFloat()
    fun share(hours: IntRange) = hours.sumOf { hourly.getOrElse(it % 24) { 0L } } * 100f / total
    return listOf(
        R.string.wrapped_daypart_morning to share(5..11),
        R.string.wrapped_daypart_afternoon to share(12..16),
        R.string.wrapped_daypart_evening to share(17..20),
        R.string.wrapped_daypart_night to share(21..28),
    )
}

@Composable
private fun BoxScope.ClockSlide(data: WrappedData, palette: SlidePalette) {
    val peak = data.peakHour ?: 0
    val time = remember(data.hourly) { listeningTimeOf(data.hourly) }
    val parts = remember(data.hourly) { dayParts(data.hourly) }
    val topPart = parts.maxByOrNull { it.second }?.first
    val grow = remember { Animatable(0f) }
    LaunchedEffect(Unit) { delay(200); grow.animateTo(1f, tween(1400, easing = FastOutSlowInEasing)) }
    val max = data.hourly.maxOrNull()?.coerceAtLeast(1L) ?: 1L
    Column(
        modifier = Modifier
            .align(Alignment.Center)
            .fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            modifier = Modifier
                .enter(0)
                .clip(CircleShape)
                .background(palette.content.copy(alpha = 0.12f))
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Schedule, null, tint = palette.content, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(time.type), color = palette.content, style = MaterialTheme.typography.labelLarge)
        }
        Spacer(Modifier.height(14.dp))
        SlideTitle(stringResource(time.title), palette.content, Modifier.enter(80), center = true)
        Spacer(Modifier.height(16.dp))
        Box(
            modifier = Modifier
                .enter(160)
                .size(250.dp),
            contentAlignment = Alignment.Center,
        ) {
            val accent = palette.accent
            val dim = palette.content.copy(alpha = 0.3f)
            Canvas(Modifier.fillMaxSize()) {
                val center = Offset(size.width / 2, size.height / 2)
                val inner = size.minDimension * 0.25f
                val reach = size.minDimension * 0.24f
                data.hourly.forEachIndexed { hour, minutes ->
                    val angle = Math.toRadians(hour / 24.0 * 360.0 - 90.0)
                    val len = (reach * 0.12f + reach * (minutes / max.toFloat())) * grow.value
                    val start = Offset(center.x + cos(angle).toFloat() * inner, center.y + sin(angle).toFloat() * inner)
                    val end = Offset(
                        center.x + cos(angle).toFloat() * (inner + len),
                        center.y + sin(angle).toFloat() * (inner + len),
                    )
                    drawLine(
                        color = if (hour == peak) accent else dim,
                        start = start,
                        end = end,
                        strokeWidth = if (hour == peak) 12.dp.toPx() else 7.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }
            }
            Box(
                Modifier
                    .size(104.dp)
                    .clip(MaterialShapes.Cookie9Sided.toShape())
                    .background(palette.accent),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        WrappedViewModel.hourLabel(peak),
                        color = palette.onAccent,
                        fontFamily = GoogleSansRounded,
                        fontWeight = FontWeight.Black,
                        fontSize = 22.sp,
                        maxLines = 1,
                    )
                    Text(stringResource(R.string.wrapped_clock_peak), color = palette.onAccent, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        // How the day split up: the busiest part stands out.
        Row(
            modifier = Modifier
                .enter(320)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            parts.forEach { (label, percent) ->
                val top = label == topPart
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (top) palette.accent else palette.content.copy(alpha = 0.1f))
                        .padding(vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        "${percent.roundToInt()}%",
                        color = if (top) palette.onAccent else palette.content,
                        fontFamily = GoogleSansRounded,
                        fontWeight = FontWeight.Black,
                        fontSize = 18.sp,
                    )
                    Text(
                        stringResource(label),
                        color = (if (top) palette.onAccent else palette.content).copy(alpha = 0.85f),
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                    )
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Text(
            buildString {
                append(stringResource(R.string.wrapped_clock_peak_line, WrappedViewModel.hourLabel(peak)))
                append(". ")
                data.loudestDay?.let {
                    append(stringResource(R.string.wrapped_clock_loudest_day, it.getDisplayName(JavaTextStyle.FULL, Locale.getDefault())))
                }
            }.trim(),
            color = palette.content.copy(alpha = 0.8f),
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.enter(400),
        )
    }
}

@Composable
internal fun formatSessionLength(minutes: Long): String =
    if (minutes >= 60) stringResource(R.string.wrapped_hours_compact, (minutes / 60).toInt(), (minutes % 60).toInt())
    else stringResource(R.string.wrapped_minutes_compact, minutes.toInt())

@Composable
private fun BoxScope.HabitsSlide(data: WrappedData, palette: SlidePalette) {
    Column(
        modifier = Modifier
            .align(Alignment.CenterStart)
            .fillMaxWidth(),
    ) {
        Kicker(stringResource(R.string.wrapped_label_habits), palette, Modifier.enter(0))
        Spacer(Modifier.height(12.dp))
        SlideTitle(stringResource(if (data.period.monthly) R.string.wrapped_month_habits_title else R.string.wrapped_habits_title), palette.content, Modifier.enter(80))
        Spacer(Modifier.height(28.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.height(170.dp)) {
            HabitTile(
                value = data.activeDays.toString(),
                label = stringResource(R.string.wrapped_habits_active_days, data.daysInRange),
                container = palette.accent,
                content = palette.onAccent,
                shape = RoundedCornerShape(topStart = 48.dp, topEnd = 16.dp, bottomEnd = 16.dp, bottomStart = 16.dp),
                big = true,
                modifier = Modifier
                    .enter(180)
                    .weight(1.2f),
            )
            HabitTile(
                value = data.longestStreakDays.toString(),
                label = stringResource(R.string.wrapped_habits_streak),
                container = palette.content.copy(alpha = 0.12f),
                content = palette.content,
                shape = RoundedCornerShape(topStart = 16.dp, topEnd = 48.dp, bottomEnd = 16.dp, bottomStart = 16.dp),
                modifier = Modifier
                    .enter(260)
                    .weight(1f),
            )
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.height(150.dp)) {
            HabitTile(
                value = formatSessionLength(data.longestSessionMinutes),
                label = stringResource(R.string.wrapped_habits_session),
                container = palette.content.copy(alpha = 0.12f),
                content = palette.content,
                shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomEnd = 16.dp, bottomStart = 48.dp),
                modifier = Modifier
                    .enter(340)
                    .weight(1f),
            )
            HabitTile(
                value = formatNumber(data.totalSessions.toLong()),
                label = stringResource(R.string.wrapped_habits_sessions),
                container = palette.content.copy(alpha = 0.2f),
                content = palette.content,
                shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomEnd = 48.dp, bottomStart = 16.dp),
                modifier = Modifier
                    .enter(420)
                    .weight(1f),
            )
        }
    }
}

@Composable
private fun HabitTile(
    value: String,
    label: String,
    container: Color,
    content: Color,
    shape: androidx.compose.ui.graphics.Shape,
    modifier: Modifier = Modifier,
    big: Boolean = false,
) {
    Column(
        modifier = modifier
            .fillMaxHeight()
            .clip(shape)
            .background(container)
            .padding(18.dp),
        verticalArrangement = Arrangement.Bottom,
    ) {
        Text(
            value,
            color = content,
            fontFamily = GoogleSansRounded,
            fontWeight = FontWeight.Black,
            fontSize = if (big) 56.sp else 40.sp,
            lineHeight = if (big) 56.sp else 40.sp,
            maxLines = 1,
        )
        Text(label, color = content.copy(alpha = 0.8f), style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun BoxScope.PersonalitySlide(data: WrappedData, palette: SlidePalette) {
    val p = personalityInfo(data.personality)
    val transition = rememberInfiniteTransition(label = "persona")
    val spin by transition.animateFloat(-8f, 8f, infiniteRepeatable(tween(2200), RepeatMode.Reverse), label = "s")
    val pulse by transition.animateFloat(0.95f, 1.05f, infiniteRepeatable(tween(1600), RepeatMode.Reverse), label = "p")
    Column(
        modifier = Modifier
            .align(Alignment.Center)
            .fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Kicker(stringResource(R.string.wrapped_label_personality), palette, Modifier.enter(0))
        Spacer(Modifier.height(32.dp))
        Box(
            modifier = Modifier
                .enter(120)
                .size(230.dp)
                .graphicsLayer {
                    rotationZ = spin
                    scaleX = pulse
                    scaleY = pulse
                },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .clip(p.shape.toShape())
                    .background(palette.accent),
            )
            Icon(p.icon, null, tint = palette.onAccent, modifier = Modifier.size(84.dp))
        }
        Spacer(Modifier.height(32.dp))
        Text(
            stringResource(p.title),
            color = palette.content,
            fontFamily = GoogleSansRounded,
            fontWeight = FontWeight.Black,
            fontSize = 46.sp,
            lineHeight = 48.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.enter(280),
        )
        Spacer(Modifier.height(12.dp))
        Text(
            stringResource(p.description),
            color = palette.content.copy(alpha = 0.8f),
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
            modifier = Modifier.enter(400),
        )
        Spacer(Modifier.height(20.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.enter(520),
        ) {
            data.peakHour?.let { InfoChip(WrappedViewModel.hourLabel(it), palette, Icons.Rounded.Schedule) }
            data.topGenres.firstOrNull()?.let { InfoChip(it.name, palette) }
            if (data.longestStreakDays > 1) {
                InfoChip(stringResource(R.string.wrapped_streak_chip, data.longestStreakDays), palette)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun BoxScope.SummarySlide(
    data: WrappedData,
    palette: SlidePalette,
    viewModel: WrappedViewModel,
    onReplay: () -> Unit,
    onShare: () -> Unit,
    onPlayTop: () -> Unit,
) {
    val context = LocalContext.current
    val playlistName = stringResource(R.string.wrapped_period_title, data.period.label)
    val savedMsg = stringResource(R.string.wrapped_playlist_saved, playlistName)
    val failedMsg = stringResource(R.string.wrapped_playlist_failed)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        SummaryCardContent(data = data, modifier = Modifier.enter(0))
        Spacer(Modifier.height(20.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.enter(200)) {
            OutlinedButton(
                onClick = onReplay,
                shapes = ButtonDefaults.shapes(),
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.content),
            ) {
                Icon(Icons.Rounded.Replay, null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.wrapped_replay))
            }
            Button(
                onClick = onShare,
                shapes = ButtonDefaults.shapes(),
                modifier = Modifier.weight(1.4f),
                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.onAccent),
            ) {
                Icon(Icons.Rounded.Share, null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.wrapped_share_recap))
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.enter(300)) {
            FilledTonalButton(
                onClick = onPlayTop,
                shapes = ButtonDefaults.shapes(),
                contentPadding = PaddingValues(horizontal = 12.dp),
                modifier = Modifier.weight(0.85f),
            ) {
                Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(4.dp))
                Text(stringResource(R.string.wrapped_play_top_songs), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            FilledTonalButton(
                onClick = {
                    viewModel.saveTopSongsAsPlaylist(playlistName) { ok ->
                        Toast.makeText(context, if (ok) savedMsg else failedMsg, Toast.LENGTH_SHORT).show()
                    }
                },
                shapes = ButtonDefaults.shapes(),
                contentPadding = PaddingValues(horizontal = 12.dp),
                modifier = Modifier.weight(1.15f),
            ) {
                Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(4.dp))
                Text(stringResource(R.string.wrapped_save_playlist), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

private const val HOLD_HAPTIC_MS = 300L
private const val COUNT_UP_MS = 1600
