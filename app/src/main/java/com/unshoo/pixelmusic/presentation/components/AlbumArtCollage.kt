package com.unshoo.pixelmusic.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.unshoo.pixelmusic.R
import com.unshoo.pixelmusic.data.model.Song
import com.unshoo.pixelmusic.data.preferences.CollagePattern
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList

@Stable
data class Config(val size: Dp, val width: Dp, val height: Dp, val align: Alignment, val rot: Float, val shape: Shape, val offsetX: Dp, val offsetY: Dp)

/** Prefer distinct artwork, then other tracks with covers, then tracks without artwork. */
internal fun mixCoverSongs(songs: List<Song>): ImmutableList<Song> {
    val selected = ArrayList<Song>(6)
    val ids = HashSet<String>(6)
    val artwork = HashSet<String>(6)
    for (song in songs) {
        val uri = song.albumArtUriString
        if (!uri.isNullOrBlank() && song.id !in ids && artwork.add(uri)) {
            selected.add(song)
            ids.add(song.id)
            if (selected.size == 6) return selected.toImmutableList()
        }
    }
    for (withArt in listOf(true, false)) {
        for (song in songs) {
            if ((!song.albumArtUriString.isNullOrBlank()) == withArt && ids.add(song.id)) {
                selected.add(song)
                if (selected.size == 6) return selected.toImmutableList()
            }
        }
    }
    return selected.toImmutableList()
}

/**
 * Muestra hasta 6 portadas en un layout de collage con formas simplificadas y redondeadas.
 * Las formas se dividen en dos grupos (superior e inferior) para evitar superposición.
 * Incluye una píldora central, círculo, squircle y estrella, con disposición ajustada.
 * Ajusta tamaños, rotaciones y posiciones para crear un look dinámico.
 * Utiliza BoxWithConstraints para adaptar las dimensiones al contenedor.
 */
@Composable
fun AlbumArtCollage(
    songs: ImmutableList<Song>,
    modifier: Modifier = Modifier,
    height: Dp = 400.dp,
    padding: Dp = 0.dp,
    pattern: CollagePattern = CollagePattern.default,
    onSongClick: (Song) -> Unit,
) {
    val songsToShow = remember(songs) { mixCoverSongs(songs) }
    val artwork = remember(songsToShow) {
        songsToShow.map { song -> song.albumArtUriString?.takeIf { it.isNotBlank() } }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .padding(padding)
    ) {
        val boxMaxHeight = height
        val shapeConfigs = remember(pattern, height) {
            val min = minOf(300.dp, height)
            buildCollageConfigs(pattern, min, boxMaxHeight)
        }

        if (shapeConfigs.isNotEmpty()) {
            val (topConfigs, bottomConfigs) = shapeConfigs.take(3) to shapeConfigs.drop(3)

            Column(Modifier.fillMaxSize()) {
                Box(Modifier.fillMaxWidth().height(boxMaxHeight * 0.6f)) {
                    topConfigs.forEachIndexed { idx, cfg ->
                        songsToShow.getOrNull(idx)?.let { song ->
                            SmartImage(
                                model = artwork[idx],
                                targetSize = SmartImageIntermediateTargetSize,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                shape = androidx.compose.ui.graphics.RectangleShape,
                                modifier = Modifier
                                    .size(cfg.width, cfg.height)
                                    .align(cfg.align)
                                    .offset(cfg.offsetX, cfg.offsetY)
                                    .then(
                                        if (cfg.rot != 0f) {
                                            Modifier.graphicsLayer {
                                                rotationZ = cfg.rot
                                                shape = cfg.shape
                                                clip = true
                                            }
                                        } else {
                                            Modifier.clip(cfg.shape)
                                        }
                                    )
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null
                                    ) { onSongClick(song) }
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            )
                        }
                    }
                }
                Box(Modifier.fillMaxWidth().height(boxMaxHeight * 0.4f)) {
                    bottomConfigs.forEachIndexed { j, cfg ->
                        songsToShow.getOrNull(j + 3)?.let { song ->
                            SmartImage(
                                model = artwork[j + 3],
                                targetSize = SmartImageIntermediateTargetSize,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                shape = androidx.compose.ui.graphics.RectangleShape,
                                modifier = Modifier
                                    .size(cfg.width, cfg.height)
                                    .align(cfg.align)
                                    .offset(cfg.offsetX, cfg.offsetY)
                                    .then(
                                        if (cfg.rot != 0f) {
                                            Modifier.graphicsLayer {
                                                rotationZ = cfg.rot
                                                shape = cfg.shape
                                                clip = true
                                            }
                                        } else {
                                            Modifier.clip(cfg.shape)
                                        }
                                    )
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null
                                    ) { onSongClick(song) }
                            )
                        }
                    }
                }
            }
        }

        if (songs.isEmpty()) {
            Box(Modifier.matchParentSize(), contentAlignment = Alignment.Center) {
                Icon(
                    painter = painterResource(R.drawable.rounded_music_note_24),
                    contentDescription = null,
                    modifier = Modifier.size(100.dp),
                    tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)
                )
            }
        }
    }
}
