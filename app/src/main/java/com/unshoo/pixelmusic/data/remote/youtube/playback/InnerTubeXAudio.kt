package com.unshoo.pixelmusic.data.remote.youtube.playback

import com.metrolist.innertubex.InnerTube
import com.metrolist.innertubex.InnerTubeLogger
import com.metrolist.innertubex.cipher.PlayerConfigRepository
import com.metrolist.innertubex.cipher.RemotePlayerConfigStore
import com.metrolist.innertubex.cipher.YouTubeCipherService
import com.metrolist.innertubex.extraction.AudioQuality
import com.metrolist.innertubex.extraction.ContentHints
import com.metrolist.innertubex.extraction.ExtractedStream
import com.metrolist.innertubex.extraction.InnerTubeExtractor
import com.metrolist.innertubex.extraction.PoTokenResult
import com.metrolist.innertubex.extraction.TokenProvider
import com.metrolist.innertubex.extraction.TokenProviderCapabilities
import com.metrolist.innertubex.extraction.YtConfigParserImpl
import com.metrolist.innertubex.extraction.generateClientPlaybackNonce
import com.metrolist.innertubex.extraction.strategy.ClientFailureKind
import com.metrolist.innertubex.extraction.strategy.ClientHealthMonitor
import com.metrolist.innertubex.extraction.strategy.ClientHealthScope
import com.metrolist.innertubex.extraction.strategy.ContentAwareFallbackStrategy
import com.metrolist.innertubex.extraction.strategy.PoTokenProviderKind
import com.metrolist.innertubex.models.YouTubeLocale
import com.unshoo.pixelmusic.data.remote.youtube.PixelMusicHelper
import com.unshoo.pixelmusic.utils.potoken.BotGuardTokenGenerator
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import okhttp3.ConnectionPool
import okhttp3.Credentials
import okhttp3.Dns
import unshoo.ianshulyadav.pixelmusic.innertube.PlaybackAuthState
import java.io.File
import java.net.Proxy
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Process-scoped InnerTubeX v0.14.0 resolver with two isolated pipelines:
 * - Anonymous fast extractor (no cookies, no BotGuard) for guest/Auto/fallback playback.
 * - Session-isolated authenticated extractor (`withPremium(true)`, `AudioQuality.HIGH`, BotGuard
 *   PoTokens) for signed-in High/Auto YouTube Music Premium resolution.
 *
 * Optimizations:
 * - Shared [SharedClientHealthMonitor] learns unhealthy clients across both pipelines.
 * - Optional persistent player config + player bootstrap cache reduces cold-start setup work
 *   across launches (installed off the startup path via [configurePersistence]).
 * - Per-URL profile attribution lets HTTP 403/404/410 refusals exclude only the offending client
 *   profile for that track and trigger cipher-config refresh instead of banning InnerTubeX entirely.
 * - Explicit `VISIONOS_0_1` retry when automatic selection returns nothing or an unusable stream.
 * - Shared [YouTubeAddressFamily] DNS pinning prevents dual-stack `/player` vs `googlevideo` 403s.
 */
