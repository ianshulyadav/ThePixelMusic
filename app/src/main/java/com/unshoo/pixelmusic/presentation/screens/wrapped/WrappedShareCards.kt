@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.unshoo.pixelmusic.presentation.screens.wrapped

import androidx.compose.foundation.background
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.graphics.shapes.RoundedPolygon
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.min
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.layout
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.unshoo.pixelmusic.R
import com.unshoo.pixelmusic.presentation.components.SmartImage
import com.unshoo.pixelmusic.presentation.viewmodel.WrappedData
import com.unshoo.pixelmusic.presentation.viewmodel.WrappedViewModel
import com.unshoo.pixelmusic.ui.theme.GoogleSansRounded
import java.util.Locale

// ------------------------------------------------------------------ colours

/**
 * The share card's colours: the app's own Material 3 Expressive colour scheme (primary,
 * secondary, tertiary and their containers), following the app's light or dark theme.
 */
@Immutable
private data class ShareColors(
    val base: Color,
    /** The big solid background shapes. */
    val glowA: Color,
    val glowB: Color,
    val glowC: Color,
    /** Solid blocks and big shapes. */
    val block: Color,
    val onBlock: Color,
    /** A second, contrasting block colour. */
    val blockAlt: Color,
    val onBlockAlt: Color,
    val ink: Color,
    val inkSoft: Color,
    /** Stickers and chips: the strongest contrast on the card. */
    val chip: Color,
    val onChip: Color,
    val isDark: Boolean,
    /** Solid tiles for stats and facts. */
    val tile: Color,
    /** Small accent shapes. */
    val accentA: Color,
    val accentB: Color,
    val accentC: Color,
)

/**
 * The card colours from the app's own theme, light or dark as the app is: used by every style
 * except Stack.
 */
@Composable
private fun rememberShareColors(): ShareColors {
    val c = MaterialTheme.colorScheme
    val isDark = c.surface.luminance() < 0.5f
    return remember(c, isDark) {
        if (isDark) {
            ShareColors(
                base = c.surfaceContainer,
                glowA = c.primaryContainer,
                glowB = c.tertiaryContainer,
                glowC = c.secondaryContainer,
                block = c.primaryContainer,
                onBlock = c.onPrimaryContainer,
                blockAlt = c.tertiaryContainer,
                onBlockAlt = c.onTertiaryContainer,
                ink = c.onSurface,
                inkSoft = c.onSurface.copy(alpha = 0.72f),
                chip = c.primary,
                onChip = c.onPrimary,
                isDark = true,
                tile = c.surfaceContainerHighest,
                accentA = c.primary,
                accentB = c.tertiary,
                accentC = c.secondary,
            )
        } else {
            ShareColors(
                base = c.surfaceContainerLow,
                glowA = c.primaryContainer,
                glowB = c.tertiaryContainer,
                glowC = c.secondaryContainer,
                block = c.primary,
                onBlock = c.onPrimary,
                blockAlt = c.tertiary,
                onBlockAlt = c.onTertiary,
                ink = c.onSurface,
                inkSoft = c.onSurface.copy(alpha = 0.7f),
                chip = c.onSurface,
                onChip = c.surface,
                isDark = false,
                tile = c.surfaceContainerHighest,
                accentA = c.primary,
                accentB = c.tertiary,
                accentC = c.secondary,
            )
        }
    }
}

/**
 * The Stack style only: always the light, bright tones of the theme (its primary, secondary and tertiary containers,
 * about tone 90) with dark ink, whether the app is in light or dark mode, so a card never
 * comes out dark and muddy. In dark mode the containers are dark, so the light tones come
 * from the light accent colours instead.
 */
@Composable
private fun rememberLightShareColors(): ShareColors {
    val c = MaterialTheme.colorScheme
    val isDark = c.surface.luminance() < 0.5f
    return remember(c, isDark) {
        val white = Color.White
        val black = Color.Black
        // Tone ~90 fills and tone ~60 accents of each colour role.
        val primary: Color
        val secondary: Color
        val tertiary: Color
        val primaryAccent: Color
        val secondaryAccent: Color
        val tertiaryAccent: Color
        val ink: Color
        if (isDark) {
            primary = lerp(c.primary, white, 0.4f)
            secondary = lerp(c.secondary, white, 0.4f)
            tertiary = lerp(c.tertiary, white, 0.4f)
            primaryAccent = c.primary
            secondaryAccent = c.secondary
            tertiaryAccent = c.tertiary
            ink = lerp(c.onPrimary, black, 0.45f)
        } else {
            primary = c.primaryContainer
            secondary = c.secondaryContainer
            tertiary = c.tertiaryContainer
            primaryAccent = lerp(c.primary, white, 0.3f)
            secondaryAccent = lerp(c.secondary, white, 0.3f)
            tertiaryAccent = lerp(c.tertiary, white, 0.3f)
            ink = lerp(c.onPrimaryContainer, black, 0.2f)
        }
        ShareColors(
            base = lerp(primary, white, 0.6f),
            glowA = secondary,
            glowB = tertiary,
            glowC = primary,
            block = primary,
            onBlock = ink,
            blockAlt = tertiary,
            onBlockAlt = ink,
            ink = ink,
            inkSoft = ink.copy(alpha = 0.72f),
            chip = tertiary,
            onChip = ink,
            isDark = false,
            tile = lerp(primary, white, 0.25f),
            accentA = primaryAccent,
            accentB = tertiaryAccent,
            accentC = secondaryAccent,
        )
    }
}

