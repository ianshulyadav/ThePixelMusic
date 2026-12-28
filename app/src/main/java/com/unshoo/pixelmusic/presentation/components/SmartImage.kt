package com.unshoo.pixelmusic.presentation.components

import android.graphics.Bitmap
import android.net.Uri
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.Alignment
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.unit.dp

import androidx.compose.ui.unit.Dp
import coil.imageLoader
import coil.compose.AsyncImage
import coil.compose.AsyncImagePainter
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Precision
import coil.size.Size // Import Coil's Size
import coil.memory.MemoryCache
import com.unshoo.pixelmusic.data.image.TELEGRAM_ONLINE_ART
import coil.compose.SubcomposeAsyncImage
import coil.compose.SubcomposeAsyncImageContent
import com.unshoo.pixelmusic.R
import com.unshoo.pixelmusic.presentation.utils.CardColorExtractor
import com.unshoo.pixelmusic.utils.LocalArtworkUri
import com.unshoo.pixelmusic.utils.MediaItemBuilder
import androidx.compose.runtime.collectAsState
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import com.unshoo.pixelmusic.presentation.viewmodel.ConnectivityStateHolder
import com.unshoo.pixelmusic.data.preferences.UserPreferencesRepository
import com.unshoo.pixelmusic.data.preferences.AlbumArtQuality
import kotlinx.coroutines.launch
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Dispatchers

@EntryPoint
@InstallIn(SingletonComponent::class)
interface SmartImageEntryPoint {
    fun connectivityStateHolder(): ConnectivityStateHolder
    fun userPreferencesRepository(): UserPreferencesRepository
}

// OPTIMIZED: Static pre-compiled regex to avoid allocation per SmartImage composable
private object SmartImageRegex {
    val sizeParamRegex = Regex("=[ws]\\d+.*")
    val sizeParamRegex2 = Regex("/[ws]\\d+.*")
    val youtubeViRegex = Regex("/vi(?:_webp)?/([^/]+)/")
}

object SmartImageBuckets {
    const val COMPACT_PX = 96
    const val LIST_ROW_PX = 128
    const val INTERMEDIATE_PX = 256
    const val EXPLORE_CARD_PX = 384
    const val CARD_PX = 512
    const val HERO_PX = 1024
}

val SmartImageCompactBucket = Size(SmartImageBuckets.COMPACT_PX, SmartImageBuckets.COMPACT_PX)
val SmartImageListBucket = Size(SmartImageBuckets.LIST_ROW_PX, SmartImageBuckets.LIST_ROW_PX)
val SmartImageIntermediateBucket = Size(SmartImageBuckets.INTERMEDIATE_PX, SmartImageBuckets.INTERMEDIATE_PX)
val SmartImageExploreCardBucket = Size(SmartImageBuckets.EXPLORE_CARD_PX, SmartImageBuckets.EXPLORE_CARD_PX)
val SmartImageCardBucket = Size(SmartImageBuckets.CARD_PX, SmartImageBuckets.CARD_PX)
val SmartImageHeroBucket = Size(SmartImageBuckets.HERO_PX, SmartImageBuckets.HERO_PX)

val SmartImageCompactListTargetSize = SmartImageCompactBucket
val SmartImageListTargetSize = SmartImageListBucket
val SmartImageIntermediateTargetSize = SmartImageIntermediateBucket
val SmartImageExploreCardTargetSize = SmartImageExploreCardBucket
val SmartImageCardTargetSize = SmartImageCardBucket
val SmartImageLargeCardTargetSize = SmartImageHeroBucket
/** Request size of the full player's cover; the queue prefetch warms exactly this size. */
val PlayerCoverTargetSize = Size(1024, 1024)
private val DefaultSmartImageSize = SmartImageExploreCardTargetSize

/**
 * Snaps a raw pixel dimension to the nearest density-aware resolution ladder bucket.
 * Standard ladder steps: 96px, 128px, 256px, 384px, 512px, 1024px.
 */
