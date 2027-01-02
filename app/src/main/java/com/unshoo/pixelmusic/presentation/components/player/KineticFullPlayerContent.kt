package com.unshoo.pixelmusic.presentation.components.player

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.mutableIntStateOf
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LibraryAdd
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImagePainter
import com.unshoo.pixelmusic.R
import androidx.compose.ui.res.stringResource
import com.unshoo.pixelmusic.data.model.Song
import com.unshoo.pixelmusic.presentation.components.LocalMaterialTheme
import com.unshoo.pixelmusic.presentation.components.SmartImage
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * "Kinetic" Now Playing layout: header with the queue name, square cover art floating on a
 * scalloped "cookie" shape that turns while music plays, title/artists with a like button, the
 * shared progress bar, a pill play button between rounded rewind/forward buttons and a pill
 * toolbar (queue, lyrics, add to playlist, sleep timer). Everything is tinted by the album
 * colour scheme ([LocalMaterialTheme]).
 *
 * Only the visible layout lives here; sheets, dialogs and player state are owned by
 * [ExpressiveFullPlayerContent], which renders this when the Kinetic style is selected.
 */
internal class KineticPlayerActions(
    val onCollapse: () -> Unit,
    val onMore: () -> Unit,
    val onShowQueue: () -> Unit,
    val onLyrics: () -> Unit,
    val onFavoriteToggle: () -> Unit,
    val onAddToPlaylist: () -> Unit,
    val onSleepTimer: () -> Unit,
    val onSongInfo: () -> Unit,
    val onShuffleToggle: () -> Unit,
    val onRepeatToggle: () -> Unit,
    val isShuffleEnabledProvider: () -> Boolean,
    val repeatModeProvider: () -> Int,
    val onArtistClick: () -> Unit,
    val onPlayPause: () -> Unit,
    val onNext: () -> Unit,
    val onPrevious: () -> Unit
)

@Composable
internal fun KineticPlayerLayout(
    isLandscape: Boolean,
    paddingValues: PaddingValues,
    song: Song,
    artistsText: String,
    queueName: String,
    isPlayingProvider: () -> Boolean,
    isBufferingProvider: () -> Boolean,
    isFavoriteProvider: () -> Boolean,
    isSleepTimerActive: Boolean,
    progressSection: @Composable () -> Unit,
    actions: KineticPlayerActions,
    morphTracker: ArtworkMorphTracker? = null,
    expansionFractionProvider: (() -> Float)? = null,
    rootCoordsHolder: LayoutCoordsHolder? = null
) {
    val scheme = LocalMaterialTheme.current
    val isPlaying = isPlayingProvider()
    val isFavorite = isFavoriteProvider()
    val activeMorphTracker = if (!isLandscape) morphTracker else null
    val activeRootCoords = if (!isLandscape) rootCoordsHolder else null
    // No backdrop of its own: the player sheet's normal colour shows through, so the sheet edges
    // (visible while it expands/collapses) and the player are one colour with no extra tint.
    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                if (activeMorphTracker == null && expansionFractionProvider != null) {
                    alpha = ((expansionFractionProvider() - 0.08f) / 0.45f).coerceIn(0f, 1f)
                } else {
                    alpha = 1f
                }
            }
    ) {
        if (isLandscape) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(24.dp)
            ) {
                KineticArtwork(
                    song = song,
                    isPlaying = isPlaying,
                    modifier = Modifier
                        .fillMaxHeight()
                        .aspectRatio(1f)
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    KineticHeader(queueName = queueName, actions = actions)
                    KineticTitle(
                        song = song,
                        artistsText = artistsText,
                        isFavorite = isFavorite,
                        actions = actions,
                        compact = true
                    )
                    progressSection()
                    KineticTransport(
                        isPlaying = isPlaying,
                        isBufferingProvider = isBufferingProvider,
                        actions = actions,
                        height = 58.dp
                    )
                    KineticToolbar(
                        isSleepTimerActive = isSleepTimerActive,
                        actions = actions,
                        height = 50.dp,
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    )
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .padding(horizontal = 18.dp)
                    .padding(bottom = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier.graphicsLayer {
                        alpha = if (activeMorphTracker != null && expansionFractionProvider != null) {
                            activeMorphTracker.evaluate(expansionFractionProvider()).nonArtAlpha
                        } else {
                            1f
                        }
                    }
                ) {
                    KineticHeader(queueName = queueName, actions = actions)
                }
                // Takes the leftover height so short screens shrink the art, not the controls.
                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    val side = min(maxWidth.value, maxHeight.value).dp
                    KineticArtwork(
                        song = song,
                        isPlaying = isPlaying,
                        morphTracker = activeMorphTracker,
                        expansionFractionProvider = expansionFractionProvider,
                        rootCoordsHolder = activeRootCoords,
                        modifier = Modifier.size(side)
                    )
                }
                Spacer(Modifier.height(10.dp))
                KineticTitle(
                    song = song,
                    artistsText = artistsText,
                    isFavorite = isFavorite,
                    actions = actions,
                    compact = false,
                    morphTracker = activeMorphTracker,
                    expansionFractionProvider = expansionFractionProvider,
                    rootCoordsHolder = activeRootCoords
                )
                Spacer(Modifier.height(12.dp))
                progressSection()
                Spacer(Modifier.height(14.dp))
                KineticTransport(
                    isPlaying = isPlaying,
                    isBufferingProvider = isBufferingProvider,
                    actions = actions,
                    height = 76.dp,
                    morphTracker = activeMorphTracker,
                    expansionFractionProvider = expansionFractionProvider,
                    rootCoordsHolder = activeRootCoords
                )
                Spacer(Modifier.height(18.dp))
                Box(
                    modifier = Modifier.graphicsLayer {
                        alpha = if (activeMorphTracker != null && expansionFractionProvider != null) {
                            activeMorphTracker.evaluate(expansionFractionProvider()).nonArtAlpha
                        } else {
                            1f
                        }
                    }
                ) {
                    KineticToolbar(
                        isSleepTimerActive = isSleepTimerActive,
                        actions = actions,
                        height = 64.dp
                    )
                }
            }
        }
    }
}

