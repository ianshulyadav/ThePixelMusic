package com.unshoo.pixelmusic.presentation.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.staggeredgrid.LazyHorizontalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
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

/** A single horizontal viewport. Offscreen pills do not load covers or resolve palettes. */
@Composable
internal fun SongPillRail(
    count: Int,
    contentPadding: PaddingValues,
    pill: @Composable (Int) -> Unit,
) {
    if (count == 0) return
    val rows = minOf(count, HomeRecentlyPlayedPillsPerColumn)
    val shadowsEnabled = com.unshoo.pixelmusic.ui.theme.LocalShadowsEnabled.current
    val verticalInset = if (shadowsEnabled) 1.5.dp else 0.dp
    val height = HomeRecentlyPlayedPillHeight * rows + HomeRecentlyPlayedPillSpacing * (rows - 1) + verticalInset * 2
    val effectivePadding = if (shadowsEnabled) {
        val layoutDirection = androidx.compose.ui.platform.LocalLayoutDirection.current
        PaddingValues(
            start = contentPadding.calculateLeftPadding(layoutDirection),
            end = contentPadding.calculateRightPadding(layoutDirection),
            top = verticalInset,
            bottom = verticalInset,
        )
    } else {
        contentPadding
    }
    LazyHorizontalStaggeredGrid(
        rows = StaggeredGridCells.Fixed(rows),
        modifier = Modifier.fillMaxWidth().height(height),
        horizontalItemSpacing = HomeRecentlyPlayedPillSpacing,
        verticalArrangement = Arrangement.spacedBy(HomeRecentlyPlayedPillSpacing),
        contentPadding = effectivePadding,
    ) {
        items(count = count) { index -> pill(index) }
    }
}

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

        SongPillRail(visibleSongs.size, contentPadding) { index ->
            val item = visibleSongs[index]
            val song = item.song
            RecentlyPlayedPill(
                item = item,
                width = remember(song.title, song.displayArtist) {
                    SongPillMetrics.widthFor(song.title, song.displayArtist)
                },
                isCurrentSong = currentSongId == song.id,
                onClick = { onSongClick(song) }
            )
        }
    }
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
