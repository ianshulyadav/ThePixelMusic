package com.unshoo.pixelmusic.data.spotify

import com.unshoo.pixelmusic.data.listenbrainz.MixTrack
import com.unshoo.pixelmusic.data.model.Song
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class SpotifySeedPolicyTest {

    private fun fakeSong(id: String, title: String = "Track $id", artist: String = "Artist $id") =
        Song(
            id = "youtube_$id",
            title = title,
            artist = artist,
            artistId = 1L,
            album = "YouTube Music",
            albumId = 1L,
            path = "",
            contentUriString = "youtube://$id",
            albumArtUriString = null,
            duration = 180_000L,
            mimeType = "audio/webm",
            bitrate = 160_000,
            sampleRate = 48_000,
        )

    private fun okResponse(url: String, code: Int, retryAfter: String? = null): Response =
        Response.Builder()
            .request(Request.Builder().url(url).build())
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message("HTTP $code")
            .apply { if (retryAfter != null) header("Retry-After", retryAfter) }
            .body("{}".toResponseBody("application/json".toMediaType()))
            .build()

    @Test
    fun webPlayerHeadersAndUrlsIncludeClientTokenWhenAvailable() {
        val searchUrl = SpotifyAccountRepository.spotifySearchUrl("Blinding Lights", "The Weeknd")
        assertEquals("https", searchUrl.scheme)
        assertEquals("api.spotify.com", searchUrl.host)
        assertEquals("/v1/search", searchUrl.encodedPath)
        assertEquals("track", searchUrl.queryParameter("type"))
        assertEquals("5", searchUrl.queryParameter("limit"))

        val searchReq = SpotifyAccountRepository.spotifyWebRequest(searchUrl, "tok-123", "client-456")
        assertEquals("Bearer tok-123", searchReq.header("Authorization"))
        assertEquals("WebPlayer", searchReq.header("App-platform"))
        assertEquals("https://open.spotify.com", searchReq.header("Origin"))
        assertEquals("https://open.spotify.com/", searchReq.header("Referer"))
        assertEquals("client-456", searchReq.header("Client-Token"))
        assertEquals("application/json", searchReq.header("Accept"))

        val noClientTokenReq = SpotifyAccountRepository.spotifyWebRequest(searchUrl, "tok-123", null)
        assertNull(noClientTokenReq.header("Client-Token"))
        assertEquals("WebPlayer", noClientTokenReq.header("App-platform"))

        val apolloUrl = SpotifyAccountRepository.spotifyApolloRadioUrl("spotify:track:abc123", limit = 20)
        assertEquals("spclient.wg.spotify.com", apolloUrl.host)
        assertEquals("/radio-apollo/v3/stations/spotify:track:abc123", apolloUrl.encodedPath)
        assertEquals("20", apolloUrl.queryParameter("count"))
        assertEquals("true", apolloUrl.queryParameter("autoplay"))

        val recsUrl = SpotifyAccountRepository.spotifyRecommendationsUrl("spotify:track:abc123", limit = 20)
        assertEquals("api.spotify.com", recsUrl.host)
        assertEquals("/v1/recommendations", recsUrl.encodedPath)
        assertEquals("abc123", recsUrl.queryParameter("seed_tracks"))
        assertEquals("20", recsUrl.queryParameter("limit"))
    }

    @Test
    fun cacheHitMakesZeroSpotifyRequestsAndExpiresAfter24Hours() = runBlocking {
        var nowMs = 1_000_000L
        var persisted: Map<String, SpotifySeedCacheEntry> = emptyMap()
        val diskStore = object : SpotifySeedDiskStore {
            override fun load() = persisted
            override fun save(entries: Map<String, SpotifySeedCacheEntry>) {
                persisted = entries
            }
        }
        val policy = SpotifySeedPolicy(clockMs = { nowMs }, diskStore = diskStore)
        var remoteCalls = 0
        val sampleTracks = listOf(MixTrack("Song B", "Artist B", durationMs = 200_000L))

        val first = policy.seed(
            title = "My Song - Live",
            artist = "The Artist",
            durationMs = 180_500L,
            trigger = SpotifySeedTrigger.EXPLICIT_SEARCH_PLAY,
            seedingEnabled = true,
            isConnected = true,
            isCooldownActive = false,
            isLibrarySyncActive = false,
        ) {
            remoteCalls++
            SpotifySeedResult("seed123", sampleTracks)
        }
        assertTrue(first is SpotifySeedFetchOutcome.Seeded && !first.fromCache)
        assertEquals(1, remoteCalls)
        assertEquals("theartist|mysonglive|180", SpotifySeedKey.from("My Song (Live)", "The Artist", 180_999L))

        // Replay with equivalent normalized title/artist/durationSec within 24h -> 0 remote calls.
        nowMs += 60_000L
        val cached = policy.seed(
            title = "My Song (Live)",
            artist = "the artist",
            durationMs = 180_900L,
            trigger = SpotifySeedTrigger.EXPLICIT_SEARCH_PLAY,
            seedingEnabled = true,
            isConnected = true,
            isCooldownActive = false,
            isLibrarySyncActive = false,
        ) {
            remoteCalls++
            SpotifySeedResult("seed999", emptyList())
        }
        assertTrue(cached is SpotifySeedFetchOutcome.Seeded && cached.fromCache)
        assertEquals("seed123", (cached as SpotifySeedFetchOutcome.Seeded).entry.spotifySeedTrackId)
        assertEquals(1, remoteCalls)

        // Fresh policy instance restores entry from disk store with 0 remote calls.
        val restartedPolicy = SpotifySeedPolicy(clockMs = { nowMs }, diskStore = diskStore)
        val fromDisk = restartedPolicy.getCached("My Song (Live)", "The Artist", 180_000L)
        assertNotNull(fromDisk)
        assertEquals("seed123", fromDisk?.spotifySeedTrackId)

        // After 24h TTL -> expires and refetches.
        nowMs += SpotifySeedPolicy.DEFAULT_TTL_MS
        assertNull(policy.getCached("My Song (Live)", "The Artist", 180_000L))
        val refreshed = policy.seed(
            title = "My Song (Live)",
            artist = "The Artist",
            durationMs = 180_000L,
            trigger = SpotifySeedTrigger.EXPLICIT_SEARCH_PLAY,
            seedingEnabled = true,
            isConnected = true,
            isCooldownActive = false,
            isLibrarySyncActive = false,
        ) {
            remoteCalls++
            SpotifySeedResult("seed456", sampleTracks)
        }
        assertTrue(refreshed is SpotifySeedFetchOutcome.Seeded && !refreshed.fromCache)
        assertEquals(2, remoteCalls)
    }

    @Test
    fun enforcesSingleFlightMinimumSpacingAndLowQueueThreshold() = runBlocking {
        var nowMs = 10_000L
        val policy = SpotifySeedPolicy(
            minExplicitSpacingMs = 5_000L,
            minRefillSpacingMs = 30_000L,
            refillMaxRemaining = 2,
            clockMs = { nowMs },
        )

        // Refill rejected when queue has > 2 tracks remaining.
        var calls = 0
        val notLow = policy.seed(
            title = "A",
            artist = "X",
            durationMs = 180_000L,
            trigger = SpotifySeedTrigger.QUEUE_REFILL,
            seedingEnabled = true,
            isConnected = true,
            isCooldownActive = false,
            isLibrarySyncActive = false,
            remainingUpcoming = 3,
        ) {
            calls++
            SpotifySeedResult("s1", listOf(MixTrack("B", "Y")))
        }
        assertEquals(SpotifySeedFetchOutcome.Skipped("queue_not_low"), notLow)
        assertEquals(0, calls)

        // Single-flight blocks a concurrent uncached request.
        val gate = CompletableDeferred<SpotifySeedResult?>()
        val firstDeferred = async {
            policy.seed(
                title = "A",
                artist = "X",
                durationMs = 180_000L,
                trigger = SpotifySeedTrigger.START_MIX,
                seedingEnabled = true,
                isConnected = true,
                isCooldownActive = false,
                isLibrarySyncActive = false,
            ) {
                calls++
                gate.await()
            }
        }
        while (calls == 0) kotlinx.coroutines.yield()
        val concurrent = policy.seed(
            title = "B",
            artist = "Y",
            durationMs = 180_000L,
            trigger = SpotifySeedTrigger.START_MIX,
            seedingEnabled = true,
            isConnected = true,
            isCooldownActive = false,
            isLibrarySyncActive = false,
        ) {
            calls++
            SpotifySeedResult("s2", listOf(MixTrack("C", "Z")))
        }
        assertEquals(SpotifySeedFetchOutcome.Skipped("in_flight"), concurrent)
        gate.complete(SpotifySeedResult("s1", listOf(MixTrack("R1", "Artist1"))))
        assertTrue(firstDeferred.await() is SpotifySeedFetchOutcome.Seeded)
        assertEquals(1, calls)

        // Minimum spacing blocks rapid explicit seed for a different track.
        nowMs += 2_000L
        assertEquals(3_000L, policy.remainingRemoteSpacingMs(SpotifySeedTrigger.EXPLICIT_SEARCH_PLAY))
        assertEquals(28_000L, policy.remainingRemoteSpacingMs(SpotifySeedTrigger.QUEUE_REFILL))
        val spaced = policy.seed(
            title = "C",
            artist = "Z",
            durationMs = 180_000L,
            trigger = SpotifySeedTrigger.EXPLICIT_SEARCH_PLAY,
            seedingEnabled = true,
            isConnected = true,
            isCooldownActive = false,
            isLibrarySyncActive = false,
        ) {
            calls++
            SpotifySeedResult("s3", listOf(MixTrack("R2", "Artist2")))
        }
        assertEquals(SpotifySeedFetchOutcome.Skipped("min_spacing"), spaced)
        assertEquals(1, calls)

        // Library sync active blocks seeding cleanly.
        nowMs += 60_000L
        val busySync = policy.seed(
            title = "C",
            artist = "Z",
            durationMs = 180_000L,
            trigger = SpotifySeedTrigger.QUEUE_REFILL,
            seedingEnabled = true,
            isConnected = true,
            isCooldownActive = false,
            isLibrarySyncActive = true,
            remainingUpcoming = 1,
        ) {
            calls++
            SpotifySeedResult("s3", listOf(MixTrack("R2", "Artist2")))
        }
        assertEquals(SpotifySeedFetchOutcome.Skipped("library_sync_active"), busySync)
        assertEquals(1, calls)
    }

    @Test
    fun checkSpotifyResponseHardStopsOn401_403_429AndHonorsRetryAfter() = runBlocking {
        val prefs = mockk<SpotifyPreferences>(relaxed = true)
        coEvery { prefs.deferSpotifyUntil(any()) } returns Unit

        for (code in listOf(401, 403)) {
            val thrown = try {
                prefs.checkSpotifyResponse(okResponse("https://api.spotify.com/v1/search", code))
                null
            } catch (e: SpotifySyncStopped) {
                e
            }
            assertNotNull(thrown)
            assertTrue(thrown!!.isHardStop)
            assertEquals(code, thrown.statusCode)
        }

        val before = System.currentTimeMillis()
        val rateLimited = try {
            prefs.checkSpotifyResponse(okResponse("https://api.spotify.com/v1/recommendations", 429, retryAfter = "120"))
            null
        } catch (e: SpotifySyncStopped) {
            e
        }
        assertNotNull(rateLimited)
        assertTrue(rateLimited!!.isHardStop)
        assertEquals(429, rateLimited.statusCode)
        coVerify(exactly = 1) { prefs.deferSpotifyUntil(match { it >= before + 119_000L }) }
    }

    @Test
    fun apolloFallsBackOnceOnEmptyOrNonAuthFailureButAbortsOnHardStop() = runBlocking {
        val recsTrack = MixTrack("Rec Track", "Rec Artist")
        val apolloTrack = MixTrack("Apollo Track", "Apollo Artist")

        // 1. Non-empty apollo -> no fallback.
        var webCalls = 0
        val fromApollo = fetchSpotifyRecommendationsWithFallback(
            seedTrackId = "spotify:track:seed1",
            apolloRadio = { listOf(apolloTrack) },
            webRecommendations = {
                webCalls++
                listOf(recsTrack)
            },
        )
        assertEquals(listOf(apolloTrack), fromApollo)
        assertEquals(0, webCalls)

        // 2. Empty apollo -> single fallback to /v1/recommendations.
        webCalls = 0
        val fromEmptyFallback = fetchSpotifyRecommendationsWithFallback(
            seedTrackId = "seed1",
            apolloRadio = { emptyList() },
            webRecommendations = {
                webCalls++
                listOf(recsTrack)
            },
        )
        assertEquals(listOf(recsTrack), fromEmptyFallback)
        assertEquals(1, webCalls)

        // 3. Non-401/403/429 failure -> single fallback to /v1/recommendations.
        webCalls = 0
        val fromTransientFallback = fetchSpotifyRecommendationsWithFallback(
            seedTrackId = "seed1",
            apolloRadio = { throw SpotifySyncStopped("Unavailable", statusCode = 502, isHardStop = false) },
            webRecommendations = {
                webCalls++
                listOf(recsTrack)
            },
        )
        assertEquals(listOf(recsTrack), fromTransientFallback)
        assertEquals(1, webCalls)

        // 3b. Apollo returned HTTP 200 with 0 parsed tracks (allowFallback = false) -> skips /v1/recommendations to avoid 429.
        webCalls = 0
        val skippedAfter200 = fetchSpotifyRecommendationsWithFallback(
            seedTrackId = "seed1",
            apolloRadio = { emptyList() },
            webRecommendations = {
                webCalls++
                listOf(recsTrack)
            },
            allowFallback = { false },
        )
        assertTrue(skippedAfter200.isEmpty())
        assertEquals(0, webCalls)

        // 4. Hard-stop (401/403/429) -> aborts immediately without calling /v1/recommendations.
        for (code in listOf(401, 403, 429)) {
            webCalls = 0
            val thrown = try {
                fetchSpotifyRecommendationsWithFallback(
                    seedTrackId = "seed1",
                    apolloRadio = { throw SpotifySyncStopped("Stop", statusCode = code, isHardStop = true) },
                    webRecommendations = {
                        webCalls++
                        listOf(recsTrack)
                    },
                )
                null
            } catch (e: SpotifySyncStopped) {
                e
            }
            assertNotNull(thrown)
            assertEquals(code, thrown?.statusCode)
            assertEquals(0, webCalls)
        }
    }

    @Test
    fun lazySequentialBatchUsesCacheSkipsDelayAndStopsOnYoutubeCooldown() = runBlocking {
        val tracks = (1..10).map { MixTrack("Song $it", "Artist $it", durationMs = 180_000L) }
        val delays = mutableListOf<Long>()
        val searched = mutableListOf<String>()
        val matched = mutableListOf<String>()

        // Batch of 4 where track 1 is cached -> 0 delay for track 1, 450ms for tracks 2..4, tracks 5..10 untouched.
        val res = resolveSeedBatchSequentially(
            tracks = tracks,
            batchSize = 4,
            delayMs = 450L,
            isYoutubeCooldownBlocked = { false },
            lookupCached = { if (it.name == "Song 1") fakeSong("1") else null },
            searchYoutube = {
                searched.add(it.name)
                fakeSong(it.name.removePrefix("Song "))
            },
            onYoutubeBlocked = { _, _ -> },
            onMatched = { _, song -> matched.add(song.id) },
            delayFn = { delays.add(it) },
        )
        assertFalse(res.blockedByYoutubeCooldown)
        assertEquals(4, res.songs.size)
        assertEquals(4, res.consumedCount)
        assertEquals(listOf("Song 2", "Song 3", "Song 4"), searched)
        assertEquals(listOf(450L, 450L, 450L), delays)
        assertEquals(listOf("youtube_2", "youtube_3", "youtube_4"), matched)

        // Pre-existing YouTube cooldown -> 0 searches.
        var cooldownSearches = 0
        val alreadyBlocked = resolveSeedBatchSequentially(
            tracks = tracks,
            isYoutubeCooldownBlocked = { true },
            lookupCached = { null },
            searchYoutube = {
                cooldownSearches++
                fakeSong("x")
            },
            onYoutubeBlocked = { _, _ -> },
            onMatched = { _, _ -> },
            delayFn = {},
        )
        assertTrue(alreadyBlocked.blockedByYoutubeCooldown)
        assertEquals(0, cooldownSearches)
        assertTrue(alreadyBlocked.songs.isEmpty())

        // Mid-batch HTTP 429 records cooldown and aborts immediately.
        val recordedBlocks = mutableListOf<Pair<Int, String?>>()
        var midBatchSearches = 0
        val midBlocked = resolveSeedBatchSequentially(
            tracks = tracks,
            batchSize = 4,
            isYoutubeCooldownBlocked = { false },
            lookupCached = { null },
            searchYoutube = {
                midBatchSearches++
                if (midBatchSearches == 2) throw YoutubeSearchBlockedException(429, "900")
                fakeSong(it.name.removePrefix("Song "))
            },
            onYoutubeBlocked = { code, retryAfter -> recordedBlocks.add(code to retryAfter) },
            onMatched = { _, _ -> },
            delayFn = {},
        )
        assertTrue(midBlocked.blockedByYoutubeCooldown)
        assertEquals(2, midBatchSearches)
        assertEquals(listOf(429 to "900"), recordedBlocks)
        assertEquals(1, midBlocked.songs.size)
    }

    @Test
    fun pathfinderSeedLookupParsesTracksAndFallsBackOnlyOnNonAuthFailure() = runBlocking {
        val sampleJson = org.json.JSONObject(
            """
            {
              "data": {
                "searchV2": {
                  "tracksV2": {
                    "items": [
                      {
                        "item": {
                          "data": {
                            "uri": "spotify:episode:skipme",
                            "name": "Podcast",
                            "artists": {"items": [{"profile": {"name": "Host"}}]},
                            "duration": {"totalMilliseconds": 500000}
                          }
                        }
                      },
                      {
                        "item": {
                          "data": {
                            "uri": "spotify:track:pf123",
                            "name": "Guess It's Love",
                            "artists": {"items": [{"profile": {"name": "Balbir"}}]},
                            "duration": {"totalMilliseconds": 195000}
                          }
                        }
                      },
                      {
                        "data": {
                          "uri": "spotify:track:pf456",
                          "name": "Guess It's Love (Acoustic)",
                          "artists": {"items": [{"profile": {"name": "Balbir"}}]},
                          "duration": {"totalMilliseconds": 210000}
                        }
                      }
                    ]
                  }
                }
              }
            }
            """.trimIndent(),
        )
        val parsed = sampleJson.pathfinderSearchTracks("searchTracks")
        assertEquals(2, parsed.size)
        assertEquals("pf123", parsed[0].id)
        assertEquals("pf456", parsed[1].id)
        assertEquals("Guess It's Love", parsed[0].title)
        assertEquals(listOf("Balbir"), parsed[0].artists)
        assertEquals(195, parsed[0].durationSeconds)
        assertEquals(195_000L, parsed[0].value.durationMs)

        // Two-step query cleaning matches LastWave.
        assertEquals(
            listOf("Blinding Lights The Weeknd", "Blinding Lights (Official Video) The Weeknd, Daft Punk"),
            SpotifyAccountRepository.spotifySeedQueries("Blinding Lights (Official Video)", "The Weeknd, Daft Punk"),
        )

        // GET URLs for searchTracks and assistedCurationSearch use matching variable names/limits.
        val searchTracksVars = SpotifyAccountRepository.pathfinderSearchTracksVariables("Blinding Lights The Weeknd")
        assertEquals("Blinding Lights The Weeknd", searchTracksVars.getString("searchTerm"))
        assertEquals(5, searchTracksVars.getInt("limit"))
        assertFalse(searchTracksVars.getBoolean("includeAudiobooks"))
        assertFalse(searchTracksVars.getBoolean("includePreReleases"))
        val getUrl = SpotifyAccountRepository.pathfinderSearchGetUrl("searchTracks", searchTracksVars, "a".repeat(64))
        assertEquals("/pathfinder/v1/query", getUrl.encodedPath)
        assertEquals("searchTracks", getUrl.queryParameter("operationName"))

        val curationVars = SpotifyAccountRepository.assistedCurationSearchVariables("Blinding Lights The Weeknd")
        assertEquals("Blinding Lights The Weeknd", curationVars.getString("term"))
        assertEquals(3, curationVars.getInt("limit"))
        assertEquals(3, curationVars.getInt("numberOfTopResults"))

        // Fallback /v1/search omits Client-Token and web-player headers.
        val fallbackReq = SpotifyAccountRepository.spotifyFallbackSearchRequest(
            SpotifyAccountRepository.spotifySearchUrl("Blinding Lights The Weeknd"),
            "tok",
        )
        assertEquals("Bearer tok", fallbackReq.header("Authorization"))
        assertEquals("application/json", fallbackReq.header("Accept"))
        assertNull(fallbackReq.header("Client-Token"))
        assertNull(fallbackReq.header("App-platform"))
        assertNull(fallbackReq.header("Origin"))
        assertNull(fallbackReq.header("Referer"))

        // Slightly looser seed matcher picks closest duration on plausible title+artist match.
        val loosePick = matchSpotifySeedCandidate(
            com.unshoo.pixelmusic.data.playlist.SpotifyParsedTrack("Guess It's Love (Slowed)", "Balbir", 196_000L),
            parsed,
        )
        assertEquals("pf123", loosePick?.id)

        // 1. Pathfinder hit -> never calls v1/search fallback.
        var webCalls = 0
        assertEquals(
            "pf123",
            fetchSpotifySeedTrackIdWithFallback(
                pathfinderSearch = { "spotify:track:pf123" },
                webApiSearch = { webCalls++; "fallback" },
                allowFallback = { true },
            ),
        )
        assertEquals(0, webCalls)

        // 2. Pathfinder error / non-200 (allowFallback = false) -> skips v1/search to avoid 429.
        webCalls = 0
        assertNull(
            fetchSpotifySeedTrackIdWithFallback(
                pathfinderSearch = { null },
                webApiSearch = { webCalls++; "fallback" },
                allowFallback = { false },
            ),
        )
        assertEquals(0, webCalls)

        // 3. Pathfinder clean HTTP 200 with zero matches (allowFallback = true) -> falls back once to v1/search.
        webCalls = 0
        assertEquals(
            "fallback",
            fetchSpotifySeedTrackIdWithFallback(
                pathfinderSearch = { null },
                webApiSearch = { webCalls++; "fallback" },
                allowFallback = { true },
            ),
        )
        assertEquals(1, webCalls)

        // 4. Pathfinder hard stop (401/403/429) -> aborts immediately without calling v1/search.
        for (code in listOf(401, 403, 429)) {
            webCalls = 0
            val thrown = try {
                fetchSpotifySeedTrackIdWithFallback(
                    pathfinderSearch = { throw SpotifySyncStopped("stop", statusCode = code, isHardStop = true) },
                    webApiSearch = { webCalls++; "fallback" },
                    allowFallback = { true },
                )
                null
            } catch (e: SpotifySyncStopped) {
                e
            }
            assertNotNull(thrown)
            assertEquals(code, thrown?.statusCode)
            assertEquals(0, webCalls)
        }
    }

    @Test
    fun radioTracksParsesApolloMetadataAndWrappedTrackShapes() {
        val apolloPayload = org.json.JSONObject(
            """
            {
              "tracks": [
                {
                  "uri": "spotify:episode:skip",
                  "metadata": {"title": "Ep", "artist_name": "Host"}
                },
                {
                  "uri": "spotify:track:ap1",
                  "metadata": {
                    "title": "Tu Hai Kahan",
                    "artist_name": "AUR",
                    "artist_name:1": "Raffey",
                    "duration": "263000"
                  }
                },
                {
                  "track": {
                    "uri": "spotify:track:ap2",
                    "name": "Long Time No See",
                    "artists": [{"name": "Taimour Baig"}],
                    "duration_ms": 210000
                  }
                }
              ]
            }
            """.trimIndent(),
        )
        val parsed = apolloPayload.radioTracks(source = "radio-apollo")
        assertEquals(2, parsed.size)
        assertEquals("ap1", parsed[0].id)
        assertEquals("Tu Hai Kahan", parsed[0].title)
        assertEquals(listOf("AUR", "Raffey"), parsed[0].artists)
        assertEquals(263, parsed[0].durationSeconds)
        assertEquals(263_000L, parsed[0].value.durationMs)
        assertEquals("ap2", parsed[1].id)
        assertEquals("Long Time No See", parsed[1].title)
        assertEquals(listOf("Taimour Baig"), parsed[1].artists)
        assertEquals(210, parsed[1].durationSeconds)
    }

    @Test
    fun searchQueueNameDetectionMatchesOnlySearchSources() {
        assertTrue(isSearchQueueName("Search: blinding lights"))
        assertTrue(isSearchQueueName("Search Results"))
        assertTrue(isSearchQueueName("Recent searches"))
        assertFalse(isSearchQueueName("Library"))
        assertFalse(isSearchQueueName("Mix: Blinding Lights"))
        assertFalse(isSearchQueueName("Quick Picks"))
    }

    @Test
    fun singleSongSpotifySeedingAllowsGeneralSourcesAndSkipsPlaylistsAndMixes() {
        for (allowed in listOf(
            "",
            "Search: blinding lights",
            "Search Results",
            "Recent searches",
            "Library",
            "Feed",
            "Home",
            "Current Context",
            "Recently Played",
            "Recently added",
            "Most listened",
            "Speed Dial",
        )) {
            assertTrue("Expected seeding allowed for '$allowed'", shouldSeedSpotifyForSingleSong(allowed))
        }
        assertFalse(shouldSeedSpotifyForSingleSong("Library", playlistId = "PL123"))
        for (blocked in listOf(
            "Quick Picks",
            "Quick Picks Radio",
            "Quick Mix",
            "Your Mix",
            "Daily Mix",
            "Daily Mix 2",
            "Mix: Blinding Lights",
            "Chill Mix",
            "Asees Kaur Mix Radio",
            "My Playlist",
            "YouTube Music Playlist",
            "Liked Songs",
            "Favorites",
            "Downloads",
            "Podcast: Tech News",
        )) {
            assertFalse("Expected seeding blocked for '$blocked'", shouldSeedSpotifyForSingleSong(blocked))
        }
    }

    @Test
    fun resolveSeedTrackIdViaPathfinderTriesKnownHashBeforeFetchingBundles() = runBlocking {
        // 1. Known hash matches -> 0 bundle lookups.
        var liveLookups = 0
        val matched = resolveSeedTrackIdViaPathfinder(
            fallbackSearchTracksHash = "fallback-hash",
            trySearchTracks = { hash ->
                assertEquals("fallback-hash", hash)
                PathfinderOperationOutcome.Matched("seed123")
            },
            fetchLiveSearchTracksHash = { liveLookups++; "live-hash" },
            fetchLiveCurationHash = { liveLookups++; "curation-hash" },
            tryAssistedCuration = { error("should not run") },
        )
        assertEquals(PathfinderOperationOutcome.Matched("seed123"), matched)
        assertEquals(0, liveLookups)

        // 2. Clean HTTP 200 zero-match -> 0 bundle lookups.
        liveLookups = 0
        val zero = resolveSeedTrackIdViaPathfinder(
            fallbackSearchTracksHash = "fallback-hash",
            trySearchTracks = { PathfinderOperationOutcome.CleanZeroMatch },
            fetchLiveSearchTracksHash = { liveLookups++; "live-hash" },
            fetchLiveCurationHash = { liveLookups++; "curation-hash" },
            tryAssistedCuration = { error("should not run") },
        )
        assertEquals(PathfinderOperationOutcome.CleanZeroMatch, zero)
        assertEquals(0, liveLookups)

        // 3. Fallback hash fails (e.g. PersistedQueryNotFound) -> tries new live hash, skips duplicate, falls back to curation.
        val triedSearchHashes = mutableListOf<String>()
        var curationCalledWith: String? = null
        val recovered = resolveSeedTrackIdViaPathfinder(
            fallbackSearchTracksHash = "fallback-hash",
            trySearchTracks = { hash ->
                triedSearchHashes.add(hash)
                PathfinderOperationOutcome.ErrorOrMissing
            },
            fetchLiveSearchTracksHash = { "live-hash" },
            fetchLiveCurationHash = { "curation-hash" },
            tryAssistedCuration = { hash ->
                curationCalledWith = hash
                PathfinderOperationOutcome.Matched("from-curation")
            },
        )
        assertEquals(listOf("fallback-hash", "live-hash"), triedSearchHashes)
        assertEquals("curation-hash", curationCalledWith)
        assertEquals(PathfinderOperationOutcome.Matched("from-curation"), recovered)

        // 4. Same live hash as fallback -> does not re-send duplicate searchTracks request.
        triedSearchHashes.clear()
        val deduped = resolveSeedTrackIdViaPathfinder(
            fallbackSearchTracksHash = "fallback-hash",
            trySearchTracks = { hash ->
                triedSearchHashes.add(hash)
                PathfinderOperationOutcome.ErrorOrMissing
            },
            fetchLiveSearchTracksHash = { "fallback-hash" },
            fetchLiveCurationHash = { null },
            tryAssistedCuration = { error("should not run") },
        )
        assertEquals(listOf("fallback-hash"), triedSearchHashes)
        assertEquals(PathfinderOperationOutcome.ErrorOrMissing, deduped)
    }

    @Test
    fun instantQueueMarksOnlyRecommendationsAndSkipsKnownDuplicates() {
        val tracks = (0..4).map { MixTrack("T$it", "A$it") }
        val cached = fakeSong("cached").copy(id = "-123", youtubeId = "cached")
        val entries = buildSpotifyQueueEntries(
            tracks,
            cachedIds = mapOf(0 to "seed", 1 to "-123", 2 to "again", 3 to "missing"),
            songs = mapOf("seed" to fakeSong("original"), "-123" to cached, "again" to fakeSong("cached")),
            allowCached = { it.id != "youtube_original" },
            pending = { _, index -> fakeSong("pending$index").copy(id = "$SPOTIFY_PENDING_ID_PREFIX$index") },
        )
        assertEquals(listOf("T1", "T3", "T4"), entries.map { it.mixTrack.name })
        assertEquals(listOf(true, false, false), entries.map { it.isResolved })
        assertTrue(entries.all { it.displaySong.isSpotifyRecommendation })
        assertFalse(cached.isSpotifyRecommendation)
    }

    @Test
    fun cachedRadioWorksDuringSyncAndCooldownWithoutBypassingUserSettings() = runBlocking {
        val policy = SpotifySeedPolicy()
        var calls = 0
        suspend fun attempt(enabled: Boolean, connected: Boolean, busy: Boolean) = policy.seed(
            title = "Title", artist = "Artist", durationMs = 123_000L,
            trigger = SpotifySeedTrigger.START_MIX, seedingEnabled = enabled,
            isConnected = connected, isCooldownActive = busy, isLibrarySyncActive = busy,
        ) {
            calls++
            SpotifySeedResult("seed", listOf(MixTrack("Next", "Artist")))
        }
        assertTrue(attempt(true, true, false) is SpotifySeedFetchOutcome.Seeded)
        assertTrue((attempt(true, true, true) as SpotifySeedFetchOutcome.Seeded).fromCache)
        assertTrue(attempt(false, true, true) is SpotifySeedFetchOutcome.Skipped)
        assertTrue(attempt(true, false, true) is SpotifySeedFetchOutcome.Skipped)
        assertEquals(1, calls)
    }

    @Test
    fun refillDeduplicatesLibraryAndNetworkIdsAndStopsAtFirstBlockedLookup() = runBlocking {
        val tracks = (1..3).map { MixTrack("T$it", "Artist") }
        val result = resolveSeedBatchSequentially(
            tracks = tracks,
            isYoutubeCooldownBlocked = { true },
            lookupCached = {
                when (it.name) {
                    "T1" -> fakeSong("ab").copy(id = "-123", youtubeId = "ab")
                    "T2" -> fakeSong("ab")
                    else -> null
                }
            },
            searchYoutube = { error("must not search while blocked") },
            onYoutubeBlocked = { _, _ -> error("no remote request") },
            onMatched = { _, _ -> error("no remote match") },
            delayFn = { error("cached songs should not wait") },
        )
        assertEquals(listOf("-123"), result.songs.map { it.id })
        assertEquals(2, result.consumedCount)
        assertTrue(result.blockedByYoutubeCooldown)
    }

    @Test
    fun excludedCacheHitsAreSkippedWithoutRetryingTheSameSearch() = runBlocking {
        var searches = 0
        val result = resolveSeedBatchSequentially(
            tracks = listOf(MixTrack("Disliked", "Artist"), MixTrack("Other", "Artist")),
            batchSize = 1, isYoutubeCooldownBlocked = { false },
            lookupCached = { fakeSong(it.name) },
            accept = { it.id != "youtube_Disliked" },
            searchYoutube = { searches++; null },
            onYoutubeBlocked = { _, _ -> }, onMatched = { _, _ -> },
        )
        assertEquals(listOf("youtube_Other"), result.songs.map { it.id })
        assertEquals(0, searches)
    }
}
