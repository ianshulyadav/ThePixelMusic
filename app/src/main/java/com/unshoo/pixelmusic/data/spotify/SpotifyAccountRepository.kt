package com.unshoo.pixelmusic.data.spotify

import com.unshoo.pixelmusic.data.playlist.SpotifyParsedPlaylist
import com.unshoo.pixelmusic.data.playlist.SpotifyParsedTrack
import com.unshoo.pixelmusic.data.playlist.SpotifyCandidate
import com.unshoo.pixelmusic.data.playlist.SpotifyTrackMatcher
import com.unshoo.pixelmusic.data.listenbrainz.MixTrack
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Authenticated Spotify Pathfinder client backed by the user's `sp_dc` session.
 * Returns [SpotifyParsedPlaylist] / [SpotifyParsedTrack] so results plug directly into
 * ThePixelMusic's existing [com.unshoo.pixelmusic.data.playlist.SpotifyTrackMatcher] pipeline.
 */
@Singleton
class SpotifyAccountRepository @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val preferences: SpotifyPreferences,
    private val authRepository: SpotifyAuthRepository,
) {
    private val requests = Mutex()
    private var nextRequest = 0L
    val librarySync = Mutex()

    private suspend fun <T> requestOnce(
        request: Request,
        maxRetries: Int = 2,
        read: (okhttp3.Response) -> T,
    ): T =
        requests.withLock {
            // Retry only idempotent reads after transient failures, never a rejected session.
            for (attempt in 0..maxRetries) {
                checkCooldown()
                val waitMs = nextRequest - android.os.SystemClock.elapsedRealtime()
                if (waitMs > 0L) delay(waitMs)
                currentCoroutineContext().ensureActive()
                nextRequest = android.os.SystemClock.elapsedRealtime() + 1_500L
                try {
                    okHttpClient.newCall(request).execute().use { response ->
                        preferences.checkSpotifyResponse(response)
                        if (response.code !in 500..599) return@withLock read(response)
                        if (attempt >= maxRetries || !canRetrySpotifyRead(request.method, response.code, attempt)) {
                            throw SpotifySyncStopped("Spotify unavailable. Try again later", statusCode = response.code)
                        }
                    }
                } catch (e: java.io.IOException) {
                    currentCoroutineContext().ensureActive()
                    if (attempt >= maxRetries || !canRetrySpotifyRead(request.method, null, attempt)) {
                        throw SpotifySyncStopped("Could not reach Spotify. Check your connection")
                    }
                }
                delay(1_000L shl attempt)
            }
            error("Spotify request attempts exhausted")
        }

    suspend fun checkCooldown() = preferences.checkSpotifyCooldown()

    // Only called from explicit Start mix / Search play / guarded AutoQueue refill paths.
    // Never issue requests on browsing, previewing, scrubbing, or track skips.
    suspend fun seedMix(title: String, artist: String, durationMs: Long): List<MixTrack> =
        seedMixWithId(title, artist, durationMs)?.tracks.orEmpty()

    internal suspend fun seedMixWithId(
        title: String,
        artist: String,
        durationMs: Long,
        limit: Int = SEED_RECOMMENDATION_LIMIT,
    ): SpotifySeedResult? = withContext(Dispatchers.IO) {
        if (title.isBlank() || librarySync.isLocked || !preferences.seedingEnabled.first() ||
            !preferences.isConnected.first()) return@withContext null
        checkCooldown()
        val token = authRepository.getPersonalToken() ?: return@withContext null
        val clientToken = authRepository.getClientToken()

        suspend fun getJsonOrNull(url: HttpUrl): JSONObject? {
            val request = spotifyWebRequest(url, token, clientToken)
            return requestOnce(request, maxRetries = 0) { response ->
                if (!response.isSuccessful) {
                    Timber.d("SpotifySeed: HTTP %d from %s", response.code, url.encodedPath)
                    return@requestOnce null
                }
                runCatching { JSONObject(response.body.string()) }.getOrNull()
            }
        }

        val searchUrl = spotifySearchUrl(title, artist)
        val candidates = getJsonOrNull(searchUrl)?.optJSONObject("tracks")?.radioTracks().orEmpty()
        val seed = SpotifyTrackMatcher.best(SpotifyParsedTrack(title, artist, durationMs), candidates)
            ?: return@withContext null
        val cleanSeedId = seed.id.removePrefix("spotify:track:").trim()
        if (cleanSeedId.isBlank()) return@withContext null
        if (librarySync.isLocked || !preferences.seedingEnabled.first() ||
            preferences.getPersonalToken() != token) return@withContext null

        val safeLimit = limit.coerceIn(1, SEED_RECOMMENDATION_LIMIT)
        val tracks = fetchSpotifyRecommendationsWithFallback(
            seedTrackId = cleanSeedId,
            apolloRadio = { id ->
                getJsonOrNull(spotifyApolloRadioUrl(id, safeLimit))
                    ?.radioTracks()
                    .orEmpty()
                    .filter { it.id != id }
                    .distinctBy { it.id }
                    .take(safeLimit)
                    .map { it.value }
            },
            webRecommendations = { id ->
                if (librarySync.isLocked || !preferences.seedingEnabled.first() ||
                    preferences.getPersonalToken() != token) return@fetchSpotifyRecommendationsWithFallback emptyList()
                getJsonOrNull(spotifyRecommendationsUrl(id, safeLimit))
                    ?.radioTracks()
                    .orEmpty()
                    .filter { it.id != id }
                    .distinctBy { it.id }
                    .take(safeLimit)
                    .map { it.value }
            },
        )

        if (tracks.isEmpty()) null else SpotifySeedResult(cleanSeedId, tracks)
    }

    data class SpotifyUserProfile(
        val displayName: String?,
        val avatarUrl: String?,
    )

    suspend fun fetchUserProfile(): SpotifyUserProfile? = withContext(Dispatchers.IO) {
        checkCooldown()
        val personalToken = authRepository.getPersonalToken() ?: return@withContext null
        val clientToken = authRepository.getClientToken()

        if (!clientToken.isNullOrBlank()) {
            val fromPathfinder = runCatching {
                val hash = SpotifyWebPlayer.script(okHttpClient)
                    ?.let { SpotifyWebPlayer.queryHash(it, SpotifyWebPlayer.PROFILE_ATTRIBUTES_OPERATION) }
                    ?: FALLBACK_HASH_PROFILE_ATTRIBUTES
                val payload = JSONObject()
                    .put("operationName", SpotifyWebPlayer.PROFILE_ATTRIBUTES_OPERATION)
                    .put("variables", JSONObject())
                    .put(
                        "extensions",
                        JSONObject().put(
                            "persistedQuery",
                            JSONObject()
                                .put("version", 1)
                                .put("sha256Hash", hash),
                        ),
                    )
                val body = postPathfinder(payload, personalToken, clientToken)
                val profile = JSONObject(body)
                    .optJSONObject("data")
                    ?.optJSONObject("me")
                    ?.optJSONObject("profile")
                    ?: return@runCatching null
                val displayName = profile.optNonBlankString("name") ?: profile.optNonBlankString("username")
                val sources = profile.optJSONObject("avatar")?.optJSONArray("sources")
                val avatarUrl = (0 until (sources?.length() ?: 0))
                    .mapNotNull { sources?.optJSONObject(it) }
                    .maxByOrNull { it.optInt("width", 0) }
                    ?.optNonBlankString("url")
                if (displayName == null && avatarUrl == null) null
                else SpotifyUserProfile(displayName, avatarUrl)
            }.onFailure {
                if (it is SpotifySyncStopped || it is kotlinx.coroutines.CancellationException) return@withContext null
                Timber.w("SpotifyAccount: profileAttributes failed: %s", it.message)
            }.getOrNull()

            if (fromPathfinder != null) {
                return@withContext fromPathfinder
            }
        }

        null
    }

    suspend fun fetchUserDisplayName(): String? = fetchUserProfile()?.displayName

    private fun JSONObject.optNonBlankString(key: String): String? {
        if (isNull(key)) return null
        return optString(key).trim().takeIf { it.isNotBlank() }
    }

    suspend fun fetchUserPlaylists(): Result<List<SpotifyUserPlaylistSummary>> = withContext(Dispatchers.IO) {
        runCatching {
            checkCooldown()
            val personalToken = authRepository.getPersonalToken()
                ?: error("Not signed in to Spotify")
            val clientToken = authRepository.getClientToken()

            val playlists = mutableListOf<SpotifyUserPlaylistSummary>()
            var offset = 0
            val limit = 50
            var total = Int.MAX_VALUE

            while (offset < total) {
                val payload = JSONObject()
                    .put("operationName", "libraryV3")
                    .put(
                        "variables",
                        JSONObject()
                            .put("filters", org.json.JSONArray().put("Playlists"))
                            .put("order", JSONObject.NULL)
                            .put("textFilter", JSONObject.NULL)
                            .put("features", org.json.JSONArray())
                            .put("limit", limit)
                            .put("offset", offset)
                            .put("flatten", false)
                            .put("expandedFolders", org.json.JSONArray())
                            .put("folderUri", JSONObject.NULL)
                            .put("includeFoldersWhenFlattening", true),
                    )
                    .put(
                        "extensions",
                        JSONObject().put(
                            "persistedQuery",
                            JSONObject()
                                .put("version", 1)
                                .put("sha256Hash", HASH_LIBRARY_V3),
                        ),
                    )

                val body = postPathfinder(payload, personalToken, clientToken)
                val root = JSONObject(body)
                val container = root.optJSONObject("data")
                    ?.optJSONObject("me")
                    ?.optJSONObject("libraryV3")
                    ?: error("Missing Spotify page")
                val items = container.checkedItems(offset, total)
                total = container.getInt("totalCount")

                for (i in 0 until items.length()) {
                    val item = items.optJSONObject(i) ?: continue
                    val data = item.optJSONObject("item")?.optJSONObject("data") ?: continue
                    val uri = data.optString("uri")
                    if (!uri.startsWith("spotify:playlist:")) continue
                    val id = uri.substringAfter("spotify:playlist:")
                    if (id.isBlank()) continue
                    val name = data.optNonBlankString("name") ?: "Spotify Playlist"
                    val owner = data.optJSONObject("ownerV2")
                        ?.optJSONObject("data")
                        ?.optString("name")
                        .orEmpty()
                    val coverUrl = data.optJSONObject("images")
                        ?.optJSONArray("items")
                        ?.optJSONObject(0)
                        ?.optJSONArray("sources")
                        ?.optJSONObject(0)
                        ?.optString("url")
                        ?.takeIf { it.isNotBlank() }
                    val trackCount = data.optInt("totalCount", 0)
                    playlists.add(
                        SpotifyUserPlaylistSummary(
                            id = id,
                            name = name,
                            owner = owner,
                            coverUrl = coverUrl,
                            trackCount = trackCount,
                        ),
                    )
                }
                offset += items.length()
            }
            playlists.distinctBy { it.id }
        }
    }

    suspend fun fetchLikedSongsCount(): Int? = withContext(Dispatchers.IO) {
        checkCooldown()
        runCatching {
            val personalToken = authRepository.getPersonalToken() ?: return@withContext null
            val clientToken = authRepository.getClientToken() ?: return@withContext null
            val payload = JSONObject()
                .put("operationName", "fetchLibraryTracks")
                .put(
                    "variables",
                    JSONObject()
                        .put("offset", 0)
                        .put("limit", 1),
                )
                .put(
                    "extensions",
                    JSONObject().put(
                        "persistedQuery",
                        JSONObject()
                            .put("version", 1)
                            .put("sha256Hash", HASH_FETCH_LIBRARY_TRACKS),
                    ),
                )
            val body = postPathfinder(payload, personalToken, clientToken)
            JSONObject(body)
                .optJSONObject("data")
                ?.optJSONObject("me")
                ?.optJSONObject("library")
                ?.optJSONObject("tracks")
                ?.optInt("totalCount", 0)
        }.onFailure {
            if (it is SpotifySyncStopped || it is kotlinx.coroutines.CancellationException) throw it
            Timber.w("SpotifyAccount: failed to fetch liked songs count: %s", it.message)
        }.getOrNull()
    }

    suspend fun fetchLikedSongs(): Result<SpotifyParsedPlaylist> = withContext(Dispatchers.IO) {
        runCatching {
            checkCooldown()
            val personalToken = authRepository.getPersonalToken()
                ?: error("Not signed in to Spotify")
            val clientToken = authRepository.getClientToken()

            val tracks = mutableListOf<SpotifyParsedTrack>()
            var offset = 0
            val limit = 50
            var total = Int.MAX_VALUE

            while (offset < total) {
                val payload = JSONObject()
                    .put("operationName", "fetchLibraryTracks")
                    .put(
                        "variables",
                        JSONObject()
                            .put("offset", offset)
                            .put("limit", limit),
                    )
                    .put(
                        "extensions",
                        JSONObject().put(
                            "persistedQuery",
                            JSONObject()
                                .put("version", 1)
                                .put("sha256Hash", HASH_FETCH_LIBRARY_TRACKS),
                        ),
                    )

                val body = postPathfinder(payload, personalToken, clientToken)
                val container = JSONObject(body)
                    .optJSONObject("data")
                    ?.optJSONObject("me")
                    ?.optJSONObject("library")
                    ?.optJSONObject("tracks")
                    ?: error("Missing Spotify page")
                val items = container.checkedItems(offset, total)
                total = container.getInt("totalCount")

                for (i in 0 until items.length()) {
                    items.optJSONObject(i)?.let(::parseSpotifyTrack)?.let(tracks::add)
                }
                offset += items.length()
            }

            SpotifyParsedPlaylist(
                id = "liked_songs",
                title = "Spotify Liked Songs",
                coverUrl = null,
                tracks = tracks,
                sourceCount = total,
            )
        }
    }

    suspend fun fetchPlaylist(playlistId: String): Result<SpotifyParsedPlaylist> = withContext(Dispatchers.IO) {
        runCatching {
            checkCooldown()
            val personalToken = authRepository.getPersonalToken()
                ?: error("Not signed in to Spotify")
            val clientToken = authRepository.getClientToken()

            val tracks = mutableListOf<SpotifyParsedTrack>()
            var title = "Spotify Playlist"
            var coverUrl: String? = null
            var offset = 0
            val limit = 100
            var total = Int.MAX_VALUE

            while (offset < total) {
                val payload = JSONObject()
                    .put("operationName", "fetchPlaylist")
                    .put(
                        "variables",
                        JSONObject()
                            .put("uri", "spotify:playlist:$playlistId")
                            .put("offset", offset)
                            .put("limit", limit)
                            .put("enableWatchFeedEntrypoint", false),
                    )
                    .put(
                        "extensions",
                        JSONObject().put(
                            "persistedQuery",
                            JSONObject()
                                .put("version", 1)
                                .put("sha256Hash", HASH_FETCH_PLAYLIST),
                        ),
                    )

                val body = postPathfinder(payload, personalToken, clientToken)
                val playlistV2 = JSONObject(body)
                    .optJSONObject("data")
                    ?.optJSONObject("playlistV2")
                    ?: error("Missing Spotify page")

                if (offset == 0) {
                    title = playlistV2.optString("name").ifBlank { title }
                    coverUrl = playlistV2.optJSONObject("images")
                        ?.optJSONArray("items")
                        ?.optJSONObject(0)
                        ?.optJSONArray("sources")
                        ?.optJSONObject(0)
                        ?.optString("url")
                        ?.takeIf { it.isNotBlank() }
                }

                val content = playlistV2.optJSONObject("content") ?: error("Missing Spotify page")
                val items = content.checkedItems(offset, total)
                total = content.getInt("totalCount")

                for (i in 0 until items.length()) {
                    items.optJSONObject(i)?.let(::parseSpotifyTrack)?.let(tracks::add)
                }
                offset += items.length()
            }

            SpotifyParsedPlaylist(
                id = playlistId,
                title = title,
                coverUrl = coverUrl,
                tracks = tracks,
                sourceCount = total,
            )
        }
    }

    private suspend fun postPathfinder(payload: JSONObject, personalToken: String, clientToken: String?): String {
        val request = spotifyQueryRequest(payload, personalToken, clientToken)
        return requestOnce(request) { response ->
            if (!response.isSuccessful) {
                error("Spotify API returned HTTP ${response.code}")
            }
            response.body.string().also { body ->
                if ((JSONObject(body).optJSONArray("errors")?.length() ?: 0) > 0) {
                    throw SpotifySyncStopped("Spotify could not complete the library request")
                }
            }
        }
    }

    companion object {
        internal fun spotifyWebRequest(url: HttpUrl, personalToken: String, clientToken: String?): Request {
            return Request.Builder()
                .url(url)
                .header("Authorization", "Bearer $personalToken")
                .header("User-Agent", USER_AGENT)
                .header("App-platform", "WebPlayer")
                .header("Origin", SPOTIFY_ORIGIN)
                .header("Referer", "$SPOTIFY_ORIGIN/")
                .header("Accept", "application/json")
                .apply {
                    if (!clientToken.isNullOrBlank()) {
                        header("Client-Token", clientToken)
                    }
                }
                .build()
        }

        internal fun spotifySearchUrl(title: String, artist: String): HttpUrl =
            "https://api.spotify.com/v1/search".toHttpUrl().newBuilder()
                .addQueryParameter("type", "track")
                .addQueryParameter("q", "$title $artist".trim())
                .addQueryParameter("limit", "5")
                .build()

        internal fun spotifyApolloRadioUrl(seedTrackId: String, limit: Int = SEED_RECOMMENDATION_LIMIT): HttpUrl {
            val cleanId = seedTrackId.removePrefix("spotify:track:").trim()
            return "https://spclient.wg.spotify.com/radio-apollo/v3/stations".toHttpUrl().newBuilder()
                .addPathSegment("spotify:track:$cleanId")
                .addQueryParameter("count", limit.coerceIn(1, 100).toString())
                .addQueryParameter("autoplay", "true")
                .build()
        }

        internal fun spotifyRecommendationsUrl(seedTrackId: String, limit: Int = SEED_RECOMMENDATION_LIMIT): HttpUrl {
            val cleanId = seedTrackId.removePrefix("spotify:track:").trim()
            return "https://api.spotify.com/v1/recommendations".toHttpUrl().newBuilder()
                .addQueryParameter("seed_tracks", cleanId)
                .addQueryParameter("limit", limit.coerceIn(1, 100).toString())
                .build()
        }

        internal fun spotifyQueryRequest(payload: JSONObject, personalToken: String, clientToken: String?): Request {
            return Request.Builder()
                .url(PATHFINDER_URL)
                .header("Authorization", "Bearer $personalToken")
                .apply { if (!clientToken.isNullOrBlank()) header("Client-Token", clientToken) }
                .header("App-platform", "WebPlayer")
                .header("User-Agent", USER_AGENT)
                .header("Accept", "application/json")
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()
        }

        private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
        private const val SPOTIFY_ORIGIN = "https://open.spotify.com"
        private const val SEED_RECOMMENDATION_LIMIT = 20
        private const val PATHFINDER_URL = "https://api-partner.spotify.com/pathfinder/v1/query"
        private const val FALLBACK_HASH_PROFILE_ATTRIBUTES = "08ffb4730af3746e04a8301396f20875dbbce10c75243803091a9274eacc8ac0"
        private const val HASH_FETCH_PLAYLIST = "21ea11a6ac75a5f3e01fd365d29c18e0a4a8b7dc09f89bbb5d73910190c6acaf"
        private const val HASH_LIBRARY_V3 = "390c78e5b951029bad359785e69b07b536a509c581cbcd0aded5e5067f187455"
        private const val HASH_FETCH_LIBRARY_TRACKS = "087278b20b743578a6262c2b0b4bcd20d879c503cc359a2285baf083ef944240"
        private const val USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"
    }
}