/** The artwork a card is about: the top artist's photo or the top song's cover. */
private fun WrappedData.artworkFor(type: WrappedCardType): String? = when (type) {
    WrappedCardType.TOP_ARTIST -> topArtists.firstOrNull()?.imageUrl ?: topSongs.firstOrNull()?.artUri
    else -> topSongs.firstOrNull()?.artUri
}

internal fun formatPercent(value: Float): String =
    if (value < 10f) String.format(Locale.getDefault(), "%.1f%%", value) else "${value.toInt()}%"

// ------------------------------------------------------------------ styles

/**
 * The looks a share card can take; the person picks one and can shuffle between them.
 * - PASS: a tilted pass card with the artwork, the stats and a "year Wrapped" side strip.
 * - AURA: soft floating colour glows behind the artwork.
 * - STACK: bold colour blocks and big ranked lists.
 * - SPOTLIGHT: a sticker title, the artwork in an expressive shape and one big number.
 */
internal enum class ShareStyle { PASS, AURA, STACK, SPOTLIGHT }

/** The styles a card offers. Stack is light-only, so it is left out in the dark theme. */
internal fun WrappedCardType.stylesAvailable(isDark: Boolean): List<ShareStyle> =
    (if (this == WrappedCardType.SUMMARY) listOf(ShareStyle.AURA, ShareStyle.STACK) else ShareStyle.entries)
        .filter { !isDark || it != ShareStyle.STACK }

/** The width the cards are laid out at; they are scaled to whatever size they are shown at. */
private const val DESIGN_WIDTH_DP = 360f

/**
 * The shareable picture (9:16), full bleed: no rounded corners, so the saved image fills a
 * story edge to edge. It is always laid out at 360 x 640 dp and scaled to the space it gets,
 * with the font scale fixed at 1, so nothing is pushed off or cut on any screen.
 */
@Composable
internal fun ShareCanvas(
    data: WrappedData,
    type: WrappedCardType,
    style: ShareStyle,
    modifier: Modifier = Modifier,
) {
    val themed = rememberShareColors()
    val light = rememberLightShareColors()
    val sc = if (style == ShareStyle.STACK) light else themed
    val content = cardContent(data, type)
    BoxWithConstraints(modifier.aspectRatio(9f / 16f)) {
        val outer = LocalDensity.current
        val px = with(outer) { maxWidth.toPx() }
        val design = Density(density = px / DESIGN_WIDTH_DP, fontScale = 1f)
        CompositionLocalProvider(LocalDensity provides design) {
            Box(Modifier.fillMaxSize()) {
                when {
                    type == WrappedCardType.SUMMARY -> SummaryCanvas(data, style, sc)
                    style == ShareStyle.PASS -> PassCanvas(data, type, content, sc)
                    style == ShareStyle.STACK -> StackCanvas(data, type, content, sc)
                    style == ShareStyle.SPOTLIGHT -> SpotlightCanvas(data, type, content, sc)
                    else -> AuraCanvas(data, type, content, sc)
                }
            }
        }
    }
}

// ------------------------------------------------------------------ content

/** What a card says, whatever its style. */
private data class CardContent(
    val label: String,
    val title: String,
    val subtitle: String?,
    val stats: List<Pair<String, String>>,
    /** Up to five ranked names, for the STACK style. */
    val ranked: List<String>,
    val rankedLabel: String?,
)

@Composable
private fun cardContent(data: WrappedData, type: WrappedCardType): CardContent = when (type) {
    WrappedCardType.TOP_ARTIST -> data.topArtists.first().let { a ->
        CardContent(
            label = stringResource(R.string.wrapped_sticker_top_artist),
            title = a.name,
            subtitle = stringResource(R.string.wrapped_artist_meta, a.minutes.toInt(), a.uniqueSongs),
            stats = listOf(
                formatNumber(a.minutes) to stringResource(R.string.wrapped_card_minutes),
                formatPercent(a.sharePercent) to stringResource(R.string.wrapped_card_share_of_time),
            ),
            ranked = data.topArtists.take(5).map { it.name },
            rankedLabel = stringResource(R.string.wrapped_sticker_top_artists),
        )
    }
    WrappedCardType.TOP_SONG -> data.topSongs.first().let { s ->
        CardContent(
            label = stringResource(R.string.wrapped_sticker_top_song),
            title = s.title,
            subtitle = s.artist,
            stats = listOf(
                s.plays.toString() to stringResource(R.string.wrapped_card_plays),
                formatNumber(s.minutes) to stringResource(R.string.wrapped_card_minutes),
            ),
            ranked = data.topSongs.take(5).map { it.title },
            rankedLabel = stringResource(R.string.wrapped_sticker_top_songs),
        )
    }
    WrappedCardType.MINUTES -> CardContent(
        label = stringResource(R.string.wrapped_sticker_minutes),
        title = formatNumber(data.totalMinutes),
        subtitle = stringResource(
            R.string.wrapped_fact_minutes,
            String.format(Locale.getDefault(), "%.1f", data.totalMinutes / 1440f),
        ),
        stats = listOf(
            data.activeDays.toString() to stringResource(R.string.wrapped_card_days),
            data.longestStreakDays.toString() to stringResource(R.string.wrapped_habits_streak).uppercase(),
        ),
        ranked = emptyList(),
        rankedLabel = null,
    )
    WrappedCardType.GENRE -> data.topGenres.first().let { g ->
        CardContent(
            label = stringResource(R.string.wrapped_sticker_genre),
            title = g.name,
            subtitle = stringResource(R.string.wrapped_fact_genre, g.name, formatPercent(g.percent)),
            stats = listOf(
                formatPercent(g.percent) to stringResource(R.string.wrapped_card_share_of_time),
                data.uniqueArtists.toString() to stringResource(R.string.wrapped_card_artists),
            ),
            ranked = data.topGenres.take(5).map { it.name },
            rankedLabel = stringResource(R.string.wrapped_sticker_genre),
        )
    }
    WrappedCardType.PERSONALITY, WrappedCardType.SUMMARY -> personalityInfo(data.personality).let { p ->
        CardContent(
            label = stringResource(R.string.wrapped_sticker_personality),
            title = stringResource(p.title),
            subtitle = stringResource(p.description),
            stats = listOf(
                (data.peakHour?.let(WrappedViewModel::hourLabel) ?: "—") to stringResource(R.string.wrapped_card_peak_hour),
                data.uniqueSongs.toString() to stringResource(R.string.wrapped_card_songs),
            ),
            ranked = emptyList(),
            rankedLabel = null,
        )
    }
}

