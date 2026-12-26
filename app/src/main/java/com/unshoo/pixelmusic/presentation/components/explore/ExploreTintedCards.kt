package com.unshoo.pixelmusic.presentation.components.explore

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.ui.res.stringResource
import com.unshoo.pixelmusic.R
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.carousel.HorizontalMultiBrowseCarousel
import androidx.compose.material3.carousel.rememberCarouselState
import androidx.compose.material3.toShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import kotlinx.coroutines.launch
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.unshoo.pixelmusic.presentation.components.SmartImage
import com.unshoo.pixelmusic.presentation.components.SmartImageCompactListTargetSize
import com.unshoo.pixelmusic.presentation.components.SmartImageExploreCardTargetSize
import com.unshoo.pixelmusic.presentation.components.bounceClick
import com.unshoo.pixelmusic.presentation.components.cards.CardPlaybackState
import com.unshoo.pixelmusic.presentation.components.cards.MediaCardData
import com.unshoo.pixelmusic.presentation.components.cards.MediaTrackRow
import com.unshoo.pixelmusic.presentation.components.cards.SectionHeaderAction
import com.unshoo.pixelmusic.presentation.components.cards.SharedEqualizerIcon
import com.unshoo.pixelmusic.presentation.components.cards.SharedSectionHeader
import com.unshoo.pixelmusic.presentation.components.cards.rememberSharedCardPalette
import com.unshoo.pixelmusic.presentation.screens.podcast.PodcastCardColors
import androidx.compose.ui.unit.lerp
import androidx.compose.runtime.staticCompositionLocalOf
import com.unshoo.pixelmusic.data.preferences.AlbumArtPaletteStyle
import com.unshoo.pixelmusic.presentation.utils.CardColorExtractor
import com.unshoo.pixelmusic.ui.theme.LocalPixelMusicDarkTheme
import com.unshoo.pixelmusic.ui.theme.GoogleSansRounded

/**
 * One entry on an Explore card: what the card shows and whether it is the track now loaded
 * in the player. Callers map their feed models onto this so every card style shares one shape.
 */
@Immutable
data class ExploreCardItem(
    override val key: String,
    override val title: String,
    override val subtitle: String,
    override val artworkUrl: String?,
    override val badge: String? = null,
    /** This entry is the player's current item. */
    val isCurrent: Boolean = false,
    /** Current and actually playing (not paused). */
    val isPlaying: Boolean = false,
) : MediaCardData

private val RailGap = 8.dp
private val RailPadding = PaddingValues(horizontal = 16.dp)

@Composable
private fun screenWidth(): Dp = LocalConfiguration.current.screenWidthDp.dp

/**
 * The album-art palette style chosen in Settings (the player's colours). Explore provides it so
 * its cards are coloured the same way as the player and mini player.
 */
val LocalExplorePaletteStyle = staticCompositionLocalOf { AlbumArtPaletteStyle.default }

/**
 * Card colours from the artwork, built like the player's via the shared
 * [com.unshoo.pixelmusic.presentation.components.cards.ArtworkCardPaletteCache] so Home and
 * Explore never recompute the same `(colour, style, isDark)` scheme twice.
 */
@Composable
private fun rememberExploreCardColors(artworkUrl: String?): PodcastCardColors {
    val palette = rememberSharedCardPalette(
        artworkUrl = artworkUrl,
        style = LocalExplorePaletteStyle.current,
    )
    return remember(palette) {
        PodcastCardColors(palette.container, palette.content, palette.subContent, palette.accent, palette.onAccent)
    }
}

/**
 * Warms the colour cache for artwork that is about to appear, so cards scrolled into view
 * already have their colour. Extraction runs off the main thread, a few at a time.
 */
suspend fun prefetchExploreCardColors(context: android.content.Context, artworkUrls: List<String>) {
    kotlinx.coroutines.coroutineScope {
        artworkUrls.distinct().forEach { url ->
            if (CardColorExtractor.peekColorArgb(url) == null) {
                launch { CardColorExtractor.extractColorArgb(context, url) }
            }
        }
    }
}

/** 0 at rest, 1 while the card is the player's current item: one animation drives every corner. */
@Composable
private fun rememberCurrentProgress(isCurrent: Boolean): Float {
    val t by animateFloatAsState(
        targetValue = if (isCurrent) 1f else 0f,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "currentProgress",
    )
    return t
}

