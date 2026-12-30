package com.unshoo.pixelmusic.presentation.screens

import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.unshoo.pixelmusic.R
import com.unshoo.pixelmusic.data.model.Song
import com.unshoo.pixelmusic.data.preferences.AppThemeMode
import com.unshoo.pixelmusic.data.preferences.ThemePreference
import com.unshoo.pixelmusic.presentation.components.SmartImage
import com.unshoo.pixelmusic.presentation.components.SmartImageCardTargetSize
import com.unshoo.pixelmusic.presentation.viewmodel.ColorSchemePair
import com.unshoo.pixelmusic.presentation.viewmodel.PlayerViewModel
import com.unshoo.pixelmusic.ui.glancewidget.MusicWidget
import com.unshoo.pixelmusic.ui.glancewidget.OUTPUT_DEVICE_BLUETOOTH
import com.unshoo.pixelmusic.ui.glancewidget.OUTPUT_DEVICE_HEADPHONES
import com.unshoo.pixelmusic.ui.glancewidget.WidgetColorMode
import com.unshoo.pixelmusic.ui.glancewidget.WidgetDesignConfig
import com.unshoo.pixelmusic.ui.glancewidget.WidgetResolvedPalette
import com.unshoo.pixelmusic.ui.glancewidget.resolveActiveOutputDevice
import com.unshoo.pixelmusic.ui.glancewidget.resolveComposeWidgetPalette
import com.unshoo.pixelmusic.ui.theme.GoogleSansRounded
import com.unshoo.pixelmusic.ui.theme.getStaticColorScheme
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