internal class InnerTubeXAudio(
    private val http: HttpClient,
    private val premiumHttpFactory: () -> HttpClient = { http },
) {
    constructor(
        dns: Dns,
        proxy: Proxy? = null,
        proxyUsername: String? = null,
        proxyPassword: String? = null,
    ) : this(
        http = audioHttpClient(dns, connectMs = 2_000, timeoutMs = 3_500, proxy, proxyUsername, proxyPassword),
        premiumHttpFactory = {
            audioHttpClient(dns, connectMs = 2_500, timeoutMs = 4_500, proxy, proxyUsername, proxyPassword)
        },
    )

    private val backgroundScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val healthMonitor = SharedClientHealthMonitor()

    private val directAudio = ContentHints(wantVideo = false).withStreamCapabilities(
        allowHls = false, allowSabr = false, allowBoundedRange = true,
    )

    private val premiumAudio = ContentHints(wantVideo = false)
        .withPremium(true)
        .withStreamCapabilities(
            allowHls = false, allowSabr = false, allowBoundedRange = true,
        )

    @Volatile private var playerConfigRepository: PlayerConfigRepository = PlayerConfigRepository.disabled()
    @Volatile private var bootstrapCacheFile: File? = null

    private val delegatingConfigRepo = object : PlayerConfigRepository {
        override val enabled: Boolean get() = playerConfigRepository.enabled
        override val sourceUrl: String get() = playerConfigRepository.sourceUrl
        override val defaultSourceUrl: String get() = playerConfigRepository.defaultSourceUrl
        override var cachedJson: String
            get() = playerConfigRepository.cachedJson
            set(value) { playerConfigRepository.cachedJson = value }
        override var cachedAtMs: Long
            get() = playerConfigRepository.cachedAtMs
            set(value) { playerConfigRepository.cachedAtMs = value }
        override var cachedSourceUrl: String
            get() = playerConfigRepository.cachedSourceUrl
            set(value) { playerConfigRepository.cachedSourceUrl = value }
        override var cachedEtag: String
            get() = playerConfigRepository.cachedEtag
            set(value) { playerConfigRepository.cachedEtag = value }
    }

    private val anonClient = InnerTube(httpClient = http)
    private val anonConfig = RemotePlayerConfigStore(http, delegatingConfigRepo)
    private val anonCipher = YouTubeCipherService(http, anonConfig)
    private val anonExtractor = InnerTubeExtractor(
        YtConfigParserImpl(http, anonClient, anonConfig, cipherService = anonCipher),
        anonCipher,
        anonClient,
        ContentAwareFallbackStrategy(),
        null,
        healthMonitor,
        InnerTubeLogger.NONE,
    )

    private val premiumLock = Any()
    @Volatile private var premiumSession: PremiumSession? = null

    private class MintedProfile(
        val videoId: String,
        val profileId: String,
    )

    private val mintedProfiles = ConcurrentHashMap<String, MintedProfile>()
    private val excludedByVideo = ConcurrentHashMap<String, ConcurrentHashMap<String, Long>>()

    private class PremiumSession(
        val auth: PlaybackAuthState,
        val client: InnerTube,
        val http: HttpClient,
        val cipher: YouTubeCipherService,
        val extractor: InnerTubeExtractor,
        val ownsHttp: Boolean,
    )

    /**
     * Enables disk persistence for remote player configs and InnerTubeX's player bootstrap cache.
     * Safe to call off the main thread after startup; never blocks cold launch.
     */
    fun configurePersistence(filesDir: File, configStore: PlayerConfigRepository) {
        val dir = File(filesDir, "innertubex_players").apply { mkdirs() }
        bootstrapCacheFile = File(dir, "bootstrap.json")
        playerConfigRepository = configStore
        backgroundScope.launch {
            runCatching {
                anonExtractor.setPlayerBootstrapCache(::readPlayerBootstrap, ::writePlayerBootstrap)
            }
            val currentPremium = premiumSession
            if (currentPremium != null) {
                runCatching {
                    currentPremium.extractor.setPlayerBootstrapCache(::readPlayerBootstrap, ::writePlayerBootstrap)
                }
            }
        }
    }

    /** Prewarms InnerTubeX config/bootstrap state in the background before the first cold tap. */
    suspend fun prewarm(visitorData: String?, gl: String, hl: String) {
        runCatching {
            if (!visitorData.isNullOrBlank()) anonClient.visitorData = visitorData
            anonClient.locale = YouTubeLocale(gl = gl, hl = hl)
            anonExtractor.prewarm()
        }
    }

    private suspend fun readPlayerBootstrap(): String? =
        bootstrapCacheFile?.takeIf { it.isFile }?.runCatching { readText() }?.getOrNull()

    private suspend fun writePlayerBootstrap(value: String) {
        val target = bootstrapCacheFile ?: return
        val tmp = File(target.parentFile, "${target.name}.tmp")
        runCatching {
            tmp.writeText(value)
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
        }.onFailure {
            tmp.delete()
        }
    }

    private fun getOrCreatePremiumExtractor(auth: PlaybackAuthState, gl: String, hl: String): InnerTubeExtractor {
        synchronized(premiumLock) {
            val current = premiumSession
            if (current != null && current.auth.sameAccountAs(auth)) {
                if (auth.visitorData != null && auth.visitorData != current.client.visitorData) {
                    current.client.replaceSession(
                        auth.cookie,
                        auth.visitorData,
                        auth.dataSyncId,
                        "0",
                        true,
                        null,
                    )
                }
                current.client.locale = YouTubeLocale(gl = gl, hl = hl)
                return current.extractor
            }
            val sessionHttp = premiumHttpFactory()
            val ownsHttp = sessionHttp !== http
            val client = InnerTube(httpClient = sessionHttp)
            client.locale = YouTubeLocale(gl = gl, hl = hl)
            client.replaceSession(
                auth.cookie,
                auth.visitorData,
                auth.dataSyncId,
                "0",
                true,
                null,
            )
            val config = RemotePlayerConfigStore(sessionHttp, delegatingConfigRepo)
            val service = YouTubeCipherService(sessionHttp, config)
            val tokenProvider = BotGuardPoTokenProvider(auth)
            val newExtractor = InnerTubeExtractor(
                YtConfigParserImpl(sessionHttp, client, config, cipherService = service),
                service,
                client,
                ContentAwareFallbackStrategy(),
                tokenProvider,
                healthMonitor,
                InnerTubeLogger.NONE,
            )
            if (bootstrapCacheFile != null) {
                backgroundScope.launch {
                    runCatching {
                        newExtractor.setPlayerBootstrapCache(::readPlayerBootstrap, ::writePlayerBootstrap)
                    }
                }
            }
            premiumSession = PremiumSession(auth, client, sessionHttp, service, newExtractor, ownsHttp)
            if (current != null && current.ownsHttp) {
                runCatching { current.http.close() }
            }
            return newExtractor
        }
    }

    fun clearPremiumSession() {
        val old = synchronized(premiumLock) {
            premiumSession.also { premiumSession = null }
        }
        if (old != null && old.ownsHttp) {
            runCatching { old.http.close() }
        }
    }

    fun clearAllSessions() {
        clearPremiumSession()
        mintedProfiles.clear()
        excludedByVideo.clear()
        healthMonitor.clear()
    }

    fun close() {
        clearAllSessions()
        runCatching { http.close() }
    }

    /**
     * Records that googlevideo refused [url] (e.g. HTTP 403/404/410). Excludes only the InnerTubeX
     * profile that minted it for that track and schedules a cipher refresh in the background.
     *
     * @return the videoId if InnerTubeX minted [url], or null otherwise.
     */
    fun onRefused(url: String): String? {
        val minted = mintedProfiles.remove(url) ?: return null
        excludeProfile(minted.videoId, minted.profileId)
        backgroundScope.launch {
            runCatching { anonCipher.refreshAfterStreamRejection() }
            premiumSession?.let { session ->
                runCatching { session.cipher.refreshAfterStreamRejection() }
            }
        }
        return minted.videoId
    }

    fun isInnerTubeXUrl(url: String): Boolean = mintedProfiles.containsKey(url)

    fun excludeProfile(videoId: String, profileId: String) {
        if (videoId.isBlank() || profileId.isBlank()) return
        excludedByVideo.getOrPut(videoId) { ConcurrentHashMap() }[profileId] =
            System.currentTimeMillis() + PROFILE_EXCLUSION_TTL_MS
        if (excludedByVideo.size > MAX_TRACKED_VIDEOS) {
            val now = System.currentTimeMillis()
            excludedByVideo.entries.removeIf { (_, map) ->
                map.entries.removeIf { it.value <= now }
                map.isEmpty()
            }
        }
    }

    private fun excludedProfilesFor(videoId: String): Set<String> {
        val entries = excludedByVideo[videoId] ?: return emptySet()
        val now = System.currentTimeMillis()
        entries.entries.removeIf { it.value <= now }
        if (entries.isEmpty()) {
            excludedByVideo.remove(videoId, entries)
            return emptySet()
        }
        return entries.keys.toSet()
    }

    suspend fun resolve(
        videoId: String,
        lowQuality: Boolean,
        ceilingKbps: Int,
        visitorData: String? = null,
        gl: String = "US",
        hl: String = "en",
    ): PlaybackAudio? {
        if (!visitorData.isNullOrBlank() && anonClient.visitorData != visitorData) {
            anonClient.visitorData = visitorData
        }
        anonClient.locale = YouTubeLocale(gl = gl, hl = hl)
        val quality = when {
            lowQuality -> AudioQuality.LOW
            ceilingKbps in 1..128 -> AudioQuality.AUTO
            else -> AudioQuality.HIGH
        }
        val excluded = excludedProfilesFor(videoId)
        val primary = tryExtract(anonExtractor, videoId, quality, directAudio, excluded)
        val now = System.currentTimeMillis()
        if (primary != null && primary.usable(now, ceilingKbps)) {
            return primary
        }
        if (primary != null && primary.usable(now, ceilingKbps = 0)) {
            // Valid stream, just exceeds the bitrate cap — do not exclude its profile or retry VisionOS.
            return primary
        }
        if (excluded.none { it.startsWith(VISIONOS_CLIENT_ID) }) {
            val visionOverride = directAudio.copy(playbackClientOverrideId = VISIONOS_CLIENT_ID)
            return tryExtract(anonExtractor, videoId, quality, visionOverride, excluded)
        }
        return null
    }

    suspend fun resolvePremium(
        videoId: String,
        auth: PlaybackAuthState,
        gl: String = "US",
        hl: String = "en",
    ): PlaybackAudio? {
        if (!auth.hasLoginCookie) return null
        val authExtractor = getOrCreatePremiumExtractor(auth, gl, hl)
        val excluded = excludedProfilesFor(videoId)
        val audio = tryExtract(authExtractor, videoId, AudioQuality.HIGH, premiumAudio, excluded)
        if (audio != null) {
            val itag = audio.url.substringAfter("itag=", "").substringBefore('&').toIntOrNull()
            PixelMusicHelper.printd(
                "$videoId : InnerTubeX Premium resolved itag=$itag mime=${audio.mimeType} bitrate=${audio.bitrate}",
            )
        }
        return audio
    }

    private suspend fun tryExtract(
        target: InnerTubeExtractor,
        videoId: String,
        quality: AudioQuality,
        hints: ContentHints,
        excludedClients: Set<String>,
    ): PlaybackAudio? = try {
        extract(target, videoId, quality, hints, excludedClients)
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        null
    }

    private suspend fun extract(
        target: InnerTubeExtractor,
        videoId: String,
        quality: AudioQuality,
        hints: ContentHints,
        excludedClients: Set<String>,
    ): PlaybackAudio? {
        val stream = target.extract(
            videoId = videoId,
            hints = hints,
            excludedClients = excludedClients,
            audioQuality = quality,
            clientPlaybackNonce = generateClientPlaybackNonce(),
        ) ?: return null
        if (stream.videoId != videoId || stream.sabrBootstrap != null) return null
        recordMinted(stream)
        return PlaybackAudio(
            stream.audioUrl, stream.mimeType, stream.bitrate, stream.headers,
            stream.expiresAt?.toEpochMilliseconds(), stream.playbackTracking?.playbackUrl,
            stream.playbackTracking?.watchtimeUrl,
            if (stream.requireBoundedRange) stream.rangeChunkSizeBytes else null,
        )
    }

    private fun recordMinted(stream: ExtractedStream) {
        if (mintedProfiles.size >= MAX_MINTED_ENTRIES) {
            mintedProfiles.clear()
        }
        mintedProfiles[stream.audioUrl] = MintedProfile(stream.videoId, stream.profileId)
    }

    private companion object {
        const val VISIONOS_CLIENT_ID = "VISIONOS_0_1"
        const val PROFILE_EXCLUSION_TTL_MS = 10 * 60 * 1000L
        const val MAX_MINTED_ENTRIES = 128
        const val MAX_TRACKED_VIDEOS = 128
    }
}