/** Small "now playing" badge drawn in a card's corner. */
@Composable
private fun NowPlayingBadge(
    colors: PodcastCardColors,
    modifier: Modifier = Modifier,
    isPlaying: Boolean = true,
) {
    // Shared lightweight equalizer on an accent chip so it reads over artwork.
    Box(
        modifier = modifier
            .size(width = 30.dp, height = 26.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(colors.accent),
        contentAlignment = Alignment.Center,
    ) {
        SharedEqualizerIcon(
            modifier = Modifier.size(width = 14.dp, height = 12.dp),
            color = colors.onAccent,
            isPlaying = isPlaying,
        )
    }
}

@Composable
private fun CardTitle(
    text: String,
    color: Color,
    size: Float,
    maxLines: Int = 1,
    modifier: Modifier = Modifier,
    minLines: Int = 1,
    weight: FontWeight = FontWeight.Bold,
) {
    Text(
        text = text,
        color = color,
        fontFamily = GoogleSansRounded,
        fontWeight = weight,
        fontSize = size.sp,
        lineHeight = (size * 1.12f).sp,
        letterSpacing = (-0.01f * size).sp,
        maxLines = maxLines,
        minLines = minLines,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

@Composable
private fun CardSubtitle(text: String, color: Color, size: Float = 13f, modifier: Modifier = Modifier) {
    if (text.isBlank()) return
    Text(
        text = text,
        color = color,
        fontFamily = GoogleSansRounded,
        fontWeight = FontWeight.Normal,
        fontSize = size.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

@Composable
private fun Artwork(
    url: String?,
    title: String,
    shape: androidx.compose.ui.graphics.Shape,
    colors: PodcastCardColors,
    modifier: Modifier = Modifier,
    large: Boolean = false,
) {
    if (url.isNullOrBlank()) {
        Box(modifier.clip(shape).background(colors.accent.copy(alpha = 0.25f)), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Album, contentDescription = null, tint = colors.content.copy(alpha = 0.6f))
        }
    } else {
        SmartImage(
            model = url,
            contentDescription = title,
            contentScale = ContentScale.Crop,
            shape = shape,
            targetSize = if (large) SmartImageExploreCardTargetSize else SmartImageCompactListTargetSize,
            placeholderResId = 0,
            errorResId = 0,
            modifier = modifier,
        )
    }
}

// ---------------------------------------------------------------------------------------------
// Stacked track pages ("Because you listened", "Jump back in", "Favorites to revisit")
// ---------------------------------------------------------------------------------------------

/**
 * Horizontal pages of up to four tinted track rows. The first and last row of a page carry the
 * page's rounded ends; the row now playing turns into a pill with round artwork.
 */
@Composable
fun ExploreTrackStackRail(
    items: List<ExploreCardItem>,
    onItemClick: (Int) -> Unit,
    onItemLongClick: ((Int) -> Unit)? = null,
    modifier: Modifier = Modifier,
    rowsPerPage: Int = 4,
) {
    val pages = remember(items, rowsPerPage) { items.withIndex().chunked(rowsPerPage) }
    val pageWidth = minOf(screenWidth() * 0.9f, 470.dp)
    LazyRow(
        modifier = modifier.padding(top = 11.dp),
        contentPadding = RailPadding,
        horizontalArrangement = Arrangement.spacedBy(RailGap),
    ) {
        itemsIndexed(pages, key = { _, page -> "stack_page_${page.first().value.key}" }, contentType = { _, _ -> "stack_page" }) { _, page ->
            // Lightweight shared row (no fake Song allocation or global download-state subscription).
            Column(modifier = Modifier.width(pageWidth), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                page.forEachIndexed { rowIndex, (index, item) ->
                    val onMore = onItemLongClick?.let { handler -> { handler(index) } }
                    MediaTrackRow(
                        item = item,
                        playback = CardPlaybackState(isCurrent = item.isCurrent, isPlaying = item.isPlaying),
                        isFirst = rowIndex == 0,
                        isLast = rowIndex == page.lastIndex,
                        onClick = { onItemClick(index) },
                        onMoreClick = onMore,
                    )
                }
            }
        }
    }
}

@Composable
internal fun ExploreStackTrackRow(
    item: ExploreCardItem,
    isFirst: Boolean,
    isLast: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    rowHeight: Dp = 62.dp,
    artSize: Dp = 46.dp,
    firstCorner: Dp = 22.dp,
    background: Color? = null,
    roundArt: Boolean = false,
    /** Colours of the card the row sits on; its text then matches that card, not its own art. */
    palette: PodcastCardColors? = null,
) {
    val haptics = LocalHapticFeedback.current
    val tinted = rememberExploreCardColors(item.artworkUrl)
    val scheme = MaterialTheme.colorScheme
    // Rows sit on one quiet surface so a page reads as a list, not a stack of coloured bars;
    // the row now playing takes its artwork colour.
    val colors = palette ?: if (background != null || item.isCurrent) tinted else PodcastCardColors(
        scheme.surfaceContainer, scheme.onSurface, scheme.onSurfaceVariant, scheme.primary, scheme.onPrimary,
    )
    val pill = rowHeight / 2
    val t = rememberCurrentProgress(item.isCurrent)
    val top = lerp(if (isFirst) firstCorner else 5.dp, pill, t)
    val bottom = lerp(if (isLast) 22.dp else 5.dp, pill, t)
    val artCorner = if (roundArt) artSize / 2 else lerp(10.dp, artSize / 2, t)
    val rowFill = background ?: colors.container
    val shape = RoundedCornerShape(topStart = top, topEnd = top, bottomEnd = bottom, bottomStart = bottom)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(rowHeight)
            .clip(shape)
            .background(rowFill)
            .bounceClick(
                scaleDown = 0.97f,
                onLongClick = onLongClick?.let { action ->
                    {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        action()
                    }
                },
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                },
            )
            .padding(start = (rowHeight - artSize) / 2, end = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(11.dp),
    ) {
        Artwork(item.artworkUrl, item.title, RoundedCornerShape(artCorner), colors, Modifier.size(artSize))
        Column(modifier = Modifier.weight(1f)) {
            CardTitle(item.title, colors.content, 15f, weight = FontWeight.SemiBold)
            CardSubtitle(item.subtitle, colors.subContent, size = 12.5f)
        }
        if (item.isCurrent) NowPlayingBadge(colors, isPlaying = item.isPlaying)
        // The tap plays; the oval ⋮ opens the song's info sheet, like the other song lists.
        if (onLongClick != null) {
            Box(
                modifier = Modifier
                    .size(width = 40.dp, height = 32.dp)
                    .clip(CircleShape)
                    .background(colors.content.copy(alpha = 0.10f))
                    .bounceClick(scaleDown = 0.9f) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onLongClick()
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.MoreVert,
                    contentDescription = "More options for ${item.title}",
                    tint = colors.content,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Vinyl mix cards ("Mixes to explore")
// ---------------------------------------------------------------------------------------------

@Composable
fun ExploreVinylMixRail(
    items: List<ExploreCardItem>,
    onItemClick: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val cardWidth = (screenWidth() * 0.48f).coerceIn(177.dp, 246.dp)
    LazyRow(
        modifier = modifier.padding(top = 11.dp),
        contentPadding = RailPadding,
        horizontalArrangement = Arrangement.spacedBy(RailGap),
    ) {
        itemsIndexed(items, key = { _, it -> "mix_${it.key}" }, contentType = { _, _ -> "vinyl_mix" }) { index, item ->
            ExploreVinylMixCard(item, Modifier.width(cardWidth)) { onItemClick(index) }
        }
    }
}

@Composable
fun ExploreVinylMixCard(item: ExploreCardItem, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    val colors = rememberExploreCardColors(item.artworkUrl)
    val shape = rememberPlayingShape(item.isCurrent, rest = 28.dp to 14.dp, active = 32.dp to 12.dp)

    // Flat zero-shadow M3 Expressive vinyl sleeve card with peeking cached record.
    Column(
        modifier = modifier
            .clip(shape)
            .background(colors.container)
            .bounceClick(scaleDown = 0.97f) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 14.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1.48f),
        ) {
            VinylDisc(
                labelColor = colors.accent,
                ringColor = colors.container,
                spinning = item.isPlaying,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight(0.92f)
                    .aspectRatio(1f),
            )
            Artwork(
                url = item.artworkUrl,
                title = item.title,
                shape = RoundedCornerShape(topStart = 12.dp, bottomStart = 12.dp, topEnd = 10.dp, bottomEnd = 10.dp),
                colors = colors,
                large = true,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .fillMaxHeight()
                    .aspectRatio(1f),
            )
            if (item.isCurrent) {
                NowPlayingBadge(
                    colors = colors,
                    modifier = Modifier.align(Alignment.TopStart).padding(6.dp),
                    isPlaying = item.isPlaying,
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                CardTitle(item.title, colors.content, 17f, maxLines = 1, weight = FontWeight.Bold)
                Spacer(Modifier.height(2.dp))
                CardSubtitle(item.subtitle, colors.subContent, size = 12f)
            }
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(colors.content),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (item.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (item.isPlaying) "Pause" else "Play",
                    tint = colors.container,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

/**
 * Cached grooved vinyl record: groove geometry is built once in drawWithCache and only
 * rotationZ animates on the GPU while playing (zero recompositions, zero drop shadows).
 */
@Composable
private fun VinylDisc(
    labelColor: Color,
    ringColor: Color,
    spinning: Boolean,
    modifier: Modifier = Modifier,
) {
    val spin = if (spinning) {
        rememberInfiniteTransition(label = "vinyl").animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(4200, easing = LinearEasing)),
            label = "vinylAngle",
        )
    } else null
    val vinyl = Color(0xFF1C1F1E)
    val rim = Color(0xFF2E3432)
    val groove = Color(0xFF343B38)
    val sheen = Color.White.copy(alpha = 0.09f)
    val hole = Color(0xFF111312)
    Spacer(
        modifier = modifier
            .graphicsLayer { rotationZ = spin?.value ?: 0f }
            .drawWithCache {
                val r = size.minDimension / 2f
                val step = 3.2.dp.toPx()
                val stroke = Stroke(width = 0.6.dp.toPx())
                val radii = buildList {
                    var ring = r - step * 1.1f
                    while (ring > r * 0.43f) {
                        add(ring)
                        ring -= step
                    }
                }
                val rimRadius = r - 0.5.dp.toPx()
                val arcTopLeft = Offset(size.width / 2f - r, size.height / 2f - r)
                val arcSize = androidx.compose.ui.geometry.Size(r * 2f, r * 2f)
                onDrawBehind {
                    drawCircle(vinyl, r)
                    drawCircle(rim, rimRadius, style = stroke)
                    for (ring in radii) {
                        drawCircle(groove, ring, style = stroke)
                    }
                    drawArc(
                        color = sheen,
                        startAngle = -58f,
                        sweepAngle = 46f,
                        useCenter = true,
                        topLeft = arcTopLeft,
                        size = arcSize,
                    )
                    drawArc(
                        color = sheen,
                        startAngle = 122f,
                        sweepAngle = 46f,
                        useCenter = true,
                        topLeft = arcTopLeft,
                        size = arcSize,
                    )
                    drawCircle(ringColor, r * 0.39f)
                    drawCircle(labelColor, r * 0.33f)
                    drawCircle(hole, r * 0.075f)
                }
            },
    )
}

/** Asymmetric "leaf" card shape; the corners swap emphasis while the card is playing. */
@Composable
private fun rememberPlayingShape(
    isCurrent: Boolean,
    rest: Pair<Dp, Dp>,
    active: Pair<Dp, Dp>,
): RoundedCornerShape {
    val t = rememberCurrentProgress(isCurrent)
    val big = lerp(rest.first, active.first, t)
    val small = lerp(rest.second, active.second, t)
    return RoundedCornerShape(topStart = big, topEnd = small, bottomEnd = big, bottomStart = small)
}

// ---------------------------------------------------------------------------------------------
// Tinted media tiles ("Fresh finds", "Albums for you", "New releases")
// ---------------------------------------------------------------------------------------------

/**
 * Material 3 Expressive multi-browse carousel for Albums / New releases / From your library.
 * Zero shadows; items smoothly mask-clip as the user scrolls.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExploreTintedTileRail(
    items: List<ExploreCardItem>,
    onItemClick: (Int) -> Unit,
    onItemLongClick: ((Int) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) return
    val tileWidth = (screenWidth() * 0.44f).coerceIn(158.dp, 212.dp)
    if (items.size == 1) {
        Box(modifier = modifier.padding(top = 11.dp, start = 16.dp, end = 16.dp)) {
            ExploreTintedTile(
                item = items[0],
                modifier = Modifier.width(tileWidth),
                onLongClick = onItemLongClick?.let { { it(0) } },
                onClick = { onItemClick(0) },
            )
        }
        return
    }
    val carouselState = rememberCarouselState { items.size }
    val tileShape = remember { RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp, bottomStart = 14.dp, bottomEnd = 14.dp) }
    HorizontalMultiBrowseCarousel(
        state = carouselState,
        preferredItemWidth = tileWidth,
        itemSpacing = RailGap,
        contentPadding = RailPadding,
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 11.dp),
    ) { index ->
        val item = items[index]
        ExploreTintedTile(
            item = item,
            modifier = Modifier
                .fillMaxWidth()
                .maskClip(tileShape),
            onLongClick = onItemLongClick?.let { { it(index) } },
            onClick = { onItemClick(index) },
        )
    }
}

@Composable
fun ExploreTintedTile(
    item: ExploreCardItem,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val colors = rememberExploreCardColors(item.artworkUrl)
    val t = rememberCurrentProgress(item.isCurrent)
    val top = lerp(24.dp, 30.dp, t)
    val bottom = lerp(11.dp, 30.dp, t)
    val shape = RoundedCornerShape(topStart = top, topEnd = top, bottomEnd = bottom, bottomStart = bottom)

    Column(
        modifier = modifier
            .clip(shape)
            .background(colors.container)
            .bounceClick(
                scaleDown = 0.97f,
                onLongClick = onLongClick?.let { action ->
                    {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        action()
                    }
                },
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                },
            ),
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f)) {
            Artwork(item.artworkUrl, item.title, RoundedCornerShape(0.dp), colors, Modifier.fillMaxSize(), large = true)
            if (item.badge != null) {
                Surface(
                    shape = CircleShape,
                    color = colors.accent,
                    modifier = Modifier.align(Alignment.TopStart).padding(8.dp),
                ) {
                    Text(
                        item.badge,
                        color = colors.onAccent,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 0.6.sp,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                    )
                }
            }
            if (item.isCurrent) NowPlayingBadge(colors, Modifier.align(Alignment.TopEnd).padding(8.dp), isPlaying = item.isPlaying)
        }
        Column(Modifier.padding(start = 13.dp, end = 13.dp, top = 10.dp, bottom = 13.dp)) {
            CardTitle(item.title, colors.content, 15f, weight = FontWeight.SemiBold)
            Spacer(Modifier.height(3.dp))
            CardSubtitle(item.subtitle, colors.subContent)
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Speed Dial
// ---------------------------------------------------------------------------------------------

/**
 * Pages of three: one tall card on the left and two short ones stacked on the right, with a
 * shuffle tile closing the last page.
 */
@Composable
fun ExploreSpeedDial(
    items: List<ExploreCardItem>,
    onItemClick: (Int) -> Unit,
    onShuffleClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    // null marks the shuffle tile.
    val slots: List<IndexedValue<ExploreCardItem>?> = remember(items, onShuffleClick != null) {
        items.withIndex().toList() + if (onShuffleClick != null) listOf(null) else emptyList()
    }
    val pages = remember(slots) { slots.chunked(3) }
    val pageWidth = minOf(screenWidth() * 0.92f, 460.dp)
    val rowHeight = 80.dp
    val gap = 5.dp

    LazyRow(
        modifier = modifier.padding(top = 11.dp),
        contentPadding = RailPadding,
        horizontalArrangement = Arrangement.spacedBy(RailGap),
    ) {
        itemsIndexed(pages, key = { i, _ -> "speed_page_$i" }, contentType = { _, _ -> "speed_page" }) { _, page ->
            Row(
                modifier = Modifier.width(pageWidth).height(rowHeight * 2 + gap),
                horizontalArrangement = Arrangement.spacedBy(gap),
            ) {
                val tall = page.getOrNull(0)
                Box(Modifier.weight(1.03f).fillMaxHeight()) {
                    if (tall == null) {
                        SpeedDialShuffleTile(Modifier.fillMaxSize(), onShuffleClick)
                    } else {
                        SpeedDialTallTile(tall.value, Modifier.fillMaxSize()) { onItemClick(tall.index) }
                    }
                }
                Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(gap)) {
                    for (slot in 1..2) {
                        if (slot >= page.size) {
                            Spacer(Modifier.weight(1f))
                            continue
                        }
                        val entry = page[slot]
                        val tileModifier = Modifier.fillMaxWidth().weight(1f)
                        if (entry == null) {
                            SpeedDialShuffleTile(tileModifier, onShuffleClick)
                        } else {
                            SpeedDialSmallTile(entry.value, tileModifier) { onItemClick(entry.index) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SpeedDialTallTile(item: ExploreCardItem, modifier: Modifier, onClick: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    val colors = rememberExploreCardColors(item.artworkUrl)
    val t = rememberCurrentProgress(item.isCurrent)
    val start = lerp(24.dp, 36.dp, t)
    val end = lerp(8.dp, 10.dp, t)
    val shape = RoundedCornerShape(topStart = start, bottomStart = start, topEnd = end, bottomEnd = end)
    Column(
        modifier = modifier
            .clip(shape)
            .background(colors.container)
            .bounceClick(scaleDown = 0.97f) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            },
    ) {
        Box(Modifier.fillMaxWidth().weight(1f)) {
            Artwork(item.artworkUrl, item.title, RoundedCornerShape(0.dp), colors, Modifier.fillMaxSize(), large = true)
            if (item.isCurrent) NowPlayingBadge(colors, Modifier.align(Alignment.TopEnd).padding(8.dp), isPlaying = item.isPlaying)
        }
        Column(Modifier.padding(horizontal = 12.dp, vertical = 7.dp)) {
            CardTitle(item.title, colors.content, 15f)
            CardSubtitle(item.subtitle, colors.subContent, size = 11.5f)
        }
    }
}

@Composable
private fun SpeedDialSmallTile(item: ExploreCardItem, modifier: Modifier, onClick: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    val colors = rememberExploreCardColors(item.artworkUrl)
    val pill = 40.dp
    val t = rememberCurrentProgress(item.isCurrent)
    val tl = lerp(9.dp, pill, t)
    val tr = lerp(22.dp, pill, t)
    val br = lerp(16.dp, pill, t)
    val bl = lerp(9.dp, pill, t)
    val art = lerp(8.dp, 34.dp, t)
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(topStart = tl, topEnd = tr, bottomEnd = br, bottomStart = bl))
            .background(colors.container)
            .bounceClick(scaleDown = 0.97f) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .padding(6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Artwork(item.artworkUrl, item.title, RoundedCornerShape(art), colors, Modifier.fillMaxHeight().aspectRatio(1f))
        Column(Modifier.weight(1f)) {
            CardTitle(item.title, colors.content, 14f, maxLines = 2)
            CardSubtitle(item.subtitle, colors.subContent, size = 11f)
        }
    }
}

@Composable
private fun SpeedDialShuffleTile(modifier: Modifier, onClick: (() -> Unit)?) {
    val haptics = LocalHapticFeedback.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(topStart = 9.dp, topEnd = 22.dp, bottomEnd = 16.dp, bottomStart = 9.dp))
            .background(MaterialTheme.colorScheme.tertiaryContainer)
            .bounceClick(scaleDown = 0.95f) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick?.invoke()
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            Icons.Rounded.Casino,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onTertiaryContainer,
            modifier = Modifier.size(30.dp),
        )
        Text(
            "Shuffle",
            color = MaterialTheme.colorScheme.onTertiaryContainer,
            fontFamily = GoogleSansRounded,
            fontWeight = FontWeight.SemiBold,
            fontSize = 14.sp,
        )
    }
}

// ---------------------------------------------------------------------------------------------
// Section header (title, optional subtitle, "Play all" pill or arrow pill)
// ---------------------------------------------------------------------------------------------

/** What the pill on the right of a section header does. */
sealed interface ExploreHeaderAction {
    val onClick: () -> Unit

    /** "▶ Play all" pill, used by the stacked track sections. */
    data class PlayAll(override val onClick: () -> Unit) : ExploreHeaderAction

    /** Arrow-only pill that opens the whole shelf. */
    data class SeeAll(override val onClick: () -> Unit) : ExploreHeaderAction
}

@Composable
fun ExploreShelfHeader(
    title: String,
    subtitle: String? = null,
    action: ExploreHeaderAction? = null,
    modifier: Modifier = Modifier,
) {
    val sharedAction = when (action) {
        is ExploreHeaderAction.PlayAll -> SectionHeaderAction.Label(
            text = "Play all",
            onClick = action.onClick,
            withPlayIcon = true,
        )
        is ExploreHeaderAction.SeeAll -> SectionHeaderAction.Arrow(
            onClick = action.onClick,
            contentDescription = "See all in $title",
        )
        null -> null
    }
    SharedSectionHeader(
        title = title,
        subtitle = subtitle,
        action = sharedAction,
        modifier = modifier,
    )
}

// ---------------------------------------------------------------------------------------------
// Quick Picks cards (text and play button on the left, artwork on the right)
// ---------------------------------------------------------------------------------------------

@Composable
fun ExplorePickRail(
    items: List<ExploreCardItem>,
    onItemClick: (Int) -> Unit,
    onItemLongClick: ((Int) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val cardWidth = (screenWidth() * 0.7f).coerceIn(255.dp, 380.dp)
    LazyRow(
        modifier = modifier.padding(top = 11.dp),
        contentPadding = RailPadding,
        horizontalArrangement = Arrangement.spacedBy(RailGap),
    ) {
        itemsIndexed(items, key = { _, it -> "pick_${it.key}" }, contentType = { _, _ -> "pick_card" }) { index, item ->
            ExplorePickCard(item, Modifier.width(cardWidth), onItemLongClick?.let { { it(index) } }) { onItemClick(index) }
        }
    }
}

@Composable
private fun ExplorePickCard(item: ExploreCardItem, modifier: Modifier, onLongClick: (() -> Unit)?, onClick: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    val colors = rememberExploreCardColors(item.artworkUrl)
    val t = rememberCurrentProgress(item.isCurrent)
    // At rest the card has the asymmetric reference corners; while it is the current track
    // every corner rounds to the same large radius.
    val big = lerp(26.dp, 28.dp, t)
    val small = lerp(12.dp, 28.dp, t)
    Row(
        modifier = modifier
            .height(160.dp)
            .clip(RoundedCornerShape(topStart = big, topEnd = small, bottomEnd = big, bottomStart = small))
            .background(colors.container)
            .bounceClick(
                scaleDown = 0.97f,
                onLongClick = onLongClick?.let { action ->
                    {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        action()
                    }
                },
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                },
            ),
    ) {
        Column(
            modifier = Modifier
                .weight(0.51f)
                .fillMaxHeight()
                .padding(start = 15.dp, top = 17.dp, end = 11.dp, bottom = 14.dp),
        ) {
            CardTitle(item.title, colors.content, 22f, maxLines = 3)
            Spacer(Modifier.height(4.dp))
            CardSubtitle(item.subtitle, colors.subContent)
            Spacer(Modifier.weight(1f))
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(15.dp))
                    .background(colors.content),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (item.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (item.isPlaying) "Pause" else "Play",
                    tint = colors.container,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
        Box(Modifier.weight(0.49f).fillMaxHeight()) {
            Artwork(item.artworkUrl, item.title, RoundedCornerShape(0.dp), colors, Modifier.fillMaxSize(), large = true)
            if (item.isCurrent) NowPlayingBadge(colors, Modifier.align(Alignment.TopEnd).padding(8.dp), isPlaying = item.isPlaying)
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Artists (plain circles with the name below)
// ---------------------------------------------------------------------------------------------

/**
 * M3 Expressive Artists rail using alternating expressive shapes (Circle, Cookie9Sided,
 * Clover4Leaf, Cookie12Sided) with flat tonal fallbacks and zero drop shadows.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExploreArtistCircleRail(
    items: List<ExploreCardItem>,
    onItemClick: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    val cookie9 = MaterialShapes.Cookie9Sided.toShape()
    val clover = MaterialShapes.Clover4Leaf.toShape()
    val cookie12 = MaterialShapes.Cookie12Sided.toShape()
    val artistShapes = remember(cookie9, clover, cookie12) {
        listOf(CircleShape, cookie9, clover, cookie12)
    }
    LazyRow(
        modifier = modifier.padding(top = 12.dp),
        contentPadding = RailPadding,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        itemsIndexed(items, key = { _, it -> "artist_${it.key}" }, contentType = { _, _ -> "artist_circle" }) { index, item ->
            val avatarShape = artistShapes[index % artistShapes.size]
            Column(
                modifier = Modifier
                    .width(92.dp)
                    .bounceClick(scaleDown = 0.95f) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onItemClick(index)
                    },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (item.artworkUrl.isNullOrBlank()) {
                    Box(
                        modifier = Modifier
                            .size(88.dp)
                            .clip(avatarShape)
                            .background(MaterialTheme.colorScheme.secondaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = item.title.take(1).uppercase(),
                            fontFamily = GoogleSansRounded,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 28.sp,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                } else {
                    SmartImage(
                        model = item.artworkUrl,
                        contentDescription = item.title,
                        contentScale = ContentScale.Crop,
                        shape = avatarShape,
                        targetSize = SmartImageCompactListTargetSize,
                        placeholderResId = 0,
                        errorResId = 0,
                        crossfadeDurationMillis = 0,
                        modifier = Modifier.size(88.dp),
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = item.title,
                    color = MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.labelLarge,
                    fontFamily = GoogleSansRounded,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// From the community (playlist header with a play button, then its first tracks)
// ---------------------------------------------------------------------------------------------

@Immutable
data class ExploreCommunityCard(
    val header: ExploreCardItem,
    val tracks: List<ExploreCardItem>,
)

@Composable
fun ExploreCommunityRail(
    cards: List<ExploreCommunityCard>,
    onPlayClick: (Int) -> Unit,
    onTrackClick: (card: Int, track: Int) -> Unit,
    modifier: Modifier = Modifier,
    onTrackMoreClick: ((card: Int, track: Int) -> Unit)? = null,
    onCardClick: ((card: Int) -> Unit)? = null,
) {
    val cardWidth = minOf(screenWidth() * 0.91f, 385.dp)
    LazyRow(
        modifier = modifier.padding(top = 11.dp),
        contentPadding = RailPadding,
        horizontalArrangement = Arrangement.spacedBy(RailGap),
    ) {
        itemsIndexed(cards, key = { _, it -> "community_${it.header.key}" }, contentType = { _, _ -> "community_card" }) { cardIndex, card ->
            ExploreCommunityCardView(
                card, Modifier.width(cardWidth), { onPlayClick(cardIndex) },
                onTrackMoreClick?.let { more -> { t: Int -> more(cardIndex, t) } },
                onCardClick?.let { open -> { open(cardIndex) } },
            ) { onTrackClick(cardIndex, it) }
        }
    }
}

@Composable
private fun ExploreCommunityCardView(
    card: ExploreCommunityCard,
    modifier: Modifier,
    onPlayClick: () -> Unit,
    onTrackMoreClick: ((Int) -> Unit)?,
    onCardClick: (() -> Unit)?,
    onTrackClick: (Int) -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val colors = rememberExploreCardColors(card.header.artworkUrl)
    val rowTint = if (LocalPixelMusicDarkTheme.current) Color.White.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.41f)
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(27.dp))
            .background(colors.container)
            .padding(14.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp)
                .clip(RoundedCornerShape(20.dp))
                .then(
                    if (onCardClick != null) Modifier.bounceClick(scaleDown = 0.98f) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onCardClick()
                    } else Modifier
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Artwork(card.header.artworkUrl, card.header.title, RoundedCornerShape(19.dp), colors, Modifier.size(76.dp), large = true)
            Column(Modifier.weight(1f)) {
                CardTitle(card.header.title, colors.content, 19f, maxLines = 2)
                Spacer(Modifier.height(4.dp))
                CardSubtitle(card.header.subtitle, colors.subContent)
            }
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(colors.content)
                    .bounceClick(scaleDown = 0.92f) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onPlayClick()
                    },
                contentAlignment = Alignment.Center,
            ) {
                val action = stringResource(if (card.header.isPlaying) R.string.cd_pause else R.string.cd_play)
                Icon(
                    if (card.header.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = "$action ${card.header.title}",
                    tint = colors.container,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            card.tracks.forEachIndexed { index, track ->
                ExploreStackTrackRow(
                    item = track,
                    isFirst = index == 0,
                    isLast = index == card.tracks.lastIndex,
                    onClick = { onTrackClick(index) },
                    onLongClick = onTrackMoreClick?.let { { it(index) } },
                    rowHeight = 52.dp,
                    artSize = 38.dp,
                    firstCorner = 15.dp,
                    background = rowTint,
                    palette = colors,
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// "See all" sheet: the whole shelf as track rows
// ---------------------------------------------------------------------------------------------

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun ExploreListSheet(
    title: String,
    items: List<ExploreCardItem>,
    roundArt: Boolean,
    onItemClick: (Int) -> Unit,
    onDismiss: () -> Unit,
    onItemMoreClick: ((Int) -> Unit)? = null,
) {
    androidx.compose.material3.ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp,
    ) {
        Text(
            text = title,
            color = MaterialTheme.colorScheme.onSurface,
            fontFamily = GoogleSansRounded,
            fontWeight = FontWeight.Bold,
            fontSize = 22.sp,
            letterSpacing = (-0.4).sp,
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 16.dp),
        )
        androidx.compose.foundation.lazy.LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            itemsIndexed(items, key = { _, it -> "sheet_${it.key}" }) { index, item ->
                ExploreStackTrackRow(
                    item = item,
                    isFirst = index == 0,
                    isLast = index == items.lastIndex,
                    onClick = { onItemClick(index) },
                    onLongClick = onItemMoreClick?.let { { it(index) } },
                    roundArt = roundArt,
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Category chips: plain surface chips; only the selected one is filled
// ---------------------------------------------------------------------------------------------

@Composable
fun ExploreCategoryChips(
    categories: List<String>,
    labelFor: @Composable (String) -> String,
    selected: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    val scheme = MaterialTheme.colorScheme
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = RailPadding,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        itemsIndexed(categories, key = { _, it -> it }, contentType = { _, _ -> "chip" }) { _, category ->
            val isSelected = category.equals(selected, ignoreCase = true)
            val bg = if (isSelected) scheme.secondaryContainer else scheme.surfaceContainerHigh
            val fg = if (isSelected) scheme.onSecondaryContainer else scheme.onSurfaceVariant
            Text(
                text = labelFor(category),
                color = fg,
                fontFamily = GoogleSansRounded,
                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                fontSize = 14.sp,
                maxLines = 1,
                modifier = Modifier
                    .clip(RoundedCornerShape(18.dp))
                    .background(bg)
                    .bounceClick(scaleDown = 0.95f) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelect(category)
                    }
                    .padding(horizontal = 13.dp, vertical = 8.dp),
            )
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Square carousel cards (category song shelves): artwork inset in a card of its own colour,
// title and artist underneath with a round play button, like Home's Square Carousel.
// ---------------------------------------------------------------------------------------------

/** Material 3 Expressive carousel for Fresh Finds and category song shelves (zero shadows). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExploreSquareCardRail(
    items: List<ExploreCardItem>,
    onItemClick: (Int) -> Unit,
    onItemLongClick: ((Int) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) return
    val artSize = (screenWidth() * 0.42f).coerceIn(148.dp, 196.dp)
    if (items.size == 1) {
        Box(modifier = modifier.padding(top = 11.dp, start = 16.dp, end = 16.dp)) {
            ExploreSquareCard(items[0], artSize, onItemLongClick?.let { { it(0) } }) { onItemClick(0) }
        }
        return
    }
    val carouselState = rememberCarouselState { items.size }
    val cardShape = remember { RoundedCornerShape(24.dp) }
    HorizontalMultiBrowseCarousel(
        state = carouselState,
        preferredItemWidth = artSize + 16.dp,
        itemSpacing = 10.dp,
        contentPadding = RailPadding,
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 11.dp),
    ) { index ->
        ExploreSquareCard(
            item = items[index],
            artSize = artSize,
            onLongClick = onItemLongClick?.let { { it(index) } },
            modifier = Modifier.maskClip(cardShape),
        ) { onItemClick(index) }
    }
}

@Composable
private fun ExploreSquareCard(item: ExploreCardItem, artSize: Dp, onLongClick: (() -> Unit)?, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    val colors = rememberExploreCardColors(item.artworkUrl)
    val t = rememberCurrentProgress(item.isCurrent)
    Column(
        modifier = modifier
            .width(artSize + 16.dp)
            .clip(RoundedCornerShape(lerp(24.dp, 28.dp, t)))
            .background(colors.container)
            .bounceClick(
                scaleDown = 0.97f,
                onLongClick = onLongClick?.let { action ->
                    {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        action()
                    }
                },
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                },
            )
            .padding(8.dp),
    ) {
        Artwork(item.artworkUrl, item.title, RoundedCornerShape(lerp(18.dp, 22.dp, t)), colors, Modifier.size(artSize), large = true)
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 6.dp, top = 8.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                CardTitle(item.title, colors.content, 14.5f, weight = FontWeight.SemiBold)
                CardSubtitle(item.subtitle, colors.subContent, size = 12f)
            }
            Spacer(Modifier.width(6.dp))
            Box(
                modifier = Modifier.size(38.dp).clip(CircleShape).background(colors.accent),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (item.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (item.isPlaying) "Pause" else "Play",
                    tint = colors.onAccent,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Video cards ("Music videos for you"): a wide thumbnail inside a pastel card, like the
// podcast episode cards, with the title and artist underneath.
// ---------------------------------------------------------------------------------------------

@Composable
fun ExploreVideoCardRail(
    items: List<ExploreCardItem>,
    onItemClick: (Int) -> Unit,
    onItemLongClick: ((Int) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val thumbWidth = (screenWidth() * 0.66f).coerceIn(230.dp, 320.dp)
    LazyRow(
        modifier = modifier.padding(top = 11.dp),
        contentPadding = RailPadding,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        itemsIndexed(items, key = { _, it -> "video_${it.key}" }, contentType = { _, _ -> "video_card" }) { index, item ->
            ExploreVideoCard(item, thumbWidth, onItemLongClick?.let { { it(index) } }) { onItemClick(index) }
        }
    }
}

@Composable
private fun ExploreVideoCard(item: ExploreCardItem, thumbWidth: Dp, onLongClick: (() -> Unit)?, onClick: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    val colors = rememberExploreCardColors(item.artworkUrl)
    Column(
        modifier = Modifier
            .width(thumbWidth + 16.dp)
            .clip(RoundedCornerShape(26.dp))
            .background(colors.container)
            .bounceClick(
                scaleDown = 0.97f,
                onLongClick = onLongClick?.let { action ->
                    {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        action()
                    }
                },
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                },
            )
            .padding(8.dp),
    ) {
        Box(Modifier.width(thumbWidth).aspectRatio(16f / 9f)) {
            Artwork(item.artworkUrl, item.title, RoundedCornerShape(18.dp), colors, Modifier.fillMaxSize(), large = true)
            Surface(
                shape = CircleShape,
                color = colors.accent,
                modifier = Modifier.align(Alignment.BottomStart).padding(8.dp).size(34.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        if (item.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (item.isPlaying) "Pause" else "Play",
                        tint = colors.onAccent,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
        Column(Modifier.padding(start = 6.dp, end = 6.dp, top = 9.dp, bottom = 4.dp)) {
            CardTitle(item.title, colors.content, 15f, weight = FontWeight.SemiBold)
            Spacer(Modifier.height(2.dp))
            CardSubtitle(item.subtitle, colors.subContent, size = 12.5f)
        }
    }
}
