package com.unshoo.pixelmusic.data.listenbrainz

import com.unshoo.pixelmusic.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import timber.log.Timber
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/** A track from ListenBrainz, MusicBrainz, or Spotify seeding, ready to be matched on YouTube Music. */
data class MixTrack(
    val name: String,
    val artist: String,
    val imageUrl: String = "",
    val recordingMbid: String? = null,
    val durationMs: Long = 0L,
    val spotifyTrackId: String? = null,
)

data class LbArtist(val name: String, val mbid: String?)

data class LbListen(
    val track: MixTrack,
    val album: String,
    val listenedAt: Long,
)

/**
 * Client for ListenBrainz (scrobbling, listening stats, radio and similarity data) and
 * MusicBrainz (search and name to MBID lookups). Both are free and need no app key; only
 * submitting listens needs the user's ListenBrainz token.
 *
 * Every call fails soft: list functions return an empty list and the rest return a failed
 * Result, so callers can fall back to YouTube Music.
 */
object ListenBrainz {
    private const val API = "https://api.listenbrainz.org"
    private const val LABS = "https://labs.api.listenbrainz.org"
    private const val MUSICBRAINZ = "https://musicbrainz.org/ws/2"
    private const val TAG = "ListenBrainz"

    private const val SIMILAR_ARTISTS_ALGORITHM =
        "session_based_days_1800_session_300_contribution_3_threshold_10_limit_100_filter_True_skip_30"
    private const val SIMILAR_RECORDINGS_ALGORITHM =
        "session_based_days_7500_session_300_contribution_5_threshold_15_limit_50_skip_30_top_n_listeners_1000"

    /** The signed-in user's token, or null when no account is linked. */
    @Volatile
    var token: String? = null

    /** The signed-in user's ListenBrainz name. */
    @Volatile
    var username: String? = null

    const val DEFAULT_SCROBBLE_DELAY_PERCENT = 0.5f
    const val DEFAULT_SCROBBLE_MIN_SONG_DURATION = 30
    const val DEFAULT_SCROBBLE_DELAY_SECONDS = 240