internal fun JSONObject.checkedItems(offset: Int, previousTotal: Int): org.json.JSONArray {
    val total = getInt("totalCount")
    val items = getJSONArray("items")
    val returnedOffset = optJSONObject("pagingInfo")?.optInt("offset", offset) ?: offset
    check(returnedOffset == offset && total >= 0 && (offset == 0 || total == previousTotal) &&
        items.length() <= total - offset && (total == 0 || items.length() > 0)) {
        "Spotify library changed or returned an incomplete page"
    }
    return items
}

internal fun parseSpotifyTrack(entry: JSONObject): SpotifyParsedTrack? {
    val track = entry.optJSONObject("track")
    val data = entry.optJSONObject("itemV2")?.optJSONObject("data")
        ?: track?.optJSONObject("data") ?: track ?: return null
    val uri = data.optString("uri")
    if (uri.isNotBlank() && !uri.startsWith("spotify:track:")) return null
    if (data.optString("__typename") in setOf("LocalTrack", "Episode")) return null
    val title = data.optString("name").trim().takeIf { it.isNotBlank() && it != "null" } ?: return null
    val items = data.optJSONObject("artists")?.optJSONArray("items")
    val artists = (0 until (items?.length() ?: 0)).mapNotNull { index ->
        val artist = items?.optJSONObject(index) ?: return@mapNotNull null
        (artist.optJSONObject("profile") ?: artist).optString("name").trim().takeIf { it.isNotBlank() }
    }.joinToString(", ")
    val duration = data.optJSONObject("trackDuration") ?: data.optJSONObject("duration")
    return SpotifyParsedTrack(title, artists, duration?.optLong("totalMilliseconds", 0L) ?: 0L)
}


internal fun JSONObject.radioTracks(): List<SpotifyCandidate<MixTrack>> {
    val rows = optJSONArray("tracks")?.takeIf { it.length() > 0 } ?: optJSONArray("items")
        ?: return emptyList()
    return (0 until rows.length()).mapNotNull { index ->
        val row = rows.optJSONObject(index) ?: return@mapNotNull null
        val id = row.optString("id", "").ifBlank { row.optString("uri").removePrefix("spotify:track:") }
        val title = row.optString("name", "").trim()
        val credits = row.optJSONArray("artists") ?: return@mapNotNull null
        val artists = (0 until credits.length()).mapNotNull {
            credits.optJSONObject(it)?.optString("name", "")?.trim()?.takeIf(String::isNotBlank)
        }
        if (id.isBlank() || title.isBlank() || artists.isEmpty()) return@mapNotNull null
        val duration = row.optLong("duration_ms", row.optLong("durationMs", 0L))
        SpotifyCandidate(
            id,
            title,
            artists,
            duration.takeIf { it > 0 }?.let { (it / 1000).toInt() },
            MixTrack(title, artists.joinToString(", "), durationMs = duration.coerceAtLeast(0L)),
        )
    }
}
