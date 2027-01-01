@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.unshoo.pixelmusic.presentation.screens

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import com.unshoo.pixelmusic.R
import com.unshoo.pixelmusic.data.model.Song
import com.unshoo.pixelmusic.presentation.components.ExpressivePlayPausePosition
import com.unshoo.pixelmusic.presentation.components.PlayerCoverTargetSize
import com.unshoo.pixelmusic.presentation.components.SmartImage
import com.unshoo.pixelmusic.presentation.components.blur.ArtworkGaussianBlur
import com.unshoo.pixelmusic.presentation.components.blur.BlurredArtworkImage
import com.unshoo.pixelmusic.presentation.components.rememberExpressivePlayPausePosition
import com.unshoo.pixelmusic.presentation.viewmodel.PlayerViewModel
import com.unshoo.pixelmusic.ui.theme.GoogleSansRounded
import com.unshoo.pixelmusic.utils.AudioMetaUtils
import com.unshoo.pixelmusic.utils.MediaItemBuilder
import com.unshoo.pixelmusic.utils.formatDuration
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

private val PreviewProviderPrefix = Regex("(?i)\\bTido\\s*[•·]?\\s*")

private data class PreviewTrack(
    val song: Song? = null,
    val artUri: String? = null,
    val blurredBackdrop: ImageBitmap? = null,
    val source: String = "",
    val position: Long = 0,
    val duration: Long = 0,
    val playing: Boolean = false,
    val shuffle: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    val audioLabel: String? = null,
)

