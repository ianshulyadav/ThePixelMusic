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
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.compose.ui.platform.LocalDensity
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
import coil.size.Size // Import Coil's Size
import coil.memory.MemoryCache
import com.unshoo.pixelmusic.data.image.TELEGRAM_ONLINE_ART
import coil.compose.SubcomposeAsyncImage
import coil.compose.SubcomposeAsyncImageContent
import com.unshoo.pixelmusic.R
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

    val density = LocalDensity.current.density
    val clippedModifier = modifier.clip(shape)
    val requestTargetSize = remember(targetSize, effectiveQuality, isThumbnail, density) {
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
        if (model is String) {
            val w = (requestTargetSize.width as? coil.size.Dimension.Pixels)?.px ?: 0
            val h = (requestTargetSize.height as? coil.size.Dimension.Pixels)?.px ?: 0
            if (isThumbnail) {
                MemoryCache.Key("${model}_thumb_${w}x${h}")
            } else if (w > 0 && h > 0) {
                MemoryCache.Key("${model}_${w}x${h}")
            } else {
                MemoryCache.Key(model)
            }
        } else {
            null
        }
    }

    // Slow / flaky network: a failed remote cover used to stay on the placeholder forever.
    // Retry a few times with backoff; the nonce only changes after an error.
    var artRetryNonce by remember(model) { mutableIntStateOf(0) }
    val isRemoteModel = remember(model) {
        val str = (model as? String) ?: (model as? Uri)?.toString()
        str != null && (str.startsWith("http://") || str.startsWith("https://") || str.contains("/remote"))
    }
    val retryScope = rememberCoroutineScope()

    val request = remember(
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

        val isInMemoryCache = if (useMemoryCache && memoryCacheKey != null) {
            context.imageLoader.memoryCache?.get(memoryCacheKey) != null
        } else {
            false
        }

        val effectiveCrossfade = if (performanceModeEnabled || isThumbnail || isInMemoryCache || crossfadeDurationMillis <= 0) {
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

        if (optimizedModel is ImageRequest) {
            optimizedModel.newBuilder(context)
                .size(requestTargetSize)
                .crossfade(effectiveCrossfade)
                .diskCachePolicy(effectiveDiskCachePolicy)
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
                .size(requestTargetSize)
                // PERF: use the URL as a memory cache key so that returning
                // to a tab or scrolling rapidly instantly shows the cached bitmap
                // instead of flashing a blank/decode frame or firing recomposition animations.
                .apply {
                    if (memoryCacheKey != null) {
                        memoryCacheKey(memoryCacheKey)
                        placeholderMemoryCacheKey(memoryCacheKey)
                    }
                }
                .build()
        }
    }

    AsyncImage(
        model = request,
        contentDescription = contentDescription,
        modifier = clippedModifier,
        contentScale = contentScale,
        colorFilter = colorFilter,
        alpha = alpha,
        placeholder = if (placeholderResId != 0) painterResource(placeholderResId) else null,
        error = if (errorResId != 0) painterResource(errorResId) else null,
        onLoading = { state -> onState?.invoke(state) },
        onSuccess = { state ->
            com.unshoo.pixelmusic.utils.perf.PerfTracker.markFirstAlbumArt()
            onState?.invoke(state)
        },
        onError = { state ->
            onState?.invoke(state)
            if (isRemoteModel && artRetryNonce < SmartImageRetryDelaysMs.size) {
                val attempt = artRetryNonce
                val failedUrl = request.data.toString()
                val missingMaxRes = com.unshoo.pixelmusic.data.image.YouTubeThumbnailCache.isMaxResUrl(failedUrl)
                if (missingMaxRes) {
                    com.unshoo.pixelmusic.data.image.YouTubeThumbnailCache.markMaxResMissingForUrl(failedUrl)
                }
                retryScope.launch {
                    kotlinx.coroutines.delay(if (missingMaxRes) 0L else SmartImageRetryDelaysMs[attempt])
                    artRetryNonce = attempt + 1
                }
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
                // Big cards: hqdefault is 480x360 with letterbox bars, so the cropped square
                // is only ~270px and looks blurry. Try the 1280x720 frame first; not every
                // video has one, so the error retry (and shared negative cache) falls back to hqdefault.
                requestedPx >= SmartImageBuckets.CARD_PX &&
                    artRetryNonce == 0 &&
                    !com.unshoo.pixelmusic.data.image.YouTubeThumbnailCache.isMaxResMissing(videoId) ->
                    "https://i.ytimg.com/vi/$videoId/maxresdefault.jpg"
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

    fun buildRequest(requestData: Any, withMaxResFallback: Boolean): ImageRequest =
        ImageRequest.Builder(appContext)
            .data(requestData)
            .size(size)
            .allowHardware(true)
            .apply {
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) bitmapConfig(Bitmap.Config.HARDWARE)
                if (key != null) memoryCacheKey(key)
                if (withMaxResFallback &&
                    requestData is String &&
                    com.unshoo.pixelmusic.data.image.YouTubeThumbnailCache.isMaxResUrl(requestData)
                ) {
                    listener(
                        onError = { _, _ ->
                            com.unshoo.pixelmusic.data.image.YouTubeThumbnailCache.markMaxResMissingForUrl(requestData)
                            val fallbackUrl = smartImageOptimizedModel(model, size, isThumbnail = false, artRetryNonce = 1)
                            if (fallbackUrl != null && fallbackUrl != requestData) {
                                appContext.imageLoader.enqueue(buildRequest(fallbackUrl, withMaxResFallback = false))
                            }
                        }
                    )
                }
            }
            .memoryCachePolicy(CachePolicy.ENABLED)
            .diskCachePolicy(if (isLocal) CachePolicy.DISABLED else CachePolicy.ENABLED)
            .build()

    appContext.imageLoader.enqueue(buildRequest(data, withMaxResFallback = true))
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
    var telegramOnlineArt by androidx.compose.runtime.mutableStateOf(true)
    var isMeteredNetwork by androidx.compose.runtime.mutableStateOf(false)
    // Default to MEDIUM (512 px) to match UserPreferencesRepository so cold start never fetches
    // 1024 px covers before DataStore emits its first value.
    var albumArtQualityWifi by androidx.compose.runtime.mutableStateOf(AlbumArtQuality.MEDIUM)
    var albumArtQualityMobile by androidx.compose.runtime.mutableStateOf(AlbumArtQuality.MEDIUM)
    var performanceModeEnabled by androidx.compose.runtime.mutableStateOf(false)
    @Volatile
    var isLowRamDevice: Boolean = false
        private set
    @Volatile
    var isConstrainedDevice: Boolean = false
        private set

    @Volatile
    var isInitialized = false
        private set(value) { field = value }
    private val cacheScope = kotlinx.coroutines.CoroutineScope(
        kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Main.immediate
    )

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
