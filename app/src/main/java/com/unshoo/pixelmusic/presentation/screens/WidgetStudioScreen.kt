package com.unshoo.pixelmusic.presentation.screens

import android.appwidget.AppWidgetManager
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.unshoo.pixelmusic.R
import com.unshoo.pixelmusic.presentation.components.MiniPlayerHeight
import com.unshoo.pixelmusic.presentation.viewmodel.PlayerViewModel
import com.unshoo.pixelmusic.ui.glancewidget.MusicWidget
import com.unshoo.pixelmusic.ui.glancewidget.WidgetDesignStore
import com.unshoo.pixelmusic.ui.theme.GoogleSansRounded

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun WidgetStudioScreen(
    playerViewModel: PlayerViewModel,
    onBackClick: () -> Unit,
    onEditWidgetClick: (String) -> Unit,
) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { WidgetDesignStore.ensureLoaded(context) }

    val configs by WidgetDesignStore.configs.collectAsStateWithLifecycle()
    val stableState by playerViewModel.stablePlayerState.collectAsStateWithLifecycle()
    val isFavorite by playerViewModel.isCurrentSongFavorite.collectAsStateWithLifecycle()
    val themeState = rememberWidgetPreviewThemeState(playerViewModel)

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp),
            ) {
                TopAppBar(
                    windowInsets = TopAppBarDefaults.windowInsets.union(WindowInsets.statusBarsIgnoringVisibility),
                    title = {
                        Text(
                            text = stringResource(R.string.widget_studio_title),
                            fontFamily = GoogleSansRounded,
                            fontWeight = FontWeight.Bold,
                            fontSize = 24.sp,
                        )
                    },
                    navigationIcon = {
                        FilledIconButton(
                            onClick = onBackClick,
                            modifier = Modifier.padding(start = 8.dp),
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                contentColor = MaterialTheme.colorScheme.onSurface,
                            ),
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.auth_cd_back))
                        }
                    },
                    actions = {
                        FilledTonalIconButton(
                            onClick = { onEditWidgetClick(MusicWidget.Deck.name) },
                            modifier = Modifier.padding(end = 8.dp),
                        ) {
                            Icon(Icons.Rounded.Tune, contentDescription = "Customize")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                )
            }
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = innerPadding.calculateTopPadding() + 14.dp,
                bottom = innerPadding.calculateBottomPadding() + MiniPlayerHeight + 32.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            items(MusicWidget.entries, key = { it.name }) { design ->
                val config = configs[design.name]?.copy(style = design.name)
                    ?: WidgetDesignStore.defaultConfig(design.name)
                val previewFraction = when (design) {
                    MusicWidget.Petal -> 0.28f
                    MusicWidget.Bloom, MusicWidget.Tile, MusicWidget.Vinyl -> 0.56f
                    MusicWidget.Mini -> 0.62f
                    MusicWidget.Frame -> 0.84f
                    MusicWidget.Poster -> 0.80f
                    else -> 1f
                }
                val aspect = when (design) {
                    MusicWidget.Bloom, MusicWidget.Petal, MusicWidget.Tile -> 1f
                    MusicWidget.Vinyl -> 0.92f
                    MusicWidget.Mini -> 2.0f
                    MusicWidget.Ribbon -> 3.8f
                    MusicWidget.Deck -> 1.95f
                    MusicWidget.Carousel -> 2.2f
                    MusicWidget.Controls -> 4.0f
                    MusicWidget.Disc -> 3.25f
                    MusicWidget.Poster -> 1.0f
                    MusicWidget.Frame -> 1.52f
                }

                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(28.dp))
                        .clickable { onEditWidgetClick(design.name) },
                ) {
                    Column(
                        Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center,
                        ) {
                            WidgetDesignPreview(
                                design = design,
                                config = config,
                                song = stableState.currentSong,
                                isPlaying = stableState.isPlaying,
                                isFavorite = isFavorite,
                                repeatMode = stableState.repeatMode,
                                progressFraction = 0.34f,
                                themeState = themeState,
                                modifier = Modifier
                                    .fillMaxWidth(previewFraction)
                                    .aspectRatio(aspect),
                            )
                        }
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(design.label),
                                    fontFamily = GoogleSansRounded,
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                Text(
                                    text = "${design.columns} × ${design.rows} • ${config.colorMode.label}",
                                    fontFamily = GoogleSansRounded,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            FilledTonalIconButton(onClick = { onEditWidgetClick(design.name) }) {
                                Icon(Icons.Rounded.Tune, contentDescription = "Customize", modifier = Modifier.size(18.dp))
                            }
                            FilledTonalButton(onClick = {
                                val manager = AppWidgetManager.getInstance(context)
                                if (!manager.isRequestPinAppWidgetSupported ||
                                    !manager.requestPinAppWidget(design.component(context), null, null)
                                ) Toast.makeText(context, R.string.pm_picker, Toast.LENGTH_LONG).show()
                            }) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = "Add",
                                    fontFamily = GoogleSansRounded,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
