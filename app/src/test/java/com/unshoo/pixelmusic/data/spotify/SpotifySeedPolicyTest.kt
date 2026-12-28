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
    fun searchQueueNameDetectionMatchesOnlySearchSources() {
        assertTrue(isSearchQueueName("Search: blinding lights"))
        assertTrue(isSearchQueueName("Search Results"))
        assertTrue(isSearchQueueName("Recent searches"))
        assertFalse(isSearchQueueName("Library"))
        assertFalse(isSearchQueueName("Mix: Blinding Lights"))
        assertFalse(isSearchQueueName("Quick Picks"))
    }
}
