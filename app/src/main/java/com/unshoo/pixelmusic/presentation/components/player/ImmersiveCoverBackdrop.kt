package com.unshoo.pixelmusic.presentation.components.player

import com.unshoo.pixelmusic.presentation.components.fullBackdropSource
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.compose.AsyncImagePainter
import coil.request.ImageRequest
import com.unshoo.pixelmusic.data.preferences.AlbumArtQuality
import com.unshoo.pixelmusic.presentation.components.AlbumArtPreviewSize
import com.unshoo.pixelmusic.presentation.components.SafeOriginalAlbumArtSize
import com.unshoo.pixelmusic.presentation.components.SmartImage
import com.unshoo.pixelmusic.presentation.components.albumArtMemoryCacheKey
import com.unshoo.pixelmusic.presentation.components.albumArtPreviewUrl

/**
 * Cover art drawn edge-to-edge from the very top of the full player (behind the status bar and
 * top buttons), fading smoothly into the player background at its bottom edge.
 */
@Composable
internal fun ImmersiveCoverBackdrop(
    artworkModel: String?,
    albumArtQuality: AlbumArtQuality,
    visibleProvider: () -> Boolean,
    modifier: Modifier = Modifier,
    /** How far below the top edge the artwork starts (it still fills the full width). */
    topOffset: androidx.compose.ui.unit.Dp = 0.dp,
    /** Optional looping canvas video drawn over the cover once its first frame is ready. */
    canvasVideoUrl: String? = null,
    morphTracker: ArtworkMorphTracker? = null,
    expansionFractionProvider: (() -> Float)? = null
) {
    val context = LocalContext.current
    val targetSize = remember(albumArtQuality) {
        if (albumArtQuality.maxSize == 0) com.unshoo.pixelmusic.presentation.components.PlayerCoverTargetSize
        else coil.size.Size(albumArtQuality.maxSize, albumArtQuality.maxSize)
    }
    val highInMemory = remember(context, artworkModel, targetSize) {
        val key = com.unshoo.pixelmusic.presentation.components.smartImageMemoryCacheKey(
            artworkModel,
            targetSize,
            isThumbnail = false
        )
        key != null && coil.Coil.imageLoader(context).memoryCache?.get(key) != null
    }
    val previewRequest = remember(context, artworkModel, highInMemory) {
        if (highInMemory) return@remember null
        albumArtPreviewUrl(artworkModel)?.let { preview ->
            ImageRequest.Builder(context)
                .data(preview)
                .size(AlbumArtPreviewSize)
                .memoryCacheKey(albumArtMemoryCacheKey(preview, AlbumArtPreviewSize))
                .crossfade(false)
                .build()
        }
    }
    Box(
        modifier = modifier
            .graphicsLayer {
                alpha = if (visibleProvider()) 1f else 0f
                val fadeAlpha = if (morphTracker != null && expansionFractionProvider != null) {
                    morphTracker.evaluate(expansionFractionProvider()).nonArtAlpha
                } else {
                    1f
                }
                // Offscreen only while the DstOut edge mask is actively fading artwork.
                // Skips a full-screen offscreen layer during the fast circle-to-poster fly phase.
                compositingStrategy = if (fadeAlpha > 0.001f) {
                    CompositingStrategy.Offscreen
                } else {
                    CompositingStrategy.Auto
                }
            }
            .drawWithCache {
                // Full-bleed cover, nudged down by [topOffset]: fade it in from the top so the
                // poster's upper edge sits clear of the status bar / top buttons, and keep the
                // soft fade into the title at the bottom. Uses DstOut so mask strength scales
                // smoothly from 0 (crisp mini-player circle) to 1 (identical settled edge fade).
                val h = size.height.coerceAtLeast(1f)
                val topStart = (topOffset.toPx() * 0.35f / h).coerceIn(0f, 0.3f)
                val topEnd = ((topOffset.toPx() + 28.dp.toPx()) / h).coerceIn(topStart, 0.4f)
                val inverseMask = Brush.verticalGradient(
                    0f to Color.Black,
                    topStart to Color.Black.copy(alpha = 0.65f),
                    topEnd to Color.Transparent,
                    0.72f.coerceAtLeast(topEnd) to Color.Transparent,
                    0.86f.coerceAtLeast(topEnd) to Color.Black.copy(alpha = 0.45f),
                    1f to Color.Black
                )
                onDrawWithContent {
                    drawContent()
                    val fadeAlpha = if (morphTracker != null && expansionFractionProvider != null) {
                        morphTracker.evaluate(expansionFractionProvider()).nonArtAlpha
                    } else {
                        1f
                    }
                    if (fadeAlpha > 0.001f) {
                        drawRect(brush = inverseMask, blendMode = BlendMode.DstOut, alpha = fadeAlpha)
                    }
                }
            }
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = topOffset)
                .fullBackdropSource(com.unshoo.pixelmusic.presentation.components.LocalCoverBackdropSource.current)
        ) {
            if (!artworkModel.isNullOrBlank()) {
                // Dispose both painters and any in-flight reveal when the artwork changes.
                key(artworkModel, targetSize) {
                    var previewReady by remember { mutableStateOf(false) }
                    var fullCoverReady by remember { mutableStateOf(false) }
                    var revealFinished by remember { mutableStateOf(false) }
                    val reveal = remember { Animatable(0f) }
                    LaunchedEffect(fullCoverReady) {
                        if (fullCoverReady) {
                            if (previewReady) reveal.animateTo(1f, tween(350))
                            else reveal.snapTo(1f)
                            revealFinished = true
                        }
                    }
                    if (previewRequest != null && !revealFinished) {
                        AsyncImage(
                            model = previewRequest,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                            onSuccess = { previewReady = true },
                        )
                    }
                    SmartImage(
                        model = artworkModel,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        targetSize = targetSize,
                        placeholderResId = 0,
                        errorResId = 0,
                        placeHolderBackgroundColor = Color.Transparent,
                        crossfadeDurationMillis = 0,
                        onState = { fullCoverReady = it is AsyncImagePainter.State.Success },
                        modifier = Modifier.fillMaxSize().graphicsLayer { alpha = reveal.value },
                    )
                }
            }
            if (!canvasVideoUrl.isNullOrBlank()) {
                key(canvasVideoUrl) {
                    CanvasVideoLayer(videoUrl = canvasVideoUrl, modifier = Modifier.fillMaxSize())
                }
            }
        }
        // Soft top scrim keeps the status bar and top buttons readable on bright art.
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(140.dp)
                .graphicsLayer {
                    alpha = if (morphTracker != null && expansionFractionProvider != null) {
                        morphTracker.evaluate(expansionFractionProvider()).nonArtAlpha
                    } else {
                        1f
                    }
                }
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Black.copy(alpha = 0.22f), Color.Transparent)
                    )
                )
        )
    }
}
