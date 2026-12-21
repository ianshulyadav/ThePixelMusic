package com.unshoo.pixelmusic.data.playlist

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

data class SpotifyParsedTrack(
    val title: String,
    val artist: String,
    val durationMs: Long
)

data class SpotifyParsedPlaylist(
    val id: String,
    val title: String,
    val coverUrl: String?,
    val tracks: List<SpotifyParsedTrack>,
    val sourceCount: Int
)

object SpotifyPlaylistParser {
    private const val EMBED_TRACK_CAP = 100
    private const val MAX_SOURCE_POSITIONS = 10_000
    private const val USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/122.0.0.0 Safari/537.36"
    private val httpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .callTimeout(30, TimeUnit.SECONDS)
            .build()
    }
    private val playlistUrl = Regex(
        """(?:https?://open\.spotify\.com/(?:intl-[a-z]{2}/)?(?:embed/)?playlist/|spotify:playlist:)([a-zA-Z0-9]+)"""
    )
    private val nextData = Regex(
        """<script\b[^>]*\bid\s*=\s*["']__NEXT_DATA__["'][^>]*>(.*?)</script>""",
        setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
    )

    fun extractPlaylistId(input: String): String? {
        val trimmed = input.trim()
        return playlistUrl.find(trimmed)?.groupValues?.get(1)
            ?: trimmed.takeIf { it.matches(Regex("^[a-zA-Z0-9]{15,30}$")) }
    }

    suspend fun parse(playlistId: String): SpotifyParsedPlaylist = withContext(Dispatchers.IO) {
        val html = fetch("https://open.spotify.com/embed/playlist/$playlistId")
        var token: String? = null
        var endpoint = "tracks"
        parseEmbed(playlistId, html) { offset, embedToken ->
            if (token == null) {
                token = embedToken ?: JSONObject(
                    fetch("https://open.spotify.com/get_access_token?reason=transport&productType=embed")
                ).text("accessToken").ifBlank { throw IOException("Spotify did not authorize further pages. Try again later.") }
            }
            suspend fun page(): JSONObject {
                val url = "https://api.spotify.com/v1/playlists/$playlistId/$endpoint?offset=$offset&limit=50"
                return JSONObject(fetch(url, token))
            }
            try {
                page()
            } catch (e: SpotifyHttpError) {
                if (endpoint != "tracks" || e.status !in listOf(403, 404)) throw e
                endpoint = "items"
                page()
            }
        }
    }

    private class SpotifyHttpError(val status: Int) :
        IOException("Spotify returned HTTP $status. Check that the playlist is public or retry later.")

    private suspend fun fetch(url: String, token: String? = null): String {
        val request = Request.Builder().url(url).header("User-Agent", USER_AGENT)
            .apply { if (token != null) header("Authorization", "Bearer $token") }
            .build()
        var retries = 0
        while (true) {
            currentCoroutineContext().ensureActive()
            val waitSeconds = httpClient.newCall(request).execute().use { response ->
                if (response.isSuccessful) return response.body.string()
                if (response.code != 429 || retries >= 2) throw SpotifyHttpError(response.code)
                response.header("Retry-After")?.toLongOrNull() ?: (2L shl retries)
            }
            if (waitSeconds > 30) throw SpotifyHttpError(429)
            retries++
            delay(waitSeconds.coerceAtLeast(1) * 1000)
        }
    }

    internal suspend fun parseEmbed(
        id: String,
        html: String,
        readPage: suspend (offset: Int, token: String?) -> JSONObject
    ): SpotifyParsedPlaylist {
        val payload = nextData.find(html)?.groupValues?.get(1)
            ?: throw IOException("Cannot read Spotify playlist. Check that the link is public.")
        val state = JSONObject(payload).getJSONObject("props").getJSONObject("pageProps").getJSONObject("state")
        val entity = state.getJSONObject("data").getJSONObject("entity")
        val title = entity.text("name").ifBlank { entity.text("title") }.ifBlank { "Imported Spotify Playlist" }
        val images = entity.optJSONObject("visualIdentity")?.optJSONArray("image")
        val cover = images?.optJSONObject(images.length() - 1)?.text("url")?.ifBlank { null }
            ?: entity.optJSONObject("coverArt")?.optJSONArray("sources")?.optJSONObject(0)?.text("url")?.ifBlank { null }
            ?: entity.optJSONArray("images")?.optJSONObject(0)?.text("url")?.ifBlank { null }
            ?: entity.text("coverArt").takeIf { it.startsWith("http") }
        val list = entity.getJSONArray("trackList")
        val tracks = mutableListOf<SpotifyParsedTrack>()
        for (index in 0 until list.length()) {
            val item = list.optJSONObject(index) ?: continue
            val uri = item.text("uri")
            if (uri.isNotBlank() && !uri.startsWith("spotify:track:")) continue
            val name = item.text("title")
            if (name.isNotEmpty()) tracks.add(SpotifyParsedTrack(name, item.text("subtitle"), item.optLong("duration", 0)))
        }

        // Offsets are Spotify positions, including local files and unavailable entries.
        var offset = list.length()
        var total = entity.optInt("trackCount", entity.optInt("totalTracks", -1))
        val token = state.optJSONObject("settings")?.optJSONObject("session")?.text("accessToken")?.ifBlank { null }
        var hasMore = if (total >= 0) offset < total else offset >= EMBED_TRACK_CAP
        while (hasMore) {
            check(offset < MAX_SOURCE_POSITIONS && total <= MAX_SOURCE_POSITIONS) {
                "Spotify returned too many playlist entries. Try a smaller playlist."
            }
            currentCoroutineContext().ensureActive()
            val page = readPage(offset, token)
            val items = page.getJSONArray("items")
            val reported = page.optInt("total", -1)
            if (reported >= 0) {
                check(total < 0 || reported == total) { "Spotify playlist changed during import. Please retry." }
                total = reported
            }
            check(page.optInt("offset", offset) == offset) { "Spotify returned the wrong page. Please retry." }
            for (index in 0 until items.length()) {
                val entry = items.optJSONObject(index) ?: continue
                val track = entry.optJSONObject("track") ?: entry.optJSONObject("item") ?: continue
                if (entry.optBoolean("is_local") || track.optBoolean("is_local") || track.optString("type", "track") != "track") continue
                val name = track.text("name")
                if (name.isBlank()) continue
                val artists = track.optJSONArray("artists")
                val artist = (0 until (artists?.length() ?: 0)).mapNotNull {
                    artists?.optJSONObject(it)?.text("name")?.ifBlank { null }
                }.joinToString(", ")
                tracks.add(SpotifyParsedTrack(name, artist, track.optLong("duration_ms", 0)))
            }
            offset += items.length()
            val next = page.text("next").isNotBlank()
            check(total < 0 || offset < total || !next) { "Spotify returned inconsistent playlist totals. Please retry." }
            hasMore = if (total >= 0) offset < total else next
            check(!hasMore || items.length() > 0) { "Spotify stopped returning tracks at $offset. Please retry." }
            check(total >= 0 || page.has("next")) { "Spotify returned incomplete playlist data. Please retry." }
        }
        check(total < 0 || offset == total) { "Spotify playlist changed during import. Please retry." }
        check(tracks.isNotEmpty()) { "No importable songs in this Spotify playlist." }
        return SpotifyParsedPlaylist(id, title, cover, tracks, offset)
    }

    private fun JSONObject.text(key: String): String = if (isNull(key)) "" else optString(key).trim()
}