fun smartImageBucketForPx(rawPx: Int, isThumbnail: Boolean = false): Int {
    if (isThumbnail) {
        return if (rawPx <= 96) 96 else 128
    }
    return when {
        rawPx <= 112 -> 96
        rawPx <= 192 -> 128
        rawPx <= 320 -> 256
        rawPx <= 448 -> 384
        rawPx <= 768 -> 512
        else -> 1024
    }
}

/**
 * Interface contract provider for Explore Screen and other presentation composables:
 * Maps card DP dimension and device display density into standard resolution buckets.
 */
fun smartImageTargetSizeFor(widthDp: Dp, density: Float, isThumbnail: Boolean = false): Size {
    if (widthDp <= 0.dp) return if (isThumbnail) SmartImageListBucket else SmartImageExploreCardBucket
    val rawPx = kotlin.math.round(widthDp.value * density).toInt()
    val bucketDim = smartImageBucketForPx(rawPx, isThumbnail)
    return Size(bucketDim, bucketDim)
}

@Composable
fun SmartImage(
    model: Any?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    placeholderResId: Int = R.drawable.ic_music_placeholder,
    errorResId: Int = R.drawable.ic_music_placeholder,
    shape: Shape = RectangleShape,
    contentScale: ContentScale = ContentScale.Crop,
    alignment: Alignment = Alignment.Center,
    // BUGFIX (was: 300ms crossfade everywhere): the previous default
    // of 300ms applied to every thumbnail in every LazyColumn, which
    // meant scrolling the library fired 6-8 crossfade animations per
    // second, each forcing a recomposition of the surrounding card.
    // 120ms is long enough to look polished on the full-player cover,
    // and short enough that scrolling lists don't visibly queue.
    // In list/card contexts or thumbnails, disable crossfade to prevent frame jank during scrolling
    crossfadeDurationMillis: Int = 0,
    useDiskCache: Boolean = true,
    useMemoryCache: Boolean = true,
    allowHardware: Boolean = true,
    targetSize: Size = DefaultSmartImageSize,
    colorFilter: ColorFilter? = null,
    alpha: Float = 1f,
    placeholderModel: Any? = null,
    placeHolderBackgroundColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    isThumbnail: Boolean = false,
    onState: ((AsyncImagePainter.State) -> Unit)? = null
) {
    val context = LocalContext.current
    if (!SmartImageCache.isInitialized) {
        val appContext = context.applicationContext
        val entryPoint = EntryPointAccessors.fromApplication(appContext, SmartImageEntryPoint::class.java)
        SmartImageCache.initialize(
            connectivityStateHolder = entryPoint.connectivityStateHolder(),
            userPreferencesRepository = entryPoint.userPreferencesRepository(),
            context = appContext
        )
    }

    val isMeteredNetwork = SmartImageCache.isMeteredNetwork
    val albumArtQualityWifi = SmartImageCache.albumArtQualityWifi
    val albumArtQualityMobile = SmartImageCache.albumArtQualityMobile
    val performanceModeEnabled = SmartImageCache.performanceModeEnabled

    val effectiveQuality = effectiveAlbumArtQuality(
        preferred = if (isMeteredNetwork) albumArtQualityMobile else albumArtQualityWifi,
        performanceModeEnabled = performanceModeEnabled,
        isLowRamDevice = SmartImageCache.isLowRamDevice,
        isConstrainedDevice = SmartImageCache.isConstrainedDevice
    )

    val requestTargetSize = remember(targetSize, effectiveQuality, isThumbnail) {
        val effectiveTargetSize = if (isThumbnail && targetSize == DefaultSmartImageSize) {
            SmartImageListTargetSize
        } else {
            targetSize
        }
        val baseSize = safeAlbumArtTargetSize(effectiveTargetSize)
        val maxSize = if (isThumbnail) {
            SmartImageBuckets.LIST_ROW_PX
        } else {
            effectiveQuality.maxSize
        }
        val rawW = (baseSize.width as? coil.size.Dimension.Pixels)?.px
        val rawH = (baseSize.height as? coil.size.Dimension.Pixels)?.px
        val limit = if (maxSize > 0) maxSize else MaxSafeAlbumArtDimensionPx
        val boundedW = if (rawW != null) rawW.coerceIn(1, limit) else limit
        val boundedH = if (rawH != null) rawH.coerceIn(1, limit) else limit
        val maxDim = maxOf(boundedW, boundedH)
        val bucketDim = smartImageBucketForPx(maxDim, isThumbnail)
        Size(bucketDim, bucketDim)
    }

    // Handle direct models (Bitmap, Vector, etc) early to avoid ImageRequest overhead
    if (model == null || model is ImageVector || model is Painter || model is ImageBitmap || model is Bitmap) {
        val clippedModifier = modifier.clip(shape)
        if (model == null) {
            if (placeholderResId != 0) {
                Placeholder(
                    modifier = clippedModifier,
                    drawableResId = placeholderResId,
                    contentDescription = contentDescription,
                    containerColor = placeHolderBackgroundColor,
                    iconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    alpha = alpha
                )
            } else {
                Box(modifier = clippedModifier.background(placeHolderBackgroundColor))
            }
        } else {
            handleDirectModel(
                data = model,
                modifier = clippedModifier,
                contentDescription = contentDescription,
                contentScale = contentScale,
                colorFilter = colorFilter,
                alpha = alpha
            )
        }
        return
    }

    // Size-qualified memory cache key so thumbnail and full-size bitmaps don't collide or evict each other
    val telegramOnlineArt = if ((model is String || model is Uri) && model.toString().startsWith("telegram_art://")) {
        SmartImageCache.telegramOnlineArt
    } else null
    val memoryCacheKey = remember(model, requestTargetSize, isThumbnail) {
        smartImageMemoryCacheKey(model, requestTargetSize, isThumbnail)
    }

    // Slow / flaky network: retry transient errors with backoff using LaunchedEffect only when an
    // error actually happens — avoids allocating a rememberCoroutineScope() per list cell.
    // YouTube maxresdefault -> sddefault -> hqdefault 404 fallbacks are handled transparently inside
    // ArtworkSingleFlightInterceptor, so they never bounce through here.
    var artRetryNonce by remember(model) { mutableIntStateOf(0) }
    var pendingRetryAttempt by remember(model) { mutableIntStateOf(-1) }
    val isRemoteModel = remember(model) {
        val str = (model as? String) ?: (model as? Uri)?.toString()
        str != null && (str.startsWith("http://") || str.startsWith("https://") || str.contains("/remote"))
    }
    if (pendingRetryAttempt >= 0 && pendingRetryAttempt < SmartImageRetryDelaysMs.size) {
        LaunchedEffect(model, pendingRetryAttempt) {
            kotlinx.coroutines.delay(SmartImageRetryDelaysMs[pendingRetryAttempt])
            artRetryNonce = pendingRetryAttempt + 1
            pendingRetryAttempt = -1
        }
    }

    val feedMotion = LocalFeedArtworkMotion.current
    val rememberFeedCover = feedMotion != null && LocalFeedTint.current != FeedTint.Disabled
    val request = remember(
        feedMotion,
        performanceModeEnabled,
        telegramOnlineArt,
        artRetryNonce,
        context,
        model,
        crossfadeDurationMillis,
        useDiskCache,
        useMemoryCache,
        allowHardware,
        requestTargetSize,
        memoryCacheKey,
        isThumbnail
    ) {
        val optimizedModel = smartImageOptimizedModel(model, requestTargetSize, isThumbnail, artRetryNonce)

        val shouldCheckCrossfadeCache = crossfadeDurationMillis > 0 && !performanceModeEnabled && !isThumbnail
        // Only check on request creation. Existing artwork stays attached throughout the fling.
        val fastScroll = feedMotion?.isFastScroll() == true && memoryCacheKey != null
        // A warm full-size hit also avoids scanning lower-resolution placeholder keys.
        val checkPlaceholder = !isThumbnail && (requestTargetSize.width as? coil.size.Dimension.Pixels)?.px
            ?.let { it > SmartImageBuckets.COMPACT_PX } == true
        val isInMemoryCache = if ((fastScroll || shouldCheckCrossfadeCache || checkPlaceholder) && useMemoryCache && memoryCacheKey != null) {
            context.imageLoader.memoryCache?.get(memoryCacheKey) != null
        } else {
            false
        }

        val effectiveCrossfade = if (!shouldCheckCrossfadeCache || isInMemoryCache) {
            0
        } else {
            crossfadeDurationMillis
        }

        val isStableLocalArtwork = when (optimizedModel) {
            is String -> LocalArtworkUri.isLocalArtworkUri(optimizedModel)
            is android.net.Uri -> LocalArtworkUri.isLocalArtworkUri(optimizedModel)
            else -> false
        }
        val effectiveDiskCachePolicy = if (!useDiskCache || isStableLocalArtwork) CachePolicy.DISABLED else CachePolicy.ENABLED
        val diskCacheKey = if (effectiveDiskCachePolicy == CachePolicy.ENABLED) {
            smartImageCanonicalDiskCacheKey(optimizedModel)
        } else {
            null
        }
        val placeholderKey = if (useMemoryCache && !isThumbnail && !isInMemoryCache) {
            smartImageLowResPlaceholderKey(context, model, requestTargetSize)
        } else {
            null
        }

        if (optimizedModel is ImageRequest) {
            optimizedModel.newBuilder(context)
                .size(requestTargetSize)
                .precision(Precision.INEXACT)
                .crossfade(effectiveCrossfade)
                .diskCachePolicy(effectiveDiskCachePolicy)
                .apply {
                    if (diskCacheKey != null && optimizedModel.diskCacheKey == null) {
                        diskCacheKey(diskCacheKey)
                    }
                    if (memoryCacheKey != null && optimizedModel.memoryCacheKey == null) {
                        memoryCacheKey(memoryCacheKey)
                    }
                    if (placeholderKey != null && optimizedModel.placeholderMemoryCacheKey == null) {
                        placeholderMemoryCacheKey(placeholderKey)
                    }
                }
                .build()
        } else {
            ImageRequest.Builder(context)
                .data(optimizedModel)
                .apply { telegramOnlineArt?.let { setParameter(TELEGRAM_ONLINE_ART, it) } }
                .crossfade(effectiveCrossfade)
                .diskCachePolicy(effectiveDiskCachePolicy)
                .memoryCachePolicy(if (useMemoryCache) CachePolicy.ENABLED else CachePolicy.DISABLED)
                .allowHardware(allowHardware)
                .apply {
                    if (allowHardware && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                        bitmapConfig(Bitmap.Config.HARDWARE)
                    }
                }
                .apply {
                    if (fastScroll && !isInMemoryCache) size(FlingArtworkSize(requestTargetSize))
                    else size(requestTargetSize)
                }
                .precision(Precision.INEXACT)
                .apply {
                    if (diskCacheKey != null) {
                        diskCacheKey(diskCacheKey)
                    }
                    if (memoryCacheKey != null) {
                        memoryCacheKey(memoryCacheKey)
                    }
                    if (placeholderKey != null) {
                        placeholderMemoryCacheKey(placeholderKey)
                    }
                }
                .build()
        }
    }

    AsyncImage(
        model = request,
        contentDescription = contentDescription,
        // AsyncImage already clips to its rectangular bounds.
        modifier = if (shape === RectangleShape) modifier else modifier.clip(shape),
        contentScale = contentScale,
        colorFilter = colorFilter,
        alpha = alpha,
        placeholder = if (placeholderResId != 0) painterResource(placeholderResId) else null,
        error = if (errorResId != 0) painterResource(errorResId) else null,
        onLoading = { state -> onState?.invoke(state) },
        onSuccess = { state ->
            com.unshoo.pixelmusic.utils.perf.PerfTracker.markFirstAlbumArt()
            val diskKey = state.result.diskCacheKey
            val data = request.data
            if (rememberFeedCover && model is String && data is String && diskKey != null) {
                CardColorExtractor.rememberCover(model, data, diskKey)
            }
            onState?.invoke(state)
        },
        onError = { state ->
            onState?.invoke(state)
            if (isRemoteModel && artRetryNonce < SmartImageRetryDelaysMs.size && pendingRetryAttempt < 0) {
                val failedUrl = request.data.toString()
                if (com.unshoo.pixelmusic.data.image.YouTubeThumbnailCache.isMaxResUrl(failedUrl)) {
                    com.unshoo.pixelmusic.data.image.YouTubeThumbnailCache.markMaxResMissingForUrl(failedUrl)
                }
                pendingRetryAttempt = artRetryNonce
            }
        }
    )
}