/**
 * Shared client health tracker implementing InnerTubeX's public [ClientHealthMonitor] contract
 * so both anonymous and authenticated extractors deprioritize repeatedly failing client profiles.
 */
private class SharedClientHealthMonitor(
    private val nowMs: () -> Long = System::currentTimeMillis,
) : ClientHealthMonitor {
    private data class Key(val clientId: String, val scope: ClientHealthScope?)
    private data class Entry(
        val consecutiveFailures: Int,
        val lastFailureMs: Long,
        val cooldownUntilMs: Long,
    )

    private val entries = ConcurrentHashMap<Key, Entry>()

    override fun scoreAdjustment(clientId: String, scope: ClientHealthScope?): Int {
        val key = Key(clientId, scope)
        val entry = entries[key] ?: return 0
        val now = nowMs()
        if (entry.lastFailureMs + FAILURE_MEMORY_MS <= now && entry.cooldownUntilMs <= now) {
            entries.remove(key, entry)
            return 0
        }
        val penalty = entry.consecutiveFailures * FAILURE_PENALTY
        return -(penalty + if (entry.cooldownUntilMs > now) COOLDOWN_PENALTY else 0)
    }

    override fun recordSuccess(clientId: String, scope: ClientHealthScope?) {
        entries.remove(Key(clientId, scope))
    }

    override fun recordFailure(
        clientId: String,
        kind: ClientFailureKind,
        scope: ClientHealthScope?,
    ) {
        val now = nowMs()
        val key = Key(clientId, scope)
        entries.compute(key) { _, existing ->
            val freshExisting = existing?.takeIf {
                it.lastFailureMs + FAILURE_MEMORY_MS > now || it.cooldownUntilMs > now
            }
            val failures = ((freshExisting?.consecutiveFailures ?: 0) + 1)
                .coerceAtMost(MAX_CONSECUTIVE_FAILURES)
            val cooldownMs = when {
                kind == ClientFailureKind.MEDIA_FORBIDDEN -> FORBIDDEN_COOLDOWN_MS
                failures >= FAILURES_BEFORE_COOLDOWN -> DEFAULT_COOLDOWN_MS
                else -> 0L
            }
            val prevCooldown = freshExisting?.cooldownUntilMs ?: 0L
            val nextCooldown = if (cooldownMs > 0L) maxOf(prevCooldown, now + cooldownMs) else prevCooldown
            Entry(failures, now, nextCooldown)
        }
        if (entries.size > MAX_ENTRIES) {
            entries.entries.removeIf { (_, value) ->
                value.lastFailureMs + FAILURE_MEMORY_MS <= now && value.cooldownUntilMs <= now
            }
        }
    }

    fun clear() {
        entries.clear()
    }

    private companion object {
        const val MAX_CONSECUTIVE_FAILURES = 5
        const val FAILURE_PENALTY = 18
        const val COOLDOWN_PENALTY = 1_000
        const val FAILURES_BEFORE_COOLDOWN = 2
        const val DEFAULT_COOLDOWN_MS = 2 * 60 * 1000L
        const val FORBIDDEN_COOLDOWN_MS = 10 * 60 * 1000L
        const val FAILURE_MEMORY_MS = 10 * 60 * 1000L
        const val MAX_ENTRIES = 128
    }
}

