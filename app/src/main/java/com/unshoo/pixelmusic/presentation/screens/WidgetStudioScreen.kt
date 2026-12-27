package com.unshoo.pixelmusic.presentation.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.unshoo.pixelmusic.data.model.Song
import com.unshoo.pixelmusic.presentation.components.MiniPlayerHeight
import com.unshoo.pixelmusic.presentation.components.SmartImage
import com.unshoo.pixelmusic.presentation.components.SmartImageCardTargetSize
import com.unshoo.pixelmusic.presentation.viewmodel.PlayerViewModel
import com.unshoo.pixelmusic.ui.glancewidget.StudioWidgetColorMode
import com.unshoo.pixelmusic.ui.glancewidget.StudioWidgetConfig
import com.unshoo.pixelmusic.ui.glancewidget.StudioWidgetStyle
import com.unshoo.pixelmusic.ui.glancewidget.WidgetStudioStore
import com.unshoo.pixelmusic.ui.glancewidget.pinStudioWidgetToHomeScreen
import com.unshoo.pixelmusic.ui.theme.GoogleSansRounded

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun WidgetStudioScreen(
    playerViewModel: PlayerViewModel,
    onBackClick: () -> Unit,
    onAddWidgetClick: () -> Unit,
    onEditWidgetClick: (String) -> Unit,
) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { WidgetStudioStore.ensureLoaded(context) }

    val configs by WidgetStudioStore.configs.collectAsStateWithLifecycle()
    val stableState by playerViewModel.stablePlayerState.collectAsStateWithLifecycle()
    val currentSong = stableState.currentSong
    val isPlaying = stableState.isPlaying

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
                            text = "Widget Studio",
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
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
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
            items(configs, key = { it.id }) { config ->
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(28.dp))
                        .clickable { onEditWidgetClick(config.id) },
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(config.size.aspectRatio.coerceIn(1.05f, 2.4f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            StudioWidgetPreviewCard(
                                config = config,
                                song = currentSong,
                                isPlaying = isPlaying,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = config.name,
                                    fontFamily = GoogleSansRounded,
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "${config.style.label} • ${config.size.label}",
                                    fontFamily = GoogleSansRounded,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            IconButton(
                                onClick = { pinStudioWidgetToHomeScreen(context, config) },
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PushPin,
                                    contentDescription = "Pin widget",
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                            IconButton(
                                onClick = {
                                    WidgetStudioStore.deleteConfig(context, config.id)
                                    Toast.makeText(context, "Removed ${config.name}", Toast.LENGTH_SHORT).show()
                                },
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "Delete widget",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            item(key = "add_widget_card") {
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = MaterialTheme.colorScheme.inverseSurface.copy(alpha = 0.88f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(168.dp)
                        .clip(RoundedCornerShape(28.dp))
                        .clickable(onClick = onAddWidgetClick),
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surface),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "Add Widget",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(30.dp),
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = "Add Widget",
                            fontFamily = GoogleSansRounded,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.inverseOnSurface,
                        )
                    }
                }
            }

            item(key = "good_to_know") {
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lightbulb,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                text = "Good to know",
                                fontFamily = GoogleSansRounded,
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        WidgetTipRow(
                            title = "Experimental feature",
                            body = "Widget Studio is experimental—some layouts and live updates may vary depending on your launcher.",
                        )
                        WidgetTipRow(
                            title = "Resize on your Home screen",
                            body = "Pin the widget to your Home screen and long-press to resize it there. Final widget size is controlled by your launcher.",
                        )
                        WidgetTipRow(
                            title = "Live artwork & controls",
                            body = "Playback buttons control MusicService directly and artwork updates whenever the track changes.",
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WidgetTipRow(title: String, body: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = "• $title",
            fontFamily = GoogleSansRounded,
            fontWeight = FontWeight.SemiBold,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = body,
            fontFamily = GoogleSansRounded,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 14.dp),
        )
    }
}

@Composable
internal fun StudioWidgetPreviewCard(
    config: StudioWidgetConfig,
    song: Song?,
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val (bgBrush, onBg, subBg, primary, onPrimary, secondary, onSecondary) = when (config.colorMode) {
        StudioWidgetColorMode.OBSIDIAN -> StudioPreviewPalette(
            Brush.verticalGradient(listOf(Color(0xFF282038), Color(0xFF1A1626))),
            Color.White, Color(0xFFD0C9DF), Color.White, Color(0xFF1A1525), Color(0xFF3A3446), Color.White,
        )
        StudioWidgetColorMode.PAPER -> StudioPreviewPalette(
            Brush.verticalGradient(listOf(Color(0xFFFAF8F4), Color(0xFFEEECE7))),
            Color(0xFF1C1B1F), Color(0xFF5D5964), Color(0xFF1C1B1F), Color.White, Color(0xFFE3E0D8), Color(0xFF1C1B1F),
        )
        StudioWidgetColorMode.WARM -> StudioPreviewPalette(
            Brush.verticalGradient(listOf(Color(0xFF3B281E), Color(0xFF221712))),
            Color(0xFFFFEDE0), Color(0xFFD6B9A3), Color(0xFFF3BE96), Color(0xFF321E0E), Color(0xFF4F3B2E), Color(0xFFFFEDE0),
        )
        StudioWidgetColorMode.ALBUM -> StudioPreviewPalette(
            Brush.verticalGradient(listOf(scheme.primaryContainer, scheme.surfaceContainerLowest)),
            scheme.onSurface, scheme.onSurfaceVariant, scheme.primary, scheme.onPrimary, scheme.surfaceContainerHigh, scheme.onSurface,
        )
        StudioWidgetColorMode.DYNAMIC -> StudioPreviewPalette(
            Brush.verticalGradient(listOf(scheme.secondaryContainer, scheme.primaryContainer)),
            scheme.onSecondaryContainer, scheme.onSecondaryContainer.copy(alpha = 0.78f),
            scheme.primary, scheme.onPrimary, scheme.surface.copy(alpha = 0.6f), scheme.onSurface,
        )
    }

    val title = song?.title?.ifBlank { null } ?: "Midnight Glow"
    val artist = song?.displayArtist?.ifBlank { null } ?: "Dancing through the glow"
    val artUri = song?.albumArtUriString?.takeIf { it.isNotBlank() }
    val outerShape = RoundedCornerShape(config.shape.containerRadiusDp.dp)
    val artShape = RoundedCornerShape(config.shape.artRadiusDp.dp)
    val btnShape = RoundedCornerShape(config.shape.buttonRadiusDp.dp)

    Box(
        modifier = modifier
            .clip(outerShape)
            .background(bgBrush),
    ) {
        when (config.style) {
            StudioWidgetStyle.BENTO -> {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val isCompact = maxHeight < 225.dp
                    val isVeryCompact = maxHeight < 165.dp
                    val artSize = when {
                        isVeryCompact -> 38.dp
                        isCompact -> 54.dp
                        else -> 72.dp
                    }
                    val pillW = when {
                        isVeryCompact -> 18.dp
                        isCompact -> 26.dp
                        else -> 34.dp
                    }
                    val gap = if (isCompact) 5.dp else 8.dp
                    Column(
                        modifier = Modifier.fillMaxSize().padding(if (isCompact) 12.dp else 16.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            PreviewArt(artUri, artShape, Modifier.size(artSize), secondary, onSecondary)
                            Box(
                                Modifier.width(pillW).height(artSize)
                                    .clip(RoundedCornerShape(pillW / 2))
                                    .background(primary)
                            )
                        }
                        if (!isVeryCompact) {
                            Spacer(Modifier.height(gap))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Box(Modifier.size(if (isCompact) 24.dp else 34.dp).clip(CircleShape).background(primary))
                                PreviewWaveform(secondary, primary, subBg)
                            }
                        }
                        Spacer(Modifier.height(gap))
                        Text(
                            text = title,
                            fontFamily = GoogleSansRounded,
                            fontWeight = FontWeight.Bold,
                            color = onBg,
                            fontSize = if (isCompact) 14.sp else 15.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                        )
                        if (config.showSubtitle && !isVeryCompact) {
                            Text(
                                text = artist,
                                fontFamily = GoogleSansRounded,
                                color = subBg,
                                fontSize = if (isCompact) 11.sp else 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center,
                            )
                        }
                        Spacer(Modifier.height(if (isCompact) 6.dp else 12.dp))
                        PreviewTransportRow(isPlaying, btnShape, primary, onPrimary, secondary, onSecondary, widePlay = !isCompact)
                    }
                }
            }

            StudioWidgetStyle.EXPRESSIVE, StudioWidgetStyle.WAVEFORM -> {
                Column(
                    modifier = Modifier.fillMaxSize().padding(16.dp),
                    verticalArrangement = Arrangement.Center,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PreviewArt(artUri, artShape, Modifier.size(62.dp), secondary, onSecondary)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(title, fontFamily = GoogleSansRounded, fontWeight = FontWeight.Bold, color = onBg, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (config.showSubtitle) {
                                Text(artist, fontFamily = GoogleSansRounded, fontSize = 12.sp, color = subBg, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            if (config.style == StudioWidgetStyle.WAVEFORM) {
                                Spacer(Modifier.height(6.dp))
                                PreviewWaveform(secondary, primary, subBg)
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    PreviewTransportRow(isPlaying, btnShape, primary, onPrimary, secondary, onSecondary, widePlay = false)
                }
            }

            StudioWidgetStyle.LYRICS_FOCUS -> {
                Column(
                    modifier = Modifier.fillMaxSize().padding(18.dp),
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = title,
                        fontFamily = GoogleSansRounded,
                        fontWeight = FontWeight.ExtraBold,
                        color = onBg,
                        fontSize = 20.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (config.showSubtitle) {
                        Spacer(Modifier.height(4.dp))
                        Text(artist, fontFamily = GoogleSansRounded, color = subBg, fontSize = 13.sp, maxLines = 1)
                    }
                    Spacer(Modifier.height(16.dp))
                    PreviewTransportRow(isPlaying, btnShape, primary, onPrimary, secondary, onSecondary, widePlay = true)
                }
            }

            StudioWidgetStyle.VINYL -> {
                Column(
                    modifier = Modifier.fillMaxSize().padding(14.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    PreviewArt(artUri, CircleShape, Modifier.size(86.dp), secondary, onSecondary)
                    Spacer(Modifier.height(10.dp))
                    Text(title, fontFamily = GoogleSansRounded, fontWeight = FontWeight.Bold, color = onBg, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (config.showSubtitle) {
                        Text(artist, fontFamily = GoogleSansRounded, fontSize = 12.sp, color = subBg, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Spacer(Modifier.height(10.dp))
                    PreviewTransportRow(isPlaying, btnShape, primary, onPrimary, secondary, onSecondary, widePlay = false)
                }
            }

            StudioWidgetStyle.FULL_ART -> {
                PreviewArt(artUri, outerShape, Modifier.fillMaxSize(), secondary, onSecondary)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f))))
                        .padding(16.dp),
                    contentAlignment = Alignment.BottomStart,
                ) {
                    Column {
                        Text(title, fontFamily = GoogleSansRounded, fontWeight = FontWeight.Bold, color = Color.White, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (config.showSubtitle) {
                            Text(artist, fontFamily = GoogleSansRounded, color = Color(0xFFE0E0E0), fontSize = 12.sp, maxLines = 1)
                        }
                        Spacer(Modifier.height(8.dp))
                        PreviewTransportRow(
                            isPlaying, btnShape, Color.White, Color.Black,
                            Color.Black.copy(alpha = 0.45f), Color.White, widePlay = false,
                        )
                    }
                }
            }

            StudioWidgetStyle.POLAROID -> {
                Column(
                    modifier = Modifier.fillMaxSize().background(Color(0xFFFAF8F4)).padding(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    PreviewArt(
                        artUri,
                        RoundedCornerShape((config.shape.artRadiusDp - 4).coerceAtLeast(6).dp),
                        Modifier.fillMaxWidth().weight(1f),
                        Color(0xFFE5E1DA), Color(0xFF5D5964),
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(title, fontFamily = GoogleSansRounded, fontWeight = FontWeight.Bold, color = Color(0xFF1C1B1F), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (config.showSubtitle) {
                        Text(artist, fontFamily = GoogleSansRounded, fontSize = 11.sp, color = Color(0xFF5D5964), maxLines = 1)
                    }
                    Spacer(Modifier.height(8.dp))
                    PreviewTransportRow(
                        isPlaying, btnShape, Color(0xFF1C1B1F), Color.White,
                        Color(0xFFE5E1DA), Color(0xFF1C1B1F), widePlay = false,
                    )
                }
            }

            StudioWidgetStyle.GIANT_PLAY -> {
                Row(
                    modifier = Modifier.fillMaxSize().padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        PreviewArt(artUri, artShape, Modifier.size(62.dp), secondary, onSecondary)
                        Spacer(Modifier.height(10.dp))
                        Text(title, fontFamily = GoogleSansRounded, fontWeight = FontWeight.Bold, color = onBg, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (config.showSubtitle) {
                            Text(artist, fontFamily = GoogleSansRounded, fontSize = 12.sp, color = subBg, maxLines = 1)
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Box(
                        modifier = Modifier.size(72.dp).clip(btnShape).background(primary),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            tint = onPrimary,
                            modifier = Modifier.size(34.dp),
                        )
                    }
                }
            }
        }
    }
}

private data class StudioPreviewPalette(
    val brush: Brush,
    val onBg: Color,
    val subBg: Color,
    val primary: Color,
    val onPrimary: Color,
    val secondary: Color,
    val onSecondary: Color,
)

@Composable
private fun PreviewArt(
    artUri: String?,
    shape: androidx.compose.ui.graphics.Shape,
    modifier: Modifier,
    fallbackBg: Color,
    fallbackTint: Color,
) {
    if (artUri != null) {
        SmartImage(
            model = artUri,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            targetSize = SmartImageCardTargetSize,
            modifier = modifier.clip(shape),
        )
    } else {
        Box(
            modifier = modifier.clip(shape).background(fallbackBg),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.MusicNote, null, tint = fallbackTint.copy(alpha = 0.7f), modifier = Modifier.size(28.dp))
        }
    }
}

@Composable
private fun PreviewWaveform(bg: Color, active: Color, inactive: Color) {
    val heights = listOf(12.dp, 22.dp, 16.dp, 26.dp, 14.dp, 24.dp, 18.dp, 11.dp, 20.dp)
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        heights.forEachIndexed { idx, h ->
            Box(
                Modifier.width(3.dp).height(h)
                    .clip(CircleShape)
                    .background(if (idx < 4) active else inactive.copy(alpha = 0.55f))
            )
        }
    }
}

@Composable
private fun PreviewTransportRow(
    isPlaying: Boolean,
    shape: androidx.compose.ui.graphics.Shape,
    primary: Color,
    onPrimary: Color,
    secondary: Color,
    onSecondary: Color,
    widePlay: Boolean,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(secondary), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.SkipPrevious, null, tint = onSecondary, modifier = Modifier.size(18.dp))
        }
        Box(
            Modifier.weight(1f).height(if (widePlay) 44.dp else 40.dp).clip(shape).background(primary),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                null, tint = onPrimary, modifier = Modifier.size(22.dp),
            )
        }
        Box(Modifier.size(40.dp).clip(CircleShape).background(secondary), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.SkipNext, null, tint = onSecondary, modifier = Modifier.size(18.dp))
        }
    }
}
