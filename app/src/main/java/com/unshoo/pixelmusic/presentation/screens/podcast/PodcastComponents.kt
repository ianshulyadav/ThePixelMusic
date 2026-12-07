@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.unshoo.pixelmusic.presentation.screens.podcast

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Podcasts
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.animation.core.animateDpAsState
import coil.compose.AsyncImagePainter
import kotlin.math.abs
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.unshoo.pixelmusic.data.feed.PodcastEpisode
import com.unshoo.pixelmusic.data.feed.PodcastShow
import com.unshoo.pixelmusic.presentation.components.SmartImage
import com.unshoo.pixelmusic.presentation.components.SmartImageCardTargetSize
import com.unshoo.pixelmusic.presentation.components.pastelCardAccent
import com.unshoo.pixelmusic.presentation.components.pastelCardContainer
import com.unshoo.pixelmusic.presentation.components.rememberArtworkCardColor
import com.unshoo.pixelmusic.ui.theme.GoogleSansRounded
import com.unshoo.pixelmusic.ui.theme.LocalPixelMusicDarkTheme
import racra.compose.smooth_corner_rect_library.AbsoluteSmoothCornerShape

internal fun formatEpisodeDuration(seconds: Int?): String? {
    if (seconds == null || seconds <= 0) return null
    val h = seconds / 3600
    val m = (seconds % 3600) / 60
    return when {
        h > 0 && m > 0 -> "$h hr $m min"
        h > 0 -> "$h hr"
        m > 0 -> "$m min"
        else -> "$seconds sec"
    }
}

/** Card colours taken from the artwork, the same pastel family the Quick Picks cards use. */
@Immutable
internal data class PodcastCardColors(
    val container: Color,
    val content: Color,
    val subContent: Color,
    val accent: Color,
    val onAccent: Color,
)

@Composable
internal fun rememberPodcastCardColors(artworkUrl: String?): PodcastCardColors {
    val scheme = MaterialTheme.colorScheme
    val isDark = LocalPixelMusicDarkTheme.current
    val container = rememberArtworkCardColor(artworkUrl, scheme.surfaceContainerHigh, isDark, ::pastelCardContainer)
    val accent = rememberArtworkCardColor(artworkUrl, scheme.primary, isDark, ::pastelCardAccent)
    val content = if (container.luminance() > 0.45f) Color(0xFF1B1B1F) else Color(0xFFF6F2FA)
    val onAccent = if (accent.luminance() > 0.4f) lerp(accent, Color.Black, 0.82f) else Color.White
    return PodcastCardColors(container, content, content.copy(alpha = 0.78f), accent, onAccent)
}

/** Width / height of artwork seen so far, so a card keeps its shape when it scrolls back in. */
private object ArtworkAspectCache {
    private val cache = object : android.util.LruCache<String, Float>(512) {}
    operator fun get(url: String): Float? = cache.get(url)
    operator fun set(url: String, aspect: Float) { cache.put(url, aspect) }
}

private const val MIN_CARD_ASPECT = 0.7f
private const val MAX_CARD_ASPECT = 1.8f

/**
 * Card width for artwork drawn at [height]: follows the artwork's real shape (measured once it
 * loads, YouTube's reported size until then), so wide thumbnails aren't cropped to a square.
 */
@Composable
private fun rememberArtworkWidth(url: String?, hint: Float?, height: Dp): Pair<Dp, (Float) -> Unit> {
    var measured by remember(url) { mutableStateOf(url?.let { ArtworkAspectCache[it] }) }
    val aspect = (measured ?: hint ?: 1f).coerceIn(MIN_CARD_ASPECT, MAX_CARD_ASPECT)
    val width by animateDpAsState(height * aspect, label = "artWidth")
    val onMeasured: (Float) -> Unit = { value ->
        if (url != null && value.isFinite() && value > 0f) {
            ArtworkAspectCache[url] = value
            if (measured == null || abs(measured!! - value) > 0.02f) measured = value
        }
    }
    return width to onMeasured
}

