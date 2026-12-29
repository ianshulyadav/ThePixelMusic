package com.unshoo.pixelmusic.data.image

import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.drawable.BitmapDrawable
import android.media.MediaMetadataRetriever
import coil.fetch.DrawableResult
import android.net.Uri
import coil.ImageLoader
import coil.decode.DataSource
import coil.fetch.FetchResult
import coil.fetch.Fetcher
import coil.fetch.SourceResult
import coil.request.Options
import coil.request.ImageResult
import coil.intercept.Interceptor
import coil.memory.MemoryCache
import com.unshoo.pixelmusic.data.preferences.UserPreferencesRepository
import com.unshoo.pixelmusic.data.telegram.TelegramRepository
import com.unshoo.pixelmusic.data.telegram.isPlaceholderTelegramArtist
import com.unshoo.pixelmusic.data.telegram.parseTelegramArtistAndTitle
import kotlinx.coroutines.flow.first
import okio.Path.Companion.toPath
import org.drinkless.tdlib.TdApi
import timber.log.Timber
import java.io.File
import java.io.FileOutputStream
import javax.inject.Inject

import com.unshoo.pixelmusic.data.network.deezer.DeezerApiService
import com.unshoo.pixelmusic.data.remote.saavn.SaavnService
import com.unshoo.pixelmusic.data.remote.saavn.SaavnSong
import io.ktor.client.plugins.ClientRequestException
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.Dispatchers
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

internal const val TELEGRAM_ONLINE_ART = "telegramOnlineArt"

/** Choose the source before Coil checks memory, including for player and notification requests. */
internal class TelegramArtworkInterceptor(
    private val preferences: UserPreferencesRepository
) : Interceptor {
    companion object {
        private val prefScope = kotlinx.coroutines.CoroutineScope(
            kotlinx.coroutines.SupervisorJob() + Dispatchers.IO
        )
    }

    @Volatile
    private var cachedOnlineArt: Boolean? = null

    @Volatile
    private var observing = false

    private fun ensureObserving() {
        if (observing) return
        synchronized(this) {
            if (observing) return
            observing = true
            prefScope.launch {
                runCatching {
                    preferences.telegramUseOnlineAlbumArtFlow.collect { value ->
                        cachedOnlineArt = value
                    }
                }
            }
        }
    }

    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
        val request = chain.request
        val data = request.data
        if ((data !is String && data !is Uri) || !data.toString().startsWith("telegram_art://")) {
            return chain.proceed(request)
        }
        // Fast path: if SmartImage already attached the parameter, avoid touching DataStore.
        val existingParam = request.parameters.value<Boolean>(TELEGRAM_ONLINE_ART)
        val online = if (existingParam != null) {
            existingParam
        } else {
            ensureObserving()
            cachedOnlineArt ?: preferences.telegramUseOnlineAlbumArtFlow.first().also { cachedOnlineArt = it }
        }
        val builder = if (existingParam != null) {
            request.newBuilder()
        } else {
            request.newBuilder().setParameter(TELEGRAM_ONLINE_ART, online)
        }
        // Explicit keys bypass Coil's automatic parameter-based key generation.
        request.memoryCacheKey?.let { key ->
            if (!key.extras.containsKey(TELEGRAM_ONLINE_ART)) {
                builder.memoryCacheKey(MemoryCache.Key(key.key, key.extras + (TELEGRAM_ONLINE_ART to online.toString())))
            }
        }
        request.placeholderMemoryCacheKey?.let { key ->
            if (!key.extras.containsKey(TELEGRAM_ONLINE_ART)) {
                builder.placeholderMemoryCacheKey(MemoryCache.Key(key.key, key.extras + (TELEGRAM_ONLINE_ART to online.toString())))
            }
        }
        return chain.proceed(builder.build())
    }
}

/**
 * Custom Coil Fetcher for Telegram album art.
 * Handles URIs in format: telegram_art://chatId/messageId
 * 
 * Optimized to prevent blocking the UI thread for high-quality art downloads/searches.
 * Returns minithumbnail immediately and upgrades to high-quality in background.
 */
