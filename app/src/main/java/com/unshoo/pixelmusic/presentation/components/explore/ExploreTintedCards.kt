package com.unshoo.pixelmusic.presentation.components.explore

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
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
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.res.stringResource
import com.unshoo.pixelmusic.R
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.carousel.CarouselDefaults
import androidx.compose.material3.carousel.HorizontalMultiBrowseCarousel
import androidx.compose.material3.carousel.rememberCarouselState
import androidx.compose.material3.toShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.ColorProducer
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.unshoo.pixelmusic.presentation.components.SmartImage
import com.unshoo.pixelmusic.presentation.components.SmartImageBuckets
import com.unshoo.pixelmusic.presentation.components.SmartImageIntermediateBucket
import com.unshoo.pixelmusic.presentation.components.SmartImageListBucket
import com.unshoo.pixelmusic.presentation.components.cards.rememberSharedCardPaletteState
import com.unshoo.pixelmusic.presentation.components.SmartImageCompactListTargetSize
import com.unshoo.pixelmusic.presentation.components.SmartImageExploreCardTargetSize
import com.unshoo.pixelmusic.presentation.components.bounceClick
import com.unshoo.pixelmusic.presentation.components.cards.CardPlaybackState
import com.unshoo.pixelmusic.presentation.components.cards.CardPalette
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
import com.unshoo.pixelmusic.ui.theme.ExpressiveSprings
import com.unshoo.pixelmusic.ui.theme.GoogleSansRounded
import com.unshoo.pixelmusic.ui.theme.LocalPixelMusicDarkTheme
import com.unshoo.pixelmusic.ui.theme.MinimalShadows
import com.unshoo.pixelmusic.ui.theme.optionalShadow
import com.unshoo.pixelmusic.ui.theme.rememberMinimalShadow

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
    /** True when the entry represents an artist (circular portrait in mixed shelves / sheets). */
    val isArtist: Boolean = false,
) : MediaCardData

@Immutable
data class ExploreArtistShowcaseItem(
    val artist: ExploreCardItem,
    val tracks: List<ExploreCardItem>,
    val isLoadingTracks: Boolean = false,
)

private object ExploreCardShapes {
    val Zero = androidx.compose.ui.graphics.RectangleShape
    val Art12 = RoundedCornerShape(12.dp)
    val Art18 = RoundedCornerShape(18.dp)
    val Card24 = RoundedCornerShape(24.dp)
    val Card26 = RoundedCornerShape(26.dp)
    val ArtistShowcaseLeft = RoundedCornerShape(topStart = 26.dp, bottomStart = 26.dp, topEnd = 8.dp, bottomEnd = 8.dp)
    val ArtistTrackTop = RoundedCornerShape(topStart = 6.dp, topEnd = 22.dp, bottomEnd = 6.dp, bottomStart = 6.dp)
    val ArtistTrackMid = RoundedCornerShape(6.dp)
    val ArtistTrackBottom = RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomEnd = 22.dp, bottomStart = 6.dp)
    val ArtistTrackSingle = RoundedCornerShape(topStart = 6.dp, topEnd = 22.dp, bottomEnd = 22.dp, bottomStart = 6.dp)
}

/** Press-morphing corner radius using M3 Expressive spatial spring (zero shadows). */
@Composable
private fun rememberExpressiveCorner(
    interactionSource: MutableInteractionSource,
    rest: Dp = 26.dp,
    pressed: Dp = 18.dp,
    active: Dp = 30.dp,
    isCurrent: Boolean = false,
): Dp {
    val isPressed by interactionSource.collectIsPressedAsState()
    val target = when {
        isPressed -> pressed
        isCurrent -> active
        else -> rest
    }
    val animated by animateDpAsState(
        targetValue = target,
        animationSpec = spring(
            dampingRatio = ExpressiveSprings.FastSpatialDampingRatio,
            stiffness = ExpressiveSprings.FastSpatialStiffness,
        ),
        label = "expressiveCorner",
    )
    return animated
}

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
 * Card colours from the artwork, built off-thread via the shared Material HCT
 * [com.unshoo.pixelmusic.presentation.components.cards.ArtworkCardPaletteCache] so Home,
 * Explore, Library, and Podcasts stay rich and vibrant without main-thread scheme solving.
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

/** 0 at rest, 1 while the card is the player's current item: one animation drives every corner. */
@Composable
private fun rememberCurrentProgress(isCurrent: Boolean): Float =
    rememberCurrentProgressState(isCurrent).value

@Composable
private fun rememberCurrentProgressState(isCurrent: Boolean) =
    animateFloatAsState(
        targetValue = if (isCurrent) 1f else 0f,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "currentProgress",
    )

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
            .background(colors.accent, RoundedCornerShape(10.dp)),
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
        Box(modifier.background(colors.accent.copy(alpha = 0.25f), shape), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Album, contentDescription = null, tint = colors.content.copy(alpha = 0.6f))
        }
    } else {
        ArtworkImage(url, title, shape, modifier, if (large) SmartImageExploreCardTargetSize else SmartImageCompactListTargetSize)
    }
}

