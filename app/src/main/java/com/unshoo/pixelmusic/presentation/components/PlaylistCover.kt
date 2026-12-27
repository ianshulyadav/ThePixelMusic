package com.unshoo.pixelmusic.presentation.components

import android.graphics.Bitmap
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.compose.AsyncImagePainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import coil.request.ImageRequest
import coil.size.Dimension
import coil.size.Precision
import coil.size.Size
import com.unshoo.pixelmusic.data.model.Playlist
import com.unshoo.pixelmusic.data.model.PlaylistShapeType
import com.unshoo.pixelmusic.data.model.Song
import com.unshoo.pixelmusic.utils.resolvePlaylistCoverContentColor
import com.unshoo.pixelmusic.utils.shapes.RoundedStarShape

@Composable
fun PlaylistCover(
    playlist: Playlist,
    playlistSongs: List<Song>,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    onCoverUnavailable: (() -> Unit)? = null
) {
    val density = LocalDensity.current.density
    val isThumb = size <= 64.dp
    val coverTargetSize = remember(size, density, isThumb) {
        smartImageTargetSizeFor(size, density, isThumbnail = isThumb)
    }
    val shape = remember(playlist.coverShapeType, playlist.coverShapeDetail1, playlist.coverShapeDetail2, playlist.coverShapeDetail3, size) {
        when (playlist.coverShapeType) {
            PlaylistShapeType.Circle.name -> CircleShape
            PlaylistShapeType.SmoothRect.name -> {
                val referenceSize = 200f
                val currentSize = size.value
                val scale = currentSize / referenceSize
                val r = ((playlist.coverShapeDetail1 ?: 20f) * scale).dp
                RoundedCornerShape(r)
            }
            PlaylistShapeType.RotatedPill.name -> {
                androidx.compose.foundation.shape.GenericShape { size, _ ->
                    val w = size.width
                    val h = size.height
                    val pillW = w * 0.75f
                    val offset = (w - pillW) / 2
                    addRoundRect(RoundRect(offset, 0f, offset + pillW, h, CornerRadius(pillW/2, pillW/2)))
                }
            }
            PlaylistShapeType.Star.name -> RoundedStarShape(
                sides = (playlist.coverShapeDetail4 ?: 5f).toInt(),
                curve = (playlist.coverShapeDetail1 ?: 0.15f).toDouble(),
                rotation = playlist.coverShapeDetail2 ?: 0f
            )
            else -> RoundedCornerShape(8.dp)
        }
    }

    val shapeMod = if (playlist.coverShapeType == PlaylistShapeType.RotatedPill.name) Modifier.graphicsLayer(rotationZ = 45f) else Modifier
    val iconMod = if (playlist.coverShapeType == PlaylistShapeType.RotatedPill.name) Modifier.graphicsLayer(rotationZ = -45f) else Modifier
    val scaleMod = if (playlist.coverShapeType == PlaylistShapeType.Star.name) {
        val s = playlist.coverShapeDetail3 ?: 1f
        Modifier.graphicsLayer(scaleX = s, scaleY = s)
    } else Modifier

    val rawCoverUri = playlist.coverImageUri?.takeIf { it.isNotBlank() && it != "__REMOVED__" }
    var unavailable by remember(playlist.id, rawCoverUri, playlist.coverRevision, playlist.offlineCoverPath) {
        mutableStateOf(false)
    }
    val showCover = rawCoverUri != null && !unavailable
    val showSolidColor = !showCover && playlist.coverColorArgb != null
    val needsOuterClip = showCover ||
        showSolidColor ||
        playlist.coverShapeType == PlaylistShapeType.Star.name ||
        playlist.coverShapeType == PlaylistShapeType.RotatedPill.name ||
        playlist.coverShapeType == PlaylistShapeType.SmoothRect.name ||
        (playlist.coverShapeType == PlaylistShapeType.Circle.name && playlistSongs.size > 1)

    Box(
        modifier = modifier
            .size(size)
            .then(scaleMod)
            .then(shapeMod)
            .then(if (needsOuterClip) Modifier.clip(shape) else Modifier)
    ) {
        if (showCover) {
            PlaylistArtwork(
                playlist = playlist,
                uri = rawCoverUri,
                contentDescription = null,
                targetSize = coverTargetSize,
                onUnavailable = {
                    unavailable = true
                    onCoverUnavailable?.invoke()
                }
            )
        } else if (showSolidColor) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(playlist.coverColorArgb!!)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = getIconByName(playlist.coverIconName) ?: Icons.Filled.MusicNote,
                    contentDescription = null,
                    tint = resolvePlaylistCoverContentColor(
                        playlist.coverColorArgb,
                        MaterialTheme.colorScheme
                    ),
                    modifier = Modifier.size(size / 2).then(iconMod)
                )
            }
        } else {
            PlaylistArtCollage(
                songs = playlistSongs,
                isThumbnail = isThumb,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

private fun getIconByName(name: String?): ImageVector? {
    return when (name) {
        "MusicNote" -> Icons.Rounded.MusicNote
        "Headphones" -> Icons.Rounded.Headphones
        "Album" -> Icons.Rounded.Album
        "Mic" -> Icons.Rounded.MicExternalOn
        "Speaker" -> Icons.Rounded.Speaker
        "Favorite" -> Icons.Rounded.Favorite
        "Piano" -> Icons.Rounded.Piano
        "Queue" -> Icons.AutoMirrored.Rounded.QueueMusic
        else -> Icons.Rounded.MusicNote
    }
}

@Composable
internal fun PlaylistArtwork(
    playlist: Playlist,
    uri: String,
    contentDescription: String?,
    targetSize: Size? = null,
    alpha: Float = 1f,
    onState: ((AsyncImagePainter.State) -> Unit)? = null,
    onUnavailable: () -> Unit = {}
) {
    // Only the request changes on sync. Keep the last decoded frame until its replacement succeeds.
    var previous by remember(playlist.id) { mutableStateOf<Painter?>(null) }
    var offline by remember(playlist.id, uri, playlist.coverRevision, playlist.offlineCoverPath) {
        mutableStateOf(false)
    }
    val fallback = playlist.offlineCoverPath?.takeIf { it.isNotBlank() && it != uri }
    val source = if (offline && fallback != null) fallback else uri
    AsyncImage(
        model = playlistArtworkModel(source, playlist.coverRevision, targetSize),
        contentDescription = contentDescription,
        modifier = Modifier.fillMaxSize(),
        contentScale = ContentScale.Crop,
        alpha = alpha,
        transform = { state ->
            when (state) {
                is AsyncImagePainter.State.Loading -> state.copy(painter = previous ?: state.painter)
                is AsyncImagePainter.State.Error -> state.copy(painter = previous ?: state.painter)
                else -> state
            }
        },
        onState = { state ->
            when (state) {
                is AsyncImagePainter.State.Success -> {
                    previous = state.painter
                    onState?.invoke(state)
                }
                is AsyncImagePainter.State.Error -> if (previous == null) {
                    if (!offline && fallback != null) offline = true
                    else {
                        onState?.invoke(state)
                        onUnavailable()
                    }
                }
                else -> Unit
            }
        }
    )
}

/** A sync can replace the bytes behind a stable, signed URL. Keep the signature intact. */
@Composable
private fun playlistArtworkModel(uri: String, revision: Long, targetSize: Size?): Any {
    val context = LocalContext.current
    return remember(uri, revision, targetSize, context) {
        val data: Any = if (uri.startsWith("/")) java.io.File(uri) else uri
        val needsRevisionKey = revision != 0L && uri.startsWith("https://")
        if (targetSize == null && !needsRevisionKey) {
            data
        } else {
            val sizeTag = targetSize?.let {
                val w = (it.width as? Dimension.Pixels)?.px ?: 0
                val h = (it.height as? Dimension.Pixels)?.px ?: 0
                "#${w}x$h"
            }.orEmpty()
            val baseKey = if (needsRevisionKey) "$uri#playlist-$revision" else uri
            ImageRequest.Builder(context)
                .data(data)
                .crossfade(false)
                .allowHardware(true)
                .apply {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        bitmapConfig(Bitmap.Config.HARDWARE)
                    }
                    if (targetSize != null) {
                        size(targetSize)
                        precision(Precision.INEXACT)
                    }
                    if (needsRevisionKey) {
                        diskCacheKey(baseKey)
                    }
                    if (needsRevisionKey || sizeTag.isNotEmpty()) {
                        memoryCacheKey("$baseKey$sizeTag")
                    }
                }
                .build()
        }
    }
}