@Composable
private fun KineticHeader(queueName: String, actions: KineticPlayerActions) {
    val scheme = LocalMaterialTheme.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        KineticIconButton(
            painter = R.drawable.rounded_keyboard_arrow_down_24,
            contentDescription = stringResource(R.string.ui_label_collapse_player),
            tint = scheme.primary,
            onClick = actions.onCollapse
        )
        Column(
            modifier = Modifier.weight(1f),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = stringResource(R.string.ui_label_now_playing),
                color = scheme.primary.copy(alpha = 0.85f),
                fontSize = 15.sp,
                maxLines = 1
            )
            if (queueName.isNotBlank()) {
                Text(
                    text = queueName,
                    color = scheme.primary,
                    fontSize = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.clickable(onClick = actions.onShowQueue)
                )
            }
        }
        KineticIconButton(
            painter = R.drawable.rounded_more_vert_24,
            contentDescription = stringResource(R.string.ui_label_more_options),
            tint = scheme.primary,
            // Opens the player's options sheet (play next, add to playlist, sleep timer, share).
            onClick = actions.onMore
        )
    }
}

@Composable
private fun KineticIconButton(
    painter: Int,
    contentDescription: String,
    tint: Color,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .playerActionClick(tint, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(painter),
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(28.dp)
        )
    }
}

/**
 * Cover art on a scalloped "cookie" shape. The shape turns while music plays and eases to a
 * stop when paused. Until the cover has loaded only the shape is shown (no placeholder box),
 * then the art scales in on top of it.
 */