internal val ScallopedFlowerShape = GenericShape { size, _ ->
    val cx = size.width / 2f
    val cy = size.height / 2f
    val baseR = min(size.width, size.height) * 0.47f
    for (i in 0..180) {
        val a = i * 2.0 * PI / 180.0
        val r = baseR * (1.0 - 0.045 * cos(12.0 * a)).toFloat()
        val x = cx + r * cos(a).toFloat()
        val y = cy + r * sin(a).toFloat()
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

private val Lobe9Shape = GenericShape { size, _ ->
    val cx = size.width / 2f
    val cy = size.height / 2f
    val baseR = min(size.width, size.height) * 0.468f
    for (i in 0..180) {
        val a = i * 2.0 * PI / 180.0
        val r = baseR * (1.0 - 0.052 * cos(9.0 * a)).toFloat()
        val x = cx + r * cos(a).toFloat()
        val y = cy + r * sin(a).toFloat()
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

private val Lobe7Shape = GenericShape { size, _ ->
    val cx = size.width / 2f
    val cy = size.height / 2f
    val baseR = min(size.width, size.height) * 0.464f
    for (i in 0..180) {
        val a = i * 2.0 * PI / 180.0
        val r = baseR * (1.0 - 0.058 * cos(7.0 * a)).toFloat()
        val x = cx + r * cos(a).toFloat()
        val y = cy + r * sin(a).toFloat()
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

internal data class WidgetPreviewThemeState(
    val isDark: Boolean,
    val artworkPair: ColorSchemePair?,
    val appThemePair: ColorSchemePair,
    val dynamicPair: ColorSchemePair?,
)

@Composable
internal fun rememberWidgetPreviewThemeState(playerViewModel: PlayerViewModel): WidgetPreviewThemeState {
    val context = LocalContext.current
    val systemDark = isSystemInDarkTheme()
    val appThemeMode by playerViewModel.appThemeMode.collectAsStateWithLifecycle()
    val playerTheme by playerViewModel.playerThemePreference.collectAsStateWithLifecycle()
    val colorPalette by playerViewModel.colorPalette.collectAsStateWithLifecycle()
    val artworkPair by playerViewModel.activePlayerColorSchemePair.collectAsStateWithLifecycle()

    val isDark = when (appThemeMode) {
        AppThemeMode.DARK -> true
        AppThemeMode.LIGHT -> false
        else -> systemDark
    }
    val dynamicPair = remember(context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ColorSchemePair(
                light = dynamicLightColorScheme(context),
                dark = dynamicDarkColorScheme(context),
            )
        } else null
    }
    val appThemePair = remember(playerTheme, colorPalette, dynamicPair) {
        val useDynamic = dynamicPair != null && (
            playerTheme == ThemePreference.DYNAMIC ||
                (playerTheme == ThemePreference.GLOBAL && colorPalette == "DYNAMIC")
            )
        if (useDynamic) dynamicPair!!
        else ColorSchemePair(
            light = getStaticColorScheme(colorPalette, darkTheme = false),
            dark = getStaticColorScheme(colorPalette, darkTheme = true),
        )
    }
    val effectiveArtworkPair = artworkPair ?: ColorSchemePair(
        light = MaterialTheme.colorScheme,
        dark = MaterialTheme.colorScheme,
    )
    return WidgetPreviewThemeState(
        isDark = isDark,
        artworkPair = if (artworkPair != null) effectiveArtworkPair else null,
        appThemePair = appThemePair,
        dynamicPair = dynamicPair,
    )
}

@Composable
internal fun resolvePreviewPalette(
    config: WidgetDesignConfig,
    design: MusicWidget,
    hasSong: Boolean,
    themeState: WidgetPreviewThemeState,
): WidgetResolvedPalette {
    val forceDarkOverlay = hasSong && (design == MusicWidget.Deck || design == MusicWidget.Poster || design == MusicWidget.Ribbon)
    return remember(config.colorMode, hasSong, themeState, forceDarkOverlay) {
        resolveComposeWidgetPalette(
            mode = config.colorMode,
            hasSong = hasSong,
            isDark = themeState.isDark,
            artworkPair = themeState.artworkPair,
            appThemePair = themeState.appThemePair,
            dynamicPair = themeState.dynamicPair,
            forceDarkOverlay = forceDarkOverlay,
        )
    }
}

@Composable
internal fun WidgetDesignPreview(
    design: MusicWidget,
    config: WidgetDesignConfig,
    song: Song?,
    isPlaying: Boolean,
    isFavorite: Boolean,
    repeatMode: Int,
    progressFraction: Float,
    themeState: WidgetPreviewThemeState,
    modifier: Modifier = Modifier,
    onPlayClick: (() -> Unit)? = null,
    onPrevClick: (() -> Unit)? = null,
    onNextClick: (() -> Unit)? = null,
    onHeartClick: (() -> Unit)? = null,
    onRepeatClick: (() -> Unit)? = null,
) {
    val hasSong = song != null
    val raw = resolvePreviewPalette(config, design, hasSong, themeState)
    val animSpec = spring<Color>(stiffness = Spring.StiffnessMediumLow)
    val dpSpec = spring<Dp>(stiffness = Spring.StiffnessMediumLow)
    val animProgress by animateFloatAsState(
        targetValue = progressFraction.coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessLow),
        label = "deckProg",
    )
    val spinAngle = if (isPlaying && (design == MusicWidget.Bloom || design == MusicWidget.Petal || design == MusicWidget.Deck || design == MusicWidget.Vinyl || design == MusicWidget.Disc)) {
        val infinite = rememberInfiniteTransition(label = "cookieSpin")
        infinite.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(12_000, easing = LinearEasing), RepeatMode.Restart),
            label = "flowerAngle",
        ).value
    } else 0f

    val cardBg by animateColorAsState(Color(raw.cardBg), animSpec, label = "cardBg")
    val capsuleBg by animateColorAsState(Color(raw.capsuleBg), animSpec, label = "capsuleBg")
    val badgeBg by animateColorAsState(Color(raw.badgeBg).copy(alpha = raw.badgeAlpha / 255f), animSpec, label = "badgeBg")
    val glassBg by animateColorAsState(Color(raw.glassBg).copy(alpha = raw.glassAlpha / 255f), animSpec, label = "glassBg")
    val shadeColor by animateColorAsState(Color(raw.shadeColor), animSpec, label = "shade")
    val titleColor by animateColorAsState(Color(raw.title), animSpec, label = "title")
    val artistColor by animateColorAsState(Color(raw.artist), animSpec, label = "artist")
    val playBg by animateColorAsState(Color(raw.playBg), animSpec, label = "playBg")
    val onPlay by animateColorAsState(Color(raw.onPlay), animSpec, label = "onPlay")
    val prevBg by animateColorAsState(Color(raw.prevBg), animSpec, label = "prevBg")
    val onPrev by animateColorAsState(Color(raw.onPrev), animSpec, label = "onPrev")
    val nextBg by animateColorAsState(Color(raw.nextBg), animSpec, label = "nextBg")
    val onNext by animateColorAsState(Color(raw.onNext), animSpec, label = "onNext")
    val heartBg by animateColorAsState(Color(raw.heartBg), animSpec, label = "heartBg")
    val onHeart by animateColorAsState(Color(raw.onHeart), animSpec, label = "onHeart")
    val circleBg by animateColorAsState(Color(raw.circleBg), animSpec, label = "circleBg")
    val onCircle by animateColorAsState(Color(raw.onCircle), animSpec, label = "onCircle")
    val progressFill by animateColorAsState(Color(raw.progressFill), animSpec, label = "progFill")
    val progressTrack by animateColorAsState(Color(raw.progressTrack), animSpec, label = "progTrack")
    val deviceTint by animateColorAsState(Color(raw.deviceTint), animSpec, label = "deviceTint")

    val cardR by animateDpAsState(config.shape.containerRadiusDp.dp, dpSpec, label = "cardR")
    val artR by animateDpAsState(config.shape.artRadiusDp.dp, dpSpec, label = "artR")
    val btnR by animateDpAsState(config.shape.buttonRadiusDp.dp, dpSpec, label = "btnR")
    val capR by animateDpAsState(config.shape.outerCapRadiusDp.dp, dpSpec, label = "capR")
    val playPillR by animateDpAsState(if (isPlaying) 36.dp else config.shape.buttonRadiusDp.dp, dpSpec, label = "playPillR")

    val titleText = song?.title?.takeIf { it.isNotBlank() } ?: stringResource(R.string.app_name)
    val artistText = song?.displayArtist?.takeIf { it.isNotBlank() } ?: stringResource(R.string.widget_tap_to_play)
    val playIcon = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow
    val heartIcon = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder
    val repeatIcon = if (repeatMode == 1) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat
    val artUri = song?.albumArtUriString

    when (design) {
        MusicWidget.Bloom -> {
            val haloAlpha by animateFloatAsState(
                targetValue = if (isPlaying && hasSong) 1f else 0f,
                animationSpec = tween(durationMillis = 380, easing = FastOutSlowInEasing),
                label = "bloomHaloAlpha",
            )
            Box(
                modifier = modifier.aspectRatio(1f),
                contentAlignment = Alignment.Center,
            ) {
                if (haloAlpha > 0.01f) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize(0.99f)
                            .graphicsLayer { rotationZ = spinAngle * 0.86f; alpha = haloAlpha }
                            .clip(Lobe9Shape)
                            .background(playBg.copy(alpha = 0.50f)),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize(0.985f)
                            .graphicsLayer { rotationZ = -spinAngle * 0.63f; alpha = haloAlpha }
                            .clip(Lobe7Shape)
                            .background(circleBg.copy(alpha = 0.43f)),
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize(0.91f)
                        .clip(ScallopedFlowerShape)
                        .background(prevBg),
                    contentAlignment = Alignment.Center,
                ) {
                    if (artUri != null) {
                        Crossfade(targetState = artUri, animationSpec = tween(320), label = "widgetArtFade") { uri ->
                            SmartImage(
                                model = uri,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                targetSize = SmartImageCardTargetSize,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    } else {
                        Icon(
                            painter = painterResource(R.drawable.pm_logo),
                            contentDescription = null,
                            tint = onPrev,
                            modifier = Modifier.fillMaxSize(0.45f),
                        )
                    }
                }
                Row(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .clip(CircleShape)
                        .background(badgeBg)
                        .padding(5.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BouncyWidgetButton(
                        onClick = onHeartClick,
                        modifier = Modifier.size(32.dp).clip(CircleShape).background(circleBg),
                    ) {
                        AnimatedWidgetIcon(isFavorite, heartIcon, onCircle, Modifier.size(18.dp))
                    }
                    BouncyWidgetButton(
                        onClick = onNextClick,
                        modifier = Modifier.size(32.dp).clip(CircleShape).background(circleBg),
                    ) {
                        Icon(Icons.Rounded.SkipNext, null, tint = onCircle, modifier = Modifier.size(18.dp))
                    }
                }
                BouncyWidgetButton(
                    onClick = onPlayClick,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .size(50.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { rotationZ = spinAngle }
                            .clip(ScallopedFlowerShape)
                            .background(playBg),
                    )
                    AnimatedWidgetIcon(isPlaying, playIcon, onPlay, Modifier.size(28.dp))
                }
            }
        }

        MusicWidget.Petal -> {
            Box(
                modifier = modifier.aspectRatio(1f),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize(0.94f)
                        .graphicsLayer { rotationZ = -spinAngle * 0.67f }
                        .clip(ScallopedFlowerShape)
                        .background(cardBg),
                )
                BouncyWidgetButton(
                    onClick = onPlayClick,
                    modifier = Modifier.fillMaxSize(0.79f),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { rotationZ = spinAngle }
                            .clip(ScallopedFlowerShape)
                            .background(playBg),
                    )
                    AnimatedWidgetIcon(isPlaying, playIcon, onPlay, Modifier.size(28.dp))
                }
            }
        }

        MusicWidget.Mini -> {
            Column(
                modifier = modifier
                    .clip(RoundedCornerShape(cardR))
                    .background(cardBg)
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                BouncyWidgetButton(
                    onClick = onPlayClick,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(
                            if (isPlaying) RoundedCornerShape(playPillR)
                            else RoundedCornerShape(topStart = capR, topEnd = capR, bottomStart = btnR, bottomEnd = btnR),
                        )
                        .background(playBg),
                ) {
                    AnimatedWidgetIcon(isPlaying, playIcon, onPlay, Modifier.size(22.dp))
                }
                Row(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    BouncyWidgetButton(
                        onClick = onPrevClick,
                        modifier = Modifier
                            .weight(1f).fillMaxHeight()
                            .clip(RoundedCornerShape(topStart = btnR, topEnd = btnR, bottomStart = capR, bottomEnd = btnR))
                            .background(prevBg),
                    ) {
                        Icon(Icons.Rounded.SkipPrevious, null, tint = onPrev, modifier = Modifier.size(20.dp))
                    }
                    BouncyWidgetButton(
                        onClick = onHeartClick,
                        modifier = Modifier
                            .weight(1f).fillMaxHeight()
                            .clip(RoundedCornerShape(btnR))
                            .background(heartBg),
                    ) {
                        AnimatedWidgetIcon(isFavorite, heartIcon, onHeart, Modifier.size(18.dp))
                    }
                    BouncyWidgetButton(
                        onClick = onNextClick,
                        modifier = Modifier
                            .weight(1f).fillMaxHeight()
                            .clip(RoundedCornerShape(topStart = btnR, topEnd = btnR, bottomStart = btnR, bottomEnd = capR))
                            .background(nextBg),
                    ) {
                        Icon(Icons.Rounded.SkipNext, null, tint = onNext, modifier = Modifier.size(20.dp))
                    }
                }
            }
        }

        MusicWidget.Controls -> {
            Row(
                modifier = modifier
                    .clip(RoundedCornerShape(cardR))
                    .background(capsuleBg)
                    .padding(10.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                BouncyWidgetButton(
                    onClick = onPrevClick,
                    modifier = Modifier
                        .weight(1f).fillMaxHeight()
                        .clip(RoundedCornerShape(topStart = capR + 4.dp, bottomStart = capR + 4.dp, topEnd = btnR, bottomEnd = btnR))
                        .background(prevBg),
                ) {
                    Icon(Icons.Rounded.SkipPrevious, null, tint = onPrev, modifier = Modifier.size(22.dp))
                }
                BouncyWidgetButton(
                    onClick = onPlayClick,
                    modifier = Modifier
                        .weight(1.55f).fillMaxHeight()
                        .clip(RoundedCornerShape(playPillR))
                        .background(playBg),
                ) {
                    AnimatedWidgetIcon(isPlaying, playIcon, onPlay, Modifier.size(28.dp))
                }
                BouncyWidgetButton(
                    onClick = onNextClick,
                    modifier = Modifier
                        .weight(1f).fillMaxHeight()
                        .clip(RoundedCornerShape(btnR))
                        .background(nextBg),
                ) {
                    Icon(Icons.Rounded.SkipNext, null, tint = onNext, modifier = Modifier.size(22.dp))
                }
                BouncyWidgetButton(
                    onClick = onHeartClick,
                    modifier = Modifier
                        .weight(1f).fillMaxHeight()
                        .clip(RoundedCornerShape(topStart = btnR, bottomStart = btnR, topEnd = capR + 4.dp, bottomEnd = capR + 4.dp))
                        .background(heartBg),
                ) {
                    AnimatedWidgetIcon(isFavorite, heartIcon, onHeart, Modifier.size(20.dp))
                }
            }
        }

        MusicWidget.Ribbon -> {
            Box(
                modifier = modifier
                    .clip(RoundedCornerShape(cardR))
                    .background(cardBg),
            ) {
                if (artUri != null) {
                    SmartImage(
                        model = artUri,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        targetSize = SmartImageCardTargetSize,
                        modifier = Modifier.fillMaxSize().blur(18.dp),
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(glassBg.copy(alpha = if (artUri != null) 0.54f else 1f)),
                )
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(artR.coerceAtMost(24.dp)))
                            .background(prevBg),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (artUri != null) {
                            SmartImage(
                                model = artUri,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                targetSize = SmartImageCardTargetSize,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Icon(Icons.Rounded.MusicNote, null, tint = onPrev, modifier = Modifier.size(22.dp))
                        }
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 10.dp),
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            text = titleText,
                            fontFamily = GoogleSansRounded,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = titleColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (config.showArtist) {
                            Text(
                                text = artistText,
                                fontFamily = GoogleSansRounded,
                                fontSize = 12.sp,
                                color = artistColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Column(
                        modifier = Modifier.width(44.dp).fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        BouncyWidgetButton(
                            onClick = onHeartClick,
                            modifier = Modifier
                                .fillMaxWidth().weight(1f)
                                .clip(RoundedCornerShape(btnR))
                                .background(heartBg),
                        ) {
                            AnimatedWidgetIcon(isFavorite, heartIcon, onHeart, Modifier.size(16.dp))
                        }
                        BouncyWidgetButton(
                            onClick = onNextClick,
                            modifier = Modifier
                                .fillMaxWidth().weight(1f)
                                .clip(RoundedCornerShape(btnR))
                                .background(nextBg),
                        ) {
                            Icon(Icons.Rounded.SkipNext, null, tint = onNext, modifier = Modifier.size(18.dp))
                        }
                    }
                    Spacer(Modifier.width(4.dp))
                    BouncyWidgetButton(
                        onClick = onPlayClick,
                        modifier = Modifier
                            .width(48.dp).fillMaxHeight()
                            .clip(
                                if (isPlaying) RoundedCornerShape(playPillR)
                                else RoundedCornerShape(topStart = btnR, bottomStart = btnR, topEnd = capR, bottomEnd = capR),
                            )
                            .background(playBg),
                    ) {
                        AnimatedWidgetIcon(isPlaying, playIcon, onPlay, Modifier.size(22.dp))
                    }
                }
            }
        }

        MusicWidget.Deck -> {
            Box(
                modifier = modifier
                    .clip(RoundedCornerShape(cardR))
                    .background(cardBg),
            ) {
                if (artUri != null) {
                    SmartImage(
                        model = artUri,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        targetSize = SmartImageCardTargetSize,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0f to shadeColor.copy(alpha = if (artUri != null) 0.16f else 1f),
                                0.55f to shadeColor.copy(alpha = if (artUri != null) 0.48f else 1f),
                                1f to shadeColor.copy(alpha = if (artUri != null) 0.92f else 1f),
                            ),
                        ),
                )
                Column(
                    modifier = Modifier.fillMaxSize().padding(12.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (config.showBranding) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Box(
                                    modifier = Modifier.size(24.dp).clip(CircleShape).background(badgeBg),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.pm_logo),
                                        contentDescription = null,
                                        tint = deviceTint,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                                Text(
                                    text = stringResource(R.string.app_name),
                                    fontFamily = GoogleSansRounded,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    color = titleColor,
                                    maxLines = 1,
                                )
                            }
                        } else {
                            Spacer(Modifier.weight(1f))
                        }
                        if (config.showDeviceBadge) {
                            val context = LocalContext.current
                            val (devName, devType) = remember(song?.id) { resolveActiveOutputDevice(context) }
                            val devIcon = when (devType) {
                                OUTPUT_DEVICE_BLUETOOTH -> Icons.Rounded.Bluetooth
                                OUTPUT_DEVICE_HEADPHONES -> Icons.Rounded.Headphones
                                else -> Icons.Rounded.Smartphone
                            }
                            Row(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(badgeBg)
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(devIcon, null, tint = deviceTint, modifier = Modifier.size(13.dp))
                                Text(
                                    text = devName,
                                    fontFamily = GoogleSansRounded,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp,
                                    color = titleColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                            Text(
                                text = titleText,
                                fontFamily = GoogleSansRounded,
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                                color = titleColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (config.showArtist) {
                                Text(
                                    text = artistText,
                                    fontFamily = GoogleSansRounded,
                                    fontSize = 12.sp,
                                    color = artistColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        BouncyWidgetButton(
                            onClick = onPlayClick,
                            modifier = Modifier.size(46.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer { rotationZ = spinAngle }
                                    .clip(ScallopedFlowerShape)
                                    .background(playBg),
                            )
                            AnimatedWidgetIcon(isPlaying, playIcon, onPlay, Modifier.size(22.dp))
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth().height(38.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f).fillMaxHeight()
                                .clip(CircleShape)
                                .background(capsuleBg.copy(alpha = 0.9f))
                                .padding(4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            BouncyWidgetButton(
                                onClick = onPrevClick,
                                modifier = Modifier.size(30.dp).clip(CircleShape).background(playBg),
                            ) {
                                Icon(Icons.Rounded.SkipPrevious, null, tint = onPlay, modifier = Modifier.size(16.dp))
                            }
                            DeckSeekerPreview(
                                progress = animProgress,
                                knobAngle = spinAngle * 1.33f,
                                trackColor = progressTrack,
                                fillColor = progressFill,
                                cutoutColor = capsuleBg,
                                modifier = Modifier.weight(1f).height(24.dp),
                            )
                            BouncyWidgetButton(
                                onClick = onNextClick,
                                modifier = Modifier.size(30.dp).clip(CircleShape).background(circleBg),
                            ) {
                                Icon(Icons.Rounded.SkipNext, null, tint = onCircle, modifier = Modifier.size(16.dp))
                            }
                        }
                        BouncyWidgetButton(
                            onClick = onHeartClick,
                            modifier = Modifier.size(36.dp).clip(CircleShape).background(playBg),
                        ) {
                            AnimatedWidgetIcon(isFavorite, heartIcon, onPlay, Modifier.size(18.dp))
                        }
                        BouncyWidgetButton(
                            onClick = onRepeatClick,
                            modifier = Modifier.size(36.dp).clip(CircleShape).background(playBg),
                        ) {
                            AnimatedWidgetIcon(
                                state = repeatMode,
                                icon = repeatIcon,
                                tint = onPlay,
                                modifier = Modifier.size(18.dp).alpha(if (repeatMode == 0) 0.5f else 1f),
                            )
                        }
                    }
                }
            }
        }

        MusicWidget.Poster -> {
            Box(
                modifier = modifier
                    .clip(RoundedCornerShape(cardR))
                    .background(cardBg),
            ) {
                if (artUri != null) {
                    SmartImage(
                        model = artUri,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        targetSize = SmartImageCardTargetSize,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0f to shadeColor.copy(alpha = if (artUri != null) 0.16f else 1f),
                                0.55f to shadeColor.copy(alpha = if (artUri != null) 0.48f else 1f),
                                1f to shadeColor.copy(alpha = if (artUri != null) 0.92f else 1f),
                            ),
                        ),
                )
                Column(
                    modifier = Modifier.fillMaxSize().padding(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (config.showBranding) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Box(
                                    modifier = Modifier.size(24.dp).clip(CircleShape).background(badgeBg),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.pm_logo),
                                        contentDescription = null,
                                        tint = deviceTint,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                                Text(
                                    text = stringResource(R.string.app_name),
                                    fontFamily = GoogleSansRounded,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    color = titleColor,
                                    maxLines = 1,
                                )
                            }
                        } else {
                            Spacer(Modifier.weight(1f))
                        }
                        if (config.showDeviceBadge) {
                            val context = LocalContext.current
                            val (_, posterDevType) = remember(song?.id) { resolveActiveOutputDevice(context) }
                            val posterDevIcon = when (posterDevType) {
                                OUTPUT_DEVICE_BLUETOOTH -> Icons.Rounded.Bluetooth
                                OUTPUT_DEVICE_HEADPHONES -> Icons.Rounded.Headphones
                                else -> Icons.Rounded.Smartphone
                            }
                            Box(
                                modifier = Modifier.size(26.dp).clip(CircleShape).background(badgeBg),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(posterDevIcon, null, tint = deviceTint, modifier = Modifier.size(14.dp))
                            }
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f).fillMaxWidth().padding(bottom = 10.dp),
                        verticalArrangement = Arrangement.Bottom,
                    ) {
                        Text(
                            text = titleText,
                            fontFamily = GoogleSansRounded,
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp,
                            color = titleColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (config.showArtist) {
                            Text(
                                text = artistText,
                                fontFamily = GoogleSansRounded,
                                fontSize = 12.sp,
                                color = artistColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    CapsuleTransportRow(
                        capsuleBg = capsuleBg.copy(alpha = 0.92f),
                        prevBg = prevBg, onPrev = onPrev,
                        playBg = playBg, onPlay = onPlay, isPlaying = isPlaying, playIcon = playIcon,
                        nextBg = nextBg, onNext = onNext,
                        heartBg = heartBg, onHeart = onHeart, isFavorite = isFavorite, heartIcon = heartIcon,
                        btnRadius = btnR,
                        onPlayClick = onPlayClick,
                        onPrevClick = onPrevClick,
                        onNextClick = onNextClick,
                        onHeartClick = onHeartClick,
                        modifier = Modifier.fillMaxWidth().height(42.dp),
                    )
                }
            }
        }

        MusicWidget.Frame -> {
            Column(
                modifier = modifier
                    .clip(RoundedCornerShape(cardR))
                    .background(cardBg)
                    .padding(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(RoundedCornerShape(artR))
                        .background(prevBg),
                    contentAlignment = Alignment.Center,
                ) {
                    if (artUri != null) {
                        Crossfade(targetState = artUri, animationSpec = tween(320), label = "widgetArtFade") { uri ->
                            SmartImage(
                                model = uri,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                targetSize = SmartImageCardTargetSize,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    } else {
                        Icon(Icons.Rounded.MusicNote, null, tint = onPrev, modifier = Modifier.size(34.dp))
                    }
                }
                Text(
                    text = buildAnnotatedString {
                        withStyle(SpanStyle(color = titleColor, fontWeight = FontWeight.Bold)) {
                            append(titleText)
                        }
                        if (config.showArtist) {
                            withStyle(SpanStyle(color = artistColor, fontWeight = FontWeight.Normal)) {
                                append("  •  ")
                                append(artistText)
                            }
                        }
                    },
                    fontFamily = GoogleSansRounded,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp, horizontal = 6.dp),
                )
                CapsuleTransportRow(
                    capsuleBg = capsuleBg,
                    prevBg = prevBg, onPrev = onPrev,
                    playBg = playBg, onPlay = onPlay, isPlaying = isPlaying, playIcon = playIcon,
                    nextBg = nextBg, onNext = onNext,
                    heartBg = heartBg, onHeart = onHeart, isFavorite = isFavorite, heartIcon = heartIcon,
                    btnRadius = btnR,
                    onPlayClick = onPlayClick,
                    onPrevClick = onPrevClick,
                    onNextClick = onNextClick,
                    onHeartClick = onHeartClick,
                    modifier = Modifier.fillMaxWidth().height(38.dp),
                )
            }
        }

        MusicWidget.Tile -> {
            Column(
                modifier = modifier
                    .clip(RoundedCornerShape(cardR))
                    .background(cardBg)
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1.5f)
                        .clip(RoundedCornerShape(artR))
                        .background(prevBg),
                    contentAlignment = Alignment.Center,
                ) {
                    if (artUri != null) {
                        Crossfade(targetState = artUri, animationSpec = tween(320), label = "tileArtFade") { uri ->
                            SmartImage(
                                model = uri,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                targetSize = SmartImageCardTargetSize,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    } else {
                        Icon(Icons.Rounded.MusicNote, null, tint = onPrev, modifier = Modifier.size(30.dp))
                    }
                }
                Column(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    BouncyWidgetButton(
                        onClick = onPlayClick,
                        modifier = Modifier
                            .fillMaxWidth().weight(1f)
                            .clip(
                                if (isPlaying) RoundedCornerShape(playPillR)
                                else RoundedCornerShape(topStart = capR, topEnd = capR, bottomStart = btnR, bottomEnd = btnR),
                            )
                            .background(playBg),
                    ) {
                        AnimatedWidgetIcon(isPlaying, playIcon, onPlay, Modifier.size(22.dp))
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        BouncyWidgetButton(
                            onClick = onPrevClick,
                            modifier = Modifier
                                .weight(1f).fillMaxHeight()
                                .clip(RoundedCornerShape(topStart = btnR, topEnd = btnR, bottomStart = capR, bottomEnd = btnR))
                                .background(prevBg),
                        ) {
                            Icon(Icons.Rounded.SkipPrevious, null, tint = onPrev, modifier = Modifier.size(18.dp))
                        }
                        BouncyWidgetButton(
                            onClick = onHeartClick,
                            modifier = Modifier
                                .weight(1f).fillMaxHeight()
                                .clip(RoundedCornerShape(btnR))
                                .background(heartBg),
                        ) {
                            AnimatedWidgetIcon(isFavorite, heartIcon, onHeart, Modifier.size(16.dp))
                        }
                        BouncyWidgetButton(
                            onClick = onNextClick,
                            modifier = Modifier
                                .weight(1f).fillMaxHeight()
                                .clip(RoundedCornerShape(topStart = btnR, topEnd = btnR, bottomStart = btnR, bottomEnd = capR))
                                .background(nextBg),
                        ) {
                            Icon(Icons.Rounded.SkipNext, null, tint = onNext, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }

        MusicWidget.Carousel -> {
            val pillShape = if (config.shape == com.unshoo.pixelmusic.ui.glancewidget.WidgetShape.COMPACT ||
                config.shape == com.unshoo.pixelmusic.ui.glancewidget.WidgetShape.SOFT
            ) RoundedCornerShape(cardR) else CircleShape
            Column(
                modifier = modifier
                    .clip(pillShape)
                    .background(cardBg)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                if (config.showArtist) {
                    Text(
                        text = artistText,
                        fontFamily = GoogleSansRounded,
                        fontSize = 11.sp,
                        color = artistColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(6.dp))
                }
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    BouncyWidgetButton(
                        onClick = onPrevClick,
                        modifier = Modifier.size(56.dp).clip(CircleShape).background(prevBg),
                    ) {
                        Icon(Icons.Rounded.SkipPrevious, null, tint = onPrev, modifier = Modifier.size(24.dp))
                    }
                    Box(modifier = Modifier.size(78.dp)) {
                        BouncyWidgetButton(
                            onClick = onPlayClick,
                            modifier = Modifier.fillMaxSize().clip(CircleShape).background(playBg).padding(3.dp).clip(CircleShape),
                        ) {
                            if (artUri != null) {
                                Crossfade(targetState = artUri, animationSpec = tween(320), label = "carArtFade") { uri ->
                                    SmartImage(
                                        model = uri,
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        targetSize = SmartImageCardTargetSize,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                            } else {
                                Icon(Icons.Rounded.MusicNote, null, tint = onPlay, modifier = Modifier.size(30.dp))
                            }
                        }
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(playBg),
                            contentAlignment = Alignment.Center,
                        ) {
                            AnimatedWidgetIcon(isPlaying, playIcon, onPlay, Modifier.size(14.dp))
                        }
                    }
                    BouncyWidgetButton(
                        onClick = onNextClick,
                        modifier = Modifier.size(56.dp).clip(CircleShape).background(nextBg),
                    ) {
                        Icon(Icons.Rounded.SkipNext, null, tint = onNext, modifier = Modifier.size(24.dp))
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = titleText,
                    fontFamily = GoogleSansRounded,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = titleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        MusicWidget.Vinyl -> {
            Box(
                modifier = modifier
                    .clip(RoundedCornerShape(cardR))
                    .background(cardBg),
            ) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        modifier = Modifier.weight(1f).aspectRatio(1f),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer { rotationZ = spinAngle }
                                .clip(CircleShape)
                                .background(prevBg),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (artUri != null) {
                                Crossfade(targetState = artUri, animationSpec = tween(320), label = "vinylArtFade") { uri ->
                                    SmartImage(
                                        model = uri,
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        targetSize = SmartImageCardTargetSize,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                            } else {
                                Icon(Icons.Rounded.MusicNote, null, tint = onPrev, modifier = Modifier.size(32.dp))
                            }
                        }
                        Box(
                            modifier = Modifier.size(20.dp).clip(CircleShape).background(cardBg.copy(alpha = 0.9f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(playBg))
                        }
                    }
                    if (config.showArtist) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = artistText,
                            fontFamily = GoogleSansRounded,
                            fontSize = 11.sp,
                            color = artistColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        text = titleText,
                        fontFamily = GoogleSansRounded,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = titleColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 32.dp),
                    )
                    Text(
                        text = "1:17 / 2:45",
                        fontFamily = GoogleSansRounded,
                        fontSize = 10.sp,
                        color = artistColor,
                    )
                }
                BouncyWidgetButton(
                    onClick = onPlayClick,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp)
                        .size(44.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { rotationZ = spinAngle }
                            .clip(ScallopedFlowerShape)
                            .background(playBg),
                    )
                    AnimatedWidgetIcon(isPlaying, playIcon, onPlay, Modifier.size(22.dp))
                }
            }
        }

        MusicWidget.Disc -> {
            androidx.compose.foundation.layout.BoxWithConstraints(
                modifier = modifier.padding(vertical = 4.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                val discSize = maxHeight.coerceIn(64.dp, 84.dp)
                val cardStartPad = discSize * 0.48f
                val contentStartPad = discSize * 0.52f + 12.dp
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = cardStartPad)
                        .clip(RoundedCornerShape(cardR))
                        .background(cardBg)
                        .padding(start = contentStartPad, end = 12.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.Center,
                            ) {
                                Text(
                                    text = titleText,
                                    fontFamily = GoogleSansRounded,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    lineHeight = 16.sp,
                                    color = titleColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (config.showArtist) {
                                    Text(
                                        text = artistText,
                                        fontFamily = GoogleSansRounded,
                                        fontSize = 11.sp,
                                        lineHeight = 14.sp,
                                        color = artistColor,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            if (config.showDeviceBadge) {
                                val context = LocalContext.current
                                val (_, discDevType) = remember(song?.id) { resolveActiveOutputDevice(context) }
                                val discDevIcon = when (discDevType) {
                                    OUTPUT_DEVICE_BLUETOOTH -> Icons.Rounded.Bluetooth
                                    OUTPUT_DEVICE_HEADPHONES -> Icons.Rounded.Headphones
                                    else -> Icons.Rounded.Smartphone
                                }
                                Icon(discDevIcon, null, tint = deviceTint, modifier = Modifier.padding(start = 6.dp).size(16.dp))
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().height(28.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            BouncyWidgetButton(
                                onClick = onPrevClick,
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                            ) {
                                Icon(Icons.Rounded.SkipPrevious, null, tint = titleColor, modifier = Modifier.size(18.dp))
                            }
                            BouncyWidgetButton(
                                onClick = onPlayClick,
                                modifier = Modifier.weight(1.2f).fillMaxHeight().clip(RoundedCornerShape(playPillR)).background(playBg),
                            ) {
                                AnimatedWidgetIcon(isPlaying, playIcon, onPlay, Modifier.size(16.dp))
                            }
                            BouncyWidgetButton(
                                onClick = onNextClick,
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                            ) {
                                Icon(Icons.Rounded.SkipNext, null, tint = titleColor, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .size(discSize)
                        .clip(CircleShape)
                        .background(playBg)
                        .padding(2.dp)
                        .graphicsLayer { rotationZ = spinAngle }
                        .clip(CircleShape)
                        .background(prevBg),
                    contentAlignment = Alignment.Center,
                ) {
                    if (artUri != null) {
                        Crossfade(targetState = artUri, animationSpec = tween(320), label = "discArtFade") { uri ->
                            SmartImage(
                                model = uri,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                targetSize = SmartImageCardTargetSize,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    } else {
                        Icon(Icons.Rounded.MusicNote, null, tint = onPrev, modifier = Modifier.size(26.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun BouncyWidgetButton(
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.88f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "widgetBtnScale",
    )
    Box(
        modifier = modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .then(
                if (onClick != null) {
                    Modifier.clickable(interactionSource = interaction, indication = null, onClick = onClick)
                } else Modifier,
            ),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

@Composable
private fun <T> AnimatedWidgetIcon(
    state: T,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    AnimatedContent(
        targetState = state,
        transitionSpec = {
            (scaleIn(initialScale = 0.65f, animationSpec = spring(Spring.DampingRatioMediumBouncy)) + fadeIn(tween(120)))
                .togetherWith(scaleOut(targetScale = 0.65f, animationSpec = tween(100)) + fadeOut(tween(90)))
        },
        label = "widgetIconMorph",
    ) { _ ->
        Icon(icon, null, tint = tint, modifier = modifier)
    }
}

@Composable
private fun CapsuleTransportRow(
    capsuleBg: Color,
    prevBg: Color,
    onPrev: Color,
    playBg: Color,
    onPlay: Color,
    isPlaying: Boolean,
    playIcon: androidx.compose.ui.graphics.vector.ImageVector,
    nextBg: Color,
    onNext: Color,
    heartBg: Color,
    onHeart: Color,
    isFavorite: Boolean,
    heartIcon: androidx.compose.ui.graphics.vector.ImageVector,
    btnRadius: Dp,
    modifier: Modifier = Modifier,
    onPlayClick: (() -> Unit)? = null,
    onPrevClick: (() -> Unit)? = null,
    onNextClick: (() -> Unit)? = null,
    onHeartClick: (() -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(capsuleBg)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        BouncyWidgetButton(
            onClick = onPrevClick,
            modifier = Modifier
                .weight(1f).fillMaxHeight()
                .clip(RoundedCornerShape(topStart = 24.dp, bottomStart = 24.dp, topEnd = btnRadius, bottomEnd = btnRadius))
                .background(prevBg),
        ) {
            Icon(Icons.Rounded.SkipPrevious, null, tint = onPrev, modifier = Modifier.size(18.dp))
        }
        BouncyWidgetButton(
            onClick = onPlayClick,
            modifier = Modifier
                .weight(2.4f).fillMaxHeight()
                .clip(RoundedCornerShape(if (isPlaying) 36.dp else btnRadius))
                .background(playBg),
        ) {
            AnimatedWidgetIcon(isPlaying, playIcon, onPlay, Modifier.size(20.dp))
        }
        BouncyWidgetButton(
            onClick = onNextClick,
            modifier = Modifier
                .weight(1f).fillMaxHeight()
                .clip(RoundedCornerShape(btnRadius))
                .background(nextBg),
        ) {
            Icon(Icons.Rounded.SkipNext, null, tint = onNext, modifier = Modifier.size(18.dp))
        }
        BouncyWidgetButton(
            onClick = onHeartClick,
            modifier = Modifier
                .weight(1f).fillMaxHeight()
                .clip(RoundedCornerShape(topStart = btnRadius, bottomStart = btnRadius, topEnd = 24.dp, bottomEnd = 24.dp))
                .background(heartBg),
        ) {
            AnimatedWidgetIcon(isFavorite, heartIcon, onHeart, Modifier.size(16.dp))
        }
    }
}

@Composable
private fun DeckSeekerPreview(
    progress: Float,
    knobAngle: Float,
    trackColor: Color,
    fillColor: Color,
    cutoutColor: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val f = progress.coerceIn(0f, 1f)
        val cy = size.height / 2f
        val knobR = size.height * 0.44f
        val trackH = size.height * 0.40f
        val trackTop = cy - trackH / 2f
        val knobX = knobR + (size.width - 2f * knobR) * f

        drawRoundRect(
            color = trackColor.copy(alpha = 0.72f),
            topLeft = Offset(0f, trackTop),
            size = Size(size.width, trackH),
            cornerRadius = CornerRadius(trackH / 2f, trackH / 2f),
        )
        drawRoundRect(
            color = fillColor,
            topLeft = Offset(0f, trackTop),
            size = Size(knobX.coerceAtLeast(trackH), trackH),
            cornerRadius = CornerRadius(trackH / 2f, trackH / 2f),
        )

        fun buildFlower(cx: Float, radius: Float): Path = Path().apply {
            for (i in 0..120) {
                val a = i * 2.0 * PI / 120.0
                val r = radius * (1.0 - 0.045 * cos(12.0 * a)).toFloat()
                val x = cx + r * cos(a).toFloat()
                val y = cy + r * sin(a).toFloat()
                if (i == 0) moveTo(x, y) else lineTo(x, y)
            }
            close()
        }
        drawCircle(color = cutoutColor, radius = knobR, center = Offset(knobX, cy))
        rotate(degrees = knobAngle, pivot = Offset(knobX, cy)) {
            drawPath(buildFlower(knobX, knobR * 0.80f), color = fillColor, style = Fill)
        }
    }
}
