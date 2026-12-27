package com.unshoo.pixelmusic.data.addons

import kotlinx.coroutines.runBlocking
import okhttp3.*
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.*
import org.junit.Test

class BitChordAddonTest {
    private val addon = InstalledAddon("sample", AddonProtocol.HTTP_ADDON, "Sample",
        sourceUrl = "https://provider.example/music")
    private fun client(handler: (HttpUrl) -> Pair<Int, String>) = HttpAddonClient(
        OkHttpClient.Builder().addInterceptor { chain ->
            val (status, json) = handler(chain.request().url)
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                .code(status).message("fixture").body(json.toResponseBody()).build()
        }.build()
    )

    @Test fun resolvesHiResFromStructuredSearch() = runBlocking {
        val http = client { url ->
            assertEquals("LOSSLESS", url.queryParameter("quality"))
            when (url.encodedPath) {
                "/music/search" -> {
                    assertEquals("Demo", url.queryParameter("title"))
                    assertEquals("A & B", url.queryParameter("artist"))
                    assertTrue(url.queryParameter("q")!!.contains("Demo"))
                    200 to """{"tracks":[{"id":"demo","title":"Demo","artist":"A & B","duration":180}]}"""
                }
                "/music/stream/demo" -> 200 to """{"url":"https://media.example/demo","fileCodec":"flac","sampleRate":96000,"bitDepth":24}"""
                else -> error("Unexpected request")
            }
        }
        val stream = requireNotNull(http.resolveForSong(addon, "Demo", listOf("A & B"), null, 180000L, null))
        assertTrue(stream.isLossless && stream.isHiRes)
        assertEquals(96000, stream.sampleRate)
        assertEquals(24, stream.bitDepth)
    }

    @Test fun directUrlOnlyForMissingRoute() = runBlocking {
        val row = """{"tracks":[{"id":"demo","title":"Demo","artist":"A","streamURL":"https://media.example/direct.flac"}]}"""
        for (status in listOf(404, 403, 401)) {
            val http = client { status to "{}" }
            val track = http.parseTracksPayload(row).single()
            assertEquals(status == 404, http.resolveStream(addon, track) != null)
        }
    }

    @Test fun unknownFormatIsNotLossless() = runBlocking {
        val http = client { 200 to """{"url":"https://media.example/demo"}""" }
        val track = http.parseTracksPayload("""{"tracks":[{"id":"a","title":"Demo","artist":"A"}]}""").single()
        assertFalse(requireNotNull(http.resolveStream(addon, track)).isLossless)
    }

    @Test fun alacIsLossless() = runBlocking {
        val http = client { 200 to """{"url":"https://media.example/demo.m4a","codec":"alac","bitDepth":24}""" }
        val track = http.parseTracksPayload("""{"tracks":[{"id":"a","title":"Demo","artist":"A"}]}""").single()
        val stream = requireNotNull(http.resolveStream(addon, track))
        assertTrue(stream.isLossless)
        assertEquals("audio/alac", stream.audioMimeType)
    }

    @Test fun prefersHiResWhenListedAfterCdQuality() = runBlocking {
        val module = addon.copy(settingsSchema = listOf(
            AddonSettingSpec("quality", AddonSettingType.SELECT, "Quality", options = listOf(
                AddonSettingOption("cd", "Lossless FLAC"), AddonSettingOption("hi", "Hi-Res FLAC")
            ))
        ))
        var quality: String? = null
        val http = client { url ->
            quality = url.queryParameter("quality")
            200 to """{"tracks":[]}"""
        }
        http.searchTracks(module, "demo")
        assertEquals("hi", quality)
        http.searchTracks(module, "demo", isMeteredNetwork = true)
        assertEquals("cd", quality)
    }

    @Test fun handlesAlternateManifestName() {
        assertEquals(addon.sourceUrl, AddonInstaller.stripManifestSuffix("https://provider.example/music/addon.json/"))
    }
}
