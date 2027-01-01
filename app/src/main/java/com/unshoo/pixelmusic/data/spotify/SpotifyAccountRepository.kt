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
        minSpacingMs: Long = 1_500L,
        read: (okhttp3.Response) -> T,
    ): T =
        requests.withLock {
            // Retry only idempotent reads after transient failures, never a rejected session.
            for (attempt in 0..maxRetries) {
                checkCooldown()
                val waitMs = nextRequest - android.os.SystemClock.elapsedRealtime()
                if (waitMs > 0L) delay(waitMs)
                currentCoroutineContext().ensureActive()
                nextRequest = android.os.SystemClock.elapsedRealtime() + minSpacingMs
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

    private suspend fun runPathfinderSearchGet(
        operationName: String,
        variables: JSONObject,
        sha256Hash: String,
        token: String,
        clientToken: String,
        onHttpError: (Int) -> Unit = {},
    ): Pair<Boolean, List<SpotifyCandidate<MixTrack>>> {
        val url = pathfinderSearchGetUrl(operationName, variables, sha256Hash)
        val request = spotifyPathfinderGetRequest(url, token, clientToken)
        return requestOnce(request, maxRetries = 0, minSpacingMs = SEED_REQUEST_SPACING_MS) { response ->
            if (!response.isSuccessful) {
                onHttpError(response.code)
                Timber.d("SpotifySeed: pathfinder %s HTTP %d", operationName, response.code)
                return@requestOnce false to emptyList()
            }
            val body = response.body.string()
            val root = runCatching { JSONObject(body) }.getOrNull()
            if (root == null) {
                Timber.d("SpotifySeed: pathfinder %s returned non-JSON body", operationName)
                return@requestOnce false to emptyList()
            }
            val errors = root.optJSONArray("errors")
            if (errors != null && errors.length() > 0) {
                val firstMsg = errors.optJSONObject(0)?.optString("message").orEmpty().ifBlank { "unknown" }
                val dataKeys = root.optJSONObject("data")?.keys()?.asSequence()?.toList().orEmpty()
                Timber.w(
                    "SpotifySeed: pathfinder %s GraphQL error (%d): %s | dataKeys=%s",
                    operationName,
                    errors.length(),
                    firstMsg,
                    dataKeys,
                )
                return@requestOnce false to emptyList()
            }
            val candidates = root.pathfinderSearchTracks(operationName)
            true to candidates
        }
    }

    private suspend fun searchTrackIdViaPathfinder(
        parsedSeedTrack: SpotifyParsedTrack,
        candidateQueries: List<String>,
        token: String,
        clientToken: String?,
        onZeroMatch: () -> Unit = {},
        onHttpError: (Int) -> Unit = {},
    ): String? {
        if (clientToken.isNullOrBlank()) return null

        suspend fun tryOperation(
            operationName: String,
            sha256Hash: String,
            buildVariables: (String) -> JSONObject,
        ): PathfinderOperationOutcome {
            var sawCleanZeroMatch = false
            for (candidateQuery in candidateQueries) {
                val (cleanHttp200, candidates) = try {
                    runPathfinderSearchGet(
                        operationName,
                        buildVariables(candidateQuery),
                        sha256Hash,
                        token,
                        clientToken,
                        onHttpError = onHttpError,
                    )
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: SpotifySyncStopped) {
                    if (e.isHardStop || e.statusCode == 401 || e.statusCode == 403 || e.statusCode == 429) {
                        throw e
                    }
                    Timber.d("SpotifySeed: pathfinder %s stopped: %s", operationName, e.message)
                    return PathfinderOperationOutcome.ErrorOrMissing
                }
                if (cleanHttp200 && candidates.isEmpty()) {
                    sawCleanZeroMatch = true
                    onZeroMatch()
                    continue
                }
                if (candidates.isNotEmpty()) {
                    val matched = matchSpotifySeedCandidate(parsedSeedTrack, candidates)
                    if (matched != null) return PathfinderOperationOutcome.Matched(matched.id)
                    onZeroMatch()
                    Timber.d(
                        "SpotifySeed: pathfinder %s returned %d items but none matched",
                        operationName,
                        candidates.size,
                    )
                    return PathfinderOperationOutcome.CleanZeroMatch
                }
                return PathfinderOperationOutcome.ErrorOrMissing
            }
            return if (sawCleanZeroMatch) {
                PathfinderOperationOutcome.CleanZeroMatch
            } else {
                PathfinderOperationOutcome.ErrorOrMissing
            }
        }

        val outcome = resolveSeedTrackIdViaPathfinder(
            fallbackSearchTracksHash = FALLBACK_SEARCH_TRACKS_HASH,
            trySearchTracks = { hash ->
                tryOperation(SEARCH_TRACKS_OPERATION, hash) { q ->
                    pathfinderSearchTracksVariables(q)
                }
            },
            fetchLiveSearchTracksHash = {
                SpotifyWebPlayer.operationHash(okHttpClient, SEARCH_TRACKS_OPERATION)
            },
            fetchLiveCurationHash = {
                SpotifyWebPlayer.operationHash(okHttpClient, SpotifyWebPlayer.SEARCH_OPERATION)
            },
            tryAssistedCuration = { hash ->
                tryOperation(SpotifyWebPlayer.SEARCH_OPERATION, hash) { q ->
                    assistedCurationSearchVariables(q)
                }
            },
        )
        return (outcome as? PathfinderOperationOutcome.Matched)?.trackId
    }

    private val resolvedTrackIds = SpotifyTrackIdCache()
    private val trackIdLookupMutex = Mutex()

    private suspend fun resolveTrackIdCached(
        title: String,
        artist: String,
        durationMs: Long,
        token: String,
        clientToken: String?,
        onZeroMatch: () -> Unit = {},
        onHttpError: (Int) -> Unit = {},
    ): String? {
        resolvedTrackIds.get(title, artist, durationMs)?.let { return it }
        return trackIdLookupMutex.withLock {
            resolvedTrackIds.get(title, artist, durationMs)?.let { return@withLock it }
            val parsed = SpotifyParsedTrack(title, artist, durationMs)
            val candidateQueries = spotifySeedQueries(title, artist)
            val found = searchTrackIdViaPathfinder(
                parsedSeedTrack = parsed,
                candidateQueries = candidateQueries,
                token = token,
                clientToken = clientToken,
                onZeroMatch = onZeroMatch,
                onHttpError = onHttpError,
            )
            if (!found.isNullOrBlank()) {
                resolvedTrackIds.put(title, artist, durationMs, found)
            }
            found
        }
    }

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

        var observed4xxStatus: Int? = null
        fun recordHttpStatus(code: Int) {
            if (isSpotifyClientErrorStatus(code)) observed4xxStatus = code
        }

        suspend fun getJsonOrNull(url: HttpUrl): JSONObject? {
            val request = spotifyWebRequest(url, token, clientToken)
            return requestOnce(request, maxRetries = 0, minSpacingMs = SEED_REQUEST_SPACING_MS) { response ->
                if (!response.isSuccessful) {
                    recordHttpStatus(response.code)
                    Timber.d("SpotifySeed: HTTP %d from %s", response.code, url.encodedPath)
                    return@requestOnce null
                }
                runCatching { JSONObject(response.body.string()) }.getOrNull()
            }
        }

        val parsedSeedTrack = SpotifyParsedTrack(title, artist, durationMs)
        val candidateQueries = spotifySeedQueries(title, artist)
        var pathfinderReturnedHttp200ZeroMatches = false

        val cleanSeedId = fetchSpotifySeedTrackIdWithFallback(
            pathfinderSearch = {
                resolveTrackIdCached(
                    title = title,
                    artist = artist,
                    durationMs = durationMs,
                    token = token,
                    clientToken = clientToken,
                    onZeroMatch = { pathfinderReturnedHttp200ZeroMatches = true },
                    onHttpError = ::recordHttpStatus,
                )
            },
            webApiSearch = {
                if (librarySync.isLocked || !preferences.seedingEnabled.first() ||
                    preferences.getPersonalToken() != token) return@fetchSpotifySeedTrackIdWithFallback null
                val fallbackQuery = candidateQueries.firstOrNull() ?: "$title $artist".trim()
                val request = spotifyFallbackSearchRequest(spotifySearchUrl(fallbackQuery), token)
                val candidates = requestOnce(request, maxRetries = 0) { response ->
                    if (!response.isSuccessful) {
                        recordHttpStatus(response.code)
                        Timber.d("SpotifySeed: HTTP %d from /v1/search fallback", response.code)
                        return@requestOnce emptyList()
                    }
                    runCatching {
                        JSONObject(response.body.string()).optJSONObject("tracks")?.radioTracks().orEmpty()
                    }.getOrDefault(emptyList())
                }
                matchSpotifySeedCandidate(parsedSeedTrack, candidates)?.id
                    ?.also { resolvedTrackIds.put(title, artist, durationMs, it) }
            },
            allowFallback = { pathfinderReturnedHttp200ZeroMatches },
        ) ?: run {
            observed4xxStatus?.let { code ->
                throw SpotifySyncStopped("Spotify returned HTTP $code", statusCode = code, isHardStop = false)
            }
            return@withContext null
        }
        if (librarySync.isLocked || !preferences.seedingEnabled.first() ||
            preferences.getPersonalToken() != token) return@withContext null

        val safeLimit = limit.coerceIn(1, SEED_RECOMMENDATION_LIMIT)
        val tracks = fetchSpotifyRecommendationsWithFallback(
            seedTrackId = cleanSeedId,
            apolloRadio = { id ->
                val json = getJsonOrNull(spotifyApolloRadioUrl(id, safeLimit)) ?: return@fetchSpotifyRecommendationsWithFallback emptyList()
                json.radioTracks(source = "radio-apollo")
                    .filter { it.id != id }
                    .distinctBy { it.id }
                    .take(safeLimit)
                    .map { it.value }
            },
            webRecommendations = { id ->
                if (librarySync.isLocked || !preferences.seedingEnabled.first() ||
                    preferences.getPersonalToken() != token) return@fetchSpotifyRecommendationsWithFallback emptyList()
                getJsonOrNull(spotifyRecommendationsUrl(id, safeLimit))
                    ?.radioTracks(source = "v1/recommendations")
                    .orEmpty()
                    .filter { it.id != id }
                    .distinctBy { it.id }
                    .take(safeLimit)
                    .map { it.value }
            },
        )

        if (tracks.isEmpty()) {
            observed4xxStatus?.let { code ->
                throw SpotifySyncStopped("Spotify returned HTTP $code", statusCode = code, isHardStop = false)
            }
            null
        } else {
            SpotifySeedResult(cleanSeedId, tracks)
        }
    }

    /**
     * Fetches synced or plain lyrics directly from Spotify's `color-lyrics/v2` endpoint using
     * the user's own signed-in Spotify session.
     */
    suspend fun fetchLyrics(
        title: String,
        artist: String,
        durationMs: Long,
    ): String? = withContext(Dispatchers.IO) {
        val enabled = preferences.lyricsEnabled.first()
        val connected = preferences.isConnected.first()
        if (title.isBlank() || librarySync.isLocked || !enabled || !connected) {
            android.util.Log.d("SpotifyLyrics", "skip: blank=${title.isBlank()} locked=${librarySync.isLocked} enabled=$enabled connected=$connected")
            return@withContext null
        }
        val token = authRepository.getPersonalToken() ?: run {
            android.util.Log.d("SpotifyLyrics", "no personal token")
            return@withContext null
        }
        val clientToken = authRepository.getClientToken()
        try {
            checkCooldown()
            val trackId = resolveTrackIdCached(
                title = title,
                artist = artist,
                durationMs = durationMs,
                token = token,
                clientToken = clientToken,
            ) ?: run {
                android.util.Log.d("SpotifyLyrics", "pathfinder found no match for '$title' (hasClientToken=${!clientToken.isNullOrBlank()})")
                return@withContext null
            }
            val lyricsUrl = "https://spclient.wg.spotify.com/color-lyrics/v2/track/$trackId?format=json&market=from_token".toHttpUrl()
            val request = spotifyWebRequest(lyricsUrl, token, clientToken)
            requestOnce(request, maxRetries = 0, minSpacingMs = SEED_REQUEST_SPACING_MS) { response ->
                if (!response.isSuccessful) {
                    android.util.Log.w("SpotifyLyrics", "color-lyrics HTTP ${response.code} for $trackId")
                    return@requestOnce null
                }
                runCatching {
                    val root = JSONObject(response.body.string())
                    val syncType = root.optJSONObject("lyrics")?.optString("syncType")
                    val parsed = parseSpotifyColorLyrics(root)
                    android.util.Log.d("SpotifyLyrics", "color-lyrics OK syncType=$syncType parsedLen=${parsed?.length ?: 0}")
                    parsed
                }.getOrNull()
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: SpotifySyncStopped) {
            android.util.Log.w("SpotifyLyrics", "stopped status=${e.statusCode} hard=${e.isHardStop}: ${e.message}")
            null
        }
    }

    suspend fun shouldUseAccountCanvas(): Boolean =
        preferences.isConnected.first() && preferences.canvasEnabled.first()

    /**
     * Fetches the looping Canvas video URL for a track directly from Spotify's Pathfinder
     * `canvas` operation using the user's own signed-in Spotify session.
     */
    suspend fun fetchCanvasUrl(
        title: String,
        artist: String,
        durationMs: Long,
    ): SpotifyCanvasLookup = withContext(Dispatchers.IO) {
        val enabled = preferences.canvasEnabled.first()
        val connected = preferences.isConnected.first()
        if (title.isBlank() || librarySync.isLocked || !enabled || !connected) {
            android.util.Log.d("SpotifyCanvas", "skip: blank=${title.isBlank()} locked=${librarySync.isLocked} enabled=$enabled connected=$connected")
            return@withContext SpotifyCanvasLookup.Unavailable
        }
        val token = authRepository.getPersonalToken() ?: return@withContext SpotifyCanvasLookup.Unavailable
        val clientToken = authRepository.getClientToken()?.takeIf { it.isNotBlank() }
            ?: return@withContext SpotifyCanvasLookup.Unavailable
        try {
            checkCooldown()
            val trackId = resolveTrackIdCached(
                title = title,
                artist = artist,
                durationMs = durationMs,
                token = token,
                clientToken = clientToken,
            ) ?: return@withContext SpotifyCanvasLookup.None
            val hash = SpotifyWebPlayer.operationHash(okHttpClient, SpotifyWebPlayer.CANVAS_OPERATION)
                ?: run {
                    android.util.Log.d("SpotifyCanvas", "missing live hash for '${SpotifyWebPlayer.CANVAS_OPERATION}'")
                    return@withContext SpotifyCanvasLookup.Unavailable
                }
            val payload = JSONObject()
                .put("operationName", SpotifyWebPlayer.CANVAS_OPERATION)
                .put("variables", JSONObject().put("trackUri", "spotify:track:$trackId"))
                .put(
                    "extensions",
                    JSONObject().put(
                        "persistedQuery",
                        JSONObject()
                            .put("version", 1)
                            .put("sha256Hash", hash),
                    ),
                )
            val body = postPathfinder(
                payload,
                token,
                clientToken,
                maxRetries = 0,
                minSpacingMs = SEED_REQUEST_SPACING_MS,
            )
            val root = JSONObject(body)
            if ((root.optJSONArray("errors")?.length() ?: 0) > 0) {
                return@withContext SpotifyCanvasLookup.Unavailable
            }
            val url = parseSpotifyCanvasUrl(root)
            android.util.Log.d("SpotifyCanvas", "canvas lookup for $trackId found=${url != null}")
            if (url != null) SpotifyCanvasLookup.Found(url) else SpotifyCanvasLookup.None
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: SpotifySyncStopped) {
            android.util.Log.w("SpotifyCanvas", "stopped status=${e.statusCode} hard=${e.isHardStop}: ${e.message}")
            SpotifyCanvasLookup.Unavailable
        } catch (e: Exception) {
            android.util.Log.d("SpotifyCanvas", "lookup failed: ${e.message}")
            SpotifyCanvasLookup.Unavailable
        }
    }

    sealed interface SpotifyCanvasLookup {
        data class Found(val url: String) : SpotifyCanvasLookup
        data object None : SpotifyCanvasLookup
        data object Unavailable : SpotifyCanvasLookup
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
                    val trackCount = data.spotifyPlaylistCount()
                    playlists.add(
                        SpotifyUserPlaylistSummary(
                            id = id,
                            name = name,
                            owner = owner,
                            coverUrl = coverUrl,
                            trackCount = trackCount,
                            description = data.optNonBlankString("description"),
                        ),
                    )
                }
                offset += items.length()
            }
            playlists.distinctBy { it.id }
        }
    }

    private fun playlistPayload(playlistId: String, offset: Int, limit: Int) =
        JSONObject()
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

    internal suspend fun fetchPlaylistCount(id: String): Int? = withContext(Dispatchers.IO) {
        checkCooldown()
        val token = authRepository.getPersonalToken() ?: return@withContext null
        val body = postPathfinder(playlistPayload(id, 0, 1), token, authRepository.getClientToken())
        JSONObject(body).optJSONObject("data")?.optJSONObject("playlistV2")?.spotifyPlaylistCount()
    }

    suspend fun fetchLikedSongsCount(): Int? = withContext(Dispatchers.IO) {
        checkCooldown()
        runCatching {
            val personalToken = authRepository.getPersonalToken() ?: return@withContext null
            val clientToken = authRepository.getClientToken()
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
                ?.optInt("totalCount", -1)?.takeIf { it >= 0 }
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
                val payload = playlistPayload(playlistId, offset, limit)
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

    private suspend fun postPathfinder(
        payload: JSONObject,
        personalToken: String,
        clientToken: String?,
        maxRetries: Int = 2,
        minSpacingMs: Long = 1_500L,
    ): String {
        val request = spotifyQueryRequest(payload, personalToken, clientToken)
        return requestOnce(request, maxRetries = maxRetries, minSpacingMs = minSpacingMs) { response ->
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

        internal fun spotifySearchUrl(query: String): HttpUrl =
            "https://api.spotify.com/v1/search".toHttpUrl().newBuilder()
                .addQueryParameter("type", "track")
                .addQueryParameter("q", query.trim())
                .addQueryParameter("limit", "5")
                .build()

        internal fun spotifySearchUrl(title: String, artist: String): HttpUrl =
            spotifySearchUrl("$title $artist")

        /** Matches LastWave's searchTrackFallback: omit Client-Token and web-player headers on v1/search. */
        internal fun spotifyFallbackSearchRequest(url: HttpUrl, personalToken: String): Request =
            Request.Builder()
                .url(url)
                .header("Authorization", "Bearer $personalToken")
                .header("User-Agent", USER_AGENT)
                .header("Accept", "application/json")
                .build()

        internal fun spotifyPathfinderGetRequest(url: HttpUrl, personalToken: String, clientToken: String?): Request =
            Request.Builder()
                .url(url)
                .header("Authorization", "Bearer $personalToken")
                .apply { if (!clientToken.isNullOrBlank()) header("Client-Token", clientToken) }
                .header("User-Agent", USER_AGENT)
                .header("Accept", "application/json")
                .build()

        internal fun pathfinderSearchTracksVariables(query: String, limit: Int = 5): JSONObject =
            JSONObject()
                .put("searchTerm", query)
                .put("offset", 0)
                .put("limit", limit.coerceIn(1, 20))
                .put("numberOfTopResults", limit.coerceIn(1, 20))
                .put("includeAudiobooks", false)
                .put("includePreReleases", false)

        internal fun assistedCurationSearchVariables(query: String, limit: Int = 3): JSONObject =
            JSONObject()
                .put("term", query)
                .put("offset", 0)
                .put("limit", limit.coerceIn(1, 20))
                .put("numberOfTopResults", limit.coerceIn(1, 20))

        internal fun pathfinderSearchGetUrl(
            operationName: String,
            variables: JSONObject,
            sha256Hash: String,
        ): HttpUrl {
            val extensions = JSONObject().put(
                "persistedQuery",
                JSONObject()
                    .put("version", 1)
                    .put("sha256Hash", sha256Hash),
            )
            return PATHFINDER_URL.toHttpUrl().newBuilder()
                .addQueryParameter("operationName", operationName)
                .addQueryParameter("variables", variables.toString())
                .addQueryParameter("extensions", extensions.toString())
                .build()
        }

        internal fun spotifySeedQueries(title: String, artist: String): List<String> {
            val cleanTitle = title.replace(CLEAN_SEED_TITLE_REGEX, "").trim()
            val primaryArtist = artist.split(", ", " • ").firstOrNull()?.trim().orEmpty().ifBlank { artist.trim() }
            val cleaned = "$cleanTitle $primaryArtist".trim()
            val raw = "$title $artist".trim()
            return buildList {
                if (cleaned.isNotBlank()) add(cleaned)
                if (raw.isNotBlank() && raw != cleaned) add(raw)
            }
        }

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

        internal fun pathfinderSearchPayload(query: String, sha256Hash: String, limit: Int = 5): JSONObject =
            JSONObject()
                .put("operationName", SpotifyWebPlayer.SEARCH_OPERATION)
                .put(
                    "variables",
                    JSONObject()
                        .put("term", query)
                        .put("offset", 0)
                        .put("limit", limit.coerceIn(1, 20))
                        .put("numberOfTopResults", limit.coerceIn(1, 20)),
                )
                .put(
                    "extensions",
                    JSONObject().put(
                        "persistedQuery",
                        JSONObject()
                            .put("version", 1)
                            .put("sha256Hash", sha256Hash),
                    ),
                )

        internal fun spotifyQueryRequest(payload: JSONObject, personalToken: String, clientToken: String?): Request {
            return Request.Builder()
                .url(PATHFINDER_URL)
                .header("Authorization", "Bearer $personalToken")
                .apply { if (!clientToken.isNullOrBlank()) header("Client-Token", clientToken) }
                .header("App-platform", "WebPlayer")
                .header("Origin", SPOTIFY_ORIGIN)
                .header("Referer", "$SPOTIFY_ORIGIN/")
                .header("User-Agent", USER_AGENT)
                .header("Accept", "application/json")
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()
        }

        private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
        private const val SPOTIFY_ORIGIN = "https://open.spotify.com"
        private const val SEED_RECOMMENDATION_LIMIT = 30
        private const val SEED_REQUEST_SPACING_MS = 300L
        private const val SEARCH_TRACKS_OPERATION = "searchTracks"
        private const val FALLBACK_SEARCH_TRACKS_HASH = "bc1ca2fcd0ba1013a0fc88e6cc4f190af501851e3dafd3e1ef85840297694428"
        private val CLEAN_SEED_TITLE_REGEX = Regex(
            """\s*[\(\[](?:feat\.?|ft\.?|official|video|audio|remastered|lyric|lyrics|hd|4k)[^\)\]]*[\)\]]""",
            RegexOption.IGNORE_CASE,
        )
        private const val PATHFINDER_URL = "https://api-partner.spotify.com/pathfinder/v1/query"
        private const val FALLBACK_HASH_PROFILE_ATTRIBUTES = "08ffb4730af3746e04a8301396f20875dbbce10c75243803091a9274eacc8ac0"
        private const val HASH_FETCH_PLAYLIST = "21ea11a6ac75a5f3e01fd365d29c18e0a4a8b7dc09f89bbb5d73910190c6acaf"
        private const val HASH_LIBRARY_V3 = "390c78e5b951029bad359785e69b07b536a509c581cbcd0aded5e5067f187455"
        private const val HASH_FETCH_LIBRARY_TRACKS = "087278b20b743578a6262c2b0b4bcd20d879c503cc359a2285baf083ef944240"
        private const val USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"
    }
}



internal class SpotifyTrackIdCache(
    private val maxEntries: Int = 128,
    private val ttlMs: Long = 6L * 60L * 60L * 1000L,
    private val clockMs: () -> Long = System::currentTimeMillis,
) {
    private data class Entry(val trackId: String, val durationMs: Long, val cachedAtMs: Long)

    private val entries = object : LinkedHashMap<String, Entry>(maxEntries, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Entry>?): Boolean =
            size > maxEntries
    }

    private fun baseKey(title: String, artist: String): String =
        SpotifySeedKey.from(title, artist, durationMs = 0L).substringBeforeLast('|')

    @Synchronized
    fun get(title: String, artist: String, durationMs: Long): String? {
        val key = baseKey(title, artist)
        if (key == "|") return null
        val entry = entries[key] ?: return null
        if (clockMs() - entry.cachedAtMs >= ttlMs) {
            entries.remove(key)
            return null
        }
        val durationsCompatible = durationMs <= 0L || entry.durationMs <= 0L ||
            kotlin.math.abs(durationMs - entry.durationMs) <= DURATION_TOLERANCE_MS
        return if (durationsCompatible) entry.trackId else null
    }

    @Synchronized
    fun put(title: String, artist: String, durationMs: Long, trackId: String) {
        val cleanId = trackId.removePrefix("spotify:track:").trim()
        val key = baseKey(title, artist)
        if (cleanId.isBlank() || key == "|") return
        val existing = entries[key]
        val storedDuration = when {
            durationMs > 0L -> durationMs
            existing != null && existing.trackId == cleanId -> existing.durationMs
            else -> 0L
        }
        entries[key] = Entry(cleanId, storedDuration, clockMs())
    }

    private companion object {
        const val DURATION_TOLERANCE_MS = 5_000L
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

internal fun JSONObject.spotifyPlaylistCount(): Int? {
    fun JSONObject.count(field: String) = optInt(field, -1).takeIf { it >= 0 }
    val tracks = optJSONObject("tracks")
    return optJSONObject("content")?.count("totalCount")
        ?: tracks?.count("totalCount")
        ?: tracks?.count("total")
        ?: count("totalCount")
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


internal fun matchSpotifySeedCandidate(
    wanted: SpotifyParsedTrack,
    candidates: List<SpotifyCandidate<MixTrack>>,
): SpotifyCandidate<MixTrack>? {
    if (candidates.isEmpty()) return null
    SpotifyTrackMatcher.best(wanted, candidates)?.let { return it }

    val cleanWantedTitle = wanted.title
        .replace(Regex("""\s*[\(\[](?:feat\.?|ft\.?|official|video|audio|remastered|lyric|lyrics|hd|4k)[^\)\]]*[\)\]]""", RegexOption.IGNORE_CASE), "")
        .trim()
        .lowercase()
    val wantedTitleNorm = cleanWantedTitle.replace(Regex("[^\\p{L}\\p{N}]"), "")
    val wantedArtists = wanted.artist.split(", ", " • ")
        .map { it.trim().lowercase().replace(Regex("[^\\p{L}\\p{N}]"), "") }
        .filter { it.isNotBlank() }

    val plausible = candidates.filter { cand ->
        if (cand.id.isBlank()) return@filter false
        val candTitleNorm = cand.title.lowercase().replace(Regex("[^\\p{L}\\p{N}]"), "")
        val titleOk = wantedTitleNorm.isNotBlank() && (
            candTitleNorm == wantedTitleNorm ||
                candTitleNorm.contains(wantedTitleNorm) ||
                wantedTitleNorm.contains(candTitleNorm)
            )
        if (!titleOk) return@filter false
        if (wantedArtists.isEmpty()) return@filter true
        val candArtists = cand.artists.map { it.lowercase().replace(Regex("[^\\p{L}\\p{N}]"), "") }
            .filter { it.isNotBlank() }
        wantedArtists.any { wa -> candArtists.any { ca -> ca == wa || ca.contains(wa) || wa.contains(ca) } }
    }
    if (plausible.isEmpty()) return null
    if (wanted.durationMs > 0L) {
        return plausible.minByOrNull { cand ->
            val sec = cand.durationSeconds
            if (sec != null && sec > 0) kotlin.math.abs(sec * 1000L - wanted.durationMs) else Long.MAX_VALUE
        }?.takeIf { cand ->
            val sec = cand.durationSeconds
            sec == null || sec <= 0 || kotlin.math.abs(sec * 1000L - wanted.durationMs) <= 60_000L
        } ?: plausible.firstOrNull()
    }
    return plausible.firstOrNull()
}

internal fun JSONObject.pathfinderSearchTracks(operationName: String = "pathfinder"): List<SpotifyCandidate<MixTrack>> {
    val dataObj = optJSONObject("data")
    val searchV2 = dataObj?.optJSONObject("searchV2")
    val rows = searchV2
        ?.optJSONObject("tracksV2")
        ?.optJSONArray("items")
    if (rows == null || rows.length() == 0) {
        val firstError = optJSONArray("errors")?.optJSONObject(0)?.optString("message").orEmpty()
        val dataKeys = dataObj?.keys()?.asSequence()?.toList().orEmpty()
        val searchKeys = searchV2?.keys()?.asSequence()?.toList().orEmpty()
        Timber.w(
            "SpotifySeed: empty pathfinder %s result | error=%s | dataKeys=%s | searchV2Keys=%s",
            operationName,
            firstError.ifBlank { "none" },
            dataKeys,
            searchKeys,
        )
        return emptyList()
    }
    return (0 until rows.length()).mapNotNull { index ->
        val row = rows.optJSONObject(index) ?: return@mapNotNull null
        val data = row.optJSONObject("item")?.optJSONObject("data")
            ?: row.optJSONObject("data")
            ?: return@mapNotNull null
        val uri = data.optString("uri")
        if (uri.isNotBlank() && !uri.contains(":track:")) return@mapNotNull null
        if (data.optString("__typename") in setOf("LocalTrack", "Episode")) return@mapNotNull null
        val idFromUri = if (uri.contains(":track:")) uri.substringAfterLast(":track:") else ""
        val id = data.optString("id", "").ifBlank { idFromUri }.trim()
        val title = data.optString("name", "").trim()
        val artistItems = data.optJSONObject("artists")?.optJSONArray("items") ?: return@mapNotNull null
        val artists = (0 until artistItems.length()).mapNotNull { i ->
            val artist = artistItems.optJSONObject(i) ?: return@mapNotNull null
            (artist.optJSONObject("profile") ?: artist).optString("name", "").trim().takeIf(String::isNotBlank)
        }
        if (id.isBlank() || title.isBlank() || artists.isEmpty()) return@mapNotNull null
        val durationObj = data.optJSONObject("duration") ?: data.optJSONObject("trackDuration")
        val durationMs = durationObj?.optLong("totalMilliseconds", 0L) ?: 0L
        SpotifyCandidate(
            id,
            title,
            artists,
            durationMs.takeIf { it > 0 }?.let { (it / 1000).toInt() },
            MixTrack(title, artists.joinToString(", "), durationMs = durationMs.coerceAtLeast(0L)),
        )
    }
}

internal fun JSONObject.radioTracks(source: String = "radio"): List<SpotifyCandidate<MixTrack>> {
    val (rowsKey, rows) = sequenceOf(
        "tracks" to optJSONArray("tracks"),
        "items" to optJSONArray("items"),
        "mediaItems" to optJSONArray("mediaItems"),
        "data.tracks" to optJSONObject("data")?.optJSONArray("tracks"),
        "data.items" to optJSONObject("data")?.optJSONArray("items"),
    ).firstOrNull { (_, arr) -> arr != null && arr.length() > 0 } ?: (null to null)

    if (rows == null || rows.length() == 0) {
        val topKeys = keys().asSequence().toList()
        Timber.w("SpotifySeed: %s returned no track rows | topKeys=%s", source, topKeys)
        return emptyList()
    }

    val parsed = (0 until rows.length()).mapNotNull { index ->
        val row = rows.optJSONObject(index) ?: return@mapNotNull null
        val obj = row.optJSONObject("track")
            ?: row.optJSONObject("item")?.optJSONObject("data")
            ?: row
        val meta = obj.optJSONObject("metadata") ?: row.optJSONObject("metadata")
        val uri = obj.optString("uri").ifBlank { row.optString("uri") }
        if (uri.isNotBlank() && !uri.contains(":track:")) return@mapNotNull null
        val idFromUri = if (uri.contains(":track:")) uri.substringAfterLast(":track:") else ""
        val id = obj.optString("id", "").ifBlank { row.optString("id", "") }.ifBlank { idFromUri }.trim()

        val title = obj.optString("name")
            .ifBlank { obj.optString("title") }
            .ifBlank { meta?.optString("title").orEmpty() }
            .ifBlank { meta?.optString("name").orEmpty() }
            .trim()

        val artists = extractRadioArtists(obj, meta)
        if (id.isBlank() || title.isBlank() || artists.isEmpty()) return@mapNotNull null

        val durationMs = obj.optLong("duration_ms", obj.optLong("durationMs", 0L)).takeIf { it > 0L }
            ?: obj.optJSONObject("duration")?.optLong("totalMilliseconds", 0L)?.takeIf { it > 0L }
            ?: meta?.optString("duration")?.toLongOrNull()?.takeIf { it > 0L }
            ?: meta?.optLong("duration_ms", meta.optLong("duration", 0L))?.takeIf { it > 0L }
            ?: 0L

        val imageUrl = extractRadioImageUrl(obj, meta)

        SpotifyCandidate(
            id,
            title,
            artists,
            durationMs.takeIf { it > 0L }?.let { (it / 1000L).toInt() },
            MixTrack(
                name = title,
                artist = artists.joinToString(", "),
                imageUrl = imageUrl,
                durationMs = durationMs.coerceAtLeast(0L),
                spotifyTrackId = id,
            ),
        )
    }

    if (parsed.isEmpty()) {
        val firstRow = rows.optJSONObject(0)
        val firstKeys = firstRow?.keys()?.asSequence()?.toList().orEmpty()
        val metaObj = firstRow?.optJSONObject("metadata") ?: firstRow?.optJSONObject("track")?.optJSONObject("metadata")
        val metaKeys = metaObj?.keys()?.asSequence()?.toList().orEmpty()
        val sampleUriType = firstRow?.optString("uri").orEmpty().substringBeforeLast(':', missingDelimiterValue = "")
        Timber.w(
            "SpotifySeed: %s parsed 0/%d rows | rowsKey=%s | firstKeys=%s | metaKeys=%s | uriPrefix=%s",
            source,
            rows.length(),
            rowsKey,
            firstKeys,
            metaKeys,
            sampleUriType.ifBlank { "none" },
        )
    }

    return parsed
}

private fun extractRadioArtists(obj: JSONObject, meta: JSONObject?): List<String> {
    obj.optJSONArray("artists")?.let { arr ->
        val names = (0 until arr.length()).mapNotNull { i ->
            val elem = arr.opt(i)
            when (elem) {
                is JSONObject -> (elem.optJSONObject("profile") ?: elem)
                    .optString("name", "")
                    .trim()
                    .takeIf(String::isNotBlank)
                is String -> elem.trim().takeIf(String::isNotBlank)
                else -> null
            }
        }
        if (names.isNotEmpty()) return names
    }
    obj.optJSONObject("artists")?.optJSONArray("items")?.let { arr ->
        val names = (0 until arr.length()).mapNotNull { i ->
            val item = arr.optJSONObject(i) ?: return@mapNotNull null
            (item.optJSONObject("profile") ?: item)
                .optString("name", "")
                .trim()
                .takeIf(String::isNotBlank)
        }
        if (names.isNotEmpty()) return names
    }
    meta?.optJSONArray("artists")?.let { arr ->
        val names = (0 until arr.length()).mapNotNull { i ->
            val elem = arr.opt(i)
            when (elem) {
                is JSONObject -> elem.optString("name", "").trim().takeIf(String::isNotBlank)
                is String -> elem.trim().takeIf(String::isNotBlank)
                else -> null
            }
        }
        if (names.isNotEmpty()) return names
    }
    val metaArtistNames = buildList {
        meta?.optString("artist_name")?.trim()?.takeIf(String::isNotBlank)?.let(::add)
        for (i in 1..4) {
            meta?.optString("artist_name:$i")?.trim()?.takeIf(String::isNotBlank)?.let(::add)
        }
    }
    if (metaArtistNames.isNotEmpty()) return metaArtistNames
    return listOfNotNull(
        obj.optString("artist").trim().takeIf(String::isNotBlank),
        obj.optString("artistName").trim().takeIf(String::isNotBlank),
    )
}

private fun normalizeSpotifyImageUrl(raw: String?): String {
    val value = raw?.trim().orEmpty()
    if (value.isBlank() || value == "null") return ""
    if (value.startsWith("https://") || value.startsWith("http://")) return value
    if (value.startsWith("spotify:image:")) {
        val hex = value.removePrefix("spotify:image:").trim()
        if (hex.isNotBlank()) return "https://i.scdn.co/image/$hex"
    }
    return ""
}

private fun extractRadioImageUrl(obj: JSONObject, meta: JSONObject?): String {
    obj.optJSONObject("album")?.optJSONArray("images")?.let { images ->
        var bestUrl = ""
        var bestWidth = -1
        for (i in 0 until images.length()) {
            val img = images.optJSONObject(i) ?: continue
            val url = normalizeSpotifyImageUrl(img.optString("url"))
            if (url.isBlank()) continue
            val w = img.optInt("width", 0)
            if (w >= bestWidth) {
                bestWidth = w
                bestUrl = url
            }
        }
        if (bestUrl.isNotBlank()) return bestUrl
    }
    obj.optJSONObject("albumOfTrack")?.optJSONObject("coverArt")?.optJSONArray("sources")?.let { sources ->
        val src = (0 until sources.length()).mapNotNull { sources.optJSONObject(it) }
            .maxByOrNull { it.optInt("width", 0) }
            ?.optString("url")
        normalizeSpotifyImageUrl(src).takeIf { it.isNotBlank() }?.let { return it }
    }
    for (key in listOf("image_xlarge_url", "image_large_url", "image_url", "image_small_url")) {
        normalizeSpotifyImageUrl(meta?.optString(key)).takeIf { it.isNotBlank() }?.let { return it }
    }
    return ""
}

internal fun parseSpotifyCanvasUrl(root: JSONObject): String? {
    if ((root.optJSONArray("errors")?.length() ?: 0) > 0) return null
    val canvas = root.optJSONObject("data")
        ?.optJSONObject("trackUnion")
        ?.optJSONObject("canvas")
        ?: return null
    val type = canvas.optString("type").trim()
    if (type.isNotBlank() && type.equals("IMAGE", ignoreCase = true)) return null
    return canvas.optString("url")
        .trim()
        .takeIf { it.startsWith("https://") }
}

internal fun parseSpotifyColorLyrics(root: JSONObject): String? {
    val lyrics = root.optJSONObject("lyrics") ?: return null
    val syncType = lyrics.optString("syncType")
    val lines = lyrics.optJSONArray("lines") ?: return null
    if (lines.length() == 0) return null
    return if (syncType.equals("LINE_SYNCED", ignoreCase = true)) {
        buildList {
            for (i in 0 until lines.length()) {
                val obj = lines.optJSONObject(i) ?: continue
                val startMs = obj.optString("startTimeMs").toLongOrNull()?.coerceAtLeast(0L) ?: continue
                val words = obj.optString("words").trim()
                val minutes = startMs / 60_000L
                val seconds = (startMs % 60_000L) / 1_000L
                val hundredths = (startMs % 1_000L) / 10L
                val stamp = String.format(java.util.Locale.US, "[%02d:%02d.%02d]", minutes, seconds, hundredths)
                add("$stamp$words")
            }
        }.joinToString("\n").takeIf { it.isNotBlank() }
    } else {
        buildList {
            for (i in 0 until lines.length()) {
                val obj = lines.optJSONObject(i) ?: continue
                val words = obj.optString("words").trim()
                if (words.isNotBlank()) add(words)
            }
        }.joinToString("\n").takeIf { it.isNotBlank() }
    }
}