/** Show or episode artwork; reports the loaded image's width / height through [onAspect]. */
@Composable
internal fun PodcastArtwork(
    url: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    corner: Dp = 18.dp,
    onAspect: ((Float) -> Unit)? = null,
) {
    val shape = AbsoluteSmoothCornerShape(corner, 60)
    if (url.isNullOrBlank()) {
        Box(
            modifier.clip(shape).background(MaterialTheme.colorScheme.surfaceContainerHighest),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Rounded.Podcasts,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.size(36.dp),
            )
        }
    } else {
        SmartImage(
            model = url,
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            targetSize = SmartImageCardTargetSize,
            shape = shape,
            modifier = modifier,
            onState = onAspect?.let { report ->
                { state ->
                    if (state is AsyncImagePainter.State.Success) {
                        val size = state.painter.intrinsicSize
                        if (size.width > 0f && size.height > 0f) report(size.width / size.height)
                    }
                }
            },
        )
    }
}

/**
 * Section title in the home screen's style; with [onMoreClick] it gets the same arrow pill
 * as Most listened, opening the full list.
 */
@Composable
internal fun PodcastSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onMoreClick: (() -> Unit)? = null,
) {
    Row(
        modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    fontFamily = GoogleSansRounded,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                fontFamily = GoogleSansRounded,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (onMoreClick != null) {
            Spacer(Modifier.width(12.dp))
            Box(
                modifier = Modifier
                    .height(40.dp)
                    .width(64.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                    .clickable(onClick = onMoreClick),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = "See all $title",
                    tint = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

private val CardShape = RoundedCornerShape(24.dp)
private val CardArtSize = 136.dp
/** Height of show artwork in sideways rows; widths follow each artwork. */
private val ShowRowArtHeight = 150.dp
/** Height of episode thumbnails in sideways shelves: a 16:9 thumbnail is ~312dp wide. */
private val EpisodeRowArtHeight = 176.dp
private const val EPISODE_DEFAULT_ASPECT = 16f / 9f

/** "1:09:19" / "42:07" as on video thumbnails. */
internal fun formatEpisodeClock(seconds: Int?): String? {
    if (seconds == null || seconds <= 0) return null
    val h = seconds / 3600
    val m = (seconds % 3600) / 60
    val s = seconds % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

/**
 * A show: artwork inside a pastel card taken from its colours, title and author underneath. With [adaptiveWidth] the artwork keeps its
 * shape at a fixed height, so every card in a row is the same height.
 */
@Composable
internal fun PodcastShowCard(
    show: PodcastShow,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    artSize: Dp = CardArtSize,
    adaptiveWidth: Boolean = false,
) {
    val colors = rememberPodcastCardColors(show.artworkUrl)
    val (adaptiveArtWidth, onAspect) = rememberArtworkWidth(show.artworkUrl, show.artworkAspect, artSize)
    val artWidth = if (adaptiveWidth) adaptiveArtWidth else artSize
    Column(
        modifier
            .width(artWidth + 16.dp)
            .clip(CardShape)
            .background(colors.container)
            .clickable(onClick = onClick)
            .padding(8.dp)
    ) {
        PodcastArtwork(
            show.artworkUrl,
            show.title,
            Modifier.width(artWidth).height(artSize),
            corner = 18.dp,
            onAspect = if (adaptiveWidth) onAspect else null,
        )
        CardCaption(title = show.title, subtitle = show.author ?: "Podcast", colors = colors)
    }
}

/**
 * An episode: a wide thumbnail with its length in a corner badge, the title and
 * "date • show" underneath, like YouTube Music's episode shelves.
 */
@Composable
internal fun PodcastEpisodeCard(
    episode: PodcastEpisode,
    isCurrent: Boolean,
    isPlaying: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    artSize: Dp = CardArtSize,
    adaptiveWidth: Boolean = false,
) {
    val colors = rememberPodcastCardColors(episode.artworkUrl)
    val (adaptiveArtWidth, onAspect) = rememberArtworkWidth(
        episode.artworkUrl,
        episode.artworkAspect ?: EPISODE_DEFAULT_ASPECT,
        artSize,
    )
    val artWidth = if (adaptiveWidth) adaptiveArtWidth else artSize
    Column(
        modifier
            .width(artWidth + 16.dp)
            .clip(CardShape)
            .background(colors.container)
            .clickable(onClick = onClick)
            .padding(8.dp)
    ) {
        Box(Modifier.width(artWidth).height(artSize)) {
            PodcastArtwork(
                episode.artworkUrl,
                episode.title,
                Modifier.fillMaxSize(),
                corner = 18.dp,
                onAspect = if (adaptiveWidth) onAspect else null,
            )
            formatEpisodeClock(episode.durationSeconds)?.let { clock ->
                Text(
                    text = clock,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = GoogleSansRounded,
                    color = Color.White,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.Black.copy(alpha = 0.72f))
                        .padding(horizontal = 7.dp, vertical = 2.dp),
                )
            }
            if (isCurrent) {
                Surface(
                    shape = CircleShape,
                    color = colors.accent,
                    modifier = Modifier.align(Alignment.BottomStart).padding(8.dp).size(34.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            if (isPlaying) Icons.Rounded.Equalizer else Icons.Rounded.PlayArrow,
                            contentDescription = "Now playing",
                            tint = colors.onAccent,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }
        CardCaption(
            title = episode.title,
            subtitle = listOfNotNull(
                episode.dateText?.takeIf { it.isNotBlank() },
                episode.showTitle?.takeIf { it.isNotBlank() },
            ).joinToString(" • ").ifBlank { formatEpisodeDuration(episode.durationSeconds) ?: "Episode" },
            colors = colors,
        )
    }
}

@Composable
private fun CardCaption(title: String, subtitle: String, colors: PodcastCardColors) {
    Column(Modifier.padding(start = 6.dp, end = 4.dp, top = 8.dp, bottom = 4.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            fontFamily = GoogleSansRounded,
            color = colors.content,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            fontFamily = GoogleSansRounded,
            color = colors.subContent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun PodcastShowRow(
    shows: List<PodcastShow>,
    onShowClick: (PodcastShow) -> Unit,
    artSize: Dp = ShowRowArtHeight,
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        items(shows, key = { it.browseId }) { show ->
            PodcastShowCard(show, onClick = { onShowClick(show) }, artSize = artSize, adaptiveWidth = true)
        }
    }
}

/** Episodes scrolled sideways as wide thumbnails, all the same height. */
@Composable
internal fun PodcastEpisodeShelf(
    episodes: List<PodcastEpisode>,
    currentSongId: String?,
    isPlaying: Boolean,
    onEpisodeClick: (PodcastEpisode) -> Unit,
    onReachEnd: (() -> Unit)? = null,
    isLoadingMore: Boolean = false,
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.Top,
    ) {
        itemsIndexed(episodes, key = { _, ep -> ep.videoId }) { index, ep ->
            if (onReachEnd != null && index >= episodes.size - 4) {
                LaunchedEffect(episodes.size) { onReachEnd() }
            }
            PodcastEpisodeCard(
                episode = ep,
                isCurrent = currentSongId == "youtube_${ep.videoId}",
                isPlaying = isPlaying,
                onClick = { onEpisodeClick(ep) },
                artSize = EpisodeRowArtHeight,
                adaptiveWidth = true,
            )
        }
        if (isLoadingMore) {
            item(key = "loading_more") {
                Box(Modifier.size(CardArtSize / 2), contentAlignment = Alignment.Center) {
                    androidx.compose.material3.ContainedLoadingIndicator()
                }
            }
        }
    }
}

/** Full-width episode row for vertical lists (a show's episodes, the Episodes search tab). */
@Composable
internal fun PodcastEpisodeRow(
    episode: PodcastEpisode,
    isCurrent: Boolean,
    isPlaying: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showShowTitle: Boolean = true,
    onShowClick: (() -> Unit)? = null,
) {
    val colors = rememberPodcastCardColors(episode.artworkUrl)
    Row(
        modifier
            .fillMaxWidth()
            .clip(AbsoluteSmoothCornerShape(22.dp, 60))
            .background(colors.container)
            .clickable(onClick = onClick)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PodcastArtwork(episode.artworkUrl, episode.title, Modifier.size(64.dp), corner = 14.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            if (showShowTitle && !episode.showTitle.isNullOrBlank()) {
                Text(
                    text = episode.showTitle,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Medium,
                    color = colors.subContent,
                    fontFamily = GoogleSansRounded,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = if (onShowClick != null) Modifier.clickable(onClick = onShowClick) else Modifier,
                )
            }
            Text(
                text = episode.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                fontFamily = GoogleSansRounded,
                color = colors.content,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val meta = listOfNotNull(episode.dateText, formatEpisodeDuration(episode.durationSeconds)).joinToString(" • ")
            if (meta.isNotBlank()) {
                Text(
                    text = meta,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.subContent,
                    fontFamily = GoogleSansRounded,
                    maxLines = 1,
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Surface(shape = CircleShape, color = colors.accent, modifier = Modifier.size(44.dp)) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    if (isCurrent && isPlaying) Icons.Rounded.Equalizer else Icons.Rounded.PlayArrow,
                    contentDescription = "Play episode",
                    tint = colors.onAccent,
                )
            }
        }
    }
}
