// Adapted from Mochy Music 10.2.2 (87696b2), GPL-3.0. See THIRD_PARTY_NOTICES.md.
package com.unshoo.pixelmusic.data.addons

import com.unshoo.pixelmusic.data.lossless.audiosource.DirectStream
import com.unshoo.pixelmusic.data.lossless.constants.AudioSourceType
import okhttp3.Call
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import timber.log.Timber
import java.io.IOException
import java.net.URLEncoder
import java.util.Base64
import java.util.Locale
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Multi-instance Monochrome FLAC / Hi-Res resolver with automatic mirror failover.
 *
 * Built-in streamer and custom mirror protocols:
 *  1. **HiFi API v2** (`/search/?s={q}` + `/track/?id={id}&quality=HI_RES_LOSSLESS` returning
 *     `OriginalTrackUrl` or base64 JSON/MPD `manifest`).
 *  2. **Monochrome Streamer** (`/search/tracks?q={q}&limit=8` + `/track/{id}`).
 *  3. **Monochrome Relay** (`/search?q={q}` + `/s/{id}?q=flac` with `X-Relay-Client: relay/2`).
 *
 * Unreachable or 5xx instances enter [AddonHealthTracker] cooldown so subsequent songs skip dead
 * mirrors in 0 ms and immediately hit the fastest healthy server.
 */
object MonochromeInstancePool {
    private const val TAG = "MonochromePool"
    internal const val BROWSER_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/128.0.0.0 Safari/537.36"

    val DEFAULT_INSTANCES: List<String> = listOf(
        "https://tracks.monochrome.st",
    )

    /** Parallel probes per wave; the first matching stream wins and the rest are cancelled. */
    private const val PARALLEL_PROBES = 3
    private const val MAX_WAVES = 2

    private val probeExecutor = java.util.concurrent.Executors.newCachedThreadPool { r ->
        Thread(r, "monochrome-probe").apply { isDaemon = true }
    }

    /** Search/track-metadata probes must fail fast; dead mirrors must not burn the lossless budget. */
    private fun probeClient(base: OkHttpClient, sessions: MonochromeSessionManager, testing: Boolean, forDownload: Boolean): OkHttpClient = base.newBuilder()
        .connectTimeout(3, java.util.concurrent.TimeUnit.SECONDS)
        .readTimeout(5, java.util.concurrent.TimeUnit.SECONDS)
        .callTimeout(if (testing) 70L else 16L, java.util.concurrent.TimeUnit.SECONDS)
        .apply { interceptors().add(0, sessions.interceptor(testing, forDownload)) }
        .retryOnConnectionFailure(false)
        .build()

    fun activeInstances(customRaw: String? = null): List<String> {
        val custom = customRaw
            ?.split('\n', ',', ';')
            ?.map { it.trim().trimEnd('/') }
            ?.filter { it.startsWith("http://", true) || it.startsWith("https://", true) }
            .orEmpty()
        val combined = (custom + DEFAULT_INSTANCES).distinct()
        val now = System.currentTimeMillis()
        val healthy = combined.filter { instance ->
            AddonHealthTracker.isAvailable("mono:$instance", now) &&
                !AddonHealthTracker.isOriginRateLimited(instance, now)
        }.sortedBy { instance ->
            val st = AddonHealthTracker.stateOf("mono:$instance")
            if (st.avgLatencyMs > 0L) st.avgLatencyMs else 600L
        }
        return healthy.ifEmpty { combined.take(3) }
    }

    private sealed interface ProbeOutcome {
        data class Hit(val stream: DirectStream) : ProbeOutcome
        data object CatalogMiss : ProbeOutcome
        data object Failed : ProbeOutcome
    }

    private class ProbeAttempt {
        var cleanJsonParsed: Boolean = false
    }

