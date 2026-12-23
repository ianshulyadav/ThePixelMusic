package com.unshoo.pixelmusic.data.remote.youtube.playback

import com.metrolist.innertubex.InnerTube
import com.metrolist.innertubex.cipher.PlayerConfigRepository
import com.metrolist.innertubex.cipher.RemotePlayerConfigStore
import com.metrolist.innertubex.cipher.YouTubeCipherService
import com.metrolist.innertubex.extraction.AudioQuality
import com.metrolist.innertubex.extraction.ContentHints
import com.metrolist.innertubex.extraction.InnerTubeExtractor
import com.metrolist.innertubex.extraction.PoTokenResult
import com.metrolist.innertubex.extraction.TokenProvider
import com.metrolist.innertubex.extraction.TokenProviderCapabilities
import com.metrolist.innertubex.extraction.YtConfigParserImpl
import com.metrolist.innertubex.extraction.strategy.ContentAwareFallbackStrategy
import com.metrolist.innertubex.extraction.strategy.PoTokenProviderKind
import com.unshoo.pixelmusic.data.remote.youtube.PixelMusicHelper
import com.unshoo.pixelmusic.utils.potoken.BotGuardTokenGenerator
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json
import okhttp3.Dns
import unshoo.ianshulyadav.pixelmusic.innertube.PlaybackAuthState

/**
 * Process-scoped InnerTubeX resolver with two isolated pipelines:
 * - Anonymous fast extractor (Vision-first, no cookies, no BotGuard) for free/guest/fallback playback.
 * - Session-isolated authenticated extractor (withPremium(true), AudioQuality.HIGH, real BotGuard PoTokens)
 *   for signed-in High/Auto YouTube Music Premium resolution.
 *
 * No network or player initialization runs until the first cache miss.
 */
internal class InnerTubeXAudio(
    private val http: HttpClient,
    private val premiumHttpFactory: () -> HttpClient = { http },
) {
    constructor(dns: Dns) : this(
        http = audioHttpClient(dns, connectMs = 1_500, timeoutMs = 2_400),
        premiumHttpFactory = { audioHttpClient(dns, connectMs = 2_000, timeoutMs = 4_500) },
    )

    private val directAudio = ContentHints(wantVideo = false).withStreamCapabilities(
        allowHls = false, allowSabr = false, allowBoundedRange = true,
    )

    private val premiumAudio = ContentHints(wantVideo = false)
        .withPremium(true)
        .withStreamCapabilities(
            allowHls = false, allowSabr = false, allowBoundedRange = true,
        )

    private val extractor = createAnonymousExtractor(http)

    private val premiumLock = Any()
    @Volatile private var premiumSession: PremiumSession? = null

    private class PremiumSession(
        val auth: PlaybackAuthState,
        val client: InnerTube,
        val http: HttpClient,
        val extractor: InnerTubeExtractor,
        val ownsHttp: Boolean,
    )

    private fun createAnonymousExtractor(http: HttpClient): InnerTubeExtractor {
        val client = InnerTube(httpClient = http)
        val config = RemotePlayerConfigStore(http, PlayerConfigRepository.disabled())
        val service = YouTubeCipherService(http, config)
        return InnerTubeExtractor(
            configParser = YtConfigParserImpl(http, client, config, cipherService = service),
            cipherService = service,
            innerTube = client,
        )
    }

    private fun getOrCreatePremiumExtractor(auth: PlaybackAuthState): InnerTubeExtractor {
        val existing = premiumSession
        if (existing != null && existing.auth.sameAccountAs(auth)) {
            if (auth.visitorData != null && auth.visitorData != existing.client.visitorData) {
                existing.client.replaceSession(
                    auth.cookie,
                    auth.visitorData,
                    auth.dataSyncId,
                    "0",
                    true,
                    null,
                )
            }
            return existing.extractor
        }
        synchronized(premiumLock) {
            val current = premiumSession
            if (current != null && current.auth.sameAccountAs(auth)) {
                return current.extractor
            }
            val sessionHttp = premiumHttpFactory()
            val ownsHttp = sessionHttp !== http
            val client = InnerTube(httpClient = sessionHttp)
            client.replaceSession(
                auth.cookie,
                auth.visitorData,
                auth.dataSyncId,
                "0",
                true,
                null,
            )
            val config = RemotePlayerConfigStore(sessionHttp, PlayerConfigRepository.disabled())
            val service = YouTubeCipherService(sessionHttp, config)
            val tokenProvider = BotGuardPoTokenProvider(auth)
            val newExtractor = InnerTubeExtractor(
                configParser = YtConfigParserImpl(sessionHttp, client, config, cipherService = service),
                cipherService = service,
                innerTube = client,
                fallbackStrategy = ContentAwareFallbackStrategy(),
                tokenProvider = tokenProvider,
            )
            premiumSession = PremiumSession(auth, client, sessionHttp, newExtractor, ownsHttp)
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

    suspend fun resolve(
        videoId: String,
        lowQuality: Boolean,
        ceilingKbps: Int,
        visionFirst: Boolean,
    ): PlaybackAudio? {
        val quality = when {
            lowQuality -> AudioQuality.LOW
            ceilingKbps in 1..128 -> AudioQuality.AUTO
            else -> AudioQuality.HIGH
        }
        if (visionFirst) {
            VisionClient.resolve(ceilingKbps) { profile ->
                extract(extractor, videoId, quality, directAudio.copy(playbackClientOverrideId = profile))
            }?.let { return it }
        }
        return extract(
            extractor, videoId, quality, directAudio,
            if (visionFirst) VisionClient.excludedOnFallback else emptySet(),
        )
    }

    suspend fun resolvePremium(
        videoId: String,
        auth: PlaybackAuthState,
    ): PlaybackAudio? {
        if (!auth.hasLoginCookie) return null
        val authExtractor = getOrCreatePremiumExtractor(auth)
        val audio = extract(authExtractor, videoId, AudioQuality.HIGH, premiumAudio)
        if (audio != null) {
            val itag = audio.url.substringAfter("itag=", "").substringBefore('&').toIntOrNull()
            PixelMusicHelper.printd(
                "$videoId : InnerTubeX Premium resolved itag=$itag mime=${audio.mimeType} bitrate=${audio.bitrate}",
            )
        }
        return audio
    }

    private suspend fun extract(
        target: InnerTubeExtractor,
        videoId: String,
        quality: AudioQuality,
        hints: ContentHints,
        excluded: Set<String> = emptySet(),
    ): PlaybackAudio? {
        val stream = target.extract(
            videoId = videoId, hints = hints, audioQuality = quality, excludedClients = excluded,
        ) ?: return null
        if (stream.videoId != videoId || stream.sabrBootstrap != null) return null
        return PlaybackAudio(
            stream.audioUrl, stream.mimeType, stream.bitrate, stream.headers,
            stream.expiresAt?.toEpochMilliseconds(), stream.playbackTracking?.playbackUrl,
            stream.playbackTracking?.watchtimeUrl,
            if (stream.requireBoundedRange) stream.rangeChunkSizeBytes else null,
        )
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
) = HttpClient(OkHttp) {
    followRedirects = false
    engine {
        config {
            dns(resolver)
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