/**
 * The exact data SmartImage loads for [model] at [requestTargetSize]: artwork wrappers unwrapped
 * and Google/YouTube URLs rewritten to the bucket size. Shared with [prefetchSmartImage] so a
 * prefetch downloads the same URL the UI will ask for (it used to fetch a different URL, so the
 * player never got a cache hit and every skip waited on the network).
 */
internal fun smartImageOptimizedModel(
    model: Any?,
    requestTargetSize: Size,
    isThumbnail: Boolean,
    artRetryNonce: Int = 0
): Any? {
    val rawUnwrapped = when (model) {
        is String -> MediaItemBuilder.unwrapArtworkUri(model) ?: model
        is Uri -> MediaItemBuilder.unwrapArtworkUri(model.toString())?.let(Uri::parse) ?: model
        else -> model
    }
    return if (rawUnwrapped is String && (rawUnwrapped.contains("googleusercontent.com") || rawUnwrapped.contains("ggpht.com"))) {
        val unwrappedStr = rawUnwrapped
        val widthPx = (requestTargetSize.width as? coil.size.Dimension.Pixels)?.px ?: (if (isThumbnail) SmartImageBuckets.LIST_ROW_PX else SmartImageBuckets.CARD_PX)
        val heightPx = (requestTargetSize.height as? coil.size.Dimension.Pixels)?.px ?: (if (isThumbnail) SmartImageBuckets.LIST_ROW_PX else SmartImageBuckets.CARD_PX)
        val targetDim = maxOf(widthPx, heightPx)
        val bucketDim = smartImageBucketForPx(targetDim, isThumbnail)
        if (com.unshoo.pixelmusic.data.remote.youtube.isSignedGoogleThumbnailUrl(unwrappedStr)) {
            unwrappedStr
        } else if (SmartImageRegex.sizeParamRegex2.containsMatchIn(unwrappedStr) && !unwrappedStr.contains("=w") && !unwrappedStr.contains("=s")) {
            val sizeStr = if (bucketDim >= 1024) "=w1024-h1024-l90-rj" else "=w$bucketDim-h$bucketDim-c-rj"
            unwrappedStr.replace(SmartImageRegex.sizeParamRegex2, sizeStr.replace("=", "/"))
        } else {
            com.unshoo.pixelmusic.data.remote.youtube.rewriteGoogleThumbnailUrl(
                unwrappedStr,
                widthPx = bucketDim,
                cropSquare = bucketDim < 1024
            )
        }
    } else if (rawUnwrapped is String && (rawUnwrapped.contains("i.ytimg.com") || rawUnwrapped.contains("img.youtube.com"))) {
        val match = SmartImageRegex.youtubeViRegex.find(rawUnwrapped)
        if (match != null) {
            val videoId = match.groupValues[1]
            val requestedPx = maxOf(
                (requestTargetSize.width as? coil.size.Dimension.Pixels)?.px ?: 0,
                (requestTargetSize.height as? coil.size.Dimension.Pixels)?.px ?: 0
            )
            when {
                isThumbnail -> "https://i.ytimg.com/vi/$videoId/mqdefault.jpg"
                // Big cards: hqdefault is 480x360 with letterbox bars; let ArtworkSingleFlightInterceptor
                // step down maxresdefault -> sddefault -> hqdefault transparently in one round-trip.
                requestedPx >= SmartImageBuckets.CARD_PX && artRetryNonce == 0 ->
                    com.unshoo.pixelmusic.data.image.YouTubeThumbnailCache.bestAvailableUrl(videoId)
                else -> "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
            }
        } else {
            rawUnwrapped
        }
    } else if (rawUnwrapped is String && rawUnwrapped.startsWith("/")) {
        java.io.File(rawUnwrapped)
    } else {
        rawUnwrapped
    }
}

