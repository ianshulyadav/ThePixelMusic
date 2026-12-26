package com.unshoo.pixelmusic.presentation.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.unshoo.pixelmusic.R
import com.unshoo.pixelmusic.data.model.Song
import com.unshoo.pixelmusic.presentation.components.cards.CardPlaybackState
import com.unshoo.pixelmusic.presentation.components.cards.MediaCardData
import com.unshoo.pixelmusic.presentation.components.cards.MediaPillCard
import com.unshoo.pixelmusic.presentation.components.cards.SectionHeaderAction
import com.unshoo.pixelmusic.presentation.components.cards.SharedSectionHeader
import com.unshoo.pixelmusic.presentation.components.cards.SongPillMetrics
import com.unshoo.pixelmusic.presentation.components.cards.rememberSharedCardPalette
import com.unshoo.pixelmusic.presentation.model.RecentlyPlayedSongUiModel
import com.unshoo.pixelmusic.presentation.viewmodel.ThemeStateHolder

private val HomeRecentlyPlayedPillHeight = SongPillMetrics.Height
private val HomeRecentlyPlayedPillSpacing = 8.dp
private const val HomeRecentlyPlayedPillsLimit = 10
private const val HomeRecentlyPlayedPillsPerColumn = 3
internal const val RecentlyPlayedSectionMinSongsToShow = 4
private val HomeRecentlyPlayedDefaultContentPadding = PaddingValues(horizontal = 8.dp)

private data class RecentlyPlayedPillCell(
    val item: RecentlyPlayedSongUiModel,
    val width: Dp
)

private data class RecentlyPlayedPillRow(
    val pills: List<RecentlyPlayedPillCell>,
    val contentWidth: Dp
)

