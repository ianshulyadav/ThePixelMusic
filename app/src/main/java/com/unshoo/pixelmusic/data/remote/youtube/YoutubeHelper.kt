package com.unshoo.pixelmusic.data.remote.youtube

import android.content.Context
import com.unshoo.pixelmusic.data.remote.youtube.playback.CleanVisionClient
import com.unshoo.pixelmusic.data.remote.youtube.playback.InnerTubeXAudio
import com.unshoo.pixelmusic.data.remote.youtube.playback.MediaHeaders
import com.unshoo.pixelmusic.data.remote.youtube.playback.PlaybackAudio
import com.unshoo.pixelmusic.data.remote.youtube.playback.resolvePlaybackAudio
import androidx.collection.LruCache
import androidx.core.net.toUri
import com.unshoo.pixelmusic.data.database.youtube.AppDatabase
import com.unshoo.pixelmusic.data.model.youtube.PlaylistInfo
import com.unshoo.pixelmusic.data.model.youtube.Song
import com.unshoo.pixelmusic.data.model.youtube.PixelMusicSettings
import com.unshoo.pixelmusic.data.preferences.StreamingAudioQuality
import com.unshoo.pixelmusic.data.preferences.UserPreferencesRepository
import com.unshoo.pixelmusic.data.remote.saavn.SaavnService
import com.unshoo.pixelmusic.data.remote.saavn.SaavnAudioQuality
import com.unshoo.pixelmusic.data.lossless.LosslessStreamResolver
import com.unshoo.pixelmusic.data.addons.UnifiedSourceId
import com.unshoo.pixelmusic.presentation.viewmodel.ConnectivityStateHolder
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import org.schabi.newpipe.extractor.ServiceList
import java.io.File
import java.util.Locale
import unshoo.ianshulyadav.pixelmusic.innertube.NewPipeUtils
import unshoo.ianshulyadav.pixelmusic.innertube.PlaybackAuthState
import unshoo.ianshulyadav.pixelmusic.innertube.models.YouTubeClient
import unshoo.ianshulyadav.pixelmusic.innertube.models.YouTubeClient.Companion.ANDROID_CREATOR
import unshoo.ianshulyadav.pixelmusic.innertube.models.YouTubeClient.Companion.ANDROID_MUSIC
import unshoo.ianshulyadav.pixelmusic.innertube.models.YouTubeClient.Companion.ANDROID_VR_1_43_32
import unshoo.ianshulyadav.pixelmusic.innertube.models.YouTubeClient.Companion.ANDROID_VR_1_61_48
import unshoo.ianshulyadav.pixelmusic.innertube.models.YouTubeClient.Companion.ANDROID_VR_1_65_10
import unshoo.ianshulyadav.pixelmusic.innertube.models.YouTubeClient.Companion.ANDROID_VR_NO_AUTH
import unshoo.ianshulyadav.pixelmusic.innertube.models.YouTubeClient.Companion.IOS
import unshoo.ianshulyadav.pixelmusic.innertube.models.YouTubeClient.Companion.IOS_MUSIC
import unshoo.ianshulyadav.pixelmusic.innertube.models.YouTubeClient.Companion.IPADOS
import unshoo.ianshulyadav.pixelmusic.innertube.models.YouTubeClient.Companion.MOBILE
import unshoo.ianshulyadav.pixelmusic.innertube.models.YouTubeClient.Companion.TVHTML5
import unshoo.ianshulyadav.pixelmusic.innertube.models.YouTubeClient.Companion.TVHTML5_SIMPLY_EMBEDDED_PLAYER
import unshoo.ianshulyadav.pixelmusic.innertube.models.YouTubeClient.Companion.VISIONOS
import unshoo.ianshulyadav.pixelmusic.innertube.models.YouTubeClient.Companion.VISIONOS_0_1
import unshoo.ianshulyadav.pixelmusic.innertube.models.YouTubeClient.Companion.WEB
import unshoo.ianshulyadav.pixelmusic.innertube.models.YouTubeClient.Companion.WEB_CREATOR
import unshoo.ianshulyadav.pixelmusic.innertube.models.YouTubeClient.Companion.WEB_REMIX
import unshoo.ianshulyadav.pixelmusic.innertube.utils.StreamClientUtils
import com.unshoo.pixelmusic.data.preferences.PlayerStreamClient
import unshoo.ianshulyadav.pixelmusic.innertube.YouTube
import unshoo.ianshulyadav.pixelmusic.innertube.models.response.PlayerResponse
import java.util.concurrent.ConcurrentHashMap


object YoutubeHelper {
    private val backgroundScope = kotlinx.coroutines.CoroutineScope(
        kotlinx.coroutines.SupervisorJob() + Dispatchers.IO
    )
    private val baseClientBuilder = OkHttpClient.Builder()
        .connectionPool(okhttp3.ConnectionPool(10, 5, java.util.concurrent.TimeUnit.MINUTES))
        // Fail fast on connect, but no callTimeout: a hard 12s whole-call cap killed
        // slow-but-working Innertube resolves on weak links, after which the quality-fallback
        // pass re-ran the ENTIRE multi-client resolution — doubling worst-case tap-to-play time.
        .connectTimeout(6, java.util.concurrent.TimeUnit.SECONDS)
        .readTimeout(10, java.util.concurrent.TimeUnit.SECONDS)
        .writeTimeout(10, java.util.concurrent.TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)

    @Volatile
    var client: OkHttpClient = baseClientBuilder.build()
        private set

    @Synchronized
    fun updateProxy(proxy: java.net.Proxy?, username: String? = null, password: String? = null) {
        val builder = baseClientBuilder.build().newBuilder()
            .proxy(proxy)

        if (proxy != null && proxy.type() == java.net.Proxy.Type.HTTP && !username.isNullOrBlank() && !password.isNullOrBlank()) {
            builder.proxyAuthenticator { _, response ->
                val credential = okhttp3.Credentials.basic(username, password)
                response.request.newBuilder()
                    .header("Proxy-Authorization", credential)
                    .build()
            }
        } else {
            builder.proxyAuthenticator(okhttp3.Authenticator.NONE)
        }

        val newClient = builder.build()
        client = newClient

        val proxyChanged = currentProxy != proxy ||
            currentProxyUsername != username ||
            currentProxyPassword != password
        currentProxy = proxy
        currentProxyUsername = username
        currentProxyPassword = password
        if (proxyChanged) {
            val previous = directAudioLock.let { lock ->
                synchronized(lock) {
                    directAudioInstance.also { directAudioInstance = null }
                }
            }
            if (previous != null) {
                backgroundScope.launch {
                    previous.close()
                }
            }
        }

        // Update NewPipe downloader instance with the new client
        try {
            org.schabi.newpipe.extractor.NewPipe.init(
                com.unshoo.pixelmusic.data.remote.youtube.YoutubeExtractor(newClient)
            )
        } catch (_: Exception) {}
    }

    /**
     * LRU cache for resolved YouTube stream URLs.
     * Key format: "<videoId>_low", "<videoId>_high", or "<videoId>_q<bitrate>".
     * Holds up to 200 entries; expired/invalid entries are evicted lazily on next access.
     */
    val streamUrlLruCache = LruCache<String, String>(200)

    /**
     * Parallel cache storing the MIME type (e.g. "audio/opus", "audio/mp4") for the
     * corresponding entry in [streamUrlLruCache]. Keyed identically to [streamUrlLruCache].
     * Allows ExoPlayer to be told the exact codec upfront so it can skip WEBM container
     * sniffing, cutting several hundred ms off the initial buffer/decode latency.
     */
    val streamMimeTypeLruCache = LruCache<String, String>(200)

    /**
     * Parallel cache storing the actual bitrate (in bps) for the corresponding entry in
     * [streamUrlLruCache]. Keyed identically. Allows the player UI to show the real
     * YouTube stream bitrate (e.g. 160000 → "160 kbps") without an extra network probe.
     */
    val streamBitrateLruCache = LruCache<String, Int>(200)

    /** A prepared queue entry can have a different itag than the one currently playing. */
    internal fun cacheKeyForUrl(videoId: String, url: String): String? {
        val high = "${videoId}_high"
        if (streamUrlLruCache.get(high) == url) return high
        return streamUrlLruCache.snapshot().entries.firstOrNull {
            it.key.startsWith("${videoId}_") && it.value == url
        }?.key
    }

    /** Clear all resolved stream URL and format caches (e.g. when quality or Saavn toggle changes or app updates). */
    fun clearStreamCache() {
        mediaHeaders.clear()
        cleanVisionClient.clear()
        directAudioInstance?.clearAllSessions()
        streamUrlLruCache.evictAll()
        streamMimeTypeLruCache.evictAll()
        streamBitrateLruCache.evictAll()
        resolvedCandidateUrlCache.clear()
        localFilePathCache.evictAll()
        playbackTrackingCache.clear()
        watchtimeTrackingCache.clear()
        throttledVideoIds.clear()
        refusedMusicStreams.evictAll()
        unplayableVideos.clear()
        quarantinedClients.clear()
        musicHealth.reset()
        com.unshoo.pixelmusic.data.service.player.StreamChoice.clear()
    }

    /** Register a locally-available file path for a YouTube video ID so playback is instant. */
    private val localFilePathCache = LruCache<String, String>(200)

    val playbackTrackingCache = ConcurrentHashMap<String, String>()
    val watchtimeTrackingCache = ConcurrentHashMap<String, String>()

    // ── ArchiveTune-style resolved-candidate cache ─────────────────────────────────
    // Key: videoId|itag|clientName|authFp → (url, expiresAtMs). Lets a second resolution of the
    // same song skip NewPipe's signature/n-throttle deobfuscation entirely (ArchiveTune parity).
    private val resolvedCandidateUrlCache = ConcurrentHashMap<String, Pair<String, Long>>()
    private const val CANDIDATE_URL_EXPIRY_SAFETY_MS = 15 * 60 * 1000L // 15 mins (BitChord parity)
    private const val DEFAULT_STREAM_EXPIRE_SECONDS = 300
    @Volatile private var lastSuccessfulClientKey: String? = null

    private val throttledVideoIds = ConcurrentHashMap<String, Long>()
    private val refusedMusicStreams = LruCache<String, Long>(64)
    private val unplayableVideos = ConcurrentHashMap<String, Pair<String, Long>>()
    private val musicHealth = YouTubePlaybackPolicy.MusicHealth()
    private const val UNPLAYABLE_TTL_MS = 10 * 60 * 1000L

    private fun unplayableReason(videoId: String): String? {
        val entry = unplayableVideos[videoId] ?: return null
        if (System.currentTimeMillis() < entry.second) return entry.first
        unplayableVideos.remove(videoId, entry)
        return null
    }

    private fun rememberUnplayable(videoId: String, reason: String) {
        if (unplayableVideos.size > 128) unplayableVideos.clear()
        unplayableVideos[videoId] = reason to (System.currentTimeMillis() + UNPLAYABLE_TTL_MS)
    }

    private fun permanentUnplayableReason(error: Throwable): String? = when (error) {
        is org.schabi.newpipe.extractor.exceptions.AgeRestrictedContentException -> "Age-restricted track"
        is org.schabi.newpipe.extractor.exceptions.GeographicRestrictionException,
        is org.schabi.newpipe.extractor.exceptions.UnsupportedContentInCountryException -> "Unavailable in this region"
        is org.schabi.newpipe.extractor.exceptions.PaidContentException -> "Paid content"
        is org.schabi.newpipe.extractor.exceptions.YoutubeMusicPremiumContentException -> "Requires YouTube Music Premium"
        is org.schabi.newpipe.extractor.exceptions.PrivateContentException -> "Private video"
        is org.schabi.newpipe.extractor.exceptions.AccountTerminatedException -> "Channel terminated"
        else -> error.cause?.takeIf { it !== error }?.let(::permanentUnplayableReason)
    }

    /**
     * Records a refused stream URL from playback. Excludes only the offending InnerTubeX client
     * profile for that video rather than disabling InnerTubeX entirely.
     *
     * @return true if InnerTubeX owned [url] and excluded its profile.
     */
    internal fun isBotCheckedOnCurrentNetwork(): Boolean = cleanVisionClient.isBotChecked()

    internal fun noteRefusedStreamUrl(videoId: String?, url: String): Boolean {
        if (url.isNotBlank()) {
            val cleanMatched = cleanVisionClient.onRefused(url)
            if (cleanMatched != null) return true
            val matchedVideo = directAudioInstance?.onRefused(url)
            if (matchedVideo != null) {
                if (!videoId.isNullOrBlank()) noteRefusedMusicStream(videoId, url)
                return true
            }
        }
        if (!videoId.isNullOrBlank()) noteRefusedMusicStream(videoId, url)
        return false
    }

    internal fun configureInnerTubeX(
        filesDir: File,
        configRepository: com.metrolist.innertubex.cipher.PlayerConfigRepository,
    ) {
        configuredFilesDir = filesDir
        configuredConfigRepo = configRepository
        directAudio.configurePersistence(filesDir, configRepository)
    }

    private fun canWarmPlayback(context: Context): Boolean {
        val entry = EntryPointAccessors.fromApplication(context.applicationContext, YoutubeHelperEntryPoint::class.java)
        val network = entry.connectivityStateHolder()
        return network.isOnline.value && !network.isMeteredNetwork.value &&
            !network.isNetworkRecentlyUnstable.value &&
            network.linkDownstreamBandwidthKbps.value >= YouTubePlaybackPolicy.AUTO_HIGH_MIN_KBPS &&
            context.getSystemService(android.os.PowerManager::class.java)?.isPowerSaveMode == false
    }

    internal suspend fun warmNextUrl(context: Context, videoId: String) {
        if (!canWarmPlayback(context) || isVideoThrottled(videoId) || unplayableReason(videoId) != null ||
            localFilePathCache.get(videoId) != null || LosslessStreamResolver.resultFor(videoId) != null) return
        val prefs = EntryPointAccessors.fromApplication(context.applicationContext, YoutubeHelperEntryPoint::class.java)
            .userPreferencesRepository()
        if (prefs.playerStreamClientFlow.first() == PlayerStreamClient.WEB_REMIX) return
        val plan = resolveStreamQualityPlan(context)
        val cap = plan.maxBitrateKbps
        val key = if (cap > 0) "${videoId}_q$cap" else "${videoId}_high"
        if (!plan.isOnline || streamUrlLruCache.get(key)?.let { isYoutubeUrlValid(it) } == true) return
        cleanVisionClient.warmNext(videoId, plan.preferLowFirst, cap)
    }

    internal suspend fun prewarmInnerTubeX(context: Context) {
        if (canWarmPlayback(context)) {
            val prefs = EntryPointAccessors.fromApplication(context.applicationContext, YoutubeHelperEntryPoint::class.java)
                .userPreferencesRepository()
            if (prefs.playerStreamClientFlow.first() != PlayerStreamClient.WEB_REMIX) {
                cleanVisionClient.prewarmVisitor()
            }
        }
        val locale = YouTube.locale
        directAudio.prewarm(YouTube.visitorData, locale.gl, locale.hl)
    }

    // If the CDN rejects a signed Music link, let the next resolve use the direct client.
    // Retrying the same player profile can return an equally unusable link for this track.
    internal fun noteRefusedMusicStream(videoId: String, url: String) {
        if (!url.contains("googlevideo.com", ignoreCase = true)) return
        if (StreamClientUtils.resolveRequestProfile(url).requestedClientName == WEB_REMIX.clientName) {
            refusedMusicStreams.put(videoId, System.currentTimeMillis() + 60_000L)
        }
    }

    internal fun isMusicStreamRefused(videoId: String): Boolean =
        (refusedMusicStreams.get(videoId) ?: 0L) > System.currentTimeMillis()

    private val quarantinedClients = ConcurrentHashMap<String, Long>()
    private const val CLIENT_QUARANTINE_MS = 10 * 60 * 1000L // 10 min quarantine

    fun isClientQuarantined(clientKey: String): Boolean {
        val expiry = quarantinedClients[clientKey] ?: return false
        if (System.currentTimeMillis() > expiry) {
            quarantinedClients.remove(clientKey)
            return false
        }
        return true
    }

    fun quarantineClient(clientKey: String) {
        quarantinedClients[clientKey] = System.currentTimeMillis() + CLIENT_QUARANTINE_MS
        PixelMusicHelper.printd("Quarantining client $clientKey for 10 minutes")
    }

    fun clearClientQuarantine(clientKey: String) {
        quarantinedClients.remove(clientKey)
    }

    fun markStreamStalledOrThrottled(videoId: String) {
        throttledVideoIds[videoId] = System.currentTimeMillis() + 10 * 60 * 1000L // 10 min quarantine
        invalidateStreamCache(videoId)
    }

    fun isVideoThrottled(videoId: String): Boolean {
        val expiry = throttledVideoIds[videoId] ?: return false
        if (System.currentTimeMillis() > expiry) {
            throttledVideoIds.remove(videoId)
            return false
        }
        return true
    }

    /**
     * ArchiveTune STREAM_FALLBACK_CLIENTS order: ANDROID_VR variants first (plain URLs = zero
     * decipher work), then the Web/TV family, then native mobile clients.
     */
    private val STREAM_FALLBACK_CLIENTS: Array<YouTubeClient> = arrayOf(
        VISIONOS,
        ANDROID_VR_1_65_10,
        ANDROID_VR_1_61_48,
        ANDROID_VR_NO_AUTH,
        ANDROID_VR_1_43_32,
        VISIONOS_0_1,
        IOS,
        IOS_MUSIC,
        IPADOS,
        TVHTML5,
        TVHTML5_SIMPLY_EMBEDDED_PLAYER,
        WEB_CREATOR,
        WEB_REMIX,
        WEB,
        MOBILE,
        ANDROID_MUSIC,
        ANDROID_CREATOR,
    )

