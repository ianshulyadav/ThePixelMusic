@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.unshoo.pixelmusic.presentation.screens.wrapped

import androidx.compose.foundation.background
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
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
import com.unshoo.pixelmusic.presentation.utils.rememberDominantCardColor
import com.unshoo.pixelmusic.presentation.viewmodel.WrappedData
import com.unshoo.pixelmusic.presentation.viewmodel.WrappedViewModel
import com.unshoo.pixelmusic.ui.theme.GoogleSansRounded
import java.util.Locale

// ------------------------------------------------------------------ colours

/**
 * The share card's colours. They come from the app's own colour scheme (primary, secondary
 * and tertiary), lightly tinted by the artwork, and follow the app's light or dark theme.
 */
@Immutable
private data class ShareColors(
    val base: Color,
    /** The floating colour glows. */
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
    /** The artwork's own colour, for the gradient at the top of the card. */
    val art: Color = Color.Unspecified,
)

@Composable
private fun rememberShareColors(artworkUrl: String?): ShareColors {
    val c = MaterialTheme.colorScheme
    val isDark = c.surface.luminance() < 0.5f
    val art = rememberDominantCardColor(
        imageUrl = artworkUrl,
        baseColor = c.primary,
        isDarkTheme = isDark,
        lightBlendFraction = 1f,
    )
    return remember(c, art, isDark) {
        // A light tint of the artwork over the theme colours, so cards stay on-theme.
        fun tint(color: Color, amount: Float = 0.3f) = lerp(color, art, amount)
        if (isDark) {
            ShareColors(
                base = tint(c.surfaceContainerLowest, 0.12f),
                glowA = tint(c.primary, 0.6f),
                glowB = tint(c.tertiary, 0.45f),
                glowC = tint(c.secondary, 0.55f),
                block = tint(c.primaryContainer, 0.35f),
                onBlock = c.onPrimaryContainer,
                blockAlt = tint(c.tertiaryContainer, 0.2f),
                onBlockAlt = c.onTertiaryContainer,
                ink = c.onSurface,
                inkSoft = c.onSurface.copy(alpha = 0.72f),
                chip = c.primary,
                onChip = c.onPrimary,
                isDark = true,
                art = art,
            )
        } else {
            ShareColors(
                base = tint(c.surfaceContainerLow, 0.12f),
                glowA = tint(c.primaryContainer, 0.55f),
                glowB = tint(c.tertiaryContainer, 0.4f),
                glowC = tint(c.secondaryContainer, 0.5f),
                block = tint(c.primary, 0.35f),
                onBlock = c.onPrimary,
                blockAlt = tint(c.tertiary, 0.2f),
                onBlockAlt = c.onTertiary,
                ink = c.onSurface,
                inkSoft = c.onSurface.copy(alpha = 0.7f),
                chip = c.onSurface,
                onChip = c.surface,
                isDark = false,
                art = art,
            )
        }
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

internal fun WrappedCardType.stylesAvailable(): List<ShareStyle> =
    if (this == WrappedCardType.SUMMARY) listOf(ShareStyle.AURA, ShareStyle.STACK) else ShareStyle.entries

/** The shareable picture (9:16). */
@Composable
internal fun ShareCanvas(
    data: WrappedData,
    type: WrappedCardType,
    style: ShareStyle,
    modifier: Modifier = Modifier,
) {
    val sc = rememberShareColors(data.artworkFor(type))
    val content = cardContent(data, type)
    Box(
        modifier = modifier
            .aspectRatio(9f / 16f)
            .clip(RoundedCornerShape(28.dp)),
    ) {
        when {
            type == WrappedCardType.SUMMARY -> SummaryCanvas(data, style, sc)
            style == ShareStyle.PASS -> PassCanvas(data, type, content, sc)
            style == ShareStyle.STACK -> StackCanvas(data, type, content, sc)
            style == ShareStyle.SPOTLIGHT -> SpotlightCanvas(data, type, content, sc)
            else -> AuraCanvas(data, type, content, sc)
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

/** Big soft glows of colour, drifting off the edges of the card. */
private fun Modifier.floatingColors(sc: ShareColors, variant: Int, drawBase: Boolean = true): Modifier = drawBehind {
    if (drawBase) drawRect(sc.base)
    val w = size.width
    val h = size.height
    val spots = when (variant % 3) {
        0 -> listOf(
            Triple(Offset(w * 0.05f, h * 0.12f), w * 0.85f, sc.glowA),
            Triple(Offset(w * 1.0f, h * 0.45f), w * 0.8f, sc.glowB),
            Triple(Offset(w * 0.2f, h * 0.95f), w * 0.9f, sc.glowC),
        )
        1 -> listOf(
            Triple(Offset(w * 0.95f, h * 0.05f), w * 0.9f, sc.glowB),
            Triple(Offset(w * 0.0f, h * 0.55f), w * 0.8f, sc.glowA),
            Triple(Offset(w * 0.9f, h * 1.0f), w * 0.85f, sc.glowC),
        )
        else -> listOf(
            Triple(Offset(w * 0.5f, h * 0.0f), w * 0.9f, sc.glowC),
            Triple(Offset(w * 0.0f, h * 0.7f), w * 0.75f, sc.glowB),
            Triple(Offset(w * 1.0f, h * 0.8f), w * 0.8f, sc.glowA),
        )
    }
    val strength = (if (sc.isDark) 0.75f else 0.95f) * (if (drawBase) 1f else 0.8f)
    spots.forEach { (center, radius, color) ->
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(color.copy(alpha = strength), color.copy(alpha = strength * 0.45f), Color.Transparent),
                center = center,
                radius = radius,
            ),
            radius = radius,
            center = center,
        )
    }
}

/**
 * The card's backdrop: the theme base, a soft blurred wash of the artwork for its mood, and
 * the floating colour glows on top.
 */
@Composable
private fun ArtworkVibe(url: String?, sc: ShareColors, variant: Int, content: @Composable () -> Unit) {
    Box(
        Modifier
            .fillMaxSize()
            .background(sc.base),
    ) {
        SmartImage(
            model = url,
            contentDescription = null,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = 1.5f
                    scaleY = 1.5f
                    alpha = if (sc.isDark) 0.4f else 0.35f
                }
                .blur(48.dp),
        )
        // A gradient of the artwork's colour, strongest at the top and fading down the card.
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to sc.art.copy(alpha = if (sc.isDark) 0.6f else 0.5f),
                        0.55f to sc.art.copy(alpha = 0.15f),
                        1f to Color.Transparent,
                    ),
                ),
        )
        Box(
            Modifier
                .fillMaxSize()
                .floatingColors(sc, variant, drawBase = false),
        )
        content()
    }
}

