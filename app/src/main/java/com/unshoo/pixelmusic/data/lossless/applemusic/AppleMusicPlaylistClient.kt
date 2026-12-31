package com.unshoo.pixelmusic.data.lossless.applemusic

import com.unshoo.pixelmusic.data.playlist.SpotifyParsedPlaylist
import com.unshoo.pixelmusic.data.playlist.SpotifyParsedTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

data class AppleMusicPlaylistRef(
    val storefront: String?,
    val playlistId: String,
)

object AppleMusicPlaylistClient {
    private const val AMP_BASE = "https://amp-api.music.apple.com"
    private const val UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Chrome/145.0.0.0 Safari/537.36"
    private const val MAX_TRACKS = 5_000
    private const val MAX_PAGES = 60

    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .callTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    private val catalogUrlRegex = Regex(
        """https?://(?:music|itunes)\.apple\.com/(?:([a-z]{2})/)?playlist/(?:[^/?#]+/)?(pl\.[A-Za-z0-9_-]+)""",
        RegexOption.IGNORE_CASE,
    )
    private val bareCatalogIdRegex = Regex("""^pl\.[A-Za-z0-9_-]{4,}$""")

    /** Parses public Apple Music catalog (`pl.*`) playlist links or IDs. No sign-in required. */
    fun extractPlaylistReference(input: String): AppleMusicPlaylistRef? {
        val trimmed = input.trim()
        if (trimmed.isBlank()) return null

        catalogUrlRegex.find(trimmed)?.let { match ->
            val storefront = match.groupValues[1].lowercase().takeIf { it.isNotBlank() }
            val id = match.groupValues[2]
            if (id.isNotBlank()) return AppleMusicPlaylistRef(storefront = storefront, playlistId = id)
        }
        if (bareCatalogIdRegex.matches(trimmed)) {
            return AppleMusicPlaylistRef(storefront = null, playlistId = trimmed)
        }
        return null
    }

    suspend fun fetchPlaylistForImport(ref: AppleMusicPlaylistRef): SpotifyParsedPlaylist = withContext(Dispatchers.IO) {
        val devToken = AppleMusicAudioProvider.devToken() ?: AppleMusicProvider.currentDevToken()
            ?: throw IllegalStateException("Apple Music is unavailable right now. Try again shortly.")
        val storefront = ref.storefront ?: "us"
        val initialPath = "/v1/catalog/$storefront/playlists/${ref.playlistId}"

        val root = getJson(initialPath, devToken)
        val parsedInitial = parsePlaylistResponse(ref.playlistId, root)
        val tracks = mutableListOf<SpotifyParsedTrack>().apply { addAll(parsedInitial.tracks) }
        var nextPath = parsedInitial.nextPath
        var pages = 1

        while (nextPath != null && tracks.size < MAX_TRACKS && pages < MAX_PAGES) {
            pages++
            val pageRoot = getJson(nextPath, devToken)
            tracks += parseTrackItems(pageRoot.optJSONArray("data"))
            nextPath = safeNextPath(pageRoot.optString("next"))
        }

        val cappedTracks = tracks.take(MAX_TRACKS)
        check(cappedTracks.isNotEmpty()) { "This Apple Music playlist has no importable songs." }
        SpotifyParsedPlaylist(
            id = ref.playlistId,
            title = parsedInitial.title,
            coverUrl = parsedInitial.coverUrl,
            tracks = cappedTracks,
            sourceCount = maxOf(parsedInitial.sourceCount, cappedTracks.size),
        )
    }

    internal data class ParsedPlaylistPage(
        val title: String,
        val coverUrl: String?,
        val tracks: List<SpotifyParsedTrack>,
        val sourceCount: Int,
        val nextPath: String?,
    )

    internal fun safeNextPath(raw: String?): String? {
        val value = raw?.trim()?.takeIf { it.isNotBlank() && it != "null" } ?: return null
        return value.takeIf { it.startsWith("/v1/") && !it.contains("://") }
    }

    internal fun formatArtworkUrl(template: String?): String? {
        val raw = template?.trim()?.takeIf { it.isNotBlank() && it != "null" } ?: return null
        if (!raw.startsWith("https://") && !raw.startsWith("http://")) return null
        return raw.replace("{w}", "600").replace("{h}", "600")
    }

    internal fun parsePlaylistResponse(playlistId: String, root: JSONObject): ParsedPlaylistPage {
        val playlistObj = root.optJSONArray("data")?.optJSONObject(0)
            ?: throw IOException("Apple Music playlist not found.")
        val attrs = playlistObj.optJSONObject("attributes")
        val title = attrs?.optString("name")?.trim()?.takeIf { it.isNotBlank() } ?: "Apple Music Playlist"
        val coverUrl = formatArtworkUrl(attrs?.optJSONObject("artwork")?.optString("url"))
        val tracksRel = playlistObj.optJSONObject("relationships")?.optJSONObject("tracks")
        val trackArray = tracksRel?.optJSONArray("data")
        val tracks = parseTrackItems(trackArray)
        val total = tracksRel?.optJSONObject("meta")?.optInt("total", tracks.size)
            ?: attrs?.optInt("trackCount", tracks.size)
            ?: tracks.size
        return ParsedPlaylistPage(
            title = title,
            coverUrl = coverUrl,
            tracks = tracks,
            sourceCount = maxOf(total, tracks.size),
            nextPath = safeNextPath(tracksRel?.optString("next")),
        )
    }

    internal fun parseTrackItems(array: org.json.JSONArray?): List<SpotifyParsedTrack> {
        if (array == null) return emptyList()
        return buildList {
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val type = item.optString("type")
                if (type.contains("episode", ignoreCase = true)) continue
                val attrs = item.optJSONObject("attributes") ?: continue
                val title = attrs.optString("name").trim()
                val artist = attrs.optString("artistName").trim()
                if (title.isBlank() || artist.isBlank()) continue
                val durationMs = attrs.optLong("durationInMillis", 0L).coerceAtLeast(0L)
                add(SpotifyParsedTrack(title = title, artist = artist, durationMs = durationMs))
            }
        }
    }

    private fun getJson(pathAndQuery: String, devToken: String): JSONObject {
        val url = "$AMP_BASE$pathAndQuery".toHttpUrl()
        val request = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $devToken")
            .header("Origin", "https://music.apple.com")
            .header("Referer", "https://music.apple.com/")
            .header("User-Agent", UA)
            .get()
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                when (response.code) {
                    401, 403 -> throw IllegalStateException("Apple Music rejected this playlist request. Try again later.")
                    404 -> throw IOException("Apple Music playlist not found or is private.")
                    else -> throw IOException("Apple Music returned HTTP ${response.code}.")
                }
            }
            val body = response.body.string()
            return JSONObject(body)
        }
    }
}
