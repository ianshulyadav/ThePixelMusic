package com.unshoo.pixelmusic.ui.glancewidget

import android.appwidget.AppWidgetManager
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.unshoo.pixelmusic.MainActivity
import com.unshoo.pixelmusic.R
import com.unshoo.pixelmusic.data.model.PlayerInfo

class StudioGlanceWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = StudioGlanceWidget()

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        com.unshoo.pixelmusic.data.service.MusicService.requestImmediateWidgetSync()
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        appWidgetIds.forEach { WidgetStudioStore.unbindAppWidget(context, it) }
    }
}

class StudioGlanceWidget : GlanceAppWidget() {

    override val sizeMode = SizeMode.Exact
    override val stateDefinition = PlayerInfoStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val appWidgetId = runCatching {
            GlanceAppWidgetManager(context).getAppWidgetId(id)
        }.getOrDefault(-1)
        val boundConfig = WidgetStudioStore.resolveOrBindConfigForAppWidget(context, appWidgetId)

        provideContent {
            val allConfigs by WidgetStudioStore.configs.collectAsState()
            val config = allConfigs.firstOrNull { it.id == boundConfig.id } ?: boundConfig
            val playerInfo = currentState<PlayerInfo>()
            GlanceTheme {
                StudioWidgetContent(context = context, playerInfo = playerInfo, config = config)
            }
        }
    }

    private data class Palette(
        val surface: ColorProvider,
        val onSurface: ColorProvider,
        val subtitle: ColorProvider,
        val primary: ColorProvider,
        val onPrimary: ColorProvider,
        val secondary: ColorProvider,
        val onSecondary: ColorProvider,
    )

    @Composable
    private fun resolvePalette(playerInfo: PlayerInfo, colorMode: StudioWidgetColorMode): Palette {
        val theme = playerInfo.themeColors
        return when (colorMode) {
            StudioWidgetColorMode.OBSIDIAN -> Palette(
                surface = ColorProvider(Color(0xFF211C2E)),
                onSurface = ColorProvider(Color.White),
                subtitle = ColorProvider(Color(0xFFD0C9DF)),
                primary = ColorProvider(Color.White),
                onPrimary = ColorProvider(Color(0xFF1A1525)),
                secondary = ColorProvider(Color(0xFF393246)),
                onSecondary = ColorProvider(Color.White),
            )
            StudioWidgetColorMode.PAPER -> Palette(
                surface = ColorProvider(Color(0xFFF6F4F0)),
                onSurface = ColorProvider(Color(0xFF1C1B1F)),
                subtitle = ColorProvider(Color(0xFF5D5964)),
                primary = ColorProvider(Color(0xFF1C1B1F)),
                onPrimary = ColorProvider(Color.White),
                secondary = ColorProvider(Color(0xFFE5E1DA)),
                onSecondary = ColorProvider(Color(0xFF1C1B1F)),
            )
            StudioWidgetColorMode.WARM -> Palette(
                surface = ColorProvider(Color(0xFF2F2119)),
                onSurface = ColorProvider(Color(0xFFFFEDE0)),
                subtitle = ColorProvider(Color(0xFFD6B9A3)),
                primary = ColorProvider(Color(0xFFF3BE96)),
                onPrimary = ColorProvider(Color(0xFF321E0E)),
                secondary = ColorProvider(Color(0xFF4B372B)),
                onSecondary = ColorProvider(Color(0xFFFFEDE0)),
            )
            StudioWidgetColorMode.ALBUM, StudioWidgetColorMode.DYNAMIC -> {
                if (theme != null && colorMode == StudioWidgetColorMode.ALBUM) {
                    Palette(
                        surface = ColorProvider(Color(theme.darkSurfaceContainer)),
                        onSurface = ColorProvider(Color(theme.darkTitle)),
                        subtitle = ColorProvider(Color(theme.darkArtist)),
                        primary = ColorProvider(Color(theme.darkPlayPauseBackground)),
                        onPrimary = ColorProvider(Color(theme.darkPlayPauseIcon)),
                        secondary = ColorProvider(Color(theme.darkPrevNextBackground)),
                        onSecondary = ColorProvider(Color(theme.darkPrevNextIcon)),
                    )
                } else {
                    Palette(
                        surface = GlanceTheme.colors.surfaceVariant,
                        onSurface = GlanceTheme.colors.onSurface,
                        subtitle = GlanceTheme.colors.onSurfaceVariant,
                        primary = GlanceTheme.colors.primary,
                        onPrimary = GlanceTheme.colors.onPrimary,
                        secondary = GlanceTheme.colors.secondaryContainer,
                        onSecondary = GlanceTheme.colors.onSecondaryContainer,
                    )
                }
            }
        }
    }

    @Composable
    private fun StudioWidgetContent(
        context: Context,
        playerInfo: PlayerInfo,
        config: StudioWidgetConfig,
    ) {
        val palette = resolvePalette(playerInfo, config.colorMode)
        val widgetSize = LocalSize.current
        val widgetHeight = widgetSize.height
        val isCompact = widgetHeight > 0.dp && widgetHeight < 225.dp
        val isVeryCompact = widgetHeight > 0.dp && widgetHeight < 170.dp
        val outerPad = if (isVeryCompact) 10.dp else if (isCompact) 12.dp else 14.dp
        val title = playerInfo.songTitle.ifEmpty { "PixelMusic" }
        val artist = playerInfo.artistName.ifEmpty { "Tap to open" }
        val isPlaying = playerInfo.isPlaying
        val corner = config.shape.containerRadiusDp.dp
        val artCorner = config.shape.artRadiusDp.dp
        val btnCorner = config.shape.buttonRadiusDp.dp

        val openApp = actionStartActivity<MainActivity>()
        val prevAction = actionRunCallback<PlayerControlActionCallback>(
            actionParametersOf(PlayerActions.key to PlayerActions.PREVIOUS)
        )
        val playPauseAction = actionRunCallback<PlayerControlActionCallback>(
            actionParametersOf(PlayerActions.key to PlayerActions.PLAY_PAUSE)
        )
        val nextAction = actionRunCallback<PlayerControlActionCallback>(
            actionParametersOf(PlayerActions.key to PlayerActions.NEXT)
        )

        val rootModifier = GlanceModifier
            .fillMaxSize()
            .background(palette.surface)
            .cornerRadius(corner)
            .clickable(openApp)

        when (config.style) {
            StudioWidgetStyle.BENTO -> {
                val bentoArt = when {
                    isVeryCompact -> 40.dp
                    isCompact -> 52.dp
                    else -> 68.dp
                }
                val pillWidth = when {
                    isVeryCompact -> 20.dp
                    isCompact -> 24.dp
                    else -> 28.dp
                }
                val waveHeight = when {
                    isVeryCompact -> 18
                    isCompact -> 22
                    else -> 28
                }
                val gap = if (isCompact) 5.dp else 8.dp
                Column(
                    modifier = rootModifier.padding(outerPad),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AlbumArtImage(
                            modifier = GlanceModifier.size(bentoArt),
                            bitmapData = playerInfo.albumArtBitmapData,
                            albumArtUri = playerInfo.albumArtUri,
                            size = bentoArt,
                            context = context,
                            cornerRadius = artCorner,
                        )
                        Spacer(GlanceModifier.width(8.dp))
                        Box(
                            modifier = GlanceModifier
                                .width(pillWidth)
                                .height(bentoArt)
                                .background(palette.primary)
                                .cornerRadius(pillWidth / 2)
                        ) {}
                    }
                    if (!isVeryCompact) {
                        Spacer(GlanceModifier.height(gap))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = GlanceModifier
                                    .size(if (isCompact) 22.dp else 28.dp)
                                    .background(palette.primary)
                                    .cornerRadius(14.dp)
                            ) {}
                            Spacer(GlanceModifier.width(8.dp))
                            WaveformBars(palette, barCount = 8, heightDp = waveHeight)
                        }
                    }
                    Spacer(GlanceModifier.height(gap))
                    Text(
                        text = title,
                        maxLines = 1,
                        style = TextStyle(
                            color = palette.onSurface,
                            fontSize = if (isCompact) 14.sp else 15.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                        ),
                    )
                    if (config.showSubtitle && !isVeryCompact) {
                        Text(
                            text = artist,
                            maxLines = 1,
                            style = TextStyle(
                                color = palette.subtitle,
                                fontSize = if (isCompact) 11.sp else 12.sp,
                                textAlign = TextAlign.Center,
                            ),
                        )
                    }
                    Spacer(GlanceModifier.height(if (isCompact) 6.dp else 10.dp))
                    TransportBar(palette, isPlaying, btnCorner, prevAction, playPauseAction, nextAction, widePlay = !isCompact)
                }
            }

            StudioWidgetStyle.EXPRESSIVE, StudioWidgetStyle.WAVEFORM -> {
                Column(
                    modifier = rootModifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        modifier = GlanceModifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val artSize = if (config.size == StudioWidgetSize.SIZE_4X1) 46.dp else 62.dp
                        AlbumArtImage(
                            modifier = GlanceModifier.size(artSize),
                            bitmapData = playerInfo.albumArtBitmapData,
                            albumArtUri = playerInfo.albumArtUri,
                            size = artSize,
                            context = context,
                            cornerRadius = artCorner,
                        )
                        Spacer(GlanceModifier.width(12.dp))
                        Column(modifier = GlanceModifier.defaultWeight()) {
                            Text(
                                text = title,
                                maxLines = 1,
                                style = TextStyle(
                                    color = palette.onSurface,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                ),
                            )
                            if (config.showSubtitle) {
                                Text(
                                    text = artist,
                                    maxLines = 1,
                                    style = TextStyle(color = palette.subtitle, fontSize = 12.sp),
                                )
                            }
                            if (config.style == StudioWidgetStyle.WAVEFORM) {
                                Spacer(GlanceModifier.height(6.dp))
                                WaveformBars(palette, barCount = 10, heightDp = 16)
                            }
                        }
                        if (config.size == StudioWidgetSize.SIZE_4X1) {
                            Spacer(GlanceModifier.width(8.dp))
                            CircleIconButton(
                                iconRes = if (isPlaying) R.drawable.rounded_pause_filled_24 else R.drawable.rounded_play_arrow_filled_24,
                                bg = palette.primary,
                                tint = palette.onPrimary,
                                radius = btnCorner,
                                onClick = playPauseAction,
                            )
                        }
                    }
                    if (config.size != StudioWidgetSize.SIZE_4X1) {
                        Spacer(GlanceModifier.height(12.dp))
                        TransportBar(palette, isPlaying, btnCorner, prevAction, playPauseAction, nextAction, widePlay = false)
                    }
                }
            }

            StudioWidgetStyle.LYRICS_FOCUS -> {
                Column(
                    modifier = rootModifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = title,
                        maxLines = 2,
                        style = TextStyle(
                            color = palette.onSurface,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                    )
                    if (config.showSubtitle) {
                        Spacer(GlanceModifier.height(4.dp))
                        Text(
                            text = artist,
                            maxLines = 1,
                            style = TextStyle(color = palette.subtitle, fontSize = 13.sp),
                        )
                    }
                    Spacer(GlanceModifier.height(12.dp))
                    TransportBar(palette, isPlaying, btnCorner, prevAction, playPauseAction, nextAction, widePlay = true)
                }
            }

            StudioWidgetStyle.VINYL -> {
                val vinylSize = when {
                    isVeryCompact -> 50.dp
                    isCompact -> 62.dp
                    else -> 76.dp
                }
                Column(
                    modifier = rootModifier.padding(outerPad),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AlbumArtImage(
                        modifier = GlanceModifier.size(vinylSize),
                        bitmapData = playerInfo.albumArtBitmapData,
                        albumArtUri = playerInfo.albumArtUri,
                        size = vinylSize,
                        context = context,
                        cornerRadius = vinylSize / 2,
                    )
                    Spacer(GlanceModifier.height(if (isCompact) 5.dp else 8.dp))
                    Text(
                        text = title,
                        maxLines = 1,
                        style = TextStyle(color = palette.onSurface, fontSize = if (isCompact) 14.sp else 15.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center),
                    )
                    if (config.showSubtitle && !isVeryCompact) {
                        Text(
                            text = artist,
                            maxLines = 1,
                            style = TextStyle(color = palette.subtitle, fontSize = if (isCompact) 11.sp else 12.sp, textAlign = TextAlign.Center),
                        )
                    }
                    Spacer(GlanceModifier.height(if (isCompact) 6.dp else 10.dp))
                    TransportBar(palette, isPlaying, btnCorner, prevAction, playPauseAction, nextAction, widePlay = false)
                }
            }

            StudioWidgetStyle.FULL_ART -> {
                Box(modifier = rootModifier) {
                    AlbumArtImage(
                        modifier = GlanceModifier.fillMaxSize(),
                        bitmapData = playerInfo.albumArtBitmapData,
                        albumArtUri = playerInfo.albumArtUri,
                        size = 240.dp,
                        context = context,
                        cornerRadius = corner,
                    )
                    Box(
                        modifier = GlanceModifier
                            .fillMaxSize()
                            .background(ColorProvider(Color.Black.copy(alpha = 0.42f)))
                            .cornerRadius(corner)
                            .padding(14.dp),
                        contentAlignment = Alignment.BottomStart,
                    ) {
                        Column(modifier = GlanceModifier.fillMaxWidth()) {
                            Text(
                                text = title,
                                maxLines = 1,
                                style = TextStyle(color = ColorProvider(Color.White), fontSize = 16.sp, fontWeight = FontWeight.Bold),
                            )
                            if (config.showSubtitle) {
                                Text(
                                    text = artist,
                                    maxLines = 1,
                                    style = TextStyle(color = ColorProvider(Color(0xFFE0E0E0)), fontSize = 12.sp),
                                )
                            }
                            Spacer(GlanceModifier.height(8.dp))
                            TransportBar(
                                palette.copy(
                                    primary = ColorProvider(Color.White),
                                    onPrimary = ColorProvider(Color.Black),
                                    secondary = ColorProvider(Color.Black.copy(alpha = 0.45f)),
                                    onSecondary = ColorProvider(Color.White),
                                ),
                                isPlaying,
                                btnCorner,
                                prevAction,
                                playPauseAction,
                                nextAction,
                                widePlay = false,
                            )
                        }
                    }
                }
            }

            StudioWidgetStyle.POLAROID -> {
                Column(
                    modifier = GlanceModifier
                        .fillMaxSize()
                        .background(ColorProvider(Color(0xFFFAF8F4)))
                        .cornerRadius(corner)
                        .padding(10.dp)
                        .clickable(openApp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    AlbumArtImage(
                        modifier = GlanceModifier.fillMaxWidth().defaultWeight(),
                        bitmapData = playerInfo.albumArtBitmapData,
                        albumArtUri = playerInfo.albumArtUri,
                        size = 160.dp,
                        context = context,
                        cornerRadius = (config.shape.artRadiusDp - 4).coerceAtLeast(6).dp,
                    )
                    Spacer(GlanceModifier.height(8.dp))
                    Text(
                        text = title,
                        maxLines = 1,
                        style = TextStyle(color = ColorProvider(Color(0xFF1C1B1F)), fontSize = 14.sp, fontWeight = FontWeight.Bold),
                    )
                    if (config.showSubtitle) {
                        Text(
                            text = artist,
                            maxLines = 1,
                            style = TextStyle(color = ColorProvider(Color(0xFF5D5964)), fontSize = 11.sp),
                        )
                    }
                    Spacer(GlanceModifier.height(6.dp))
                    TransportBar(
                        palette.copy(
                            primary = ColorProvider(Color(0xFF1C1B1F)),
                            onPrimary = ColorProvider(Color.White),
                            secondary = ColorProvider(Color(0xFFE5E1DA)),
                            onSecondary = ColorProvider(Color(0xFF1C1B1F)),
                        ),
                        isPlaying,
                        btnCorner,
                        prevAction,
                        playPauseAction,
                        nextAction,
                        widePlay = false,
                    )
                }
            }

            StudioWidgetStyle.GIANT_PLAY -> {
                Row(
                    modifier = rootModifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = GlanceModifier.defaultWeight()) {
                        AlbumArtImage(
                            modifier = GlanceModifier.size(54.dp),
                            bitmapData = playerInfo.albumArtBitmapData,
                            albumArtUri = playerInfo.albumArtUri,
                            size = 54.dp,
                            context = context,
                            cornerRadius = artCorner,
                        )
                        Spacer(GlanceModifier.height(8.dp))
                        Text(
                            text = title,
                            maxLines = 1,
                            style = TextStyle(color = palette.onSurface, fontSize = 15.sp, fontWeight = FontWeight.Bold),
                        )
                        if (config.showSubtitle) {
                            Text(
                                text = artist,
                                maxLines = 1,
                                style = TextStyle(color = palette.subtitle, fontSize = 12.sp),
                            )
                        }
                    }
                    Spacer(GlanceModifier.width(12.dp))
                    Box(
                        modifier = GlanceModifier
                            .size(68.dp)
                            .background(palette.primary)
                            .cornerRadius(btnCorner)
                            .clickable(playPauseAction),
                        contentAlignment = Alignment.Center,
                    ) {
                        Image(
                            provider = ImageProvider(
                                if (isPlaying) R.drawable.rounded_pause_filled_24 else R.drawable.rounded_play_arrow_filled_24
                            ),
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            colorFilter = ColorFilter.tint(palette.onPrimary),
                            modifier = GlanceModifier.size(30.dp),
                        )
                    }
                }
            }
        }
    }

    @Composable
    private fun WaveformBars(palette: Palette, barCount: Int, heightDp: Int) {
        val pattern = listOf(0.45f, 0.85f, 0.6f, 1f, 0.5f, 0.9f, 0.65f, 0.4f, 0.8f, 0.55f)
        Row(
            modifier = GlanceModifier
                .background(palette.secondary)
                .cornerRadius(12.dp)
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            repeat(barCount) { index ->
                val active = index < barCount / 2
                val frac = pattern[index % pattern.size]
                Box(
                    modifier = GlanceModifier
                        .width(3.dp)
                        .height(maxOf(5f, heightDp * frac).dp)
                        .background(if (active) palette.primary else palette.subtitle)
                        .cornerRadius(2.dp)
                ) {}
                if (index < barCount - 1) Spacer(GlanceModifier.width(3.dp))
            }
        }
    }

    @Composable
    private fun TransportBar(
        palette: Palette,
        isPlaying: Boolean,
        corner: androidx.compose.ui.unit.Dp,
        prevAction: androidx.glance.action.Action,
        playPauseAction: androidx.glance.action.Action,
        nextAction: androidx.glance.action.Action,
        widePlay: Boolean,
    ) {
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CircleIconButton(
                iconRes = R.drawable.rounded_skip_previous_filled_24,
                bg = palette.secondary,
                tint = palette.onSecondary,
                radius = corner,
                onClick = prevAction,
            )
            Spacer(GlanceModifier.width(8.dp))
            Box(
                modifier = GlanceModifier
                    .defaultWeight()
                    .height(if (widePlay) 44.dp else 40.dp)
                    .background(palette.primary)
                    .cornerRadius(corner)
                    .clickable(playPauseAction),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    provider = ImageProvider(
                        if (isPlaying) R.drawable.rounded_pause_filled_24 else R.drawable.rounded_play_arrow_filled_24
                    ),
                    contentDescription = if (isPlaying) "Pause" else "Play",
                    colorFilter = ColorFilter.tint(palette.onPrimary),
                    modifier = GlanceModifier.size(22.dp),
                )
            }
            Spacer(GlanceModifier.width(8.dp))
            CircleIconButton(
                iconRes = R.drawable.rounded_skip_next_filled_24,
                bg = palette.secondary,
                tint = palette.onSecondary,
                radius = corner,
                onClick = nextAction,
            )
        }
    }

    @Composable
    private fun CircleIconButton(
        iconRes: Int,
        bg: ColorProvider,
        tint: ColorProvider,
        radius: androidx.compose.ui.unit.Dp,
        onClick: androidx.glance.action.Action,
    ) {
        Box(
            modifier = GlanceModifier
                .size(40.dp)
                .background(bg)
                .cornerRadius(radius)
                .clickable(onClick),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                provider = ImageProvider(iconRes),
                contentDescription = null,
                colorFilter = ColorFilter.tint(tint),
                modifier = GlanceModifier.size(20.dp),
            )
        }
    }
}
