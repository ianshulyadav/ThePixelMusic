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
internal class InnerTubeXAudio(private val dns: Dns) {
    private val directAudio = ContentHints(wantVideo = false).withStreamCapabilities(
        allowHls = false, allowSabr = false, allowBoundedRange = true,
    )

    private val extractor by lazy {
        val http = HttpClient(OkHttp) {
            followRedirects = false
            engine {
                config {
                    dns(this@InnerTubeXAudio.dns)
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
        val client = InnerTube(httpClient = http)
        val config = RemotePlayerConfigStore(http, PlayerConfigRepository.disabled())
        val service = YouTubeCipherService(http, config)
        InnerTubeExtractor(
            configParser = YtConfigParserImpl(http, client, config, cipherService = service),
            cipherService = service,
            innerTube = client,
        )
    }

    suspend fun resolve(videoId: String, lowQuality: Boolean, ceilingKbps: Int): PlaybackAudio? {
        val quality = when {
            lowQuality -> AudioQuality.LOW
            ceilingKbps in 1..128 -> AudioQuality.AUTO
            else -> AudioQuality.HIGH
        }
        val stream = extractor.extract(videoId = videoId, hints = directAudio, audioQuality = quality)
            ?: return null
        if (stream.videoId != videoId || stream.sabrBootstrap != null) return null
        return PlaybackAudio(
            stream.audioUrl, stream.mimeType, stream.bitrate, stream.headers,
            stream.expiresAt?.toEpochMilliseconds(), stream.playbackTracking?.playbackUrl,
            stream.playbackTracking?.watchtimeUrl,
            if (stream.requireBoundedRange) stream.rangeChunkSizeBytes else null,
        )
    }
}
