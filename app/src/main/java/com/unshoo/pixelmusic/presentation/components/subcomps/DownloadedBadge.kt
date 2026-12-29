package com.unshoo.pixelmusic.presentation.components.subcomps

import androidx.compose.foundation.Image
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.layout.Spacer
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.scale
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.toShape
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.unshoo.pixelmusic.data.model.Song
import com.unshoo.pixelmusic.R
import com.unshoo.pixelmusic.utils.OfflineAudioResolver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * True when an online-catalog song has a downloaded copy on device.
 * Pure on-device songs are not marked: the badge only answers "is this online song offline?".
 * Cheap (no disk I/O) so it is safe to call inside lazy list items.
 */
val Song.isDownloadedOnlineSong: Boolean
    get() = !isLocal && (isYouTube || id.startsWith("youtube_")) &&
        (path.isNotBlank() || contentUriString.startsWith("file://") || contentUriString.startsWith("content://"))

private val Song.onlineYoutubeId: String?
    get() = if (isLocal) null else youtubeId ?: id.removePrefix("youtube_").takeIf { it != id }

/**
 * Optional hoisted set of downloaded YouTube IDs so list screens collect
 * [OfflineAudioResolver.downloadedIds] once per list instead of once per visible row.
 */
val LocalDownloadedIds = compositionLocalOf<Set<String>?> { null }

/**
 * Same as [isDownloadedOnlineSong] but also knows about downloads that the [Song] row itself
 * does not carry (e.g. playlist rows, or files saved into a custom download folder).
 */
@Composable
fun rememberIsDownloaded(song: Song): Boolean {
    if (song.isDownloadedOnlineSong) return true
    val ytId = remember(song.id, song.youtubeId, song.isLocal) { song.onlineYoutubeId } ?: return false
    val hoisted = LocalDownloadedIds.current
    if (hoisted != null) {
        return ytId in hoisted
    }
    val downloadedIds by OfflineAudioResolver.downloadedIds.collectAsStateWithLifecycle()
    return ytId in downloadedIds
}

@Composable
fun rememberIsPlaylistDownloaded(songs: List<Song>, expectedSongCount: Int): Boolean {
    if (songs.isEmpty() || songs.size < expectedSongCount) return false
    val downloadedIds by OfflineAudioResolver.downloadedIds.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var isDownloaded by remember(songs) { mutableStateOf(false) }
    LaunchedEffect(songs, downloadedIds) {
        isDownloaded = withContext(Dispatchers.IO) {
            songs.all { song ->
                song.isLocal || song.onlineYoutubeId?.let(downloadedIds::contains) == true ||
                    (OfflineAudioResolver.readableAudioPath(context, song.path)
                        ?: OfflineAudioResolver.readableAudioPath(context, song.contentUriString)) != null
            }
        }
    }
    return isDownloaded
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun DownloadedBadge(
    modifier: Modifier = Modifier,
    size: Dp = 12.dp,
    ringColor: Color = MaterialTheme.colorScheme.surfaceContainer,
    ringWidth: Dp = 1.dp,
) {
    val colors = MaterialTheme.colorScheme
    val shape = MaterialShapes.Cookie9Sided.toShape()
    val downloadedLabel = stringResource(R.string.downloaded_badge_label)
    Box(
        modifier = modifier
            .size(size + ringWidth * 2)
            .semantics { contentDescription = downloadedLabel }
            .background(ringColor, shape)
            .padding(ringWidth)
            .background(colors.primary, shape),
        contentAlignment = Alignment.Center
    ) {
        val tickColor = colors.onPrimary
        Spacer(
            modifier = Modifier
                .size(size * 0.58f)
                .drawWithCache {
                    val w = this.size.width
                    val h = this.size.height
                    val stroke = Stroke(width = w * 0.24f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    val tick = Path().apply {
                        moveTo(w * 0.10f, h * 0.53f)
                        lineTo(w * 0.40f, h * 0.82f)
                        lineTo(w * 0.92f, h * 0.22f)
                    }
                    onDrawBehind {
                        drawPath(path = tick, color = tickColor, style = stroke)
                    }
                }
        )
    }
}

/** Share the download badge footprint. Keep both badges visible on downloaded tracks. */
@Composable
fun BoxScope.ArtworkSpotifyBadge(
    ringColor: Color,
    downloaded: Boolean,
    size: Dp = 12.dp,
) {
    val overhang = size * 0.35f
    val label = stringResource(R.string.spotify_queue_badge_label)
    Box(
        modifier = Modifier
            .align(if (downloaded) Alignment.BottomStart else Alignment.BottomEnd)
            .offset(x = if (downloaded) -overhang else overhang, y = overhang)
            .size(size + 2.dp)
            .semantics { contentDescription = label }
            .background(ringColor, CircleShape)
            .padding(1.dp)
            .background(Color.Black, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(R.drawable.ic_spotify),
            contentDescription = null,
            // The green disk occupies 20 of the vector’s 24 viewport units.
            modifier = Modifier.size(size).scale(24f / 20f),
        )
    }
}

/** Convenience: the badge pinned to the bottom-end corner of the enclosing artwork Box. */
@Composable
fun BoxScope.ArtworkDownloadedBadge(
    ringColor: Color,
    size: Dp = 12.dp,
) {
    val overhang = size * 0.35f
    DownloadedBadge(
        modifier = Modifier.align(Alignment.BottomEnd).offset(x = overhang, y = overhang),
        size = size,
        ringColor = ringColor,
    )
}