@Composable
private fun ArtworkImage(
    url: String,
    title: String,
    shape: androidx.compose.ui.graphics.Shape,
    modifier: Modifier,
    targetSize: coil.size.Size,
) {
    SmartImage(
        model = url,
        contentDescription = title,
        contentScale = ContentScale.Crop,
        shape = shape,
        targetSize = targetSize,
        placeholderResId = 0,
        errorResId = 0,
        crossfadeDurationMillis = 0,
        modifier = modifier,
    )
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
    val scheme = MaterialTheme.colorScheme
    // Rows sit on one quiet surface so a page reads as a list, not a stack of coloured bars;
    // the row now playing takes its artwork colour.
    val colors = palette ?: if (background != null || item.isCurrent) {
        rememberExploreCardColors(item.artworkUrl)
    } else PodcastCardColors(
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
            .background(rowFill, shape)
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
        if (item.isCurrent) {
            SharedEqualizerIcon(
                isPlaying = item.isPlaying,
                color = colors.accent,
                modifier = Modifier.size(width = 16.dp, height = 14.dp),
            )
        }
        // The tap plays; the oval ⋮ opens the song's info sheet, like the other song lists.
        if (onLongClick != null) {
            Box(
                modifier = Modifier
                    .size(width = 40.dp, height = 32.dp)
                    .background(colors.content.copy(alpha = 0.10f), CircleShape)
                    .bounceClick(scaleDown = 0.9f) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onLongClick()
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.MoreVert,
                    contentDescription = stringResource(R.string.ui_label_dynamic_more_options_for_1_s, item.title),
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
    onItemPlayClick: ((Int) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val cardWidth = (screenWidth() * 0.54f).coerceIn(188.dp, 248.dp)
    LazyRow(
        modifier = modifier.padding(top = 11.dp),
        contentPadding = RailPadding,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        itemsIndexed(items, key = { _, it -> "mix_${it.key}" }, contentType = { _, _ -> "vinyl_mix" }) { index, item ->
            ExploreVinylMixCard(
                item = item,
                modifier = Modifier.width(cardWidth),
                onPlayClick = onItemPlayClick?.let { handler -> { handler(index) } },
                onClick = { onItemClick(index) },
            )
        }
    }
}

@Composable
fun ExploreVinylMixCard(
    item: ExploreCardItem,
    modifier: Modifier = Modifier,
    onPlayClick: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val colors = rememberExploreCardColors(item.artworkUrl)
    val t = rememberCurrentProgress(item.isCurrent)
    val playMorph = rememberCurrentProgress(item.isPlaying)
    val shape = if (item.isCurrent) RoundedCornerShape(lerp(24.dp, 28.dp, t)) else ExploreCardShapes.Card24
    val playCorner = lerp(20.dp, 12.dp, playMorph)
    val playShape = if (playMorph == 0f) CircleShape else RoundedCornerShape(playCorner)

    // Minimalist matte M3 Expressive vinyl card: rounded container, square rounded sleeve on
    // the left, flat grooved record with container-tinted center label peeking on the right,
    // and an optional shape-morphing play/pause button over the right disc side.
    Column(
        modifier = modifier
            .background(colors.container, shape)
            .bounceClick(scaleDown = 0.97f) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .padding(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 16.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1.36f),
        ) {
            VinylDisc(
                labelColor = colors.container,
                spinning = item.isPlaying,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight(0.84f)
                    .aspectRatio(1f),
            )
            Artwork(
                url = item.artworkUrl,
                title = item.title,
                shape = ExploreCardShapes.Art18,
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
                    modifier = Modifier.align(Alignment.TopStart).padding(8.dp),
                    isPlaying = item.isPlaying,
                )
            }
            if (onPlayClick != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 2.dp, bottom = 2.dp)
                        .size(40.dp)
                        .background(colors.accent, playShape)
                        .bounceClick(scaleDown = 0.88f) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onPlayClick()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (item.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = stringResource(if (item.isPlaying) R.string.ui_label_dynamic_pause_1_s else R.string.ui_label_dynamic_play_1_s, item.title),
                        tint = colors.onAccent,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        CardTitle(item.title, colors.content, 17f, maxLines = 1, weight = FontWeight.Bold)
        Spacer(Modifier.height(3.dp))
        CardSubtitle(item.subtitle, colors.subContent, size = 13f)
    }
}

/**
 * Minimalist matte grooved vinyl record: drawn once in drawWithCache and rotated solely on
 * the GPU via graphicsLayer when playing (zero recompositions, zero drop shadows).
 */
@Composable
private fun VinylDisc(
    labelColor: Color,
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
    val vinylBody = Color(0xFF1B1B1D)
    val grooveColor = Color(0xFF2B2B2E)
    val spinHighlight = Color.White.copy(alpha = 0.055f)
    Spacer(
        modifier = modifier
            .graphicsLayer { rotationZ = spin?.value ?: 0f }
            .drawWithCache {
                val r = size.minDimension / 2f
                val grooveStroke = Stroke(width = 1.dp.toPx())
                val grooveRadii = floatArrayOf(r * 0.86f, r * 0.71f, r * 0.56f)
                val labelRadius = r * 0.36f
                val holeRadius = r * 0.125f
                val arcTopLeft = Offset(size.width / 2f - r * 0.78f, size.height / 2f - r * 0.78f)
                val arcSize = Size(r * 1.56f, r * 1.56f)
                val glintStroke = Stroke(width = 1.2.dp.toPx())
                onDrawBehind {
                    drawCircle(vinylBody, r)
                    for (ring in grooveRadii) {
                        drawCircle(grooveColor, ring, style = grooveStroke)
                    }
                    if (spinning) {
                        drawArc(
                            color = spinHighlight,
                            startAngle = -55f,
                            sweepAngle = 42f,
                            useCenter = false,
                            topLeft = arcTopLeft,
                            size = arcSize,
                            style = glintStroke,
                        )
                    }
                    drawCircle(labelColor, labelRadius)
                    drawCircle(vinylBody, holeRadius)
                }
            },
    )
}

// ---------------------------------------------------------------------------------------------
// Tinted media tiles ("Fresh finds", "Albums for you", "New releases")
// ---------------------------------------------------------------------------------------------

/**
 * Material 3 Expressive multi-browse carousel for Albums, New releases, and From your library:
 * displays 2 equal full-size cards plus 1 narrow pill-shaped peeking card (48–56dp) using
 * [HorizontalMultiBrowseCarousel] with free-flowing `noSnapFlingBehavior()` (no snap jerk or
 * slow spring creep after finger lift), draw-phase text fade on the pill edge, no
 * `BoxWithConstraints` subcomposition, no double clip, and zero shadows.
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
    val density = LocalDensity.current
    val minSmallWidth = 48.dp
    val maxSmallWidth = 56.dp
    val targetSmallWidth = 52.dp
    val itemSpacing = 10.dp
    val availableWidth = (screenWidth() - 32.dp).coerceAtLeast(180.dp)
    val tileWidth = ((availableWidth - targetSmallWidth - itemSpacing * 2f) / 2f)
        .coerceIn(128.dp, 212.dp)
    // Use the unmasked width once per shelf. Never change Coil keys as the pill grows.
    val tilePx = with(density) { tileWidth.roundToPx() }
    val artSize = when {
        tilePx <= SmartImageBuckets.LIST_ROW_PX -> SmartImageListBucket
        tilePx <= SmartImageBuckets.INTERMEDIATE_PX -> SmartImageIntermediateBucket
        else -> SmartImageExploreCardTargetSize
    }
    if (items.size <= 2) {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .padding(top = 11.dp, start = 16.dp, end = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(itemSpacing),
        ) {
            items.forEachIndexed { index, item ->
                ExploreTintedTile(
                    item = item,
                    artworkSize = artSize,
                    modifier = Modifier.width(tileWidth),
                    onLongClick = onItemLongClick?.let { { it(index) } },
                    onClick = { onItemClick(index) },
                )
            }
        }
        return
    }
    val pillMaskShape = remember { RoundedCornerShape(28.dp) }
    val tileHeight = tileWidth + maxOf(62.dp, (62f * density.fontScale).dp)
    val carouselState = rememberCarouselState { items.size }
    // Free spline deceleration without snap handoff jerk or slow spring creep after finger lift.
    val flingBehavior = CarouselDefaults.noSnapFlingBehavior()

    HorizontalMultiBrowseCarousel(
        state = carouselState,
        preferredItemWidth = tileWidth,
        itemSpacing = itemSpacing,
        flingBehavior = flingBehavior,
        minSmallItemWidth = minSmallWidth,
        maxSmallItemWidth = maxSmallWidth,
        contentPadding = RailPadding,
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 11.dp)
            .height(tileHeight),
    ) { index ->
        val item = items[index]
        ExploreTintedTile(
            item = item,
            artworkSize = artSize,
            boundedHeight = true,
            applyOwnClip = false,
            modifier = Modifier
                .fillMaxSize()
                // 28dp corners render as rounded squares on full cards and full stadium
                // pill caps once collapsed to the 48–56dp peeking width.
                .maskClip(pillMaskShape),
            textModifier = Modifier.graphicsLayer {
                val info = carouselItemDrawInfo
                val width = info.size
                val fullWidth = info.maxSize.coerceAtLeast(1f)
                alpha = when {
                    width >= fullWidth * 0.82f -> 1f
                    width <= fullWidth * 0.58f -> 0f
                    else -> (width / fullWidth - 0.58f) / 0.24f
                }
            },
            onLongClick = onItemLongClick?.let { { it(index) } },
            onClick = { onItemClick(index) },
        )
    }
}

/**
 * Full-bleed curved rounded tile card used in [ExploreTintedTileRail] (distinct from
 * inset-art `ExploreSquareCard`). Minimal shadow on standalone tiles (disabled on low-end
 * devices and in Performance Mode); masked carousel tiles stay shadow-free.
 */
@Composable
fun ExploreTintedTile(
    item: ExploreCardItem,
    modifier: Modifier = Modifier,
    textModifier: Modifier = Modifier,
    boundedHeight: Boolean = false,
    applyOwnClip: Boolean = true,
    artworkSize: coil.size.Size = SmartImageExploreCardTargetSize,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val palette = rememberSharedCardPaletteState(item.artworkUrl, LocalExplorePaletteStyle.current)
    val surfaceModifier = if (applyOwnClip) {
        val progress = rememberCurrentProgressState(item.isCurrent)
        val density = LocalDensity.current
        val cardShadow = rememberMinimalShadow(MinimalShadows.Card)
        val cardShadowPx = remember(cardShadow, density) { with(density) { cardShadow.toPx() } }
        modifier.graphicsLayer {
            shape = if (progress.value == 0f) ExploreCardShapes.Card26
                else RoundedCornerShape(lerp(26.dp, 30.dp, progress.value))
            clip = true
            shadowElevation = cardShadowPx
            if (cardShadowPx > 0f) {
                ambientShadowColor = com.unshoo.pixelmusic.ui.theme.SoftAmbientColor
                spotShadowColor = com.unshoo.pixelmusic.ui.theme.SoftSpotColor
            }
        }
    } else modifier

    Column(
        modifier = surfaceModifier
            .drawBehind { drawRect(palette.value.container) }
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
        val artworkBoxModifier = if (boundedHeight) {
            Modifier.fillMaxWidth().weight(1f)
        } else {
            Modifier.fillMaxWidth().aspectRatio(1f)
        }
        Box(artworkBoxModifier) {
            val url = item.artworkUrl
            if (!url.isNullOrBlank()) {
                ArtworkImage(url, item.title, ExploreCardShapes.Zero, Modifier.fillMaxSize(), artworkSize)
            }
            if (url.isNullOrBlank() || item.badge != null || item.isCurrent) {
                TileOverlays(item, palette)
            }
        }
        Column(
            modifier = textModifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 14.dp, top = 11.dp, bottom = 14.dp),
        ) {
            Text(
                text = item.title,
                color = ColorProducer { palette.value.content },
                fontFamily = GoogleSansRounded,
                fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp,
                lineHeight = 18.sp,
                letterSpacing = (-0.15).sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = item.subtitle.ifBlank { " " },
                color = ColorProducer { palette.value.subContent },
                fontFamily = GoogleSansRounded,
                fontWeight = FontWeight.Normal,
                fontSize = 12.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun BoxScope.TileOverlays(
    item: ExploreCardItem,
    palette: State<CardPalette>,
) {
    val p = palette.value
    val colors = PodcastCardColors(p.container, p.content, p.subContent, p.accent, p.onAccent)
    if (item.artworkUrl.isNullOrBlank()) {
        Artwork(null, item.title, ExploreCardShapes.Zero, colors, Modifier.fillMaxSize())
    }
    if (item.badge != null) {
        Surface(
            shape = CircleShape,
            color = colors.accent,
            shadowElevation = 0.dp,
            tonalElevation = 0.dp,
            modifier = Modifier.align(Alignment.TopStart).padding(10.dp),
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
    if (item.isCurrent) {
        NowPlayingBadge(colors, Modifier.align(Alignment.TopEnd).padding(10.dp), isPlaying = item.isPlaying)
    }
}

/**
 * M3 Expressive header for "Similar to {artist}" shelves: artist avatar (morphable shape),
 * strapline eyebrow + artist title, and connected Radio / Shuffle / See All buttons.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExploreSimilarShelfHeader(
    strapline: String,
    title: String,
    artistThumbnailUrl: String?,
    onArtistClick: () -> Unit,
    onRadioClick: () -> Unit,
    onShuffleClick: () -> Unit,
    onSeeAllClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    val scheme = MaterialTheme.colorScheme
    val cookie = MaterialShapes.Cookie9Sided.toShape()
    val colors = rememberExploreCardColors(artistThumbnailUrl)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(18.dp))
                .bounceClick(scaleDown = 0.97f) {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onArtistClick()
                }
                .padding(vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (!artistThumbnailUrl.isNullOrBlank()) {
                Artwork(
                    url = artistThumbnailUrl,
                    title = title,
                    shape = cookie,
                    colors = colors,
                    modifier = Modifier.size(44.dp),
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(cookie)
                        .background(scheme.secondaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = title.take(1).uppercase(),
                        fontFamily = GoogleSansRounded,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 18.sp,
                        color = scheme.onSecondaryContainer,
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = strapline,
                    style = MaterialTheme.typography.labelMedium,
                    fontFamily = GoogleSansRounded,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    fontFamily = GoogleSansRounded,
                    fontWeight = FontWeight.Bold,
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        FilledIconButton(
            onClick = {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onRadioClick()
            },
            shape = CircleShape,
            colors = IconButtonDefaults.filledIconButtonColors(
                containerColor = colors.container,
                contentColor = colors.content,
            ),
            modifier = Modifier.size(40.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Radio,
                contentDescription = stringResource(R.string.ui_label_dynamic_start_1_s_radio, title),
                modifier = Modifier.size(20.dp),
            )
        }
        FilledTonalIconButton(
            onClick = {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onShuffleClick()
            },
            shape = CircleShape,
            colors = IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = scheme.surfaceContainerHigh,
                contentColor = scheme.onSurface,
            ),
            modifier = Modifier.size(40.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Shuffle,
                contentDescription = stringResource(R.string.ui_label_dynamic_shuffle_1_s, title),
                modifier = Modifier.size(20.dp),
            )
        }
        if (onSeeAllClick != null) {
            FilledTonalIconButton(
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSeeAllClick()
                },
                shape = CircleShape,
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = scheme.surfaceContainerHigh,
                    contentColor = scheme.secondary,
                ),
                modifier = Modifier.size(40.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = stringResource(R.string.ui_label_dynamic_see_all_in_1_s, title),
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

/**
 * M3 Expressive mixed rail for "Similar to {artist}" shelves: combines expressive artist profile
 * cards (alternating MaterialShapes + connected Radio & Shuffle buttons) alongside curved
 * full-bleed playlist/album cards with quick play triggers at identical height. Zero shadows.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExploreMixedRail(
    items: List<ExploreCardItem>,
    onItemClick: (Int) -> Unit,
    onArtistRadioClick: ((Int) -> Unit)? = null,
    onArtistShuffleClick: ((Int) -> Unit)? = null,
    onItemPlayClick: ((Int) -> Unit)? = null,
    onItemLongClick: ((Int) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) return
    val cookie9 = MaterialShapes.Cookie9Sided.toShape()
    val clover = MaterialShapes.Clover4Leaf.toShape()
    val cookie12 = MaterialShapes.Cookie12Sided.toShape()
    val artistShapes = remember(cookie9, clover, cookie12) {
        listOf(cookie9, CircleShape, clover, cookie12)
    }
    val cardWidth = (screenWidth() * 0.43f).coerceIn(156.dp, 198.dp)
    val cardHeight = 224.dp

    val shadowsEnabled = com.unshoo.pixelmusic.ui.theme.LocalShadowsEnabled.current
    LazyRow(
        modifier = modifier.padding(top = 12.dp),
        contentPadding = if (shadowsEnabled) {
            PaddingValues(start = 16.dp, end = 16.dp, top = 1.dp, bottom = 2.dp)
        } else {
            RailPadding
        },
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        itemsIndexed(
            items,
            key = { _, it -> "mixed_${if (it.isArtist) "artist" else "media"}_${it.key}" },
            contentType = { _, it -> if (it.isArtist) "mixed_artist" else "mixed_tile" },
        ) { index, item ->
            if (item.isArtist) {
                ExploreSimilarArtistCard(
                    item = item,
                    avatarShape = artistShapes[index % artistShapes.size],
                    modifier = Modifier.width(cardWidth).height(cardHeight),
                    onClick = { onItemClick(index) },
                    onRadioClick = { (onArtistRadioClick ?: onItemClick)(index) },
                    onShuffleClick = { (onArtistShuffleClick ?: onItemClick)(index) },
                )
            } else {
                ExploreSimilarMediaCard(
                    item = item,
                    modifier = Modifier.width(cardWidth).height(cardHeight),
                    onClick = { onItemClick(index) },
                    onPlayClick = onItemPlayClick?.let { handler -> { handler(index) } },
                    onLongClick = onItemLongClick?.let { handler -> { handler(index) } },
                )
            }
        }
    }
}

@Composable
private fun ExploreSimilarArtistCard(
    item: ExploreCardItem,
    avatarShape: androidx.compose.ui.graphics.Shape,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onRadioClick: () -> Unit,
    onShuffleClick: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val colors = rememberExploreCardColors(item.artworkUrl)
    val interaction = remember { MutableInteractionSource() }
    val isPressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.96f else 1f,
        animationSpec = spring(
            dampingRatio = ExpressiveSprings.FastSpatialDampingRatio,
            stiffness = ExpressiveSprings.FastSpatialStiffness,
        ),
        label = "similarArtistScale",
    )
    val corner = rememberExpressiveCorner(interaction, rest = 26.dp, pressed = 18.dp, active = 30.dp, isCurrent = item.isCurrent)
    val artistShape = RoundedCornerShape(corner)
    val cardShadow = rememberMinimalShadow(MinimalShadows.Card)

    Column(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .optionalShadow(cardShadow, artistShape)
            .clip(artistShape)
            .background(colors.container)
            .clickable(
                interactionSource = interaction,
                indication = androidx.compose.foundation.LocalIndication.current,
            ) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (item.artworkUrl.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .size(100.dp)
                    .clip(avatarShape)
                    .background(colors.accent.copy(alpha = 0.22f)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = item.title.take(1).uppercase(),
                    fontFamily = GoogleSansRounded,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 34.sp,
                    color = colors.content,
                )
            }
        } else {
            Artwork(
                url = item.artworkUrl,
                title = item.title,
                shape = avatarShape,
                colors = colors,
                large = true,
                modifier = Modifier.size(100.dp),
            )
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = item.title,
            color = colors.content,
            fontFamily = GoogleSansRounded,
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp,
            lineHeight = 17.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = item.subtitle,
            color = colors.subContent,
            fontFamily = GoogleSansRounded,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.weight(1f))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilledIconButton(
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onRadioClick()
                },
                shape = RoundedCornerShape(14.dp),
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = colors.accent,
                    contentColor = colors.onAccent,
                ),
                modifier = Modifier.weight(1f).height(34.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Radio,
                    contentDescription = stringResource(R.string.ui_label_dynamic_radio_for_1_s, item.title),
                    modifier = Modifier.size(17.dp),
                )
            }
            FilledTonalIconButton(
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onShuffleClick()
                },
                shape = RoundedCornerShape(14.dp),
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = colors.content.copy(alpha = 0.14f),
                    contentColor = colors.content,
                ),
                modifier = Modifier.weight(1f).height(34.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Shuffle,
                    contentDescription = stringResource(R.string.ui_label_dynamic_shuffle_1_s, item.title),
                    modifier = Modifier.size(17.dp),
                )
            }
        }
    }
}

@Composable
private fun ExploreSimilarMediaCard(
    item: ExploreCardItem,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onPlayClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
) {
    val haptics = LocalHapticFeedback.current
    val colors = rememberExploreCardColors(item.artworkUrl)
    val t = rememberCurrentProgress(item.isCurrent)
    val shape = if (item.isCurrent) RoundedCornerShape(lerp(26.dp, 30.dp, t)) else ExploreCardShapes.Card26
    val cardShadow = rememberMinimalShadow(MinimalShadows.Card)

    Column(
        modifier = modifier
            .optionalShadow(cardShadow, shape)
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
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            Artwork(
                url = item.artworkUrl,
                title = item.title,
                shape = ExploreCardShapes.Zero,
                colors = colors,
                large = true,
                modifier = Modifier.fillMaxSize(),
            )
            if (onPlayClick != null) {
                FilledIconButton(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onPlayClick()
                    },
                    shape = CircleShape,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = colors.accent,
                        contentColor = colors.onAccent,
                    ),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                        .size(34.dp)
                        .then(
                            if (item.isPlaying) {
                                val pauseDescription = stringResource(R.string.ui_label_dynamic_pause_1_s, item.title)
                                Modifier.semantics { contentDescription = pauseDescription }
                            } else {
                                Modifier
                            }
                        ),
                ) {
                    if (item.isPlaying) {
                        SharedEqualizerIcon(
                            isPlaying = true,
                            color = colors.onAccent,
                            modifier = Modifier.size(width = 15.dp, height = 13.dp),
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = stringResource(R.string.ui_label_dynamic_play_1_s, item.title),
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }
            }
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 12.dp),
        ) {
            Text(
                text = item.title,
                color = colors.content,
                fontFamily = GoogleSansRounded,
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.5.sp,
                lineHeight = 17.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = item.subtitle.ifBlank { " " },
                color = if (item.subtitle.isBlank()) Color.Transparent else colors.subContent,
                fontFamily = GoogleSansRounded,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Speed Dial
// ---------------------------------------------------------------------------------------------

/**
 * Speed Dial using the exact same grouped showcase layout as "Artists for You":
 * each page pairs a tinted hero card on the left with up to 3 segmented tonal rows on the right
 * (with a Shuffle action card closing a sparse final group when available).
 */
@Composable
fun ExploreSpeedDial(
    items: List<ExploreCardItem>,
    onItemClick: (Int) -> Unit,
    onShuffleClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) return
    val groups = remember(items) { items.withIndex().chunked(4) }
    val cardWidth = minOf(screenWidth() * 0.87f, 368.dp)

    LazyRow(
        modifier = modifier.padding(top = 11.dp),
        contentPadding = RailPadding,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        itemsIndexed(
            groups,
            key = { _, group -> "speed_group_${group.first().value.key}" },
            contentType = { _, _ -> "speed_dial_group" },
        ) { groupIndex, group ->
            val heroEntry = group.first()
            val rowEntries = group.drop(1)
            val isLastGroup = groupIndex == groups.lastIndex
            ExploreGroupedShowcaseCard(
                hero = heroEntry.value,
                rows = rowEntries.map { it.value },
                showHeroSubtitle = true,
                isLoadingRows = false,
                trailingShuffleClick = if (isLastGroup && rowEntries.size < 3) onShuffleClick else null,
                modifier = Modifier.width(cardWidth),
                onHeroClick = { onItemClick(heroEntry.index) },
                onRowClick = { rowIdx -> onItemClick(rowEntries[rowIdx].index) },
            )
        }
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
            text = stringResource(R.string.ui_label_play_all),
            onClick = action.onClick,
            withPlayIcon = true,
        )
        is ExploreHeaderAction.SeeAll -> SectionHeaderAction.Arrow(
            onClick = action.onClick,
            contentDescription = stringResource(R.string.ui_label_dynamic_see_all_in_1_s, title),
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
    val progress = rememberCurrentProgressState(item.isCurrent)
    Row(
        modifier = modifier
            .height(160.dp)
            .graphicsLayer {
                // Animate the existing clip without recomposing the text and artwork.
                val t = progress.value
                val big = lerp(26.dp, 28.dp, t)
                val small = lerp(12.dp, 28.dp, t)
                shape = RoundedCornerShape(topStart = big, topEnd = small, bottomEnd = big, bottomStart = small)
                clip = true
            }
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
                    .background(colors.content, RoundedCornerShape(15.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (item.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (item.isPlaying) stringResource(R.string.ui_label_pause) else stringResource(R.string.ui_label_play),
                    tint = colors.container,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
        Box(Modifier.weight(0.49f).fillMaxHeight()) {
            Artwork(item.artworkUrl, item.title, androidx.compose.ui.graphics.RectangleShape, colors, Modifier.fillMaxSize(), large = true)
            if (item.isCurrent) NowPlayingBadge(colors, Modifier.align(Alignment.TopEnd).padding(8.dp), isPlaying = item.isPlaying)
        }
    }
}

/**
 * Grouped "Artists for You" showcase rail: each page pairs a tinted rounded artist card on the
 * left with a grouped vertical stack of up to 3 neutral track rows on the right.
 */
@Composable
fun ExploreArtistShowcaseRail(
    items: List<ExploreArtistShowcaseItem>,
    onArtistClick: (Int) -> Unit,
    onTrackClick: (artistIndex: Int, trackIndex: Int) -> Unit,
    onArtistRadioClick: ((Int) -> Unit)? = null,
    onArtistShuffleClick: ((Int) -> Unit)? = null,
    onTrackLongClick: ((artistIndex: Int, trackIndex: Int) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) return
    val cardWidth = minOf(screenWidth() * 0.87f, 368.dp)
    LazyRow(
        modifier = modifier.padding(top = 11.dp),
        contentPadding = RailPadding,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        itemsIndexed(
            items,
            key = { index, it -> "artist_showcase_${it.artist.key}_$index" },
            contentType = { _, _ -> "artist_showcase" },
        ) { artistIndex, entry ->
            ExploreGroupedShowcaseCard(
                hero = entry.artist,
                rows = entry.tracks,
                showHeroSubtitle = false,
                isLoadingRows = entry.isLoadingTracks,
                onHeroRadioClick = onArtistRadioClick?.let { handler -> { handler(artistIndex) } },
                onHeroShuffleClick = onArtistShuffleClick?.let { handler -> { handler(artistIndex) } },
                modifier = Modifier.width(cardWidth),
                onHeroClick = { onArtistClick(artistIndex) },
                onRowClick = { trackIndex -> onTrackClick(artistIndex, trackIndex) },
                onRowLongClick = onTrackLongClick?.let { handler -> { trackIndex: Int -> handler(artistIndex, trackIndex) } },
            )
        }
    }
}

/**
 * Grouped showcase rail for artist spotlight shelves ("You might like · {artist}") matching the
 * exact Speed Dial / Artists for You layout: chunks items in their original YouTube Music order
 * into groups of 4 (tinted hero card on the left + up to 3 segmented tonal rows on the right),
 * with no duplicate artist hero card/controls (owned by the shelf header) and a standalone tinted
 * hero tile if a single trailing item remains (never a sparse stretched box). Zero shadows.
 */
@Composable
fun ExploreArtistFeatureRail(
    items: List<ExploreCardItem>,
    onItemClick: (Int) -> Unit,
    onShuffleClick: (() -> Unit)? = null,
    onItemLongClick: ((Int) -> Unit)? = null,
    isItemLongClickable: ((Int) -> Boolean)? = null,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) return
    val groups = remember(items) { items.withIndex().chunked(4) }
    val cardWidth = minOf(screenWidth() * 0.87f, 368.dp)
    val soloWidth = (cardWidth * 0.42f).coerceIn(146.dp, 168.dp)

    val shadowsEnabled = com.unshoo.pixelmusic.ui.theme.LocalShadowsEnabled.current
    LazyRow(
        modifier = modifier.padding(top = 12.dp),
        contentPadding = if (shadowsEnabled) {
            PaddingValues(start = 16.dp, end = 16.dp, top = 1.dp, bottom = 2.dp)
        } else {
            RailPadding
        },
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        itemsIndexed(
            groups,
            key = { _, group -> "spotlight_group_${group.first().index}_${group.first().value.key}" },
            contentType = { _, group -> if (group.size == 1) "spotlight_solo" else "spotlight_group" },
        ) { groupIndex, group ->
            val heroEntry = group.first()
            val rowEntries = group.drop(1)
            val isLastGroup = groupIndex == groups.lastIndex
            val heroLongClick = if (onItemLongClick != null && (isItemLongClickable?.invoke(heroEntry.index) != false)) {
                { onItemLongClick(heroEntry.index) }
            } else {
                null
            }
            if (rowEntries.isEmpty()) {
                ExploreShowcaseSoloCard(
                    item = heroEntry.value,
                    modifier = Modifier.width(soloWidth).height(196.dp),
                    onClick = { onItemClick(heroEntry.index) },
                    onLongClick = heroLongClick,
                )
            } else {
                ExploreGroupedShowcaseCard(
                    hero = heroEntry.value,
                    rows = rowEntries.map { it.value },
                    showHeroSubtitle = true,
                    isLoadingRows = false,
                    trailingShuffleClick = if (isLastGroup && rowEntries.size < 3) onShuffleClick else null,
                    modifier = Modifier.width(cardWidth),
                    onHeroClick = { onItemClick(heroEntry.index) },
                    onHeroLongClick = heroLongClick,
                    onRowClick = { rowIdx -> onItemClick(rowEntries[rowIdx].index) },
                    onRowLongClick = onItemLongClick?.let { handler ->
                        { rowIdx: Int ->
                            val itemIdx = rowEntries[rowIdx].index
                            if (isItemLongClickable?.invoke(itemIdx) != false) {
                                handler(itemIdx)
                            }
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun ExploreShowcaseSoloCard(
    item: ExploreCardItem,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
) {
    val haptics = LocalHapticFeedback.current
    val colors = rememberExploreCardColors(item.artworkUrl)
    val progress = rememberCurrentProgress(item.isCurrent)
    val cardShape = if (progress == 0f) ExploreCardShapes.Card26 else RoundedCornerShape(lerp(26.dp, 30.dp, progress))
    val artShape = when {
        progress == 0f -> ExploreCardShapes.Art18
        progress == 1f -> CircleShape
        else -> RoundedCornerShape(lerp(18.dp, 68.dp, progress))
    }

    val cardShadow = rememberMinimalShadow(MinimalShadows.Card)

    Column(
        modifier = modifier
            .optionalShadow(cardShadow, cardShape)
            .background(colors.container, cardShape)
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
            .padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(modifier = Modifier.fillMaxWidth().aspectRatio(1f)) {
            if (item.artworkUrl.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(artShape)
                        .background(colors.accent.copy(alpha = 0.22f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = item.title.take(1).uppercase(),
                        fontFamily = GoogleSansRounded,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 36.sp,
                        color = colors.content,
                    )
                }
            } else {
                Artwork(
                    url = item.artworkUrl,
                    title = item.title,
                    shape = artShape,
                    colors = colors,
                    large = true,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        Spacer(Modifier.weight(1f))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
            modifier = Modifier.fillMaxWidth(),
        ) {
            if (item.isCurrent) {
                SharedEqualizerIcon(
                    isPlaying = item.isPlaying,
                    color = colors.accent,
                    modifier = Modifier.size(width = 13.dp, height = 11.dp),
                )
            }
            Text(
                text = item.title,
                color = colors.content,
                fontFamily = GoogleSansRounded,
                fontWeight = FontWeight.Bold,
                fontSize = 14.5.sp,
                lineHeight = 16.sp,
                letterSpacing = (-0.2).sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
        }
        if (item.subtitle.isNotBlank()) {
            Spacer(Modifier.height(1.dp))
            Text(
                text = item.subtitle,
                color = colors.subContent,
                fontFamily = GoogleSansRounded,
                fontSize = 11.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/**
 * Shared M3 Expressive grouped card used by both "Artists for You" and "Speed Dial":
 * tinted rounded hero card on the left paired with up to 3 segmented tonal rows on the right.
 * Zero shadows; playing hero smoothly rounds its portrait and shows a clean bare equalizer.
 */
@Composable
private fun ExploreGroupedShowcaseCard(
    hero: ExploreCardItem,
    rows: List<ExploreCardItem>,
    showHeroSubtitle: Boolean,
    isLoadingRows: Boolean,
    onHeroRadioClick: (() -> Unit)? = null,
    onHeroShuffleClick: (() -> Unit)? = null,
    trailingShuffleClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    onHeroClick: () -> Unit,
    onHeroLongClick: (() -> Unit)? = null,
    onRowClick: (Int) -> Unit,
    onRowLongClick: ((Int) -> Unit)? = null,
) {
    val haptics = LocalHapticFeedback.current
    val colors = rememberExploreCardColors(hero.artworkUrl)
    val scheme = MaterialTheme.colorScheme
    val hasHeroActions = onHeroRadioClick != null || onHeroShuffleClick != null
    val cardHeight = if (hasHeroActions) 218.dp else 196.dp
    val displayedRows = remember(rows) { rows.take(3) }
    val totalRightItems = displayedRows.size + if (trailingShuffleClick != null) 1 else 0
    val heroProgress = rememberCurrentProgress(hero.isCurrent)
    val heroCardShape = if (heroProgress == 0f) {
        ExploreCardShapes.ArtistShowcaseLeft
    } else {
        RoundedCornerShape(
            topStart = lerp(26.dp, 30.dp, heroProgress),
            bottomStart = lerp(26.dp, 30.dp, heroProgress),
            topEnd = lerp(8.dp, 16.dp, heroProgress),
            bottomEnd = lerp(8.dp, 16.dp, heroProgress),
        )
    }
    val heroArtShape = when {
        heroProgress == 0f -> ExploreCardShapes.Art18
        heroProgress == 1f -> CircleShape
        else -> RoundedCornerShape(lerp(18.dp, 68.dp, heroProgress))
    }

    Row(
        modifier = modifier.height(cardHeight),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        // Left: Tinted hero portrait/cover card
        Column(
            modifier = Modifier
                .weight(0.42f)
                .fillMaxHeight()
                .background(colors.container, heroCardShape)
                .bounceClick(
                    scaleDown = 0.97f,
                    onLongClick = onHeroLongClick?.let { action ->
                        {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            action()
                        }
                    },
                ) {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onHeroClick()
                }
                .padding(start = 10.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f),
            ) {
                if (hero.artworkUrl.isNullOrBlank()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(heroArtShape)
                            .background(colors.accent.copy(alpha = 0.22f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = hero.title.take(1).uppercase(),
                            fontFamily = GoogleSansRounded,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 36.sp,
                            color = colors.content,
                        )
                    }
                } else {
                    Artwork(
                        url = hero.artworkUrl,
                        title = hero.title,
                        shape = heroArtShape,
                        colors = colors,
                        large = true,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (hero.isCurrent) {
                    SharedEqualizerIcon(
                        isPlaying = hero.isPlaying,
                        color = colors.accent,
                        modifier = Modifier.size(width = 13.dp, height = 11.dp),
                    )
                }
                Text(
                    text = hero.title,
                    color = colors.content,
                    fontFamily = GoogleSansRounded,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.5.sp,
                    lineHeight = 16.sp,
                    letterSpacing = (-0.2).sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
            }
            if (showHeroSubtitle && hero.subtitle.isNotBlank()) {
                Spacer(Modifier.height(1.dp))
                Text(
                    text = hero.subtitle,
                    color = colors.subContent,
                    fontFamily = GoogleSansRounded,
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
            }
            if (hasHeroActions) {
                Spacer(Modifier.height(7.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (onHeroRadioClick != null) {
                        FilledIconButton(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onHeroRadioClick()
                            },
                            shape = if (hero.isCurrent) CircleShape else RoundedCornerShape(12.dp),
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = colors.accent,
                                contentColor = colors.onAccent,
                            ),
                            modifier = Modifier.weight(1f).height(30.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Radio,
                                contentDescription = stringResource(R.string.ui_label_dynamic_radio_for_1_s, hero.title),
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                    if (onHeroShuffleClick != null) {
                        FilledTonalIconButton(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onHeroShuffleClick()
                            },
                            shape = RoundedCornerShape(12.dp),
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = colors.content.copy(alpha = 0.14f),
                                contentColor = colors.content,
                            ),
                            modifier = Modifier.weight(1f).height(30.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Shuffle,
                                contentDescription = stringResource(R.string.ui_label_dynamic_shuffle_1_s, hero.title),
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }
        }

        // Right: Grouped stack of up to 3 rows (or shimmer / trailing shuffle / calm fallback)
        Column(
            modifier = Modifier
                .weight(0.58f)
                .fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            when {
                totalRightItems > 0 -> {
                    displayedRows.forEachIndexed { idx, rowItem ->
                        val isFirst = idx == 0
                        val isLast = idx == totalRightItems - 1
                        val t = rememberCurrentProgress(rowItem.isCurrent)
                        val rowShape = when {
                            rowItem.isCurrent -> RoundedCornerShape(lerp(12.dp, 26.dp, t))
                            totalRightItems == 1 -> ExploreCardShapes.ArtistTrackSingle
                            isFirst -> ExploreCardShapes.ArtistTrackTop
                            isLast -> ExploreCardShapes.ArtistTrackBottom
                            else -> ExploreCardShapes.ArtistTrackMid
                        }
                        val rowColors = if (rowItem.isCurrent) colors else PodcastCardColors(
                            scheme.surfaceContainerHigh,
                            scheme.onSurface,
                            scheme.onSurfaceVariant,
                            scheme.primary,
                            scheme.onPrimary,
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .background(rowColors.container, rowShape)
                                .bounceClick(
                                    scaleDown = 0.97f,
                                    onLongClick = onRowLongClick?.let { handler ->
                                        {
                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                            handler(idx)
                                        }
                                    },
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onRowClick(idx)
                                    },
                                )
                                .padding(start = 8.dp, end = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Artwork(
                                url = rowItem.artworkUrl,
                                title = rowItem.title,
                                shape = if (rowItem.isCurrent || rowItem.isArtist) CircleShape else ExploreCardShapes.Art12,
                                colors = rowColors,
                                modifier = Modifier.size(44.dp),
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.Center,
                            ) {
                                Text(
                                    text = rowItem.title,
                                    color = rowColors.content,
                                    fontFamily = GoogleSansRounded,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 14.sp,
                                    lineHeight = 16.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.height(1.dp))
                                Text(
                                    text = rowItem.subtitle.ifBlank { hero.title },
                                    color = rowColors.subContent,
                                    fontFamily = GoogleSansRounded,
                                    fontWeight = FontWeight.Normal,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (rowItem.isCurrent) {
                                SharedEqualizerIcon(
                                    isPlaying = rowItem.isPlaying,
                                    color = rowColors.accent,
                                    modifier = Modifier.size(width = 14.dp, height = 12.dp),
                                )
                            }
                        }
                    }
                    if (trailingShuffleClick != null) {
                        val shuffleShape = if (totalRightItems == 1) {
                            ExploreCardShapes.ArtistTrackSingle
                        } else {
                            ExploreCardShapes.ArtistTrackBottom
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .background(scheme.tertiaryContainer, shuffleShape)
                                .bounceClick(scaleDown = 0.97f) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    trailingShuffleClick()
                                }
                                .padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Shuffle,
                                contentDescription = null,
                                tint = scheme.onTertiaryContainer,
                                modifier = Modifier.size(22.dp),
                            )
                            Text(
                                text = stringResource(R.string.ui_label_shuffle_all),
                                color = scheme.onTertiaryContainer,
                                fontFamily = GoogleSansRounded,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp,
                            )
                        }
                    }
                }
                isLoadingRows -> {
                    for (idx in 0..2) {
                        val rowShape = when (idx) {
                            0 -> ExploreCardShapes.ArtistTrackTop
                            2 -> ExploreCardShapes.ArtistTrackBottom
                            else -> ExploreCardShapes.ArtistTrackMid
                        }
                        ShimmerBox(
                            shape = rowShape,
                            baseColor = scheme.surfaceContainerHigh,
                            highlightColor = scheme.surfaceContainerHighest,
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                        )
                    }
                }
                else -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .background(scheme.surfaceContainerHigh, ExploreCardShapes.ArtistTrackSingle)
                            .bounceClick(scaleDown = 0.97f) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onHeroClick()
                            }
                            .padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.Start,
                    ) {
                        Text(
                            text = stringResource(R.string.ui_label_explore_artist),
                            color = scheme.onSurface,
                            fontFamily = GoogleSansRounded,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 15.sp,
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = stringResource(R.string.ui_label_open_profile_top_tracks),
                            color = scheme.onSurfaceVariant,
                            fontFamily = GoogleSansRounded,
                            fontSize = 12.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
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
        itemsIndexed(items, key = { index, it -> "artist_${it.key}_$index" }, contentType = { _, _ -> "artist_circle" }) { index, item ->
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
            .background(colors.container, RoundedCornerShape(27.dp))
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
                    .background(colors.content, CircleShape)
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
                    roundArt = roundArt || item.isArtist,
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
                    .background(bg, RoundedCornerShape(18.dp))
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

/** Optimized flat LazyRow carousel for Fresh Finds and category song shelves (zero shadows). */
@Composable
fun ExploreSquareCardRail(
    items: List<ExploreCardItem>,
    onItemClick: (Int) -> Unit,
    onItemLongClick: ((Int) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) return
    val artSize = (screenWidth() * 0.4f).coerceIn(144.dp, 192.dp)
    LazyRow(
        modifier = modifier.padding(top = 11.dp),
        contentPadding = RailPadding,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        itemsIndexed(items, key = { _, it -> "square_${it.key}" }, contentType = { _, _ -> "square_card" }) { index, item ->
            ExploreSquareCard(item, artSize, onItemLongClick?.let { { it(index) } }) { onItemClick(index) }
        }
    }
}

@Composable
private fun ExploreSquareCard(item: ExploreCardItem, artSize: Dp, onLongClick: (() -> Unit)?, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    val colors = rememberExploreCardColors(item.artworkUrl)
    val t = rememberCurrentProgress(item.isCurrent)
    val cardShape = if (item.isCurrent) RoundedCornerShape(lerp(24.dp, 28.dp, t)) else ExploreCardShapes.Card24
    val artShape = if (item.isCurrent) RoundedCornerShape(lerp(18.dp, 22.dp, t)) else ExploreCardShapes.Art18
    Column(
        modifier = modifier
            .width(artSize + 16.dp)
            .background(colors.container, cardShape)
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
        Artwork(item.artworkUrl, item.title, artShape, colors, Modifier.size(artSize), large = true)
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
                modifier = Modifier.size(38.dp).background(colors.accent, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (item.isPlaying) {
                    SharedEqualizerIcon(
                        isPlaying = true,
                        color = colors.onAccent,
                        modifier = Modifier.size(width = 16.dp, height = 14.dp),
                    )
                } else {
                    Icon(
                        Icons.Rounded.PlayArrow,
                        contentDescription = stringResource(R.string.ui_label_play),
                        tint = colors.onAccent,
                        modifier = Modifier.size(22.dp),
                    )
                }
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
            .background(colors.container, RoundedCornerShape(26.dp))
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
                    if (item.isPlaying) {
                        SharedEqualizerIcon(
                            isPlaying = true,
                            color = colors.onAccent,
                            modifier = Modifier.size(width = 15.dp, height = 13.dp),
                        )
                    } else {
                        Icon(
                            Icons.Rounded.PlayArrow,
                            contentDescription = stringResource(R.string.ui_label_play),
                            tint = colors.onAccent,
                            modifier = Modifier.size(20.dp),
                        )
                    }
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
