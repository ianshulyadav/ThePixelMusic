/*
 * ArchiveTune (2026)
 * © Chartreux Westia — github.com/ianshulyadav
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package unshoo.ianshulyadav.pixelmusic.innertube.search

import kotlinx.serialization.json.JsonObject
import unshoo.ianshulyadav.pixelmusic.innertube.models.Album
import unshoo.ianshulyadav.pixelmusic.innertube.models.AlbumItem
import unshoo.ianshulyadav.pixelmusic.innertube.models.Artist
import unshoo.ianshulyadav.pixelmusic.innertube.models.ArtistItem
import unshoo.ianshulyadav.pixelmusic.innertube.models.PlaylistItem
import unshoo.ianshulyadav.pixelmusic.innertube.models.SongItem
import unshoo.ianshulyadav.pixelmusic.innertube.models.WatchEndpoint
import unshoo.ianshulyadav.pixelmusic.innertube.models.YTItem
import unshoo.ianshulyadav.pixelmusic.innertube.pages.PageHelper
import unshoo.ianshulyadav.pixelmusic.innertube.utils.parseTime

/**
 * Parses the two "card" renderers that are not plain list rows:
 *
 * * `musicCardShelfRenderer` — the "Top result" block of the ranked All tab.
 * * `musicTwoRowItemRenderer` — grid / carousel tiles (video tabs, related shelves, ...).
 *
 * They are read straight from JSON because the interesting parts are the *endpoints*
 * (`onTap`, `buttons[].command`, `thumbnailOverlay`), which is exactly what changes between
 * response variants and what a strict DTO silently drops.
 */
internal object SearchCardParser {

    private const val SEPARATOR = "\u2022"

    private val musicVideoTypes = setOf("MUSIC_VIDEO_TYPE_OMV", "MUSIC_VIDEO_TYPE_UGC")
    private val videoWords = setOf(
        "video", "videos", "vídeo", "vídeos", "vidéo", "vidéos", "видео", "동영상", "视频", "動画",
    )

    // ------------------------------------------------------------------ top result card

    fun fromCardJson(card: JsonObject): YTItem? = runCatching {
        val title = card["title"].runsText()?.trim()?.takeIf { it.isNotBlank() } ?: return null
        val thumbnail = card.bestThumbnail()
        val subtitleRuns = card["subtitle"].asObject()?.get("runs").objects()
        val metaParts = subtitleRuns
            .joinToString(separator = "") { it.string("text").orEmpty() }
            .split(SEPARATOR)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        val typeLabel = metaParts.firstOrNull()?.lowercase().orEmpty()
        val explicit = card.explicitFlag()
        val onTap = card.singleObject("onTap")
        val watch = onTap?.singleObject("watchEndpoint")
        val browse = onTap?.singleObject("browseEndpoint")
        val browseId = browse?.string("browseId")?.takeIf { it.isNotBlank() }
        val pageType = browse.pageType()
        val isVideo = typeLabel in videoWords || watch.musicVideoType() in musicVideoTypes

        when {
            // Song / music video card: a watch endpoint, no browse endpoint.
            watch != null && browseId == null -> {
                val videoId = watch.string("videoId")?.takeIf { it.isNotBlank() } ?: return null
                songOf(
                    videoId = videoId,
                    title = title,
                    runs = subtitleRuns,
                    metaParts = metaParts,
                    thumbnail = thumbnail,
                    explicit = explicit,
                    watch = watch,
                    isVideo = isVideo,
                )
            }

            pageType.contains("ARTIST") || browseId?.startsWith("UC") == true -> {
                if (browseId == null) return null
                ArtistItem(
                    id = browseId,
                    title = title,
                    thumbnail = thumbnail,
                    channelId = browseId,
                    shuffleEndpoint = card.buttonEndpoint("MUSIC_SHUFFLE"),
                    radioEndpoint = card.buttonEndpoint("MIX"),
                    subscriberCountText = metaParts.getOrNull(1),
                )
            }

            pageType.contains("ALBUM") || browseId?.startsWith("MPRE") == true -> {
                if (browseId == null) return null
                AlbumItem(
                    browseId = browseId,
                    playlistId = card.buttonEndpoint("PLAY_ARROW")?.playlistId
                        ?: watch?.string("playlistId")
                        ?: browseId,
                    title = title,
                    artists = artistsOf(subtitleRuns).takeIf { it.isNotEmpty() },
                    year = metaParts.lastOrNull()?.toIntOrNull()?.takeIf { it in 1900..2100 },
                    thumbnail = thumbnail.orEmpty(),
                    explicit = explicit,
                )
            }

            pageType.contains("PLAYLIST") || browseId?.startsWith("VL") == true || browseId?.startsWith("RD") == true -> {
                if (browseId == null) return null
                PlaylistItem(
                    id = browseId.removePrefix("VL"),
                    title = title,
                    author = metaParts.getOrNull(1)?.let { Artist(name = it, id = null) },
                    songCountText = metaParts.firstOrNull { PageHelper.parsePlaylistSongCount(it) != null },
                    thumbnail = thumbnail,
                    playEndpoint = card.buttonEndpoint("PLAY_ARROW"),
                    shuffleEndpoint = card.buttonEndpoint("MUSIC_SHUFFLE"),
                    radioEndpoint = null,
                )
            }

            // Unrecognised card shape: keep it playable if it has a watch endpoint.
            watch != null -> {
                val videoId = watch.string("videoId")?.takeIf { it.isNotBlank() } ?: return null
                songOf(
                    videoId = videoId,
                    title = title,
                    runs = subtitleRuns,
                    metaParts = metaParts,
                    thumbnail = thumbnail,
                    explicit = explicit,
                    watch = watch,
                    isVideo = isVideo,
                )
            }

            else -> null
        }
    }.getOrNull()

