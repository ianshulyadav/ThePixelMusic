package com.unshoo.pixelmusic.presentation.components

import androidx.compose.ui.draw.drawWithCache
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.unshoo.pixelmusic.R
import com.unshoo.pixelmusic.data.stats.PlaybackStatsRepository
import com.unshoo.pixelmusic.presentation.components.cards.SectionHeaderAction
import com.unshoo.pixelmusic.presentation.components.cards.SharedSectionHeader
import com.unshoo.pixelmusic.ui.theme.MinimalShadows
import com.unshoo.pixelmusic.ui.theme.optionalShadow
import com.unshoo.pixelmusic.ui.theme.rememberMinimalShadow

private data class RankedItem(
    val key: String,
    val title: String,
    val playCount: Int,
    val imageModel: Any?,
    val circular: Boolean
)

/**
 * "Most played" home section: segmented Songs / Albums / Artists tabs and a horizontal row
 * of ranked cards. The #1 card is highlighted with the dynamic primary container colour.
 */
@Composable
fun MostPlayedSection(
    summary: PlaybackStatsRepository.PlaybackStatsSummary,
    onSeeAllClick: () -> Unit,
    modifier: Modifier = Modifier,
    artistImages: Map<String, String> = emptyMap(),
    tab: Int,
    onTabChange: (Int) -> Unit,
    rangeLabel: String? = null,
    /** Tap on a song card: play it (with the other top songs queued). */
    onSongClick: ((songId: String, topSongIds: List<String>) -> Unit)? = null,
    /** Tap on an album card: open that album. */
    onAlbumClick: ((album: String) -> Unit)? = null,
    /** Tap on an artist card: open that artist. */
    onArtistClick: ((artist: String) -> Unit)? = null,
    /**
     * When set, the arrow and every card open the full Most listened ranking on the tab
     * that is showing, instead of acting on the card itself.
     */
    onOpenRanking: ((tab: Int) -> Unit)? = null,
) {

    val songs = remember(summary.topSongs) {
        summary.topSongs.take(10).map {
            RankedItem("s_${it.songId}", it.title, it.playCount, it.albumArtUri, circular = false)
        }
    }
    val albums = remember(summary.topAlbums) {
        summary.topAlbums.take(10).map {
            RankedItem("a_${it.album}", it.album, it.playCount, it.albumArtUri, circular = false)
        }
    }
    val artists = remember(summary.topArtists, summary.topSongs, summary.songs, artistImages) {
        // Pre-index artist -> first non-blank artwork once in O(songs) instead of O(artists * songs) splits.
        val artistArtIndex = HashMap<String, String>()
        val allSongs = summary.topSongs + summary.songs
        for (song in allSongs) {
            val uri = song.albumArtUri?.takeIf { it.isNotBlank() } ?: continue
            val fullKey = song.artist.trim().lowercase()
            if (fullKey.isNotEmpty() && fullKey !in artistArtIndex) {
                artistArtIndex[fullKey] = uri
            }
            for (token in song.artist.split(",", "&", " feat.", " ft.")) {
                val key = token.trim().lowercase()
                if (key.isNotEmpty() && key !in artistArtIndex) {
                    artistArtIndex[key] = uri
                }
            }
        }
        summary.topArtists
            .filterNot { a ->
                val n = a.artist.trim().lowercase()
                n.isEmpty() || n == "<unknown>" || n == "unknown" || n == "unknown artist"
            }
            .take(10).map { artist ->
                val normalized = artist.artist.trim().lowercase()
                val art = artistImages[normalized] ?: artistArtIndex[normalized]
                RankedItem("r_${artist.artist}", artist.artist, artist.playCount, art, circular = true)
            }
    }
    if (songs.isEmpty() && albums.isEmpty() && artists.isEmpty()) return

    Column(modifier = modifier.fillMaxWidth()) {
        SharedSectionHeader(
            title = stringResource(R.string.home_most_played_title),
            subtitle = rangeLabel,
            action = SectionHeaderAction.Arrow(
                onClick = { onOpenRanking?.invoke(tab) ?: onSeeAllClick() },
            ),
        )

        Spacer(Modifier.height(14.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            val labels = listOf(
                Triple(R.string.home_most_played_songs, Icons.Rounded.MusicNote, 0),
                Triple(R.string.home_most_played_albums, Icons.Rounded.Album, 1),
                Triple(R.string.home_most_played_artists, Icons.Rounded.Person, 2)
            )
            labels.forEach { (labelRes, icon, index) ->
                MostPlayedTab(
                    label = stringResource(labelRes),
                    icon = icon,
                    selected = tab == index,
                    first = index == 0,
                    last = index == labels.lastIndex,
                    onClick = { onTabChange(index) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        AnimatedContent(
            targetState = tab,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "mostPlayedTab"
        ) { selected ->
            val items = when (selected) {
                0 -> songs
                1 -> albums
                else -> artists
            }
            val shadowsEnabled = com.unshoo.pixelmusic.ui.theme.LocalShadowsEnabled.current
            LazyRow(
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = if (shadowsEnabled) 2.dp else 0.dp,
                    bottom = if (shadowsEnabled) 4.dp else 0.dp,
                ),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                itemsIndexed(items, key = { _, item -> item.key }) { index, item ->
                    // Cards open the full ranking when the host asks for it; otherwise they act
                    // on what they show and only the arrow opens the listening history.
                    val cardClick: () -> Unit = when {
                        onOpenRanking != null -> {
                            { onOpenRanking(selected) }
                        }
                        item.key.startsWith("s_") && onSongClick != null -> {
                            { onSongClick(item.key.removePrefix("s_"), songs.map { it.key.removePrefix("s_") }) }
                        }
                        item.key.startsWith("a_") && onAlbumClick != null -> {
                            { onAlbumClick(item.key.removePrefix("a_")) }
                        }
                        item.key.startsWith("r_") && onArtistClick != null -> {
                            { onArtistClick(item.key.removePrefix("r_")) }
                        }
                        else -> onSeeAllClick
                    }
                    MostPlayedCard(rank = index + 1, item = item, onClick = cardClick)
                }
            }
        }
    }
}

@Composable
private fun MostPlayedTab(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    first: Boolean,
    last: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    val bg by animateColorAsState(if (selected) scheme.inverseSurface else scheme.surfaceContainerHigh, label = "tabBg")
    val fg by animateColorAsState(if (selected) scheme.inverseOnSurface else scheme.onSurface, label = "tabFg")
    val outer = 24.dp
    val inner = 8.dp
    val shape = if (selected) CircleShape else RoundedCornerShape(
        topStart = if (first) outer else inner,
        bottomStart = if (first) outer else inner,
        topEnd = if (last) outer else inner,
        bottomEnd = if (last) outer else inner
    )
    Row(
        modifier = modifier
            .height(48.dp)
            .clip(shape)
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (selected) {
            Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
        }
        Text(
            text = label,
            color = fg,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Card colour picked from the artwork itself: the palette's vibrant swatch, re-toned so it
 * stays rich but soft (fixed lightness, capped saturation) and readable in light/dark themes.
 */
@Composable
internal fun rememberArtworkCardColor(
    imageUrl: String?,
    fallback: Color,
    isDark: Boolean,
    retone: (Int, Boolean) -> Color = ::retoneCardColor,
): Color {
    val context = androidx.compose.ui.platform.LocalContext.current
    val tint = LocalFeedTint.current
    if (tint == FeedTint.Disabled || imageUrl.isNullOrBlank()) return fallback
    // Start from the already-extracted colour when we have it: zero flash, zero LaunchedEffect,
    // zero per-card color tweening during scroll.
    val cached = androidx.compose.runtime.remember(imageUrl, isDark, retone) {
        com.unshoo.pixelmusic.presentation.utils.CardColorExtractor.peekColorArgb(imageUrl)
            ?.let { retone(it, isDark) }
    }
    if (cached != null) return cached

    var target by androidx.compose.runtime.remember(imageUrl, isDark, retone) {
        androidx.compose.runtime.mutableStateOf<Color?>(null)
    }
    if (target == null) {
        val motion = LocalFeedArtworkMotion.current
        androidx.compose.runtime.LaunchedEffect(imageUrl, isDark, retone, motion) {
            // Short debounce cancels extraction when the user flings straight past a card.
            kotlinx.coroutines.delay(120L)
            motion?.awaitPaletteWindow()
            val argb = com.unshoo.pixelmusic.presentation.utils.CardColorExtractor.peekColorArgb(imageUrl)
                ?: com.unshoo.pixelmusic.presentation.utils.CardColorExtractor.extractColorArgb(context, imageUrl)
                ?: return@LaunchedEffect
            motion?.awaitPaletteWindow()
            target = retone(argb, isDark)
        }
    }
    val result = target ?: return fallback
    if (tint != FeedTint.Blend || result == fallback) return result
    return androidx.compose.ui.graphics.lerp(fallback, result, rememberFeedTintProgress(imageUrl, retone, isDark))
}

private fun retoneCardColor(argb: Int, isDark: Boolean): Color {
    val hsl = FloatArray(3)
    androidx.core.graphics.ColorUtils.colorToHSL(argb, hsl)
    hsl[1] = hsl[1].coerceIn(0.28f, 0.62f)
    hsl[2] = if (isDark) 0.30f else 0.80f
    return Color(androidx.core.graphics.ColorUtils.HSLToColor(hsl))
}

/**
 * Soft Material tonal container from the artwork's hue: low saturation, like an M3
 * surface-container tinted by the art (tone ~22 in dark, ~90 in light).
 */
internal fun pastelCardContainer(argb: Int, isDark: Boolean): Color {
    val hsl = FloatArray(3)
    androidx.core.graphics.ColorUtils.colorToHSL(argb, hsl)
    hsl[1] = hsl[1].coerceIn(0.12f, if (isDark) 0.26f else 0.40f)
    hsl[2] = if (isDark) 0.22f else 0.90f
    return Color(androidx.core.graphics.ColorUtils.HSLToColor(hsl))
}

/** Pastel accent of the artwork's hue (M3 primary-style: tone ~80 in dark, ~40 in light). */
internal fun pastelCardAccent(argb: Int, isDark: Boolean): Color {
    val hsl = FloatArray(3)
    androidx.core.graphics.ColorUtils.colorToHSL(argb, hsl)
    hsl[1] = hsl[1].coerceIn(0.30f, 0.55f)
    hsl[2] = if (isDark) 0.80f else 0.40f
    return Color(androidx.core.graphics.ColorUtils.HSLToColor(hsl))
}

@Composable
internal fun playCountLabel(count: Int) = if (count == 1) stringResource(R.string.listened_one_play)
    else stringResource(R.string.presentation_batch_g_stats_n_plays, count)

@Composable
private fun MostPlayedCard(rank: Int, item: RankedItem, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val isDark = com.unshoo.pixelmusic.ui.theme.LocalPixelMusicDarkTheme.current
    val container = rememberArtworkCardColor(item.imageModel as? String, scheme.surfaceContainerHigh, isDark)
    val lightContainer = container.luminance() > 0.45f
    val content = if (lightContainer) Color(0xFF1B1B1F) else Color(0xFFF6F2FA)
    val subContent = content.copy(alpha = 0.80f)
    val badgeBg = androidx.compose.ui.graphics.lerp(container, Color.White, if (lightContainer) 0.45f else 0.62f)
    val badgeFg = Color(0xFF1B1B1F)
    val plays = playCountLabel(item.playCount)
    val cardShape = RoundedCornerShape(30.dp)

    val badge: @Composable (Modifier) -> Unit = { m ->
        Box(
            modifier = m
                .size(40.dp)
                .clip(CircleShape)
                .background(badgeBg),
            contentAlignment = Alignment.Center
        ) {
            Text(text = "#$rank", color = badgeFg, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        }
    }
    val texts: @Composable (Modifier) -> Unit = { m ->
        Column(m) {
            Text(
                text = item.title,
                color = content,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = plays,
                color = subContent,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1
            )
        }
    }

    if (!item.circular) {
        ArtworkFadeCard(
            title = item.title,
            subtitle = plays,
            imageModel = item.imageModel,
            onClick = onClick,
            topStart = { badge(Modifier.padding(12.dp)) }
        )
    } else {
        // Artists: round photo on a card coloured from the photo itself.
        val cardShadow = rememberMinimalShadow(MinimalShadows.Card)
        Column(
            modifier = Modifier
                .width(186.dp)
                .optionalShadow(cardShadow, cardShape)
                .clip(cardShape)
                .background(container)
                .clickable(onClick = onClick)
                .padding(12.dp)
        ) {
            Box {
                SmartImage(
                    model = item.imageModel,
                    contentDescription = item.title,
                    shape = CircleShape,
                    targetSize = MostPlayedCardImageSize,
                    crossfadeDurationMillis = 0,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                )
                badge(Modifier.padding(2.dp))
            }
            Spacer(Modifier.height(10.dp))
            texts(Modifier.padding(horizontal = 6.dp).padding(bottom = 6.dp))
        }
    }
}

/** Cards are 186 dp wide: decode artwork once at a bounded size instead of full resolution. */
private val MostPlayedCardImageSize = coil.size.Size(480, 480)

/**
 * Song / album card: artwork fills the card edge to edge and fades softly into a colour picked
 * from it, with the title and subtitle on the faded part. Used by Most listened (with a rank
 * badge in [topStart]) and by the Quick Picks multi-browse carousel (artist as subtitle, no badge).
 */
@Composable
internal fun ArtworkFadeCard(
    title: String,
    subtitle: String?,
    imageModel: Any?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    topStart: @Composable () -> Unit = {},
    topEnd: @Composable () -> Unit = {}
) {
    val scheme = MaterialTheme.colorScheme
    val isDark = com.unshoo.pixelmusic.ui.theme.LocalPixelMusicDarkTheme.current
    val container = rememberArtworkCardColor(imageModel as? String, scheme.surfaceContainerHigh, isDark)
    val lightContainer = container.luminance() > 0.45f
    val content = if (lightContainer) Color(0xFF1B1B1F) else Color(0xFFF6F2FA)
    val cardShape = RoundedCornerShape(30.dp)
    val cardShadow = rememberMinimalShadow(MinimalShadows.Card)
    Box(
        modifier = modifier
            .width(186.dp)
            .height(226.dp)
            .optionalShadow(cardShadow, cardShape)
            .clip(cardShape)
            .background(container)
            .clickable(onClick = onClick)
    ) {
        SmartImage(
            model = imageModel,
            contentDescription = title,
            targetSize = MostPlayedCardImageSize,
            crossfadeDurationMillis = 0,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            Modifier
                .fillMaxSize()
                .drawWithCache {
                    val fade = androidx.compose.ui.graphics.Brush.verticalGradient(
                        0f to Color.Transparent,
                        0.42f to Color.Transparent,
                        0.72f to container.copy(alpha = 0.78f),
                        1f to container
                    )
                    onDrawBehind { drawRect(fade) }
                }
        )
        Box(Modifier.align(Alignment.TopStart)) { topStart() }
        Box(Modifier.align(Alignment.TopEnd)) { topEnd() }
        Column(Modifier.align(Alignment.BottomStart).padding(start = 16.dp, end = 12.dp, bottom = 16.dp)) {
            Text(
                text = title,
                color = content,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    color = content.copy(alpha = 0.80f),
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
