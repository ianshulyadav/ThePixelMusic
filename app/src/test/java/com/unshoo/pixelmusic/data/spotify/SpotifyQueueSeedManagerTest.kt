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

    @Test fun randomizesOrderForRepeatedPlaysWhileKeepingArtistSpacing() {
        val tracks = listOf(
            MixTrack("S1", "Artist A"),
            MixTrack("S2", "Artist B"),
            MixTrack("S3", "Artist C"),
            MixTrack("S4", "Artist D"),
            MixTrack("S5", "Artist A"),
            MixTrack("S6", "Artist B"),
            MixTrack("S7", "Artist E"),
            MixTrack("S8", "Artist F"),
        )
        val primaryOf = com.unshoo.pixelmusic.data.remote.youtube.AutoQueueManager::primaryArtistKey
        val first = orderSpotifyCandidates(
            seedArtist = "Artist A",
            tracks = tracks,
            primaryArtistOf = primaryOf,
            randomizeOrder = true,
            random = kotlin.random.Random(1),
        )
        val second = orderSpotifyCandidates(
            seedArtist = "Artist A",
            tracks = tracks,
            primaryArtistOf = primaryOf,
            randomizeOrder = true,
            random = kotlin.random.Random(2),
        )
        assertEquals(tracks.map { it.name }.toSet(), first.map { it.name }.toSet())
        assertEquals(tracks.map { it.name }.toSet(), second.map { it.name }.toSet())
        assertTrue(first.map { it.name } != second.map { it.name })
        listOf(first, second).forEach { result ->
            assertTrue(primaryOf(result.first().artist) != primaryOf("Artist A"))
            result.zipWithNext().forEach { (prev, next) ->
                assertTrue(primaryOf(prev.artist) != primaryOf(next.artist))
            }
        }
    }
}