    // ------------------------------------------------------------------ grid / carousel tiles

    fun fromTwoRowJson(item: JsonObject): YTItem? = runCatching {
        val title = item["title"].runsText()?.trim()?.takeIf { it.isNotBlank() } ?: return null
        val thumbnail = item.bestThumbnail()
        val subtitleRuns = item["subtitle"].asObject()?.get("runs").objects()
        val metaParts = subtitleRuns
            .joinToString(separator = "") { it.string("text").orEmpty() }
            .split(SEPARATOR)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        val explicit = item.explicitFlag()
        val navigation = item.singleObject("navigationEndpoint")
        val watch = navigation?.singleObject("watchEndpoint")
        val browseId = navigation?.singleObject("browseEndpoint")?.string("browseId")?.takeIf { it.isNotBlank() }
        val pageType = navigation?.singleObject("browseEndpoint").pageType()
        val overlayWatch = item.singleObject("thumbnailOverlay")
            ?.singleObject("musicItemThumbnailOverlayRenderer")
            ?.singleObject("content")
            ?.singleObject("musicPlayButtonRenderer")
            ?.singleObject("playNavigationEndpoint")
            ?.singleObject("watchEndpoint")

        when {
            watch != null -> {
                val videoId = watch.string("videoId")?.takeIf { it.isNotBlank() } ?: return null
                songOf(
                    videoId = videoId,
                    title = title,
                    runs = subtitleRuns,
                    metaParts = metaParts,
                    thumbnail = thumbnail,
                    explicit = explicit,
                    watch = watch,
                    isVideo = metaParts.firstOrNull()?.lowercase()?.let { it in videoWords } == true ||
                        watch.musicVideoType() in musicVideoTypes,
                )
            }

            pageType.contains("ARTIST") -> {
                if (browseId == null) return null
                ArtistItem(
                    id = browseId,
                    title = title,
                    thumbnail = thumbnail,
                    channelId = browseId,
                    shuffleEndpoint = null,
                    radioEndpoint = null,
                )
            }

            pageType.contains("PLAYLIST") || browseId?.startsWith("VL") == true -> {
                if (browseId == null) return null
                PlaylistItem(
                    id = browseId.removePrefix("VL"),
                    title = title,
                    author = metaParts.firstOrNull()?.let { Artist(name = it, id = null) },
                    songCountText = metaParts.firstOrNull { PageHelper.parsePlaylistSongCount(it) != null },
                    thumbnail = thumbnail,
                    playEndpoint = overlayWatch?.let(::toWatchEndpoint),
                    shuffleEndpoint = null,
                    radioEndpoint = null,
                )
            }

            pageType.contains("ALBUM") || browseId?.startsWith("MPRE") == true -> {
                if (browseId == null) return null
                AlbumItem(
                    browseId = browseId,
                    playlistId = overlayWatch?.string("playlistId") ?: browseId,
                    title = title,
                    artists = artistsOf(subtitleRuns).takeIf { it.isNotEmpty() },
                    year = metaParts.lastOrNull()?.toIntOrNull()?.takeIf { it in 1900..2100 },
                    thumbnail = thumbnail.orEmpty(),
                    explicit = explicit,
                )
            }

            else -> null
        }
    }.getOrNull()

    // ------------------------------------------------------------------ builders