private val LocalTrack = compositionLocalOf { PreviewTrack() }
internal val LocalPreviewScheme = compositionLocalOf<ColorScheme?> { null }

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
internal fun WithPlayerPreview(vm: PlayerViewModel, scheme: ColorScheme, content: @Composable () -> Unit) {
    val context = LocalContext.current.applicationContext
    val state by vm.stablePlayerState.collectAsStateWithLifecycle()
    val audioMeta by vm.playbackAudioMetadata.collectAsStateWithLifecycle()
    val source by remember(vm) {
        vm.playerUiState.map { it.currentQueueSourceName }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(vm.playerUiState.value.currentQueueSourceName)
    val seconds by remember(vm) {
        vm.currentPlaybackPosition.map { it / 1000 }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(vm.currentPlaybackPosition.value / 1000)

    val song = state.currentSong
    val artUri = remember(song?.id, song?.albumArtUriString, song?.youtubeId) {
        song?.let { MediaItemBuilder.resolveArtworkUri(it.albumArtUriString, it.id, it.youtubeId) }
    }
    var blurredBackdrop by remember(artUri) { mutableStateOf(ArtworkGaussianBlur.cached(artUri)) }
    LaunchedEffect(context, artUri) {
        if (artUri.isNullOrBlank()) {
            blurredBackdrop = null
            return@LaunchedEffect
        }
        if (blurredBackdrop != null) return@LaunchedEffect
        blurredBackdrop = try {
            ArtworkGaussianBlur.load(context, artUri)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
    }

    val audioLabel = remember(song, audioMeta) {
        if (song == null) return@remember null
        val mediaIdClean = audioMeta.mediaId?.removePrefix("youtube_")
        val isMetaForSong = mediaIdClean == null ||
            mediaIdClean == song.id.removePrefix("youtube_") ||
            mediaIdClean == song.youtubeId
        val mime = if (isMetaForSong) audioMeta.mimeType ?: song.mimeType else song.mimeType
        val bitrate = if (isMetaForSong) audioMeta.bitrate ?: song.bitrate else song.bitrate
        val sampleRate = if (isMetaForSong) audioMeta.sampleRate ?: song.sampleRate else song.sampleRate
        val bitDepth = if (isMetaForSong) audioMeta.bitDepth else null
        val formatTag = if (isMetaForSong) audioMeta.formatTag else null
        AudioMetaUtils.formatAudioMetaLabel(mime, bitrate, sampleRate, bitDepth, formatTag)
            ?.replace(PreviewProviderPrefix, "")?.trim()?.trimStart('•', '·')?.trim()
            ?.takeIf(String::isNotBlank)
            ?: mime?.substringAfter('/')?.removePrefix("x-")?.uppercase()?.let {
                if (it == "FLAC") "LOSSLESS • FLAC" else it
            }
    }

    val track = PreviewTrack(
        song = song,
        artUri = artUri,
        blurredBackdrop = blurredBackdrop,
        source = source,
        position = seconds * 1000,
        duration = state.totalDuration.takeIf { it > 0 } ?: song?.duration ?: 0,
        playing = state.isPlaying,
        shuffle = state.isShuffleEnabled,
        repeatMode = state.repeatMode,
        audioLabel = audioLabel,
    )
    CompositionLocalProvider(LocalTrack provides track, LocalPreviewScheme provides scheme, content = content)
}

internal val PlayerPreviewShape = RoundedCornerShape(12)

/**
 * Simplified preview silhouette removed — use crisp framed [PlayerLayoutPreview] thumbnails everywhere.
 */
@Composable
internal fun PlayerLayoutThumb(
    variant: PlayerVariant,
    c: ColorScheme,
    width: Dp,
    selected: Boolean = false,
    modifier: Modifier = Modifier,
    expressivePlayPosition: ExpressivePlayPausePosition? = null,
) {
    val thumbShape = RoundedCornerShape(14)
    val borderColor = if (selected) c.primary else c.outlineVariant.copy(alpha = 0.45f)
    PlayerLayoutPreview(
        variant = variant,
        c = c,
        shape = thumbShape,
        modifier = modifier
            .width(width)
            .border(width = if (selected) 1.5.dp else 1.dp, color = borderColor, shape = thumbShape),
        expressivePlayPosition = expressivePlayPosition,
    )
}

// Lay out once in phone coordinates. Scaling the result keeps the tiny row previews
// and the large cards in proportion, independent of device density or system font scale.
@Composable
internal fun PlayerLayoutPreview(
    variant: PlayerVariant,
    c: ColorScheme,
    modifier: Modifier,
    shape: Shape = PlayerPreviewShape,
    expressivePlayPosition: ExpressivePlayPausePosition? = null,
) {
    val storedPlayPosition by rememberExpressivePlayPausePosition(LocalContext.current)
    val resolvedPlayPosition = expressivePlayPosition ?: storedPlayPosition
    Layout(modifier = modifier.aspectRatio(360f / 780f).clip(shape).clearAndSetSemantics {}, content = {
        CompositionLocalProvider(LocalDensity provides Density(1f)) {
            Box(Modifier.fillMaxSize()) {
                PreviewFace(variant, c, LocalTrack.current, resolvedPlayPosition)
            }
        }
    }) { children, constraints ->
        val face = children.single().measure(Constraints.fixed(360, 780))
        layout(constraints.maxWidth, constraints.maxHeight) {
            face.placeWithLayer(0, 0) {
                transformOrigin = TransformOrigin(0f, 0f)
                scaleX = constraints.maxWidth / 360f
                scaleY = constraints.maxHeight / 780f
            }
        }
    }
}

private fun Modifier.frame(x: Int, y: Int, w: Int, h: Int) =
    absoluteOffset(x.dp, y.dp).size(w.dp, h.dp)

/** Exact 9-lobe scalloped circle ("cookie") matching KineticFullPlayerContent. */
private fun previewCookiePath(width: Float, height: Float): Path {
    val center = Offset(width / 2f, height / 2f)
    val outer = min(width, height) / 2f
    val amplitude = outer * 0.055f
    val base = outer - amplitude
    val path = Path()
    val steps = 360
    for (i in 0..steps) {
        val angle = (i.toFloat() / steps) * 2f * PI.toFloat()
        val r = base + amplitude * cos(9 * angle)
        val x = center.x + r * cos(angle)
        val y = center.y + r * sin(angle)
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    return path
}

@Composable
private fun PreviewFace(
    variant: PlayerVariant,
    c: ColorScheme,
    track: PreviewTrack,
    expressivePlayPosition: ExpressivePlayPausePosition = ExpressivePlayPausePosition.LEFT,
) {
    val kinetic = variant == PlayerVariant.KINETIC
    val full = variant == PlayerVariant.EXPRESSIVE
    val isDark = c.surface.luminance() < 0.5f
    val song = track.song

    val onBase = c.onPrimaryContainer
    val accent = c.primary
    val onAccent = c.onPrimary
    val playBg = c.tertiaryFixedDim
    val playFg = c.onTertiaryFixed
    val soft = c.secondaryContainer
    val onSoft = c.onSecondaryContainer

    val now = stringResource(R.string.ui_label_now_playing)
    val isFav = song?.isFavorite ?: true
    val isShuffleOn = if (song == null) true else track.shuffle
    val repeatOn = song != null && track.repeatMode != Player.REPEAT_MODE_OFF
    val repeatIcon = if (track.repeatMode == Player.REPEAT_MODE_ONE) {
        R.drawable.rounded_repeat_one_24
    } else {
        R.drawable.rounded_repeat_24
    }
    val playIcon = if (track.playing) R.drawable.rounded_pause_filled_24 else R.drawable.rounded_play_arrow_filled_24
    val prevIcon = R.drawable.rounded_skip_previous_filled_24
    val nextIcon = R.drawable.rounded_skip_next_filled_24
    val shuffleIcon = R.drawable.rounded_shuffle_24
    val lyricsIcon = R.drawable.rounded_lyrics_24
    val queueIcon = R.drawable.rounded_queue_music_24
    val moreIcon = R.drawable.rounded_more_vert_24
    val downIcon = R.drawable.rounded_keyboard_arrow_down_24

    val classicChipBrush: Brush = remember(onAccent, isDark) {
        if (isDark) {
            Brush.verticalGradient(listOf(onAccent.copy(alpha = 0.65f), onAccent.copy(alpha = 0.45f)))
        } else {
            SolidColor(onAccent.copy(alpha = 0.92f))
        }
    }

    @Composable
    fun control(
        x: Int,
        y: Int,
        w: Int,
        h: Int,
        icon: Int,
        bg: Color,
        fg: Color,
        shape: Shape = CircleShape,
        size: Int = 24,
    ) {
        Box(Modifier.frame(x, y, w, h).background(bg, shape), contentAlignment = Alignment.Center) {
            Icon(painterResource(icon), null, Modifier.size(size.dp), tint = fg)
        }
    }

    @Composable
    fun controlBrush(
        x: Int,
        y: Int,
        w: Int,
        h: Int,
        icon: Int,
        bg: Brush,
        fg: Color,
        shape: Shape = CircleShape,
        size: Int = 24,
    ) {
        Box(Modifier.frame(x, y, w, h).background(bg, shape), contentAlignment = Alignment.Center) {
            Icon(painterResource(icon), null, Modifier.size(size.dp), tint = fg)
        }
    }

    @Composable
    fun label(
        text: String,
        x: Int,
        y: Int,
        width: Int,
        font: Int,
        color: Color,
        weight: FontWeight = FontWeight.Normal,
        align: TextAlign = TextAlign.Start,
    ) {
        Text(
            text = text,
            modifier = Modifier.absoluteOffset(x.dp, y.dp).width(width.dp),
            color = color,
            fontSize = font.sp,
            lineHeight = (font + 4).sp,
            fontFamily = GoogleSansRounded,
            fontWeight = weight,
            textAlign = align,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }

    // Atmosphere background matching FullPlayerAtmosphereBackground (dark and light themes).
    Box(Modifier.fillMaxSize().background(c.primaryContainer)) {
        val blur = track.blurredBackdrop
        if (blur != null) {
            BlurredArtworkImage(
                image = blur,
                modifier = Modifier.fillMaxSize(),
                alphaProvider = { if (isDark) 0.65f else 0.22f },
            )
        }
        Box(
            Modifier.fillMaxSize().drawBehind {
                if (!isDark) {
                    drawRect(color = c.primaryContainer.copy(alpha = 0.36f))
                    if (blur == null) {
                        drawRect(
                            brush = Brush.verticalGradient(
                                0f to c.primaryContainer,
                                0.55f to c.primaryContainer,
                                1f to lerp(c.primaryContainer, c.surfaceContainerLowest, 0.20f),
                            )
                        )
                    }
                } else {
                    drawRect(color = Color(0xFF090D14).copy(alpha = 0.28f))
                    if (!full) {
                        drawRect(
                            brush = Brush.verticalGradient(
                                0f to Color.Black.copy(alpha = 0.18f),
                                0.35f to Color.Transparent,
                                1f to Color.Transparent,
                            )
                        )
                    }
                    drawRect(
                        brush = Brush.verticalGradient(
                            0f to Color.Transparent,
                            0.65f to Color.Transparent,
                            0.82f to Color.Black.copy(alpha = 0.42f),
                            0.92f to Color.Black.copy(alpha = 0.68f),
                            1f to Color(0xFF090D13).copy(alpha = 0.82f),
                        )
                    )
                }
            }
        )
    }

    // Artwork framing matching each real player.
    when (variant) {
        PlayerVariant.EXPRESSIVE -> {
            Box(
                Modifier
                    .frame(0, 0, 360, 480)
                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                    .drawWithContent {
                        drawContent()
                        drawRect(
                            brush = Brush.verticalGradient(
                                0f to Color.Transparent,
                                0.72f to Color.Transparent,
                                0.86f to Color.Black.copy(alpha = 0.45f),
                                1f to Color.Black,
                            ),
                            blendMode = BlendMode.DstOut,
                        )
                    }
            ) {
                SmartImage(
                    model = track.artUri,
                    contentDescription = null,
                    targetSize = PlayerCoverTargetSize,
                    placeholderResId = 0,
                    errorResId = 0,
                    placeHolderBackgroundColor = c.surfaceContainerHighest,
                    crossfadeDurationMillis = 0,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .height(140.dp)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Black.copy(alpha = 0.22f), Color.Transparent)
                            )
                        )
                )
            }
        }
        PlayerVariant.DEFAULT -> {
            SmartImage(
                model = track.artUri,
                contentDescription = null,
                targetSize = PlayerCoverTargetSize,
                placeholderResId = 0,
                errorResId = 0,
                placeHolderBackgroundColor = c.surfaceContainerHighest,
                crossfadeDurationMillis = 0,
                modifier = Modifier.frame(32, 108, 296, 296).clip(RoundedCornerShape(20.dp)),
            )
        }
        PlayerVariant.KINETIC -> {
            Canvas(Modifier.frame(20, 98, 320, 320)) {
                drawPath(previewCookiePath(size.width, size.height), soft)
            }
            SmartImage(
                model = track.artUri,
                contentDescription = null,
                targetSize = PlayerCoverTargetSize,
                placeholderResId = 0,
                errorResId = 0,
                placeHolderBackgroundColor = c.surfaceContainerHighest,
                crossfadeDurationMillis = 0,
                modifier = Modifier.frame(49, 127, 262, 262).clip(RoundedCornerShape(28.dp)),
            )
        }
    }

    // Header matching each real player.
    when (variant) {
        PlayerVariant.KINETIC -> {
            control(18, 42, 48, 48, downIcon, Color.Transparent, accent, size = 28)
            label(now, 66, 46, 228, 15, accent.copy(alpha = 0.85f), align = TextAlign.Center)
            if (track.source.isNotBlank()) {
                label(track.source, 66, 68, 228, 15, accent, align = TextAlign.Center)
            }
            control(294, 42, 48, 48, moreIcon, Color.Transparent, accent, size = 28)
        }
        PlayerVariant.DEFAULT -> {
            controlBrush(14, 44, 42, 42, downIcon, classicChipBrush, accent)
            label(now, 74, 54, 154, 16, onBase, weight = FontWeight.SemiBold)
            controlBrush(
                240, 44, 50, 42, R.drawable.rounded_mobile_speaker_24, classicChipBrush, accent,
                RoundedCornerShape(21.dp, 6.dp, 6.dp, 21.dp),
            )
            controlBrush(
                296, 44, 50, 42, queueIcon, classicChipBrush, accent,
                RoundedCornerShape(6.dp, 21.dp, 21.dp, 6.dp),
            )
        }
        PlayerVariant.EXPRESSIVE -> {
            val isLightAlbum = !isDark
            val glassTint = if (isLightAlbum) {
                lerp(Color.White, c.primaryContainer, 0.52f)
            } else {
                lerp(c.surfaceContainerHigh, c.primaryContainer, 0.40f)
            }
            val topBg = glassTint.copy(alpha = if (isLightAlbum) 0.50f else 0.34f)
            val topFg = if (isLightAlbum) onBase else accent
            control(14, 44, 46, 46, downIcon, topBg, topFg, size = 26)
            control(
                240, 44, 52, 46, R.drawable.rounded_mobile_speaker_24, topBg, topFg,
                RoundedCornerShape(23.dp, 4.dp, 4.dp, 23.dp),
            )
            control(
                294, 44, 52, 46, queueIcon, topBg, topFg,
                RoundedCornerShape(4.dp, 23.dp, 23.dp, 4.dp),
            )
        }
    }

    // Metadata and action controls matching each real player.
    val margin = if (kinetic) 18 else 24
    val titleText = song?.title ?: stringResource(R.string.widget_preview_song_title)
    val artistText = song?.displayArtist ?: stringResource(R.string.widget_preview_artist)
    val heartIcon = if (isFav) R.drawable.round_favorite_24 else R.drawable.round_favorite_border_24
    when (variant) {
        PlayerVariant.DEFAULT -> {
            label(titleText, margin, 434, 210, 24, onBase, weight = FontWeight.Bold)
            label(artistText, margin, 466, 210, 16, onBase.copy(alpha = 0.7f))
            controlBrush(
                242, 438, 44, 48, lyricsIcon, classicChipBrush, accent,
                RoundedCornerShape(24.dp, 6.dp, 6.dp, 24.dp),
            )
            controlBrush(
                292, 438, 44, 48, moreIcon, classicChipBrush, accent,
                RoundedCornerShape(6.dp, 24.dp, 24.dp, 6.dp),
            )
        }
        PlayerVariant.EXPRESSIVE -> {
            label(titleText, margin, 406, 244, 28, onBase, weight = FontWeight.Bold)
            label(artistText, margin, 442, 244, 16, onBase.copy(alpha = 0.7f))
            control(
                278, 404, 58, 58, heartIcon, onBase.copy(alpha = 0.12f),
                if (isFav) accent else onBase, size = 30,
            )
        }
        PlayerVariant.KINETIC -> {
            label(titleText, margin, 432, 258, 30, accent, weight = FontWeight.Normal)
            label(artistText, margin, 468, 258, 17, accent.copy(alpha = 0.85f))
            control(
                288, 435, 54, 54, heartIcon,
                if (isFav) accent else soft,
                if (isFav) onAccent else onSoft,
                size = 26,
            )
        }
    }

    // Progress bar, timestamps, and audio quality badge.
    val seekY = if (full) 496 else if (kinetic) 527 else 520
    val duration = if (song == null) 142000L else track.duration.coerceAtLeast(0)
    val elapsed = if (song == null) 49000L else track.position.coerceIn(0, duration)
    val span = 360 - 2 * margin
    val played = (span * elapsed / duration.coerceAtLeast(1)).toInt().coerceIn(0, span)
    Box(Modifier.frame(margin, seekY - 2, span, 4).background(onBase.copy(alpha = 0.24f), CircleShape))
    Box(Modifier.frame(margin, seekY - 2, played, 4).background(onBase, CircleShape))
    Box(Modifier.frame(360 - margin - 4, seekY - 2, 4, 4).background(onBase, CircleShape))
    Box(Modifier.frame(margin + played - 8, seekY - 8, 16, 16).background(onBase, CircleShape))
    label(formatDuration(elapsed), margin, seekY + 24, 72, 13, onBase, weight = FontWeight.SemiBold)
    label(formatDuration(duration), 360 - margin - 52, seekY + 24, 52, 13, onBase, weight = FontWeight.SemiBold, align = TextAlign.End)
    val badgeLabel = if (song == null) "LOSSLESS • FLAC" else track.audioLabel
    if (!badgeLabel.isNullOrBlank()) {
        val isDolby = badgeLabel.contains("DOLBY", true) || badgeLabel.contains("ATMOS", true) ||
            badgeLabel.contains("EAC3", true) || badgeLabel.contains("AC-4", true)
        Box(
            Modifier.absoluteOffset(0.dp, (seekY + 22).dp).fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                Modifier
                    .widthIn(max = 180.dp)
                    .background(onBase.copy(alpha = 0.14f), CircleShape)
                    .padding(horizontal = 10.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                if (isDolby) {
                    Icon(
                        painterResource(R.drawable.dolby_mark), null,
                        Modifier.size(14.dp, 9.8.dp), tint = onBase.copy(alpha = 0.96f),
                    )
                    Spacer(Modifier.width(4.dp))
                }
                Text(
                    badgeLabel,
                    color = onBase.copy(alpha = 0.96f),
                    fontSize = 11.sp,
                    lineHeight = 14.sp,
                    fontFamily = GoogleSansRounded,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }

    // Transport controls and bottom toolbar matching each real player.
    when (variant) {
        PlayerVariant.DEFAULT -> {
            val playShape = RoundedCornerShape(if (track.playing) 26.dp else 40.dp)
            Box(Modifier.frame(36, 585, 92, 80).background(accent, CircleShape), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.SkipPrevious, null, Modifier.size(32.dp), tint = onAccent)
            }
            control(134, 585, 92, 80, playIcon, playBg, playFg, playShape, size = 36)
            Box(Modifier.frame(232, 585, 92, 80).background(accent, CircleShape), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.SkipNext, null, Modifier.size(32.dp), tint = onAccent)
            }
            val barBg = if (isDark) c.surfaceContainer.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.70f)
            val inactiveBg = c.onSurface.copy(alpha = 0.08f)
            val inactiveFg = c.onSurface
            val inactiveShape = RoundedCornerShape(8.dp)
            Box(Modifier.frame(50, 689, 260, 66).background(barBg, CircleShape))
            control(
                56, 695, 79, 54, shuffleIcon,
                if (isShuffleOn) accent else inactiveBg,
                if (isShuffleOn) onAccent else inactiveFg,
                if (isShuffleOn) CircleShape else inactiveShape,
            )
            control(
                141, 695, 78, 54, repeatIcon,
                if (repeatOn) c.secondary else inactiveBg,
                if (repeatOn) c.onSecondary else inactiveFg,
                if (repeatOn) CircleShape else inactiveShape,
            )
            control(
                225, 695, 79, 54, if (isFav) R.drawable.round_favorite_24 else R.drawable.rounded_favorite_24,
                if (isFav) c.tertiary else inactiveBg,
                if (isFav) c.onTertiary else inactiveFg,
                if (isFav) CircleShape else inactiveShape,
            )
        }
        PlayerVariant.EXPRESSIVE -> {
            val playShape = RoundedCornerShape(if (track.playing) 26.dp else 47.dp)
            val positionSpring = spring<Dp>(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMediumLow)
            val playTargetX = when (expressivePlayPosition) {
                ExpressivePlayPausePosition.LEFT -> 24.dp
                ExpressivePlayPausePosition.CENTER -> 113.dp
                ExpressivePlayPausePosition.RIGHT -> 202.dp
            }
            val prevTargetX = when (expressivePlayPosition) {
                ExpressivePlayPausePosition.LEFT -> 170.dp
                ExpressivePlayPausePosition.CENTER,
                ExpressivePlayPausePosition.RIGHT -> 24.dp
            }
            val nextTargetX = when (expressivePlayPosition) {
                ExpressivePlayPausePosition.LEFT,
                ExpressivePlayPausePosition.CENTER -> 259.dp
                ExpressivePlayPausePosition.RIGHT -> 113.dp
            }
            val playX by animateDpAsState(playTargetX, positionSpring, label = "expressivePreviewPlayX")
            val prevX by animateDpAsState(prevTargetX, positionSpring, label = "expressivePreviewPrevX")
            val nextX by animateDpAsState(nextTargetX, positionSpring, label = "expressivePreviewNextX")
            Box(
                Modifier.absoluteOffset(prevX, 580.dp).size(77.dp, 94.dp).background(accent, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(painterResource(prevIcon), null, Modifier.size(38.dp), tint = onAccent)
            }
            Box(
                Modifier.absoluteOffset(nextX, 580.dp).size(77.dp, 94.dp).background(accent, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(painterResource(nextIcon), null, Modifier.size(38.dp), tint = onAccent)
            }
            Box(
                Modifier.absoluteOffset(playX, 580.dp).size(134.dp, 94.dp).background(playBg, playShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(painterResource(playIcon), null, Modifier.size(46.dp), tint = playFg)
            }

            val toolbarBg = if (isDark) Color.Black.copy(alpha = 0.30f) else Color.White.copy(alpha = 0.80f)
            val segInactiveBg = if (isDark) Color.White.copy(alpha = 0.07f) else Color(0xFF1F1F1F).copy(alpha = 0.07f)
            val segInactiveFg = if (isDark) Color.White.copy(alpha = 0.72f) else Color(0xFF1F1F1F).copy(alpha = 0.78f)
            Box(Modifier.frame(24, 694, 242, 56).background(toolbarBg, CircleShape))
            control(
                30, 700, 74, 44, shuffleIcon,
                if (isShuffleOn) accent else segInactiveBg,
                if (isShuffleOn) onAccent else segInactiveFg,
                if (isShuffleOn) CircleShape else RoundedCornerShape(40.dp, 10.dp, 10.dp, 40.dp),
                size = 25,
            )
            control(
                108, 700, 74, 44, repeatIcon,
                if (repeatOn) accent else segInactiveBg,
                if (repeatOn) onAccent else segInactiveFg,
                if (repeatOn) CircleShape else RoundedCornerShape(10.dp),
                size = 25,
            )
            control(
                186, 700, 74, 44, lyricsIcon, segInactiveBg, segInactiveFg,
                RoundedCornerShape(10.dp, 40.dp, 40.dp, 10.dp),
                size = 25,
            )
            control(280, 694, 56, 56, moreIcon, toolbarBg, segInactiveFg, size = 25)
        }
        PlayerVariant.KINETIC -> {
            val playShape = RoundedCornerShape(if (track.playing) 24.dp else 38.dp)
            Box(Modifier.frame(18, 591, 79, 76).background(soft, CircleShape), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.FastRewind, null, Modifier.size(32.dp), tint = accent)
            }
            control(109, 591, 142, 76, playIcon, accent, onAccent, playShape, size = 34)
            Box(Modifier.frame(263, 591, 79, 76).background(soft, CircleShape), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.FastForward, null, Modifier.size(32.dp), tint = accent)
            }
            Box(Modifier.frame(45, 685, 270, 64).background(accent, CircleShape))
            control(
                59, 697, 56, 40, shuffleIcon,
                if (isShuffleOn) onAccent else Color.Transparent,
                if (isShuffleOn) accent else onAccent,
                size = 26,
            )
            control(
                121, 697, 56, 40, repeatIcon,
                if (repeatOn) onAccent else Color.Transparent,
                if (repeatOn) accent else onAccent,
                size = 26,
            )
            control(183, 697, 56, 40, lyricsIcon, Color.Transparent, onAccent, size = 26)
            control(245, 697, 56, 40, queueIcon, Color.Transparent, onAccent, size = 26)
        }
    }
}