    private val userAgent = "PixelMusic/${BuildConfig.VERSION_NAME} ( https://pixelmusic.me )"
    private val jsonType = "application/json; charset=utf-8".toMediaType()
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .build()
    }

    // ListenBrainz asks for about one call a second; a few in flight plus its rate-limit
    // headers keep us inside that. MusicBrainz is strict: one call a second, one at a time.
    private val lbPermits = Semaphore(3)
    @Volatile private var lbResumeAt = 0L
    private val mbLock = Mutex()
    private var mbLastCall = 0L

    private val artistMbidCache = ConcurrentHashMap<String, String>()
    private val recordingMbidCache = ConcurrentHashMap<String, String>()

    // ------------------------------------------------------------------ account and listens

    /** Checks a user token and returns the user name it belongs to. */
    suspend fun validateToken(token: String): Result<String> = runCatching {
        val root = lbGet("/1/validate-token", token = token.trim()) as? JsonObject
            ?: error("No response from ListenBrainz")
        if (root.bool("valid") != true) error("This token is not valid")
        root.str("user_name") ?: error("No user name for this token")
    }

    suspend fun submitListen(
        artist: String,
        track: String,
        listenedAt: Long,
        album: String? = null,
        durationMs: Long? = null,
    ): Result<Unit> = submit("single", artist, track, album, durationMs, listenedAt)

    suspend fun submitPlayingNow(
        artist: String,
        track: String,
        album: String? = null,
        durationMs: Long? = null,
    ): Result<Unit> = submit("playing_now", artist, track, album, durationMs, null)

    private suspend fun submit(
        type: String,
        artist: String,
        track: String,
        album: String?,
        durationMs: Long?,
        listenedAt: Long?,
    ): Result<Unit> = runCatching {
        val userToken = token?.takeIf { it.isNotBlank() } ?: error("No ListenBrainz token")
        val listen = buildJsonObject {
            if (listenedAt != null) put("listened_at", listenedAt)
            put("track_metadata", buildJsonObject {
                put("artist_name", artist)
                put("track_name", track)
                album?.takeIf { it.isNotBlank() }?.let { put("release_name", it) }
                put("additional_info", buildJsonObject {
                    durationMs?.takeIf { it > 0 }?.let { put("duration_ms", it) }
                    put("media_player", "PixelMusic")
                    put("submission_client", "PixelMusic")
                    put("submission_client_version", BuildConfig.VERSION_NAME)
                })
            })
        }
        val body = buildJsonObject {
            put("listen_type", type)
            put("payload", buildJsonArray { add(listen) })
        }
        lbPost("/1/submit-listens", body, userToken)
        Unit
    }

    // ------------------------------------------------------------------ user statistics

    /**
     * Maps the period keys the app has always used (7day, 1month, 3month, 6month, 12month,
     * overall) to ListenBrainz statistics ranges.
     */
    fun rangeFor(period: String): String = when (period) {
        "7day" -> "week"
        "1month" -> "month"
        "3month" -> "quarter"
        "6month" -> "half_yearly"
        "12month" -> "year"
        else -> "all_time"
    }

    suspend fun topRecordings(user: String, range: String = "all_time", count: Int = 50, offset: Int = 0): List<MixTrack> {
        if (user.isBlank()) return emptyList()
        val root = lbGet(
            "/1/stats/user/${user.trim()}/recordings",
            mapOf("range" to range, "count" to count.toString(), "offset" to offset.toString()),
        ) as? JsonObject ?: return emptyList()
        return root.obj("payload")?.arr("recordings").objects().mapNotNull { r ->
            val name = r.str("track_name") ?: return@mapNotNull null
            val artist = r.str("artist_name") ?: return@mapNotNull null
            MixTrack(
                name = name,
                artist = artist,
                imageUrl = coverUrl(r.str("caa_release_mbid") ?: r.str("release_mbid")),
                recordingMbid = r.str("recording_mbid"),
            )
        }
    }

    suspend fun topArtists(user: String, range: String = "all_time", count: Int = 30, offset: Int = 0): List<LbArtist> {
        if (user.isBlank()) return emptyList()
        val root = lbGet(
            "/1/stats/user/${user.trim()}/artists",
            mapOf("range" to range, "count" to count.toString(), "offset" to offset.toString()),
        ) as? JsonObject ?: return emptyList()
        return root.obj("payload")?.arr("artists").objects().mapNotNull { a ->
            val name = a.str("artist_name") ?: return@mapNotNull null
            val mbid = a.str("artist_mbid")
            if (mbid != null) artistMbidCache[name.lowercase()] = mbid
            LbArtist(name, mbid)
        }
    }

    suspend fun recentListens(user: String, count: Int = 50): List<LbListen> {
        if (user.isBlank()) return emptyList()
        val root = lbGet(
            "/1/user/${user.trim()}/listens",
            mapOf("count" to count.coerceIn(1, 1000).toString()),
        ) as? JsonObject ?: return emptyList()
        return root.obj("payload")?.arr("listens").objects().mapNotNull { l ->
            val meta = l.obj("track_metadata") ?: return@mapNotNull null
            val name = meta.str("track_name") ?: return@mapNotNull null
            val artist = meta.str("artist_name") ?: return@mapNotNull null
            val mapping = meta.obj("mbid_mapping")
            LbListen(
                track = MixTrack(
                    name = name,
                    artist = artist,
                    imageUrl = coverUrl(mapping?.str("caa_release_mbid")),
                    recordingMbid = mapping?.str("recording_mbid")
                        ?: meta.obj("additional_info")?.str("recording_mbid"),
                ),
                album = meta.str("release_name").orEmpty(),
                listenedAt = (l["listened_at"] as? JsonPrimitive)?.longOrNull ?: 0L,
            )
        }
    }

    /**
     * The user's favourite genres. ListenBrainz has no such statistic, so this weighs the
     * MusicBrainz genre tags of the user's top artists by how high each artist ranks.
     */
    suspend fun userTopTags(user: String, count: Int = 12): List<String> {
        val artists = topArtists(user, "all_time", 25).filter { it.mbid != null }
        if (artists.isEmpty()) return emptyList()
        val root = lbGet(
            "/1/metadata/artist/",
            mapOf("artist_mbids" to artists.joinToString(",") { it.mbid!! }, "inc" to "tag"),
        ) as? JsonArray ?: return emptyList()
        val rank = artists.mapIndexed { i, a -> a.mbid!! to (artists.size - i) }.toMap()
        val scores = HashMap<String, Double>()
        root.objects().forEach { item ->
            val weight = rank[item.str("artist_mbid") ?: item.str("mbid")] ?: 1
            item.obj("tag")?.arr("artist").objects().forEach { t ->
                val tag = t.str("tag")?.lowercase() ?: return@forEach
                val tagCount = (t["count"] as? JsonPrimitive)?.intOrNull ?: 1
                // Real genres (those with a genre MBID) count for more than free-form tags.
                val genreBoost = if (t.str("genre_mbid") != null) 2.0 else 1.0
                scores[tag] = (scores[tag] ?: 0.0) + weight * tagCount.coerceAtMost(10) * genreBoost
            }
        }
        return scores.entries.sortedByDescending { it.value }.take(count).map { it.key }
    }

    // ------------------------------------------------------------------ discovery

    /** Artists that listeners play in the same sessions as [artist]. */
    suspend fun similarArtists(artist: String, count: Int = 15): List<LbArtist> {
        val mbid = artistMbid(artist) ?: return emptyList()
        return similarArtistsByMbid(mbid, count)
    }

    suspend fun similarArtistsByMbid(mbid: String, count: Int = 15): List<LbArtist> {
        val root = labsGet(
            "/similar-artists/json",
            mapOf("artist_mbids" to mbid, "algorithm" to SIMILAR_ARTISTS_ALGORITHM),
        ) as? JsonArray ?: return emptyList()
        return root.objects().mapNotNull { a ->
            val name = a.str("name") ?: return@mapNotNull null
            val id = a.str("artist_mbid")
            if (id != null) artistMbidCache.putIfAbsent(name.lowercase(), id)
            LbArtist(name, id)
        }.take(count)
    }

    /** An artist's most-listened recordings across all ListenBrainz users. */
    suspend fun artistTopRecordings(artist: LbArtist, count: Int = 10): List<MixTrack> {
        val mbid = artist.mbid ?: artistMbid(artist.name) ?: return emptyList()
        val root = lbGet("/1/popularity/top-recordings-for-artist/$mbid") as? JsonArray ?: return emptyList()
        return root.objects().mapNotNull { r ->
            val name = r.str("recording_name") ?: return@mapNotNull null
            MixTrack(
                name = name,
                artist = r.str("artist_name") ?: artist.name,
                imageUrl = coverUrl(r.str("caa_release_mbid")),
                recordingMbid = r.str("recording_mbid"),
            )
        }.distinctBy { it.name.lowercase() }.take(count)
    }

    suspend fun artistTopRecordings(artistName: String, count: Int = 10): List<MixTrack> =
        artistTopRecordings(LbArtist(artistName, null), count)

    /** Recordings listeners play in the same sessions as the given song. */
    suspend fun similarRecordings(track: String, artist: String, count: Int = 50): List<MixTrack> {
        val mbid = recordingMbid(track, artist) ?: return emptyList()
        return similarRecordingsByMbid(mbid, count)
    }

    suspend fun similarRecordingsByMbid(mbid: String, count: Int = 50): List<MixTrack> {
        val root = labsGet(
            "/similar-recordings/json",
            mapOf("recording_mbids" to mbid, "algorithm" to SIMILAR_RECORDINGS_ALGORITHM),
        ) as? JsonArray ?: return emptyList()
        return root.objects().mapNotNull { r ->
            val name = r.str("recording_name") ?: return@mapNotNull null
            val artist = r.str("artist_credit_name") ?: return@mapNotNull null
            MixTrack(name, artist, coverUrl(r.str("caa_release_mbid")), r.str("recording_mbid"))
        }.take(count)
    }

    /** Popular recordings carrying a genre or tag, with their names looked up. */
    suspend fun tagRecordings(tag: String, count: Int = 50): List<MixTrack> {
        val root = lbGet(
            "/1/lb-radio/tags",
            mapOf(
                "tag" to tag.trim().lowercase(),
                "pop_begin" to "0",
                "pop_end" to "100",
                "count" to count.coerceIn(1, 100).toString(),
            ),
        ) as? JsonArray ?: return emptyList()
        val mbids = root.objects().mapNotNull { it.str("recording_mbid") }.distinct()
        return recordingsByMbid(mbids)
    }

    /** Names, artists and covers for a list of recording MBIDs, in the same order. */
    suspend fun recordingsByMbid(mbids: List<String>): List<MixTrack> {
        if (mbids.isEmpty()) return emptyList()
        val result = ArrayList<MixTrack>(mbids.size)
        for (chunk in mbids.chunked(50)) {
            val body = buildJsonObject {
                put("recording_mbids", buildJsonArray { chunk.forEach { add(JsonPrimitive(it)) } })
                put("inc", "artist release")
            }
            val root = runCatching { lbPost("/1/metadata/recording/", body, token) }.getOrNull() as? JsonObject ?: continue
            chunk.forEach { id ->
                val item = root[id] as? JsonObject ?: return@forEach
                val name = item.obj("recording")?.str("name") ?: return@forEach
                val artist = item.obj("artist")?.str("name") ?: return@forEach
                result += MixTrack(name, artist, coverUrl(item.obj("release")?.str("caa_release_mbid")), id)
            }
        }
        return result
    }

    // ------------------------------------------------------------------ MusicBrainz search

    suspend fun searchRecordings(track: String, artist: String? = null, limit: Int = 15): List<MixTrack> {
        val query = buildString {
            append("recording:").append(luceneQuote(track))
            if (!artist.isNullOrBlank()) append(" AND artist:").append(luceneQuote(artist))
        }
        val root = mbGet("/recording", mapOf("query" to query, "limit" to limit.toString())) as? JsonObject
            ?: return emptyList()
        return root.arr("recordings").objects().mapNotNull { r ->
            val name = r.str("title") ?: return@mapNotNull null
            val credit = r.arr("artist-credit").objects()
            if (credit.isEmpty()) return@mapNotNull null
            val artistName = credit.joinToString("") { (it.str("name") ?: "") + (it.str("joinphrase") ?: "") }.trim()
            MixTrack(name, artistName, recordingMbid = r.str("id"))
        }.distinctBy { "${it.name.lowercase()}|${it.artist.lowercase()}" }
    }

    suspend fun searchArtists(name: String, limit: Int = 15): List<LbArtist> {
        val root = mbGet("/artist", mapOf("query" to "artist:${luceneQuote(name)}", "limit" to limit.toString())) as? JsonObject
            ?: return emptyList()
        return root.arr("artists").objects().mapNotNull { a ->
            val artistName = a.str("name") ?: return@mapNotNull null
            LbArtist(artistName, a.str("id"))
        }.distinctBy { it.name.lowercase() }
    }

    /** The MusicBrainz ID of an artist name, preferring an exact name match. */
    suspend fun artistMbid(name: String): String? {
        val key = name.trim().lowercase()
        if (key.isEmpty()) return null
        artistMbidCache[key]?.let { return it }
        val root = mbGet("/artist", mapOf("query" to "artist:${luceneQuote(name.trim())}", "limit" to "5")) as? JsonObject
            ?: return null
        val candidates = root.arr("artists").objects()
        val match = candidates.firstOrNull { it.str("name")?.lowercase() == key }
            ?: candidates.firstOrNull { ((it["score"] as? JsonPrimitive)?.intOrNull ?: 0) >= 90 }
        val id = match?.str("id") ?: return null
        artistMbidCache[key] = id
        return id
    }

    /** The MusicBrainz ID of a song, matched by title and artist. */
    suspend fun recordingMbid(track: String, artist: String): String? {
        val key = "${track.trim().lowercase()}|${artist.trim().lowercase()}"
        recordingMbidCache[key]?.let { return it }
        val artistKey = artist.trim().lowercase()
        val found = searchRecordings(track, artist, 10)
        val match = found.firstOrNull {
            val a = it.artist.lowercase()
            a.contains(artistKey) || artistKey.contains(a)
        } ?: found.firstOrNull()
        val id = match?.recordingMbid ?: return null
        recordingMbidCache[key] = id
        return id
    }

    fun coverUrl(releaseMbid: String?): String =
        releaseMbid?.takeIf { it.isNotBlank() }?.let { "https://coverartarchive.org/release/$it/front-500" }.orEmpty()

    // ------------------------------------------------------------------ HTTP

    private suspend fun lbGet(path: String, params: Map<String, String> = emptyMap(), token: String? = null): JsonElement? =
        lbCall(request(API.toHttpUrl().newBuilder().encodedPath(path), params, token).get().build())

    private suspend fun labsGet(path: String, params: Map<String, String>): JsonElement? =
        lbCall(request(LABS.toHttpUrl().newBuilder().encodedPath(path), params, null).get().build())

    private suspend fun lbPost(path: String, body: JsonObject, token: String?): JsonElement? =
        lbCall(
            request(API.toHttpUrl().newBuilder().encodedPath(path), emptyMap(), token)
                .post(body.toString().toRequestBody(jsonType))
                .build(),
            throwOnError = true,
        )

    private fun request(url: HttpUrl.Builder, params: Map<String, String>, token: String?): Request.Builder {
        params.forEach { (k, v) -> url.addQueryParameter(k, v) }
        return Request.Builder()
            .url(url.build())
            .header("User-Agent", userAgent)
            .header("Accept", "application/json")
            .apply { if (!token.isNullOrBlank()) header("Authorization", "Token $token") }
    }

    /**
     * Runs a ListenBrainz call within its rate limit. Returns null (or throws, with
     * [throwOnError]) when the call fails, and null for "no data yet" (HTTP 204).
     */
    private suspend fun lbCall(request: Request, throwOnError: Boolean = false): JsonElement? = lbPermits.withPermit {
        repeat(2) { attempt ->
            val wait = lbResumeAt - System.currentTimeMillis()
            if (wait > 0) delay(wait.coerceAtMost(10_000))
            val outcome = withContext(Dispatchers.IO) {
                runCatching {
                    client.newCall(request).execute().use { response ->
                        val remaining = response.header("X-RateLimit-Remaining")?.toIntOrNull()
                        val resetIn = response.header("X-RateLimit-Reset-In")?.toLongOrNull()
                        if (resetIn != null && (remaining == 0 || response.code == 429)) {
                            lbResumeAt = System.currentTimeMillis() + resetIn * 1000 + 100
                        }
                        when {
                            response.code == 429 -> Retry
                            response.code == 204 -> Done(null)
                            !response.isSuccessful -> Failed("ListenBrainz error ${response.code}: ${response.body?.string()?.take(200)}")
                            else -> Done(response.body?.string()?.takeIf { it.isNotBlank() }?.let(json::parseToJsonElement))
                        }
                    }
                }.getOrElse { Failed(it.message ?: it.toString()) }
            }
            when (outcome) {
                is Done -> return@withPermit outcome.value
                is Failed -> {
                    Timber.tag(TAG).w("%s -> %s", request.url.encodedPath, outcome.reason)
                    if (throwOnError) error(outcome.reason)
                    return@withPermit null
                }
                Retry -> if (attempt == 1 && throwOnError) error("ListenBrainz is busy, try again soon")
            }
        }
        null
    }

    /** MusicBrainz allows one call a second; it answers 503 when busy, so retry a couple of times. */
    private suspend fun mbGet(path: String, params: Map<String, String>): JsonElement? = mbLock.withLock {
        val url = "$MUSICBRAINZ$path".toHttpUrl().newBuilder().addQueryParameter("fmt", "json")
        val request = request(url, params, null).get().build()
        repeat(3) { attempt ->
            val wait = mbLastCall + 1100 - System.currentTimeMillis()
            if (wait > 0) delay(wait)
            mbLastCall = System.currentTimeMillis()
            val outcome = withContext(Dispatchers.IO) {
                runCatching {
                    client.newCall(request).execute().use { response ->
                        when {
                            response.code == 503 || response.code == 429 -> Retry
                            !response.isSuccessful -> Failed("MusicBrainz error ${response.code}")
                            else -> Done(response.body?.string()?.let(json::parseToJsonElement))
                        }
                    }
                }.getOrElse { Failed(it.message ?: it.toString()) }
            }
            when (outcome) {
                is Done -> return@withLock outcome.value
                is Failed -> {
                    Timber.tag(TAG).w("MusicBrainz %s -> %s", path, outcome.reason)
                    return@withLock null
                }
                Retry -> delay(1500L * (attempt + 1))
            }
        }
        null
    }

    private sealed interface Outcome
    private class Done(val value: JsonElement?) : Outcome
    private class Failed(val reason: String) : Outcome
    private data object Retry : Outcome

    private fun luceneQuote(text: String): String =
        "\"" + text.replace("\\", "\\\\").replace("\"", "\\\"") + "\""

    // ------------------------------------------------------------------ JSON helpers

    private fun JsonObject.str(key: String): String? =
        (this[key] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }

    private fun JsonObject.bool(key: String): Boolean? =
        (this[key] as? JsonPrimitive)?.contentOrNull?.toBooleanStrictOrNull()

    private fun JsonObject.obj(key: String): JsonObject? = this[key] as? JsonObject

    private fun JsonObject.arr(key: String): JsonArray? = this[key] as? JsonArray

    private fun JsonArray?.objects(): List<JsonObject> = this?.mapNotNull { it as? JsonObject }.orEmpty()
}
