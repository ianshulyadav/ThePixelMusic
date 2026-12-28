package com.unshoo.pixelmusic.presentation.screens.search.components

import com.unshoo.pixelmusic.R
import androidx.compose.ui.res.stringResource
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Podcasts
import androidx.compose.material.icons.rounded.SentimentSatisfied
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.unshoo.pixelmusic.data.model.SearchHistoryItem
import com.unshoo.pixelmusic.data.preferences.RecentSearchPick
import com.unshoo.pixelmusic.presentation.components.bounceClick
import com.unshoo.pixelmusic.ui.theme.GoogleSansRounded
import com.unshoo.pixelmusic.ui.theme.LocalPixelMusicDarkTheme
import racra.compose.smooth_corner_rect_library.AbsoluteSmoothCornerShape

/**
 * Material 3 Expressive Card matching the reference design:
 * Smooth rounded corners, circular icon badge, title and subtitle.
 */
@Composable
fun BrowseDiscoverCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    badgeBgColor: Color,
    badgeIconColor: Color,
    cardBgGradient: List<Color>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cardShape = remember { AbsoluteSmoothCornerShape(22.dp, 60) }

    Surface(
        modifier = modifier
            .height(126.dp)
            .bounceClick(scaleDown = 0.96f) { onClick() },
        shape = cardShape,
        color = Color.Transparent,
        shadowElevation = 0.dp
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(brush = Brush.verticalGradient(cardBgGradient))
                .padding(horizontal = 14.dp, vertical = 11.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Top Circular Icon Badge
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(badgeBgColor),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = badgeIconColor,
                        modifier = Modifier.size(20.dp)
                    )
                }

                // Bottom Titles
                Column(
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = title,
                        fontFamily = GoogleSansRounded,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.5.sp,
                        lineHeight = 19.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = subtitle,
                        fontFamily = GoogleSansRounded,
                        fontWeight = FontWeight.Normal,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/**
 * 2x2 Grid Section for Browse & Discover
 */
@Composable
fun BrowseDiscoverSection(
    onNewReleasesClick: () -> Unit,
    onChartsClick: () -> Unit,
    onMoodsGenresClick: () -> Unit,
    onPodcastsClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = LocalPixelMusicDarkTheme.current

    // Dynamic Material 3 palettes based on current app UI & wallpaper theme
    val newReleasesGradient = listOf(
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (isDark) 0.35f else 0.50f),
        MaterialTheme.colorScheme.surfaceContainerHigh
    )
    val newReleasesBadgeBg = MaterialTheme.colorScheme.primaryContainer
    val newReleasesBadgeIcon = MaterialTheme.colorScheme.onPrimaryContainer

    val chartsGradient = listOf(
        MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = if (isDark) 0.35f else 0.50f),
        MaterialTheme.colorScheme.surfaceContainerHigh
    )
    val chartsBadgeBg = MaterialTheme.colorScheme.tertiaryContainer
    val chartsBadgeIcon = MaterialTheme.colorScheme.onTertiaryContainer

    val moodsGradient = listOf(
        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = if (isDark) 0.35f else 0.50f),
        MaterialTheme.colorScheme.surfaceContainerHigh
    )
    val moodsBadgeBg = MaterialTheme.colorScheme.secondaryContainer
    val moodsBadgeIcon = MaterialTheme.colorScheme.onSecondaryContainer

    val podcastsGradient = listOf(
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (isDark) 0.40f else 0.55f),
        MaterialTheme.colorScheme.surfaceContainerHigh
    )
    val podcastsBadgeBg = MaterialTheme.colorScheme.surfaceVariant
    val podcastsBadgeIcon = MaterialTheme.colorScheme.onSurfaceVariant

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = stringResource(R.string.ui_label_browse_discover),
            fontFamily = GoogleSansRounded,
            fontWeight = FontWeight.Bold,
            fontSize = 18.5.sp,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(start = 2.dp, bottom = 0.dp)
        )

        val card0: @Composable (Modifier) -> Unit = { cardModifier ->
            BrowseDiscoverCard(
                title = stringResource(R.string.ui_label_new_releases),
                subtitle = stringResource(R.string.ui_label_fresh_albums_singles),
                icon = Icons.Rounded.Album,
                badgeBgColor = newReleasesBadgeBg,
                badgeIconColor = newReleasesBadgeIcon,
                cardBgGradient = newReleasesGradient,
                onClick = onNewReleasesClick,
                modifier = cardModifier
            )
        }
        val card1: @Composable (Modifier) -> Unit = { cardModifier ->
            BrowseDiscoverCard(
                title = stringResource(R.string.ui_label_charts),
                subtitle = stringResource(R.string.ui_label_top_trending_tracks),
                icon = Icons.AutoMirrored.Rounded.TrendingUp,
                badgeBgColor = chartsBadgeBg,
                badgeIconColor = chartsBadgeIcon,
                cardBgGradient = chartsGradient,
                onClick = onChartsClick,
                modifier = cardModifier
            )
        }
        val card2: @Composable (Modifier) -> Unit = { cardModifier ->
            BrowseDiscoverCard(
                title = stringResource(R.string.ui_label_moods_genres_alt),
                subtitle = stringResource(R.string.ui_label_vibes_for_every_mood),
                icon = Icons.Rounded.SentimentSatisfied,
                badgeBgColor = moodsBadgeBg,
                badgeIconColor = moodsBadgeIcon,
                cardBgGradient = moodsGradient,
                onClick = onMoodsGenresClick,
                modifier = cardModifier
            )
        }
        val card3: @Composable (Modifier) -> Unit = { cardModifier ->
            BrowseDiscoverCard(
                title = stringResource(R.string.ui_label_podcasts),
                subtitle = stringResource(R.string.ui_label_shows_episodes),
                icon = Icons.Rounded.Podcasts,
                badgeBgColor = podcastsBadgeBg,
                badgeIconColor = podcastsBadgeIcon,
                cardBgGradient = podcastsGradient,
                onClick = onPodcastsClick,
                modifier = cardModifier
            )
        }

        // Landscape has the width for all four cards in one row (and not the height for two).
        if (com.unshoo.pixelmusic.presentation.components.LocalAppWindowLayout.current.isLandscape) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                card0(Modifier.weight(1f))
                card1(Modifier.weight(1f))
                card2(Modifier.weight(1f))
                card3(Modifier.weight(1f))
            }
        } else {
            // Row 1: New releases + Charts
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                card0(Modifier.weight(1f))
                card1(Modifier.weight(1f))
            }

            // Row 2: Moods & genres + Podcasts
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                card2(Modifier.weight(1f))
                card3(Modifier.weight(1f))
            }
        }
    }
}