/** SmartImage's memory cache key for a String [model] at [requestTargetSize]. */
internal fun smartImageMemoryCacheKey(model: Any?, requestTargetSize: Size, isThumbnail: Boolean): MemoryCache.Key? {
    if (model !is String) return null
    val w = (requestTargetSize.width as? coil.size.Dimension.Pixels)?.px ?: 0
    val h = (requestTargetSize.height as? coil.size.Dimension.Pixels)?.px ?: 0
    return if (isThumbnail) {
        MemoryCache.Key("${model}_thumb_${w}x${h}")
    } else if (w > 0 && h > 0) {
        MemoryCache.Key("${model}_${w}x${h}")
    } else {
        MemoryCache.Key(model)
    }
}

/**
 * Canonical disk cache key for non-local artwork so identical URLs/tiers reuse disk entries
 * without duplicating files per caller.
 */
internal fun smartImageCanonicalDiskCacheKey(model: Any?): String? {
    val raw = when (model) {
        is String -> model
        is Uri -> model.toString()
        is ImageRequest -> (model.data as? String) ?: (model.data as? Uri)?.toString()
        else -> null
    }?.takeIf { it.isNotBlank() } ?: return null
    if (LocalArtworkUri.isLocalArtworkUri(raw) || raw.startsWith("telegram_art://") || raw.startsWith("/")) {
        return null
    }
    val ytVideoId = com.unshoo.pixelmusic.data.image.YouTubeThumbnailCache.extractVideoId(raw)
    val ytQuality = com.unshoo.pixelmusic.data.image.YouTubeThumbnailCache.extractQuality(raw)
    return if (ytVideoId != null && ytQuality != null) {
        "ytimg_${ytVideoId}_${ytQuality}"
    } else {
        raw
    }
}

