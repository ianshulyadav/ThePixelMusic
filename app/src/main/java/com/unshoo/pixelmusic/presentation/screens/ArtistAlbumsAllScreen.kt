package com.unshoo.pixelmusic.presentation.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.stringResource
import com.unshoo.pixelmusic.R
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavController
import com.unshoo.pixelmusic.presentation.components.MiniPlayerHeight
import com.unshoo.pixelmusic.presentation.navigation.Screen
import com.unshoo.pixelmusic.presentation.navigation.navigateSafely
import com.unshoo.pixelmusic.presentation.viewmodel.ArtistDetailViewModel

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ArtistAlbumsAllScreen(
    type: String, // "albums" or "singles"
    navController: NavController,
    viewModel: ArtistDetailViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val gridState = rememberLazyGridState()
    val releases = if (type == "singles") uiState.singlesAndEPs else uiState.albumSections
    val loading = uiState.isLoading || uiState.isCatalogLoading
    val groupedItems = remember(releases) {
        releases
            .groupBy { it.year }
            .toList()
            .sortedWith { o1, o2 ->
                val y1 = o1.first
                val y2 = o2.first
                when {
                    y1 == y2 -> 0
                    y1 == null -> 1
                    y2 == null -> -1
                    else -> y2.compareTo(y1)
                }
            }
    }

    val title = stringResource(if (type == "singles") R.string.artist_singles_eps_title else R.string.artist_albums_title)

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                     containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { innerPadding ->
        when {
            loading && releases.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.Center
                ) {
                    ContainedLoadingIndicator()
                }
            }
            releases.isEmpty() && (uiState.error != null || uiState.catalogIncomplete) -> {
                Box(Modifier.fillMaxSize().padding(innerPadding), contentAlignment = Alignment.Center) {
                    ArtistCatalogStatus(uiState, viewModel::retry)
                }
            }
            releases.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Album,
                            contentDescription = null,
                            modifier = Modifier.size(48.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                        )
                        Text(
                            text = stringResource(R.string.artist_no_releases),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            else -> {
                LazyVerticalGrid(
                    state = gridState,
                    columns = GridCells.Adaptive(minSize = 160.dp),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = innerPadding.calculateTopPadding() + 8.dp,
                        bottom = MiniPlayerHeight + WindowInsets.navigationBars
                            .asPaddingValues().calculateBottomPadding() + 24.dp
                    ),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    groupedItems.forEach { (year, sections) ->
                        item(
                            span = { GridItemSpan(maxLineSpan) },
                            key = "header_${year ?: "unknown"}"
                        ) {
                            Text(
                                text = year?.toString() ?: stringResource(R.string.artist_unknown_year),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(top = 12.dp, bottom = 4.dp)
                            )
                        }
                        items(
                            items = sections,
                            key = { it.browseId ?: it.albumId }
                        ) { section ->
                            ArtistMediaCard(
                                title = section.title,
                                subtitle = section.year?.toString(),
                                image = section.albumArtUriString,
                                modifier = Modifier.fillMaxWidth(),
                                onClick = {
                                    section.browseId?.let { browseId ->
                                        navController.navigateSafely(
                                            Screen.AlbumDetail.createRoute(browseId)
                                        )
                                    }
                                }
                            )
                        }
                    }
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        ArtistCatalogStatus(uiState, viewModel::retry)
                    }
                }
            }
        }
    }
}
