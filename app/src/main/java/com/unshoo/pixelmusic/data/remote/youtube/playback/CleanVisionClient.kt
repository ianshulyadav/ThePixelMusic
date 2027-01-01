package com.unshoo.pixelmusic.data.remote.youtube.playback

import com.unshoo.pixelmusic.data.remote.youtube.PixelMusicHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URLDecoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

/**
 * Isolated anonymous VISIONOS 1.02 player client modeled on BitChord's CleanVisionClient.
 *
 * Posts directly to `www.youtube.com/youtubei/v1/player` with NO cookies, NO BotGuard,
 * and a freshly minted (URL-decoded) anonymous `X-Goog-Visitor-Id`. Returns plain audio URLs
 * with matching User-Agent/Origin/Referer headers so googlevideo serves all byte ranges
 * without stalling or returning HTTP 403/400.
 */
internal class CleanVisionClient(
    private val clientProvider: () -> OkHttpClient,
    private val nowMs: () -> Long = System::currentTimeMillis,
) {
    private class Visitor(val id: String, val mintedAtMs: Long)

    private val visitorLock = Mutex()
    private val nextKey = AtomicReference<WarmTrack?>(null)
    private val visitor = AtomicReference<Visitor?>(null)
    private val botCheckedUntilMs = AtomicLong(0L)
    private val lastNetworkKey = AtomicReference(YouTubeAddressFamily.UNKNOWN_NETWORK)
    private val mintedUrls = ConcurrentHashMap<String, String>()
    private val excludedVideos = ConcurrentHashMap<String, Long>()
    private val json = Json { ignoreUnknownKeys = true }

    @Volatile private var cachedHttpBase: OkHttpClient? = null
    @Volatile private var cachedHttp: OkHttpClient? = null

    init {
        YouTubeAddressFamily.addConnectionInvalidationListener {
            forgetVisitor()
        }
    }

    private fun httpClient(): OkHttpClient {
        val base = clientProvider()
        val existing = cachedHttp
        if (existing != null && cachedHttpBase === base) return existing
        val built = base.newBuilder()
            .dns(YouTubeAddressFamily.wrapDns(base.dns))
            .addInterceptor(YouTubeAddressFamily.connectGuard)
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .callTimeout(9, TimeUnit.SECONDS)
            .build()
        cachedHttpBase = base
        cachedHttp = built
        return built
    }

    fun isBotChecked(): Boolean {
        refreshNetworkStateIfChanged()
        val until = botCheckedUntilMs.get()
        if (until == 0L) return false
        if (nowMs() < until) return true
        botCheckedUntilMs.compareAndSet(until, 0L)
        return false
    }

    fun isExcluded(videoId: String): Boolean {
        val until = excludedVideos[videoId] ?: return false
        if (nowMs() < until) return true
        excludedVideos.remove(videoId, until)
        return false
    }

    fun invalidateWarmTrack(videoId: String? = null) {
        val current = nextKey.get() ?: return
        if (videoId == null || current.id == videoId) nextKey.compareAndSet(current, null)
    }

    fun forgetVisitor() {
        visitor.set(null)
        invalidateWarmTrack()
    }

    fun onNetworkChanged() {
        botCheckedUntilMs.set(0L)
        forgetVisitor()
        excludedVideos.clear()
    }

    fun clear() {
        onNetworkChanged()
        mintedUrls.clear()
    }

    /**
     * Excludes CleanVisionClient for the track that [url] belonged to when googlevideo refuses it.
     *
     * @return the videoId if CleanVisionClient minted [url], or null otherwise.
     */
    fun onRefused(url: String): String? {
        val videoId = mintedUrls.remove(url) ?: return null
        excludedVideos[videoId] = nowMs() + VIDEO_EXCLUSION_TTL_MS
        forgetVisitor()
        return videoId
    }

    private fun refreshNetworkStateIfChanged() {
        val currentKey = YouTubeAddressFamily.networkKey()
        val previous = lastNetworkKey.get()
        if (previous != currentKey && lastNetworkKey.compareAndSet(previous, currentKey)) {
            if (previous != YouTubeAddressFamily.UNKNOWN_NETWORK) {
                botCheckedUntilMs.set(0L)
                forgetVisitor()
            }
        }
    }

    suspend fun prewarmVisitor() = withContext(Dispatchers.IO) {
        if (!isBotChecked()) resolveVisitorId(background = true)
        Unit
    }

    // Only one metadata result. Never occupy the foreground resolver lock or open the media URL.
    suspend fun warmNext(videoId: String, low: Boolean, cap: Int) {
        if (isBotChecked() || isExcluded(videoId)) return
        val current = nextKey.get()
        if (current?.matches(videoId, low, cap, nowMs()) == true) return
        val slot = WarmTrack(videoId, low, cap, nowMs())
        if (!nextKey.compareAndSet(current, slot)) return
        try {
            val audio = resolve(videoId, low, cap, background = true) ?: return
            currentCoroutineContext().ensureActive()
            if (audio.usable(nowMs(), cap)) slot.audio = audio
        } finally {
            if (slot.audio == null) nextKey.compareAndSet(slot, null)
        }
    }

    suspend fun resolve(
        videoId: String,
        lowQuality: Boolean,
        maxBitrateKbps: Int,
        background: Boolean = false,
    ): PlaybackAudio? = withContext(Dispatchers.IO) {
        if (videoId.isBlank() || isExcluded(videoId) || isBotChecked()) return@withContext null
        if (!background) {
            nextKey.get()?.takeIf { it.matches(videoId, lowQuality, maxBitrateKbps, nowMs()) }
                ?.audio?.takeIf { it.usable(nowMs(), maxBitrateKbps) }?.let { return@withContext it }
        }
        try {
            val currentVisitor = resolveVisitorId(background) ?: return@withContext null
            val bodyJson = buildJsonObject {
                put("videoId", videoId)
                putJsonObject("context") {
                    putJsonObject("client") {
                        put("clientName", CLIENT_NAME)
                        put("clientVersion", CLIENT_VERSION)
                        put("osName", OS_NAME)
                        put("osVersion", OS_VERSION)
                        put("deviceMake", DEVICE_MAKE)
                        put("deviceModel", DEVICE_MODEL)
                        put("hl", "en")
                        put("gl", "US")
                    }
                }
                put("contentCheckOk", true)
                put("racyCheckOk", true)
            }.toString()

            val request = Request.Builder()
                .url(PLAYER_URL)
                .post(bodyJson.toRequestBody(JSON_MEDIA_TYPE))
                .header("User-Agent", USER_AGENT)
                .header("X-YouTube-Client-Name", CLIENT_ID)
                .header("X-YouTube-Client-Version", CLIENT_VERSION)
                .header("X-Goog-Visitor-Id", currentVisitor)
                .header("Origin", ORIGIN)
                .header("Referer", REFERER)
                .build()

            currentCoroutineContext().ensureActive()
            val call = httpClient().newCall(request)
            if (background) call.timeout().timeout(3, TimeUnit.SECONDS)
            val responseBody = call.execute().use { resp ->
                if (!resp.isSuccessful) {
                    PixelMusicHelper.printd("$videoId : CleanVision HTTP ${resp.code}")
                    if (!background) forgetVisitor()
                    return@withContext null
                }
                resp.body?.string()
            } ?: return@withContext null

            val root = json.parseToJsonElement(responseBody) as? JsonObject ?: return@withContext null
            val playability = root["playabilityStatus"] as? JsonObject
            val status = (playability?.get("status") as? JsonPrimitive)?.contentOrNull
            if (status != "OK") {
                val reason = (playability?.get("reason") as? JsonPrimitive)?.contentOrNull.orEmpty()
                if (background) return@withContext null
                forgetVisitor()
                if (reason.contains("not a bot", ignoreCase = true) ||
                    reason.contains("automated", ignoreCase = true)
                ) {
                    botCheckedUntilMs.set(nowMs() + BOT_CHECK_BACKOFF_MS)
                }
                PixelMusicHelper.printd("$videoId : CleanVision declined status=$status reason=$reason")
                return@withContext null
            }

            val videoDetails = root["videoDetails"] as? JsonObject
            val isLive = (videoDetails?.get("isLive") as? JsonPrimitive)?.contentOrNull == "true"
            val isLiveContent = (videoDetails?.get("isLiveContent") as? JsonPrimitive)?.contentOrNull == "true"
            val lengthSeconds = (videoDetails?.get("lengthSeconds") as? JsonPrimitive)?.longOrNull ?: 0L
            if (isLive || (isLiveContent && lengthSeconds == 0L)) {
                return@withContext null
            }

            val adaptive = (root["streamingData"] as? JsonObject)?.get("adaptiveFormats") as? JsonArray
                ?: return@withContext null
            val picked = pickAudioFormat(adaptive, lowQuality, maxBitrateKbps)
                ?: return@withContext null

            val playbackTracking = root["playbackTracking"] as? JsonObject
            val playbackUrl = ((playbackTracking?.get("videostatsPlaybackUrl") as? JsonObject)
                ?.get("baseUrl") as? JsonPrimitive)?.contentOrNull
            val watchtimeUrl = ((playbackTracking?.get("videostatsWatchtimeUrl") as? JsonObject)
                ?.get("baseUrl") as? JsonPrimitive)?.contentOrNull
            val expirySeconds = picked.url.substringAfter("expire=", "").substringBefore('&').toLongOrNull()

            if (mintedUrls.size >= MAX_MINTED_URLS) mintedUrls.clear()
            mintedUrls[picked.url] = videoId
            PixelMusicHelper.printd("$videoId : CleanVision resolved itag=${picked.itag} mime=${picked.mimeType} br=${picked.bitrate}")

            PlaybackAudio(
                url = picked.url,
                mimeType = picked.mimeType,
                bitrate = picked.bitrate,
                headers = MEDIA_HEADERS,
                expiresAtMs = expirySeconds?.times(1000L),
                playbackUrl = playbackUrl,
                watchtimeUrl = watchtimeUrl,
            )
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            if (!background) forgetVisitor()
            PixelMusicHelper.printd("$videoId : CleanVision error ${error.javaClass.simpleName}: ${error.message}")
            null
        }
    }

    private suspend fun resolveVisitorId(background: Boolean): String? = visitorLock.withLock {
        fetchVisitorId(background)
    }

    private fun fetchVisitorId(background: Boolean): String? {
        val now = nowMs()
        visitor.get()?.takeIf { now - it.mintedAtMs < VISITOR_TTL_MS }?.let { return it.id }
        val request = Request.Builder()
            .url(SW_JS_DATA_URL)
            .get()
            .header("User-Agent", USER_AGENT)
            .build()
        val body = runCatching {
            val call = httpClient().newCall(request)
            if (background) call.timeout().timeout(1500, TimeUnit.MILLISECONDS)
            call.execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                resp.body?.string()
            }
        }.getOrNull() ?: return null
        val jsonText = if (body.startsWith(")]}'")) body.substring(5) else body
        val parsed = runCatching {
            json.parseToJsonElement(jsonText)
                .jsonArray[0]
                .jsonArray[2]
                .jsonArray
                .firstNotNullOfOrNull { item ->
                    (item as? JsonPrimitive)?.contentOrNull?.takeIf { VISITOR_REGEX.containsMatchIn(it) }
                }
        }.getOrNull() ?: return null
        val decoded = decodeVisitorData(parsed)
        if (decoded.isBlank()) return null
        visitor.set(Visitor(decoded, now))
        return decoded
    }

    private data class Candidate(
        val itag: Int?,
        val url: String,
        val mimeType: String,
        val bitrate: Int,
    )

    private fun pickAudioFormat(
        adaptive: JsonArray,
        lowQuality: Boolean,
        maxBitrateKbps: Int,
    ): Candidate? {
        val candidates = adaptive.mapNotNull { element ->
            val obj = element as? JsonObject ?: return@mapNotNull null
            val url = (obj["url"] as? JsonPrimitive)?.contentOrNull?.takeIf {
                it.startsWith("https://") && it.contains(".googlevideo.com/")
            } ?: return@mapNotNull null
            val mime = (obj["mimeType"] as? JsonPrimitive)?.contentOrNull.orEmpty()
            if (!mime.startsWith("audio/", ignoreCase = true)) return@mapNotNull null
            if (mime.contains("mp3", ignoreCase = true) ||
                mime.contains("mpeg", ignoreCase = true) ||
                mime.contains("mpga", ignoreCase = true)
            ) return@mapNotNull null
            val bitrate = (obj["bitrate"] as? JsonPrimitive)?.intOrNull ?: 0
            val itag = (obj["itag"] as? JsonPrimitive)?.intOrNull
            Candidate(itag, url, mime, bitrate)
        }
        if (candidates.isEmpty()) return null

        fun codecRank(mimeType: String): Int = when {
            mimeType.contains("opus", ignoreCase = true) -> 3
            mimeType.contains("mp4a", ignoreCase = true) ||
                mimeType.contains("mp4", ignoreCase = true) ||
                mimeType.contains("aac", ignoreCase = true) -> 2
            else -> 1
        }

        val preferHigher = compareByDescending<Candidate> { codecRank(it.mimeType) }
            .thenByDescending { it.bitrate }
        val preferLower = compareBy<Candidate> { it.bitrate }
            .thenByDescending { codecRank(it.mimeType) }

        return when {
            lowQuality -> candidates.sortedWith(preferLower).firstOrNull()
            maxBitrateKbps > 0 -> {
                val bpsCeiling = maxBitrateKbps * 1050
                val withinCeiling = candidates.filter { it.bitrate in 1..bpsCeiling }
                (if (withinCeiling.isNotEmpty()) withinCeiling.sortedWith(preferHigher)
                else candidates.sortedWith(preferLower)).firstOrNull()
            }
            else -> candidates.sortedWith(preferHigher).firstOrNull()
        }
    }

    internal companion object {
        const val CLIENT_NAME = "VISIONOS"
        const val CLIENT_ID = "101"
        const val CLIENT_VERSION = "1.02"
        const val OS_NAME = "visionOS"
        const val OS_VERSION = "26.5.23O471"
        const val DEVICE_MAKE = "Apple"
        const val DEVICE_MODEL = "RealityDevice17,1"
        const val USER_AGENT =
            "Mozilla/5.0 (Macintosh; Intel Mac OS X 15_7_3) AppleWebKit/605.1.15 " +
                "(KHTML, like Gecko) Version/26.0 Safari/605.1.15"
        const val ORIGIN = "https://www.youtube.com"
        const val REFERER = "$ORIGIN/"
        private const val PLAYER_URL = "https://www.youtube.com/youtubei/v1/player?prettyPrint=false"
        private const val SW_JS_DATA_URL = "https://music.youtube.com/sw.js_data"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private val VISITOR_REGEX = Regex("^Cgt[A-Za-z0-9_\\-%]+")
        private val MEDIA_HEADERS = mapOf(
            "User-Agent" to USER_AGENT,
            "Origin" to ORIGIN,
            "Referer" to REFERER,
        )
        private const val VISITOR_TTL_MS = 6L * 60L * 60L * 1000L
        private const val BOT_CHECK_BACKOFF_MS = 2L * 60L * 1000L
        private const val VIDEO_EXCLUSION_TTL_MS = 60L * 1000L
        private const val MAX_MINTED_URLS = 128

        fun decodeVisitorData(raw: String): String =
            if ('%' in raw) runCatching { URLDecoder.decode(raw, "UTF-8") }.getOrDefault(raw) else raw
    }
}

internal class WarmTrack(val id: String, private val low: Boolean, private val cap: Int, private val created: Long) {
    @Volatile var audio: PlaybackAudio? = null

    fun matches(videoId: String, lowQuality: Boolean, maxKbps: Int, now: Long): Boolean =
        id == videoId && low == lowQuality && cap == maxKbps && now - created in 0L until 600_000L
}