    fun extractYouTubeVideoId(url: String): String? {
        val uri = url.toUri()

        return when {
            uri.host?.contains("youtu.be") == true -> uri.lastPathSegment
            uri.host?.contains("youtube.com") == true || uri.host?.contains("music.youtube.com") == true -> uri.getQueryParameter(
                "v"
            )
            else -> null
        }
    }

    fun getBestThumbnailUrl(thumbnailElement: JsonElement): String {
        val obj = thumbnailElement.jsonObject
        val renderer = obj["musicThumbnailRenderer"]?.jsonObject
            ?: obj["croppedSquareThumbnailRenderer"]?.jsonObject
            ?: obj["musicAnimatedThumbnailRenderer"]?.jsonObject?.get("backupRenderer")?.jsonObject
        val url = renderer?.get("thumbnail")?.jsonObject?.get("thumbnails")
            ?.jsonArray?.lastOrNull()?.jsonObject?.get("url")?.jsonPrimitive?.contentOrNull
            ?: obj["musicAnimatedThumbnailRenderer"]?.jsonObject?.get("animatedThumbnail")?.jsonObject
                ?.get("thumbnails")?.jsonArray?.lastOrNull()?.jsonObject?.get("url")?.jsonPrimitive?.contentOrNull
            ?: ""
        val normalized = if (url.startsWith("//")) "https:$url" else url
        return upgradeThumbnailUrlToHighQuality(normalized)
    }

    private fun upgradeThumbnailUrlToHighQuality(url: String): String {
        return com.unshoo.pixelmusic.data.remote.youtube.upgradeThumbnailUrlToHighQuality(url) ?: url
    }

    fun getSongInfo(songMap: JsonElement, songInfoIndex: SongInfoType): String {
        return songMap.jsonObject["flexColumns"]
            ?.jsonArray?.getOrNull(songInfoIndex.index)
            ?.jsonObject?.get("musicResponsiveListItemFlexColumnRenderer")
            ?.jsonObject?.get("text")
            ?.jsonObject?.get("runs")
            ?.jsonArray?.getOrNull(0)
            ?.jsonObject?.get("text")
            ?.jsonPrimitive?.contentOrNull ?: ""
    }

    fun extractPlaylists(
        jsonString: String,
        settings: PixelMusicSettings
    ): List<PlaylistInfo> {
        val json = Json.parseToJsonElement(jsonString).jsonObject
        val playlistInfos = mutableListOf<PlaylistInfo>()

        val tabs = json["contents"]
            ?.jsonObject?.get("singleColumnBrowseResultsRenderer")
            ?.jsonObject?.get("tabs")
            ?.jsonArray

        val selectedTab = tabs?.firstOrNull {
            it.jsonObject["tabRenderer"]
                ?.jsonObject?.get("selected")
                ?.jsonPrimitive?.booleanOrNull == true
        }?.jsonObject?.get("tabRenderer")?.jsonObject

        val sectionList = selectedTab?.get("content")
            ?.jsonObject?.get("sectionListRenderer")
            ?.jsonObject?.get("contents")
            ?.jsonArray

        sectionList?.forEach { section ->
            val renderer = section.jsonObject["gridRenderer"]?.jsonObject ?: return@forEach

            renderer["items"]?.jsonArray?.forEach { item ->
                val playlistRenderer = item.jsonObject["musicTwoRowItemRenderer"]?.jsonObject
                    ?: return@forEach

                val title = playlistRenderer["title"]
                    ?.jsonObject?.get("runs")
                    ?.jsonArray?.getOrNull(0)
                    ?.jsonObject?.get("text")
                    ?.jsonPrimitive?.contentOrNull ?: return@forEach

                val browseId = playlistRenderer["navigationEndpoint"]
                    ?.jsonObject?.get("browseEndpoint")
                    ?.jsonObject?.get("browseId")
                    ?.jsonPrimitive?.contentOrNull
                    ?.removePrefix("VL") ?: return@forEach

                if (YouTubeItemFilter.isPodcastOrEpisode(title, browseId)) {
                    return@forEach
                }

                val thumbnailUrl =
                    getBestThumbnailUrl(playlistRenderer["thumbnailRenderer"] ?: return@forEach)
                val songCount = extractPlaylistSongCount(playlistRenderer)

                playlistInfos.add(
                    PlaylistInfo(
                        id = browseId,
                        title = title,
                        coverHref = thumbnailUrl,
                        lastSyncSongCount = songCount
                    )
                )
            }

            val continuationToken = renderer["continuations"]
                ?.jsonArray?.firstOrNull()
                ?.jsonObject?.get("nextContinuationData")
                ?.jsonObject?.get("continuation")
                ?.jsonPrimitive?.contentOrNull

            if (continuationToken != null) {
                val continuationJson = YoutubeRequestHelper.requestContinuation(
                    continuationToken = continuationToken,
                    settings = settings
                )
                playlistInfos.addAll(extractPlaylists(continuationJson, settings))
            }
        }

        val continuationGridItems = json["continuationContents"]
            ?.jsonObject
            ?.get("gridContinuation")
            ?.jsonObject
            ?.get("items")
            ?.jsonArray

        continuationGridItems?.forEach { item ->
            val playlistRenderer = item.jsonObject["musicTwoRowItemRenderer"]?.jsonObject
                ?: return@forEach

            val title = playlistRenderer["title"]
                ?.jsonObject?.get("runs")
                ?.jsonArray?.getOrNull(0)
                ?.jsonObject?.get("text")
                ?.jsonPrimitive?.contentOrNull ?: return@forEach

            val browseId = playlistRenderer["navigationEndpoint"]
                ?.jsonObject?.get("browseEndpoint")
                ?.jsonObject?.get("browseId")
                ?.jsonPrimitive?.contentOrNull ?: return@forEach

            val thumbnailUrl =
                getBestThumbnailUrl(playlistRenderer["thumbnailRenderer"] ?: return@forEach)
            val songCount = extractPlaylistSongCount(playlistRenderer)

            playlistInfos.add(
                PlaylistInfo(
                    id = browseId,
                    title = title,
                    coverHref = thumbnailUrl,
                    lastSyncSongCount = songCount
                )
            )
        }

        val continuationToken = json["continuationContents"]
            ?.jsonObject
            ?.get("gridContinuation")
            ?.jsonObject
            ?.get("continuations")
            ?.jsonArray?.firstOrNull()
            ?.jsonObject
            ?.get("nextContinuationData")
            ?.jsonObject
            ?.get("continuation")
            ?.jsonPrimitive?.contentOrNull

        if (continuationToken != null) {
            val continuationJson = YoutubeRequestHelper.requestContinuation(
                continuationToken = continuationToken,
                settings = settings
            )
            playlistInfos.addAll(extractPlaylists(continuationJson, settings))
        }

        return playlistInfos
    }

    private fun extractPlaylistSongCount(playlistRenderer: JsonObject): Int {
        fun parseCount(text: String): Int? {
            val normalized = text.replace("\u00A0", " ")
            val match = Regex("""(?i)(\d[\d,\.]*)\s*(songs?|tracks?|videos?|episodes?)""")
                .find(normalized)
                ?: return null
            return match.groupValues[1]
                .filter { it.isDigit() }
                .toIntOrNull()
                ?.takeIf { it > 0 }
        }

        val subtitleText = playlistRenderer["subtitle"]
            ?.jsonObject?.get("runs")
            ?.jsonArray
            ?.joinToString(" ") { run ->
                run.jsonObject["text"]?.jsonPrimitive?.contentOrNull.orEmpty()
            }
            .orEmpty()
        parseCount(subtitleText)?.let { return it }

        // Fallback for renderer variants/locales where the count is not in subtitle.runs.
        return parseCount(playlistRenderer.toString()) ?: 0
    }

    fun extractSearchResults(jsonString: String): List<Song> {
        val json = Json.parseToJsonElement(jsonString).jsonObject

        val tabs = json["contents"]
            ?.jsonObject?.get("tabbedSearchResultsRenderer")
            ?.jsonObject?.get("tabs")
            ?.jsonArray ?: return emptyList()

        val selectedTab = tabs.firstOrNull {
            it.jsonObject["tabRenderer"]
                ?.jsonObject?.get("selected")
                ?.jsonPrimitive?.booleanOrNull == true
        }?.jsonObject?.get("tabRenderer")?.jsonObject ?: return emptyList()

        val contents = selectedTab["content"]
            ?.jsonObject?.get("sectionListRenderer")
            ?.jsonObject?.get("contents")
            ?.jsonArray ?: return emptyList()

        val songRendererList =
            contents.jsonArray
                .firstNotNullOfOrNull {
                    it.jsonObject["musicShelfRenderer"]
                        ?.jsonObject?.get("contents")
                        ?.jsonArray
                }
                ?: return emptyList()

        return songRendererList.mapNotNull { extractSong(it) }
    }

    fun extractRelatedSongs(jsonString: String): List<Song> {
        return try {
            val root = Json.parseToJsonElement(jsonString).jsonObject

            // Primary path: singleColumnWatchNextResults
            val autoplayItems = root["contents"]
                ?.jsonObject?.get("singleColumnWatchNextResults")
                ?.jsonObject?.get("playlist")
                ?.jsonObject?.get("playlist")
                ?.jsonObject?.get("contents")
                ?.jsonArray

            if (autoplayItems != null && autoplayItems.size > 1) {
                // skip index 0 (current song), take up to 10 next
                return autoplayItems.drop(1).take(10).mapNotNull { item ->
                    val renderer = item.jsonObject["playlistPanelVideoRenderer"]?.jsonObject
                        ?: return@mapNotNull null
                    val videoId = renderer["videoId"]?.jsonPrimitive?.contentOrNull
                        ?: return@mapNotNull null
                    val title = renderer["title"]?.jsonObject?.get("runs")
                        ?.jsonArray?.firstOrNull()?.jsonObject?.get("text")?.jsonPrimitive?.contentOrNull ?: ""
                    val artist = renderer["longBylineText"]?.jsonObject?.get("runs")
                        ?.jsonArray?.firstOrNull()?.jsonObject?.get("text")?.jsonPrimitive?.contentOrNull ?: ""
                    val thumbnail = renderer["thumbnail"]?.jsonObject?.get("thumbnails")
                        ?.jsonArray?.last()?.jsonObject?.get("url")?.jsonPrimitive?.contentOrNull ?: ""
                    Song(youtubeId = videoId, title = title, artist = artist, thumbnailHref = upgradeThumbnailUrlToHighQuality(thumbnail))
                }
            }

            // Fallback: tabbedRenderer → musicQueueRenderer
            val queueItems = root["contents"]
                ?.jsonObject?.get("singleColumnWatchNextResults")
                ?.jsonObject?.get("tabbedRenderer")
                ?.jsonObject?.get("watchNextTabbedResultsRenderer")
                ?.jsonObject?.get("tabs")
                ?.jsonArray?.firstOrNull()
                ?.jsonObject?.get("tabRenderer")
                ?.jsonObject?.get("content")
                ?.jsonObject?.get("musicQueueRenderer")
                ?.jsonObject?.get("content")
                ?.jsonObject?.get("playlistPanelRenderer")
                ?.jsonObject?.get("contents")
                ?.jsonArray

            queueItems?.drop(1)?.take(10)?.mapNotNull { item ->
                val renderer = item.jsonObject["playlistPanelVideoRenderer"]?.jsonObject
                    ?: return@mapNotNull null
                val videoId = renderer["videoId"]?.jsonPrimitive?.contentOrNull
                    ?: return@mapNotNull null
                val title = renderer["title"]?.jsonObject?.get("runs")
                    ?.jsonArray?.firstOrNull()?.jsonObject?.get("text")?.jsonPrimitive?.contentOrNull ?: ""
                val artist = renderer["longBylineText"]?.jsonObject?.get("runs")
                    ?.jsonArray?.firstOrNull()?.jsonObject?.get("text")?.jsonPrimitive?.contentOrNull ?: ""
                val thumbnail = renderer["thumbnail"]?.jsonObject?.get("thumbnails")
                    ?.jsonArray?.last()?.jsonObject?.get("url")?.jsonPrimitive?.contentOrNull ?: ""
                Song(youtubeId = videoId, title = title, artist = artist, thumbnailHref = upgradeThumbnailUrlToHighQuality(thumbnail))
            } ?: emptyList()
        } catch (e: Exception) {
            PixelMusicHelper.printe("extractRelatedSongs failed: ${e.message}")
            emptyList()
        }
    }

    fun extractSongInfo(jsonString: String): Song {
        val json = Json.parseToJsonElement(jsonString).jsonObject
        val details = json.jsonObject["videoDetails"]?.jsonObject

        val videoId = details?.get("videoId")?.jsonPrimitive?.contentOrNull ?: ""
        val title = details?.get("title")?.jsonPrimitive?.contentOrNull ?: ""
        val author = details?.get("author")?.jsonPrimitive?.contentOrNull ?: ""
        val lengthSeconds: Int =
            details?.get("lengthSeconds")?.jsonPrimitive?.contentOrNull?.toInt()
                ?: 0

        return Song(
            youtubeId = videoId,
            title = title,
            artist = author,
            duration = formatSecondsForYouTubeDisplay(lengthSeconds),
            thumbnailHref = extractHighQualityThumbnail(jsonString)
        )
    }

    fun extractSongList(jsonString: String, settings: PixelMusicSettings): List<Song> {
        val json = Json.parseToJsonElement(jsonString).jsonObject

        val contents = json["contents"]
            ?.jsonObject?.get("twoColumnBrowseResultsRenderer")
            ?.jsonObject?.get("secondaryContents")
            ?.jsonObject?.get("sectionListRenderer")
            ?.jsonObject?.get("contents")
            ?.jsonArray?.getOrNull(0)
            ?.jsonObject?.get("musicPlaylistShelfRenderer")
            ?.jsonObject?.get("contents")
            ?.jsonArray
        return parseSongsFromContents(contents, settings)
    }

    fun extractContinuationSongs(jsonString: String, settings: PixelMusicSettings): List<Song> {
        val json = Json.parseToJsonElement(jsonString).jsonObject

        val contents = json["onResponseReceivedActions"]
            ?.jsonArray?.getOrNull(0)
            ?.jsonObject?.get("appendContinuationItemsAction")
            ?.jsonObject?.get("continuationItems")
            ?.jsonArray

        return parseSongsFromContents(contents, settings)
    }

