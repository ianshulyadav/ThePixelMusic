package com.unshoo.pixelmusic.presentation.screens

import android.appwidget.AppWidgetManager
import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.unshoo.pixelmusic.R
import com.unshoo.pixelmusic.data.service.MusicService
import com.unshoo.pixelmusic.presentation.components.MiniPlayerHeight
import com.unshoo.pixelmusic.presentation.viewmodel.PlayerViewModel
import com.unshoo.pixelmusic.ui.glancewidget.MusicWidget
import com.unshoo.pixelmusic.ui.glancewidget.WidgetColorMode
import com.unshoo.pixelmusic.ui.glancewidget.WidgetDesignStore
import com.unshoo.pixelmusic.ui.glancewidget.WidgetShape
import com.unshoo.pixelmusic.ui.theme.GoogleSansRounded

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun WidgetEditorScreen(
    widgetStyle: String?,
    playerViewModel: PlayerViewModel,
    onBackClick: () -> Unit,
) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { WidgetDesignStore.ensureLoaded(context) }

    val initialDesign = remember(widgetStyle) {
        MusicWidget.entries.firstOrNull { it.name == widgetStyle } ?: MusicWidget.Deck
    }
    var selectedDesign by remember(initialDesign) { mutableStateOf(initialDesign) }
    var draft by remember(selectedDesign) {
        mutableStateOf(WidgetDesignStore.get(context, selectedDesign.name))
    }
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Style, 1 = Shape, 2 = Color

    val stableState by playerViewModel.stablePlayerState.collectAsStateWithLifecycle()
    val isFavorite by playerViewModel.isCurrentSongFavorite.collectAsStateWithLifecycle()
    val themeState = rememberWidgetPreviewThemeState(playerViewModel)
    var previewPlaying by remember(stableState.isPlaying) { mutableStateOf(stableState.isPlaying) }
    var previewFavorite by remember(isFavorite) { mutableStateOf(isFavorite) }
    var previewRepeat by remember(stableState.repeatMode) { mutableIntStateOf(stableState.repeatMode) }
    var previewProgress by remember { mutableStateOf(0.36f) }

    fun saveCurrent(showToast: Boolean) {
        WidgetDesignStore.save(context, draft.copy(style = selectedDesign.name))
        MusicService.requestImmediateWidgetSync()
        if (showToast) {
            Toast.makeText(context, "Saved ${context.getString(selectedDesign.label)}", Toast.LENGTH_SHORT).show()
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            TopAppBar(
                windowInsets = TopAppBarDefaults.windowInsets.union(WindowInsets.statusBarsIgnoringVisibility),
                title = {
                    Text(
                        text = "Customize ${stringResource(selectedDesign.label)}",
                        fontFamily = GoogleSansRounded,
                        fontWeight = FontWeight.Bold,
                        fontSize = 22.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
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
                    Button(
                        onClick = {
                            saveCurrent(showToast = true)
                            onBackClick()
                        },
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.onSurface,
                            contentColor = MaterialTheme.colorScheme.surface,
                        ),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                        modifier = Modifier.padding(end = 12.dp),
                    ) {
                        Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Save", fontFamily = GoogleSansRounded, fontWeight = FontWeight.Bold)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(
                    start = 16.dp,
                    end = 16.dp,
                    top = innerPadding.calculateTopPadding() + 8.dp,
                    bottom = innerPadding.calculateBottomPadding() + MiniPlayerHeight + 36.dp,
                ),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Live interactive preview card
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.onSurface)
                                .padding(horizontal = 14.dp, vertical = 6.dp),
                        ) {
                            Text(
                                text = if (stableState.currentSong != null) "Live song preview" else "Theme preview",
                                fontFamily = GoogleSansRounded,
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.surface,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                        ) {
                            Text(
                                text = "${selectedDesign.columns} × ${selectedDesign.rows}",
                                fontFamily = GoogleSansRounded,
                                fontWeight = FontWeight.SemiBold,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }

                    val previewFraction = when (selectedDesign) {
                        MusicWidget.Petal -> 0.36f
                        MusicWidget.Bloom, MusicWidget.Tile, MusicWidget.Vinyl -> 0.60f
                        MusicWidget.Mini -> 0.72f
                        MusicWidget.Poster -> 0.74f
                        MusicWidget.Frame -> 0.86f
                        else -> 1f
                    }
                    val aspect = when (selectedDesign) {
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

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(248.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        WidgetDesignPreview(
                            design = selectedDesign,
                            config = draft,
                            song = stableState.currentSong,
                            isPlaying = previewPlaying,
                            isFavorite = previewFavorite,
                            repeatMode = previewRepeat,
                            progressFraction = previewProgress,
                            themeState = themeState,
                            onPlayClick = { previewPlaying = !previewPlaying },
                            onPrevClick = { previewProgress = (previewProgress - 0.14f).coerceAtLeast(0.04f) },
                            onNextClick = { previewProgress = (previewProgress + 0.14f).coerceAtMost(0.96f) },
                            onHeartClick = { previewFavorite = !previewFavorite },
                            onRepeatClick = { previewRepeat = (previewRepeat + 1) % 3 },
                            modifier = Modifier
                                .fillMaxWidth(previewFraction)
                                .aspectRatio(aspect),
                        )
                    }

                    // Quick style switcher strip
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        MusicWidget.entries.forEach { option ->
                            val selected = option == selectedDesign
                            val bg by animateColorAsState(
                                if (selected) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                                label = "styleBg",
                            )
                            val fg by animateColorAsState(
                                if (selected) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onSurface,
                                label = "styleFg",
                            )
                            Box(
                                modifier = Modifier
                                    .height(36.dp)
                                    .clip(CircleShape)
                                    .background(bg)
                                    .clickable { selectedDesign = option }
                                    .padding(horizontal = 14.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = stringResource(option.label),
                                    fontFamily = GoogleSansRounded,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = fg,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }

            // Style | Shape | Color capsule tabs
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                listOf("Style", "Shape", "Color").forEachIndexed { idx, label ->
                    val selected = selectedTab == idx
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp)
                            .clip(CircleShape)
                            .background(if (selected) MaterialTheme.colorScheme.onSurface else Color.Transparent)
                            .clickable { selectedTab = idx },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = label,
                            fontFamily = GoogleSansRounded,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (selected) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }

            // Active option panel
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                when (selectedTab) {
                    0 -> {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            MusicWidget.entries.chunked(4).forEach { rowItems ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    rowItems.forEach { style ->
                                        val selected = style == selectedDesign
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(44.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    if (selected) MaterialTheme.colorScheme.onSurface
                                                    else MaterialTheme.colorScheme.surfaceContainerHigh,
                                                )
                                                .clickable { selectedDesign = style }
                                                .padding(horizontal = 6.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(
                                                text = stringResource(style.label),
                                                fontFamily = GoogleSansRounded,
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                fontSize = 12.sp,
                                                color = if (selected) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                textAlign = TextAlign.Center,
                                            )
                                        }
                                    }
                                    repeat(4 - rowItems.size) { Spacer(Modifier.weight(1f)) }
                                }
                            }

                            if (selectedDesign.hasArtist) {
                                EditorToggleRow(
                                    label = "Show artist name",
                                    checked = draft.showArtist,
                                    onCheckedChange = { draft = draft.copy(showArtist = it) },
                                )
                            }
                            if (selectedDesign.hasBranding) {
                                EditorToggleRow(
                                    label = "Show PixelMusic label",
                                    checked = draft.showBranding,
                                    onCheckedChange = { draft = draft.copy(showBranding = it) },
                                )
                            }
                            if (selectedDesign.hasDeviceBadge) {
                                EditorToggleRow(
                                    label = "Show device badge",
                                    checked = draft.showDeviceBadge,
                                    onCheckedChange = { draft = draft.copy(showDeviceBadge = it) },
                                )
                            }
                        }
                    }

                    1 -> {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            WidgetShape.entries.chunked(2).forEach { rowItems ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    rowItems.forEach { shapeOption ->
                                        val selected = draft.shape == shapeOption
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(54.dp)
                                                .clip(RoundedCornerShape(shapeOption.containerRadiusDp.coerceAtMost(28).dp))
                                                .background(
                                                    if (selected) MaterialTheme.colorScheme.onSurface
                                                    else MaterialTheme.colorScheme.surfaceContainerHigh,
                                                )
                                                .clickable { draft = draft.copy(shape = shapeOption) },
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(
                                                text = shapeOption.label,
                                                fontFamily = GoogleSansRounded,
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                color = if (selected) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onSurface,
                                            )
                                        }
                                    }
                                    repeat(2 - rowItems.size) { Spacer(Modifier.weight(1f)) }
                                }
                            }
                        }
                    }

                    else -> {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                WidgetColorMode.entries.forEach { mode ->
                                    val selected = draft.colorMode == mode
                                    val swatchPalette = resolvePreviewPalette(
                                        config = draft.copy(colorMode = mode),
                                        design = selectedDesign,
                                        hasSong = stableState.currentSong != null,
                                        themeState = themeState,
                                    )
                                    Row(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(
                                                if (selected) MaterialTheme.colorScheme.primaryContainer
                                                else MaterialTheme.colorScheme.surfaceContainerHigh,
                                            )
                                            .clickable { draft = draft.copy(colorMode = mode) }
                                            .padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Row(horizontalArrangement = Arrangement.spacedBy((-4).dp)) {
                                            listOf(
                                                Color(swatchPalette.cardBg),
                                                Color(swatchPalette.playBg),
                                                Color(swatchPalette.nextBg),
                                                Color(swatchPalette.heartBg),
                                            ).forEach { dot ->
                                                Box(
                                                    modifier = Modifier
                                                        .size(14.dp)
                                                        .clip(CircleShape)
                                                        .background(dot)
                                                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f), CircleShape),
                                                )
                                            }
                                        }
                                        Text(
                                            text = mode.label,
                                            fontFamily = GoogleSansRounded,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                        )
                                    }
                                }
                            }
                            Text(
                                text = "Artwork follows the playing song and falls back to your selected app theme when nothing is playing.",
                                fontFamily = GoogleSansRounded,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 4.dp),
                            )
                        }
                    }
                }
            }

            // Bottom action buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                FilledTonalButton(
                    onClick = {
                        WidgetDesignStore.reset(context, selectedDesign.name)
                        draft = WidgetDesignStore.defaultConfig(selectedDesign.name)
                        MusicService.requestImmediateWidgetSync()
                    },
                    shape = CircleShape,
                    modifier = Modifier.height(52.dp),
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Reset", fontFamily = GoogleSansRounded, fontWeight = FontWeight.Bold)
                }
                Button(
                    onClick = {
                        saveCurrent(showToast = false)
                        val manager = AppWidgetManager.getInstance(context)
                        if (!manager.isRequestPinAppWidgetSupported ||
                            !manager.requestPinAppWidget(selectedDesign.component(context), null, null)
                        ) {
                            Toast.makeText(context, R.string.pm_picker, Toast.LENGTH_LONG).show()
                        }
                    },
                    shape = CircleShape,
                    modifier = Modifier.weight(1f).height(52.dp),
                ) {
                    Icon(Icons.Rounded.PushPin, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Add to Home screen", fontFamily = GoogleSansRounded, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun EditorToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 14.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            fontFamily = GoogleSansRounded,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
