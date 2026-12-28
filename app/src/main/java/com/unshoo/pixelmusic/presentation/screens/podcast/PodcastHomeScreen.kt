@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.unshoo.pixelmusic.presentation.screens.podcast

import com.unshoo.pixelmusic.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.unshoo.pixelmusic.data.feed.PodcastEpisode
import com.unshoo.pixelmusic.data.feed.PodcastShow
import com.unshoo.pixelmusic.presentation.components.MiniPlayerHeight
import com.unshoo.pixelmusic.presentation.navigation.Screen
import com.unshoo.pixelmusic.presentation.navigation.navigateSafely
import com.unshoo.pixelmusic.presentation.navigation.popBackStackSafely
import com.unshoo.pixelmusic.presentation.viewmodel.PlayerViewModel
import com.unshoo.pixelmusic.presentation.viewmodel.PodcastHomeViewModel
import com.unshoo.pixelmusic.ui.theme.GoogleSansRounded
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun PodcastHomeScreen(
    navController: NavController,
    playerViewModel: PlayerViewModel,
    viewModel: PodcastHomeViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val recentShows by viewModel.recentShows.collectAsStateWithLifecycle()
    val playerState by playerViewModel.stablePlayerState.collectAsStateWithLifecycle()
    val currentSongId = playerState.currentSong?.id
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    val openShow: (PodcastShow) -> Unit = { navController.navigateSafely(Screen.PodcastShow.createRoute(it.browseId)) }
    val playEpisode: (List<PodcastEpisode>, PodcastEpisode, String) -> Unit = { list, ep, queue ->
        val songs = list.map { it.toSong() }
        songs.firstOrNull { it.id == "youtube_${ep.videoId}" }?.let { playerViewModel.playSongs(songs, it, queueName = queue) }
    }
    val bottomPadding = MiniPlayerHeight + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 24.dp

    val showRecent = recentShows.isNotEmpty()
    val showSimilar = state.similarSeed != null && state.similarShows.isNotEmpty()
    // LazyColumn index of the first category shelf: search, chips, then the optional rows.
    val firstSectionIndex = 2 + (if (showRecent) 1 else 0) + (if (showSimilar) 1 else 0)
    val activeSection by remember(firstSectionIndex) {
        derivedStateOf { (listState.firstVisibleItemIndex - firstSectionIndex).coerceAtLeast(-1) }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.ui_label_podcasts), fontWeight = FontWeight.SemiBold, fontFamily = GoogleSansRounded) },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStackSafely() }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.ui_label_back))
                    }
                },
                actions = {
                    IconButton(onClick = { navController.navigateSafely(Screen.PodcastSearch.createRoute()) }) {
                        Icon(Icons.Rounded.Search, contentDescription = stringResource(R.string.ui_label_search_podcasts))
                    }
                    IconButton(onClick = { viewModel.refresh(force = true) }) {
                        Icon(Icons.Rounded.Refresh, contentDescription = stringResource(R.string.ui_label_refresh))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
            )
        }
    ) { inner ->
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().padding(top = inner.calculateTopPadding()),
            contentPadding = PaddingValues(bottom = bottomPadding),
            verticalArrangement = Arrangement.spacedBy(22.dp),
        ) {
            item(key = "search_pill") {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .clip(CircleShape)
                        .clickable { navController.navigateSafely(Screen.PodcastSearch.createRoute()) },
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    Row(Modifier.padding(horizontal = 20.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Search, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(12.dp))
                        Text(
                            stringResource(R.string.ui_label_search_podcasts_episodes),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontFamily = GoogleSansRounded,
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    }
                }
            }

            // YouTube Music's categories; pinned while scrolling, tap one to jump to its shelf.
            stickyHeader(key = "category_chips") {
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(vertical = 6.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    itemsIndexed(state.sections, key = { _, s -> "chip_${s.title}" }) { index, section ->
                        FilterChip(
                            selected = index == activeSection,
                            onClick = { scope.launch { listState.animateScrollToItem(firstSectionIndex + index) } },
                            label = { Text(section.title, fontFamily = GoogleSansRounded) },
                            shape = CircleShape,
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            ),
                            border = null,
                        )
                    }
                }
            }

            if (showRecent) {
                item(key = "recent_shows") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        PodcastSectionHeader("Your shows", subtitle = stringResource(R.string.ui_label_jump_back_in))
                        PodcastShowRow(recentShows, openShow)
                    }
                }
            }

            if (showSimilar) {
                item(key = "similar") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        PodcastSectionHeader("Recommended podcasts", subtitle = "Because you listened to ${state.similarSeed!!.title}")
                        PodcastShowRow(state.similarShows, openShow)
                    }
                }
            }

            state.sections.forEachIndexed { index, section ->
                item(key = "section_${section.title}") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        PodcastSectionHeader(
                            section.title,
                            onMoreClick = { navController.navigateSafely(Screen.PodcastCategory.createRoute(section.title)) },
                        )
                        if (section.shows.isNotEmpty()) {
                            PodcastShowRow(section.shows, openShow)
                        }
                        if (section.episodes.isNotEmpty()) {
                            PodcastEpisodeShelf(
                                episodes = section.episodes,
                                currentSongId = currentSongId,
                                isPlaying = playerState.isPlaying,
                                onEpisodeClick = { ep -> playEpisode(section.episodes, ep, section.title) },
                            )
                        }
                    }
                }
            }

            if (state.isLoading) {
                item(key = "loading") {
                    Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { ContainedLoadingIndicator() }
                }
            }

            if (state.error != null && !state.isLoading) {
                item(key = "error") {
                    Column(
                        Modifier.fillMaxWidth().padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(state.error!!, color = MaterialTheme.colorScheme.onSurfaceVariant, fontFamily = GoogleSansRounded)
                        Spacer(Modifier.height(12.dp))
                        Button(onClick = { viewModel.refresh(force = true) }) { Text(stringResource(R.string.ui_label_retry), fontFamily = GoogleSansRounded) }
                    }
                }
            }
        }
    }
}