class TelegramCoilFetcher(
    private val context: Context,
    private val uri: Uri,
    private val telegramRepository: TelegramRepository,
    private val cacheDir: File,
    private val telegramCacheManager: com.unshoo.pixelmusic.data.telegram.TelegramCacheManager?,
    private val deezerApiService: DeezerApiService,
    private val preferOnline: Boolean
) : Fetcher {

    companion object {
        private val backgroundArtScope = kotlinx.coroutines.CoroutineScope(
            kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO
        )
        private val priorityArtScope = kotlinx.coroutines.CoroutineScope(
            kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO
        )
        private val recentlyLoggedFailures = ConcurrentHashMap<String, Long>()
        private const val LOG_FAILURE_COOLDOWN_MS = 60_000L
        private const val PRIORITY_INLINE_WAIT_MS = 1_500L
        private const val YTM_MIN_SPACING_MS = 2_000L
        private const val YTM_COOLDOWN_MS = 15 * 60_000L
        private val extractionMapMutex = Mutex()
        private val extractionLocks = ConcurrentHashMap<String, Mutex>()
        private val listFetchSemaphore = Semaphore(3)
        private val ytmFallbackSemaphore = Semaphore(1)
        @Volatile private var activePriorityKey: String? = null
        @Volatile private var ytmNextRequestAtMs: Long = 0L
        @Volatile private var ytmCooldownUntilMs: Long = 0L
        private val NON_ALNUM_REGEX = Regex("[^\\p{L}\\p{N}]+")
        private val AUDIO_EXT_REGEX = Regex(
            "\\.(?:mp3|flac|m4a|m4b|m4p|wav|ogg|opus|aac|ac3|ec3|eac3|ac4|alac|aiff|aif|wma|mka)$",
            RegexOption.IGNORE_CASE
        )
        private val LEADING_BRACKET_NUM_REGEX = Regex("^\\[\\d+]")
        private val LEADING_TRACK_NUM_REGEX = Regex("^\\d+\\s*-\\s*")
        private val FORMAT_TAG_SUFFIX_REGEX = Regex(
            "\\s*[(\\[](?:dolby\\s+atmos|dolby\\s+digital(?:\\s+plus)?|atmos|e?-?ac-?3|ac-?4|flac|hi-?res|lossless|alac|24\\s*bit|16\\s*bit)[)\\]]$",
            RegexOption.IGNORE_CASE
        )
        private val DEEZER_SIZE_REGEX = Regex("/\\d{2,4}x\\d{2,4}([\\-.])")

        fun prioritize(chatId: Long, messageId: Long) {
            activePriorityKey = "${chatId}_${messageId}"
        }

        fun prioritize(uriString: String?) {
            val clean = uriString?.substringBefore('?') ?: return
            if (!clean.startsWith("telegram_art://")) return
            val parts = clean.removePrefix("telegram_art://").split('/')
            val chatId = parts.getOrNull(0)?.toLongOrNull() ?: return
            val messageId = parts.getOrNull(1)?.toLongOrNull() ?: return
            prioritize(chatId, messageId)
        }

        fun hasOnlineCover(cacheDir: File, artKey: String): Boolean =
            onlineCoverFiles(cacheDir, artKey).any { it.exists() && it.length() > 0 }

        private fun onlineCoverFiles(cacheDir: File, artKey: String): List<File> = listOf(
            File(cacheDir, "telegram_deezer_art_${artKey}.jpg"),
            File(cacheDir, "telegram_saavn_art_${artKey}.jpg"),
            File(cacheDir, "telegram_ytm_art_${artKey}.jpg"),
        )

        private fun shouldLogFailure(key: String): Boolean {
            val now = System.currentTimeMillis()
            val lastLogged = recentlyLoggedFailures[key]
            return if (lastLogged == null || now - lastLogged > LOG_FAILURE_COOLDOWN_MS) {
                recentlyLoggedFailures[key] = now
                true
            } else false
        }
    }

    override suspend fun fetch(): FetchResult? {
        val chatId = uri.host?.toLongOrNull()
        val messageId = uri.pathSegments.firstOrNull()?.toLongOrNull()
        if (chatId == null || messageId == null) return null

        val key = "${chatId}_${messageId}"
        val isThumbRequest = uri.getQueryParameter("quality") == "thumb"

        if (!preferOnline) {
            // A cached web match must never mask the user's own artwork, even for placeholders.
            if (!isThumbRequest) {
                tryExtractEmbeddedArtIfSafe(chatId, messageId)?.let { path ->
                    return SourceResult(
                        source = coil.decode.ImageSource(path.toPath(), okio.FileSystem.SYSTEM),
                        mimeType = null,
                        dataSource = DataSource.DISK
                    )
                }
            }
            fastLocalResult(chatId, messageId, key, allowMinithumbnail = false)?.let { return it }
            telegramRepository.enqueueHighQualityArtFetch(chatId, messageId)
            return minithumbnailResult(chatId, messageId)
        }

        // Return any cached full-size cover immediately (Deezer, JioSaavn, YTM, TDLib thumbnail, or embedded).
        // Placeholder (?quality=thumb) requests never trigger network lookups.
        fastLocalResult(chatId, messageId, key, allowMinithumbnail = isThumbRequest)?.let { return it }
        if (isThumbRequest) return null

        val isPriority = key == activePriorityKey || uri.getQueryParameter("priority") == "high"
        if (isPriority) {
            // Active playing song bypasses the scrolling list queue so its cover arrives quickly.
            val priorityJob = priorityArtScope.async {
                runCatching { performDeepFetch(chatId, messageId, key, isPriority = true) }.getOrNull()
            }
            val immediate = withTimeoutOrNull(PRIORITY_INLINE_WAIT_MS) { priorityJob.await() }
            if (immediate != null) return immediate

            // Took longer than the inline window: finish detached and push an update when ready.
            priorityArtScope.launch {
                val lateResult = runCatching { priorityJob.await() }.getOrNull()
                if (lateResult != null) {
                    telegramCacheManager?.notifyEmbeddedArtExtracted(chatId, messageId)
                }
            }
            telegramRepository.enqueueHighQualityArtFetch(chatId, messageId)
            return minithumbnailResult(chatId, messageId)
        }

        // Non-active list rows fetch in the throttled background lane without blocking Coil's pool.
        backgroundArtScope.launch {
            val deepResult = runCatching { performDeepFetch(chatId, messageId, key, isPriority = false) }.getOrNull()
            if (deepResult != null) {
                telegramCacheManager?.notifyEmbeddedArtExtracted(chatId, messageId)
            }
        }

        // Last resort: return low-res minithumbnail immediately; background fetches will upgrade it.
        telegramRepository.enqueueHighQualityArtFetch(chatId, messageId)
        return minithumbnailResult(chatId, messageId)
    }

    /** Cached full-size covers, then TDLib's downloaded thumbnail, then (optionally) the minithumbnail. No network. */
    private suspend fun fastLocalResult(chatId: Long, messageId: Long, key: String, allowMinithumbnail: Boolean): FetchResult? {
        val embedded = File(cacheDir, "telegram_embedded_art_${key}.jpg")
        val telegram = telegramCacheManager?.getPersistentArtFile(chatId, messageId)
        val candidates = if (preferOnline) {
            onlineCoverFiles(cacheDir, key) + listOfNotNull(telegram, embedded)
        } else {
            listOfNotNull(embedded, telegram)
        }
        candidates.firstOrNull { it.exists() && it.length() > 0 }?.let { file ->
            return SourceResult(
                source = coil.decode.ImageSource(file.absolutePath.toPath(), okio.FileSystem.SYSTEM),
                mimeType = "image/jpeg",
                dataSource = DataSource.DISK
            )
        }

        val message = telegramRepository.getMessage(chatId, messageId) ?: return null
        val fileId = extractFileIdFromContent(message.content)
        if (fileId != null) {
            val file = telegramRepository.getFile(fileId)
            if (file?.local?.isDownloadingCompleted == true && !file.local.path.isNullOrEmpty()) {
                return SourceResult(
                    source = coil.decode.ImageSource(file.local.path.toPath(), okio.FileSystem.SYSTEM),
                    mimeType = null,
                    dataSource = DataSource.DISK
                )
            }
        }
        return if (allowMinithumbnail) minithumbnailResult(chatId, messageId) else null
    }

    private suspend fun minithumbnailResult(chatId: Long, messageId: Long): FetchResult? {
        val message = telegramRepository.getMessage(chatId, messageId) ?: return null
        val data = extractMinithumbnail(message.content) ?: return null
        val bitmap = BitmapFactory.decodeByteArray(data, 0, data.size) ?: return null
        return DrawableResult(
            drawable = BitmapDrawable(context.resources, bitmap),
            isSampled = true,
            dataSource = DataSource.MEMORY
        )
    }

    private suspend fun performDeepFetch(
        chatId: Long,
        messageId: Long,
        key: String,
        isPriority: Boolean,
    ): FetchResult? {
        val lock = extractionMapMutex.withLock { extractionLocks.getOrPut("online_$key") { Mutex() } }
        val onlineResult = lock.withLock {
            // Re-check any cached online cover after acquiring the single-flight lock.
            onlineCoverFiles(cacheDir, key).firstOrNull { it.exists() && it.length() > 0 }?.let { cached ->
                return@withLock fileSourceResult(cached, DataSource.DISK)
            }

            val message = telegramRepository.getMessage(chatId, messageId) ?: return@withLock null
            val rawTitle = when (val content = message.content) {
                is TdApi.MessageAudio -> content.audio.title?.takeIf { it.isNotBlank() } ?: content.audio.fileName ?: ""
                is TdApi.MessageDocument -> content.document.fileName ?: ""
                is TdApi.MessageVideo -> content.video.fileName ?: ""
                else -> ""
            }
            val rawArtist = (message.content as? TdApi.MessageAudio)?.audio?.performer
                ?.takeIf { !isPlaceholderTelegramArtist(it) }
                .orEmpty()
            val strippedTitle = cleanTitle(rawTitle)
            val (parsedArtist, parsedTitle) = if (rawArtist.isBlank()) {
                parseTelegramArtistAndTitle(strippedTitle, "")
            } else {
                rawArtist to strippedTitle
            }
            val artist = parsedArtist.trim()
            val cleanedTitle = stripFormatTags(parsedTitle)
            if (cleanedTitle.isBlank()) return@withLock null

            suspend fun runWithLane(block: suspend () -> File?): File? =
                if (isPriority) block() else listFetchSemaphore.withPermit { block() }

            // 1. Deezer (1000x1000) -> 2. JioSaavn (500x500) -> 3. Throttled YouTube Music fallback.
            val fetchedFile = runWithLane {
                fetchFromDeezer(key, cleanedTitle, artist)
                    ?: fetchFromSaavn(key, cleanedTitle, artist)
            } ?: fetchFromYouTubeMusic(key, cleanedTitle, artist)

            fetchedFile?.let { fileSourceResult(it, DataSource.NETWORK) }
        }
        if (onlineResult != null) return onlineResult

        // Try embedded art extraction
        val embeddedArtPath = tryExtractEmbeddedArtIfSafe(chatId, messageId)
        if (embeddedArtPath != null) {
            return SourceResult(
                source = coil.decode.ImageSource(embeddedArtPath.toPath(), okio.FileSystem.SYSTEM),
                mimeType = "image/jpeg",
                dataSource = DataSource.DISK
            )
        }

        return null
    }

    private fun fileSourceResult(file: File, dataSource: DataSource) = SourceResult(
        source = coil.decode.ImageSource(file.absolutePath.toPath(), okio.FileSystem.SYSTEM),
        mimeType = "image/jpeg",
        dataSource = dataSource,
    )

    private suspend fun fetchFromDeezer(key: String, cleanedTitle: String, artist: String): File? {
        val outFile = File(cacheDir, "telegram_deezer_art_${key}.jpg")
        if (outFile.exists() && outFile.length() > 0) return outFile
        val missMarker = File(cacheDir, "telegram_deezer_art_${key}_v2_none")
        if (missMarker.exists()) return null
        return try {
            val query = if (artist.isNotBlank()) {
                "track:\"$cleanedTitle\" artist:\"$artist\""
            } else cleanedTitle
            val searchResponse = deezerApiService.searchTrack(query, limit = 1)
            val coverUrl = searchResponse.data.firstOrNull()?.album?.let {
                it.coverXl ?: it.coverBig ?: it.coverMedium ?: it.cover
            }
            if (coverUrl == null) {
                missMarker.createNewFile()
                return null
            }
            downloadCoverAtomically(upgradeToHighResDeezerUrl(coverUrl), outFile, "telegram_deezer_art_${key}.tmp")
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    private suspend fun fetchFromSaavn(key: String, cleanedTitle: String, artist: String): File? {
        val outFile = File(cacheDir, "telegram_saavn_art_${key}.jpg")
        if (outFile.exists() && outFile.length() > 0) return outFile
        val missMarker = File(cacheDir, "telegram_saavn_art_${key}_v1_none")
        if (missMarker.exists()) return null
        val query = listOfNotNull(cleanedTitle, artist.takeIf { it.isNotBlank() }).joinToString(" ")
        val result = try {
            SaavnService.searchSongs(query, limit = 5)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            return null
        }
        val songs = result.getOrNull() ?: return null
        val coverUrl = pickBestSaavnCoverUrl(songs, cleanedTitle, artist)
        if (coverUrl == null) {
            missMarker.createNewFile()
            return null
        }
        return downloadCoverAtomically(coverUrl, outFile, "telegram_saavn_art_${key}.tmp")
    }

    private suspend fun fetchFromYouTubeMusic(key: String, cleanedTitle: String, artist: String): File? {
        val outFile = File(cacheDir, "telegram_ytm_art_${key}.jpg")
        if (outFile.exists() && outFile.length() > 0) return outFile
        val missMarker = File(cacheDir, "telegram_ytm_art_${key}_v2_none")
        if (missMarker.exists()) return null
        if (System.currentTimeMillis() < ytmCooldownUntilMs) return null

        return ytmFallbackSemaphore.withPermit {
            val now = System.currentTimeMillis()
            if (now < ytmCooldownUntilMs) return@withPermit null
            val waitMs = ytmNextRequestAtMs - now
            if (waitMs > 0L) delay(waitMs)
            ytmNextRequestAtMs = System.currentTimeMillis() + YTM_MIN_SPACING_MS

            val query = listOfNotNull(cleanedTitle, artist.takeIf { it.isNotBlank() }).joinToString(" ")
            val result = try {
                unshoo.ianshulyadav.pixelmusic.innertube.YouTube.search(
                    query,
                    unshoo.ianshulyadav.pixelmusic.innertube.YouTube.SearchFilter.FILTER_SONG,
                )
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                return@withPermit null
            }

            val failure = result.exceptionOrNull()
            if (failure != null) {
                val status = (failure as? ClientRequestException)?.response?.status
                if (status == HttpStatusCode.TooManyRequests || status == HttpStatusCode.Forbidden) {
                    ytmCooldownUntilMs = System.currentTimeMillis() + YTM_COOLDOWN_MS
                }
                return@withPermit null
            }

            val song = result.getOrNull()?.items
                ?.filterIsInstance<unshoo.ianshulyadav.pixelmusic.innertube.models.SongItem>()
                ?.firstOrNull { it.thumbnail.isNotBlank() }
            val coverUrl = com.unshoo.pixelmusic.data.remote.youtube.upgradeThumbnailUrlToHighQuality(song?.thumbnail)
            if (coverUrl.isNullOrBlank()) {
                missMarker.createNewFile()
                return@withPermit null
            }
            downloadCoverAtomically(coverUrl, outFile, "telegram_ytm_art_${key}.tmp")
        }
    }

    private suspend fun downloadCoverAtomically(url: String, outFile: File, tmpName: String): File? {
        val tmp = File(cacheDir, tmpName)
        return if (downloadDeezerCover(url, tmp) && tmp.length() > 0) {
            if (!tmp.renameTo(outFile)) {
                tmp.copyTo(outFile, overwrite = true)
                tmp.delete()
            }
            outFile.takeIf { it.exists() && it.length() > 0 }
        } else {
            tmp.delete()
            null
        }
    }

    private fun pickBestSaavnCoverUrl(
        results: List<SaavnSong>,
        wantedTitle: String,
        wantedArtist: String,
    ): String? {
        if (results.isEmpty()) return null
        val normTitle = normalizeMatchText(wantedTitle)
        val normArtist = normalizeMatchText(wantedArtist)
        val titleTokens = normTitle.split(' ').filter { it.length >= 2 }.toSet()

        fun imageUrl(song: SaavnSong): String? =
            song.image.firstOrNull { it.quality == "500x500" && it.url.isNotBlank() }?.url
                ?: song.image.lastOrNull { it.url.isNotBlank() }?.url

        return results.mapNotNull { song ->
            val url = imageUrl(song) ?: return@mapNotNull null
            val candTitle = normalizeMatchText(song.name)
            if (candTitle.isEmpty()) return@mapNotNull null
            val titleExact = candTitle == normTitle
            val titleContains = normTitle.length >= 3 && (candTitle.contains(normTitle) || normTitle.contains(candTitle))
            val candTokens = candTitle.split(' ').filter { it.length >= 2 }.toSet()
            val overlap = if (titleTokens.isNotEmpty() && candTokens.isNotEmpty()) {
                titleTokens.intersect(candTokens).size.toDouble() / titleTokens.size
            } else 0.0
            if (!titleExact && !titleContains && overlap < 0.5) return@mapNotNull null

            val artistMatch = if (normArtist.isNotEmpty()) {
                val artistsText = song.artists.all.joinToString(" ") { normalizeMatchText(it.name) }
                artistsText.contains(normArtist) ||
                    normArtist.split(' ').filter { it.length >= 3 }.any { artistsText.contains(it) }
            } else false

            val score = (if (titleExact) 4 else 0) +
                (if (titleContains) 2 else 0) +
                (if (artistMatch) 3 else 0) +
                overlap
            url to score
        }.maxByOrNull { it.second }?.first
    }

    private fun normalizeMatchText(raw: String): String = raw
        .replace("&quot;", " ")
        .replace("&#039;", "'")
        .replace("&amp;", " ")
        .lowercase(Locale.ROOT)
        .replace(NON_ALNUM_REGEX, " ")
        .trim()

    private fun extractMinithumbnail(content: TdApi.MessageContent): ByteArray? {
        return when (content) {
            is TdApi.MessageAudio -> content.audio.albumCoverMinithumbnail?.data
            is TdApi.MessageDocument -> content.document.minithumbnail?.data
            is TdApi.MessageVideo -> content.cover?.minithumbnail?.data ?: content.video.minithumbnail?.data
            else -> null
        }
    }

    private suspend fun tryExtractEmbeddedArtIfSafe(chatId: Long, messageId: Long): String? {
        val key = "${chatId}_${messageId}"
        val cachedArtFile = File(cacheDir, "telegram_embedded_art_${key}.jpg")
        val noArtMarker = File(cacheDir, "telegram_embedded_art_${key}_none")

        if (cachedArtFile.exists() && cachedArtFile.length() > 0) return cachedArtFile.absolutePath
        if (noArtMarker.exists()) return null

        val lock = extractionMapMutex.withLock { extractionLocks.getOrPut(key) { Mutex() } }

        return lock.withLock {
            if (cachedArtFile.exists() && cachedArtFile.length() > 0) return@withLock cachedArtFile.absolutePath
            
            val audioPath = telegramRepository.downloadedAudioPath(chatId, messageId) ?: run {
                val message = telegramRepository.getMessage(chatId, messageId) ?: return@withLock null
                val audioFileId = when (val c = message.content) {
                    is TdApi.MessageAudio -> c.audio.audio.id
                    is TdApi.MessageDocument -> c.document.document.id
                    is TdApi.MessageVideo -> c.video.video.id
                    else -> null
                } ?: return@withLock null
                val audioFile = telegramRepository.getFile(audioFileId)
                if (audioFile?.local?.isDownloadingCompleted != true || audioFile.local.path.isNullOrEmpty()) return@withLock null
                audioFile.local.path
            }
            val extractedPath = extractAndCacheEmbeddedArt(audioPath, cachedArtFile, noArtMarker)
            if (extractedPath != null) {
                telegramCacheManager?.notifyEmbeddedArtExtracted(chatId, messageId)
            }
            extractedPath
        }
    }

    private fun extractAndCacheEmbeddedArt(audioFilePath: String, cacheFile: File, noArtMarker: File): String? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(audioFilePath)
            val pic = retriever.embeddedPicture
            if (pic != null && pic.isNotEmpty()) {
                // Validate image data before caching: inJustDecodeBounds only reads
                // dimensions without loading pixels — zero memory overhead.
                val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(pic, 0, pic.size, opts)
                if (opts.outWidth > 0 && opts.outHeight > 0) {
                    FileOutputStream(cacheFile).use { it.write(pic) }
                    cacheFile.absolutePath
                } else {
                    noArtMarker.createNewFile()
                    null
                }
            } else {
                noArtMarker.createNewFile()
                null
            }
        } catch (e: Exception) {
            noArtMarker.createNewFile()
            null
        } finally {
            try { retriever.release() } catch (_: Exception) {}
        }
    }

    private fun extractFileIdFromContent(content: TdApi.MessageContent?): Int? {
        return when (content) {
            is TdApi.MessageAudio -> {
                val audio = content.audio
                val candidates = buildList {
                    audio.albumCoverThumbnail?.let(::add)
                    audio.externalAlbumCovers?.let(::addAll)
                }
                candidates.maxByOrNull { it.width * it.height }?.file?.id
            }
            is TdApi.MessageDocument -> content.document.thumbnail?.file?.id
            is TdApi.MessageVideo ->
                content.cover?.sizes?.maxByOrNull { it.width * it.height }?.photo?.id
                    ?: content.video.thumbnail?.file?.id
            else -> null
        }
    }

    private fun cleanTitle(title: String): String = title
        .replace(AUDIO_EXT_REGEX, "")
        .replace(LEADING_BRACKET_NUM_REGEX, "")
        .trim()

    private fun stripFormatTags(title: String): String {
        var result = title.replace(LEADING_TRACK_NUM_REGEX, "").trim()
        while (true) {
            val next = result.replace(FORMAT_TAG_SUFFIX_REGEX, "").trim()
            if (next == result) break
            result = next
        }
        return result
    }

    private fun upgradeToHighResDeezerUrl(url: String): String = DEEZER_SIZE_REGEX.replace(url, "/1000x1000$1")

    private suspend fun downloadDeezerCover(url: String, outputFile: File): Boolean = withContext(Dispatchers.IO) {
        try {
            val request = okhttp3.Request.Builder()
                .url(url)
                .build()
            com.unshoo.pixelmusic.data.remote.youtube.YoutubeHelper.client.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext false
                resp.body.byteStream().use { input ->
                    FileOutputStream(outputFile).use { output -> input.copyTo(output) }
                }
                true
            }
        } catch (_: Exception) {
            false
        }
    }

    class Factory @Inject constructor(
        private val telegramRepository: TelegramRepository,
        private val telegramCacheManager: com.unshoo.pixelmusic.data.telegram.TelegramCacheManager,
        private val deezerApiService: DeezerApiService
    ) : Fetcher.Factory<Uri> {
        private var cacheDir: File? = null
        override fun create(data: Uri, options: Options, imageLoader: ImageLoader): Fetcher? {
            if (data.scheme != "telegram_art") return null
            val cache = cacheDir ?: options.context.cacheDir.also { cacheDir = it }
            return TelegramCoilFetcher(
                options.context, data, telegramRepository, cache, telegramCacheManager, deezerApiService,
                preferOnline = options.parameters.value<Boolean>(TELEGRAM_ONLINE_ART) ?: true
            )
        }
    }
}