/**
 * Full-width stadium pill for individual recent search items.
 */
@Composable
fun RecentSearchPillItem(
    query: String,
    onClick: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = LocalPixelMusicDarkTheme.current
    val pillBgColor = MaterialTheme.colorScheme.surfaceContainerLow
    val badgeBgColor = MaterialTheme.colorScheme.secondaryContainer
    val badgeIconTint = MaterialTheme.colorScheme.onSecondaryContainer

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(50.dp)
            .bounceClick(scaleDown = 0.98f) { onClick() },
        shape = CircleShape,
        color = pillBgColor,
        shadowElevation = 0.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 8.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Circular history icon badge
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(badgeBgColor),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.History,
                    contentDescription = null,
                    tint = badgeIconTint,
                    modifier = Modifier.size(17.dp)
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Text(
                text = query,
                fontFamily = GoogleSansRounded,
                fontWeight = FontWeight.Normal,
                fontSize = 14.5.sp,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )

            IconButton(
                onClick = onDelete,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = stringResource(R.string.ui_label_remove_search),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                    modifier = Modifier.size(19.dp)
                )
            }
        }
    }
}

/**
 * Vertical section for Recent searches with header and "Clear all" button.
 */
@Composable
fun RecentSearchesSection(
    searchHistory: List<SearchHistoryItem>,
    onItemClick: (String) -> Unit,
    onItemDelete: (String) -> Unit,
    onClearAll: () -> Unit,
    modifier: Modifier = Modifier,
    picks: List<RecentSearchPick> = emptyList(),
    onPickClick: (RecentSearchPick) -> Unit = {},
    onPickDelete: (RecentSearchPick) -> Unit = {}
) {
    if (picks.isEmpty() && searchHistory.isEmpty()) return

    val mixedEntries = remember(picks, searchHistory) {
        mergeRecentSearches(picks, searchHistory)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.ui_label_recent_searches),
                fontFamily = GoogleSansRounded,
                fontWeight = FontWeight.Bold,
                fontSize = 18.5.sp,
                color = MaterialTheme.colorScheme.onSurface
            )

            TextButton(
                onClick = onClearAll,
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
            ) {
                Text(
                    text = stringResource(R.string.ui_label_clear_all),
                    fontFamily = GoogleSansRounded,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.5.sp,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        // Mixed chronological list of played/opened results and entered search queries.
        mixedEntries.forEach { entry ->
            when (entry) {
                is RecentSearchEntry.Pick -> RecentSearchPickItem(
                    pick = entry.pick,
                    onClick = { onPickClick(entry.pick) },
                    onDelete = {
                        entry.query?.let { onItemDelete(it.query) }
                        onPickDelete(entry.pick)
                    }
                )
                is RecentSearchEntry.Query -> RecentSearchQueryItem(
                    query = entry.item.query,
                    onClick = { onItemClick(entry.item.query) },
                    onDelete = { onItemDelete(entry.item.query) }
                )
            }
        }
    }
}

