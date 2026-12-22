@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalTextApi::class)

package com.unshoo.pixelmusic.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.unshoo.pixelmusic.R
import com.unshoo.pixelmusic.data.model.Song
import kotlinx.collections.immutable.ImmutableList

// Coordinates share a 578-wide design grid. The title stays outside the grid so it can wrap.
private const val GridWidth = 578f
private const val GridHeight = 600f
private data class CoverSlot(
    val x: Float, val y: Float, val width: Float, val height: Float, val angle: Float, val shape: Shape
)

@Composable
internal fun ModernYourMix(
    songs: ImmutableList<Song>,
    onSongClick: (Song) -> Unit,
    onShuffle: () -> Unit
) {
    val covers = remember(songs) { mixCoverSongs(songs) }
    val colors = MaterialTheme.colorScheme
    val cookie = MaterialShapes.Cookie12Sided.toShape()
    val clover = MaterialShapes.Clover4Leaf.toShape()
    val slots = remember(cookie, clover) {
        listOf(
            CoverSlot(289f, 289f, 248f, 248f, 0f, cookie),
            CoverSlot(136f, 142f, 124f, 220f, 41f, CircleShape),
            CoverSlot(466f, 130f, 102f, 102f, 0f, CircleShape),
            CoverSlot(510f, 319f, 122f, 122f, 0f, CircleShape),
            CoverSlot(436f, 469f, 134f, 134f, -13f, clover),
            CoverSlot(84f, 378f, 122f, 122f, -36f, RoundedCornerShape(24))
        )
    }
    val titleFont = remember {
        FontFamily(
            Font(
                R.font.gflex_variable,
                variationSettings = FontVariation.Settings(
                    FontVariation.weight(680), FontVariation.width(118f), FontVariation.Setting("ROND", 100f)
                )
            )
        )
    }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        BasicText(
            text = stringResource(R.string.home_for_you_mix),
            modifier = Modifier.padding(horizontal = 20.dp).semantics { heading() },
            style = TextStyle(fontFamily = titleFont, textAlign = TextAlign.Center, color = colors.onSurface),
            autoSize = TextAutoSize.StepBased(minFontSize = 26.sp, maxFontSize = 38.sp),
            maxLines = if (LocalDensity.current.fontScale > 1.4f) 2 else 1
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.home_todays_mix_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurface.copy(alpha = 0.78f),
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 16.dp)
        )
        Spacer(Modifier.height(12.dp))
        BoxWithConstraints(
            Modifier.widthIn(max = 500.dp).fillMaxWidth()
                .aspectRatio(GridWidth / GridHeight)
                .mixRings(colors.onSurface),
            contentAlignment = AbsoluteAlignment.TopLeft
        ) {
            val unit = maxWidth / GridWidth
            val playLabel = stringResource(R.string.cd_play_song_action)
            covers.forEachIndexed { index, song ->
                val slot = slots[index]
                SmartImage(
                    model = song.albumArtUriString?.takeIf { it.isNotBlank() },
                    contentDescription = "${song.title}, ${song.displayArtist}",
                    targetSize = if (index < 2) SmartImageCardTargetSize else SmartImageIntermediateTargetSize,
                    modifier = Modifier
                        .absoluteOffset(unit * (slot.x - slot.width / 2), unit * (slot.y - slot.height / 2))
                        .size(unit * slot.width, unit * slot.height)
                        .graphicsLayer {
                            rotationZ = slot.angle
                            shape = slot.shape
                            clip = true
                        }
                        .clickable(onClickLabel = playLabel, role = Role.Button) { onSongClick(song) }
                )
            }
            val buttonSize = (unit * 108f).coerceAtLeast(48.dp)
            Box(
                modifier = Modifier
                    .absoluteOffset(unit * 240f - buttonSize / 2, unit * 538f - buttonSize / 2)
                    .size(buttonSize)
                    .background(colors.surface, CircleShape)
                    .padding(2.dp)
                    .clip(CircleShape)
                    .background(colors.onSurface.copy(alpha = 0.60f))
                    .clickable(role = Role.Button, onClick = onShuffle),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(R.drawable.rounded_shuffle_24),
                    contentDescription = stringResource(R.string.cd_shuffle_play),
                    tint = colors.surface,
                    modifier = Modifier.size(buttonSize * 0.38f)
                )
            }
        }
    }
}

private fun Modifier.mixRings(ink: Color) = drawWithCache {
    val unit = size.width / GridWidth
    val center = Offset(289f * unit, 289f * unit)
    val ring = Stroke(width = 1.dp.toPx())
    val stars = Path()
    fun sparkle(x: Float, y: Float, radius: Float) {
        val cx = x * unit
        val cy = y * unit
        val r = radius * unit
        val k = r * 0.18f
        stars.moveTo(cx, cy - r)
        stars.quadraticTo(cx + k, cy - k, cx + r, cy)
        stars.quadraticTo(cx + k, cy + k, cx, cy + r)
        stars.quadraticTo(cx - k, cy + k, cx - r, cy)
        stars.quadraticTo(cx - k, cy - k, cx, cy - r)
        stars.close()
    }
    sparkle(361f, 105f, 26f)
    sparkle(31f, 263f, 21f)
    sparkle(136f, 460f, 24f)
    onDrawBehind {
        repeat(3) { i ->
            drawCircle(ink, (156f + i * 56.5f) * unit, center, alpha = 0.10f, style = ring)
        }
        drawPath(stars, ink, alpha = 0.38f)
    }
}

@Composable
internal fun YourMixCarousel(songs: ImmutableList<Song>, onSongClick: (Song) -> Unit) {
    val pager = rememberPagerState { songs.size }
    val playLabel = stringResource(R.string.cd_play_song_action)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val pageWidth = minOf(maxWidth * 0.66f, 320.dp)
        HorizontalPager(
            state = pager,
            contentPadding = PaddingValues(horizontal = (maxWidth - pageWidth) / 2),
            pageSpacing = 14.dp
        ) { page ->
            val song = songs[page]
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp))
                    .clickable(onClickLabel = playLabel, role = Role.Button) { onSongClick(song) }
                    .padding(bottom = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                SmartImage(
                    model = song.albumArtUriString?.takeIf { it.isNotBlank() },
                    contentDescription = null,
                    targetSize = SmartImageCardTargetSize,
                    shape = RoundedCornerShape(28.dp),
                    modifier = Modifier.fillMaxWidth().aspectRatio(1f)
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    song.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    song.displayArtist,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