@Composable
private fun KineticArtwork(
    song: Song,
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    morphTracker: ArtworkMorphTracker? = null,
    expansionFractionProvider: (() -> Float)? = null,
    rootCoordsHolder: LayoutCoordsHolder? = null
) {
    val scheme = LocalMaterialTheme.current
    val density = LocalDensity.current
    val miniArtSizePx = remember(density) { with(density) { MiniPlayerMorphMetrics.ArtSize.toPx() } }
    val miniArtLeftPx = remember(density) { with(density) { MiniPlayerMorphMetrics.ArtLeft.toPx() } }
    val miniArtTopPx = remember(density) { with(density) { MiniPlayerMorphMetrics.ArtTop.toPx() } }
    val artBounds = remember(morphTracker) { morphTracker?.artBounds ?: MorphElementBounds() }
    val performanceModeEnabled = com.unshoo.pixelmusic.ui.theme.LocalPerformanceModeEnabled.current
    val shapeColor = scheme.secondaryContainer
    val rotation = remember { Animatable(0f) }
    LaunchedEffect(isPlaying, performanceModeEnabled) {
        if (performanceModeEnabled) {
            rotation.stop()
        } else if (isPlaying) {
            while (true) {
                val start = rotation.value % 360f
                rotation.snapTo(start)
                rotation.animateTo(start + 360f, tween(durationMillis = 24_000, easing = LinearEasing))
            }
        } else {
            // Coast to a stop instead of freezing mid-turn.
            rotation.animateTo(
                rotation.value + 8f,
                spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessVeryLow)
            )
        }
    }
    // Same artwork model the mini player uses, so the two share one cached bitmap.
    val currentArt = com.unshoo.pixelmusic.utils.MediaItemBuilder.resolveArtworkUri(song.albumArtUriString, song.id, song.youtubeId)
    // Last cover that finished loading. On a song change it stays on screen until the new cover
    // has loaded, then the new one cross-fades in over it. Before, the old art vanished at once
    // and the empty shape showed for ~1s, which read as the player flashing/glitching.
    var settledArt by remember { mutableStateOf<String?>(null) }
    var artLoaded by remember(currentArt) { mutableStateOf(false) }
    var artFailed by remember(currentArt) { mutableStateOf(currentArt.isNullOrBlank()) }
    val firstReveal = settledArt == null
    val fadeIn = remember(currentArt) { Animatable(if (currentArt != null && currentArt == settledArt) 1f else 0f) }
    LaunchedEffect(currentArt, artLoaded, artFailed, performanceModeEnabled) {
        when {
            artLoaded -> {
                if (performanceModeEnabled) {
                    fadeIn.snapTo(1f)
                } else {
                    fadeIn.animateTo(
                        1f,
                        if (firstReveal) spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessLow)
                        else tween(durationMillis = 320, easing = LinearEasing)
                    )
                }
                settledArt = currentArt
            }
            artFailed -> settledArt = null
        }
    }
    val playScale by animateFloatAsState(
        targetValue = if (isPlaying) 1f else 0.95f,
        animationSpec = if (performanceModeEnabled) androidx.compose.animation.core.snap() else tween(420),
        label = "kineticArtScale"
    )
    val artShape = RoundedCornerShape(28.dp)
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    rotationZ = rotation.value
                    alpha = if (morphTracker != null && expansionFractionProvider != null) {
                        morphTracker.evaluate(expansionFractionProvider()).nonArtAlpha
                    } else {
                        1f
                    }
                }
        ) {
            drawPath(cookiePath(size.width, size.height), shapeColor)
        }
        Box(
            modifier = Modifier
                .fillMaxSize(0.82f)
                .captureUntransformedBounds(rootCoordsHolder, artBounds)
                .graphicsLayer {
                    if (morphTracker == null || expansionFractionProvider == null || !artBounds.hasBounds || size.width <= 0f || size.height <= 0f) {
                        transformOrigin = TransformOrigin.Center
                        scaleX = 1f
                        scaleY = 1f
                        translationX = 0f
                        translationY = 0f
                        clip = false
                        return@graphicsLayer
                    }
                    val s = morphTracker.evaluate(expansionFractionProvider())
                    if (s.rawFraction >= 0.999f) {
                        transformOrigin = TransformOrigin.Center
                        scaleX = 1f
                        scaleY = 1f
                        translationX = 0f
                        translationY = 0f
                        clip = false
                        return@graphicsLayer
                    }
                    val destX = artBounds.offset.x
                    val destY = artBounds.offset.y
                    val miniArtRect = morphTracker.resolveMiniArtRect(miniArtLeftPx, miniArtTopPx, miniArtSizePx)
                    val curW = androidx.compose.ui.util.lerp(miniArtRect.width, size.width, s.sizeT)
                    val curH = androidx.compose.ui.util.lerp(miniArtRect.height, size.height, s.sizeT)
                    val sx = (curW / size.width).coerceAtLeast(0.01f)
                    val sy = (curH / size.height).coerceAtLeast(0.01f)
                    transformOrigin = TransformOrigin(0f, 0f)
                    scaleX = sx
                    scaleY = sy
                    translationX = (miniArtRect.left - destX) * (1f - s.posT)
                    translationY = (miniArtRect.top - destY) * (1f - s.posT)
                    val miniCornerPx = minOf(miniArtRect.width, miniArtRect.height) * 0.5f
                    val fullCornerPx = 28.dp.toPx().coerceAtMost(minOf(size.width, size.height) * 0.5f)
                    val targetVisualR = androidx.compose.ui.util.lerp(miniCornerPx, fullCornerPx, s.sizeT)
                    val rx = (targetVisualR / sx).coerceIn(0f, size.width * 0.5f)
                    val ry = (targetVisualR / sy).coerceIn(0f, size.height * 0.5f)
                    clip = true
                    shape = DynamicMorphRoundedShape(rxPx = rx, ryPx = ry)
                },
            contentAlignment = Alignment.Center
        ) {
            if (artFailed && settledArt == null) {
                Icon(
                    painter = painterResource(R.drawable.ic_music_placeholder),
                    contentDescription = null,
                    tint = scheme.onSecondaryContainer.copy(alpha = 0.6f),
                    modifier = Modifier.fillMaxSize(0.36f)
                )
            }
            val outgoing = settledArt
            val shadowsEnabled = com.unshoo.pixelmusic.ui.theme.LocalShadowsEnabled.current
            val artShadowElevation = if (shadowsEnabled) 4.dp else 0.dp
            if (outgoing != null && outgoing != currentArt) {
                // Previous cover, held fully opaque underneath (it is already in the memory cache).
                SmartImage(
                    model = outgoing,
                    contentDescription = null,
                    shape = artShape,
                    placeholderResId = 0,
                    errorResId = 0,
                    placeHolderBackgroundColor = Color.Transparent,
                    crossfadeDurationMillis = 0,
                    targetSize = com.unshoo.pixelmusic.presentation.components.PlayerCoverTargetSize,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = playScale
                            scaleY = playScale
                            shadowElevation = artShadowElevation.toPx()
                            shape = artShape
                            clip = true
                        }
                )
            }
            SmartImage(
                model = currentArt,
                contentDescription = song.title,
                shape = artShape,
                placeholderResId = 0,
                errorResId = 0,
                placeHolderBackgroundColor = Color.Transparent,
                crossfadeDurationMillis = 0,
                targetSize = com.unshoo.pixelmusic.presentation.components.PlayerCoverTargetSize,
                onState = { state ->
                    artLoaded = state is AsyncImagePainter.State.Success
                    artFailed = state is AsyncImagePainter.State.Error
                },
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val reveal = fadeIn.value
                        val s = if (firstReveal) playScale * (0.86f + 0.14f * reveal) else playScale
                        scaleX = s
                        scaleY = s
                        alpha = reveal
                        shadowElevation = if (outgoing != null && outgoing != currentArt) 0f else artShadowElevation.toPx() * reveal
                        shape = artShape
                        clip = true
                    }
            )
            // Experimental canvas video: fades in over the cover, in the same rounded shape.
            val canvasVideoUrl = rememberCanvasVideoUrl(song)
            if (canvasVideoUrl != null) {
                androidx.compose.runtime.key(canvasVideoUrl) {
                    CanvasVideoLayer(
                        videoUrl = canvasVideoUrl,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = playScale
                                scaleY = playScale
                                shape = artShape
                                clip = true
                            }
                    )
                }
            }
        }
    }
}