/** A title size that keeps long names on the card. */
private fun titleSize(text: String, large: Int, small: Int): TextUnit {
    // Size by the longest word too, so a word such as "All-Rounder" is never split.
    val longestWord = text.split(' ').maxOfOrNull { it.length } ?: 0
    return when {
        text.length <= 8 && longestWord <= 8 -> large.sp
        text.length <= 16 && longestWord <= 10 -> (large * 0.78f).toInt().sp
        else -> small.sp
    }
}

// ------------------------------------------------------------------ AURA

/**
 * The card's backdrop in the Material 3 Expressive style: a flat surface colour, two solid
 * theme shapes peeking in from corners that hold no text, and a few small accent shapes in the
 * side margins. No blur, glow or gradient, and nothing behind the words.
 */
@Composable
private fun ThemeBackdrop(
    sc: ShareColors,
    variant: Int,
    corners: Pair<Alignment, Alignment> = Alignment.TopEnd to Alignment.BottomStart,
    content: @Composable () -> Unit,
) {
    Box(
        Modifier
            .fillMaxSize()
            .background(sc.base),
    ) {
        val (first, second) = when (variant % 3) {
            0 -> MaterialShapes.Cookie12Sided to MaterialShapes.Flower
            1 -> MaterialShapes.SoftBurst to MaterialShapes.Clover4Leaf
            else -> MaterialShapes.Flower to MaterialShapes.Cookie9Sided
        }
        CornerShape(first.toShape(), sc.glowA, corners.first)
        CornerShape(second.toShape(), sc.glowB, corners.second, reverse = true)
        ShapeParticles(
            colors = listOf(sc.accentA, sc.accentB, sc.accentC),
            seed = variant,
        )
        content()
    }
}

/** A solid shape mostly off the card, so only about a third of it shows in the [corner]. */
@Composable
private fun BoxScope.CornerShape(shape: Shape, color: Color, corner: Alignment, reverse: Boolean = false) {
    val push = 120.dp
    val x = when (corner) {
        Alignment.TopStart, Alignment.BottomStart, Alignment.CenterStart -> -push
        Alignment.TopEnd, Alignment.BottomEnd, Alignment.CenterEnd -> push
        else -> 0.dp
    }
    val y = when (corner) {
        Alignment.TopStart, Alignment.TopEnd, Alignment.TopCenter -> -push
        Alignment.BottomStart, Alignment.BottomEnd, Alignment.BottomCenter -> push
        else -> 0.dp
    }
    SpinningShape(shape, color, 190.dp, corner, x, y, 0f, reverse = reverse)
}

// ------------------------------------------------------------------ particles

private val ParticleShapes: List<RoundedPolygon> = listOf(
    MaterialShapes.Sunny,
    MaterialShapes.Cookie4Sided,
    MaterialShapes.Clover4Leaf,
    MaterialShapes.Heart,
    MaterialShapes.Gem,
    MaterialShapes.Pill,
    MaterialShapes.Triangle,
    MaterialShapes.SoftBurst,
    MaterialShapes.Flower,
    MaterialShapes.Diamond,
    MaterialShapes.Cookie6Sided,
    MaterialShapes.Circle,
)

private class Particle(
    val shape: Shape,
    val x: Float,
    val y: Float,
    val sizeDp: Float,
    val color: Color,
    val phase: Float,
    val drift: Float,
    val spin: Float,
    val startAngle: Float,
)

/**
 * Small Material shapes scattered over the card, drifting up and down and turning slowly.
 * The positions come from [seed], so a card keeps its look; only the motion changes.
 */
@Composable
private fun ShapeParticles(colors: List<Color>, seed: Int, count: Int = 8, modifier: Modifier = Modifier.fillMaxSize()) {
    val shapes = ParticleShapes.map { it.toShape() }
    val particles = remember(colors, seed, count, shapes) {
        val r = Random(seed * 7919 + 17)
        val perSide = (count + 1) / 2
        List(count) { i ->
            // Only in the side margins, outside the 22 dp padding the text keeps to, and only
            // in the middle band (18%-82% of the height) so they never touch the corner shapes.
            // The two sides are staggered by half a slot, and each slot is far taller than a
            // shape plus its drift, so no two shapes ever meet.
            val left = i % 2 == 0
            val slot = i / 2
            val x = if (left) 0.03f else 0.97f
            val y = 0.18f + (slot + if (left) 0.25f else 0.75f) / perSide * 0.64f
            Particle(
                shape = shapes[(i + seed) % shapes.size],
                x = x,
                y = y,
                sizeDp = 9f + r.nextFloat() * 6f,
                color = colors[i % colors.size],
                phase = r.nextFloat(),
                drift = 3f + r.nextFloat() * 3f,
                spin = (if (r.nextBoolean()) 1f else -1f) * (90f + r.nextFloat() * 180f),
                startAngle = r.nextFloat() * 360f,
            )
        }
    }
    val transition = rememberInfiniteTransition(label = "particles")
    val t by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(18_000, easing = LinearEasing), RepeatMode.Restart),
        label = "particleTime",
    )
    Box(
        modifier.drawWithCache {
            val outlines = particles.map { p ->
                val side = p.sizeDp * density
                p.shape.createOutline(Size(side, side), layoutDirection, this)
            }
            onDrawBehind {
                particles.forEachIndexed { i, p ->
                    val side = p.sizeDp * density
                    val wave = sin(2 * PI * (t + p.phase)).toFloat()
                    val left = p.x * size.width - side / 2
                    val top = p.y * size.height - side / 2 + wave * p.drift * density
                    translate(left, top) {
                        rotate(p.startAngle + t * p.spin, pivot = Offset(side / 2, side / 2)) {
                            drawOutline(outlines[i], p.color)
                        }
                    }
                }
            }
        },
    )
}