    internal fun resolve(
        httpClient: OkHttpClient,
        title: String,
        artists: List<String>,
        album: String?,
        durationMs: Long?,
        isrc: String? = null,
        customInstancesRaw: String? = null,
        trustedOverride: Boolean = false,
        testing: Boolean = false,
        forDownload: Boolean = false,
        sessions: MonochromeSessionManager = MonochromeSessions.shared,
    ): DirectStream? {
        val query = AddonTrackMatcher.buildSearchQuery(title, artists)
        if (query.isBlank()) return null
        val encoded = URLEncoder.encode(query, "UTF-8").replace("+", "%20")

        val client = probeClient(httpClient, sessions, testing, forDownload)
        val instances = activeInstances(customInstancesRaw).take(PARALLEL_PROBES * MAX_WAVES)
        val activeCalls = CopyOnWriteArrayList<Call>()
        for (wave in instances.chunked(PARALLEL_PROBES)) {
            if (Thread.currentThread().isInterrupted) {
                throw InterruptedException("Monochrome resolve interrupted")
            }
            val completion = java.util.concurrent.ExecutorCompletionService<ProbeOutcome>(probeExecutor)
            val futures = wave.map { base ->
                completion.submit {
                    probeInstance(client, base, encoded, title, artists, album, durationMs, isrc, trustedOverride, activeCalls)
                }
            }
            var cleanMisses = 0
            var failures = 0
            try {
                repeat(futures.size) {
                    val outcome = try {
                        completion.take().get()
                    } catch (interrupted: InterruptedException) {
                        throw interrupted
                    } catch (_: Exception) {
                        ProbeOutcome.Failed
                    }
                    when (outcome) {
                        is ProbeOutcome.Hit -> return outcome.stream
                        ProbeOutcome.CatalogMiss -> cleanMisses++
                        ProbeOutcome.Failed -> failures++
                    }
                }
            } finally {
                activeCalls.forEach { runCatching { it.cancel() } }
                activeCalls.clear()
                futures.forEach { it.cancel(true) }
            }
            // If Wave 1 mirrors all answered cleanly with valid JSON catalog misses (zero errors),
            // querying Wave 2 mirrors against the same catalog wastes ~1s for no match.
            if (failures == 0 && cleanMisses >= 2) {
                return null
            }
        }
        return null
    }

    private fun probeInstance(
        client: OkHttpClient,
        base: String,
        encoded: String,
        title: String,
        artists: List<String>,
        album: String?,
        durationMs: Long?,
        isrc: String?,
        trustedOverride: Boolean,
        activeCalls: CopyOnWriteArrayList<Call>,
    ): ProbeOutcome {
        val healthKey = "mono:$base"
        val startedAt = System.currentTimeMillis()
        val attempt = ProbeAttempt()
        val resolved = runCatching {
            // One protocol per server family: probing all three shapes on every mirror tripled
            // the latency of every dead or non-matching host.
            when {
                MonochromeSessionManager.gated(base.toHttpUrl()) ->
                    tryStreamerProtocol(client, base, encoded, title, artists, album, durationMs, isrc, trustedOverride, activeCalls, attempt)
                base.contains("relay", ignoreCase = true) ->
                    tryRelayProtocol(client, base, encoded, title, artists, album, durationMs, isrc, trustedOverride, activeCalls, attempt)
                else ->
                    tryHifiApiProtocol(client, base, encoded, title, artists, album, durationMs, isrc, trustedOverride, activeCalls, attempt)
            }
        }.onFailure { err ->
            if (err is IOException && err !is MonochromeCheckPending) {
                AddonHealthTracker.recordFailure(healthKey, err.message ?: "Unreachable")
            }
            Timber.tag(TAG).d(err, "Monochrome instance %s failed for '%s'", base, title)
        }.getOrNull()
        if (resolved != null) {
            AddonHealthTracker.recordSuccess(healthKey, System.currentTimeMillis() - startedAt)
            return ProbeOutcome.Hit(resolved)
        }
        return if (attempt.cleanJsonParsed) ProbeOutcome.CatalogMiss else ProbeOutcome.Failed
    }

