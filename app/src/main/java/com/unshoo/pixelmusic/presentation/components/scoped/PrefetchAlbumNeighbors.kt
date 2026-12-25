package com.unshoo.pixelmusic.presentation.components.scoped

import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalContext
import coil.imageLoader
import coil.memory.MemoryCache
import coil.request.CachePolicy
import coil.size.Precision
import coil.size.Size
import com.unshoo.pixelmusic.data.model.Song
import com.unshoo.pixelmusic.presentation.components.AlbumArtPreviewSize
import com.unshoo.pixelmusic.presentation.components.PlayerCoverTargetSize
import com.unshoo.pixelmusic.presentation.components.albumArtMemoryCacheKey
import com.unshoo.pixelmusic.presentation.components.albumArtPreviewUrl
import com.unshoo.pixelmusic.presentation.components.safeAlbumArtTargetSize
import com.unshoo.pixelmusic.presentation.components.smartImageCanonicalDiskCacheKey
import com.unshoo.pixelmusic.utils.LocalArtworkUri
import com.unshoo.pixelmusic.utils.MediaItemBuilder
import kotlinx.collections.immutable.ImmutableList
import kotlinx.coroutines.flow.distinctUntilChanged

@Composable
fun PrefetchAlbumNeighborsImg(
    current: Song?,
    queue: ImmutableList<Song>,
    radius: Int = 1
) {
    if (current == null) return
    val context = LocalContext.current
    val loader = context.imageLoader
    val index = remember(current, queue) { queue.indexOfFirst { it.id == current.id } }
    LaunchedEffect(index, queue) {
        if (index == -1) return@LaunchedEffect
        val bounds = (maxOf(0, index - radius))..(minOf(queue.lastIndex, index + radius))
        for (i in bounds) {
            if (i == index) continue
            queue[i].albumArtUriString?.let { data ->
                val diskPolicy = if (LocalArtworkUri.isLocalArtworkUri(data)) CachePolicy.DISABLED else CachePolicy.ENABLED
                val targetSize = safeAlbumArtTargetSize(PlayerCoverTargetSize)
                val memoryCacheKey = albumArtMemoryCacheKey(data, targetSize)
                val diskCacheKey = if (diskPolicy == CachePolicy.DISABLED) null else smartImageCanonicalDiskCacheKey(data)
                val req = coil.request.ImageRequest.Builder(context)
                    .data(data)
                    .apply {
                        if (memoryCacheKey != null) {
                            memoryCacheKey(memoryCacheKey)
                        }
                    }
                    .diskCacheKey(diskCacheKey)
                    .diskCachePolicy(diskPolicy)
                    .size(targetSize)
                    .precision(Precision.INEXACT)
                    .build()
                loader.enqueue(req)
            }
        }
    }
}


@Composable
fun PrefetchAlbumNeighbors(
    isActive: Boolean,
    pagerState: PagerState,
    queue: ImmutableList<Song>,
    radius: Int = 1,
    targetSize: Size = Size(600, 600),
    anchorIndex: Int? = null
) {
    if (!isActive || queue.isEmpty()) return
    val context = LocalContext.current
    val imageLoader = context.imageLoader
    val requestTargetSize = remember(targetSize) {
        safeAlbumArtTargetSize(targetSize)
    }

    LaunchedEffect(pagerState, queue, anchorIndex, requestTargetSize) {
        snapshotFlow { 
            // If the user is manually scrolling, follow the PagerState.
            // If the Pager is idle, prioritize the provided anchorIndex (which is tied to the current song)
            // to avoid fetching neighbors of a stale index after a queue shift.
            if (pagerState.isScrollInProgress) pagerState.currentPage 
            else anchorIndex ?: pagerState.currentPage 
        }
            .distinctUntilChanged()
            .collect { page ->
                val indices = (page - radius..page + radius)
                    .filter { it in queue.indices && it != page }
                indices.forEach { idx ->
                    val song = queue[idx]
                    MediaItemBuilder.resolveArtworkUri(song.albumArtUriString, song.id, song.youtubeId)?.let { uri ->
                        albumArtPreviewUrl(uri)?.let { preview ->
                            val previewKey = albumArtMemoryCacheKey(preview, AlbumArtPreviewSize)
                            if (previewKey != null && imageLoader.memoryCache?.get(MemoryCache.Key(previewKey)) == null) {
                                imageLoader.enqueue(
                                    coil.request.ImageRequest.Builder(context)
                                        .data(preview)
                                        .size(AlbumArtPreviewSize)
                                        .precision(Precision.INEXACT)
                                        .diskCacheKey(smartImageCanonicalDiskCacheKey(preview))
                                        .memoryCacheKey(previewKey)
                                        .build()
                                )
                            }
                        }
                        val diskPolicy = if (LocalArtworkUri.isLocalArtworkUri(uri)) coil.request.CachePolicy.DISABLED else coil.request.CachePolicy.ENABLED
                        val memoryCacheKey = albumArtMemoryCacheKey(uri, requestTargetSize)
                        val diskCacheKey = if (diskPolicy == CachePolicy.DISABLED) null else smartImageCanonicalDiskCacheKey(uri)
                        if (memoryCacheKey != null &&
                            imageLoader.memoryCache?.get(MemoryCache.Key(memoryCacheKey)) != null
                        ) return@let
                        val req = coil.request.ImageRequest.Builder(context)
                            .data(uri)
                            .size(requestTargetSize)
                            .precision(Precision.INEXACT)
                            .memoryCachePolicy(coil.request.CachePolicy.ENABLED)
                            .apply {
                                if (memoryCacheKey != null) {
                                    memoryCacheKey(memoryCacheKey)
                                }
                                if (diskCacheKey != null) {
                                    diskCacheKey(diskCacheKey)
                                }
                            }
                            .diskCachePolicy(diskPolicy)
                            .networkCachePolicy(coil.request.CachePolicy.ENABLED)
                            .allowHardware(true)
                            .build()
                        imageLoader.enqueue(req) // fire-and-forget
                    }
                }
            }
    }
}
