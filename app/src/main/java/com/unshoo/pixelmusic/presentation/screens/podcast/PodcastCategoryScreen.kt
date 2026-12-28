@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.unshoo.pixelmusic.presentation.screens.podcast

import com.unshoo.pixelmusic.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.unshoo.pixelmusic.presentation.components.MiniPlayerHeight
import com.unshoo.pixelmusic.presentation.navigation.Screen
import com.unshoo.pixelmusic.presentation.navigation.navigateSafely
import com.unshoo.pixelmusic.presentation.navigation.popBackStackSafely
import com.unshoo.pixelmusic.presentation.viewmodel.PlayerViewModel
import com.unshoo.pixelmusic.presentation.viewmodel.PodcastCategoryViewModel
import com.unshoo.pixelmusic.ui.theme.GoogleSansRounded
import racra.compose.smooth_corner_rect_library.AbsoluteSmoothCornerShape

/** Everything in one podcast category, opened from the arrow next to its shelf. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PodcastCategoryScreen(
    title: String,
    navController: NavController,
    playerViewModel: PlayerViewModel,
    viewModel: PodcastCategoryViewModel = hiltViewModel(),
) {
    LaunchedEffect(title) { viewModel.load(title) }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val playerState by playerViewModel.stablePlayerState.collectAsStateWithLifecycle()
    val currentSongId = playerState.currentSong?.id
    val bottomPadding = MiniPlayerHeight + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 24.dp

    val gridGap = 10.dp
    val gridArtSize = ((LocalConfiguration.current.screenWidthDp.dp - 32.dp - gridGap) / 2) - 16.dp
    val songs = state.episodes.map { it.toSong() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold, fontFamily = GoogleSansRounded)
                },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStackSafely() }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.ui_label_back))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
            )
        }
    ) { inner ->
        if (state.isLoading && state.shows.isEmpty() && state.episodes.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(top = inner.calculateTopPadding()), contentAlignment = Alignment.Center) {
                ContainedLoadingIndicator()
            }
            return@Scaffold
        }
        if (state.error != null) {
            Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Text(state.error!!, color = MaterialTheme.colorScheme.onSurfaceVariant, fontFamily = GoogleSansRounded)
            }
            return@Scaffold
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(top = inner.calculateTopPadding()),
            contentPadding = PaddingValues(top = 4.dp, bottom = bottomPadding),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (songs.isNotEmpty()) {
                item(key = "play_buttons") {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = { playerViewModel.playSongs(songs, songs.first(), queueName = title) },
                            modifier = Modifier.weight(1f).height(56.dp),
                            shape = AbsoluteSmoothCornerShape(cornerRadiusTL = 60.dp, smoothnessAsPercentTR = 60, cornerRadiusTR = 14.dp, smoothnessAsPercentTL = 60, cornerRadiusBL = 60.dp, smoothnessAsPercentBR = 60, cornerRadiusBR = 14.dp, smoothnessAsPercentBL = 60),
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.ui_label_play), fontWeight = FontWeight.SemiBold, fontFamily = GoogleSansRounded)
                        }
                        FilledTonalButton(
                            onClick = { playerViewModel.playSongsShuffled(songs, queueName = "$title Shuffle") },
                            modifier = Modifier.weight(1f).height(56.dp),
                            shape = AbsoluteSmoothCornerShape(cornerRadiusTL = 14.dp, smoothnessAsPercentTR = 60, cornerRadiusTR = 60.dp, smoothnessAsPercentTL = 60, cornerRadiusBL = 14.dp, smoothnessAsPercentBR = 60, cornerRadiusBR = 60.dp, smoothnessAsPercentBL = 60),
                        ) {
                            Icon(Icons.Rounded.Shuffle, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.ui_label_shuffle), fontWeight = FontWeight.SemiBold, fontFamily = GoogleSansRounded)
                        }
                    }
                }
            }

            // Shows and episodes alike, as the same square cards, two per row.
            val cards: List<Any> = state.shows + state.episodes
            val rows = cards.chunked(2)
            itemsIndexed(rows, key = { _, row -> "row_${keyOf(row.first())}" }) { index, row ->
                if (index >= rows.size - 3) {
                    LaunchedEffect(cards.size) { viewModel.loadMore() }
                }
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(gridGap),
                ) {
                    row.forEach { item ->
                        when (item) {
                            is com.unshoo.pixelmusic.data.feed.PodcastShow -> PodcastShowCard(
                                show = item,
                                onClick = { navController.navigateSafely(Screen.PodcastShow.createRoute(item.browseId)) },
                                artSize = gridArtSize,
                            )
                            is com.unshoo.pixelmusic.data.feed.PodcastEpisode -> PodcastEpisodeCard(
                                episode = item,
                                isCurrent = currentSongId == "youtube_${item.videoId}",
                                isPlaying = playerState.isPlaying,
                                onClick = {
                                    songs.firstOrNull { it.id == "youtube_${item.videoId}" }
                                        ?.let { playerViewModel.playSongs(songs, it, queueName = title) }
                                },
                                artSize = gridArtSize,
                            )
                        }
                    }
                }
            }

            if (state.isLoadingMore) {
                item(key = "loading_more") {
                    Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) { ContainedLoadingIndicator() }
                }
            }
        }
    }
}

private fun keyOf(item: Any): String = when (item) {
    is com.unshoo.pixelmusic.data.feed.PodcastShow -> "s_${item.browseId}"
    is com.unshoo.pixelmusic.data.feed.PodcastEpisode -> "e_${item.videoId}"
    else -> item.hashCode().toString()
}
