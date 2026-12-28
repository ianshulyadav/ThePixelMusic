@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.unshoo.pixelmusic.presentation.screens.podcast

import com.unshoo.pixelmusic.R
import androidx.compose.ui.res.stringResource
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.unshoo.pixelmusic.presentation.components.MiniPlayerHeight
import com.unshoo.pixelmusic.presentation.navigation.popBackStackSafely
import com.unshoo.pixelmusic.presentation.viewmodel.PlayerViewModel
import com.unshoo.pixelmusic.presentation.viewmodel.PodcastShowUiState
import com.unshoo.pixelmusic.presentation.viewmodel.PodcastShowViewModel
import com.unshoo.pixelmusic.ui.theme.GoogleSansRounded
import racra.compose.smooth_corner_rect_library.AbsoluteSmoothCornerShape

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PodcastShowScreen(
    browseId: String,
    navController: NavController,
    playerViewModel: PlayerViewModel,
    viewModel: PodcastShowViewModel = hiltViewModel(),
) {
    LaunchedEffect(browseId) { viewModel.load(browseId) }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val playerState by playerViewModel.stablePlayerState.collectAsStateWithLifecycle()
    val currentSongId = playerState.currentSong?.id
    val bottomPadding = MiniPlayerHeight + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 24.dp

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        (state as? PodcastShowUiState.Success)?.page?.show?.title ?: "Podcast",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = GoogleSansRounded,
                    )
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
        Box(Modifier.fillMaxSize().padding(top = inner.calculateTopPadding())) {
            when (val s = state) {
                PodcastShowUiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { ContainedLoadingIndicator() }
                is PodcastShowUiState.Error -> Column(
                    Modifier.fillMaxSize().padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(s.message, color = MaterialTheme.colorScheme.onSurfaceVariant, fontFamily = GoogleSansRounded)
                    Spacer(Modifier.height(16.dp))
                    Button(onClick = { viewModel.retry() }) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.ui_label_retry), fontFamily = GoogleSansRounded)
                    }
                }
                is PodcastShowUiState.Success -> {
                    val show = s.page.show
                    val episodes = remember(s.page.episodes, s.newestFirst) {
                        if (s.newestFirst) s.page.episodes else s.page.episodes.reversed()
                    }
                    val songs = remember(episodes) { episodes.map { it.toSong() } }
                    var descriptionExpanded by rememberSaveable { mutableStateOf(false) }

                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = bottomPadding),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        item(key = "header") {
                            Column(
                                Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                PodcastArtwork(show.artworkUrl, show.title, Modifier.size(200.dp), corner = 28.dp)
                                Spacer(Modifier.height(16.dp))
                                Text(
                                    show.title,
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = GoogleSansRounded,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                show.author?.let {
                                    Text(
                                        it,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Medium,
                                        fontFamily = GoogleSansRounded,
                                        textAlign = TextAlign.Center,
                                    )
                                }
                                Text(
                                    if (s.page.continuation != null) "${episodes.size}+ episodes" else "${episodes.size} episodes",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontFamily = GoogleSansRounded,
                                    modifier = Modifier.padding(top = 2.dp),
                                )
                                s.page.description?.let { desc ->
                                    Spacer(Modifier.height(12.dp))
                                    Text(
                                        desc,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontFamily = GoogleSansRounded,
                                        maxLines = if (descriptionExpanded) Int.MAX_VALUE else 3,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier
                                            .animateContentSize()
                                            .clickable { descriptionExpanded = !descriptionExpanded },
                                    )
                                }
                                Spacer(Modifier.height(16.dp))
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = { songs.firstOrNull()?.let { playerViewModel.playSongs(songs, it, queueName = show.title) } },
                                        enabled = songs.isNotEmpty(),
                                        modifier = Modifier.weight(1f).height(56.dp),
                                        shape = AbsoluteSmoothCornerShape(cornerRadiusTL = 60.dp, smoothnessAsPercentTR = 60, cornerRadiusTR = 14.dp, smoothnessAsPercentTL = 60, cornerRadiusBL = 60.dp, smoothnessAsPercentBR = 60, cornerRadiusBR = 14.dp, smoothnessAsPercentBL = 60),
                                        colors = ButtonDefaults.buttonColors(),
                                    ) {
                                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(stringResource(R.string.ui_label_play), fontWeight = FontWeight.SemiBold, fontFamily = GoogleSansRounded)
                                    }
                                    FilledTonalButton(
                                        onClick = { if (songs.isNotEmpty()) playerViewModel.playSongsShuffled(songs, queueName = "${show.title} Shuffle") },
                                        enabled = songs.isNotEmpty(),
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

                        item(key = "episodes_header") {
                            Row(
                                Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    stringResource(R.string.ui_label_episodes),
                                    modifier = Modifier.weight(1f),
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = GoogleSansRounded,
                                )
                                TextButton(onClick = viewModel::toggleOrder) {
                                    Icon(Icons.AutoMirrored.Rounded.Sort, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(if (s.newestFirst) "Newest" else "Oldest", fontFamily = GoogleSansRounded)
                                }
                            }
                        }

                        itemsIndexed(episodes, key = { _, ep -> ep.videoId }) { index, ep ->
                            if (index >= episodes.size - 5) {
                                LaunchedEffect(episodes.size) { viewModel.loadMore() }
                            }
                            PodcastEpisodeRow(
                                episode = ep,
                                isCurrent = currentSongId == "youtube_${ep.videoId}",
                                isPlaying = playerState.isPlaying,
                                showShowTitle = false,
                                onClick = {
                                    songs.firstOrNull { it.id == "youtube_${ep.videoId}" }
                                        ?.let { playerViewModel.playSongs(songs, it, queueName = show.title) }
                                },
                                modifier = Modifier.padding(horizontal = 16.dp),
                            )
                        }

                        if (s.isLoadingMore) {
                            item(key = "loading_more") {
                                Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                                    ContainedLoadingIndicator()
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