/** Scalloped circle ("cookie"): [LOBES] rounded bumps around the edge. */
private const val LOBES = 9

private fun cookiePath(width: Float, height: Float): Path {
    val center = Offset(width / 2f, height / 2f)
    val outer = min(width, height) / 2f
    val amplitude = outer * 0.055f
    val base = outer - amplitude
    val path = Path()
    val steps = 360
    for (i in 0..steps) {
        val angle = (i.toFloat() / steps) * 2f * PI.toFloat()
        // A cosine ripple around the circle gives evenly spaced rounded lobes (M3 "cookie").
        val r = base + amplitude * cos(LOBES * angle)
        val x = center.x + r * cos(angle)
        val y = center.y + r * sin(angle)
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    return path
}

@Composable
private fun KineticTitle(
    song: Song,
    artistsText: String,
    isFavorite: Boolean,
    actions: KineticPlayerActions,
    compact: Boolean,
    morphTracker: ArtworkMorphTracker? = null,
    expansionFractionProvider: (() -> Float)? = null,
    rootCoordsHolder: LayoutCoordsHolder? = null
) {
    val scheme = LocalMaterialTheme.current
    val density = LocalDensity.current
    val miniSongInfoLeftPx = remember(density) { with(density) { MiniPlayerMorphMetrics.SongInfoLeft.toPx() } }
    val miniSongInfoTopPx = remember(density) { with(density) { MiniPlayerMorphMetrics.SongInfoTop.toPx() } }
    val miniArtTopPx = remember(density) { with(density) { MiniPlayerMorphMetrics.ArtTop.toPx() } }
    val miniArtSizePx = remember(density) { with(density) { MiniPlayerMorphMetrics.ArtSize.toPx() } }
    val titleArtGapPx = remember(density) { with(density) { 12.dp.toPx() } }
    val titleBounds = remember { MorphElementBounds() }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .captureUntransformedBounds(rootCoordsHolder, titleBounds)
                .graphicsLayer {
                    if (morphTracker == null || expansionFractionProvider == null || !titleBounds.hasBounds) {
                        transformOrigin = TransformOrigin.Center
                        scaleX = 1f
                        scaleY = 1f
                        translationX = 0f
                        translationY = 0f
                        return@graphicsLayer
                    }
                    morphTracker.applyTitleMorph(
                        scope = this,
                        fraction = expansionFractionProvider(),
                        titleBounds = titleBounds,
                        miniSongInfoLeftPx = miniSongInfoLeftPx,
                        miniSongInfoTopPx = miniSongInfoTopPx,
                        miniArtTopPx = miniArtTopPx,
                        miniArtSizePx = miniArtSizePx,
                        artGapPx = titleArtGapPx,
                        miniScale = 0.56f
                    )
                }
        ) {
            Text(
                text = song.title,
                color = scheme.primary,
                fontSize = if (compact) 24.sp else 30.sp,
                lineHeight = if (compact) 28.sp else 34.sp,
                fontWeight = FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = artistsText,
                color = scheme.primary.copy(alpha = 0.85f),
                fontSize = if (compact) 15.sp else 17.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.clickable(onClick = actions.onArtistClick)
            )
        }
        Spacer(Modifier.width(12.dp))
        val likeContainer by animateColorAsState(
            if (isFavorite) scheme.primary else scheme.secondaryContainer,
            label = "kineticLikeBg"
        )
        val likeContent by animateColorAsState(
            if (isFavorite) scheme.onPrimary else scheme.onSecondaryContainer,
            label = "kineticLikeFg"
        )
        val likeScale by animateFloatAsState(
            targetValue = if (isFavorite) 1f else 0.94f,
            animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
            label = "kineticLikeScale"
        )
        Surface(
            onClick = actions.onFavoriteToggle,
            shape = CircleShape,
            color = likeContainer,
            modifier = Modifier
                .size(if (compact) 48.dp else 54.dp)
                .graphicsLayer {
                    scaleX = likeScale
                    scaleY = likeScale
                    alpha = if (morphTracker != null && expansionFractionProvider != null) {
                        morphTracker.evaluate(expansionFractionProvider()).nonArtAlpha
                    } else {
                        1f
                    }
                }
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = if (isFavorite) stringResource(R.string.ui_state_unlike) else stringResource(R.string.ui_label_like),
                    tint = likeContent,
                    modifier = Modifier.size(26.dp)
                )
            }
        }
    }
}

