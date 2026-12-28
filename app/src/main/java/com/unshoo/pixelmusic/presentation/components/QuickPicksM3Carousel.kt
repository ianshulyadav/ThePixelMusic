package com.unshoo.pixelmusic.presentation.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.carousel.CarouselDefaults
import androidx.compose.material3.carousel.CarouselItemScope
import androidx.compose.material3.carousel.HorizontalCenteredHeroCarousel
import androidx.compose.material3.carousel.HorizontalMultiBrowseCarousel
import androidx.compose.material3.carousel.rememberCarouselState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalDensity
import com.unshoo.pixelmusic.R
import com.unshoo.pixelmusic.data.model.Song
import com.unshoo.pixelmusic.ui.theme.GoogleSansRounded

/** The two Material 3 carousel layouts offered for Quick Picks. */
enum class QuickPicksM3CarouselStyle {
    /** M3 "multi-browse": one large, one medium and one small item visible (3 songs). */
    MULTI_BROWSE,

    /** M3 "hero" (centered): one large item between two small peeking items (3 songs). */
    HERO,
}

/** Same height as the Home Recently Played shelf (3 pills x 58dp + 2 x 8dp gaps). */
private val QuickPicksM3ItemSpacing = 8.dp

/**
 * Quick Picks rendered with the official Material 3 Expressive carousels
 * (m3.material.io/components/carousel): items keep their size along the scroll axis and are
 * masked by the carousel, so neighbours shrink/grow smoothly as you swipe. Three songs are
 * visible at a time. Tap plays, long-press opens quick actions.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickPicksM3Carousel(
    songs: List<Song>,
    style: QuickPicksM3CarouselStyle,
    activePlayingSongId: String?,
    onSongClick: (Song) -> Unit,
    onPlayNext: (Song) -> Unit,
    onAddToQueue: (Song) -> Unit,
    onDownload: (Song) -> Unit,
    modifier: Modifier = Modifier,
    cardSize: Dp = RecentlyAddedCardWidth,
) {
    if (songs.isEmpty()) return
    val state = rememberCarouselState { songs.size }
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val contentPadding = PaddingValues(horizontal = 16.dp)
        val itemWidth = cardSize.coerceAtMost((maxWidth - 32.dp).coerceAtLeast(1.dp))
        when (style) {
            QuickPicksM3CarouselStyle.MULTI_BROWSE -> {
                // The framed card needs room for the title row, so its large item is a bit wider.
                val framedWidth = itemWidth
                    .coerceAtLeast(QuickPicksFramedMinWidth)
                    .coerceAtMost((maxWidth - 32.dp).coerceAtLeast(1.dp))
                HorizontalMultiBrowseCarousel(
                    state = state,
                    preferredItemWidth = framedWidth,
                    itemSpacing = QuickPicksM3ItemSpacing,
                    flingBehavior = CarouselDefaults.noSnapFlingBehavior(),
                    contentPadding = contentPadding,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(framedWidth + QuickPicksFramedFooterHeight),
                ) { index ->
                    QuickPicksFramedItem(songs[index], framedWidth - 20.dp, songs[index].id == activePlayingSongId, onSongClick, onPlayNext, onAddToQueue, onDownload)
                }
            }

            QuickPicksM3CarouselStyle.HERO -> {
                // Hero items read better a little larger than the shared card size.
                val heroSize = (cardSize * QuickPicksHeroScale)
                    .coerceAtMost((maxWidth - 32.dp).coerceAtLeast(1.dp))
                HorizontalCenteredHeroCarousel(
                state = state,
                maxItemWidth = heroSize,
                // Side items were 40-56dp slivers; keep them wide enough to read as cards.
                minSmallItemWidth = 56.dp,
                maxSmallItemWidth = 72.dp,
                itemSpacing = QuickPicksM3ItemSpacing,
                flingBehavior = CarouselDefaults.noSnapFlingBehavior(),
                contentPadding = contentPadding,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(heroSize),
            ) { index ->
                QuickPicksM3Item(songs[index], heroSize, songs[index].id == activePlayingSongId, onSongClick, onPlayNext, onAddToQueue, onDownload)
            }
            }
        }
    }
}

private const val QuickPicksHeroScale = 1.2f
private val QuickPicksFramedMinWidth = 232.dp
private val QuickPicksFramedFooterHeight = 76.dp

/**
 * A framed Quick Picks card for the multi-browse carousel: the artwork inset in a container
 * tinted by the artwork's colour, an options button on the artwork, and the title, artist and a
 * play button underneath. Small (side) items show only the artwork; the rest fades in as an
 * item grows to its large size.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
private fun CarouselItemScope.QuickPicksFramedItem(
    song: Song,
    artWidth: Dp,
    isPlaying: Boolean,
    onSongClick: (Song) -> Unit,
    onPlayNext: (Song) -> Unit,
    onAddToQueue: (Song) -> Unit,
    onDownload: (Song) -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    val isDark = colors.surface.luminance() < 0.5f
    val album = rememberAlbumVibrantColor(song.albumArtUriString, colors.primary)
    val container = remember(album, isDark, colors) {
        if (isDark) lerp(colors.surfaceContainerHigh, album, 0.3f) else lerp(colors.surfaceContainer, album, 0.32f)
    }
    val playBg = remember(album, isDark) {
        if (isDark) lerp(album, Color.White, 0.72f) else lerp(album, Color.Black, 0.58f)
    }
    val playFg = remember(album, isDark) {
        if (isDark) lerp(album, Color.Black, 0.78f) else Color.White
    }
    val shape = MaterialTheme.shapes.extraLarge
    val revealed: () -> Float = {
        val info = carouselItemDrawInfo
        val range = (info.maxSize - info.minSize).coerceAtLeast(1f)
        ((info.size - info.minSize) / range).coerceIn(0f, 1f)
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .maskClip(shape)
            .maskBorder(BorderStroke(1.dp, album.copy(alpha = if (isDark) 0.35f else 0.28f)), shape)
            .background(container)
            .combinedClickable(
                onClick = { onSongClick(song) },
                onLongClick = { menuOpen = true },
            )
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(start = 10.dp, end = 10.dp, top = 10.dp)
                .clip(RoundedCornerShape(22.dp))
        ) {
            SmartImage(
                model = song.albumArtUriString,
                contentDescription = song.title,
                targetSize = smartImageTargetSizeFor(artWidth, LocalDensity.current.density),
                isThumbnail = false,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp)
                    .graphicsLayer { alpha = revealed() }
            ) {
                FilledIconButton(
                    onClick = { menuOpen = true },
                    modifier = Modifier.size(38.dp),
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = lerp(album, Color.Black, 0.55f).copy(alpha = 0.82f),
                        contentColor = Color.White,
                    ),
                ) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = stringResource(R.string.cd_player_more_options), modifier = Modifier.size(20.dp))
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(text = { Text(stringResource(R.string.ui_label_play_next)) }, onClick = { menuOpen = false; onPlayNext(song) })
                    DropdownMenuItem(text = { Text(stringResource(R.string.ui_label_add_to_queue)) }, onClick = { menuOpen = false; onAddToQueue(song) })
                    DropdownMenuItem(text = { Text(stringResource(R.string.ui_label_download)) }, onClick = { menuOpen = false; onDownload(song) })
                }
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(QuickPicksFramedFooterHeight)
                .graphicsLayer { alpha = revealed() }
                .padding(start = 16.dp, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = song.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontFamily = GoogleSansRounded,
                    fontWeight = FontWeight.Bold,
                    color = colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = song.displayArtist,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(10.dp))
            FilledIconButton(
                onClick = { onSongClick(song) },
                modifier = Modifier.size(50.dp),
                colors = IconButtonDefaults.filledIconButtonColors(containerColor = playBg, contentColor = playFg),
            ) {
                if (isPlaying) {
                    EqualizerAnimation(
                        modifier = Modifier
                            .width(18.dp)
                            .height(15.dp),
                        color = playFg,
                        barCount = 3,
                    )
                } else {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = stringResource(R.string.cd_play), modifier = Modifier.size(26.dp))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
private fun CarouselItemScope.QuickPicksM3Item(
    song: Song,
    artWidth: Dp,
    isPlaying: Boolean,
    onSongClick: (Song) -> Unit,
    onPlayNext: (Song) -> Unit,
    onAddToQueue: (Song) -> Unit,
    onDownload: (Song) -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .fillMaxSize()
            .maskClip(MaterialTheme.shapes.extraLarge)
            .background(colors.surfaceContainerHigh)
            .combinedClickable(
                onClick = { onSongClick(song) },
                onLongClick = { menuOpen = true },
            )
    ) {
        SmartImage(
            model = song.albumArtUriString,
            contentDescription = song.title,
            // Full-size art: the large item is ~2/3 of the screen wide. This used to request a
            // 128px thumbnail (YouTube mqdefault) and stretch it, which made the cards blurry.
            targetSize = smartImageTargetSizeFor(artWidth, LocalDensity.current.density),
            isThumbnail = false,
            modifier = Modifier.fillMaxSize(),
        )
        // Title fades in as the item grows to its large size and out as it shrinks.
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .graphicsLayer {
                    val info = carouselItemDrawInfo
                    val range = (info.maxSize - info.minSize).coerceAtLeast(1f)
                    alpha = ((info.size - info.minSize) / range).coerceIn(0f, 1f)
                }
                .background(
                    Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f)))
                )
                .padding(start = 14.dp, end = 14.dp, top = 24.dp, bottom = 12.dp)
        ) {
            Text(
                text = song.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = if (isPlaying) colors.primaryContainer else Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = song.artist,
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.8f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (isPlaying) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp)
                    .size(10.dp)
                    .background(colors.primary, MaterialTheme.shapes.extraLarge)
            )
        }
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            DropdownMenuItem(text = { Text(stringResource(R.string.ui_label_play_next)) }, onClick = { menuOpen = false; onPlayNext(song) })
            DropdownMenuItem(text = { Text(stringResource(R.string.ui_label_add_to_queue)) }, onClick = { menuOpen = false; onAddToQueue(song) })
            DropdownMenuItem(text = { Text(stringResource(R.string.ui_label_download)) }, onClick = { menuOpen = false; onDownload(song) })
        }
    }
}