private val placeholderSizes = intArrayOf(
    SmartImageBuckets.EXPLORE_CARD_PX, SmartImageBuckets.INTERMEDIATE_PX,
    SmartImageBuckets.LIST_ROW_PX, SmartImageBuckets.COMPACT_PX,
)

/**
 * Finds an already-cached lower-resolution variant of [model] to display immediately as a
 * placeholder while a larger cover loads (instead of pointing placeholderMemoryCacheKey at
 * the same key that just missed).
 */
private fun smartImageLowResPlaceholderKey(
    context: android.content.Context,
    model: Any?,
    targetSize: Size
): MemoryCache.Key? {
    if (model !is String) return null
    val px = (targetSize.width as? coil.size.Dimension.Pixels)?.px ?: return null
    if (px <= SmartImageBuckets.COMPACT_PX) return null
    val cache = context.imageLoader.memoryCache ?: return null
    // Avoid allocating six keys and probing larger bitmaps for every small list image.
    for (bucket in placeholderSizes) {
        if (bucket >= px) continue
        val key = MemoryCache.Key("${model}_${bucket}x${bucket}")
        if (cache[key] != null) return key
        if (bucket <= SmartImageBuckets.LIST_ROW_PX) {
            val thumb = MemoryCache.Key("${model}_thumb_${bucket}x${bucket}")
            if (cache[thumb] != null) return thumb
        }
    }
    return null
}

