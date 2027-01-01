package com.unshoo.pixelmusic.data.repository

import com.unshoo.pixelmusic.data.network.canvas.CanvasApiService
import com.unshoo.pixelmusic.data.network.canvas.CanvasResponse
import com.unshoo.pixelmusic.data.preferences.CANVAS_MODE_BOTH
import com.unshoo.pixelmusic.data.spotify.SpotifyAccountRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import retrofit2.Response

class CanvasRepositoryTest {
    @Test
    fun explicitAccountModeNeverFallsBackWhenDisconnected() = runTest {
        val api = mockk<CanvasApiService>(relaxed = true)
        val spotify = mockk<SpotifyAccountRepository>(relaxed = true)
        coEvery { spotify.shouldUseAccountCanvas() } returns false
        coEvery { spotify.fetchCanvasUrl(any(), any(), any()) } returns
            SpotifyAccountRepository.SpotifyCanvasLookup.Unavailable
        val result = CanvasRepository(api, spotify).findCanvasUrl(
            "Track", "Artist", null, 180000L,
            mode = com.unshoo.pixelmusic.data.preferences.CANVAS_MODE_ACCOUNT
        )
        assertNull(result)
        coVerify(exactly = 0) { api.findCanvas(any(), any(), any(), any()) }
        coVerify(exactly = 0) { api.findAnimatedArtwork(any(), any(), any(), any()) }
    }


    @Test
    fun accountCanvasEnabled_usesSpotifyAccountAndNeverCallsBoiduApi() = runTest {
        val api = mockk<CanvasApiService>(relaxed = true)
        val spotify = mockk<SpotifyAccountRepository>(relaxed = true)
        coEvery { spotify.shouldUseAccountCanvas() } returns true
        coEvery { spotify.fetchCanvasUrl("Track", "Artist", 180_000L) } returns
            SpotifyAccountRepository.SpotifyCanvasLookup.Found("https://canvaz.scdn.co/loop.mp4")

        val repo = CanvasRepository(api, spotify)
        val result = repo.findCanvasUrl(
            title = "Track",
            artist = "Artist",
            album = "Album",
            durationMillis = 180_000L,
            mode = CANVAS_MODE_BOTH,
            spotifyFirst = false
        )

        assertEquals("https://canvaz.scdn.co/loop.mp4", result)
        coVerify(exactly = 1) { spotify.fetchCanvasUrl("Track", "Artist", 180_000L) }
        coVerify(exactly = 0) { api.findCanvas(any(), any(), any(), any()) }
        coVerify(exactly = 0) { api.findAnimatedArtwork(any(), any(), any(), any()) }
    }

    @Test
    fun accountCanvasEnabled_missOrErrorStillDoesNotCallBoiduApi() = runTest {
        val api = mockk<CanvasApiService>(relaxed = true)
        val spotify = mockk<SpotifyAccountRepository>(relaxed = true)
        coEvery { spotify.shouldUseAccountCanvas() } returns true
        coEvery { spotify.fetchCanvasUrl("Track", "Artist", 180_000L) } returnsMany listOf(
            SpotifyAccountRepository.SpotifyCanvasLookup.None,
            SpotifyAccountRepository.SpotifyCanvasLookup.Unavailable
        )

        val repo = CanvasRepository(api, spotify)
        assertNull(repo.findCanvasUrl("Track", "Artist", "Album", 180_000L, mode = CANVAS_MODE_BOTH))
        assertNull(repo.findCanvasUrl("Track", "Artist", "Album", 180_000L, mode = CANVAS_MODE_BOTH))
        coVerify(exactly = 0) { api.findCanvas(any(), any(), any(), any()) }
        coVerify(exactly = 0) { api.findAnimatedArtwork(any(), any(), any(), any()) }
    }

    @Test
    fun accountCanvasDisabled_usesBoiduApiAndSkipsSpotifyAccount() = runTest {
        val api = mockk<CanvasApiService>(relaxed = true)
        val spotify = mockk<SpotifyAccountRepository>(relaxed = true)
        coEvery { spotify.shouldUseAccountCanvas() } returns false
        coEvery { api.findCanvas("Track", "Artist", "Album", 180L) } returns Response.success(
            CanvasResponse(trackId = "123", videoUrl = "https://canvaz.scdn.co/boidu.mp4")
        )

        val repo = CanvasRepository(api, spotify)
        val result = repo.findCanvasUrl(
            title = "Track",
            artist = "Artist",
            album = "Album",
            durationMillis = 180_000L,
            mode = CANVAS_MODE_BOTH,
            spotifyFirst = true
        )

        assertEquals("https://canvaz.scdn.co/boidu.mp4", result)
        coVerify(exactly = 1) { api.findCanvas("Track", "Artist", "Album", 180L) }
        coVerify(exactly = 0) { spotify.fetchCanvasUrl(any(), any(), any()) }
    }
}
