@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.unshoo.pixelmusic.presentation.screens.podcast

import com.unshoo.pixelmusic.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import racra.compose.smooth_corner_rect_library.AbsoluteSmoothCornerShape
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
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Podcasts
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.unshoo.pixelmusic.data.feed.PodcastEpisode
import com.unshoo.pixelmusic.presentation.components.MiniPlayerHeight
import com.unshoo.pixelmusic.presentation.navigation.Screen
import com.unshoo.pixelmusic.presentation.navigation.navigateSafely
import com.unshoo.pixelmusic.presentation.navigation.popBackStackSafely
import com.unshoo.pixelmusic.presentation.viewmodel.PlayerViewModel
import com.unshoo.pixelmusic.presentation.viewmodel.PodcastSearchTab
import com.unshoo.pixelmusic.presentation.viewmodel.PodcastSearchViewModel
import com.unshoo.pixelmusic.presentation.viewmodel.PodcastTopics
import com.unshoo.pixelmusic.ui.theme.GoogleSansRounded

/**
 * Podcast-only search. Independent of the main search screen: its own view model,
 * its own query history, and it only queries podcast shows and episodes.
 */
@Composable
fun PodcastSearchScreen(
    initialQuery: String?,
    navController: NavController,
    playerViewModel: PlayerViewModel,
    viewModel: PodcastSearchViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val recentQueries by viewModel.recentQueries.collectAsStateWithLifecycle()
    val playerState by playerViewModel.stablePlayerState.collectAsStateWithLifecycle()
    val currentSongId = playerState.currentSong?.id
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current

    LaunchedEffect(Unit) {
        viewModel.applyInitialQuery(initialQuery)
        if (initialQuery.isNullOrBlank()) runCatching { focusRequester.requestFocus() }
    }

    val hideKeyboard = {
        keyboard?.hide()
        focusManager.clearFocus(force = true)
    }
    val playEpisode: (List<PodcastEpisode>, PodcastEpisode) -> Unit = { list, ep ->
        hideKeyboard()
        val songs = list.map { it.toSong() }
        songs.firstOrNull { it.id == "youtube_${ep.videoId}" }
            ?.let { playerViewModel.playSongs(songs, it, queueName = "Podcast: ${state.submittedQuery}") }
    }
    val openShow: (String) -> Unit = { id ->
        hideKeyboard()
        navController.navigateSafely(Screen.PodcastShow.createRoute(id))
    }
    // Two square cards per row: each card is its artwork plus 8dp padding on both sides.
    val gridGap = 10.dp
    val gridArtSize = ((LocalConfiguration.current.screenWidthDp.dp - 32.dp - gridGap) / 2) - 16.dp
    val bottomPadding = MiniPlayerHeight + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 24.dp

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = { hideKeyboard(); navController.popBackStackSafely() }) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.ui_label_back))
            }
            TextField(
                value = state.query,
                onValueChange = viewModel::onQueryChange,
                modifier = Modifier.weight(1f).focusRequester(focusRequester),
                placeholder = { Text(stringResource(R.string.ui_label_search_podcasts), fontFamily = GoogleSansRounded) },
                leadingIcon = { Icon(Icons.Rounded.Podcasts, contentDescription = null) },
                trailingIcon = {
                    if (state.query.isNotEmpty()) {
                        IconButton(onClick = { viewModel.onQueryChange("") }) {
                            Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.ui_label_clear))
                        }
                    }
                },
                singleLine = true,
                shape = CircleShape,
                textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = GoogleSansRounded),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { viewModel.submit(); hideKeyboard() }),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                ),
            )
            Spacer(Modifier.width(8.dp))
        }

        if (state.submittedQuery.isBlank() && state.query.isBlank()) {
            // Idle state: recent podcast searches + topic suggestions.
            LazyColumn(
                contentPadding = PaddingValues(bottom = bottomPadding),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (recentQueries.isNotEmpty()) {
                    item(key = "recent_header") {
                        Row(
                            Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                stringResource(R.string.ui_label_recent_podcast_searches),
                                modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                fontFamily = GoogleSansRounded,
                            )
                            TextButton(onClick = viewModel::clearRecentQueries) { Text(stringResource(R.string.ui_label_clear), fontFamily = GoogleSansRounded) }
                        }
                    }
                    items(recentQueries, key = { "recent_$it" }) { q ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable { viewModel.submit(q); hideKeyboard() }
                                .padding(horizontal = 20.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.History, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(14.dp))
                            Text(q, fontFamily = GoogleSansRounded, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
                item(key = "topics_header") {
                    PodcastSectionHeader("Explore topics", modifier = Modifier.padding(top = 12.dp, bottom = 8.dp))
                }
                item(key = "topics") {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(PodcastTopics, key = { it }) { topic ->
                            FilterChip(
                                selected = false,
                                onClick = { viewModel.submit("$topic podcast"); hideKeyboard() },
                                label = { Text(topic, fontFamily = GoogleSansRounded) },
                                shape = CircleShape,
                            )
                        }
                    }
                }
            }
            return@Column
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(PodcastSearchTab.entries, key = { it.name }) { tab ->
                FilterChip(
                    selected = state.tab == tab,
                    onClick = { viewModel.selectTab(tab) },
                    label = { Text(tab.label, fontFamily = GoogleSansRounded) },
                    shape = CircleShape,
                )
            }
        }

        when {
            state.isLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { ContainedLoadingIndicator() }
            state.error != null -> Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Text(state.error!!, color = MaterialTheme.colorScheme.onSurfaceVariant, fontFamily = GoogleSansRounded)
            }
            else -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = 12.dp, bottom = bottomPadding),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val showShows = state.tab != PodcastSearchTab.EPISODES && state.shows.isNotEmpty()
                val showEpisodes = state.tab != PodcastSearchTab.SHOWS && state.episodes.isNotEmpty()

                // All tab: episodes scroll sideways on top, then every matching show below.
                if (showEpisodes && state.tab == PodcastSearchTab.ALL) {
                    item(key = "episodes_shelf") {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            PodcastSectionHeader("Episodes")
                            PodcastEpisodeShelf(
                                episodes = state.episodes,
                                currentSongId = currentSongId,
                                isPlaying = playerState.isPlaying,
                                onEpisodeClick = { ep -> playEpisode(state.episodes, ep) },
                                onReachEnd = viewModel::loadMoreEpisodes,
                                isLoadingMore = state.isLoadingMoreEpisodes,
                            )
                        }
                    }
                }

                if (showShows) {
                    if (state.tab == PodcastSearchTab.ALL) {
                        item(key = "shows_header") {
                            PodcastSectionHeader("Podcasts", modifier = Modifier.padding(top = 12.dp))
                        }
                    }
                    // Every show as the same square card, two per row; more pages load near the end.
                    val rows = state.shows.chunked(2)
                    itemsIndexed(rows, key = { _, row -> "shows_${row.first().browseId}" }) { index, row ->
                        if (index >= rows.size - 3) {
                            LaunchedEffect(state.shows.size) { viewModel.loadMoreShows() }
                        }
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(gridGap),
                        ) {
                            row.forEach { show ->
                                PodcastShowCard(show, onClick = { openShow(show.browseId) }, artSize = gridArtSize)
                            }
                        }
                    }
                    if (state.isLoadingMoreShows) {
                        item(key = "shows_loading") {
                            Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) { ContainedLoadingIndicator() }
                        }
                    }
                }

                if (showEpisodes && state.tab == PodcastSearchTab.EPISODES) {
                    itemsIndexed(state.episodes, key = { _, ep -> "ep_${ep.videoId}" }) { index, ep ->
                        if (index >= state.episodes.size - 5) {
                            LaunchedEffect(state.episodes.size) { viewModel.loadMoreEpisodes() }
                        }
                        PodcastEpisodeRow(
                            episode = ep,
                            isCurrent = currentSongId == "youtube_${ep.videoId}",
                            isPlaying = playerState.isPlaying,
                            onClick = { playEpisode(state.episodes, ep) },
                            onShowClick = ep.showBrowseId?.let { id -> { openShow(id) } },
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                    }
                    if (state.isLoadingMoreEpisodes) {
                        item(key = "episodes_loading") {
                            Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) { ContainedLoadingIndicator() }
                        }
                    }
                }
                if (!showShows && !showEpisodes) {
                    item(key = "empty_tab") {
                        Text(
                            stringResource(R.string.ui_label_dynamic_no_1_s_found, state.tab.label.lowercase()),
                            modifier = Modifier.padding(24.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontFamily = GoogleSansRounded,
                        )
                    }
                }
            }
        }
    }
}