internal fun effectiveAlbumArtQuality(
    preferred: AlbumArtQuality,
    performanceModeEnabled: Boolean,
    isLowRamDevice: Boolean,
    isConstrainedDevice: Boolean
): AlbumArtQuality = when {
    performanceModeEnabled || isLowRamDevice -> AlbumArtQuality.LOW
    isConstrainedDevice && (preferred == AlbumArtQuality.HIGH || preferred == AlbumArtQuality.ORIGINAL) ->
        AlbumArtQuality.MEDIUM
    else -> preferred
}

/** Same size SmartImage settles on for a non-thumbnail request of [targetSize]. */
internal fun smartImageRequestSize(targetSize: Size): Size {
    val quality = effectiveAlbumArtQuality(
        preferred = if (SmartImageCache.isMeteredNetwork) {
            SmartImageCache.albumArtQualityMobile
        } else {
            SmartImageCache.albumArtQualityWifi
        },
        performanceModeEnabled = SmartImageCache.performanceModeEnabled,
        isLowRamDevice = SmartImageCache.isLowRamDevice,
        isConstrainedDevice = SmartImageCache.isConstrainedDevice
    )
    val baseSize = safeAlbumArtTargetSize(targetSize)
    val limit = if (quality.maxSize > 0) quality.maxSize else MaxSafeAlbumArtDimensionPx
    val w = (baseSize.width as? coil.size.Dimension.Pixels)?.px?.coerceIn(1, limit) ?: limit
    val h = (baseSize.height as? coil.size.Dimension.Pixels)?.px?.coerceIn(1, limit) ?: limit
    val bucket = smartImageBucketForPx(maxOf(w, h), false)
    return Size(bucket, bucket)
}