@Composable
fun RecentlyPlayedSection(
    songs: List<RecentlyPlayedSongUiModel>,
    onSongClick: (Song) -> Unit,
    onOpenAllClick: () -> Unit,
    themeStateHolder: ThemeStateHolder,
    currentSongId: String? = null,
    contentPadding: PaddingValues = HomeRecentlyPlayedDefaultContentPadding,
    modifier: Modifier = Modifier
) {
    val visibleSongs = remember(songs) { songs.take(HomeRecentlyPlayedPillsLimit) }
    if (visibleSongs.size < RecentlyPlayedSectionMinSongsToShow) return

    val layoutDirection = LocalLayoutDirection.current
    val startContentPadding = remember(contentPadding, layoutDirection) {
        contentPadding.calculateLeftPadding(layoutDirection)
    }
    val endContentPadding = remember(contentPadding, layoutDirection) {
        contentPadding.calculateRightPadding(layoutDirection)
    }
    val songRows = remember(visibleSongs, startContentPadding, endContentPadding) {
        buildRecentlyPlayedPillRows(
            visibleSongs = visibleSongs,
            startContentPadding = startContentPadding,
            endContentPadding = endContentPadding
        )
    }
    val maxRowContentWidth = remember(songRows) {
        songRows.maxOfOrNull { it.contentWidth } ?: 0.dp
    }
    val sharedScrollState = rememberScrollState()

    val actualRecentlyPlayedRowsCount = songRows.count { it.pills.isNotEmpty() }
    val sectionHeight = if (actualRecentlyPlayedRowsCount > 0) {
        HomeRecentlyPlayedPillHeight * actualRecentlyPlayedRowsCount + HomeRecentlyPlayedPillSpacing * (actualRecentlyPlayedRowsCount - 1)
    } else 0.dp

    Column(
        modifier = modifier
            .fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SharedSectionHeader(
            title = stringResource(R.string.presentation_batch_g_recently_played_title),
            horizontalPadding = 14.dp,
            action = SectionHeaderAction.Arrow(
                enabled = visibleSongs.size >= RecentlyPlayedSectionMinSongsToShow,
                onClick = onOpenAllClick,
            ),
        )

        // Exactly three stacked rows (staggered look with variable-width pills).
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = sectionHeight)
                .horizontalScroll(state = sharedScrollState)
        ) {
            Column(
                modifier = Modifier
                    .width(maxRowContentWidth)
                    .height(sectionHeight),
                verticalArrangement = Arrangement.spacedBy(HomeRecentlyPlayedPillSpacing),
                horizontalAlignment = Alignment.Start
            ) {
                songRows.forEach { row ->
                    if (row.pills.isEmpty()) {
                        Spacer(modifier = Modifier.height(HomeRecentlyPlayedPillHeight))
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(HomeRecentlyPlayedPillHeight),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(HomeRecentlyPlayedPillSpacing)
                        ) {
                            if (startContentPadding > 0.dp) {
                                Spacer(modifier = Modifier.width(startContentPadding))
                            }
                             row.pills.forEach { cell ->
                                 key(cell.item.song.id) {
                                     RecentlyPlayedPill(
                                         item = cell.item,
                                         width = cell.width,
                                         isCurrentSong = currentSongId == cell.item.song.id,
                                         onClick = { onSongClick(cell.item.song) }
                                     )
                                 }
                             }
                            if (endContentPadding > 0.dp) {
                                Spacer(modifier = Modifier.width(endContentPadding))
                            }
                            val trailingGap = (maxRowContentWidth - row.contentWidth).coerceAtLeast(0.dp)
                            if (trailingGap > 0.dp) {
                                Spacer(modifier = Modifier.width(trailingGap))
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun buildRecentlyPlayedPillRows(
    visibleSongs: List<RecentlyPlayedSongUiModel>,
    startContentPadding: Dp,
    endContentPadding: Dp
): List<RecentlyPlayedPillRow> {
    val rows = MutableList(HomeRecentlyPlayedPillsPerColumn) { mutableListOf<RecentlyPlayedPillCell>() }
    val rowPillsWidths = MutableList(HomeRecentlyPlayedPillsPerColumn) { 0.dp }
    val rowTargets = resolveRecentlyPlayedRowTargets(visibleSongs.size)

    var itemIndex = 0
    for (columnIndex in 0 until rowTargets[0]) {
        for (rowIndex in 0 until HomeRecentlyPlayedPillsPerColumn) {
            if (itemIndex >= visibleSongs.size) break
            if (columnIndex >= rowTargets[rowIndex]) continue

            val item = visibleSongs[itemIndex++]
            val cellWidth = SongPillMetrics.widthFor(item.song.title, item.song.displayArtist)
            val spacingBefore = if (rows[rowIndex].isNotEmpty()) HomeRecentlyPlayedPillSpacing else 0.dp
            rows[rowIndex] += RecentlyPlayedPillCell(
                item = item,
                width = cellWidth
            )
            rowPillsWidths[rowIndex] = rowPillsWidths[rowIndex] + spacingBefore + cellWidth
        }
    }

    return rows.mapIndexed { rowIndex, pills ->
        val rowWidth = rowPillsWidths[rowIndex] + startContentPadding + endContentPadding
        RecentlyPlayedPillRow(
            pills = pills,
            contentWidth = rowWidth
        )
    }
}

private fun resolveRecentlyPlayedRowTargets(totalItems: Int): IntArray {
    val base = totalItems / HomeRecentlyPlayedPillsPerColumn
    val remainder = totalItems % HomeRecentlyPlayedPillsPerColumn
    return intArrayOf(
        base + if (remainder > 0) 1 else 0,
        base + if (remainder > 1) 1 else 0,
        base
    )
}

@Immutable
internal data class SongCardAdapter(
    override val key: String,
    override val title: String,
    override val subtitle: String,
    override val artworkUrl: String?,
) : MediaCardData

@Composable
private fun RecentlyPlayedPill(
    item: RecentlyPlayedSongUiModel,
    width: Dp,
    isCurrentSong: Boolean,
    onClick: () -> Unit
) {
    val cardData = remember(item.song.id, item.song.title, item.song.displayArtist, item.song.albumArtUriString) {
        SongCardAdapter(
            key = item.song.id,
            title = item.song.title,
            subtitle = item.song.displayArtist,
            artworkUrl = item.song.albumArtUriString,
        )
    }
    val palette = rememberSharedCardPalette(artworkUrl = item.song.albumArtUriString)
    val playback = remember(isCurrentSong) { CardPlaybackState(isCurrent = isCurrentSong) }
    MediaPillCard(
        item = cardData,
        width = width,
        playback = playback,
        palette = palette,
        onClick = onClick,
    )
}
