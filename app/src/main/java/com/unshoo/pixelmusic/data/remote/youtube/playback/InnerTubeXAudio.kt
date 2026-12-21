package com.unshoo.pixelmusic.data.remote.youtube.playback

import com.metrolist.innertubex.InnerTube
import com.metrolist.innertubex.cipher.PlayerConfigRepository
import com.metrolist.innertubex.cipher.RemotePlayerConfigStore
import com.metrolist.innertubex.cipher.YouTubeCipherService
import com.metrolist.innertubex.extraction.AudioQuality
import com.metrolist.innertubex.extraction.ContentHints
import com.metrolist.innertubex.extraction.InnerTubeExtractor
import com.metrolist.innertubex.extraction.YtConfigParserImpl
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json
import okhttp3.Dns

/** Process-scoped anonymous resolver. No network or player initialization until the first cache miss. */
internal class InnerTubeXAudio(http: HttpClient) {
    constructor(dns: Dns) : this(audioHttpClient(dns))

    private val directAudio = ContentHints(wantVideo = false).withStreamCapabilities(
        allowHls = false, allowSabr = false, allowBoundedRange = true,
    )

    private val extractor = createExtractor(http)

    private fun createExtractor(http: HttpClient): InnerTubeExtractor {
        val client = InnerTube(httpClient = http)
        val config = RemotePlayerConfigStore(http, PlayerConfigRepository.disabled())
        val service = YouTubeCipherService(http, config)
        return InnerTubeExtractor(
            configParser = YtConfigParserImpl(http, client, config, cipherService = service),
            cipherService = service,
            innerTube = client,
        )
    }

    suspend fun resolve(
        videoId: String,
        lowQuality: Boolean,
        ceilingKbps: Int,
        visionFirst: Boolean = false,
    ): PlaybackAudio? {
        val quality = when {
            lowQuality -> AudioQuality.LOW
            ceilingKbps in 1..128 -> AudioQuality.AUTO
            else -> AudioQuality.HIGH
        }
        if (visionFirst) {
            VisionClient.resolve(ceilingKbps) { profile ->
                extract(videoId, quality, directAudio.copy(playbackClientOverrideId = profile))
            }?.let { return it }
        }
        return extract(videoId, quality, directAudio, if (visionFirst) VisionClient.excludedOnFallback else emptySet())
    }

    private suspend fun extract(
        videoId: String,
        quality: AudioQuality,
        hints: ContentHints,
        excluded: Set<String> = emptySet(),
    ): PlaybackAudio? {
        val stream = extractor.extract(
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

private fun audioHttpClient(resolver: Dns) = HttpClient(OkHttp) {
    followRedirects = false
    engine {
        config {
            dns(resolver)
            followRedirects(false)
            followSslRedirects(false)
        }
    }
    install(HttpTimeout) {
        connectTimeoutMillis = 1_500
        requestTimeoutMillis = 2_400
        socketTimeoutMillis = 2_400
    }
    install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
}