    private fun tryHifiApiProtocol(
        httpClient: OkHttpClient,
        base: String,
        encodedQuery: String,
        title: String,
        artists: List<String>,
        album: String?,
        durationMs: Long?,
        isrc: String?,
        trustedOverride: Boolean,
        activeCalls: CopyOnWriteArrayList<Call>,
        attempt: ProbeAttempt,
    ): DirectStream? {
        val searchUrl = "$base/search/?s=$encodedQuery"
        val body = getCatalogJson(httpClient, searchUrl, "mono:$base", activeCalls) ?: return null
        val root = runCatching { JSONObject(body) }.getOrNull() ?: run {
            AddonHealthTracker.recordFailure("mono:$base", "Malformed JSON")
            return null
        }
        val items: JSONArray = root.optJSONObject("data")?.optJSONArray("items")
            ?: root.optJSONArray("items")
            ?: return null
        attempt.cleanJsonParsed = true

        val candidates = ArrayList<AddonTrackCandidate>()
        for (i in 0 until minOf(items.length(), 15)) {
            val item = items.optJSONObject(i) ?: continue
            val id = item.optString("id").trim()
            val itemTitle = item.optString("title").trim()
            if (id.isEmpty() || itemTitle.isEmpty()) continue
            val itemArtists = HttpAddonClient.parseArtists(item)
            val itemAlbum = item.optJSONObject("album")?.optString("title")?.ifBlank { null }
            val durSec = item.optLong("duration", 0L)
            val durMs = if (durSec > 10_000L) durSec else if (durSec > 0L) durSec * 1_000L else null
            val quality = item.optString("audioQuality")
            candidates.add(
                AddonTrackCandidate(
                    id = id,
                    title = itemTitle,
                    artists = itemArtists,
                    album = itemAlbum,
                    durationMs = durMs,
                    isrc = item.optString("isrc").ifBlank { null },
                    qualityLabel = quality.ifBlank { "FLAC" },
                    isHiRes = quality.contains("HI_RES", true) || quality.contains("LOSSLESS", true),
                )
            )
        }

        val winner = AddonTrackMatcher.rankCandidates(
            wantedTitle = title,
            wantedArtists = artists,
            wantedAlbum = album,
            wantedDurationMs = durationMs,
            wantedIsrc = isrc,
            candidates = candidates,
            trustedOverride = trustedOverride,
        ).firstOrNull()?.candidate ?: return null

        for (qualityTier in listOf("HI_RES_LOSSLESS", "LOSSLESS")) {
            val trackBody = getCatalogJson(
                httpClient,
                "$base/track/?id=${winner.id}&quality=$qualityTier",
                "mono:$base",
                activeCalls,
            ) ?: continue
            val parsedStream = parseHifiTrackManifest(trackBody, winner, base)
            if (parsedStream != null) return parsedStream
        }
        return null
    }

    private fun parseHifiTrackManifest(rawBody: String, winner: AddonTrackCandidate, base: String): DirectStream? {
        val root = runCatching { JSONObject(rawBody) }.getOrNull() ?: return null
        val dataObj = root.optJSONObject("data") ?: root

        // Direct OriginalTrackUrl shape
        val directOriginal = dataObj.optString("OriginalTrackUrl").trim()
        val bitDepth = dataObj.optInt("bitDepth", 16).takeIf { it in 16..32 } ?: 16
        val sampleRate = dataObj.optInt("sampleRate", 44_100).takeIf { it > 0 } ?: 44_100
        if (directOriginal.startsWith("http", ignoreCase = true)) {
            return buildMonochromeDirectStream(
                uri = directOriginal,
                winner = winner,
                sampleRate = sampleRate,
                bitDepth = bitDepth,
            )
        }

        // Base64 `manifest` shape (`application/vnd.tidal.bts` JSON or `application/dash+xml` MPD)
        val manifestB64 = dataObj.optString("manifest").trim()
        if (manifestB64.isEmpty()) return null
        val manifestMime = dataObj.optString("manifestMimeType").lowercase(Locale.ROOT)
        val decoded = runCatching { String(Base64.getDecoder().decode(manifestB64), Charsets.UTF_8) }.getOrNull()
            ?: return null

        if (manifestMime.contains("dash+xml") || decoded.trimStart().startsWith("<")) {
            if (decoded.contains("<ContentProtection", ignoreCase = true)) return null
            val addonStream = AddonResolvedStream(
                addonId = "monochrome",
                addonName = "Monochrome (FLAC)",
                url = base,
                audioMimeType = "audio/flac",
                codecs = "flac",
                transport = AddonTransport.DASH,
                inlineManifest = decoded,
                sampleRate = sampleRate,
                bitDepth = bitDepth,
                qualityLabel = if (bitDepth >= 24 || sampleRate > 48_000) "Monochrome Hi-Res FLAC" else "Monochrome FLAC",
                isLossless = true,
                isHiRes = bitDepth >= 24 || sampleRate > 48_000,
                matchedTitle = winner.title,
                matchedArtist = winner.artists.firstOrNull(),
                matchedAlbum = winner.album,
                matchedDurationMs = winner.durationMs,
            )
            val inlineUri = AddonStreamRegistry.register(addonStream)
            return buildMonochromeDirectStream(
                uri = inlineUri,
                winner = winner,
                sampleRate = sampleRate,
                bitDepth = bitDepth,
            )
        }

        val btsJson = runCatching { JSONObject(decoded) }.getOrNull() ?: return null
        val urls = btsJson.optJSONArray("urls")
        val firstUrl = urls?.optString(0)?.trim().orEmpty()
        if (!firstUrl.startsWith("http", ignoreCase = true)) return null
        val codecs = btsJson.optString("codecs", "flac").lowercase(Locale.ROOT)
        val mime = btsJson.optString("mimeType", "audio/flac")
        return DirectStream(
            uri = firstUrl,
            mimeType = mime,
            codecs = codecs,
            contentLength = null,
            label = if (bitDepth >= 24 || sampleRate > 48_000) "Monochrome Hi-Res FLAC" else "Monochrome FLAC",
            source = AudioSourceType.MONOCHROME,
            matchedTitle = winner.title,
            matchedArtist = winner.artists.firstOrNull(),
            matchedAlbum = winner.album,
            matchedDurationMs = winner.durationMs,
            sampleRate = sampleRate,
            bitDepth = bitDepth,
        )
    }