internal fun mergeRecentSearches(
    picks: List<RecentSearchPick>,
    history: List<SearchHistoryItem>
): List<RecentSearchEntry> {
    // Keep the newest spelling of each query, including history saved before deduplication.
    val queries = history.sortedBy { it.timestamp }.associateBy { it.query.trim().lowercase() }
    val pickedTitles = picks.mapTo(mutableSetOf()) { it.title.trim().lowercase() }
    return buildList<RecentSearchEntry> {
        picks.forEach { pick ->
            val query = queries[pick.title.trim().lowercase()]
            add(RecentSearchEntry.Pick(pick, query))
        }
        queries.forEach { (key, item) ->
            if (key !in pickedTitles) add(RecentSearchEntry.Query(item))
        }
    }.sortedByDescending { it.timestamp }.take(12)
}

internal sealed interface RecentSearchEntry {
    val timestamp: Long

    data class Pick(
        val pick: RecentSearchPick,
        val query: SearchHistoryItem?
    ) : RecentSearchEntry {
        override val timestamp: Long get() = maxOf(pick.timestamp, query?.timestamp ?: 0L)
    }

    data class Query(val item: SearchHistoryItem) : RecentSearchEntry {
        override val timestamp: Long get() = item.timestamp
    }
}

@Composable
private fun RecentSearchQueryItem(
    query: String,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(60.dp)
            .bounceClick(scaleDown = 0.98f) { onClick() },
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shadowElevation = 0.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 8.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.History,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(21.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = query,
                fontFamily = GoogleSansRounded,
                fontWeight = FontWeight.Medium,
                fontSize = 14.5.sp,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = onDelete,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = stringResource(R.string.ui_label_remove_from_recent),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                    modifier = Modifier.size(19.dp)
                )
            }
        }
    }
}

@Composable
private fun RecentSearchPickItem(
    pick: RecentSearchPick,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    val isArtist = pick.type == RecentSearchPick.Type.ARTIST
    val typeLabel = when (pick.type) {
        RecentSearchPick.Type.SONG -> "Song"
        RecentSearchPick.Type.ARTIST -> "Artist"
        RecentSearchPick.Type.ALBUM -> "Album"
        RecentSearchPick.Type.PLAYLIST -> "Playlist"
    }
    val artShape = if (isArtist) CircleShape else androidx.compose.foundation.shape.RoundedCornerShape(12.dp)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(60.dp)
            .bounceClick(scaleDown = 0.98f) { onClick() },
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shadowElevation = 0.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 8.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            com.unshoo.pixelmusic.presentation.components.SmartImage(
                model = pick.artUrl,
                contentDescription = null,
                shape = artShape,
                targetSize = coil.size.Size(144, 144),
                isThumbnail = true,
                modifier = Modifier
                    .size(44.dp)
                    .clip(artShape)
            )
            Spacer(modifier = Modifier.width(12.dp))
            androidx.compose.foundation.layout.Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = pick.title,
                    fontFamily = GoogleSansRounded,
                    fontWeight = FontWeight.Medium,
                    fontSize = 14.5.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (isArtist || pick.subtitle.isBlank()) typeLabel else "$typeLabel · ${pick.subtitle}",
                    fontFamily = GoogleSansRounded,
                    fontSize = 12.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = stringResource(R.string.ui_label_remove_from_recent),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                    modifier = Modifier.size(19.dp)
                )
            }
        }
    }
}
