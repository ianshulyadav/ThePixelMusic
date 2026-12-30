package com.unshoo.pixelmusic.presentation.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.layout.LazyLayoutCacheWindow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.unshoo.pixelmusic.R
import com.unshoo.pixelmusic.data.model.Song
import com.unshoo.pixelmusic.ui.theme.LocalPixelMusicDarkTheme
import com.unshoo.pixelmusic.ui.theme.LocalShadowsEnabled
import com.unshoo.pixelmusic.ui.theme.MinimalShadows
import com.unshoo.pixelmusic.ui.theme.optionalShadow
import com.unshoo.pixelmusic.ui.theme.rememberMinimalShadow
import kotlinx.collections.immutable.ImmutableList

internal val RecentlyAddedCardWidth = 168.dp
private val LatestArtSize = 120.dp
private val RowArtSize = 56.dp
private val BadgeSize = 34.dp
/** How far the NEW badge sticks out past the artwork's top-left corner. */
private val BadgeOverhang = 3.dp
/** Width of the notch cut into the artwork around the badge. */
private val BadgeCutout = 2.dp
private const val NEW_WINDOW_MS = 7L * 24 * 60 * 60 * 1000
private const val DAY_MS = 24L * 60 * 60 * 1000
private const val ROWS_PER_PAGE = 3