    private fun tryStreamerProtocol(
        httpClient: OkHttpClient,
        base: String,
        encodedQuery: String,
        title: String,
        artists: List<String>,
        album: String?,
        durationMs: Long?,
        isrc: String?,
        trustedOverride: Boolean,
        activeCalls: CopyOnWriteArrayList<Call>,
        attempt: ProbeAttempt,
    ): DirectStream? {
        val body = getCatalogJson(httpClient, "$base/search/tracks?q=$encodedQuery&limit=8", "mono:$base", activeCalls)
            ?: return null
        val tracks = runCatching { JSONObject(body).optJSONArray("tracks") }.getOrNull() ?: run {
            AddonHealthTracker.recordFailure("mono:$base", "Malformed JSON")
            return null
        }
        attempt.cleanJsonParsed = true
        val candidates = ArrayList<AddonTrackCandidate>()
        for (i in 0 until tracks.length()) {
            val item = tracks.optJSONObject(i) ?: continue
            if (!item.optBoolean("playable", true)) continue
            val trackId = item.optString("trackId").ifBlank { item.optString("id") }.trim()
            val itemTitle = item.optString("title").trim()
            if (trackId.isEmpty() || itemTitle.isEmpty()) continue
            val itemArtists = HttpAddonClient.parseArtists(item)
            val dur = item.optLong("duration", 0L)
            val effDur = if (dur > 10_000L) dur else if (dur > 0L) dur * 1_000L else null
            candidates.add(
                AddonTrackCandidate(
                    id = trackId,
                    title = itemTitle,
                    artists = itemArtists,
                    album = item.optString("albumTitle").ifBlank { item.optString("releaseTitle").ifBlank { null } },
                    durationMs = effDur,
                    isrc = item.optString("isrc").ifBlank { null },
                )
            )
        }
        val winner = AddonTrackMatcher.rankCandidates(
            wantedTitle = title,
            wantedArtists = artists,
            wantedAlbum = album,
            wantedDurationMs = durationMs,
            wantedIsrc = isrc,
            candidates = candidates,
            trustedOverride = trustedOverride,
        ).firstOrNull()?.candidate ?: return null

        val url = base.toHttpUrl().newBuilder().addPathSegment("track").addPathSegment(winner.id).build()
        return probeFlac(httpClient, url.toString(), winner, activeCalls)
    }

    private fun tryRelayProtocol(
        httpClient: OkHttpClient,
        base: String,
        encodedQuery: String,
        title: String,
        artists: List<String>,
        album: String?,
        durationMs: Long?,
        isrc: String?,
        trustedOverride: Boolean,
        activeCalls: CopyOnWriteArrayList<Call>,
        attempt: ProbeAttempt,
    ): DirectStream? {
        val body = getCatalogJson(
            httpClient = httpClient,
            url = "$base/search?q=$encodedQuery&n=8",
            healthKey = "mono:$base",
            activeCalls = activeCalls,
            extraHeaders = mapOf("X-Relay-Client" to "relay/2"),
        ) ?: return null

        val rows = JSONObject(body).optJSONArray("data") ?: return null
        val candidates = HttpAddonClient(httpClient).parseTracksPayload(rows.toString())
        attempt.cleanJsonParsed = true
        val winner = AddonTrackMatcher.rankCandidates(
            wantedTitle = title,
            wantedArtists = artists,
            wantedAlbum = album,
            wantedDurationMs = durationMs,
            wantedIsrc = isrc,
            candidates = candidates,
            trustedOverride = trustedOverride,
        ).firstOrNull()?.candidate ?: return null

        val url = base.toHttpUrl().newBuilder().addPathSegment("s").addPathSegment(winner.id)
            .addQueryParameter("q", "flac").build()
        return probeFlac(httpClient, url.toString(), winner, activeCalls, relay = true)
    }