@Composable
private fun AuraCanvas(data: WrappedData, type: WrappedCardType, content: CardContent, sc: ShareColors) {
    ArtworkVibe(data.artworkFor(type), sc, type.ordinal) { Column(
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
                modifier = Modifier.fillMaxWidth(0.68f),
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
    ArtworkVibe(data.artworkFor(type), sc, type.ordinal + 2) { Column(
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
                .rotate(-5f),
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
            .border(4.dp, ink.copy(alpha = 0.3f), shape)
            .clip(shape)
            .background(sc.block)
            .background(
                // A soft sheen across the card, like laminated plastic.
                Brush.linearGradient(
                    0f to Color.White.copy(alpha = if (sc.isDark) 0.1f else 0.18f),
                    0.5f to Color.Transparent,
                    1f to Color.Black.copy(alpha = if (sc.isDark) 0.18f else 0.08f),
                ),
            ),
    ) {
        Column(
            Modifier
                .weight(1f)
                .fillMaxHeight()
                .padding(start = 16.dp, end = 12.dp, top = 18.dp, bottom = 16.dp),
        ) {
            Box(
                Modifier
                    .fillMaxWidth(0.8f)
                    .align(Alignment.CenterHorizontally),
                contentAlignment = Alignment.Center,
            ) {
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
            Spacer(Modifier.weight(1f))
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
                .background(ink.copy(alpha = 0.1f))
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
                    stringResource(R.string.wrapped_card_year_wrapped, data.year),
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
        FloatingShape(MaterialShapes.Cookie9Sided.toShape(), sc.blockAlt, 260.dp, Alignment.TopEnd, 110.dp, (-90).dp, 12f) {
            SmartImage(
                model = data.artworkFor(type),
                contentDescription = null,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = 0.45f }
                    .blur(24.dp),
            )
        }
        FloatingShape(MaterialShapes.Clover4Leaf.toShape(), sc.onBlock.copy(alpha = 0.08f), 240.dp, Alignment.BottomStart, (-120).dp, 60.dp, -18f)

        Column(
            Modifier
                .fillMaxSize()
                .padding(22.dp),
        ) {
            YearPill(data, sc, chip = sc.onBlock, onChip = sc.block)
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
            StatRow(content.stats, sc, ink = sc.onBlock, tile = sc.onBlock.copy(alpha = 0.1f))
            Spacer(Modifier.height(14.dp))
            ShareFooter(sc.onBlock)
        }
    }
}

// ------------------------------------------------------------------ SPOTLIGHT

@Composable
private fun SpotlightCanvas(data: WrappedData, type: WrappedCardType, content: CardContent, sc: ShareColors) {
    ArtworkVibe(data.artworkFor(type), sc, type.ordinal + 1) { Column(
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
                    .rotate(14f)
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
            .rotate(-12f)
            .clip(MaterialShapes.Sunny.toShape())
            .background(sc.blockAlt),
        contentAlignment = Alignment.Center,
    ) {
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
            ArtworkVibe(data.topSongs.firstOrNull()?.artUri, sc, 2, inner)
        }
    }
    backdrop {
    Box(Modifier.fillMaxSize()) {
        if (stacked) {
            FloatingShape(MaterialShapes.Flower.toShape(), sc.blockAlt, 230.dp, Alignment.TopEnd, 90.dp, (-80).dp, 0f) {
                SmartImage(
                    model = data.topSongs.firstOrNull()?.artUri,
                    contentDescription = null,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = 0.45f }
                        .blur(24.dp),
                )
            }
        }
        Column(
            Modifier
                .fillMaxSize()
                .padding(22.dp),
        ) {
            YearPill(data, sc, chip = if (stacked) sc.onBlock else sc.chip, onChip = if (stacked) sc.block else sc.onChip)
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
            val tile = ink.copy(alpha = 0.1f)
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
            stringResource(R.string.wrapped_card_year_wrapped, data.year),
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
            .rotate(-4f)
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
        modifier
            .aspectRatio(1f)
            .clip(shape.toShape())
            .background(fill),
        contentAlignment = Alignment.Center,
    ) {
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
    tile: Color = sc.ink.copy(alpha = 0.08f),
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

@Composable
private fun BoxScope.FloatingShape(
    shape: Shape,
    color: Color,
    size: Dp,
    alignment: Alignment,
    x: Dp,
    y: Dp,
    rotation: Float,
    content: @Composable BoxScope.() -> Unit = {},
) {
    Box(
        Modifier
            .align(alignment)
            .offset(x = x, y = y)
            .size(size)
            .rotate(rotation)
            .clip(shape)
            .background(color),
        content = content,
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