private class BotGuardPoTokenProvider(
    private val auth: PlaybackAuthState,
) : TokenProvider {
    override val capabilities = TokenProviderCapabilities(
        providers = setOf(PoTokenProviderKind.WEB_BOTGUARD),
        usesWebView = true,
    )

    override suspend fun getPoToken(
        videoId: String,
        visitorData: String,
        cookie: String?,
    ): PoTokenResult? {
        if (!auth.webClientPoTokenEnabled) return null
        val sessionId = auth.sessionId?.takeIf { it.isNotBlank() }
            ?: visitorData.takeIf { it.isNotBlank() }
            ?: return null
        val minted = BotGuardTokenGenerator.mintToken(videoId, sessionId) ?: return null
        return PoTokenResult(
            playerRequestToken = minted.playerToken,
            streamingDataToken = minted.sessionToken,
            visitorData = visitorData,
        )
    }

    override suspend fun invalidateAttestation() {
        BotGuardTokenGenerator.invalidateAll()
    }
}

private fun audioHttpClient(
    resolver: Dns,
    connectMs: Long,
    timeoutMs: Long,
    proxy: Proxy? = null,
    proxyUsername: String? = null,
    proxyPassword: String? = null,
) = HttpClient(OkHttp) {
    followRedirects = false
    engine {
        config {
            val pool = ConnectionPool(4, 30, TimeUnit.SECONDS)
            YouTubeAddressFamily.registerConnectionPool(pool)
            connectionPool(pool)
            dns(YouTubeAddressFamily.wrapDns(resolver))
            addInterceptor(YouTubeAddressFamily.connectGuard)
            if (proxy != null) {
                proxy(proxy)
                if (proxy.type() == Proxy.Type.HTTP &&
                    !proxyUsername.isNullOrBlank() &&
                    !proxyPassword.isNullOrBlank()
                ) {
                    proxyAuthenticator { _, response ->
                        if (response.request.header("Proxy-Authorization") != null) {
                            null
                        } else {
                            response.request.newBuilder()
                                .header("Proxy-Authorization", Credentials.basic(proxyUsername, proxyPassword))
                                .build()
                        }
                    }
                }
            }
            followRedirects(false)
            followSslRedirects(false)
        }
    }
    install(HttpTimeout) {
        connectTimeoutMillis = connectMs
        requestTimeoutMillis = timeoutMs
        socketTimeoutMillis = timeoutMs
    }
    install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
}