    private fun formatSecondsForYouTubeDisplay(totalSeconds: Int): String {
        val hours = totalSeconds / 3600
        val minutes = (totalSeconds % 3600) / 60
        val seconds = totalSeconds % 60

        return if (hours > 0) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%d:%02d", minutes, seconds)
        }
    }

    private fun extractHighQualityThumbnail(jsonString: String): String {
        val json = Json.parseToJsonElement(jsonString).jsonObject
        val url = json["videoDetails"]
            ?.jsonObject?.get("thumbnail")
            ?.jsonObject?.get("thumbnails")
            ?.jsonArray?.last()
            ?.jsonObject?.get("url")
            ?.jsonPrimitive?.contentOrNull

        return upgradeThumbnailUrlToHighQuality(url ?: "")
    }

    private fun parseSongsFromContents(
        contents: JsonArray?,
        settings: PixelMusicSettings
    ): List<Song> {
        val songs = mutableListOf<Song>()
        if (contents == null) return songs

        for (shelf in contents) {
            val continuationContent = shelf.jsonObject["continuationItemRenderer"]

            if (continuationContent != null) {
                val token = continuationContent.jsonObject["continuationEndpoint"]
                    ?.jsonObject?.get("continuationCommand")
                    ?.jsonObject?.get("token")
                    ?.jsonPrimitive?.contentOrNull ?: ""

                val otherSongs = extractContinuationSongs(
                    YoutubeRequestHelper.requestContinuation(
                        continuationToken = token,
                        settings = settings
                    ), settings
                )
                songs.addAll(otherSongs)

                continue
            }

            val song = extractSong(shelf) ?: continue
            songs.add(song)
        }

        return songs
    }

    fun extractSong(json: JsonElement): Song? {
        val songContent =
            json.jsonObject["musicResponsiveListItemRenderer"]?.jsonObject ?: return null
        val thumbnailUrl = getBestThumbnailUrl(songContent["thumbnail"] ?: return null)

        val title = getSongInfo(songContent, SongInfoType.TITLE)
        val artist = getSongInfo(songContent, SongInfoType.ARTIST)
        val videoId = songContent["playlistItemData"]
            ?.jsonObject?.get("videoId")
            ?.jsonPrimitive?.contentOrNull ?: return null

        val duration = extractDuration(songContent)

        return Song(
            youtubeId = videoId,
            title = title,
            artist = artist,
            duration = duration,
            thumbnailHref = thumbnailUrl
        )
    }

    /**
     * Returns the highest-quality stream URL for the given YouTube song.
     * Checks the in-memory LRU cache first, then falls back to local file if available,
     * then resolves from YouTube.
     */
    /**
     * Effective streaming quality for the current network + user settings.
     * HIGH on Wi‑Fi (or forced high on mobile) → unbounded highest stream.
     * LOW/MEDIUM on metered → capped; offline → LOW.
     */
    private data class StreamQualityPlan(
        val quality: StreamingAudioQuality,
        /** 0 = no ceiling (pick highest available). */
        val maxBitrateKbps: Int,
        /** When true, pick lowest bitrate first (Data Saver / weak nets). */
        val preferLowFirst: Boolean,
        /** The user's configured quality before AUTO network adaptation. */
        val configuredQuality: StreamingAudioQuality = quality,
        /** Whether connectivity was online when this plan was computed. */
        val isOnline: Boolean = true,
        /** True on metered mobile data when Force High Quality on Mobile is enabled. */
        val isForcedMobileHigh: Boolean = false,
    )

    private val playerUrlMutexes = ConcurrentHashMap<String, Mutex>()

    private suspend fun resolveStreamQualityPlan(context: Context): StreamQualityPlan {
        return try {
            val entryPoint = dagger.hilt.android.EntryPointAccessors.fromApplication(
                context.applicationContext,
                YoutubeHelperEntryPoint::class.java
            )
            val connectivityStateHolder = entryPoint.connectivityStateHolder()
            val userPreferencesRepository = entryPoint.userPreferencesRepository()

            val isOnline = connectivityStateHolder.isOnline.value
            val isMetered = connectivityStateHolder.isMeteredNetwork.value
            val forceHigh = userPreferencesRepository.forceHighQualityOnMobileFlow.first()

            if (!isOnline) {
                return StreamQualityPlan(
                    quality = StreamingAudioQuality.LOW,
                    maxBitrateKbps = StreamingAudioQuality.LOW.maxBitrateKbps,
                    preferLowFirst = true,
                    configuredQuality = StreamingAudioQuality.LOW,
                    isOnline = false,
                )
            }

            val target = StreamingAudioQuality.forNetwork(
                wifi = userPreferencesRepository.streamingAudioQualityWifiFlow.first(),
                mobile = userPreferencesRepository.streamingAudioQualityMobileFlow.first(),
                metered = isMetered,
                forceHigh = forceHigh,
            )
            val speed = connectivityStateHolder.linkDownstreamBandwidthKbps.value
            val effective = when {
                target != StreamingAudioQuality.AUTO -> target
                isMetered || connectivityStateHolder.isNetworkRecentlyUnstable.value || speed in 1..999 ->
                    StreamingAudioQuality.LOW
                speed in 1000 until YouTubePlaybackPolicy.AUTO_HIGH_MIN_KBPS -> StreamingAudioQuality.MEDIUM
                else -> StreamingAudioQuality.HIGH
            }
            StreamQualityPlan(
                quality = effective,
                maxBitrateKbps = when (effective) {
                    StreamingAudioQuality.LOW, StreamingAudioQuality.MEDIUM -> effective.maxBitrateKbps
                    else -> 0
                },
                preferLowFirst = effective == StreamingAudioQuality.LOW,
                configuredQuality = target,
                isForcedMobileHigh = isMetered && forceHigh,
            )
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            StreamQualityPlan(
                quality = StreamingAudioQuality.HIGH,
                maxBitrateKbps = 0,
                preferLowFirst = false,
                configuredQuality = StreamingAudioQuality.HIGH,
                isOnline = true,
            )
        }
    }

    private fun parseDurationToSeconds(durationStr: String?): Int? {
        if (durationStr.isNullOrBlank()) return null
        durationStr.toIntOrNull()?.let { return it }
        val parts = durationStr.split(":").mapNotNull { it.trim().toIntOrNull() }
        return when (parts.size) {
            2 -> parts[0] * 60 + parts[1]
            3 -> parts[0] * 3600 + parts[1] * 60 + parts[2]
            else -> null
        }
    }

    private suspend fun fetchSongMetadata(videoId: String): Song? {
        var result: Song? = null
        try {
            SongRepository().getSongInfo(videoId).collect { apiResult ->
                if (apiResult is ApiResult.Success<Song>) {
                    result = apiResult.data
                }
            }
        } catch (_: Exception) {}
        return result
    }

    /** A manual switch must produce this exact provider or leave the playing item alone. */
    internal suspend fun selectedSaavnStream(
        context: Context,
        request: LosslessStreamResolver.Request,
    ): LosslessStreamResolver.Result? {
        val plan = resolveStreamQualityPlan(context)
        val found = withTimeoutOrNull(6_000L) {
            SaavnService.resolveStream(
                title = request.title,
                artists = request.artists,
                album = request.album,
                durationSeconds = request.durationMs?.div(1000L)?.toInt(),
                streamingQuality = plan.quality,
                maxBitrateKbps = plan.maxBitrateKbps,
                saavnQuality = SaavnAudioQuality.fromStreamingQuality(plan.quality),
            )
        } ?: return null
        return LosslessStreamResolver.Result(
            mediaId = request.mediaId, uri = found.url, mimeType = "audio/mp4", codecs = "mp4a.40.2",
            bitrate = found.bitrateKbps * 1000, sampleRate = null, bitDepth = null, contentLength = null,
            label = "JioSaavn", source = com.unshoo.pixelmusic.data.lossless.constants.AudioSourceType.JIOSAAVN,
        )
    }

    /**
     * Resolve the stream URL for playback using the user's quality setting:
     * - **HIGH**: fetch highest available bitrate first and start on that stream immediately.
     * - **MEDIUM**: highest stream under the 128 kbps ceiling.
     * - **LOW** / weak-offline: lowest available stream for fastest first-byte.
     */
    suspend fun getSongPlayerUrl(
        context: Context,
        song: Song,
        allowLocal: Boolean = false,
        allowLossless: Boolean = true,
        isNextInQueue: Boolean = false,
    ): String {
        val videoId = song.youtubeId

        com.unshoo.pixelmusic.utils.OfflineAudioResolver.readableAudioPath(context, song.audioFilePath)
            ?.let { return it }
        com.unshoo.pixelmusic.utils.OfflineAudioResolver.readableAudioPath(context, localFilePathCache.get(videoId))
            ?.let { return it }
        val savedSong = getSavedSong(context, videoId)
        resolveOfflineFirst(context, song, savedSong)?.let { return it }

        if (videoId.isBlank()) {
            return resolveSongPlayerUrlLocked(
                context = context,
                song = song,
                savedSong = savedSong,
                allowLossless = allowLossless,
                isNextInQueue = isNextInQueue,
            )
        }

        val mutex = playerUrlMutexes.getOrPut(videoId) { Mutex() }
        return try {
            mutex.withLock {
                resolveSongPlayerUrlLocked(
                    context = context,
                    song = song,
                    savedSong = savedSong,
                    allowLossless = allowLossless,
                    isNextInQueue = isNextInQueue,
                )
            }
        } finally {
            if (!mutex.isLocked) {
                playerUrlMutexes.remove(videoId, mutex)
            }
        }
    }

    /**
     * Checks local offline audio and any already-fresh lossless result without performing network work.
     */
    internal suspend fun resolveCachedOfflineOrFreshLossless(context: Context, song: Song): String? {
        val videoId = song.youtubeId
        com.unshoo.pixelmusic.utils.OfflineAudioResolver.readableAudioPath(context, song.audioFilePath)
            ?.let { return it }
        com.unshoo.pixelmusic.utils.OfflineAudioResolver.readableAudioPath(context, localFilePathCache.get(videoId))
            ?.let { return it }
        val savedSong = getSavedSong(context, videoId)
        resolveOfflineFirst(context, song, savedSong)?.let { return it }
        if (videoId.isBlank() || !LosslessStreamResolver.isEnabled(context)) return null
        val plan = resolveStreamQualityPlan(context)
        if (!plan.isOnline || !plan.configuredQuality.prefersLossless) return null
        val unifiedOverride = runCatching { LosslessStreamResolver.playbackOverride(context, videoId) }.getOrNull()
        val previous = LosslessStreamResolver.resultFor(videoId) ?: return null
        if (previous.sourceId !in LosslessStreamResolver.failedSources(videoId) &&
            LosslessStreamResolver.isFreshUri(previous.uri) &&
            (unifiedOverride == null || previous.sourceId == unifiedOverride)
        ) {
            return previous.uri
        }
        return null
    }

    internal fun isPremiumYoutubeUrl(url: String?): Boolean = YouTubePlaybackPolicy.isPremiumUrl(url)

    /**
     * True when an active tap should race fast playback against a background upgrade (Lossless if
     * ON, or YouTube Music Premium 774/141 when active) instead of blocking startup.
     *
     * On metered mobile data with Force High Quality enabled, returns false so the strict forced
     * quality check runs in order (Lossless -> JioSaavn -> YT Premium -> YT High).
     */
    internal suspend fun shouldRaceLosslessUpgrade(context: Context, videoId: String): Boolean {
        if (videoId.isBlank()) return false
        val plan = resolveStreamQualityPlan(context)
        if (!plan.isOnline) return false
        val failures = LosslessStreamResolver.failedSources(videoId)
        if (UnifiedSourceId.JIOSAAVN in failures) return false
        val losslessMasterEnabled = LosslessStreamResolver.isEnabled(context)
        val unifiedSongOverride = if (losslessMasterEnabled) {
            runCatching { LosslessStreamResolver.playbackOverride(context, videoId) }.getOrNull()
        } else null
        if (unifiedSongOverride != null) return false
        if (losslessMasterEnabled) {
            val unifiedOrder = runCatching {
                com.unshoo.pixelmusic.data.addons.AddonManager.readUnifiedOrder(context)
            }.getOrDefault(emptyList())
            val saavnEnabled = EntryPointAccessors.fromApplication(
                context.applicationContext,
                YoutubeHelperEntryPoint::class.java,
            ).userPreferencesRepository().enableSaavnStreamingFlow.first()
            val fallbackPlan = StreamFallbackPlanner.computePlan(
                StreamFallbackPlanner.FallbackInput(
                    allowLossless = true,
                    losslessEnabled = true,
                    saavnEnabled = saavnEnabled,
                    isNextInQueue = false,
                    effectiveQuality = plan.quality,
                    userConfiguredQuality = plan.configuredQuality,
                    preferLowFirst = plan.preferLowFirst,
                    isOnline = true,
                    unifiedSongOverride = null,
                    unifiedOrder = unifiedOrder,
                    losslessFailedForTrack = LosslessStreamResolver.isFailedForTrack(videoId),
                    losslessCheckedUnavailable = StreamFallbackPlanner.isLosslessUnavailable(videoId),
                )
            )
            if (fallbackPlan.tryLossless) return true
        }
        return canUpgradeToYoutubePremium(videoId, plan)
    }

    internal suspend fun shouldUpgradeToYoutubePremium(
        context: Context,
        videoId: String,
    ): Boolean {
        if (videoId.isBlank() || YouTube.proxy != null) return false
        val plan = resolveStreamQualityPlan(context)
        return canUpgradeToYoutubePremium(videoId, plan)
    }

    private fun canUpgradeToYoutubePremium(
        videoId: String,
        plan: StreamQualityPlan,
    ): Boolean {
        if (videoId.isBlank() || YouTube.proxy != null) return false
        val auth = YouTube.currentPlaybackAuthState()
        if (!YouTubePremiumStatus.shouldUsePremium(auth)) return false
        if (isMusicStreamRefused(videoId) || !musicHealth.shouldPreferMusic()) return false
        if (!plan.isOnline) return false
        if (plan.quality == StreamingAudioQuality.LOW || plan.maxBitrateKbps > 0) return false
        return plan.configuredQuality == StreamingAudioQuality.AUTO ||
            plan.configuredQuality == StreamingAudioQuality.HIGH ||
            plan.configuredQuality == StreamingAudioQuality.LOSSLESS
    }

    /**
     * Resolves lossless in parallel with fast playback without acquiring [playerUrlMutexes], so the
     * fast JioSaavn/YouTube fallback is never blocked waiting on lossless providers.
     */
    internal suspend fun resolveLosslessUpgradeUrl(context: Context, song: Song): String? {
        val videoId = song.youtubeId
        if (videoId.isBlank() || !LosslessStreamResolver.isEnabled(context)) return null
        val plan = resolveStreamQualityPlan(context)
        if (!plan.isOnline || !plan.configuredQuality.prefersLossless) return null
        if (LosslessStreamResolver.isFailedForTrack(videoId) || StreamFallbackPlanner.isLosslessUnavailable(videoId)) {
            return null
        }
        val targetCacheKey = if (plan.maxBitrateKbps > 0) "${videoId}_q${plan.maxBitrateKbps}" else "${videoId}_high"
        val savedSong = getSavedSong(context, videoId)
        var unavailable = false
        val preferred = withTimeoutOrNull(LOSSLESS_INLINE_BUDGET_MS) {
            resolveLosslessStreamUrl(
                context = context,
                song = song,
                savedSong = savedSong,
                cacheKeys = listOf(targetCacheKey),
                lowDataMode = false,
                fastTimeoutMs = LOSSLESS_INLINE_BUDGET_MS,
                onUnavailable = { unavailable = true },
            )
        }
        if (!preferred.isNullOrBlank()) {
            StreamFallbackPlanner.recordCacheTier(
                listOf(targetCacheKey),
                StreamFallbackPlanner.ResolutionTier.LOSSLESS_CHECKED,
            )
            return preferred
        }
        if (unavailable) StreamFallbackPlanner.markLosslessUnavailable(videoId)
        return null
    }

    /**
     * Resolves YouTube Music Premium (itag 774 Opus / 141 M4A) in the background after a fast
     * standard YouTube start. Returns null when the account is not Premium, expired, or no
     * Premium format is available for this track.
     */
    internal suspend fun resolvePremiumUpgradeUrl(context: Context, song: Song): String? {
        val videoId = song.youtubeId
        if (!shouldUpgradeToYoutubePremium(context, videoId)) return null
        val auth = YouTube.currentPlaybackAuthState()
        val prefs = EntryPointAccessors.fromApplication(
            context.applicationContext,
            YoutubeHelperEntryPoint::class.java,
        ).userPreferencesRepository()
        val client = try {
            prefs.playerStreamClientFlow.first()
        } catch (_: java.io.IOException) {
            PlayerStreamClient.ANDROID_VR
        }
        val stream = withTimeoutOrNull(YouTubePlaybackPolicy.MUSIC_TIMEOUT_MS) {
            resolveSignedInMusic(videoId, auth, client, legacyOnly = false)
        }?.also { musicHealth.recordSuccess() } ?: run {
            musicHealth.recordFailure()
            return null
        }
        currentCoroutineContext().ensureActive()
        if (!auth.sameAccountAs(YouTube.currentPlaybackAuthState())) return null
        if (!YouTubePlaybackPolicy.isPremiumUrl(stream.url)) return null
        if (!stream.usable(System.currentTimeMillis(), ceilingKbps = 0)) return null
        mediaHeaders.remember(stream)
        stream.playbackUrl?.let { playbackTrackingCache[videoId] = it }
        stream.watchtimeUrl?.let { watchtimeTrackingCache[videoId] = it }
        streamUrlLruCache.put("${videoId}_high", stream.url)
        stream.mimeType?.let { streamMimeTypeLruCache.put("${videoId}_high", it) }
        stream.bitrate?.let { streamBitrateLruCache.put("${videoId}_high", it) }
        return stream.url
    }

    /**
     * Returns true if a cached URI for [videoId] (e.g. from lookahead or fast inline play)
     * should be re-evaluated so Lossless / JioSaavn can upgrade it for [isNextInQueue].
     */
    suspend fun shouldUpgradeCachedStream(
        context: Context,
        videoId: String,
        cachedUrl: String?,
        isNextInQueue: Boolean,
        allowLossless: Boolean = true,
    ): Boolean {
        if (videoId.isBlank() || cachedUrl.isNullOrBlank()) return false
        val isCachedLossless = LosslessStreamResolver.isLosslessUri(cachedUrl)
        val isCachedSaavn = isSaavnUrl(cachedUrl)

        val userPreferencesRepository = EntryPointAccessors.fromApplication(
            context.applicationContext,
            YoutubeHelperEntryPoint::class.java
        ).userPreferencesRepository()
        val isSaavnEnabled = userPreferencesRepository.enableSaavnStreamingFlow.first()
        if (!isSaavnEnabled && isCachedSaavn) return true

        val plan = resolveStreamQualityPlan(context)
        val losslessEnabled = LosslessStreamResolver.isEnabled(context)
        if (!losslessEnabled && isCachedLossless) return true

        val unifiedSongOverride = if (losslessEnabled) runCatching {
            LosslessStreamResolver.playbackOverride(context, videoId)
        }.getOrNull() else null
        val unifiedOrder = runCatching {
            com.unshoo.pixelmusic.data.addons.AddonManager.readUnifiedOrder(context)
        }.getOrDefault(emptyList())

        val fallbackPlan = StreamFallbackPlanner.computePlan(
            StreamFallbackPlanner.FallbackInput(
                allowLossless = allowLossless,
                losslessEnabled = losslessEnabled,
                saavnEnabled = isSaavnEnabled,
                isNextInQueue = isNextInQueue,
                effectiveQuality = plan.quality,
                userConfiguredQuality = plan.configuredQuality,
                preferLowFirst = plan.preferLowFirst,
                isOnline = plan.isOnline,
                unifiedSongOverride = unifiedSongOverride,
                unifiedOrder = unifiedOrder,
                losslessFailedForTrack = LosslessStreamResolver.isFailedForTrack(videoId),
                losslessCheckedUnavailable = StreamFallbackPlanner.isLosslessUnavailable(videoId),
            )
        )
        val targetCacheKey = if (plan.maxBitrateKbps > 0) "${videoId}_q${plan.maxBitrateKbps}" else "${videoId}_high"
        if (isCachedLossless && !fallbackPlan.tryLossless) return true
        // Re-evaluate an emergency low-quality queue rendition before starting a higher-quality track.
        if (!isCachedLossless && !isCachedSaavn && plan.quality != StreamingAudioQuality.LOW &&
            streamUrlLruCache.get("${videoId}_low") == cachedUrl &&
            streamUrlLruCache.get(targetCacheKey) != cachedUrl
        ) return true
        val cachedTier = StreamFallbackPlanner.tierForCacheKey(targetCacheKey)

        return StreamFallbackPlanner.needsCacheUpgrade(
            cachedTier = cachedTier,
            isCachedLossless = isCachedLossless,
            isCachedSaavn = isCachedSaavn,
            plan = fallbackPlan,
        )
    }

    private suspend fun resolveSongPlayerUrlLocked(
        context: Context,
        song: Song,
        savedSong: Song?,
        allowLossless: Boolean,
        isNextInQueue: Boolean,
    ): String {
        val videoId = song.youtubeId
        val plan = resolveStreamQualityPlan(context)
        val maxBitrate = plan.maxBitrateKbps
        val preferLowFirst = plan.preferLowFirst
        val targetCacheKey = if (maxBitrate > 0) "${videoId}_q$maxBitrate" else "${videoId}_high"

        val userPreferencesRepository = EntryPointAccessors.fromApplication(
            context.applicationContext,
            YoutubeHelperEntryPoint::class.java
        ).userPreferencesRepository()

        val failures = LosslessStreamResolver.failedSources(videoId)
        val advanceToYoutube = UnifiedSourceId.JIOSAAVN in failures
        val isSaavnEnabled = !advanceToYoutube && userPreferencesRepository.enableSaavnStreamingFlow.first()
        val saavnQuality = SaavnAudioQuality.fromStreamingQuality(plan.quality)

        // If Saavn is disabled, proactively evict any stale Saavn URLs so playback never touches Saavn
        if (!isSaavnEnabled) {
            listOf(targetCacheKey, "${videoId}_high", "${videoId}_low").distinct().forEach { key ->
                streamUrlLruCache.get(key)?.let {
                    if (isSaavnUrl(it)) {
                        streamUrlLruCache.remove(key)
                        streamMimeTypeLruCache.remove(key)
                        streamBitrateLruCache.remove(key)
                        StreamFallbackPlanner.invalidateTrack(videoId)
                    }
                }
            }
        }

        val losslessMasterEnabled = LosslessStreamResolver.isEnabled(context)
        val unifiedSongOverride = if (losslessMasterEnabled) runCatching {
            LosslessStreamResolver.playbackOverride(context, videoId)
        }.getOrNull() else null
        val unifiedOrder = runCatching {
            com.unshoo.pixelmusic.data.addons.AddonManager.readUnifiedOrder(context)
        }.getOrDefault(emptyList())

        val fallbackPlan = StreamFallbackPlanner.computePlan(
            StreamFallbackPlanner.FallbackInput(
                allowLossless = allowLossless,
                losslessEnabled = losslessMasterEnabled && !advanceToYoutube,
                saavnEnabled = isSaavnEnabled,
                isNextInQueue = isNextInQueue,
                effectiveQuality = plan.quality,
                userConfiguredQuality = plan.configuredQuality,
                preferLowFirst = preferLowFirst,
                isOnline = plan.isOnline,
                unifiedSongOverride = unifiedSongOverride,
                unifiedOrder = unifiedOrder,
                losslessFailedForTrack = LosslessStreamResolver.isFailedForTrack(videoId),
                losslessCheckedUnavailable = StreamFallbackPlanner.isLosslessUnavailable(videoId),
            )
        )

        var preResolvedFallbackUrl: String? = null
        var preResolvedFallbackTier: StreamFallbackPlanner.ResolutionTier? = null
        val losslessCacheAllowed = fallbackPlan.tryLossless

        suspend fun findValidCachedEntry(key: String): Pair<String, StreamFallbackPlanner.ResolutionTier?>? {
            val cached = streamUrlLruCache.get(key) ?: return null
            if (!((losslessCacheAllowed || !LosslessStreamResolver.isLosslessUri(cached)) &&
                    isUrlAllowed(cached, isSaavnEnabled) && isYoutubeUrlValid(cached))) {
                return null
            }
            return cached to StreamFallbackPlanner.tierForCacheKey(key)
        }

        val cachedMatch = findValidCachedEntry(targetCacheKey)

        if (cachedMatch != null) {
            val (cachedUrl, cachedTier) = cachedMatch
            val needsUpgrade = StreamFallbackPlanner.needsCacheUpgrade(
                cachedTier = cachedTier,
                isCachedLossless = LosslessStreamResolver.isLosslessUri(cachedUrl),
                isCachedSaavn = isSaavnUrl(cachedUrl),
                plan = fallbackPlan,
            )
            if (!needsUpgrade) {
                PixelMusicHelper.printd(
                    "$videoId : INSTANT start from cache ($targetCacheKey, quality=${plan.quality}, tier=$cachedTier)"
                )
                return cachedUrl
            }
            preResolvedFallbackUrl = cachedUrl
            preResolvedFallbackTier = cachedTier
        }

        val hasOverride = unifiedSongOverride != null
        val baseFallbackTier = when {
            hasOverride -> StreamFallbackPlanner.ResolutionTier.OVERRIDE_PINNED
            fallbackPlan.tryLossless -> StreamFallbackPlanner.ResolutionTier.LOSSLESS_CHECKED
            fallbackPlan.trySaavn || (!preferLowFirst && plan.quality != StreamingAudioQuality.LOW) ->
                StreamFallbackPlanner.ResolutionTier.FALLBACK_ONLY_NO_LOSSLESS
            else -> StreamFallbackPlanner.ResolutionTier.YOUTUBE_FAST_ONLY
        }

        // Only publish a fallback after the ordered lookup finishes. A speculative
        // YouTube request used to write LOSSLESS_CHECKED while FLAC was still pending.
        var effectiveTier = baseFallbackTier
        if (fallbackPlan.tryLossless) {
            var unavailable = false
            // Bound the remaining lossless lookup when a stream has already failed during playback.
            val budget = if (failures.isEmpty()) LOSSLESS_INLINE_BUDGET_MS else 3_000L
            val preferred = withTimeoutOrNull(budget) {
                resolveLosslessStreamUrl(
                    context = context,
                    song = song,
                    savedSong = savedSong,
                    cacheKeys = listOf(targetCacheKey),
                    lowDataMode = false,
                    onUnavailable = { unavailable = true },
                )
            }
            if (!preferred.isNullOrBlank()) {
                StreamFallbackPlanner.recordCacheTier(listOf(targetCacheKey), baseFallbackTier)
                return preferred
            }
            if (unavailable) StreamFallbackPlanner.markLosslessUnavailable(videoId)
            effectiveTier = StreamFallbackPlanner.ResolutionTier.FALLBACK_ONLY_NO_LOSSLESS
        }

        return resolveNonLosslessPlayerUrl(
            context = context,
            song = song,
            savedSong = savedSong,
            plan = plan,
            fallbackPlan = fallbackPlan,
            targetCacheKey = targetCacheKey,
            saavnQuality = saavnQuality,
            tierWhenLosslessUnavailable = effectiveTier,
            preResolvedFallbackUrl = preResolvedFallbackUrl,
            preResolvedFallbackTier = preResolvedFallbackTier,
            isNextInQueue = isNextInQueue,
        )
    }

    private suspend fun resolveNonLosslessPlayerUrl(
        context: Context,
        song: Song,
        savedSong: Song?,
        plan: StreamQualityPlan,
        fallbackPlan: StreamFallbackPlanner.FallbackPlan,
        targetCacheKey: String,
        saavnQuality: SaavnAudioQuality,
        tierWhenLosslessUnavailable: StreamFallbackPlanner.ResolutionTier,
        preResolvedFallbackUrl: String? = null,
        preResolvedFallbackTier: StreamFallbackPlanner.ResolutionTier? = null,
        isNextInQueue: Boolean = false,
    ): String {
        val videoId = song.youtubeId
        val maxBitrate = plan.maxBitrateKbps
        val preferLowFirst = plan.preferLowFirst

        // Reuse already-warmed JioSaavn URL without extra API calls when appropriate
        if (!preResolvedFallbackUrl.isNullOrBlank() && isSaavnUrl(preResolvedFallbackUrl) && fallbackPlan.trySaavn) {
            StreamFallbackPlanner.recordCacheTier(
                listOf(targetCacheKey),
                tierWhenLosslessUnavailable,
            )
            return preResolvedFallbackUrl
        }

        // JioSaavn gate: Lossless -> JioSaavn (if enabled) -> YouTube Music
        if (fallbackPlan.trySaavn) {
            try {
                var effectiveTitle = song.title.ifBlank { savedSong?.title.orEmpty() }
                var effectiveArtist = song.artist.ifBlank { savedSong?.artist.orEmpty() }
                var effectiveAlbum = song.album?.ifBlank { null } ?: savedSong?.album
                var durationStr = song.duration.ifBlank { savedSong?.duration.orEmpty() }
                var effectiveDuration = parseDurationToSeconds(durationStr)

                if (effectiveTitle.isBlank() && videoId.isNotBlank()) {
                    val fetched = withTimeoutOrNull(1_000L) { fetchSongMetadata(videoId) }
                    if (fetched != null) {
                        effectiveTitle = fetched.title
                        effectiveArtist = fetched.artist
                        effectiveAlbum = fetched.album
                        effectiveDuration = parseDurationToSeconds(fetched.duration)
                    }
                }

                if (effectiveTitle.isNotBlank()) {
                    val artistsList = effectiveArtist.split(",", "&", "feat.", "ft.", ";")
                        .map { it.trim() }
                        .filter { it.isNotBlank() }

                    val saavnBudgetMs = if (isNextInQueue) 2_500L else 1_200L
                    val saavnResult = withTimeoutOrNull(saavnBudgetMs) {
                        SaavnService.resolveStream(
                            title = effectiveTitle,
                            artists = if (artistsList.isNotEmpty()) artistsList else listOf(effectiveArtist),
                            album = effectiveAlbum,
                            durationSeconds = effectiveDuration,
                            streamingQuality = plan.quality,
                            maxBitrateKbps = maxBitrate,
                            saavnQuality = saavnQuality
                        )
                    }

                    if (saavnResult != null && saavnResult.url.isNotBlank()) {
                        val saavnUrl = saavnResult.url
                        val saavnBitrate = saavnResult.bitrateKbps * 1000
                        val mimeType = "audio/mp4"

                        kotlinx.coroutines.currentCoroutineContext().ensureActive()
                        LosslessStreamResolver.markUriFresh(saavnUrl, 2 * 60 * 60 * 1000L)
                        streamUrlLruCache.put(targetCacheKey, saavnUrl)
                        streamMimeTypeLruCache.put(targetCacheKey, mimeType)
                        streamBitrateLruCache.put(targetCacheKey, saavnBitrate)
                        StreamFallbackPlanner.recordCacheTier(
                            listOf(targetCacheKey),
                            tierWhenLosslessUnavailable,
                        )

                        PixelMusicHelper.printd(
                            "$videoId : Playing via JioSaavn HQ stream (${saavnResult.quality}, bitrate=${saavnBitrate})"
                        )
                        return saavnUrl
                    } else {
                        PixelMusicHelper.printd(
                            "$videoId : JioSaavn stream resolve timed out (>3s) or returned null, falling back to YouTube"
                        )
                    }
                }
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (saavnEx: Exception) {
                PixelMusicHelper.printe("$videoId : JioSaavn stream resolve exception: ${saavnEx.message}, falling back to YouTube")
            }
        }

        // Reuse warmed YouTube URL when only lossless/Saavn upgrade was needed and they returned null
        if (!preResolvedFallbackUrl.isNullOrBlank() &&
            !isSaavnUrl(preResolvedFallbackUrl) &&
            !LosslessStreamResolver.isLosslessUri(preResolvedFallbackUrl) &&
            (preResolvedFallbackTier != StreamFallbackPlanner.ResolutionTier.YOUTUBE_FAST_ONLY ||
                plan.quality == StreamingAudioQuality.LOW)
        ) {
            StreamFallbackPlanner.recordCacheTier(
                listOf(targetCacheKey),
                tierWhenLosslessUnavailable,
            )
            return preResolvedFallbackUrl
        }

        // ── Resolve at the selected quality FIRST (no forced low on HIGH) ──────
        val useLowQuality = plan.quality == StreamingAudioQuality.LOW
        var usedLowFallback = false
        val result = try {
            getSongUrlFromYoutube(
                context = context,
                song = song,
                retries = 1,
                lowQuality = useLowQuality,
                maxBitrateKbps = maxBitrate,
                configuredQuality = plan.configuredQuality,
            )
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (primary: Exception) {
            PixelMusicHelper.printe(
                "$videoId : ${plan.quality} stream resolve failed (${primary.message}); " +
                    "retrying with low quality"
            )
            usedLowFallback = true
            try {
                getSongUrlFromYoutube(
                    context = context,
                    song = song,
                    retries = 1,
                    lowQuality = !useLowQuality,
                    maxBitrateKbps = if (useLowQuality) 0 else StreamingAudioQuality.LOW.maxBitrateKbps,
                    legacyOnly = true,
                )
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (secondary: Exception) {
                throw primary
            }
        }

        val newUri = result.first
        val mimeType = result.second
        val bitrate = result.third

        val recordedKeys = YouTubePlaybackPolicy.cacheKeys(
            videoId = videoId,
            target = targetCacheKey,
            low = useLowQuality,
            fallback = usedLowFallback,
        ).toMutableList()
        if (!useLowQuality && !usedLowFallback && (maxBitrate == 0 || maxBitrate >= StreamingAudioQuality.HIGH.maxBitrateKbps)) {
            recordedKeys += "${videoId}_high"
        }
        val uniqueKeys = recordedKeys.distinct()
        kotlinx.coroutines.currentCoroutineContext().ensureActive()
        uniqueKeys.forEach { key ->
            streamUrlLruCache.put(key, newUri)
            mimeType?.let { streamMimeTypeLruCache.put(key, it) }
            bitrate?.let { streamBitrateLruCache.put(key, it) }
        }
        StreamFallbackPlanner.recordCacheTier(uniqueKeys, tierWhenLosslessUnavailable)

        PixelMusicHelper.printd(
            "$videoId : INSTANT ${plan.quality} stream ready " +
                "(ceiling=${maxBitrate}kbps lowFirst=$preferLowFirst targetCacheKey=$targetCacheKey bitrate=$bitrate tier=$tierWhenLosslessUnavailable)"
        )
        return newUri
    }

    /**
     * Returns the LOWEST-bitrate stream URL for the given song for instant playback start.
     * Uses the LRU cache keyed by "<videoId>_low".
     * Target resolution time: < 200 ms on a normal connection.
     */
    suspend fun getLowestQualityStreamUrl(context: Context, song: Song, skipLocalAudio: Boolean = false): String {
        val videoId = song.youtubeId

        if (!skipLocalAudio) {
            com.unshoo.pixelmusic.utils.OfflineAudioResolver.readableAudioPath(context, song.audioFilePath)
                ?.let { return it }
            com.unshoo.pixelmusic.utils.OfflineAudioResolver.readableAudioPath(context, localFilePathCache.get(videoId))
                ?.let { return it }
            resolveOfflineFirst(context, song, getSavedSong(context, videoId))?.let { return it }
        }

        // LRU cache hit with validation
        streamUrlLruCache.get("${videoId}_low")?.let { 
            if (it.toUri().host?.endsWith(".googlevideo.com") == true && isYoutubeUrlValid(it)) return it
        }
        // If high-quality is already cached and valid, use it immediately (better than re-resolving)
        streamUrlLruCache.get("${videoId}_high")?.let { 
            if (it.toUri().host?.endsWith(".googlevideo.com") == true && isYoutubeUrlValid(it)) return it
        }

        val lowResult = getSongUrlFromYoutube(context, song, retries = 1, lowQuality = true, legacyOnly = true)
        val lowUrl = lowResult.first
        val mimeType = lowResult.second
        val bitrate = lowResult.third
        streamUrlLruCache.put("${videoId}_low", lowUrl)
        mimeType?.let { streamMimeTypeLruCache.put("${videoId}_low", it) }
        bitrate?.let { streamBitrateLruCache.put("${videoId}_low", it) }
        return lowUrl
    }

    /**
     * Returns the HIGHEST-bitrate stream URL. Checks LRU cache first.
     */
    suspend fun getHighestQualityStreamUrl(context: Context, song: Song): String {
        val videoId = song.youtubeId

        if (song.audioFilePath?.isNotBlank() == true && File(song.audioFilePath).exists()) {
            return song.audioFilePath
        }

        // Offline-first gate
        val cachedLocalPath = localFilePathCache.get(videoId)
        if (cachedLocalPath != null && File(cachedLocalPath).exists()) {
            return cachedLocalPath
        }
        val localSongRepository = AppDatabase.getInstance(context).songRepository()
        val savedSong = try { localSongRepository.getSong(videoId) } catch (_: Exception) { null }
        if (savedSong?.audioFilePath != null && File(savedSong.audioFilePath).exists()) {
            localFilePathCache.put(videoId, savedSong.audioFilePath)
            return savedSong.audioFilePath
        }

        val plan = resolveStreamQualityPlan(context)
        val maxBitrate = plan.maxBitrateKbps
        val cacheKey = if (maxBitrate > 0) "${videoId}_q$maxBitrate" else "${videoId}_high"
        streamUrlLruCache.get(cacheKey)?.let { 
            if (isYoutubeUrlValid(it)) return it 
        }

        val highResult = getSongUrlFromYoutube(
            context, song, maxBitrateKbps = maxBitrate, configuredQuality = plan.configuredQuality, legacyOnly = true
        )
        val highUrl = highResult.first
        val mimeType = highResult.second
        val bitrate = highResult.third
        streamUrlLruCache.put(cacheKey, highUrl)
        mimeType?.let { streamMimeTypeLruCache.put(cacheKey, it) }
        bitrate?.let { streamBitrateLruCache.put(cacheKey, it) }
        if (maxBitrate == 0 || maxBitrate >= 256) {
            streamUrlLruCache.put("${videoId}_high", highUrl)
            mimeType?.let { streamMimeTypeLruCache.put("${videoId}_high", it) }
            bitrate?.let { streamBitrateLruCache.put("${videoId}_high", it) }
        }
        return highUrl
    }

    /**
     * Lossless sources gate shared by [getSongPlayerUrl] and [getSongPlayerUrlWithQuality].
     *
     * Builds the same title/artist/album/duration query the JioSaavn gate uses (falling back to
     * the saved song row and finally to a metadata fetch), runs it through
     * [LosslessStreamResolver] (Tidal → Qobuz → Deezer → Apple Music in the user's order, each
     * behind ArchiveTune's title/duration match gate) and, on a hit, primes the stream LRU caches
     * under every [cacheKeys] alias exactly like the JioSaavn path does. Returns null when the
     * feature is disabled, no source produced a usable stream, or anything threw — the caller then
     * continues with JioSaavn / YouTube unchanged.
     */
    private suspend fun resolveLosslessStreamUrl(
        context: Context,
        song: Song,
        savedSong: Song?,
        cacheKeys: List<String>,
        lowDataMode: Boolean,
        fastTimeoutMs: Long? = null,
        forDownload: Boolean = false,
        onUnavailable: (() -> Unit)? = null,
    ): String? {
        val videoId = song.youtubeId
        return try {
            val unifiedOverride = if (forDownload) LosslessStreamResolver.getUnifiedSongSourceOverride(context, videoId)
                else LosslessStreamResolver.playbackOverride(context, videoId)
            if ((lowDataMode && unifiedOverride == null) ||
                (LosslessStreamResolver.isFailedForTrack(videoId) && unifiedOverride == null) ||
                !LosslessStreamResolver.hasAnyActiveLosslessSource(context)
            ) return null

            // A previous resolve for this song that is still fresh wins immediately (unless downloading).
            if (!forDownload) {
                LosslessStreamResolver.resultFor(videoId)?.let { previous ->
                    if (previous.sourceId !in LosslessStreamResolver.failedSources(videoId) &&
                        LosslessStreamResolver.isFreshUri(previous.uri) &&
                        (unifiedOverride == null || previous.sourceId == unifiedOverride)
                    ) {
                        cacheKeys.forEach { key ->
                            streamUrlLruCache.put(key, previous.uri)
                            streamMimeTypeLruCache.put(key, previous.mimeType)
                            streamBitrateLruCache.put(key, previous.bitrate)
                        }
                        PixelMusicHelper.printd("$videoId : INSTANT start from fresh lossless resolve (${previous.label})")
                        return previous.uri
                    }
                }
            }

            var effectiveTitle = song.title.takeUnless { it.isBlank() || it == videoId } ?: savedSong?.title.orEmpty()
            var effectiveArtist = song.artist.ifBlank { savedSong?.artist.orEmpty() }
            var effectiveAlbum = song.album?.ifBlank { null } ?: savedSong?.album
            var effectiveDuration = parseDurationToSeconds(song.duration.ifBlank { savedSong?.duration.orEmpty() })

            if (effectiveTitle.isBlank() && videoId.isNotBlank()) {
                val fetched = withTimeoutOrNull(1_200L) { fetchSongMetadata(videoId) }
                if (fetched != null) {
                    effectiveTitle = fetched.title
                    effectiveArtist = fetched.artist
                    effectiveAlbum = fetched.album
                    effectiveDuration = parseDurationToSeconds(fetched.duration)
                }
            }
            if (effectiveTitle.isBlank()) return null

            val artistsList = effectiveArtist.split(",", "&", "feat.", "ft.", ";")
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .ifEmpty { listOf(effectiveArtist).filter { it.isNotBlank() } }

            val defaultTimeout = if (forDownload) 18_000L else LOSSLESS_INLINE_BUDGET_MS
            var timedOut = true
            val result = withTimeoutOrNull(fastTimeoutMs ?: defaultTimeout) {
                val resolved = LosslessStreamResolver.resolve(
                    context = context,
                    request = LosslessStreamResolver.Request(
                        mediaId = videoId,
                        title = effectiveTitle,
                        artists = artistsList,
                        album = effectiveAlbum,
                        durationMs = effectiveDuration?.takeIf { it > 0 }?.let { it * 1000L },
                    ),
                    lowDataMode = lowDataMode,
                    forDownload = forDownload,
                )
                timedOut = false
                resolved
            }
            if (result == null) {
                if (!timedOut && unifiedOverride == null && !com.unshoo.pixelmusic.data.addons.MonochromeSessions.waiting) {
                    onUnavailable?.invoke()
                }
                return null
            }

            // Safety net: a lossless catalog can hand back a slowed / sped-up / extended upload
            // under the original title. Its real length gives it away, so for direct FLAC
            // streams read the header and refuse a track whose length doesn't match the song.
            // Monochrome already validates candidate duration from search JSON; skip extra
            // Range 0-511 request so tracks.monochrome.st doesn't rate-limit with HTTP 429.
            val expectedMs = effectiveDuration?.takeIf { it > 0 }?.let { it * 1000L }
            if (expectedMs != null &&
                result.source != com.unshoo.pixelmusic.data.lossless.constants.AudioSourceType.MONOCHROME &&
                isLengthMismatchedFlac(result.uri, result.headers, expectedMs)
            ) {
                PixelMusicHelper.printe(
                    "$videoId : Lossless stream rejected (length differs from the song; likely a slowed/sped version), falling back"
                )
                LosslessStreamResolver.markFailedForTrack(videoId)
                return null
            }

            cacheKeys.forEach { key ->
                streamUrlLruCache.put(key, result.uri)
                streamMimeTypeLruCache.put(key, result.mimeType)
                streamBitrateLruCache.put(key, result.bitrate)
            }
            PixelMusicHelper.printd(
                "$videoId : Playing via lossless source ${result.source.name} (${result.label}, mime=${result.mimeType}, bitrate=${result.bitrate})"
            )
            result.uri
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            PixelMusicHelper.printe("$videoId : Lossless resolve exception: ${e.message}, falling back")
            null
        }
    }

    /**
     * True when [uri] is a plain FLAC file whose STREAMINFO length differs from [expectedMs] by
     * more than 6 s and 3%. Reads only the first few hundred bytes; any failure returns false
     * (never blocks a stream we could not inspect).
     */
    private suspend fun isLengthMismatchedFlac(
        uri: String,
        headers: Map<String, String>,
        expectedMs: Long,
    ): Boolean = withContext(Dispatchers.IO) {
        if (!uri.startsWith("http://") && !uri.startsWith("https://")) return@withContext false
        runCatching {
            val request = okhttp3.Request.Builder()
                .url(uri)
                .header("Range", "bytes=0-511")
                .apply { headers.forEach { (k, v) -> header(k, v) } }
                .build()
            val bytes = withTimeoutOrNull(2_500L) {
                client.newCall(request).execute().use { resp ->
                    if (!resp.isSuccessful) return@use null
                    resp.body.byteStream().use { input ->
                        val buf = ByteArray(512)
                        var read = 0
                        while (read < buf.size) {
                            val n = input.read(buf, read, buf.size - read)
                            if (n <= 0) break
                            read += n
                        }
                        buf.copyOf(read)
                    }
                }
            } ?: return@runCatching false
            val info = com.unshoo.pixelmusic.data.lossless.audiosource.FlacStreamInfo.parse(bytes)
                ?: return@runCatching false
            val actualMs = info.durationMs ?: return@runCatching false
            val diff = kotlin.math.abs(actualMs - expectedMs)
            diff > 6_000L && diff > expectedMs * 3 / 100
        }.getOrDefault(false)
    }

    /** Bounded wait for the ordered providers, including a first Monochrome verification. */
    const val LOSSLESS_INLINE_BUDGET_MS = 12_000L

    /**
     * Drops every cached stream decision. Called when the lossless master switch or the enabled
     * addon set changes: the URL caches below are consulted BEFORE the lossless gate, so without
     * this a toggle had no effect on already-played songs until their URLs expired (~6h), and a
     * cached lossless URL kept playing after lossless was switched off.
     */
    fun invalidateAllStreamCaches() {
        cleanVisionClient.invalidateWarmTrack()
        streamUrlLruCache.evictAll()
        streamMimeTypeLruCache.evictAll()
        streamBitrateLruCache.evictAll()
        resolvedCandidateUrlCache.clear()
        StreamFallbackPlanner.invalidateAll()
        com.unshoo.pixelmusic.data.service.player.StreamChoice.clear()
    }

    /** Register a downloaded local file path so future plays are instant (offline gate). */
    fun registerLocalFilePath(youtubeId: String, filePath: String) {
        if (filePath.isNotBlank() && File(filePath).exists()) {
            localFilePathCache.put(youtubeId, filePath)
        }
    }

    /**
     * Returns a stream URL respecting the user's quality ceiling.
     * Used by the network-aware playback system:
     * - On WiFi: maxBitrateKbps comes from StreamingAudioQuality (user's WiFi setting)
     * - On metered: maxBitrateKbps comes from StreamingAudioQuality (user's mobile setting)
     * - Always starts at lowest quality first, then upgrades (handled by caller)
     *
     * @param maxBitrateKbps Maximum bitrate ceiling in kbps. 0 = no ceiling (highest available).
     */
    suspend fun getSongPlayerUrlWithQuality(
        context: Context,
        song: Song,
        maxBitrateKbps: Int = 0,
        forDownload: Boolean = true,
        bypassLossless: Boolean = false,
        bypassSaavn: Boolean = false,
        requestedDownloadQuality: com.unshoo.pixelmusic.data.preferences.DownloadAudioQuality? = null,
    ): String {
        val videoId = song.youtubeId

        if (!forDownload && song.audioFilePath?.isNotBlank() == true && File(song.audioFilePath).exists()) {
            return song.audioFilePath
        }

        // Offline-first gate (skip if forDownload because we are trying to download it fresh)
        if (!forDownload) {
            val cachedLocalPath = localFilePathCache.get(videoId)
            if (cachedLocalPath != null && File(cachedLocalPath).exists()) {
                return cachedLocalPath
            }
            val localSongRepository = AppDatabase.getInstance(context).songRepository()
            val savedSong = try { localSongRepository.getSong(videoId) } catch (_: Exception) { null }
            if (savedSong?.audioFilePath != null && File(savedSong.audioFilePath).exists()) {
                localFilePathCache.put(videoId, savedSong.audioFilePath)
                return savedSong.audioFilePath
            }
            resolveOfflineFirst(context, song, savedSong)?.let { return it }
        }

        val entryPoint = EntryPointAccessors.fromApplication(
            context.applicationContext,
            YoutubeHelperEntryPoint::class.java
        )
        val userPreferencesRepository = entryPoint.userPreferencesRepository()
        val connectivityStateHolder = entryPoint.connectivityStateHolder()

        val isSaavnEnabled = userPreferencesRepository.enableSaavnStreamingFlow.first()
        val saavnQuality = if (forDownload) SaavnAudioQuality.AUTO else userPreferencesRepository.saavnAudioQualityFlow.first()
        val wifiQuality = if (forDownload) StreamingAudioQuality.AUTO else userPreferencesRepository.streamingAudioQualityWifiFlow.first()
        val isLosslessEnabled = !bypassLossless && LosslessStreamResolver.isEnabled(context)

        val cacheKey = if (maxBitrateKbps > 0) "${videoId}_q${maxBitrateKbps}" else "${videoId}_high"
        if (!forDownload) {
            streamUrlLruCache.get(cacheKey)?.let { 
                if ((isLosslessEnabled || !LosslessStreamResolver.isLosslessUri(it)) &&
                    isUrlAllowed(it, isSaavnEnabled) && isYoutubeUrlValid(it)) return it
            }
        }

        // Effective quality determination:
        // Downloads use the dedicated download quality preference.
        // Playback uses the streaming/saavn quality settings.
        val downloadQuality = if (forDownload) requestedDownloadQuality ?: userPreferencesRepository.downloadAudioQualityFlow.first() else null
        val effectiveQuality = if (forDownload) {
            when (downloadQuality) {
                com.unshoo.pixelmusic.data.preferences.DownloadAudioQuality.MAX -> StreamingAudioQuality.HIGH
                com.unshoo.pixelmusic.data.preferences.DownloadAudioQuality.HIGH -> StreamingAudioQuality.HIGH
                com.unshoo.pixelmusic.data.preferences.DownloadAudioQuality.MEDIUM -> StreamingAudioQuality.MEDIUM
                com.unshoo.pixelmusic.data.preferences.DownloadAudioQuality.LOW -> StreamingAudioQuality.LOW
                null -> StreamingAudioQuality.HIGH
            }
        } else {
            when (saavnQuality) {
                SaavnAudioQuality.AUTO -> when (wifiQuality) {
                    StreamingAudioQuality.LOW -> StreamingAudioQuality.LOW
                    StreamingAudioQuality.MEDIUM -> StreamingAudioQuality.MEDIUM
                    else -> StreamingAudioQuality.HIGH
                }
                SaavnAudioQuality.QUALITY_96 -> StreamingAudioQuality.LOW
                SaavnAudioQuality.QUALITY_160 -> StreamingAudioQuality.MEDIUM
                SaavnAudioQuality.QUALITY_320 -> StreamingAudioQuality.HIGH
            }
        }

        val isMetered = connectivityStateHolder.isMeteredNetwork.value
        val forceHigh = !forDownload && isMetered && userPreferencesRepository.forceHighQualityOnMobileFlow.first()
        val targetQuality = if (!forDownload && isMetered && !forceHigh) {
            userPreferencesRepository.streamingAudioQualityMobileFlow.first()
        } else wifiQuality
        val isAutoQuality = !forDownload && (targetQuality == StreamingAudioQuality.AUTO || saavnQuality == SaavnAudioQuality.AUTO)
        val speed = connectivityStateHolder.linkDownstreamBandwidthKbps.value
        val isLowBandwidth = (isMetered && !forceHigh) || (!isMetered && speed in 1..2_000) || connectivityStateHolder.isNetworkRecentlyUnstable.value

        // Lossless sources gate (ArchiveTune source-pool port)
        // Downloads: only attempt Lossless (FLAC/ALAC) when user configured MAX quality and lossless is not bypassed.
        // Playback: check lossless first when enabled.
        // When quality is AUTO and network is constrained, skip lossless immediately to guarantee fastest zero-delay playback.
        val shouldTryLossless = if (bypassLossless) {
            false
        } else if (forDownload) {
            isLosslessEnabled && downloadQuality == com.unshoo.pixelmusic.data.preferences.DownloadAudioQuality.MAX
        } else if (isAutoQuality && isLowBandwidth) {
            false
        } else {
            isLosslessEnabled
        }
        if (shouldTryLossless) {
            val localSongRepository = AppDatabase.getInstance(context).songRepository()
            val savedSong = try { localSongRepository.getSong(videoId) } catch (_: Exception) { null }
            val fastTimeout = when {
                forDownload -> 18_000L
                isAutoQuality -> 6_500L
                isLowBandwidth -> 7_500L
                else -> 10_000L
            }
            resolveLosslessStreamUrl(
                context = context,
                song = song,
                savedSong = savedSong,
                cacheKeys = if (forDownload) emptyList() else listOf(cacheKey, "${videoId}_high"),
                lowDataMode = if (forDownload) false else (isLowBandwidth || maxBitrateKbps in 1..127),
                fastTimeoutMs = fastTimeout,
                forDownload = forDownload,
            )?.let { return it }
        }

        // JioSaavn check:
        // - If JioSaavn is turned OFF, never query JioSaavn (neither for downloads nor streaming).
        // - For downloads when JioSaavn is enabled:
        //   * Max / High: JioSaavn 320 kbps
        //   * Medium: JioSaavn 160 kbps
        //   * Low: bypass JioSaavn completely, fall back to YouTube downloads
        // - For playback: only if JioSaavn streaming toggle is ON
        val shouldTrySaavn = if (bypassSaavn || !isSaavnEnabled) {
            false
        } else if (forDownload) {
            downloadQuality != com.unshoo.pixelmusic.data.preferences.DownloadAudioQuality.LOW
        } else {
            isSaavnEnabled
        }

        if (shouldTrySaavn) {
            try {
                val localSongRepository = AppDatabase.getInstance(context).songRepository()
                val savedSong = try { localSongRepository.getSong(videoId) } catch (_: Exception) { null }
                var effectiveTitle = song.title.ifBlank { savedSong?.title.orEmpty() }
                var effectiveArtist = song.artist.ifBlank { savedSong?.artist.orEmpty() }
                var effectiveAlbum = song.album?.ifBlank { null } ?: savedSong?.album
                var durationStr = song.duration.ifBlank { savedSong?.duration.orEmpty() }
                var effectiveDuration = parseDurationToSeconds(durationStr)

                if (effectiveTitle.isBlank() && videoId.isNotBlank()) {
                    val fetched = withTimeoutOrNull(1_000L) { fetchSongMetadata(videoId) }
                    if (fetched != null) {
                        effectiveTitle = fetched.title
                        effectiveArtist = fetched.artist
                        effectiveAlbum = fetched.album
                        effectiveDuration = parseDurationToSeconds(fetched.duration)
                    }
                }

                if (effectiveTitle.isNotBlank()) {
                    val artistsList = effectiveArtist.split(",", "&", "feat.", "ft.", ";")
                        .map { it.trim() }
                        .filter { it.isNotBlank() }

                    val streamingQuality = if (forDownload) {
                        effectiveQuality
                    } else {
                        when {
                            maxBitrateKbps in 1..127 -> StreamingAudioQuality.LOW
                            maxBitrateKbps in 128..255 -> StreamingAudioQuality.MEDIUM
                            else -> StreamingAudioQuality.HIGH
                        }
                    }

                    val effectiveSaavnQuality = if (forDownload) {
                        when (effectiveQuality) {
                            StreamingAudioQuality.MEDIUM -> SaavnAudioQuality.QUALITY_160
                            else -> SaavnAudioQuality.QUALITY_320
                        }
                    } else {
                        saavnQuality
                    }

                    val timeout = if (forDownload) 5000L else 3000L
                    val saavnResult = withTimeoutOrNull(timeout) {
                        SaavnService.resolveStream(
                            title = effectiveTitle,
                            artists = if (artistsList.isNotEmpty()) artistsList else listOf(effectiveArtist),
                            album = effectiveAlbum,
                            durationSeconds = effectiveDuration,
                            streamingQuality = streamingQuality,
                            maxBitrateKbps = maxBitrateKbps,
                            saavnQuality = effectiveSaavnQuality
                        )
                    }

                    if (saavnResult != null && saavnResult.url.isNotBlank()) {
                        val saavnUrl = saavnResult.url
                        val saavnBitrate = saavnResult.bitrateKbps * 1000
                        val mimeType = "audio/mp4"

                        if (!forDownload && isSaavnEnabled) {
                            kotlinx.coroutines.currentCoroutineContext().ensureActive()
                        LosslessStreamResolver.markUriFresh(saavnUrl, 2 * 60 * 60 * 1000L)
                            streamUrlLruCache.put(cacheKey, saavnUrl)
                            streamMimeTypeLruCache.put(cacheKey, mimeType)
                            streamBitrateLruCache.put(cacheKey, saavnBitrate)
                        }
                        PixelMusicHelper.printd(
                            "$videoId : ${if (forDownload) "Downloading" else "Streaming"} via JioSaavn (${saavnResult.quality}, bitrate=${saavnBitrate})"
                        )
                        return saavnUrl
                    }
                }
            } catch (e: Exception) {
                PixelMusicHelper.printe("$videoId : JioSaavn resolve for ${if (forDownload) "download" else "stream"} failed: ${e.message}")
            }
        }

        val urlResult = getSongUrlFromYoutube(
            context = context,
            song = song,
            lowQuality = (forDownload && effectiveQuality == StreamingAudioQuality.LOW),
            maxBitrateKbps = maxBitrateKbps,
            legacyOnly = forDownload,
            configuredQuality = if (forDownload) null else targetQuality,
        )
        val url = urlResult.first
        val mimeType = urlResult.second
        val bitrate = urlResult.third
        if (!forDownload) {
            streamUrlLruCache.put(cacheKey, url)
            mimeType?.let { streamMimeTypeLruCache.put(cacheKey, it) }
            bitrate?.let { streamBitrateLruCache.put(cacheKey, it) }
        }
        return url
    }

    // A failed offline transfer can need a fresh signed URL. Keep active playback and tracking intact.
    internal fun invalidateDownloadCandidate(youtubeId: String) {
        val candidatePrefix = "$youtubeId|"
        resolvedCandidateUrlCache.entries.removeIf { it.key.startsWith(candidatePrefix) }
    }

    /** Invalidate ALL cached stream URLs for a video ID (including quality-specific _q* keys). */
    fun invalidateStreamCache(youtubeId: String) {
        cleanVisionClient.invalidateWarmTrack(youtubeId)
        // Always remove the known aliases first.
        streamUrlLruCache.remove("${youtubeId}_low")
        streamUrlLruCache.remove("${youtubeId}_high")
        streamMimeTypeLruCache.remove("${youtubeId}_low")
        streamMimeTypeLruCache.remove("${youtubeId}_high")
        streamBitrateLruCache.remove("${youtubeId}_low")
        streamBitrateLruCache.remove("${youtubeId}_high")
        // Also sweep quality-specific _q* keys so stale expired URLs can't be replayed.
        val prefix = "${youtubeId}_"
        streamUrlLruCache.snapshot().keys.filter { it.startsWith(prefix) }.forEach {
            streamUrlLruCache.remove(it)
            streamMimeTypeLruCache.remove(it)
            streamBitrateLruCache.remove(it)
        }
        invalidateDownloadCandidate(youtubeId)
        StreamFallbackPlanner.invalidateTrack(youtubeId)
        localFilePathCache.remove(youtubeId)
        playbackTrackingCache.remove(youtubeId)
        watchtimeTrackingCache.remove(youtubeId)
        com.unshoo.pixelmusic.data.service.player.StreamChoice.forget(youtubeId)
    }


    private const val MAX_TRACKING_CACHE_ENTRIES = 300

    /** videoId -> time of the last "no matching file in the local library" lookup. */
    private val localMatchMissCache = java.util.concurrent.ConcurrentHashMap<String, Long>()
    private const val LOCAL_MATCH_MISS_TTL_MS = 10 * 60_000L


    /**
     * Offline-first lookup shared by every playback resolve:
     *  1. a finished download in the app's audio folder (any container),
     *  2. the downloaded-songs DB record,
     *  3. a matching file in the user's own music library (title/artist/duration match).
     * Positive hits are cached in [localFilePathCache]; library misses are cached briefly in
     * [localMatchMissCache] so streaming never pays for the scan twice.
     */
    private suspend fun getSavedSong(context: Context, videoId: String): Song? = try {
        AppDatabase.getInstance(context).songRepository().getSong(videoId)
    } catch (e: Exception) {
        if (e is kotlinx.coroutines.CancellationException) throw e
        null
    }

    private suspend fun resolveOfflineFirst(context: Context, song: Song, saved: Song?): String? {
        val videoId = song.youtubeId
        if (videoId.isBlank()) return null
        runCatching {
            val audioDir = PixelMusicHelper.getDownloadDirectory(context, Constants.Downloads.AUDIO_FILES_FOLDER)
            for (ext in OFFLINE_AUDIO_EXTENSIONS) {
                val f = File(audioDir, "$videoId.$ext")
                if (f.isFile && f.length() > 0L) {
                    localFilePathCache.put(videoId, f.absolutePath)
                    return f.absolutePath
                }
            }
        }
        val savedPath = com.unshoo.pixelmusic.utils.OfflineAudioResolver.readableAudioPath(context, saved?.audioFilePath)
        if (savedPath != null) {
            localFilePathCache.put(videoId, savedPath)
            return savedPath
        }
        // BUGFIX: the phone's own copy of a song used to replace the app's saved/streamed song
        // whenever titles roughly matched. Only do this when the user opted in.
        if (!useDeviceLibraryMatches) return null
        val lastMiss = localMatchMissCache[videoId]
        if (lastMiss != null && System.currentTimeMillis() - lastMiss < LOCAL_MATCH_MISS_TTL_MS) return null
        val matched = com.unshoo.pixelmusic.utils.LocalAudioDuplicateMatcher
            .findMatchingLocalFilePath(context, song, allowLossless = true)
        if (matched != null) {
            localFilePathCache.put(videoId, matched)
            localMatchMissCache.remove(videoId)
            return matched
        }
        if (localMatchMissCache.size > 2_000) localMatchMissCache.clear()
        localMatchMissCache[videoId] = System.currentTimeMillis()
        return null
    }

    private val OFFLINE_AUDIO_EXTENSIONS = arrayOf("m4a", "opus", "flac", "mp3", "ogg", "webm")

    /** Mirrors the "Use matching songs from phone storage" setting (set by MusicService). */
    @Volatile
    var useDeviceLibraryMatches: Boolean = false
        set(value) {
            if (field != value) {
                field = value
                // Drop paths resolved under the old rule so the change applies immediately.
                localFilePathCache.evictAll()
                localMatchMissCache.clear()
            }
        }

    /** Forget negative local-library matches (call after a media rescan). */
    fun clearLocalMatchMisses() = localMatchMissCache.clear()

    /**
     * Drops expired entries from the resolved-candidate-URL cache and caps the size of the
     * playback-tracking maps.
     *
     * Note this is memory hygiene, not a playback-correctness fix: [resolvedCandidateUrlCache]
     * is an unbounded map keyed by video/itag/client/auth, so a long-running session that plays
     * many different songs can otherwise accumulate entries indefinitely. The stream/mime/bitrate
     * caches above are already size-capped LruCaches, and every read site (e.g. the
     * resolvedCandidateUrlCache lookup during resolution) already re-checks expiry with a safety
     * margin before trusting a cached URL — a stale entry is never served either way, pruned or
     * not. Safe to call periodically (e.g. from onTrimMemory or a background sync tick).
     */
    fun pruneExpiredCaches() {
        val now = System.currentTimeMillis()
        resolvedCandidateUrlCache.entries.removeIf { (_, cached) -> cached.second <= now }
        if (playbackTrackingCache.size > MAX_TRACKING_CACHE_ENTRIES) {
            playbackTrackingCache.keys
                .take(playbackTrackingCache.size - MAX_TRACKING_CACHE_ENTRIES)
                .forEach { playbackTrackingCache.remove(it) }
        }
        if (watchtimeTrackingCache.size > MAX_TRACKING_CACHE_ENTRIES) {
            watchtimeTrackingCache.keys
                .take(watchtimeTrackingCache.size - MAX_TRACKING_CACHE_ENTRIES)
                .forEach { watchtimeTrackingCache.remove(it) }
        }
    }

    private fun extractDuration(songContent: JsonObject): String {
        val durationRegex = Regex("""\d+:\d{2}(:\d{2})?""")

        val fixedDuration = songContent["fixedColumns"]
            ?.jsonArray
            ?.firstOrNull()
            ?.jsonObject
            ?.get("musicResponsiveListItemFixedColumnRenderer")
            ?.jsonObject
            ?.get("text")
            ?.jsonObject
            ?.get("runs")
            ?.jsonArray
            ?.firstOrNull()
            ?.jsonObject
            ?.get("text")
            ?.jsonPrimitive
            ?.contentOrNull

        if (fixedDuration != null) {
            return fixedDuration
        }

        val flexColumns = songContent["flexColumns"]
            ?.jsonArray
            ?: return ""

        for (column in flexColumns) {
            val runs = column.jsonObject["musicResponsiveListItemFlexColumnRenderer"]
                ?.jsonObject
                ?.get("text")
                ?.jsonObject
                ?.get("runs")
                ?.jsonArray
                ?: continue

            for (run in runs) {
                val text = run.jsonObject["text"]
                    ?.jsonPrimitive
                    ?.contentOrNull
                    ?: continue

                if (durationRegex.matches(text)) {
                    return text
                }
            }
        }

        return ""
    }

    internal val mediaHeaders = MediaHeaders()
    private val cleanVisionClient = CleanVisionClient({ client })
    private val directAudioLock = Any()
    @Volatile private var directAudioInstance: InnerTubeXAudio? = null
    @Volatile private var currentProxy: java.net.Proxy? = null
    @Volatile private var currentProxyUsername: String? = null
    @Volatile private var currentProxyPassword: String? = null
    @Volatile private var configuredFilesDir: File? = null
    @Volatile private var configuredConfigRepo: com.metrolist.innertubex.cipher.PlayerConfigRepository? = null

    private val directAudio: InnerTubeXAudio
        get() = directAudioInstance ?: synchronized(directAudioLock) {
            directAudioInstance ?: InnerTubeXAudio(
                dns = okhttp3.Dns { host -> YouTube.dns.lookup(host) },
                proxy = currentProxy,
                proxyUsername = currentProxyUsername,
                proxyPassword = currentProxyPassword,
            ).also { created ->
                val filesDir = configuredFilesDir
                val configRepo = configuredConfigRepo
                if (filesDir != null && configRepo != null) {
                    created.configurePersistence(filesDir, configRepo)
                }
                directAudioInstance = created
            }
        }

    private fun playerAudio(
        url: String,
        format: PlayerResponse.StreamingData.Format,
        tracking: PlayerResponse.PlaybackTracking?,
    ) = PlaybackAudio(
        url = url,
        mimeType = normalizeMimeType(format.mimeType),
        bitrate = format.averageBitrate?.takeIf { it > 0 } ?: format.bitrate,
        headers = null,
        expiresAtMs = null,
        playbackUrl = tracking?.videostatsPlaybackUrl?.baseUrl,
        watchtimeUrl = tracking?.videostatsWatchtimeUrl?.baseUrl,
    )

    /** Downloads and emergency retries omit configuredQuality and keep their existing resolver. */
    internal suspend fun getSongUrlFromYoutube(
        context: Context,
        song: Song,
        retries: Int = Constants.YoutubeApi.RETRY_COUNT,
        lowQuality: Boolean = false,
        maxBitrateKbps: Int = 0,
        configuredQuality: StreamingAudioQuality? = null,
        legacyOnly: Boolean = false,
    ): Triple<String, String?, Int?> {
        val videoId = song.youtubeId
        unplayableReason(videoId)?.let { reason ->
            throw IllegalStateException("Track unavailable: $reason")
        }
        val prefs = EntryPointAccessors.fromApplication(
            context.applicationContext, YoutubeHelperEntryPoint::class.java
        ).userPreferencesRepository()
        val client = try {
            prefs.playerStreamClientFlow.first()
        } catch (_: java.io.IOException) {
            PlayerStreamClient.ANDROID_VR
        }
        val auth = YouTube.currentPlaybackAuthState()
        val musicRefused = isMusicStreamRefused(videoId) || !musicHealth.shouldPreferMusic()
        val usePremium = YouTubePremiumStatus.shouldUsePremium(auth)
        val mode = YouTubePlaybackPolicy.mode(
            configuredQuality.takeUnless { musicRefused }, maxBitrateKbps, lowQuality, auth, usePremium
        )
        val throttled = isVideoThrottled(videoId) && !musicRefused
        val locale = YouTube.locale
        return resolvePlaybackAudio(
            client = client,
            ceilingKbps = maxBitrateKbps,
            mode = mode,
            modernTimeoutMs = 3_500L,
            music = {
                resolveSignedInMusic(videoId, auth, client, legacyOnly).also { picked ->
                    if (picked != null) musicHealth.recordSuccess() else musicHealth.recordFailure()
                }
            },
            cleanVision = {
                if (client == PlayerStreamClient.WEB_REMIX || throttled) null
                else cleanVisionClient.resolve(videoId, lowQuality, maxBitrateKbps)
            },
            modern = {
                // Only legacy clients handle custom proxies.
                if (legacyOnly || throttled || YouTube.proxy != null) null
                else directAudio.resolve(videoId, lowQuality, maxBitrateKbps, auth.visitorData, locale.gl, locale.hl)
            },
            directFallback = {
                if (client == PlayerStreamClient.WEB_REMIX || throttled || isClientQuarantined("ANDROID_VR")) {
                    null
                } else {
                    resolveAndroidVrStreamUrl(videoId, lowQuality, maxBitrateKbps, retries).also {
                        currentCoroutineContext().ensureActive()
                        if (it != null) clearClientQuarantine("ANDROID_VR")
                    }
                }
            },
            legacy = {
                resolveLegacyAudio(
                    prefs, client, song, retries, lowQuality, maxBitrateKbps,
                    skipMusic = musicRefused || mode != YouTubePlaybackPolicy.Mode.STANDARD,
                )
            },
            onSelected = { stream ->
                if (!auth.sameAccountAs(YouTube.currentPlaybackAuthState())) {
                    throw kotlinx.coroutines.CancellationException("YouTube account changed during playback resolution")
                }
                mediaHeaders.remember(stream)
                stream.playbackUrl?.let { playbackTrackingCache[videoId] = it }
                stream.watchtimeUrl?.let { watchtimeTrackingCache[videoId] = it }
                val itag = stream.url.substringAfter("itag=", "").substringBefore('&').toIntOrNull()
                PixelMusicHelper.printd("$videoId : YouTube mode=$mode itag=$itag bitrate=${stream.bitrate}")
            },
        )
    }

    private suspend fun resolveLegacyAudio(
        prefs: UserPreferencesRepository,
        client: PlayerStreamClient,
        song: Song,
        retries: Int,
        lowQuality: Boolean,
        maxBitrateKbps: Int,
        skipMusic: Boolean,
    ): Triple<String, String?, Int?> {
        val videoId = song.youtubeId
        var lastError: Throwable? = null

        // Preserve authenticated client fallback before the final extractor.
        resolveArchiveTuneStreamUrl(prefs, client, videoId, lowQuality, maxBitrateKbps, skipMusic)?.let { return it }

        // Stage 3 — NewPipe extractor (both apps' final fallback).
        PixelMusicHelper.printd("$videoId : Falling back to NewPipe extractor")
        // Playback callers already bound quality and source retries. Respect their
        // one-attempt budget here too, including when a queue job was cancelled.
        repeat(retries) { attempt ->
            currentCoroutineContext().ensureActive()
            try {
                return resolveNewPipeStreamUrl(song, lowQuality, maxBitrateKbps)
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                permanentUnplayableReason(e)?.let { reason ->
                    rememberUnplayable(videoId, reason)
                    throw Exception("Track unavailable: $reason", e)
                }
                lastError = e
                if (attempt < retries - 1) delay(Constants.YoutubeApi.RETRY_DELAY * (attempt + 1))
            }
        }
        throw Exception("Could not resolve audio after $retries attempts", lastError)
    }

    // NewPipe's blocking API can outlive cancellation of a socket read. Bound the number of
    // those calls and let playback stop waiting immediately when another client wins.
    private val extractionDispatcher = Dispatchers.IO.limitedParallelism(2)

    private suspend fun <T> awaitExtraction(block: () -> T): T {
        currentCoroutineContext().ensureActive()
        val work = backgroundScope.async(extractionDispatcher) { runInterruptible { block() } }
        return try {
            work.await()
        } finally {
            work.cancel()
        }
    }

    private suspend fun resolveSignedInMusic(
        videoId: String,
        auth: PlaybackAuthState,
        client: PlayerStreamClient,
        legacyOnly: Boolean,
    ): PlaybackAudio? {
        if (!legacyOnly && YouTube.proxy == null && client.usesInnerTubeX) {
            val locale = YouTube.locale
            val modernPremium = try {
                directAudio.resolvePremium(videoId, auth, locale.gl, locale.hl)
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                PixelMusicHelper.printd("$videoId : InnerTubeX Premium failed (${e.message}), falling back to legacy WEB_REMIX")
                null
            }
            currentCoroutineContext().ensureActive()
            val usable = modernPremium?.takeIf { it.usable(System.currentTimeMillis(), ceilingKbps = 0) }
            if (usable != null) {
                val itag = usable.url.substringAfter("itag=", "").substringBefore('&').toIntOrNull()
                YouTubePremiumStatus.recordPlaybackResult(auth, itag, fromAuthenticatedMusic = true)
                return usable
            }
        }
        return resolveSignedInMusicLegacy(videoId, auth)
    }

    private suspend fun resolveSignedInMusicLegacy(videoId: String, auth: PlaybackAuthState): PlaybackAudio? {
        val timestamp = awaitExtraction { NewPipeUtils.getSignatureTimestamp(videoId).getOrNull() }
        val result = YouTube.playerForStream(
            videoId = videoId,
            client = WEB_REMIX,
            signatureTimestamp = timestamp,
            setLogin = true,
            authState = auth,
        ).getOrNull() ?: return null
        val response = result.response
        if (response.playabilityStatus.status != "OK" ||
            response.videoDetails?.videoId?.let { it != videoId } == true
        ) return null
        val formats = response.streamingData?.adaptiveFormats ?: return null
        val candidates = YouTubePlaybackPolicy.musicCandidates(formats)
        val hasAnyPremiumFormat = candidates.any { YouTubePlaybackPolicy.isPremiumItag(it.itag) }
        for (format in candidates) {
            currentCoroutineContext().ensureActive()
            if (shouldSkipCipheredWebCandidate(WEB_REMIX, format, result.session)) continue
            val url = awaitExtraction {
                NewPipeUtils.getStreamUrl(format, videoId, WEB_REMIX, result.session).getOrNull()
            } ?: continue
            if (url.isBlank()) continue
            YouTubePremiumStatus.recordPlaybackResult(
                auth = auth,
                itag = if (hasAnyPremiumFormat && !YouTubePlaybackPolicy.isPremiumItag(format.itag)) null else format.itag,
                fromAuthenticatedMusic = true,
            )
            return playerAudio(
                StreamClientUtils.patchClientVersion(url, WEB_REMIX.clientVersion), format, response.playbackTracking
            )
        }
        if (candidates.isNotEmpty() && !hasAnyPremiumFormat) {
            YouTubePremiumStatus.recordPlaybackResult(
                auth = auth,
                itag = candidates.first().itag,
                fromAuthenticatedMusic = true,
            )
        }
        return null
    }

    /**
     * umihi-music fast path: a single Innertube player request with the ANDROID_VR client.
     * BotGuard minting is explicitly skipped for this call (copy of the auth state with
     * webClientPoTokenEnabled=false): ANDROID_VR plain URLs need no PoToken, and the synchronous
     * BotGuardTokenGenerator.mintToken() inside YouTube.player() was adding seconds per request.
     */
    private suspend fun resolveAndroidVrStreamUrl(
        videoId: String,
        lowQuality: Boolean,
        maxBitrateKbps: Int,
        retries: Int
    ): PlaybackAudio? = withContext(Dispatchers.IO) {
        repeat(retries) { attempt ->
            val previousVisitorData = YouTube.visitorData

            val response = try {
                YouTube.player(
                    videoId = videoId,
                    client = ANDROID_VR_1_65_10,
                    setLogin = false,
                    authState = YouTube.currentPlaybackAuthState()
                        .copy(webClientPoTokenEnabled = false),
                ).getOrNull()
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            } ?: run {
                PixelMusicHelper.printe("$videoId : ANDROID_VR player request failed (attempt ${attempt + 1}/$retries)")
                if (attempt < retries - 1) {
                    delay(Constants.YoutubeApi.RETRY_DELAY)
                    return@repeat
                }
                return@withContext null
            }

            val status = response.playabilityStatus.status
            val reason = response.playabilityStatus.reason.orEmpty()

            if (status == "OK") {
                val picked = pickDirectAudioFormat(response, lowQuality, maxBitrateKbps)
                if (picked != null) {
                    return@withContext playerAudio(picked.url!!, picked, response.playbackTracking)
                }

                PixelMusicHelper.printe("$videoId : ANDROID_VR returned no direct audio formats")
                return@withContext null
            }

            PixelMusicHelper.printe("$videoId : ANDROID_VR playability failed status=$status reason=$reason")

            // umihi parity: on bot checks, rotate visitorData once and retry the same fast client;
            // anything else is not recoverable here, so bail to the NewPipe fallback.
            val lowerReason = reason.lowercase(Locale.US)
            val isBot = "bot" in lowerReason || "unusual traffic" in lowerReason || "automated" in lowerReason
            if (isBot && attempt < retries - 1) {
                val refreshedVisitorData = try {
                    YouTube.visitorData().getOrNull()
                } catch (_: Exception) {
                    null
                }
                if (!refreshedVisitorData.isNullOrBlank() && refreshedVisitorData != previousVisitorData) {
                    YouTube.visitorData = refreshedVisitorData
                    PixelMusicHelper.printd("$videoId : Retrying ANDROID_VR with rotated visitorData (${attempt + 2}/$retries)")
                } else {
                    return@withContext null
                }
            } else {
                return@withContext null
            }
        }
        null
    }

    /**
     * umihi's selection rule, parameterised by our quality ceiling: among the PLAIN-url audio
     * formats pick the highest bitrate (best under the ceiling when configured; lowest first
     * only for the weak-link LOW path). Direct `url` formats only — never ciphered signatures.
     */
    private fun codecRank(mimeType: String): Int = when {
        mimeType.contains("opus", ignoreCase = true) -> 3
        mimeType.contains("mp4a", ignoreCase = true) || mimeType.contains("mp4", ignoreCase = true) || mimeType.contains("aac", ignoreCase = true) -> 2
        else -> 1
    }

    private fun pickDirectAudioFormat(
        response: PlayerResponse,
        lowQuality: Boolean,
        maxBitrateKbps: Int
    ): PlayerResponse.StreamingData.Format? {
        val directAudio = response.streamingData?.adaptiveFormats.orEmpty()
            .filter { !it.url.isNullOrBlank() }
            .filter { it.mimeType.startsWith("audio/", ignoreCase = true) }
            .filter {
                !it.mimeType.contains("mp3", ignoreCase = true) &&
                    !it.mimeType.contains("mpeg", ignoreCase = true) &&
                    !it.mimeType.contains("mpga", ignoreCase = true)
            }
        if (directAudio.isEmpty()) return null

        val preferOpusHigher = compareByDescending<PlayerResponse.StreamingData.Format> { codecRank(it.mimeType) }
            .thenByDescending { it.bitrate }

        val preferLower = compareBy<PlayerResponse.StreamingData.Format> { it.bitrate }
            .thenByDescending { codecRank(it.mimeType) }

        return when {
            lowQuality -> directAudio.sortedWith(preferLower).firstOrNull()
            maxBitrateKbps > 0 -> {
                // Allow 5% VBR overhead matching PlaybackAudio.usable().
                val bpsCeiling = maxBitrateKbps * 1050
                val withinCeiling = directAudio.filter { it.bitrate <= bpsCeiling }
                if (withinCeiling.isNotEmpty()) {
                    withinCeiling.sortedWith(preferOpusHigher).firstOrNull()
                } else {
                    directAudio.sortedWith(preferLower).firstOrNull()
                }
            }
            else -> directAudio.sortedWith(preferOpusHigher).firstOrNull()
        }
    }

    /**
     * umihi fallback: NewPipe extractor (watch-page scrape) best audio stream, with the same
     * quality-cap parameterisation and zero cipher handling.
     */
    private suspend fun resolveNewPipeStreamUrl(
        song: Song,
        lowQuality: Boolean,
        maxBitrateKbps: Int
    ): Triple<String, String?, Int?> = awaitExtraction {
        val service = ServiceList.YouTube
        val extractor = service.getStreamExtractor(song.youtubeUrl)
        extractor.fetchPage()

        val streams = extractor.audioStreams.filter { stream ->
            val suffix = stream.format?.suffix?.lowercase().orEmpty()
            val name = stream.format?.name?.lowercase().orEmpty()
            stream.content.isNotBlank() &&
                !suffix.contains("mp3") && !suffix.contains("mpeg") && !suffix.contains("mpga") &&
                !name.contains("mp3") && !name.contains("mpeg") && !name.contains("mpga")
        }

        fun codecOrder(stream: org.schabi.newpipe.extractor.stream.AudioStream): Int {
            val suffix = stream.format?.suffix?.lowercase().orEmpty()
            val name = stream.format?.name?.lowercase().orEmpty()
            return when {
                suffix.contains("opus") || name.contains("opus") -> 0
                suffix.contains("m4a") || name.contains("m4a") || suffix.contains("mp4") || name.contains("mp4") -> 1
                suffix.contains("webm") || name.contains("webm") -> 2
                else -> 3
            }
        }

        // NewPipe reports averageBitrate in kbps, not bps. Sort by codec first so ties favor Opus > M4A > WebM.
        val orderedByCodec = streams.sortedBy(::codecOrder)
        val selectedStream = YouTubePlaybackPolicy.selectFallback(
            streams = orderedByCodec,
            low = lowQuality,
            ceilingKbps = maxBitrateKbps,
            kbps = { it.averageBitrate },
        ) ?: throw Exception("No valid audio streams found")

        val suffix = selectedStream.format?.suffix?.lowercase().orEmpty()
        val name = selectedStream.format?.name?.lowercase().orEmpty()
        val mime = when {
            suffix.contains("opus") || name.contains("opus") -> "audio/opus"
            suffix.contains("m4a") || name.contains("m4a") || suffix.contains("mp4") || name.contains("mp4") -> "audio/mp4"
            suffix.contains("webm") || name.contains("webm") -> "audio/webm"
            else -> null
        }
        Triple(selectedStream.content, mime, selectedStream.averageBitrate.takeIf { it > 0 }?.times(1000))
    }

    // ════════════════════════════════════════════════════════════════════════════════════
    //  Stage 2 — ArchiveTune (rukamori/ArchiveTune YTPlayerUtils) robust multi-client fallback
    //  Ported faithfully, with the PixelMusic-slowdown pieces REMOVED:
    //   ✗ no per-candidate byte-range validateStatus probe (ArchiveTune trusts direct URLs)
    //   ✗ no double full-resolution on failure
    //   ✓ direct-url formats tried FIRST (zero decipher work on the common path)
    //   ✓ per-(videoId|itag|client) resolved URL cache — skips repeat n-throttle deobfuscation
    //   ✓ single BotGuard/visitorData repair on bot-detection, then same-client retry
    //   ✓ login-context-aware client ordering + loginRequired gating
    // ════════════════════════════════════════════════════════════════════════════════════

    private suspend fun resolveArchiveTuneStreamUrl(
        userPrefs: UserPreferencesRepository,
        preferredClient: PlayerStreamClient,
        videoId: String,
        lowQuality: Boolean,
        maxBitrateKbps: Int,
        skipMusic: Boolean,
    ): Triple<String, String?, Int?>? = withContext(Dispatchers.IO) {
        if (lastSuccessfulClientKey == null) {
            try {
                lastSuccessfulClientKey = userPrefs.lastSuccessfulYoutubeClientKeyFlow.first()
            } catch (_: Exception) {}
        }

        var authState = YouTube.currentPlaybackAuthState()
        // Compute signature timestamp lazily only for clients that actually need cipher handling;
        // direct-URL native clients (ANDROID_VR, IOS, VISIONOS) skip this step with zero CPU cost.
        var cachedSigTimestamp: Int? = null
        var sigTimestampLoaded = false
        suspend fun signatureTimestampFor(forClient: YouTubeClient): Int? {
            if (!forClient.useSignatureTimestamp) return null
            if (!sigTimestampLoaded) {
                sigTimestampLoaded = true
                cachedSigTimestamp = awaitExtraction {
                    NewPipeUtils.getSignatureTimestamp(videoId).getOrNull()
                }
            }
            return cachedSigTimestamp
        }

        // Restored c1f0a41 serial resolution (instant tap-to-play): one client at a time,
        // direct plain-URL clients first, early exit on first success.
        val clients = buildStreamClientOrder(preferredClient, authState)
        var didRepairAuthAfterBotDetection = false

        for (client in clients) {
            currentCoroutineContext().ensureActive()
            if (skipMusic && client == WEB_REMIX) continue
            // ArchiveTune rule: never burn a request on a login-required client when anonymous.
            if (client.loginRequired && !(authState.hasPlaybackLoginContext && client.loginSupported)) {
                continue
            }

            val sigTs = signatureTimestampFor(client)
            val response = try {
                YouTube.player(
                    videoId = videoId,
                    client = client,
                    signatureTimestamp = sigTs,
                    setLogin = client.loginSupported && authState.hasPlaybackLoginContext,
                    authState = authState,
                ).getOrNull()
            } catch (e: Exception) {
                PixelMusicHelper.printe("$videoId : ${client.clientName} player request failed: ${e.message}")
                null
            } ?: continue

            var status = response.playabilityStatus.status
            var streamResponse = response

            if (status != "OK") {
                val reason = response.playabilityStatus.reason.orEmpty()
                PixelMusicHelper.printe("$videoId : ${client.clientName} playability status=$status reason=$reason")

                // ArchiveTune bot-detection repair: invalidate BotGuard session + rotate
                // visitorData once per resolve, then retry the SAME client a single time.
                if (isBotDetectionReason(reason) && !didRepairAuthAfterBotDetection) {
                    didRepairAuthAfterBotDetection = true
                    repairPlaybackAuthAfterBotDetection()?.let { repaired ->
                        authState = repaired
                    }
                    val retried = try {
                        YouTube.player(
                            videoId = videoId,
                            client = client,
                            signatureTimestamp = sigTs,
                            setLogin = client.loginSupported && authState.hasPlaybackLoginContext,
                            authState = authState,
                        ).getOrNull()
                    } catch (_: Exception) {
                        null
                    } ?: continue
                    status = retried.playabilityStatus.status
                    streamResponse = retried
                }
                if (status != "OK") {
                    if (status == "LOGIN_REQUIRED" && !authState.hasPlaybackLoginContext) {
                        quarantineClient(StreamClientUtils.buildClientKey(client))
                    }
                    continue
                }
            }

            val candidates = selectArchiveTuneCandidates(streamResponse, lowQuality, maxBitrateKbps)
            if (candidates.isEmpty()) continue

            var resolved: Triple<String, String?, Int?>? = null
            for (candidate in candidates) {
                currentCoroutineContext().ensureActive()
                if (shouldSkipCipheredWebCandidate(client, candidate, authState)) continue

                val cacheKey = "$videoId|${candidate.itag}|${client.clientName}|${authState.fingerprint.hashCode()}"
                val cached = resolvedCandidateUrlCache[cacheKey]
                val url: String? = if (
                    cached != null && cached.second > System.currentTimeMillis() + CANDIDATE_URL_EXPIRY_SAFETY_MS
                ) {
                    cached.first
                } else {
                    // ArchiveTune findUrl: direct URL → client-version patch; ciphered → NewPipe
                    // deobfuscation; n-parameter only when the URL actually carries one.
                    awaitExtraction {
                        NewPipeUtils.getStreamUrl(candidate, videoId, client, authState).getOrNull()
                    }
                        ?.let { StreamClientUtils.patchClientVersion(it, client.clientVersion) }
                        ?.also { resolvedCandidateUrlCache[cacheKey] = it to expiryFromStreamUrl(it) }
                }

                // ArchiveTune purity: NO byte-range validation probe before accepting.
                if (url != null) {
                    resolved = Triple(url, normalizeMimeType(candidate.mimeType), candidate.bitrate)
                    break
                }
            }

            if (resolved != null) {
                streamResponse.playbackTracking?.videostatsPlaybackUrl?.baseUrl?.let {
                    playbackTrackingCache[videoId] = it
                }
                streamResponse.playbackTracking?.videostatsWatchtimeUrl?.baseUrl?.let {
                    watchtimeTrackingCache[videoId] = it
                }
                val clientKey = StreamClientUtils.buildClientKey(client)
                clearClientQuarantine(clientKey)
                lastSuccessfulClientKey = clientKey
                backgroundScope.launch {
                    try {
                        userPrefs.setLastSuccessfulYoutubeClientKey(clientKey)
                    } catch (_: Exception) {}
                }
                PixelMusicHelper.printd(
                    "$videoId : stream via ArchiveTune fallback client ${client.clientName} (bitrate=${resolved.third})"
                )
                return@withContext resolved
            }
        }

        PixelMusicHelper.printe("$videoId : ArchiveTune fallback could not resolve a playable stream")
        null
    }

    /**
     * ArchiveTune client order: last-successful first, the user's preferred client next,
     * then the fallback list (ANDROID_VR family first). Login-capable clients ordered first
     * when a YouTube Music session exists.
     */
    private fun buildStreamClientOrder(
        preferredStreamClient: PlayerStreamClient,
        authState: PlaybackAuthState,
    ): List<YouTubeClient> {
        val preferredYouTubeClient = resolvePreferredPlaybackClient(preferredStreamClient, authState)
        val lastSuccessfulClient = lastSuccessfulClientKey?.let { key ->
            STREAM_FALLBACK_CLIENTS.find { StreamClientUtils.buildClientKey(it) == key }
        }

        val orderedFallbackClients =
            if (authState.hasPlaybackLoginContext) {
                (STREAM_FALLBACK_CLIENTS.filter { it.loginSupported } +
                    STREAM_FALLBACK_CLIENTS.filterNot { it.loginSupported })
            } else {
                // When anonymous, exhaust plain-URL native clients (ANDROID_VR, IOS, IPADOS, VISIONOS)
                // before ciphered/Web clients so no signatureTimestamp or decipher work runs needlessly.
                STREAM_FALLBACK_CLIENTS.filter { !it.loginRequired && !it.useSignatureTimestamp } +
                    STREAM_FALLBACK_CLIENTS.filter { !it.loginRequired && it.useSignatureTimestamp }
            }.sortedBy { if (isClientQuarantined(StreamClientUtils.buildClientKey(it))) 1 else 0 }

        return buildList {
            if (preferredStreamClient == PlayerStreamClient.WEB_REMIX) add(preferredYouTubeClient)
            lastSuccessfulClient?.let { add(it) }
            add(preferredYouTubeClient)
            addAll(orderedFallbackClients)
            if (preferredYouTubeClient != WEB_REMIX) add(WEB_REMIX)
        }.distinct()
    }

    private fun resolvePreferredPlaybackClient(
        preferredStreamClient: PlayerStreamClient,
        authState: PlaybackAuthState,
    ): YouTubeClient {
        val hasPlayerPoToken = !authState.resolvePlayerPoToken(WEB_REMIX).isNullOrBlank()
        val hasGvsPoToken = !authState.resolveGvsPoToken(WEB_REMIX).isNullOrBlank()

        if (preferredStreamClient != PlayerStreamClient.WEB_REMIX &&
            authState.hasPlaybackLoginContext &&
            authState.webClientPoTokenEnabled &&
            hasPlayerPoToken &&
            hasGvsPoToken
        ) {
            return WEB_REMIX
        }

        return when (preferredStreamClient) {
            PlayerStreamClient.INNERTUBE_X_AUTO, PlayerStreamClient.ANDROID_VR ->
                if (authState.hasPlaybackLoginContext) ANDROID_MUSIC else ANDROID_VR_NO_AUTH
            PlayerStreamClient.WEB_REMIX -> WEB_REMIX
        }
    }

    private fun isCipheredFormat(format: PlayerResponse.StreamingData.Format): Boolean {
        return format.url == null && (format.signatureCipher != null || format.cipher != null)
    }

    private fun shouldSkipCipheredWebCandidate(
        client: YouTubeClient,
        format: PlayerResponse.StreamingData.Format,
        authState: PlaybackAuthState,
    ): Boolean {
        val isWebClient = StreamClientUtils.isWebClient(client.clientName)
        val isCiphered = isCipheredFormat(format)
        val hasGvsPoToken = !authState.resolveGvsPoToken(client).isNullOrBlank()
        if (authState.webClientPoTokenEnabled && isWebClient && isCiphered && !hasGvsPoToken) {
            PixelMusicHelper.printd(
                "Skipping ciphered ${client.clientName} stream candidate because Web PoToken playback is enabled but no GVS token is available"
            )
            return true
        }
        return false
    }

    /**
     * ArchiveTune `selectAudioFormatCandidates`: DIRECT-URL formats first (they need zero
     * decipher work), then bitrate under the quality ceiling, then codec rank (opus > mp4a),
     * then sample rate.
     */
    private fun selectArchiveTuneCandidates(
        response: PlayerResponse,
        lowQuality: Boolean,
        maxBitrateKbps: Int,
    ): List<PlayerResponse.StreamingData.Format> {
        val formats = response.streamingData?.adaptiveFormats.orEmpty()
            .filter {
                it.mimeType.contains("audio", ignoreCase = true) &&
                    it.bitrate > 0 &&
                    !it.mimeType.contains("mp3", ignoreCase = true) &&
                    !it.mimeType.contains("mpeg", ignoreCase = true) &&
                    !it.mimeType.contains("mpga", ignoreCase = true)
            }
        if (formats.isEmpty()) return emptyList()

        fun codecRank(mimeType: String): Int = when {
            mimeType.contains("opus", ignoreCase = true) -> 3
            mimeType.contains("mp4a", ignoreCase = true) || mimeType.contains("mp4", ignoreCase = true) -> 2
            else -> 1
        }

        val directFirst = compareByDescending<PlayerResponse.StreamingData.Format> { it.url != null }
        val highTierFirst = compareByDescending<PlayerResponse.StreamingData.Format> {
            when (it.itag) {
                YouTubePlaybackPolicy.OPUS_HIGH -> 2
                YouTubePlaybackPolicy.AAC_HIGH -> 1
                else -> 0
            }
        }
        val preferHigher = highTierFirst
            .thenComparing(directFirst)
            .thenByDescending { codecRank(it.mimeType) }
            .thenByDescending { it.bitrate }
            .thenByDescending { it.audioSampleRate ?: 0 }
        val preferLower = directFirst
            .thenBy { it.bitrate }
            .thenByDescending { codecRank(it.mimeType) }
            .thenByDescending { it.audioSampleRate ?: 0 }

        val bpsCeiling = maxBitrateKbps * 1000
        return when {
            lowQuality -> formats.sortedWith(preferLower)
            bpsCeiling > 0 -> {
                val withinCeiling = formats.filter { it.bitrate <= bpsCeiling }.sortedWith(preferHigher)
                val aboveCeiling = formats.filter { it.bitrate > bpsCeiling }.sortedWith(preferLower)
                withinCeiling + aboveCeiling
            }
            else -> formats.sortedWith(preferHigher)
        }
    }

    private fun isBotDetectionReason(reason: String): Boolean {
        val lower = reason.lowercase(Locale.US)
        return "bot" in lower ||
            "unusual traffic" in lower ||
            "automated" in lower ||
            ("confirm" in lower && "not a" in lower) ||
            "not a robot" in lower
    }

    /**
     * ArchiveTune `repairAuthStateAfterBotDetection`: drop the poisoned BotGuard session so the
     * next request remints, and rotate visitorData. Returns the repaired auth state when it
     * actually changed.
     */
    private suspend fun repairPlaybackAuthAfterBotDetection(): PlaybackAuthState? {
        return try {
            com.unshoo.pixelmusic.utils.potoken.BotGuardTokenGenerator.invalidateAll()
            val refreshed = YouTube.visitorData().getOrNull()
            if (!refreshed.isNullOrBlank()) {
                YouTube.visitorData = refreshed
            }
            YouTube.currentPlaybackAuthState()
        } catch (_: Exception) {
            null
        }
    }

    private fun expiryFromStreamUrl(url: String): Long {
        val expireSeconds = url.substringAfter("expire=", "").substringBefore("&").toLongOrNull()
        val nowMs = System.currentTimeMillis()
        return if (expireSeconds != null) {
            expireSeconds * 1000L
        } else {
            nowMs + DEFAULT_STREAM_EXPIRE_SECONDS * 1000L
        }
    }


    /**
     * Normalises a raw MIME type string from the YouTube player response into a simple
     * ExoPlayer-compatible MIME type.
     *
     * Examples:
     *   "audio/webm; codecs=\"opus\""  →  "audio/opus"
     *   "audio/mp4; codecs=\"mp4a.40.2\""  →  "audio/mp4"
     *   "audio/webm; codecs=\"vorbis\""  →  "audio/webm"
     */
    private fun normalizeMimeType(rawMimeType: String): String {
        val lower = rawMimeType.lowercase(Locale.US)
        return when {
            lower.contains("opus") -> "audio/opus"
            lower.contains("mp4a") || lower.contains("mp4") || lower.contains("m4a") -> "audio/mp4"
            lower.contains("vorbis") -> "audio/ogg"
            lower.contains("webm") -> "audio/webm"
            else -> rawMimeType.substringBefore(";").trim()
        }
    }

    fun isSaavnUrl(url: String): Boolean =
        url.contains("saavncdn.com", ignoreCase = true) ||
        url.contains("jiosaavn.com", ignoreCase = true) ||
        url.contains("saavn", ignoreCase = true)

    private fun isUrlAllowed(url: String, isSaavnEnabled: Boolean): Boolean =
        isSaavnEnabled || !isSaavnUrl(url)

    private suspend fun isYoutubeUrlValid(url: String): Boolean = withContext(Dispatchers.IO) {
        // HOT PATH: never hit the network here. Cache revalidation must stay O(1).
        // Network probes belong in validateStatus during first resolve only.
        if (url.isBlank()) return@withContext false
        // Lossless-source URIs (Tidal/Qobuz CDN links, deezer://, tidal-dash://, flattened Apple
        // files) carry their own freshness window tracked by the resolver — never fall through to
        // the googlevideo `expire=` / host heuristics below, which would reject them.
        if (LosslessStreamResolver.isLosslessUri(url)) {
            return@withContext LosslessStreamResolver.isFreshUri(url)
        }
        if (!url.startsWith("http")) {
            // Local file path
            return@withContext java.io.File(url).exists()
        }
        val expireParam = url.substringAfter("expire=", "").substringBefore("&")
        if (expireParam.isNotEmpty()) {
            val expireTimeSecs = expireParam.toLongOrNull()
            if (expireTimeSecs != null) {
                val currentTimeSecs = System.currentTimeMillis() / 1000
                // Require at least 900s (15m) of remaining life matching DualPlayerEngine & StreamChoice
                return@withContext expireTimeSecs > currentTimeSecs + 900
            }
        }
        if (isSaavnUrl(url)) {
            return@withContext LosslessStreamResolver.isFreshUri(url)
        }
        // No expire param (rare): treat as valid and let ExoPlayer / error recovery handle it.
        // Doing a HEAD/range probe here was a major low-connectivity stall source.
        return@withContext url.contains("googlevideo.com", ignoreCase = true) ||
            url.contains("youtube.com", ignoreCase = true) ||
            url.contains("ggpht.com", ignoreCase = true)
    }

    fun findObjectsWithKey(element: JsonElement, key: String, result: MutableList<JsonObject>) {
        when (element) {
            is JsonObject -> {
                if (element.containsKey(key)) {
                    element[key]?.jsonObject?.let { result.add(it) }
                }
                for (value in element.values) {
                    findObjectsWithKey(value, key, result)
                }
            }
            is JsonArray -> {
                for (value in element) {
                    findObjectsWithKey(value, key, result)
                }
            }
            else -> {}
        }
    }

    fun findContinuationToken(element: JsonElement): String? {
        when (element) {
            is JsonObject -> {
                if (element.containsKey("nextContinuationData")) {
                    return element["nextContinuationData"]?.jsonObject?.get("continuation")?.jsonPrimitive?.contentOrNull
                }
                if (element.containsKey("continuationEndpoint")) {
                    return element["continuationEndpoint"]?.jsonObject?.get("continuationCommand")?.jsonObject?.get("token")?.jsonPrimitive?.contentOrNull
                }
                for (value in element.values) {
                    val token = findContinuationToken(value)
                    if (token != null) return token
                }
            }
            is JsonArray -> {
                for (value in element) {
                    val token = findContinuationToken(value)
                    if (token != null) return token
                }
            }
            else -> {}
        }
        return null
    }

    fun extractAccountPlaylists(
        jsonString: String,
        settings: PixelMusicSettings
    ): List<PlaylistItem> {
        val root = Json.parseToJsonElement(jsonString)
        val items = mutableListOf<JsonObject>()
        findObjectsWithKey(root, "musicTwoRowItemRenderer", items)
        findObjectsWithKey(root, "musicResponsiveListItemRenderer", items)

        val playlistsList = mutableListOf<PlaylistItem>()
        for (item in items) {
            val title = item["title"]
                ?.jsonObject?.get("runs")
                ?.jsonArray?.getOrNull(0)
                ?.jsonObject?.get("text")
                ?.jsonPrimitive?.contentOrNull ?: continue

            val browseId = item["navigationEndpoint"]
                ?.jsonObject?.get("browseEndpoint")
                ?.jsonObject?.get("browseId")
                ?.jsonPrimitive?.contentOrNull ?: continue

            if (browseId == "SE") continue

            val thumbnailUrl = item["thumbnailRenderer"]?.let { getBestThumbnailUrl(it) }
                ?: item["thumbnail"]?.let { getBestThumbnailUrl(it) }

            playlistsList.add(PlaylistItem(id = browseId, title = title, thumbnailUrl = thumbnailUrl))
        }

        val continuationToken = findContinuationToken(root)
        if (continuationToken != null) {
            try {
                val nextJson = YoutubeRequestHelper.requestContinuation(continuationToken, settings)
                playlistsList.addAll(extractAccountPlaylists(nextJson, settings))
            } catch (e: Exception) {
                PixelMusicHelper.printe("Error fetching playlists continuation: ${e.message}")
            }
        }

        return playlistsList.distinctBy { it.id }
    }

    fun extractAccountAlbums(
        jsonString: String,
        settings: PixelMusicSettings
    ): List<AlbumItem> {
        val root = Json.parseToJsonElement(jsonString)
        val items = mutableListOf<JsonObject>()
        findObjectsWithKey(root, "musicTwoRowItemRenderer", items)
        findObjectsWithKey(root, "musicResponsiveListItemRenderer", items)

        val albumsList = mutableListOf<AlbumItem>()
        for (item in items) {
            val title = item["title"]
                ?.jsonObject?.get("runs")
                ?.jsonArray?.getOrNull(0)
                ?.jsonObject?.get("text")
                ?.jsonPrimitive?.contentOrNull ?: continue

            val browseId = item["navigationEndpoint"]
                ?.jsonObject?.get("browseEndpoint")
                ?.jsonObject?.get("browseId")
                ?.jsonPrimitive?.contentOrNull ?: continue

            val thumbnailUrl = item["thumbnailRenderer"]?.let { getBestThumbnailUrl(it) }
                ?: item["thumbnail"]?.let { getBestThumbnailUrl(it) }

            val subtitleRuns = item["subtitle"]?.jsonObject?.get("runs")?.jsonArray
            val artist = if (subtitleRuns != null) {
                val filterWords = setOf("album", "ep", "single", "playlist", "artist", "•", "·", " ")
                subtitleRuns.mapNotNull { 
                    it.jsonObject["text"]?.jsonPrimitive?.contentOrNull
                }.firstOrNull { runText ->
                    runText.trim().lowercase() !in filterWords && runText.trim().isNotEmpty()
                }
            } else null

            albumsList.add(AlbumItem(id = browseId, title = title, artist = artist, thumbnailUrl = thumbnailUrl))
        }

        val continuationToken = findContinuationToken(root)
        if (continuationToken != null) {
            try {
                val nextJson = YoutubeRequestHelper.requestContinuation(continuationToken, settings)
                albumsList.addAll(extractAccountAlbums(nextJson, settings))
            } catch (e: Exception) {
                PixelMusicHelper.printe("Error fetching albums continuation: ${e.message}")
            }
        }

        return albumsList.distinctBy { it.id }
    }

    fun extractAccountArtists(
        jsonString: String,
        settings: PixelMusicSettings
    ): List<ArtistItem> {
        val root = Json.parseToJsonElement(jsonString)
        val items = mutableListOf<JsonObject>()
        findObjectsWithKey(root, "musicTwoRowItemRenderer", items)
        findObjectsWithKey(root, "musicResponsiveListItemRenderer", items)

        val artistsList = mutableListOf<ArtistItem>()
        for (item in items) {
            val title = item["title"]
                ?.jsonObject?.get("runs")
                ?.jsonArray?.getOrNull(0)
                ?.jsonObject?.get("text")
                ?.jsonPrimitive?.contentOrNull ?: continue

            val browseId = item["navigationEndpoint"]
                ?.jsonObject?.get("browseEndpoint")
                ?.jsonObject?.get("browseId")
                ?.jsonPrimitive?.contentOrNull ?: continue

            val thumbnailUrl = item["thumbnailRenderer"]?.let { getBestThumbnailUrl(it) }
                ?: item["thumbnail"]?.let { getBestThumbnailUrl(it) }

            artistsList.add(ArtistItem(id = browseId, name = title, thumbnailUrl = thumbnailUrl))
        }

        val continuationToken = findContinuationToken(root)
        if (continuationToken != null) {
            try {
                val nextJson = YoutubeRequestHelper.requestContinuation(continuationToken, settings)
                artistsList.addAll(extractAccountArtists(nextJson, settings))
            } catch (e: Exception) {
                PixelMusicHelper.printe("Error fetching artists continuation: ${e.message}")
            }
        }

        return artistsList.distinctBy { it.id }
    }
}

enum class SongInfoType(val index: Int) {
    TITLE(0),
    ARTIST(1),
}

@Serializable
data class PlaylistItem(
    val id: String,
    val title: String,
    val thumbnailUrl: String?
)

@Serializable
data class AlbumItem(
    val id: String,
    val title: String,
    val artist: String?,
    val thumbnailUrl: String?
)

@Serializable
data class ArtistItem(
    val id: String,
    val name: String,
    val thumbnailUrl: String?
)

@EntryPoint
@InstallIn(SingletonComponent::class)
interface YoutubeHelperEntryPoint {
    fun connectivityStateHolder(): ConnectivityStateHolder
    fun userPreferencesRepository(): UserPreferencesRepository
}