@Composable
private fun KineticTransport(
    isPlaying: Boolean,
    isBufferingProvider: () -> Boolean,
    actions: KineticPlayerActions,
    height: Dp,
    morphTracker: ArtworkMorphTracker? = null,
    expansionFractionProvider: (() -> Float)? = null,
    rootCoordsHolder: LayoutCoordsHolder? = null
) {
    val scheme = LocalMaterialTheme.current
    val density = LocalDensity.current
    val miniBtnSizePx = remember(density) { with(density) { MiniPlayerMorphMetrics.ButtonSize.toPx() } }
    val miniBtnTopPx = remember(density) { with(density) { MiniPlayerMorphMetrics.ButtonTop.toPx() } }
    val miniEndPadPx = remember(density) { with(density) { MiniPlayerMorphMetrics.EndPadding.toPx() } }
    val miniGapPx = remember(density) { with(density) { MiniPlayerMorphMetrics.ButtonGap.toPx() } }
    val miniIconSizePx = remember(density) { with(density) { MiniPlayerMorphMetrics.IconSize.toPx() } }
    val miniColors = LocalMiniPlayerMorphColors.current
    val prevBounds = remember { MorphElementBounds() }
    val playBounds = remember { MorphElementBounds() }
    val nextBounds = remember { MorphElementBounds() }
    val rowBounds = remember { MorphElementBounds() }
    val rowGapPx = remember(density) { with(density) { 12.dp.toPx() } }
    val kineticPlayCorner by animateDpAsState(
        targetValue = if (isPlaying) 24.dp else height / 2,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "kineticPlayCorner"
    )

    var activeSlot by remember { mutableStateOf<MiniTransportSlot?>(null) }
    var pulseToken by remember { mutableIntStateOf(0) }
    val prevWeightAnim = remember { Animatable(0.8f) }
    val playWeightAnim = remember { Animatable(1.45f) }
    val nextWeightAnim = remember { Animatable(0.8f) }

    LaunchedEffect(pulseToken) {
        if (pulseToken == 0) return@LaunchedEffect
        val clicked = activeSlot
        val expandSpec = tween<Float>(durationMillis = 120, easing = FastOutSlowInEasing)
        val settleSpec = tween<Float>(durationMillis = 220, easing = FastOutSlowInEasing)
        if (clicked != null) {
            coroutineScope {
                launch { prevWeightAnim.animateTo(if (clicked == MiniTransportSlot.PREVIOUS) 1.02f else 0.68f, expandSpec) }
                launch { playWeightAnim.animateTo(if (clicked == MiniTransportSlot.PLAY_PAUSE) 1.72f else 1.24f, expandSpec) }
                launch { nextWeightAnim.animateTo(if (clicked == MiniTransportSlot.NEXT) 1.02f else 0.68f, expandSpec) }
            }
        }
        coroutineScope {
            launch { prevWeightAnim.animateTo(0.8f, settleSpec) }
            launch { playWeightAnim.animateTo(1.45f, settleSpec) }
            launch { nextWeightAnim.animateTo(0.8f, settleSpec) }
        }
        activeSlot = null
    }

    fun exactSlotWidth(weight: Float, fallbackW: Float): Float {
        if (!rowBounds.hasBounds || rowBounds.size.width <= 0) return fallbackW
        val totalW = (prevWeightAnim.value + playWeightAnim.value + nextWeightAnim.value).coerceAtLeast(0.001f)
        val usableW = (rowBounds.size.width.toFloat() - 2f * rowGapPx).coerceAtLeast(1f)
        return usableW * (weight / totalW)
    }

    fun exactSlotLeft(slotIndex: Int, fallbackX: Float): Float {
        if (!rowBounds.hasBounds || rowBounds.size.width <= 0) return fallbackX
        val w0 = exactSlotWidth(prevWeightAnim.value, 0f)
        val w1 = exactSlotWidth(playWeightAnim.value, 0f)
        return when (slotIndex) {
            0 -> rowBounds.offset.x
            1 -> rowBounds.offset.x + w0 + rowGapPx
            else -> rowBounds.offset.x + w0 + rowGapPx + w1 + rowGapPx
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(height)
            .captureUntransformedBounds(rootCoordsHolder, rowBounds),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val prevInteraction = remember { MutableInteractionSource() }
        val prevPressed by prevInteraction.collectIsPressedAsState()
        val prevScale by animateFloatAsState(if (prevPressed) 0.92f else 1f, tween(120), label = "kineticPrevPress")
        Box(
            modifier = Modifier
                .weight(prevWeightAnim.value.coerceAtLeast(0.2f))
                .fillMaxHeight()
                .morphTransportButton(
                    slot = MiniTransportSlot.PREVIOUS,
                    bounds = prevBounds,
                    morphTracker = morphTracker,
                    expansionFractionProvider = expansionFractionProvider,
                    rootCoordsHolder = rootCoordsHolder,
                    miniBtnSizePx = miniBtnSizePx,
                    miniBtnTopPx = miniBtnTopPx,
                    miniEndPadPx = miniEndPadPx,
                    miniGapPx = miniGapPx,
                    miniCornerDpProvider = { MiniPlayerMorphMetrics.ButtonCorner },
                    fullCornerDpProvider = { height / 2 },
                    sourceColor = miniColors?.skipContainer,
                    targetColor = scheme.secondaryContainer,
                    pressScaleProvider = { prevScale },
                    exactWidthProvider = { exactSlotWidth(prevWeightAnim.value, it) },
                    exactLeftProvider = { exactSlotLeft(0, it) }
                )
                .clickable(
                    interactionSource = prevInteraction,
                    indication = remember(scheme.primary) { ripple(bounded = true, color = scheme.primary) }
                ) {
                    activeSlot = MiniTransportSlot.PREVIOUS
                    pulseToken += 1
                    actions.onPrevious()
                },
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier.morphTransportIcon(
                    bounds = prevBounds,
                    morphTracker = morphTracker,
                    expansionFractionProvider = expansionFractionProvider,
                    miniBtnSizePx = miniBtnSizePx,
                    miniIconSizePx = miniIconSizePx,
                    fullIconSize = 32.dp,
                    exactWidthProvider = { exactSlotWidth(prevWeightAnim.value, it) },
                    slot = MiniTransportSlot.PREVIOUS
                )
            ) {
                MorphCrossfadeIcon(
                    morphTracker = morphTracker,
                    expansionFractionProvider = expansionFractionProvider,
                    sourceTint = miniColors?.skipContent,
                    targetTint = scheme.primary,
                    sourceContainerColor = miniColors?.skipContainer,
                    targetContainerColor = scheme.secondaryContainer
                ) { tint, iconMod ->
                    Icon(
                        imageVector = Icons.Rounded.FastRewind,
                        contentDescription = stringResource(R.string.ui_label_previous),
                        tint = tint,
                        modifier = iconMod.size(32.dp)
                    )
                }
            }
        }

        val playInteraction = remember { MutableInteractionSource() }
        val playPressed by playInteraction.collectIsPressedAsState()
        val playScale by animateFloatAsState(if (playPressed) 0.92f else 1f, tween(120), label = "kineticPlayPress")
        Box(
            modifier = Modifier
                .weight(playWeightAnim.value.coerceAtLeast(0.2f))
                .fillMaxHeight()
                .morphTransportButton(
                    slot = MiniTransportSlot.PLAY_PAUSE,
                    bounds = playBounds,
                    morphTracker = morphTracker,
                    expansionFractionProvider = expansionFractionProvider,
                    rootCoordsHolder = rootCoordsHolder,
                    miniBtnSizePx = miniBtnSizePx,
                    miniBtnTopPx = miniBtnTopPx,
                    miniEndPadPx = miniEndPadPx,
                    miniGapPx = miniGapPx,
                    miniCornerDpProvider = { MiniPlayerMorphMetrics.ButtonCorner },
                    fullCornerDpProvider = { kineticPlayCorner },
                    sourceColor = miniColors?.playContainer,
                    targetColor = scheme.primary,
                    pressScaleProvider = { playScale },
                    exactWidthProvider = { exactSlotWidth(playWeightAnim.value, it) },
                    exactLeftProvider = { exactSlotLeft(1, it) }
                )
                .clickable(
                    interactionSource = playInteraction,
                    indication = remember(scheme.onPrimary) { ripple(bounded = true, color = scheme.onPrimary) }
                ) {
                    activeSlot = MiniTransportSlot.PLAY_PAUSE
                    pulseToken += 1
                    actions.onPlayPause()
                },
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier.morphTransportIcon(
                    bounds = playBounds,
                    morphTracker = morphTracker,
                    expansionFractionProvider = expansionFractionProvider,
                    miniBtnSizePx = miniBtnSizePx,
                    miniIconSizePx = miniIconSizePx,
                    fullIconSize = 34.dp,
                    exactWidthProvider = { exactSlotWidth(playWeightAnim.value, it) },
                    slot = MiniTransportSlot.PLAY_PAUSE
                )
            ) {
                if (isBufferingProvider() && !isPlaying) {
                    CircularProgressIndicator(
                        color = scheme.onPrimary,
                        strokeWidth = 3.dp,
                        modifier = Modifier.size(28.dp)
                    )
                } else {
                    MorphCrossfadeIcon(
                        morphTracker = morphTracker,
                        expansionFractionProvider = expansionFractionProvider,
                        sourceTint = miniColors?.playContent,
                        targetTint = scheme.onPrimary,
                        sourceContainerColor = miniColors?.playContainer,
                        targetContainerColor = scheme.primary
                    ) { tint, iconMod ->
                        MorphingPlayPauseIcon(
                            isPlaying = isPlaying,
                            tint = tint,
                            size = 34.dp,
                            modifier = iconMod
                        )
                    }
                }
            }
        }

        val nextInteraction = remember { MutableInteractionSource() }
        val nextPressed by nextInteraction.collectIsPressedAsState()
        val nextScale by animateFloatAsState(if (nextPressed) 0.92f else 1f, tween(120), label = "kineticNextPress")
        Box(
            modifier = Modifier
                .weight(nextWeightAnim.value.coerceAtLeast(0.2f))
                .fillMaxHeight()
                .morphTransportButton(
                    slot = MiniTransportSlot.NEXT,
                    bounds = nextBounds,
                    morphTracker = morphTracker,
                    expansionFractionProvider = expansionFractionProvider,
                    rootCoordsHolder = rootCoordsHolder,
                    miniBtnSizePx = miniBtnSizePx,
                    miniBtnTopPx = miniBtnTopPx,
                    miniEndPadPx = miniEndPadPx,
                    miniGapPx = miniGapPx,
                    miniCornerDpProvider = { MiniPlayerMorphMetrics.ButtonCorner },
                    fullCornerDpProvider = { height / 2 },
                    sourceColor = miniColors?.skipContainer,
                    targetColor = scheme.secondaryContainer,
                    pressScaleProvider = { nextScale },
                    exactWidthProvider = { exactSlotWidth(nextWeightAnim.value, it) },
                    exactLeftProvider = { exactSlotLeft(2, it) }
                )
                .clickable(
                    interactionSource = nextInteraction,
                    indication = remember(scheme.primary) { ripple(bounded = true, color = scheme.primary) }
                ) {
                    activeSlot = MiniTransportSlot.NEXT
                    pulseToken += 1
                    actions.onNext()
                },
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier.morphTransportIcon(
                    bounds = nextBounds,
                    morphTracker = morphTracker,
                    expansionFractionProvider = expansionFractionProvider,
                    miniBtnSizePx = miniBtnSizePx,
                    miniIconSizePx = miniIconSizePx,
                    fullIconSize = 32.dp,
                    exactWidthProvider = { exactSlotWidth(nextWeightAnim.value, it) },
                    slot = MiniTransportSlot.NEXT
                )
            ) {
                MorphCrossfadeIcon(
                    morphTracker = morphTracker,
                    expansionFractionProvider = expansionFractionProvider,
                    sourceTint = miniColors?.skipContent,
                    targetTint = scheme.primary,
                    sourceContainerColor = miniColors?.skipContainer,
                    targetContainerColor = scheme.secondaryContainer
                ) { tint, iconMod ->
                    Icon(
                        imageVector = Icons.Rounded.FastForward,
                        contentDescription = stringResource(R.string.ui_label_next),
                        tint = tint,
                        modifier = iconMod.size(32.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun KineticToolbar(
    isSleepTimerActive: Boolean,
    actions: KineticPlayerActions,
    height: Dp,
    modifier: Modifier = Modifier
) {
    val scheme = LocalMaterialTheme.current
    Surface(
        color = scheme.primary,
        contentColor = scheme.onPrimary,
        shape = CircleShape,
        modifier = modifier.height(height)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Shuffle, repeat, lyrics, queue. Add to playlist and the sleep timer live in the
            // header's three-dot menu.
            val shuffleOn = actions.isShuffleEnabledProvider()
            val repeatMode = actions.repeatModeProvider()
            KineticToolbarItem(
                painter = R.drawable.rounded_shuffle_24,
                description = if (shuffleOn) "Shuffle on" else "Shuffle off",
                selected = shuffleOn,
                onClick = actions.onShuffleToggle
            )
            KineticToolbarItem(
                painter = if (repeatMode == androidx.media3.common.Player.REPEAT_MODE_ONE) {
                    R.drawable.rounded_repeat_one_24
                } else {
                    R.drawable.rounded_repeat_24
                },
                description = when (repeatMode) {
                    androidx.media3.common.Player.REPEAT_MODE_ONE -> "Repeat one"
                    androidx.media3.common.Player.REPEAT_MODE_ALL -> "Repeat all"
                    else -> "Repeat off"
                },
                selected = repeatMode != androidx.media3.common.Player.REPEAT_MODE_OFF,
                onClick = actions.onRepeatToggle
            )
            KineticToolbarItem(painter = R.drawable.rounded_lyrics_24, description = stringResource(R.string.ui_label_lyrics), onClick = actions.onLyrics)
            KineticToolbarItem(painter = R.drawable.rounded_queue_music_24, description = stringResource(R.string.ui_label_queue), onClick = actions.onShowQueue)
        }
    }
}

@Composable
private fun KineticToolbarItem(
    description: String,
    onClick: () -> Unit,
    painter: Int? = null,
    vector: ImageVector? = null,
    selected: Boolean = false
) {
    val scheme = LocalMaterialTheme.current
    // On: a solid pill in the toolbar's content colour with the icon in the toolbar colour
    // (clear on/off contrast), animated so toggling feels smooth.
    val container by animateColorAsState(
        if (selected) scheme.onPrimary else Color.Transparent, label = "kineticItemBg"
    )
    val tint by animateColorAsState(
        if (selected) scheme.primary else scheme.onPrimary, label = "kineticItemTint"
    )
    Box(
        modifier = Modifier
            .size(width = 56.dp, height = 40.dp)
            .clip(CircleShape)
            .background(container)
            .playerActionClick(tint, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (vector != null) {
            Icon(vector, contentDescription = description, tint = tint, modifier = Modifier.size(26.dp))
        } else if (painter != null) {
            Icon(painterResource(painter), contentDescription = description, tint = tint, modifier = Modifier.size(26.dp))
        }
    }
}