    private fun songOf(
        videoId: String,
        title: String,
        runs: List<kotlinx.serialization.json.JsonElement>,
        metaParts: List<String>,
        thumbnail: String?,
        explicit: Boolean,
        watch: JsonObject,
        isVideo: Boolean,
    ): SongItem {
        val artists = artistsOf(runs)
        return SongItem(
            id = videoId,
            title = title,
            artists = artists,
            album = albumOf(metaParts, excludeArtists = artists.map { it.name }),
            duration = metaParts.firstNotNullOfOrNull { it.parseTime() },
            thumbnail = thumbnail.orEmpty(),
            explicit = explicit,
            endpoint = toWatchEndpoint(watch),
            isVideo = isVideo,
        )
    }

    // ------------------------------------------------------------------ helpers

    private fun artistsOf(runs: List<kotlinx.serialization.json.JsonElement>): List<Artist> =
        runs.mapNotNull { element ->
            val run = element.asObject() ?: return@mapNotNull null
            val text = run.string("text")?.trim() ?: return@mapNotNull null
            if (text.isEmpty() || text == SEPARATOR || text == "&" || text == ",") return@mapNotNull null
            val browse = run.singleObject("navigationEndpoint")?.singleObject("browseEndpoint")
            val isArtist = browse.pageType().contains("ARTIST") ||
                browse?.string("browseId")?.startsWith("UC") == true
            if (!isArtist) return@mapNotNull null
            Artist(name = text, id = browse?.string("browseId"))
        }.distinctBy { it.name }

    /** "Song • <artists> • <album> • 3:56": the album is the first leftover metadata part. */
    private fun albumOf(metaParts: List<String>, excludeArtists: List<String>): Album? {
        val candidates = metaParts.filterNot { part ->
            part.parseTime() != null ||
                PageHelper.isMediaTypeMarker(part) ||
                PageHelper.isCountMetadata(part) ||
                part.toIntOrNull()?.let { it in 1900..2100 } == true ||
                excludeArtists.drop(1).any { artist -> part.contains(artist, ignoreCase = true) }
        }
        return candidates.drop(1).firstOrNull()?.let { Album(name = it) }
    }

    private fun JsonObject?.pageType(): String =
        this?.singleObject("browseEndpointContextSupportedConfigs")
            ?.singleObject("browseEndpointContextMusicConfig")
            ?.string("pageType")
            .orEmpty()

    private fun JsonObject?.musicVideoType(): String? =
        this?.singleObject("watchEndpointMusicSupportedConfigs")
            ?.singleObject("watchEndpointMusicConfig")
            ?.string("musicVideoType")

    private fun toWatchEndpoint(watch: JsonObject): WatchEndpoint = WatchEndpoint(
        videoId = watch.string("videoId"),
        playlistId = watch.string("playlistId"),
        params = watch.string("params"),
        index = watch.string("index")?.toIntOrNull(),
    )

    private fun JsonObject.buttonEndpoint(iconType: String): WatchEndpoint? =
        this["buttons"].objects()
            .mapNotNull { it.singleObject("buttonRenderer") }
            .firstOrNull { it.singleObject("icon")?.string("iconType") == iconType }
            ?.let { button -> button.singleObject("command") ?: button.singleObject("navigationEndpoint") }
            ?.singleObject("watchEndpoint")
            ?.let(::toWatchEndpoint)

    private fun JsonObject.explicitFlag(): Boolean {
        fun matches(element: kotlinx.serialization.json.JsonElement): Boolean =
            element.asObject()
                ?.singleObject("musicInlineBadgeRenderer")
                ?.singleObject("icon")
                ?.string("iconType") == "MUSIC_EXPLICIT_BADGE"
        return this["subtitleBadges"].objects().any(::matches) || this["badges"].objects().any(::matches)
    }

    /** Thumbnails come in three wrapper shapes; take the largest URL of whichever is present. */
    private fun JsonObject.bestThumbnail(): String? {
        val container = singleObject("thumbnail") ?: singleObject("thumbnailRenderer") ?: this
        val renderers = listOf(
            container.singleObject("musicThumbnailRenderer"),
            container.singleObject("croppedSquareThumbnailRenderer"),
            container.singleObject("musicAnimatedThumbnailRenderer")?.singleObject("backupRenderer"),
        )
        renderers.forEach { renderer ->
            val url = renderer?.largestThumbnailUrl()
            if (!url.isNullOrBlank()) return url
        }
        return container.singleObject("musicAnimatedThumbnailRenderer")?.largestThumbnailUrl()
    }

    private fun JsonObject.largestThumbnailUrl(): String? {
        val candidates = (singleObject("thumbnail") ?: this)["thumbnails"].objects()
        val url = candidates.mapNotNull { it.string("url") }.lastOrNull()
        return url?.let { if (it.startsWith("//")) "https:$it" else it }
    }
}