/**
 * Warms the memory + disk cache with exactly what `SmartImage(model, targetSize = targetSize)`
 * will request, so showing it later is instant (used for the next songs in the queue).
 */
fun prefetchSmartImage(context: android.content.Context, model: String, targetSize: Size) {
    val appContext = context.applicationContext
    val size = smartImageRequestSize(targetSize)
    val data = smartImageOptimizedModel(model, size, isThumbnail = false) ?: return
    val key = smartImageMemoryCacheKey(model, size, isThumbnail = false)
    if (key != null && appContext.imageLoader.memoryCache?.get(key) != null) return
    val isLocal = (data as? String)?.let { LocalArtworkUri.isLocalArtworkUri(it) } ?: false
    val diskCacheKey = if (isLocal) null else smartImageCanonicalDiskCacheKey(data)

    val request = ImageRequest.Builder(appContext)
        .data(data)
        .size(size)
        .precision(Precision.INEXACT)
        .allowHardware(true)
        .apply {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) bitmapConfig(Bitmap.Config.HARDWARE)
            if (key != null) memoryCacheKey(key)
            if (diskCacheKey != null) diskCacheKey(diskCacheKey)
        }
        .memoryCachePolicy(CachePolicy.ENABLED)
        .diskCachePolicy(if (isLocal) CachePolicy.DISABLED else CachePolicy.ENABLED)
        .build()

    appContext.imageLoader.enqueue(request)
}

private val SmartImageRetryDelaysMs = longArrayOf(2_000L, 5_000L, 12_000L)

