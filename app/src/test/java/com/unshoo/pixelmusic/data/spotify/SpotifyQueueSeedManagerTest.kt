package com.unshoo.pixelmusic.data.spotify

import android.content.Context
import com.unshoo.pixelmusic.data.listenbrainz.MixTrack
import com.unshoo.pixelmusic.data.model.Song
import com.unshoo.pixelmusic.data.repository.MusicRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpotifyQueueSeedManagerTest {
    @Test fun staleRefillKeepsItsCachedTracksForNextRequest() = runBlocking {
        val context = mockk<Context>()
        every { context.applicationContext } returns context
        val settings = mockk<SpotifyPreferences>()
        every { settings.seedingEnabled } returns flowOf(true)
        every { settings.isConnected } returns flowOf(true)
        val sync = mockk<SpotifyPlaylistSyncCoordinator>()
        val music = mockk<MusicRepository>()
        val manager = SpotifyQueueSeedManager(context, settings, mockk(), sync, music)
        val tracks = (1..8).map { MixTrack("Title $it", "Artist $it") }
        val songs = tracks.mapIndexed { i, track ->
            Song.emptySong().copy(id = "id$i", title = track.name, artist = track.artist, youtubeId = "v$i")
        }
        tracks.forEachIndexed { i, track ->
            every { sync.lookupCachedMatchId(match { it.title == track.name }) } returns songs[i].id
        }
        every { sync.flushMatchCache() } returns Unit
        coEvery { music.getSongsByIdsOnce(any()) } returns songs
        coEvery { music.insertYoutubeSongs(any()) } returns Unit
        manager.activateSession(SpotifySeedSession("seed", "track", tracks))
        suspend fun refill(valid: suspend () -> Boolean) = manager.resolveNextBatchForRefill(
            seedTitle = "Seed", seedArtist = "Artist", seedDurationMs = 0L, remainingUpcoming = 1,
            excludeIds = emptySet(), excludeVideoIds = emptySet(), excludeSignatures = emptySet(),
            filterCoverAndLofi = false, filterKeywords = emptyList(), isStillValid = valid,
        )
        var checks = 0
        assertTrue(refill { ++checks == 1 }.isEmpty())
        assertEquals(songs.take(4), refill { true })
        assertEquals(songs.drop(4), refill { true })
        coVerify(exactly = 0) { sync.search(any()) }
        coVerify(exactly = 3) { music.getSongsByIdsOnce(any()) }
    }

    @Test fun staleRefillReportsDeferredInsteadOfUnavailable() = runBlocking {
        val context = mockk<Context>()
        every { context.applicationContext } returns context
        val settings = mockk<SpotifyPreferences>()
        every { settings.seedingEnabled } returns flowOf(true)
        every { settings.isConnected } returns flowOf(true)
        val manager = SpotifyQueueSeedManager(context, settings, mockk(), mockk(), mockk())
        val outcome = manager.resolveNextBatchForRefillDetailed(
            seedTitle = "Seed", seedArtist = "Artist", seedDurationMs = 0L, remainingUpcoming = 1,
            excludeIds = emptySet(), excludeVideoIds = emptySet(), excludeSignatures = emptySet(),
            filterCoverAndLofi = false, filterKeywords = emptyList(), isStillValid = { false },
        )
        assertTrue(outcome is SpotifyRefillOutcome.Deferred)
        assertTrue((outcome as SpotifyRefillOutcome.Deferred).retryAfterMs > 0L)
    }

    @Test fun staleAfterSeedSchedulesRetryInsteadOfDroppingRefill() = runBlocking {
        val tempDir = java.nio.file.Files.createTempDirectory("spotify_seed_test").toFile()
        try {
            val context = mockk<Context>()
            every { context.applicationContext } returns context
            every { context.cacheDir } returns tempDir
            val settings = mockk<SpotifyPreferences>()
            every { settings.seedingEnabled } returns flowOf(true)
            every { settings.isConnected } returns flowOf(true)
            coEvery { settings.spotifyRetryAt() } returns 0L
            val spotify = mockk<SpotifyAccountRepository>()
            every { spotify.librarySync } returns kotlinx.coroutines.sync.Mutex()
            coEvery { spotify.seedMixWithId("Seed", "Artist", 180_000L) } returns SpotifySeedResult(
                seedTrackId = "spSeed",
                tracks = listOf(MixTrack("Next Song", "Other Artist", durationMs = 180_000L)),
            )
            val manager = SpotifyQueueSeedManager(context, settings, spotify, mockk(), mockk())
            var validChecks = 0
            val outcome = manager.resolveNextBatchForRefillDetailed(
                seedTitle = "Seed",
                seedArtist = "Artist",
                seedDurationMs = 180_000L,
                remainingUpcoming = 0,
                excludeIds = emptySet(),
                excludeVideoIds = emptySet(),
                excludeSignatures = emptySet(),
                filterCoverAndLofi = false,
                filterKeywords = emptyList(),
                isStillValid = { ++validChecks == 1 },
            )
            assertTrue(outcome is SpotifyRefillOutcome.Deferred)
            val deferred = outcome as SpotifyRefillOutcome.Deferred
            assertEquals("stale_after_seed", deferred.reason)
            assertTrue(deferred.retryAfterMs >= 350L)
            coVerify(exactly = 1) { spotify.seedMixWithId("Seed", "Artist", 180_000L) }
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test fun nonSpotifyCurrentSongClearsMismatchedActiveSessionAndReseeds() = runBlocking {
        val tempDir = java.nio.file.Files.createTempDirectory("spotify_seed_test").toFile()
        try {
            val context = mockk<Context>()
            every { context.applicationContext } returns context
            every { context.cacheDir } returns tempDir
            val settings = mockk<SpotifyPreferences>()
            every { settings.seedingEnabled } returns flowOf(true)
            every { settings.isConnected } returns flowOf(true)
            coEvery { settings.spotifyRetryAt() } returns 0L
            val spotify = mockk<SpotifyAccountRepository>()
            every { spotify.librarySync } returns kotlinx.coroutines.sync.Mutex()
            val sync = mockk<SpotifyPlaylistSyncCoordinator>()
            val music = mockk<MusicRepository>()
            val newTrack = MixTrack("Fresh Match", "Fresh Artist", durationMs = 190_000L, spotifyTrackId = "spFresh")
            val freshSong = Song.emptySong().copy(id = "youtube_fresh", title = "Fresh Match", artist = "Fresh Artist", youtubeId = "fresh")
            coEvery { spotify.seedMixWithId("Current Song", "Current Artist", 200_000L) } returns SpotifySeedResult(
                seedTrackId = "spCurrent",
                tracks = listOf(newTrack),
            )
            every { sync.lookupCachedMatchId(match { it.title == "Fresh Match" }) } returns freshSong.id
            every { sync.flushMatchCache() } returns Unit
            coEvery { music.getSongsByIdsOnce(any()) } returns listOf(freshSong)
            coEvery { music.insertYoutubeSongs(any()) } returns Unit

            val manager = SpotifyQueueSeedManager(context, settings, spotify, sync, music)
            val staleKey = SpotifySeedKey.from("Old Song", "Old Artist", 180_000L)
            manager.activateSession(SpotifySeedSession(staleKey, "spOld", listOf(MixTrack("Old Rec", "Old Artist"))))

            val outcome = manager.resolveNextBatchForRefillDetailed(
                seedTitle = "Current Song",
                seedArtist = "Current Artist",
                seedDurationMs = 200_000L,
                remainingUpcoming = 1,
                excludeIds = emptySet(),
                excludeVideoIds = emptySet(),
                excludeSignatures = emptySet(),
                filterCoverAndLofi = false,
                filterKeywords = emptyList(),
                isCurrentItemSpotifyRecommendation = false,
                isStillValid = { true },
            )
            assertTrue(outcome is SpotifyRefillOutcome.Appended)
            assertEquals(listOf(freshSong), (outcome as SpotifyRefillOutcome.Appended).songs)
            coVerify(exactly = 1) { spotify.seedMixWithId("Current Song", "Current Artist", 200_000L) }
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test fun instantQueueDefersWithoutRetryWhenOwnedByPlayerViewModel() = runBlocking {
        val context = mockk<Context>()
        every { context.applicationContext } returns context
        val settings = mockk<SpotifyPreferences>()
        every { settings.seedingEnabled } returns flowOf(true)
        every { settings.isConnected } returns flowOf(true)
        val manager = SpotifyQueueSeedManager(context, settings, mockk(), mockk(), mockk())
        manager.setHasInstantQueue(true)
        val outcome = manager.resolveNextBatchForRefillDetailed(
            seedTitle = "Seed", seedArtist = "Artist", seedDurationMs = 0L, remainingUpcoming = 1,
            excludeIds = emptySet(), excludeVideoIds = emptySet(), excludeSignatures = emptySet(),
            filterCoverAndLofi = false, filterKeywords = emptyList(), isStillValid = { false },
        )
        assertTrue(outcome is SpotifyRefillOutcome.Deferred)
        assertEquals(0L, (outcome as SpotifyRefillOutcome.Deferred).retryAfterMs)
    }

    @Test fun seedKeysReferToSameTrackHandlesMissingAndRoundedDurations() {
        val k0 = SpotifySeedKey.from("Song", "Artist", 0L)
        val k192 = SpotifySeedKey.from("Song", "Artist", 192_000L)
        val k195 = SpotifySeedKey.from("Song", "Artist", 195_000L)
        val k240 = SpotifySeedKey.from("Song", "Artist", 240_000L)
        val other = SpotifySeedKey.from("Different", "Artist", 192_000L)
        assertTrue(seedKeysReferToSameTrack(k0, k192))
        assertTrue(seedKeysReferToSameTrack(k192, k195))
        assertTrue(!seedKeysReferToSameTrack(k192, k240))
        assertTrue(!seedKeysReferToSameTrack(k192, other))
    }

    @Test fun trackIdCacheSharesAcrossZeroDurationAndRejectsMismatchedDurations() {
        var now = 1_000L
        val cache = SpotifyTrackIdCache(maxEntries = 2, ttlMs = 60_000L, clockMs = { now })
        cache.put("Yaad Hai Mujhe", "Asad Naeem", 215_000L, "spotify:track:0uFfFPiINMG2KYXMXuNa6K")
        assertEquals("0uFfFPiINMG2KYXMXuNa6K", cache.get("Yaad Hai Mujhe", "Asad Naeem", 0L))
        assertEquals("0uFfFPiINMG2KYXMXuNa6K", cache.get("Yaad Hai Mujhe", "Asad Naeem", 217_000L))
        assertEquals(null, cache.get("Yaad Hai Mujhe", "Asad Naeem", 150_000L))
        cache.put("Song 2", "Artist 2", 180_000L, "id2")
        cache.put("Song 3", "Artist 3", 180_000L, "id3")
        assertEquals(null, cache.get("Yaad Hai Mujhe", "Asad Naeem", 215_000L))
        now += 60_001L
        assertEquals(null, cache.get("Song 2", "Artist 2", 180_000L))
    }

    @Test fun youtubeFallbackAllowedOnlyOnSpotify4xxErrorsAnd429Cooldown() = runBlocking {
        assertTrue(isSpotifyClientErrorStatus(400))
        assertTrue(isSpotifyClientErrorStatus(401))
        assertTrue(isSpotifyClientErrorStatus(403))
        assertTrue(isSpotifyClientErrorStatus(404))
        assertTrue(isSpotifyClientErrorStatus(429))
        assertTrue(!isSpotifyClientErrorStatus(399))
        assertTrue(!isSpotifyClientErrorStatus(500))
        assertTrue(!isSpotifyClientErrorStatus(null))

        val tempDir = java.nio.file.Files.createTempDirectory("spotify_4xx_test").toFile()
        try {
            val context = mockk<Context>()
            every { context.applicationContext } returns context
            every { context.cacheDir } returns tempDir
            val settings = mockk<SpotifyPreferences>()
            every { settings.seedingEnabled } returns flowOf(true)
            every { settings.isConnected } returns flowOf(true)
            coEvery { settings.spotifyRetryAt() } returns 0L
            val spotify = mockk<SpotifyAccountRepository>()
            every { spotify.librarySync } returns kotlinx.coroutines.sync.Mutex()
            val manager = SpotifyQueueSeedManager(context, settings, spotify, mockk(), mockk())

            // Non-4xx (500) -> NO YouTube fallback.
            coEvery { spotify.seedMixWithId("S500", "A", 180_000L) } throws SpotifySyncStopped(
                "server error", statusCode = 500, isHardStop = false,
            )
            val err500 = manager.fetchInstantQueueResult(
                Song.emptySong().copy(id = "s500", title = "S500", artist = "A", duration = 180_000L),
                trigger = SpotifySeedTrigger.EXPLICIT_SEARCH_PLAY,
            )
            assertTrue(err500 is SpotifyInstantQueueOutcome.Unavailable)
            assertTrue(!(err500 as SpotifyInstantQueueOutcome.Unavailable).allowYoutubeFallback)

            // 429 -> allows YouTube fallback AND remembers 429 while cooldown is active.
            coEvery { spotify.seedMixWithId("S429", "A", 180_000L) } throws SpotifySyncStopped(
                "rate limit", statusCode = 429, isHardStop = true,
            )
            val err429 = manager.fetchInstantQueueResult(
                Song.emptySong().copy(id = "s429", title = "S429", artist = "A", duration = 180_000L),
                trigger = SpotifySeedTrigger.EXPLICIT_SEARCH_PLAY,
            )
            assertTrue(err429 is SpotifyInstantQueueOutcome.Unavailable)
            assertEquals("spotify_http_429", (err429 as SpotifyInstantQueueOutcome.Unavailable).reason)
            assertTrue(err429.allowYoutubeFallback)

            // Subsequent refill during active 429 cooldown -> also allows YouTube fallback.
            coEvery { settings.spotifyRetryAt() } returns System.currentTimeMillis() + 60_000L
            val cooldownRefill = manager.resolveNextBatchForRefillDetailed(
                seedTitle = "Other",
                seedArtist = "B",
                seedDurationMs = 180_000L,
                remainingUpcoming = 5,
                excludeIds = emptySet(),
                excludeVideoIds = emptySet(),
                excludeSignatures = emptySet(),
                filterCoverAndLofi = false,
                filterKeywords = emptyList(),
                isStillValid = { true },
            )
            assertTrue(cooldownRefill is SpotifyRefillOutcome.Unavailable)
            assertEquals("spotify_cooldown", (cooldownRefill as SpotifyRefillOutcome.Unavailable).reason)
            assertTrue(cooldownRefill.allowYoutubeFallback)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test fun refillSkipsRecentlyPlayedNormalizedVariantsAndClearsExhaustedSession() = runBlocking {
        val context = mockk<Context>()
        every { context.applicationContext } returns context
        val settings = mockk<SpotifyPreferences>()
        every { settings.seedingEnabled } returns flowOf(true)
        every { settings.isConnected } returns flowOf(true)
        coEvery { settings.spotifyRetryAt() } returns 0L
        val spotify = mockk<SpotifyAccountRepository>()
        every { spotify.librarySync } returns kotlinx.coroutines.sync.Mutex()
        val sync = mockk<SpotifyPlaylistSyncCoordinator>()
        val music = mockk<MusicRepository>()
        val manager = SpotifyQueueSeedManager(context, settings, spotify, sync, music)

        val tracks = listOf(
            MixTrack("Khwaish (Official Audio)", "Balbir, Someone", spotifyTrackId = "sp1"),
            MixTrack("Fresh Song", "New Artist", spotifyTrackId = "sp2"),
        )
        val freshSong = Song.emptySong().copy(id = "youtube_fresh", title = "Fresh Song", artist = "New Artist", youtubeId = "fresh")
        every { sync.lookupCachedMatchId(match { it.title == "Fresh Song" }) } returns freshSong.id
        every { sync.flushMatchCache() } returns Unit
        coEvery { music.getSongsByIdsOnce(any()) } returns listOf(freshSong)
        coEvery { music.insertYoutubeSongs(any()) } returns Unit

        manager.activateSession(SpotifySeedSession("seed", "track", tracks))
        val appended = manager.resolveNextBatchForRefill(
            seedTitle = "Seed", seedArtist = "Artist", seedDurationMs = 0L, remainingUpcoming = 1,
            excludeIds = emptySet(),
            excludeVideoIds = emptySet(),
            excludeSignatures = setOf("Khwaish|Balbir"),
            filterCoverAndLofi = false,
            filterKeywords = emptyList(),
            isStillValid = { true },
        )
        assertEquals(listOf(freshSong), appended)
        assertTrue(!manager.hasActiveSession())
    }

    @Test fun spacesSamePrimaryArtistWithoutShufflingOrDroppingTracks() {
        val tracks = listOf(
            MixTrack("S1", "Arijit Singh, Pritam"),
            MixTrack("S2", "Arijit Singh"),
            MixTrack("S3", "Shreya Ghoshal"),
            MixTrack("S4", "Pritam"),
            MixTrack("S5", "Pritam, Vishal"),
            MixTrack("S6", "Pritam"),
        )
        val ordered = spaceSpotifyTracksByPrimaryArtist(
            seedArtist = "Arijit Singh",
            tracks = tracks,
            primaryArtistOf = com.unshoo.pixelmusic.data.remote.youtube.AutoQueueManager::primaryArtistKey,
        )
        // Slot 0 avoids matching the seed artist, keeps Spotify's relative order for every artist,
        // and keeps unseparable tail tracks instead of dropping them.
        assertEquals(
            listOf("S3", "S1", "S4", "S2", "S5", "S6"),
            ordered.map { it.name },
        )
    }

    @Test fun randomizesOrderWithinTopTiersWhileKeepingArtistSpacing() {
        val tracks = (1..10).map { i -> MixTrack("S$i", "Artist ${'A' + (i - 1)}") }
        val primaryOf = com.unshoo.pixelmusic.data.remote.youtube.AutoQueueManager::primaryArtistKey
        val first = orderSpotifyCandidates(
            seedArtist = "Seed Artist",
            tracks = tracks,
            primaryArtistOf = primaryOf,
            randomizeOrder = true,
            random = kotlin.random.Random(1),
        )
        val second = orderSpotifyCandidates(
            seedArtist = "Seed Artist",
            tracks = tracks,
            primaryArtistOf = primaryOf,
            randomizeOrder = true,
            random = kotlin.random.Random(2),
        )
        assertEquals(tracks.map { it.name }.toSet(), first.map { it.name }.toSet())
        assertEquals(tracks.map { it.name }.toSet(), second.map { it.name }.toSet())
        assertTrue(first.map { it.name } != second.map { it.name })
        val topTier = tracks.take(5).map { it.name }.toSet()
        val tailTier = tracks.drop(5).map { it.name }.toSet()
        assertEquals(topTier, first.take(5).map { it.name }.toSet())
        assertEquals(tailTier, first.drop(5).map { it.name }.toSet())
        listOf(first, second).forEach { result ->
            result.zipWithNext().forEach { (prev, next) ->
                assertTrue(primaryOf(prev.artist) != primaryOf(next.artist))
            }
        }
    }
}