@Composable
private fun AuraCanvas(data: WrappedData, type: WrappedCardType, content: CardContent, sc: ShareColors) {
    ThemeBackdrop(sc, type.ordinal) { Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        YearPill(data, sc)
        Spacer(Modifier.weight(1f))
        when (type) {
            WrappedCardType.MINUTES -> BigNumber(content.title, sc.ink, 72)
            WrappedCardType.GENRE, WrappedCardType.PERSONALITY -> HeroShape(data, type, sc, Modifier.fillMaxWidth(0.62f))
            else -> Artwork(
                url = data.artworkFor(type),
                shape = if (type == WrappedCardType.TOP_ARTIST) CircleShape else RoundedCornerShape(24.dp),
                modifier = Modifier
                    .fillMaxWidth(0.68f)
                    .floating(rock = 2f, bob = 5f),
                ring = sc.ink.copy(alpha = 0.18f),
            )
        }
        Spacer(Modifier.height(20.dp))
        Text(
            content.label.uppercase(),
            color = sc.inkSoft,
            fontFamily = GoogleSansRounded,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp,
            letterSpacing = 0.12.em,
        )
        if (type == WrappedCardType.MINUTES) {
            Text(
                stringResource(R.string.wrapped_summary_minutes),
                color = sc.ink,
                fontFamily = GoogleSansRounded,
                fontWeight = FontWeight.Bold,
                fontSize = 26.sp,
            )
        } else {
            Text(
                content.title,
                color = sc.ink,
                fontFamily = GoogleSansRounded,
                fontWeight = FontWeight.Black,
                fontSize = titleSize(content.title, 34, 24),
                lineHeight = titleSize(content.title, 36, 27),
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        content.subtitle?.let {
            Spacer(Modifier.height(4.dp))
            Text(
                it,
                color = sc.inkSoft,
                fontSize = 13.sp,
                lineHeight = 17.sp,
                textAlign = TextAlign.Center,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height(16.dp))
        StatRow(content.stats, sc)
        Spacer(Modifier.weight(1f))
        ShareFooter(sc.ink)
    } }
}

// ------------------------------------------------------------------ PASS

@Composable
private fun PassCanvas(data: WrappedData, type: WrappedCardType, content: CardContent, sc: ShareColors) {
    ThemeBackdrop(sc, type.ordinal + 2, corners = Alignment.TopStart to Alignment.TopEnd) { Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 22.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            cardTitle(type),
            color = sc.ink,
            fontFamily = GoogleSansRounded,
            fontWeight = FontWeight.Bold,
            fontSize = 24.sp,
            maxLines = 1,
        )
        Spacer(Modifier.weight(1f))
        PassCard(
            data = data,
            type = type,
            content = content,
            sc = sc,
            modifier = Modifier
                .fillMaxWidth(0.88f)
                .floating(baseAngle = -5f, rock = 1.5f, bob = 5f),
        )
        Spacer(Modifier.weight(1f))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(sc.chip),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painterResource(R.drawable.ic_pixelmusic_logo_monochrome),
                    contentDescription = null,
                    tint = sc.onChip,
                    modifier = Modifier.size(26.dp),
                )
            }
            Spacer(Modifier.width(10.dp))
            // Shrinks to fit so the whole address always shows beside the logo.
            BasicText(
                stringResource(R.string.wrapped_site),
                style = TextStyle(
                    color = sc.ink,
                    fontFamily = GoogleSansRounded,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 0.03.em,
                    textAlign = TextAlign.End,
                ),
                maxLines = 1,
                autoSize = TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = 15.sp),
                modifier = Modifier.weight(1f),
            )
        }
    } }
}