@Composable
private fun handleDirectModel(
    data: Any?,
    modifier: Modifier,
    contentDescription: String?,
    contentScale: ContentScale,
    colorFilter: ColorFilter?,
    alpha: Float
): Any? {
    return when (data) {
        is ImageVector -> {
            Image(
                imageVector = data,
                contentDescription = contentDescription,
                modifier = modifier,
                contentScale = contentScale,
                colorFilter = colorFilter,
                alpha = alpha
            )
            data
        }
        is Painter -> {
            Image(
                painter = data,
                contentDescription = contentDescription,
                modifier = modifier,
                contentScale = contentScale,
                colorFilter = colorFilter,
                alpha = alpha
            )
            data
        }
        is ImageBitmap -> {
            Image(
                bitmap = data,
                contentDescription = contentDescription,
                modifier = modifier,
                contentScale = contentScale,
                colorFilter = colorFilter,
                alpha = alpha
            )
            data
        }
        is Bitmap -> {
            Image(
                bitmap = data.asImageBitmap(),
                contentDescription = contentDescription,
                modifier = modifier,
                contentScale = contentScale,
                colorFilter = colorFilter,
                alpha = alpha
            )
            data
        }
        else -> null
    }
}

@Composable
private fun Placeholder(
    modifier: Modifier,
    @DrawableRes drawableResId: Int,
    contentDescription: String?,
    containerColor: Color,
    iconColor: Color,
    alpha: Float,
) {
    Box(
        modifier = modifier
            .alpha(alpha)
            .background(containerColor),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(drawableResId),
            contentDescription = contentDescription,
            colorFilter = ColorFilter.tint(iconColor),
            modifier = Modifier.size(32.dp),
            contentScale = ContentScale.Fit
        )
    }
}

object SmartImageCache {
    @Volatile
    var telegramOnlineArt: Boolean = true
    @Volatile
    var isMeteredNetwork: Boolean = false
    // Default to MEDIUM (512 px) to match UserPreferencesRepository so cold start never fetches
    // 1024 px covers before DataStore emits its first value.
    @Volatile
    var albumArtQualityWifi: AlbumArtQuality = AlbumArtQuality.MEDIUM
    @Volatile
    var albumArtQualityMobile: AlbumArtQuality = AlbumArtQuality.MEDIUM
    @Volatile
    var performanceModeEnabled: Boolean = false
    @Volatile
    var isLowRamDevice: Boolean = false
        private set
    @Volatile
    var isConstrainedDevice: Boolean = false
        private set

    @Volatile
    var isInitialized = false
        private set(value) { field = value }
    private val cacheScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun initialize(
        connectivityStateHolder: ConnectivityStateHolder,
        userPreferencesRepository: UserPreferencesRepository,
        context: android.content.Context? = null
    ) {
        if (isInitialized) return
        synchronized(this) {
            if (isInitialized) return
            isInitialized = true
            isLowRamDevice = com.unshoo.pixelmusic.utils.DevicePerformanceUtils.isLowRamDevice(context)
            isConstrainedDevice = com.unshoo.pixelmusic.utils.DevicePerformanceUtils.isConstrainedDevice(context)
        }

        // Pre-warm with initial values from ConnectivityStateHolder
        isMeteredNetwork = connectivityStateHolder.isMeteredNetwork.value

        cacheScope.launch {
            connectivityStateHolder.isMeteredNetwork.collect { isMeteredNetwork = it }
        }
        cacheScope.launch {
            userPreferencesRepository.albumArtQualityFlow.collect { albumArtQualityWifi = it }
        }
        cacheScope.launch {
            userPreferencesRepository.albumArtQualityMobileFlow.collect { albumArtQualityMobile = it }
        }
        cacheScope.launch {
            userPreferencesRepository.performanceModeEnabledFlow.collect { performanceModeEnabled = it }
        }
        cacheScope.launch {
            userPreferencesRepository.telegramUseOnlineAlbumArtFlow.collect { telegramOnlineArt = it }
        }
    }
}