/**
 * Home "Recently added": the newest song as a large "Latest addition" card (artwork with a
 * NEW badge, title, artist and a pill with how long ago it was added), then the rest as
 * pages of three dated rows, as wide as that card, that swipe sideways and snap.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun RecentlyAddedSection(
    songs: ImmutableList<Song>,
    currentSongId: String?,
    onSongClick: (Song) -> Unit,
    modifier: Modifier = Modifier
) {
    if (songs.isEmpty()) return
    val now = remember { System.currentTimeMillis() }
    val latest = songs.first()

    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.home_recently_added_title),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(start = 20.dp, end = 16.dp, bottom = 12.dp)
        )

        LatestAdditionCard(
            song = latest,
            addedMs = latest.addedMs(),
            now = now,
            isCurrent = latest.id == currentSongId,
            onClick = { onSongClick(latest) },
            modifier = Modifier.padding(horizontal = 16.dp)
        )

        if (songs.size > 1) {
            Spacer(Modifier.height(10.dp))
            SongRowPages(
                songs = songs.drop(1),
                currentSongId = currentSongId,
                onSongClick = onSongClick,
                trailing = { song ->
                    val label = remember(song.dateAdded, now) { rowDateLabel(song.addedMs(), now) }
                    if (label != null) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            modifier = Modifier.padding(start = 8.dp, end = 6.dp)
                        )
                    }
                }
            )
        }
    }
}

/**
 * Song rows (artwork, title, artist and an optional trailing slot) in pages of three that
 * swipe sideways and snap. Each page is as wide as the screen minus the 16 dp margins.
 * Used by Recently added (trailing = the date) and Quick Picks (trailing = playing indicator).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun SongRowPages(
    songs: List<Song>,
    currentSongId: String?,
    onSongClick: (Song) -> Unit,
    modifier: Modifier = Modifier,
    trailing: @Composable (Song) -> Unit = {}
) {
    val pages = remember(songs) { songs.chunked(ROWS_PER_PAGE) }
    if (pages.isEmpty()) return
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val pageWidth = maxWidth - 32.dp
        val density = LocalDensity.current.density
        val artworkSize = remember(density) { smartImageTargetSizeFor(RowArtSize, density) }
        val cacheWindow = remember { LazyLayoutCacheWindow(ahead = 180.dp, behind = 180.dp) }
        val listState = rememberLazyListState(cacheWindow = cacheWindow)
        val shadowsEnabled = LocalShadowsEnabled.current
        LazyRow(
            state = listState,
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = if (shadowsEnabled) 1.dp else 0.dp,
                bottom = if (shadowsEnabled) 2.dp else 0.dp,
            ),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            flingBehavior = rememberSnapFlingBehavior(listState, SnapPosition.Start)
        ) {
            itemsIndexed(pages, key = { _, page -> page.first().id }, contentType = { _, _ -> "song_row_page" }) { _, page ->
                Column(
                    modifier = Modifier.width(pageWidth),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    page.forEach { song ->
                        SongRowCard(
                            song = song,
                            artworkSize = artworkSize,
                            isCurrent = song.id == currentSongId,
                            onClick = { onSongClick(song) },
                            trailing = { trailing(song) }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun LatestAdditionCard(
    song: Song,
    addedMs: Long,
    now: Long,
    isCurrent: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    val isDark = LocalPixelMusicDarkTheme.current
    val container = rememberArtworkCardColor(song.albumArtUriString, scheme.surfaceContainerHigh, isDark)
    val lightContainer = container.luminance() > 0.45f
    val content = if (lightContainer) Color(0xFF1B1B1F) else Color(0xFFF6F2FA)
    val accent = lerp(container, if (lightContainer) Color.Black else Color.White, 0.72f)
    val pillBg = lerp(container, if (lightContainer) Color.Black else Color.White, 0.12f)
    val shape = RoundedCornerShape(28.dp)
    val cardShadow = rememberMinimalShadow(MinimalShadows.Card)
    val density = LocalDensity.current.density
    val artworkSize = remember(density) { smartImageTargetSizeFor(LatestArtSize, density) }
    val addedLabel = remember(addedMs, now) { relativeAddedLabel(addedMs, now) }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .optionalShadow(cardShadow, shape)
            .clip(shape)
            .background(container)
            .then(if (isCurrent) Modifier.border(2.dp, content.copy(alpha = 0.8f), shape) else Modifier)
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box {
            SmartImage(
                model = song.albumArtUriString,
                contentDescription = song.title,
                shape = RoundedCornerShape(20.dp),
                targetSize = artworkSize,
                modifier = Modifier.size(LatestArtSize)
            )
            if (addedMs > 0 && now - addedMs < NEW_WINDOW_MS) {
                // The badge sits on the artwork's top-left corner, slightly past its edge, and the
                // artwork is cut out around it: a ring in the card colour, a little larger than
                // the badge, is drawn first so the art looks notched. primaryFixed /
                // onPrimaryFixed keep a light badge with dark text in both themes.
                val badgeShape = MaterialShapes.Cookie9Sided.toShape()
                Box(
                    modifier = Modifier
                        .offset(x = -(BadgeOverhang + BadgeCutout), y = -(BadgeOverhang + BadgeCutout))
                        .size(BadgeSize + BadgeCutout * 2)
                        .clip(badgeShape)
                        .background(container)
                )
                Box(
                    modifier = Modifier
                        .offset(x = -BadgeOverhang, y = -BadgeOverhang)
                        .size(BadgeSize)
                        .clip(badgeShape)
                        .background(scheme.primaryFixed),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.home_recently_added_new),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, letterSpacing = 0.3.sp),
                        fontWeight = FontWeight.SemiBold,
                        color = scheme.onPrimaryFixed,
                        maxLines = 1
                    )
                }
            }
        }
        Spacer(Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.home_recently_added_latest),
                style = MaterialTheme.typography.labelLarge,
                color = content.copy(alpha = 0.75f),
                maxLines = 1
            )
            Text(
                text = song.title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = accent,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (song.displayArtist.isNotBlank()) {
                Text(
                    text = song.displayArtist,
                    style = MaterialTheme.typography.bodyMedium,
                    color = content.copy(alpha = 0.8f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (addedLabel != null) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = addedLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = content.copy(alpha = 0.85f),
                    maxLines = 1,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(pillBg)
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }
    }
}

@Composable
private fun SongRowCard(
    song: Song,
    artworkSize: coil.size.Size,
    isCurrent: Boolean,
    onClick: () -> Unit,
    trailing: @Composable () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val rowShape = remember { RoundedCornerShape(20.dp) }
    val rowShadow = rememberMinimalShadow(MinimalShadows.Subtle)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .optionalShadow(rowShadow, rowShape)
            .clip(rowShape)
            .background(scheme.surfaceContainer)
            .clickable(onClick = onClick)
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SmartImage(
            model = song.albumArtUriString,
            contentDescription = song.title,
            shape = RoundedCornerShape(14.dp),
            targetSize = artworkSize,
            modifier = Modifier.size(RowArtSize)
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = song.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Medium,
                color = if (isCurrent) scheme.primary else scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (song.displayArtist.isNotBlank()) {
                Text(
                    text = song.displayArtist,
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        trailing()
    }
}

/** date_added in milliseconds (MediaStore stores seconds). */
private fun Song.addedMs(): Long =
    if (dateAdded in 1 until 100_000_000_000L) dateAdded * 1000 else dateAdded

private fun relativeAddedLabel(addedMs: Long, now: Long): String? {
    if (addedMs <= 0L) return null
    val days = ((now - addedMs) / DAY_MS).coerceAtLeast(0)
    return when {
        days == 0L -> "Today"
        days == 1L -> "Yesterday"
        days < 7 -> "$days days ago"
        days < 30 -> "${days / 7} wk ago"
        days < 365 -> "${days / 30} mo ago"
        else -> "${days / 365} yr ago"
    }
}

/** Rows: "6 days ago" within the last week, otherwise the date ("November 21", with year if older). */
private fun rowDateLabel(addedMs: Long, now: Long): String? {
    if (addedMs <= 0L) return null
    if (now - addedMs < NEW_WINDOW_MS) return relativeAddedLabel(addedMs, now)
    return com.unshoo.pixelmusic.presentation.components.cards.DateLabelFormatter.formatMonthDay(addedMs, now)
}