    private fun probeFlac(
        client: OkHttpClient,
        url: String,
        winner: AddonTrackCandidate,
        activeCalls: CopyOnWriteArrayList<Call>,
        relay: Boolean = false,
    ): DirectStream? {
        val request = Request.Builder().url(url)
            .header("Range", "bytes=0-41")
            .header("User-Agent", BROWSER_UA)
            .apply { if (relay) header("X-Relay-Client", "relay/2") }
            .build()
        val call = client.newCall(request)
        activeCalls.add(call)
        try {
            call.execute().use { response ->
                if (response.code == 429) AddonHealthTracker.noteOriginRateLimit(url, response.header("Retry-After"))
                if (!response.isSuccessful) return null
                val stream = if (relay) {
                    val link = response.header("X-Relay-Stream") ?: return null
                    val origin = request.url.newBuilder().encodedPath("/").query(null).build()
                    if (!link.startsWith(origin.toString())) return null
                    link
                } else url
                val bytes = response.peekBody(42).bytes()
                if (bytes.size < 4 || bytes.decodeToString(0, 4) != "fLaC") return null
                if (bytes.size < 26) return buildMonochromeDirectStream(stream, winner, 44_100, 16)
                fun byte(i: Int) = bytes[i].toInt() and 0xff
                val rate = (byte(18) shl 12) or (byte(19) shl 4) or (byte(20) shr 4)
                val bits = (((byte(20) and 1) shl 4) or (byte(21) shr 4)) + 1
                return if (rate in 8_000..768_000 && bits in 8..32) {
                    buildMonochromeDirectStream(stream, winner, rate, bits)
                } else buildMonochromeDirectStream(stream, winner, 44_100, 16)
            }
        } finally {
            activeCalls.remove(call)
        }
    }

    private fun buildMonochromeDirectStream(
        uri: String,
        winner: AddonTrackCandidate,
        sampleRate: Int,
        bitDepth: Int,
    ): DirectStream = DirectStream(
        uri = uri,
        mimeType = "audio/flac",
        codecs = "flac",
        contentLength = null,
        label = if (bitDepth >= 24 || sampleRate > 48_000) "Monochrome Hi-Res FLAC" else "Monochrome FLAC (Free)",
        source = AudioSourceType.MONOCHROME,
        matchedTitle = winner.title,
        matchedArtist = winner.artists.firstOrNull(),
        matchedAlbum = winner.album,
        matchedDurationMs = winner.durationMs,
        sampleRate = sampleRate,
        bitDepth = bitDepth,
    )

    private fun getCatalogJson(
        httpClient: OkHttpClient,
        url: String,
        healthKey: String,
        activeCalls: CopyOnWriteArrayList<Call>,
        extraHeaders: Map<String, String> = emptyMap(),
    ): String? {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", BROWSER_UA)
            .header("Accept", "application/json")
            .apply { extraHeaders.forEach { (k, v) -> header(k, v) } }
            .build()
        val call = httpClient.newCall(req)
        activeCalls.add(call)
        try {
            call.execute().use { resp ->
                if (resp.code == 429) {
                    AddonHealthTracker.noteOriginRateLimit(url, resp.header("Retry-After"))
                    AddonHealthTracker.recordFailure(healthKey, "HTTP 429")
                    return null
                }
                if (resp.code >= 500) {
                    AddonHealthTracker.recordFailure(healthKey, "HTTP ${resp.code}")
                    return null
                }
                if (!resp.isSuccessful) return null
                val contentType = resp.header("Content-Type").orEmpty()
                val text = resp.body.string().takeIf { it.isNotBlank() } ?: return null
                if (contentType.contains("html", ignoreCase = true) || text.trimStart().startsWith("<")) {
                    AddonHealthTracker.recordFailure(healthKey, "Non-JSON HTML response", permanentHint = true)
                    return null
                }
                return text
            }
        } finally {
            activeCalls.remove(call)
        }
    }
}