/** The tilted card itself: hero, name and stats on the left, a vertical "Wrapped" strip on the right. */
@Composable
private fun PassCard(
    data: WrappedData,
    type: WrappedCardType,
    content: CardContent,
    sc: ShareColors,
    modifier: Modifier,
) {
    val shape = RoundedCornerShape(26.dp)
    val ink = sc.onBlock
    Row(
        modifier
            .aspectRatio(0.76f)
            .clip(shape)
            .background(sc.block),
    ) {
        Column(
            Modifier
                .weight(1f)
                .fillMaxHeight()
                .padding(start = 16.dp, end = 12.dp, top = 18.dp, bottom = 16.dp),
        ) {
            // The hero takes whatever height is left, so the name and stats below always fit.
            BoxWithConstraints(
                Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                val side = min(maxWidth * 0.8f, maxHeight)
                Box(Modifier.size(side), contentAlignment = Alignment.Center) {
                when (type) {
                    WrappedCardType.MINUTES -> Box(
                        Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .clip(CircleShape)
                            .background(ink.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center,
                    ) { BigNumber(content.title, ink, 34) }
                    WrappedCardType.GENRE, WrappedCardType.PERSONALITY ->
                        HeroShape(data, type, sc, Modifier.fillMaxWidth(), fill = ink, ink = sc.block)
                    else -> Artwork(
                        url = data.artworkFor(type),
                        shape = if (type == WrappedCardType.TOP_ARTIST) CircleShape else RoundedCornerShape(20.dp),
                        modifier = Modifier.fillMaxWidth(),
                        ring = ink.copy(alpha = 0.35f),
                    )
                }
                if (type == WrappedCardType.TOP_ARTIST || type == WrappedCardType.TOP_SONG || type == WrappedCardType.GENRE) {
                    Text(
                        "#1",
                        color = sc.onBlockAlt,
                        fontFamily = GoogleSansRounded,
                        fontWeight = FontWeight.Black,
                        fontSize = 15.sp,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .rotate(-10f)
                            .clip(CircleShape)
                            .background(sc.blockAlt)
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                stringResource(passRank(type)),
                color = ink.copy(alpha = 0.75f),
                fontFamily = GoogleSansRounded,
                fontWeight = FontWeight.Bold,
                fontSize = 9.sp,
                letterSpacing = 0.08.em,
                maxLines = 1,
            )
            val headline = if (type == WrappedCardType.MINUTES) stringResource(R.string.wrapped_summary_minutes) else content.title
            Text(
                headline,
                color = ink,
                fontFamily = GoogleSansRounded,
                fontWeight = FontWeight.Black,
                fontSize = titleSize(headline, 30, 21),
                lineHeight = titleSize(headline, 32, 24),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(10.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .clip(CircleShape)
                    .background(ink.copy(alpha = 0.3f)),
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                content.stats.take(2).forEach { (value, label) ->
                    Column(Modifier.weight(1f)) {
                        Text(
                            label,
                            color = ink.copy(alpha = 0.75f),
                            fontFamily = GoogleSansRounded,
                            fontWeight = FontWeight.Bold,
                            fontSize = 9.sp,
                            letterSpacing = 0.06.em,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            value,
                            color = ink,
                            fontFamily = GoogleSansRounded,
                            fontWeight = FontWeight.Black,
                            fontSize = 22.sp,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
        // The side strip, read top to bottom.
        Column(
            Modifier
                .fillMaxHeight()
                .width(40.dp)
                .background(lerp(sc.block, ink, 0.14f))
                .padding(vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                painterResource(R.drawable.ic_pixelmusic_logo_monochrome),
                contentDescription = null,
                tint = ink,
                modifier = Modifier.size(22.dp),
            )
            Spacer(Modifier.height(10.dp))
            Box(Modifier.weight(1f), contentAlignment = Alignment.TopCenter) {
                VerticalText(
                    stringResource(R.string.wrapped_period_card, data.period.label),
                    color = ink,
                    maxFontSize = 15.sp,
                    weight = FontWeight.Black,
                )
            }
        }
    }
}

private fun passRank(type: WrappedCardType): Int = when (type) {
    WrappedCardType.TOP_ARTIST -> R.string.wrapped_card_rank_artist
    WrappedCardType.TOP_SONG -> R.string.wrapped_card_rank_song
    WrappedCardType.MINUTES -> R.string.wrapped_card_rank_minutes
    WrappedCardType.GENRE -> R.string.wrapped_card_rank_genre
    WrappedCardType.PERSONALITY, WrappedCardType.SUMMARY -> R.string.wrapped_card_rank_personality
}

/**
 * One line of text turned a quarter clockwise, taking up its rotated size in the layout. It
 * shrinks to fit the height it is given, so it never runs into what sits below it.
 */
@Composable
private fun VerticalText(text: String, color: Color, maxFontSize: TextUnit, weight: FontWeight) {
    BasicText(
        text,
        style = TextStyle(
            color = color,
            fontFamily = GoogleSansRounded,
            fontWeight = weight,
            letterSpacing = 0.08.em,
        ),
        maxLines = 1,
        autoSize = TextAutoSize.StepBased(minFontSize = 7.sp, maxFontSize = maxFontSize),
        modifier = Modifier
            .layout { measurable, constraints ->
                val placeable = measurable.measure(
                    Constraints(maxWidth = constraints.maxHeight, maxHeight = constraints.maxWidth),
                )
                layout(placeable.height, placeable.width) {
                    placeable.place(
                        x = (placeable.height - placeable.width) / 2,
                        y = (placeable.width - placeable.height) / 2,
                    )
                }
            }
            .rotate(90f),
    )
}

// ------------------------------------------------------------------ STACK

@Composable
private fun StackCanvas(data: WrappedData, type: WrappedCardType, content: CardContent, sc: ShareColors) {
    Box(
        Modifier
            .fillMaxSize()
            .background(sc.block),
    ) {
        // Two big shapes floating off the edges, like cut paper.
        CornerShape(MaterialShapes.Cookie9Sided.toShape(), sc.blockAlt, Alignment.TopEnd)
        ShapeParticles(
            colors = listOf(sc.accentA, sc.accentB, sc.accentC),
            seed = type.ordinal + 5,
        )

        Column(
            Modifier
                .fillMaxSize()
                .padding(22.dp),
        ) {
            YearPill(data, sc, chip = sc.blockAlt, onChip = sc.onBlockAlt)
            Spacer(Modifier.height(18.dp))
            if (content.ranked.size >= 3) {
                Artwork(
                    url = data.artworkFor(type),
                    shape = if (type == WrappedCardType.TOP_ARTIST) CircleShape else RoundedCornerShape(18.dp),
                    modifier = Modifier.size(112.dp),
                    ring = sc.onBlock.copy(alpha = 0.25f),
                )
                Spacer(Modifier.height(18.dp))
                Text(
                    (content.rankedLabel ?: content.label).uppercase(),
                    color = sc.onBlock.copy(alpha = 0.75f),
                    fontFamily = GoogleSansRounded,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    letterSpacing = 0.12.em,
                )
                Spacer(Modifier.height(8.dp))
                content.ranked.forEachIndexed { i, name ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(vertical = 2.dp),
                    ) {
                        Text(
                            "${i + 1}",
                            color = sc.onBlock.copy(alpha = if (i == 0) 1f else 0.55f),
                            fontFamily = GoogleSansRounded,
                            fontWeight = FontWeight.Black,
                            fontSize = if (i == 0) 30.sp else 22.sp,
                            modifier = Modifier.width(32.dp),
                        )
                        Text(
                            name,
                            color = sc.onBlock,
                            fontFamily = GoogleSansRounded,
                            fontWeight = if (i == 0) FontWeight.Black else FontWeight.Bold,
                            fontSize = if (i == 0) 24.sp else 18.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            } else {
                Spacer(Modifier.weight(0.4f))
                Text(
                    content.label.uppercase(),
                    color = sc.onBlock.copy(alpha = 0.75f),
                    fontFamily = GoogleSansRounded,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    letterSpacing = 0.12.em,
                )
                Text(
                    content.title,
                    color = sc.onBlock,
                    fontFamily = GoogleSansRounded,
                    fontWeight = FontWeight.Black,
                    fontSize = titleSize(content.title, 52, 28),
                    lineHeight = titleSize(content.title, 54, 31),
                    letterSpacing = (-0.02).em,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
                if (type == WrappedCardType.MINUTES) {
                    Text(
                        stringResource(R.string.wrapped_summary_minutes),
                        color = sc.onBlock,
                        fontFamily = GoogleSansRounded,
                        fontWeight = FontWeight.Bold,
                        fontSize = 26.sp,
                    )
                }
                content.subtitle?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        it,
                        color = sc.onBlock.copy(alpha = 0.8f),
                        fontSize = 14.sp,
                        lineHeight = 19.sp,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            StatRow(content.stats, sc, ink = sc.onBlock, tile = lerp(sc.block, sc.onBlock, 0.12f))
            Spacer(Modifier.height(14.dp))
            ShareFooter(sc.onBlock)
        }
    }
}

// ------------------------------------------------------------------ SPOTLIGHT

@Composable
private fun SpotlightCanvas(data: WrappedData, type: WrappedCardType, content: CardContent, sc: ShareColors) {
    ThemeBackdrop(sc, type.ordinal + 1) { Column(
        Modifier
            .fillMaxSize()
            .padding(22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(6.dp))
        Sticker(content.label, sc)
        Spacer(Modifier.weight(1f))
        Box(
            Modifier
                .fillMaxWidth(0.8f)
                .aspectRatio(1f),
            contentAlignment = Alignment.Center,
        ) {
            // A burst of colour behind the hero, slightly turned.
            Box(
                Modifier
                    .fillMaxSize()
                    .spinning(periodMs = 26_000, startAngle = 14f, breathe = 0.05f)
                    .clip(MaterialShapes.Cookie12Sided.toShape())
                    .background(sc.block),
            )
            when (type) {
                WrappedCardType.MINUTES -> BigNumber(content.title, sc.onBlock, 56)
                WrappedCardType.GENRE, WrappedCardType.PERSONALITY ->
                    HeroShape(data, type, sc, Modifier.fillMaxSize(0.74f), fill = sc.onBlock, ink = sc.block)
                else -> Artwork(
                    url = data.artworkFor(type),
                    shape = (if (type == WrappedCardType.TOP_ARTIST) MaterialShapes.Cookie9Sided else MaterialShapes.SoftBurst).toShape(),
                    modifier = Modifier.fillMaxSize(0.82f),
                )
            }
            RankBadge(type, sc, Modifier.align(Alignment.TopStart))
        }
        Spacer(Modifier.height(18.dp))
        val headline = if (type == WrappedCardType.MINUTES) stringResource(R.string.wrapped_summary_minutes) else content.title
        Text(
            headline,
            color = sc.ink,
            fontFamily = GoogleSansRounded,
            fontWeight = FontWeight.Black,
            fontSize = titleSize(headline, 32, 24),
            lineHeight = titleSize(headline, 34, 27),
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        content.subtitle?.let {
            Text(
                it,
                color = sc.inkSoft,
                fontSize = 13.sp,
                lineHeight = 17.sp,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        Spacer(Modifier.height(12.dp))
        Text(
            content.stats.first().let { "${it.first} ${it.second.lowercase()}" },
            color = sc.onChip,
            fontFamily = GoogleSansRounded,
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            maxLines = 1,
            modifier = Modifier
                .clip(CircleShape)
                .background(sc.chip)
                .padding(horizontal = 14.dp, vertical = 6.dp),
        )
        Spacer(Modifier.weight(1f))
        ShareFooter(sc.ink)
    } }
}

/** "#1" in a small turned burst, on the corner of the hero. */
@Composable
private fun RankBadge(type: WrappedCardType, sc: ShareColors, modifier: Modifier) {
    if (type != WrappedCardType.TOP_ARTIST && type != WrappedCardType.TOP_SONG && type != WrappedCardType.GENRE) return
    Box(
        modifier
            .size(64.dp)
            .floating(baseAngle = -12f, rock = 4f, bob = 3f),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .spinning(periodMs = 12_000)
                .clip(MaterialShapes.Sunny.toShape())
                .background(sc.blockAlt),
        )
        Text("#1", color = sc.onBlockAlt, fontFamily = GoogleSansRounded, fontWeight = FontWeight.Black, fontSize = 20.sp)
    }
}

// ------------------------------------------------------------------ SUMMARY

@Composable
private fun SummaryCanvas(data: WrappedData, style: ShareStyle, sc: ShareColors) {
    val stacked = style == ShareStyle.STACK
    val ink = if (stacked) sc.onBlock else sc.ink
    val backdrop: @Composable (@Composable () -> Unit) -> Unit = { inner ->
        if (stacked) {
            Box(Modifier.fillMaxSize().background(sc.block)) { inner() }
        } else {
            ThemeBackdrop(sc, 2, content = inner)
        }
    }
    backdrop {
    Box(Modifier.fillMaxSize()) {
        if (stacked) {
            CornerShape(MaterialShapes.Flower.toShape(), sc.blockAlt, Alignment.TopEnd)
            ShapeParticles(
                colors = listOf(sc.accentA, sc.accentB, sc.accentC),
                seed = 11,
            )
        }
        Column(
            Modifier
                .fillMaxSize()
                .padding(22.dp),
        ) {
            YearPill(data, sc, chip = if (stacked) sc.blockAlt else sc.chip, onChip = if (stacked) sc.onBlockAlt else sc.onChip)
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Artwork(
                    url = data.topSongs.firstOrNull()?.artUri,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.size(76.dp),
                    ring = ink.copy(alpha = 0.2f),
                )
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(
                        formatNumber(data.totalMinutes),
                        color = ink,
                        fontFamily = GoogleSansRounded,
                        fontWeight = FontWeight.Black,
                        fontSize = 34.sp,
                        lineHeight = 36.sp,
                        maxLines = 1,
                    )
                    Text(
                        stringResource(R.string.wrapped_summary_minutes),
                        color = ink.copy(alpha = 0.75f),
                        fontFamily = GoogleSansRounded,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            Row {
                SummaryList(stringResource(R.string.wrapped_summary_top_artists), data.topArtists.take(5).map { it.name }, ink, Modifier.weight(1f))
                Spacer(Modifier.width(12.dp))
                SummaryList(stringResource(R.string.wrapped_summary_top_songs), data.topSongs.take(5).map { it.title }, ink, Modifier.weight(1f))
            }
            Spacer(Modifier.weight(1f, fill = false))
            Spacer(Modifier.height(12.dp))
            val tile = if (stacked) lerp(sc.block, sc.onBlock, 0.12f) else sc.tile
            SummaryFact(stringResource(R.string.wrapped_summary_top_genre), data.topGenres.firstOrNull()?.name ?: "—", ink, tile)
            Spacer(Modifier.height(8.dp))
            SummaryFact(stringResource(R.string.wrapped_summary_personality), stringResource(personalityInfo(data.personality).title), ink, tile)
            Spacer(Modifier.weight(1f))
            ShareFooter(ink)
        }
    }
    }
}

@Composable
private fun SummaryList(title: String, items: List<String>, ink: Color, modifier: Modifier) {
    Column(modifier) {
        Text(
            title.uppercase(),
            color = ink.copy(alpha = 0.7f),
            fontFamily = GoogleSansRounded,
            fontWeight = FontWeight.Bold,
            fontSize = 11.sp,
            letterSpacing = 0.1.em,
        )
        Spacer(Modifier.height(6.dp))
        items.forEachIndexed { i, item ->
            Row(Modifier.padding(vertical = 2.dp)) {
                Text(
                    "${i + 1}",
                    color = ink.copy(alpha = 0.6f),
                    fontFamily = GoogleSansRounded,
                    fontWeight = FontWeight.Black,
                    fontSize = 13.sp,
                    modifier = Modifier.width(14.dp),
                )
                Text(
                    item,
                    color = ink,
                    fontFamily = GoogleSansRounded,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** One labelled fact on a full-width row, so long values such as "The All-Rounder" fit. */
@Composable
private fun SummaryFact(label: String, value: String, ink: Color, tile: Color) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(tile)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            color = ink.copy(alpha = 0.7f),
            fontSize = 11.sp,
            maxLines = 1,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            value,
            color = ink,
            fontFamily = GoogleSansRounded,
            fontWeight = FontWeight.Black,
            fontSize = 15.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

// ------------------------------------------------------------------ shared pieces

@Composable
private fun YearPill(data: WrappedData, sc: ShareColors, chip: Color = sc.chip, onChip: Color = sc.onChip) {
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(chip)
            .padding(start = 6.dp, end = 12.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painterResource(R.drawable.ic_pixelmusic_logo_monochrome),
            contentDescription = null,
            tint = onChip,
            modifier = Modifier.size(22.dp),
        )
        Text(
            stringResource(R.string.wrapped_period_card, data.period.label),
            color = onChip,
            fontFamily = GoogleSansRounded,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp,
            letterSpacing = 0.06.em,
        )
    }
}

/** A tilted sticker with a bold outline, like the YouTube Music recap headings. */
@Composable
private fun Sticker(text: String, sc: ShareColors) {
    Text(
        text.uppercase(),
        color = sc.onChip,
        fontFamily = GoogleSansRounded,
        fontWeight = FontWeight.Black,
        // Longer labels such as "My listening type" get a smaller size so they stay whole.
        fontSize = if (text.length > 12) 15.sp else 20.sp,
        maxLines = 1,
        softWrap = false,
        modifier = Modifier
            .floating(baseAngle = -4f, rock = 2f, bob = 3f)
            .clip(CircleShape)
            .background(sc.chip)
            .border(3.dp, sc.onChip.copy(alpha = 0.9f), CircleShape)
            .padding(horizontal = if (text.length > 12) 14.dp else 20.dp, vertical = 8.dp),
    )
}

@Composable
private fun Artwork(url: String?, shape: Shape, modifier: Modifier, ring: Color? = null) {
    SmartImage(
        model = url,
        contentDescription = null,
        shape = shape,
        modifier = modifier
            .aspectRatio(1f)
            .then(if (ring != null) Modifier.border(3.dp, ring, shape) else Modifier)
            .clip(shape),
    )
}

/** The genre or personality as a big expressive shape with an icon or initial in it. */
@Composable
private fun HeroShape(
    data: WrappedData,
    type: WrappedCardType,
    sc: ShareColors,
    modifier: Modifier,
    fill: Color = sc.block,
    ink: Color = sc.onBlock,
) {
    val info = personalityInfo(data.personality)
    val shape = if (type == WrappedCardType.GENRE) MaterialShapes.Flower else info.shape
    Box(
        modifier.aspectRatio(1f),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .spinning(periodMs = 20_000, breathe = 0.04f)
                .clip(shape.toShape())
                .background(fill),
        )
        if (type == WrappedCardType.GENRE) {
            Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = ink, modifier = Modifier.fillMaxSize(0.46f))
        } else {
            Icon(info.icon, contentDescription = null, tint = ink, modifier = Modifier.fillMaxSize(0.42f))
        }
    }
}

@Composable
private fun BigNumber(text: String, color: Color, size: Int) {
    Text(
        text,
        color = color,
        fontFamily = GoogleSansRounded,
        fontWeight = FontWeight.Black,
        fontSize = (if (text.length > 6) size * 0.8f else size.toFloat()).sp,
        letterSpacing = (-0.03).em,
        maxLines = 1,
    )
}

@Composable
private fun StatRow(
    stats: List<Pair<String, String>>,
    sc: ShareColors,
    ink: Color = sc.ink,
    tile: Color = sc.tile,
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        stats.forEach { (value, label) ->
            Column(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(18.dp))
                    .background(tile)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
                Text(
                    value,
                    color = ink,
                    fontFamily = GoogleSansRounded,
                    fontWeight = FontWeight.Black,
                    fontSize = 22.sp,
                    maxLines = 1,
                )
                Text(
                    label,
                    color = ink.copy(alpha = 0.7f),
                    fontFamily = GoogleSansRounded,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp,
                    letterSpacing = 0.08.em,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** Turns slowly and forever, optionally breathing in and out a little. */
@Composable
private fun Modifier.spinning(periodMs: Int, startAngle: Float = 0f, breathe: Float = 0f, reverse: Boolean = false): Modifier {
    val transition = rememberInfiniteTransition(label = "spinning")
    val angle by transition.animateFloat(
        initialValue = 0f,
        targetValue = if (reverse) -360f else 360f,
        animationSpec = infiniteRepeatable(tween(periodMs, easing = LinearEasing), RepeatMode.Restart),
        label = "spinningAngle",
    )
    val pulse by transition.animateFloat(
        initialValue = -1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2_800, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "spinningPulse",
    )
    return graphicsLayer {
        rotationZ = startAngle + angle
        val scale = 1f + breathe * pulse
        scaleX = scale
        scaleY = scale
    }
}

/** Bobs up and down and rocks gently around [baseAngle]. */
@Composable
private fun Modifier.floating(baseAngle: Float = 0f, rock: Float = 2f, bob: Float = 4f): Modifier {
    val transition = rememberInfiniteTransition(label = "floating")
    val wave by transition.animateFloat(
        initialValue = -1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(3_400, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "floatingWave",
    )
    val tilt by transition.animateFloat(
        initialValue = -1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(4_600, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "floatingTilt",
    )
    return graphicsLayer {
        rotationZ = baseAngle + rock * tilt
        translationY = bob * wave * density
    }
}

/** A big background shape that turns slowly. */
@Composable
private fun BoxScope.SpinningShape(
    shape: Shape,
    color: Color,
    size: Dp,
    alignment: Alignment,
    x: Dp,
    y: Dp,
    rotation: Float,
    reverse: Boolean = false,
) {
    val transition = rememberInfiniteTransition(label = "spin")
    val angle by transition.animateFloat(
        initialValue = 0f,
        targetValue = if (reverse) -360f else 360f,
        animationSpec = infiniteRepeatable(tween(40_000, easing = LinearEasing), RepeatMode.Restart),
        label = "spinAngle",
    )
    Box(
        Modifier
            .align(alignment)
            .offset(x = x, y = y)
            .size(size)
            .graphicsLayer { rotationZ = rotation + angle }
            .clip(shape)
            .background(color),
    )
}

/** The PixelMusic logo and the Wrapped address, like spotify.com/wrapped. */
@Composable
private fun ShareFooter(ink: Color) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(
            painterResource(R.drawable.ic_pixelmusic_logo_monochrome),
            contentDescription = null,
            tint = ink,
            modifier = Modifier.size(26.dp),
        )
        Spacer(Modifier.width(4.dp))
        Text(
            stringResource(R.string.wrapped_site_lower),
            color = ink,
            fontFamily = GoogleSansRounded,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
            maxLines = 1,
            softWrap = false,
        )
    }
}
