package com.unshoo.pixelmusic.data.remote.youtube

import com.unshoo.pixelmusic.data.model.SearchFilterType
import com.unshoo.pixelmusic.utils.ContentFilterUtils
import java.util.Collections
import java.util.IdentityHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import unshoo.ianshulyadav.pixelmusic.innertube.YouTube
import unshoo.ianshulyadav.pixelmusic.innertube.models.Album
import unshoo.ianshulyadav.pixelmusic.innertube.models.AlbumItem
import unshoo.ianshulyadav.pixelmusic.innertube.models.Artist
import unshoo.ianshulyadav.pixelmusic.innertube.models.ArtistItem
import unshoo.ianshulyadav.pixelmusic.innertube.models.PlaylistItem
import unshoo.ianshulyadav.pixelmusic.innertube.models.SongItem
import unshoo.ianshulyadav.pixelmusic.innertube.models.WatchEndpoint
import unshoo.ianshulyadav.pixelmusic.innertube.models.YTItem
import unshoo.ianshulyadav.pixelmusic.innertube.models.filterExplicit
import unshoo.ianshulyadav.pixelmusic.innertube.models.filterVideo
import unshoo.ianshulyadav.pixelmusic.innertube.pages.SearchSummaryPage

/**
 * YouTube Music raw InnerTube JSON search and parsers.
 */
internal object YouTubeMusicSearch {
    private const val SONG_SEARCH_FILTER = "EgWKAQIIAWoKEAkQBRAKEAMQBA=="
    private const val VIDEO_SEARCH_FILTER = "EgWKAQIQAWoKEAkQChAFEAMQBA=="
    private const val ALBUM_SEARCH_FILTER = "EgWKAQIYAWoKEAkQChAFEAMQBA=="
    private const val ARTIST_SEARCH_FILTER = "EgWKAQIgAWoKEAkQChAFEAMQBA=="
    private const val PLAYLIST_SEARCH_FILTER = "Eg-KAQwIABAAGAAgACgB"

    private val json = Json { ignoreUnknownKeys = true }

    private val TYPE_WORDS = setOf(
        "song", "video", "album", "single", "ep", "artist", "playlist", "podcast", "episode",
        "canción", "vídeo", "álbum", "artista", "lista", "canção", "álbum", "vídeo",
        "chanson", "vidéo", "titel", "lied", "brano", "песня", "видео", "альбом",
    )
    private val DURATION_REGEX = Regex("""^\d{1,2}:\d{2}(?::\d{2})?$""")
    private val TALLY_REGEX = Regex("""^[\d.,]+\s*[KMBkmb]?\s+(?:plays?|views?|subscribers?|monthly\s+listeners?|songs?|tracks?)$""", RegexOption.IGNORE_CASE)
    private val COLUMN_BREAK_RUN = JsonObject(mapOf("text" to JsonPrimitive(" \u2022 ")))

    data class Page(
        val items: List<YTItem>,
        val continuations: List<String>,
        val featuredSongId: String? = null,
    )

    data class ContentRules(
        val hideVideos: Boolean = false,
        val hideExplicit: Boolean = false,
        val blockedWords: List<String> = emptyList(),
    ) {
        fun blocks(item: YTItem): Boolean = when (item) {
            is SongItem -> ContentFilterUtils.matchesFilterKeywords(
                item.title, item.artists.joinToString(", ") { it.name }, item.album?.name, blockedWords,
            )
            is AlbumItem -> ContentFilterUtils.matchesFilterKeywords(
                item.title, item.artists?.joinToString(", ") { it.name }, filterKeywords = blockedWords,
            )
            is PlaylistItem -> ContentFilterUtils.matchesFilterKeywords(
                item.title, item.author?.name, filterKeywords = blockedWords,
            )
            is ArtistItem -> ContentFilterUtils.matchesFilterKeywords(item.title, null, filterKeywords = blockedWords)
        }
    }

    suspend fun firstPage(
        query: String,
        filter: SearchFilterType,
        rules: ContentRules,
        accountKey: String?,
    ): Page = coroutineScope {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return@coroutineScope Page(emptyList(), emptyList())
        if (rules.hideVideos && filter == SearchFilterType.VIDEOS) {
            return@coroutineScope Page(emptyList(), emptyList())
        }

        val page = when (filter) {
            SearchFilterType.ALL -> fetchMixed(trimmed, accountKey)
            SearchFilterType.SONGS -> fetchSongs(trimmed, accountKey)
            SearchFilterType.VIDEOS -> fetchVideos(trimmed, accountKey)
            SearchFilterType.ALBUMS -> fetchAlbums(trimmed, accountKey)
            SearchFilterType.ARTISTS -> fetchArtists(trimmed, accountKey)
            SearchFilterType.PLAYLISTS -> fetchPlaylists(trimmed, accountKey)
        }

        val visible = visibleItems(page.items, filter, rules)
        val featured = (visible.firstOrNull() as? SongItem)?.id?.takeIf { it == page.featuredSongId }
        var resolved = Page(
            items = visible,
            continuations = page.continuations,
            featuredSongId = featured,
        )
        val visited = hashSetOf<List<String>>()
        while (resolved.items.isEmpty() && resolved.continuations.isNotEmpty() && visited.add(resolved.continuations)) {
            resolved = nextPage(resolved.continuations, filter, rules, accountKey)
        }
        resolved
    }

    internal fun summaryPage(summary: SearchSummaryPage, rules: ContentRules): Page {
        val items = visibleItems(summary.summaries.flatMap { it.items }, SearchFilterType.ALL, rules)
        val first = items.firstOrNull()
        return Page(
            items = items,
            continuations = emptyList(),
            featuredSongId = (first as? SongItem)?.id?.takeIf { it == summary.featuredSongId },
        )
    }

    suspend fun nextPage(
        tokens: List<String>,
        filter: SearchFilterType,
        rules: ContentRules,
        accountKey: String?,
    ): Page = coroutineScope {
        val token = tokens.firstOrNull { it.isNotBlank() } ?: return@coroutineScope Page(emptyList(), emptyList())
        val raw = YouTube.rawSearchJson(continuation = token, accountKey = accountKey).rethrowCancellation().getOrThrow()
        val root = json.parseToJsonElement(raw)
        val parsed = parsePageForFilter(root, filter)
        val nextToken = parsed.continuations.filter { it != token }
        Page(
            items = visibleItems(parsed.items, filter, rules),
            continuations = nextToken,
        )
    }

    internal fun visibleItems(
        items: List<YTItem>,
        filter: SearchFilterType,
        rules: ContentRules,
    ): List<YTItem> = items.filter { item ->
        item.id.isNotBlank() && when (filter) {
            SearchFilterType.ALL -> true
            SearchFilterType.SONGS, SearchFilterType.VIDEOS -> item is SongItem
            SearchFilterType.ALBUMS -> item is AlbumItem
            SearchFilterType.ARTISTS -> item is ArtistItem
            SearchFilterType.PLAYLISTS -> item is PlaylistItem
        }
    }.filterExplicit(rules.hideExplicit).filterVideo(rules.hideVideos).filterNot(rules::blocks).distinctBy { it::class to it.id }

    private suspend fun fetchMixed(query: String, accountKey: String?): Page {
        val primary = YouTube.rawSearchJson(query = query, params = null, accountKey = accountKey)
            .rethrowCancellation()
            .getOrNull()
            ?.let { parseMixed(json.parseToJsonElement(it)) }
        if (primary != null && primary.items.isNotEmpty()) return primary

        val fallback = YouTube.rawWebSearchJson(query = query)
            .rethrowCancellation()
            .getOrNull()
            ?.let { parseWebVideos(json.parseToJsonElement(it), isVideo = false) }
            .orEmpty()
        return Page(fallback, emptyList())
    }

    private suspend fun fetchSongs(query: String, accountKey: String?): Page {
        val filtered = YouTube.rawSearchJson(query = query, params = SONG_SEARCH_FILTER, accountKey = accountKey)
            .rethrowCancellation()
            .getOrNull()
            ?.let { parseSongsOnly(json.parseToJsonElement(it), isVideo = false) }
        if (filtered != null && filtered.items.isNotEmpty()) return filtered

        val unfiltered = YouTube.rawSearchJson(query = query, params = null, accountKey = accountKey)
            .rethrowCancellation()
            .getOrNull()
            ?.let { parseSongsOnly(json.parseToJsonElement(it), isVideo = false) }
        if (unfiltered != null && unfiltered.items.isNotEmpty()) return unfiltered

        val webFallback = YouTube.rawWebSearchJson(query = query)
            .rethrowCancellation()
            .getOrNull()
            ?.let { parseWebVideos(json.parseToJsonElement(it), isVideo = false) }
            .orEmpty()
        return Page(webFallback, emptyList())
    }

    private suspend fun fetchVideos(query: String, accountKey: String?): Page {
        val filtered = YouTube.rawSearchJson(query = query, params = VIDEO_SEARCH_FILTER, accountKey = accountKey)
            .rethrowCancellation()
            .getOrNull()
            ?.let { parseSongsOnly(json.parseToJsonElement(it), isVideo = true) }
        if (filtered != null && filtered.items.isNotEmpty()) return filtered

        val webFallback = YouTube.rawWebSearchJson(query = "$query official video")
            .rethrowCancellation()
            .getOrNull()
            ?.let { parseWebVideos(json.parseToJsonElement(it), isVideo = true) }
            .orEmpty()
        return Page(webFallback, emptyList())
    }

    private suspend fun fetchAlbums(query: String, accountKey: String?): Page {
        val direct = YouTube.rawSearchJson(query = query, params = ALBUM_SEARCH_FILTER, accountKey = accountKey)
            .rethrowCancellation()
            .getOrNull()
            ?.let { parseAlbumsOnly(json.parseToJsonElement(it)) }
        if (direct != null && direct.items.isNotEmpty()) return direct

        val unfiltered = YouTube.rawSearchJson(query = query, params = null, accountKey = accountKey)
            .rethrowCancellation()
            .getOrNull()
            ?.let { parseAlbumsOnly(json.parseToJsonElement(it)) }
        if (unfiltered != null && unfiltered.items.isNotEmpty()) return unfiltered

        if (!query.contains("album", ignoreCase = true)) {
            val albumQuery = YouTube.rawSearchJson(query = "$query album", params = null, accountKey = accountKey)
                .rethrowCancellation()
                .getOrNull()
                ?.let { parseAlbumsOnly(json.parseToJsonElement(it)) }
            if (albumQuery != null && albumQuery.items.isNotEmpty()) return albumQuery
        }
        return Page(emptyList(), emptyList())
    }

    private suspend fun fetchArtists(query: String, accountKey: String?): Page {
        val direct = YouTube.rawSearchJson(query = query, params = ARTIST_SEARCH_FILTER, accountKey = accountKey)
            .rethrowCancellation()
            .getOrNull()
            ?.let { parseArtistsOnly(json.parseToJsonElement(it)) }
        if (direct != null && direct.items.isNotEmpty()) return direct

        val webFallback = YouTube.rawWebSearchJson(query = query)
            .rethrowCancellation()
            .getOrNull()
            ?.let { parseArtistsOnly(json.parseToJsonElement(it)) }
            ?: Page(emptyList(), emptyList())
        return webFallback
    }

    private suspend fun fetchPlaylists(query: String, accountKey: String?): Page {
        val direct = YouTube.rawSearchJson(query = query, params = PLAYLIST_SEARCH_FILTER, accountKey = accountKey)
            .rethrowCancellation()
            .getOrNull()
            ?.let { parsePlaylistsOnly(json.parseToJsonElement(it)) }
        if (direct != null && direct.items.isNotEmpty()) return direct

        val webFallback = YouTube.rawWebSearchJson(query = query, params = PLAYLIST_SEARCH_FILTER)
            .rethrowCancellation()
            .getOrNull()
            ?.let { parsePlaylistsOnly(json.parseToJsonElement(it)) }
            ?: Page(emptyList(), emptyList())
        return webFallback
    }

    private fun parsePageForFilter(root: JsonElement, filter: SearchFilterType): Page = when (filter) {
        SearchFilterType.ALL -> parseMixed(root)
        SearchFilterType.SONGS -> parseSongsOnly(root, isVideo = false)
        SearchFilterType.VIDEOS -> parseSongsOnly(root, isVideo = true)
        SearchFilterType.ALBUMS -> parseAlbumsOnly(root)
        SearchFilterType.ARTISTS -> parseArtistsOnly(root)
        SearchFilterType.PLAYLISTS -> parsePlaylistsOnly(root)
    }

    // ---- Mixed ("All") parser -----------------------------------------------

    private fun parseMixed(root: JsonElement): Page {
        val items = mutableListOf<YTItem>()
        val seenKeys = hashSetOf<Pair<Any, String>>()
        val cardRowRenderers = Collections.newSetFromMap(IdentityHashMap<JsonObject, Boolean>())
        var featuredSongId: String? = null

        fun addUnique(item: YTItem?) {
            if (item != null && item.id.isNotBlank() && seenKeys.add(item::class to item.id)) {
                items += item
            }
        }

        val cards = mutableListOf<JsonObject>()
        collectObjects(root, "musicCardShelfRenderer", cards)
        cards.forEachIndexed { cardIndex, card ->
            val cardBrowseId = card.obj("onTap")?.obj("browseEndpoint")?.string("browseId")
            val primary: YTItem? = when {
                cardBrowseId != null && cardBrowseId.startsWith("UC") -> parseCardShelfArtist(card, cardBrowseId)
                cardBrowseId != null && (cardBrowseId.startsWith("MPRE") || cardBrowseId.startsWith("OLAK")) ->
                    parseCardShelfAlbum(card, cardBrowseId)
                cardBrowseId != null && (cardBrowseId.startsWith("VL") || cardBrowseId.startsWith("PL") || cardBrowseId.startsWith("RD")) ->
                    parseCardShelfPlaylist(card, cardBrowseId)
                else -> parseCardShelfSong(card)?.also { song ->
                    if (cardIndex == 0 && featuredSongId == null) featuredSongId = song.id
                }
            }
            addUnique(primary)

            val defaultArtist = (primary as? ArtistItem)?.let { Artist(name = it.title, id = it.id) }
            val nestedRows = mutableListOf<JsonObject>()
            collectObjects(card, "musicResponsiveListItemRenderer", nestedRows)
            nestedRows.forEach { row ->
                cardRowRenderers.add(row)
                addUnique(parseMixedRow(row, defaultArtist))
            }
        }

        val rows = mutableListOf<JsonObject>()
        collectObjects(root, "musicResponsiveListItemRenderer", rows)
        rows.forEach { row ->
            if (row in cardRowRenderers || isSuggestionItem(row)) return@forEach
            addUnique(parseMixedRow(row, defaultArtist = null))
        }

        val token = genericContinuationToken(root)
        return Page(items = items, continuations = listOfNotNull(token), featuredSongId = featuredSongId)
    }

    private fun parseMixedRow(renderer: JsonObject, defaultArtist: Artist?): YTItem? {
        val browseId = renderer.obj("navigationEndpoint")?.obj("browseEndpoint")?.string("browseId")
        if (!browseId.isNullOrBlank()) {
            when {
                browseId.startsWith("UC") -> return parseArtistRow(renderer, browseId)
                browseId.startsWith("MPRE") || browseId.startsWith("OLAK") -> return parseAlbumRow(renderer, browseId)
                browseId.startsWith("VL") || browseId.startsWith("PL") || browseId.startsWith("RD") -> {
                    val details = rowDetailRuns(renderer).mapNotNull { it.string("text") }.joinToString(" ").lowercase()
                    val isAlbumLike = details.contains("album") || details.contains("single") || details.contains("ep")
                    return if (isAlbumLike) parseAlbumRow(renderer, browseId) else parsePlaylistRow(renderer, browseId)
                }
            }
        }
        return parseSong(renderer, defaultArtist)
    }

    // ---- Filtered parsers (Songs, Videos, Albums, Artists, Playlists) -------

    private fun parseSongsOnly(root: JsonElement, isVideo: Boolean): Page {
        val songs = mutableListOf<SongItem>()
        val cards = mutableListOf<JsonObject>()
        collectObjects(root, "musicCardShelfRenderer", cards)
        cards.mapNotNull { parseCardShelfSong(it, forceVideo = isVideo) }.forEach { songs += it }

        val rows = mutableListOf<JsonObject>()
        collectObjects(root, "musicResponsiveListItemRenderer", rows)
        rows.filterNot(::isSuggestionItem).mapNotNull { parseSong(it, forceVideo = isVideo) }.forEach { songs += it }

        if (songs.isEmpty()) {
            songs += parseWebVideos(root, isVideo = isVideo)
        }
        val token = genericContinuationToken(root)
        return Page(songs.distinctBy { it.id }, listOfNotNull(token))
    }

    private fun parseWebVideos(root: JsonElement, isVideo: Boolean): List<SongItem> {
        val videos = mutableListOf<JsonObject>()
        collectObjects(root, "videoRenderer", videos)
        collectObjects(root, "compactVideoRenderer", videos)
        return videos.mapNotNull { renderer ->
            val videoId = renderer.string("videoId")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val title = renderer.obj("title")?.array("runs")?.joinToString("") { it.asObject()?.string("text").orEmpty() }
                ?.trim()?.takeIf { it.isNotBlank() }
                ?: renderer.obj("title")?.string("simpleText")?.trim()?.takeIf { it.isNotBlank() }
                ?: return@mapNotNull null
            val artist = extractArtistLine(bylineRuns(renderer.obj("ownerText")))
                ?: extractArtistLine(bylineRuns(renderer.obj("shortBylineText")))
                ?: "Unknown artist"
            val duration = renderer.obj("lengthText")?.string("simpleText")?.let(::parseDuration)
                ?: renderer.string("lengthSeconds")?.toIntOrNull()
            val thumbs = renderer.obj("thumbnail")?.array("thumbnails")
            val artwork = thumbs?.lastOrNull()?.asObject()?.string("url")?.highResolutionArtwork().orEmpty()
            SongItem(
                id = videoId,
                title = title,
                artists = listOf(Artist(name = artist, id = null)),
                album = null,
                duration = duration,
                thumbnail = artwork,
                endpoint = WatchEndpoint(videoId = videoId),
                isVideo = isVideo,
            )
        }.distinctBy { it.id }
    }

    private fun parseAlbumsOnly(root: JsonElement): Page {
        val items = mutableListOf<AlbumItem>()
        val rows = mutableListOf<JsonObject>()
        collectObjects(root, "musicResponsiveListItemRenderer", rows)
        rows.forEach { renderer ->
            val browseId = renderer.obj("navigationEndpoint")?.obj("browseEndpoint")?.string("browseId") ?: return@forEach
            if (!browseId.startsWith("MPRE") && !browseId.startsWith("VL") &&
                !browseId.startsWith("OLAK") && !browseId.startsWith("PL")
            ) return@forEach
            if (!browseId.startsWith("MPRE") && !browseId.startsWith("OLAK")) {
                val sub = rowDetailRuns(renderer).mapNotNull { it.string("text") }.joinToString(" ").lowercase()
                if (!sub.contains("album") && !sub.contains("single") && !sub.contains("ep") && !sub.contains("disc")) {
                    return@forEach
                }
            }
            parseAlbumRow(renderer, browseId)?.let { items += it }
        }
        val twoRows = mutableListOf<JsonObject>()
        collectObjects(root, "musicTwoRowItemRenderer", twoRows)
        twoRows.forEach { renderer ->
            val browseId = renderer.obj("navigationEndpoint")?.obj("browseEndpoint")?.string("browseId")
                ?: renderer.obj("title")?.array("runs")?.firstOrNull()?.asObject()?.obj("navigationEndpoint")?.obj("browseEndpoint")?.string("browseId")
                ?: return@forEach
            if (!browseId.startsWith("MPRE") && !browseId.startsWith("OLAK")) return@forEach
            parseTwoRowAlbum(renderer, browseId)?.let { items += it }
        }
        return Page(items.distinctBy { it.browseId }, listOfNotNull(genericContinuationToken(root)))
    }

    private fun parseArtistsOnly(root: JsonElement): Page {
        val items = mutableListOf<ArtistItem>()
        val rows = mutableListOf<JsonObject>()
        collectObjects(root, "musicResponsiveListItemRenderer", rows)
        rows.forEach { renderer ->
            val browseId = renderer.obj("navigationEndpoint")?.obj("browseEndpoint")?.string("browseId") ?: return@forEach
            if (!browseId.startsWith("UC")) return@forEach
            parseArtistRow(renderer, browseId)?.let { items += it }
        }
        val twoRows = mutableListOf<JsonObject>()
        collectObjects(root, "musicTwoRowItemRenderer", twoRows)
        twoRows.forEach { renderer ->
            val browseId = renderer.obj("navigationEndpoint")?.obj("browseEndpoint")?.string("browseId")
                ?: renderer.obj("title")?.array("runs")?.firstOrNull()?.asObject()?.obj("navigationEndpoint")?.obj("browseEndpoint")?.string("browseId")
                ?: return@forEach
            if (!browseId.startsWith("UC")) return@forEach
            val name = renderer.obj("title")?.array("runs")?.joinToString("") { it.asObject()?.string("text").orEmpty() }
                ?.trim()?.takeIf { it.isNotBlank() } ?: return@forEach
            items += ArtistItem(
                id = browseId,
                title = name,
                thumbnail = extractThumbnailsUrl(renderer),
                shuffleEndpoint = null,
                radioEndpoint = null,
            )
        }
        return Page(items.distinctBy { it.id }, listOfNotNull(genericContinuationToken(root)))
    }

    private fun parsePlaylistsOnly(root: JsonElement): Page {
        val renderers = mutableListOf<JsonObject>()
        collectObjects(root, "musicResponsiveListItemRenderer", renderers)
        collectObjects(root, "musicTwoRowItemRenderer", renderers)
        collectObjects(root, "gridPlaylistRenderer", renderers)
        collectObjects(root, "musicGridItemRenderer", renderers)
        collectObjects(root, "playlistRenderer", renderers)
        val items = renderers.mapNotNull { renderer ->
            val nav = renderer.obj("navigationEndpoint")?.obj("browseEndpoint")
                ?: renderer.obj("title")?.array("runs")?.firstOrNull()?.asObject()?.obj("navigationEndpoint")?.obj("browseEndpoint")
                ?: renderer.obj("thumbnailOverlay")?.obj("musicItemThumbnailOverlayRenderer")?.obj("content")
                    ?.obj("musicPlayButtonRenderer")?.obj("playNavigationEndpoint")?.obj("watchEndpoint")
                ?: renderer.obj("onTap")?.obj("browseEndpoint")
            val browseId = nav?.string("browseId") ?: nav?.string("playlistId") ?: return@mapNotNull null
            val playlistId = browseId.removePrefix("VL")
            if (!playlistId.startsWith("PL") && !playlistId.startsWith("RD")) return@mapNotNull null
            parsePlaylistRow(renderer, playlistId)
        }
        return Page(items.distinctBy { it.id }, listOfNotNull(genericContinuationToken(root)))
    }

    // ---- Card & Row Parsers -------------------------------------------------

    private fun parseCardShelfSong(renderer: JsonObject, forceVideo: Boolean = false): SongItem? {
        val videoId = directWatchVideoId(renderer)
            ?: renderer.obj("title")?.array("runs")?.firstOrNull()?.asObject()
                ?.obj("navigationEndpoint")?.obj("watchEndpoint")?.string("videoId")
            ?: renderer.obj("onTap")?.obj("watchEndpoint")?.string("videoId")
            ?: findString(renderer, "videoId")
            ?: return null
        val title = renderer.obj("title")?.array("runs")?.joinToString("") { it.asObject()?.string("text").orEmpty() }
            ?.trim()?.takeIf { it.isNotBlank() }
            ?: renderer.obj("title")?.string("simpleText")?.trim()?.takeIf { it.isNotBlank() }
            ?: return null
        val subRuns = renderer.obj("subtitle")?.array("runs")?.mapNotNull { it.asObject() }.orEmpty()
        val artists = extractArtists(subRuns)
        val album = extractAlbum(subRuns)
        val duration = subRuns.mapNotNull { it.string("text") }.firstNotNullOfOrNull(::parseDuration)
        val artwork = extractThumbnailsUrl(renderer).orEmpty()
        val isVideo = forceVideo || subRuns.any { it.string("text")?.trim()?.equals("video", ignoreCase = true) == true } ||
            hasNonSquareThumbnail(renderer)
        val isExplicit = hasExplicitBadge(renderer)
        return SongItem(
            id = videoId,
            title = title,
            artists = artists,
            album = album,
            duration = duration,
            thumbnail = artwork,
            explicit = isExplicit,
            endpoint = WatchEndpoint(videoId = videoId),
            isVideo = isVideo,
        )
    }

    private fun parseCardShelfArtist(renderer: JsonObject, browseId: String): ArtistItem? {
        val title = renderer.obj("title")?.array("runs")?.joinToString("") { it.asObject()?.string("text").orEmpty() }
            ?.trim()?.takeIf { it.isNotBlank() } ?: return null
        return ArtistItem(
            id = browseId,
            title = title,
            thumbnail = extractThumbnailsUrl(renderer),
            shuffleEndpoint = null,
            radioEndpoint = null,
            subscriberCountText = renderer.obj("subtitle")?.array("runs")?.joinToString("") { it.asObject()?.string("text").orEmpty() },
        )
    }

    private fun parseCardShelfAlbum(renderer: JsonObject, browseId: String): AlbumItem? {
        val title = renderer.obj("title")?.array("runs")?.joinToString("") { it.asObject()?.string("text").orEmpty() }
            ?.trim()?.takeIf { it.isNotBlank() } ?: return null
        val subRuns = renderer.obj("subtitle")?.array("runs")?.mapNotNull { it.asObject() }.orEmpty()
        val artists = extractArtists(subRuns).takeIf { it.isNotEmpty() }
        val playlistId = findString(renderer, "playlistId")?.takeIf { it.isNotBlank() } ?: browseId
        return AlbumItem(
            browseId = browseId,
            playlistId = playlistId,
            title = title,
            artists = artists,
            year = subRuns.mapNotNull { it.string("text")?.trim()?.toIntOrNull() }.lastOrNull { it in 1900..2100 },
            thumbnail = extractThumbnailsUrl(renderer).orEmpty(),
            explicit = hasExplicitBadge(renderer),
        )
    }

    private fun parseCardShelfPlaylist(renderer: JsonObject, browseId: String): PlaylistItem? {
        val title = renderer.obj("title")?.array("runs")?.joinToString("") { it.asObject()?.string("text").orEmpty() }
            ?.trim()?.takeIf { it.isNotBlank() } ?: return null
        val subRuns = renderer.obj("subtitle")?.array("runs")?.mapNotNull { it.asObject() }.orEmpty()
        val author = extractArtistLine(subRuns)?.let { Artist(name = it, id = null) }
        return PlaylistItem(
            id = browseId.removePrefix("VL"),
            title = title,
            author = author,
            songCountText = subRuns.mapNotNull { it.string("text") }.lastOrNull { "song" in it.lowercase() || "track" in it.lowercase() },
            thumbnail = extractThumbnailsUrl(renderer),
            playEndpoint = null,
            shuffleEndpoint = null,
            radioEndpoint = null,
        )
    }

    private fun parseSong(renderer: JsonObject, defaultArtist: Artist? = null, forceVideo: Boolean = false): SongItem? {
        if (isSuggestionItem(renderer)) return null
        val videoId = directWatchVideoId(renderer)
            ?: findString(renderer, "videoId")
            ?: return null
        val columns = renderer.array("flexColumns")
        val titleRuns = columns?.getOrNull(0)?.asObject()
            ?.obj("musicResponsiveListItemFlexColumnRenderer")?.obj("text")?.array("runs")
        val title = titleRuns?.joinToString("") { it.asObject()?.string("text").orEmpty() }
            ?.trim()?.takeIf { it.isNotBlank() }
            ?: columns?.getOrNull(0)?.asObject()
                ?.obj("musicResponsiveListItemFlexColumnRenderer")?.obj("text")?.string("simpleText")
                ?.trim()?.takeIf { it.isNotBlank() }
            ?: renderer.obj("title")?.array("runs")?.joinToString("") { it.asObject()?.string("text").orEmpty() }
                ?.trim()?.takeIf { it.isNotBlank() }
            ?: renderer.obj("title")?.string("simpleText")?.trim()?.takeIf { it.isNotBlank() }
            ?: return null

        val allDetailRuns = rowDetailRuns(renderer) +
            renderer.array("fixedColumns")?.flatMap { col ->
                col.asObject()?.obj("musicResponsiveListItemFixedColumnRenderer")?.obj("text")?.array("runs")
                    ?.mapNotNull { it.asObject() }.orEmpty()
            }.orEmpty() +
            renderer.obj("subtitle")?.array("runs")?.mapNotNull { it.asObject() }.orEmpty()

        val artists = extractArtists(allDetailRuns).ifEmpty {
            listOfNotNull(defaultArtist)
        }
        val album = extractAlbum(allDetailRuns)
        val duration = allDetailRuns.mapNotNull { it.string("text") }.firstNotNullOfOrNull(::parseDuration)
            ?: renderer.string("lengthSeconds")?.toIntOrNull()
        val artwork = extractThumbnailsUrl(renderer).orEmpty()
        val isVideo = forceVideo || allDetailRuns.any { it.string("text")?.trim()?.equals("video", ignoreCase = true) == true } ||
            hasNonSquareThumbnail(renderer)
        return SongItem(
            id = videoId,
            title = title,
            artists = artists,
            album = album,
            duration = duration,
            thumbnail = artwork,
            explicit = hasExplicitBadge(renderer),
            endpoint = WatchEndpoint(videoId = videoId),
            isVideo = isVideo,
        )
    }

    private fun parseArtistRow(renderer: JsonObject, browseId: String): ArtistItem? {
        val name = rowTitle(renderer) ?: return null
        return ArtistItem(
            id = browseId,
            title = name,
            thumbnail = extractThumbnailsUrl(renderer),
            shuffleEndpoint = null,
            radioEndpoint = null,
        )
    }

    private fun parseAlbumRow(renderer: JsonObject, browseId: String): AlbumItem? {
        val title = rowTitle(renderer) ?: return null
        val details = rowDetailRuns(renderer)
        val artists = extractArtists(details).takeIf { it.isNotEmpty() }
        val playlistId = findString(renderer, "playlistId")?.takeIf { it.isNotBlank() } ?: browseId
        return AlbumItem(
            browseId = browseId,
            playlistId = playlistId,
            title = title,
            artists = artists,
            year = details.mapNotNull { it.string("text")?.trim()?.toIntOrNull() }.lastOrNull { it in 1900..2100 },
            thumbnail = extractThumbnailsUrl(renderer).orEmpty(),
            explicit = hasExplicitBadge(renderer),
        )
    }

    private fun parseTwoRowAlbum(renderer: JsonObject, browseId: String): AlbumItem? {
        val title = renderer.obj("title")?.array("runs")?.joinToString("") { it.asObject()?.string("text").orEmpty() }
            ?.trim()?.takeIf { it.isNotBlank() } ?: return null
        val details = renderer.obj("subtitle")?.array("runs")?.mapNotNull { it.asObject() }.orEmpty()
        val artists = extractArtists(details).takeIf { it.isNotEmpty() }
        val playlistId = findString(renderer, "playlistId")?.takeIf { it.isNotBlank() } ?: browseId
        return AlbumItem(
            browseId = browseId,
            playlistId = playlistId,
            title = title,
            artists = artists,
            year = details.mapNotNull { it.string("text")?.trim()?.toIntOrNull() }.lastOrNull { it in 1900..2100 },
            thumbnail = extractThumbnailsUrl(renderer).orEmpty(),
            explicit = hasExplicitBadge(renderer),
        )
    }

    private fun parsePlaylistRow(renderer: JsonObject, playlistId: String): PlaylistItem? {
        val title = rowTitle(renderer)
            ?: renderer.obj("title")?.array("runs")?.joinToString("") { it.asObject()?.string("text").orEmpty() }?.trim()
            ?: renderer.obj("title")?.string("simpleText")?.trim()
            ?: return null
        if (title.isBlank()) return null
        val subRuns = rowDetailRuns(renderer).ifEmpty {
            renderer.obj("subtitle")?.array("runs")?.mapNotNull { it.asObject() }.orEmpty()
        }
        val authorName = subRuns.firstOrNull {
            it.obj("navigationEndpoint")?.obj("browseEndpoint")?.string("browseId")?.startsWith("UC") == true
        }?.string("text") ?: subRuns.firstOrNull()?.string("text")?.takeUnless { it.equals("Playlist", ignoreCase = true) }
        val songCountText = subRuns.mapNotNull { it.string("text") }
            .lastOrNull { "song" in it.lowercase() || "track" in it.lowercase() }
        return PlaylistItem(
            id = playlistId.removePrefix("VL"),
            title = title,
            author = authorName?.trim()?.takeIf { it.isNotBlank() }?.let { Artist(name = it, id = null) },
            songCountText = songCountText,
            thumbnail = extractThumbnailsUrl(renderer),
            playEndpoint = null,
            shuffleEndpoint = null,
            radioEndpoint = null,
        )
    }

    // ---- Low-level JSON helpers ---------------------------------------------

    private fun rowTitle(renderer: JsonObject): String? =
        renderer.array("flexColumns")?.getOrNull(0)?.asObject()
            ?.obj("musicResponsiveListItemFlexColumnRenderer")?.obj("text")?.array("runs")
            ?.joinToString("") { it.asObject()?.string("text").orEmpty() }
            ?.trim()?.takeIf { it.isNotBlank() }

    private fun rowDetailRuns(renderer: JsonObject): List<JsonObject> {
        val columns = renderer.array("flexColumns") ?: return emptyList()
        return (1 until columns.size).flatMap { idx ->
            val runs = columns.getOrNull(idx)?.asObject()
                ?.obj("musicResponsiveListItemFlexColumnRenderer")?.obj("text")?.array("runs")
                ?.mapNotNull { it.asObject() }.orEmpty()
            if (runs.isEmpty()) runs else runs + COLUMN_BREAK_RUN
        }
    }

    private fun directWatchVideoId(renderer: JsonObject): String? =
        renderer.obj("playlistItemData")?.string("videoId")
            ?: renderer.obj("navigationEndpoint")?.obj("watchEndpoint")?.string("videoId")
            ?: (renderer.obj("overlay") ?: renderer.obj("thumbnailOverlay"))
                ?.obj("musicItemThumbnailOverlayRenderer")
                ?.obj("content")?.obj("musicPlayButtonRenderer")
                ?.obj("playNavigationEndpoint")?.obj("watchEndpoint")?.string("videoId")
            ?: renderer.obj("onTap")?.obj("watchEndpoint")?.string("videoId")
            ?: renderer.array("flexColumns")?.firstOrNull()?.asObject()
                ?.obj("musicResponsiveListItemFlexColumnRenderer")?.obj("text")
                ?.array("runs")?.firstOrNull()?.asObject()
                ?.obj("navigationEndpoint")?.obj("watchEndpoint")?.string("videoId")
            ?: renderer.obj("doubleTapCommand")?.obj("watchEndpoint")?.string("videoId")

    private fun extractArtists(runs: List<JsonObject>): List<Artist> {
        val linked = runs.filter { it.isArtistRun() }.mapNotNull { run ->
            val name = run.string("text")?.trim()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            Artist(name = name, id = run.obj("navigationEndpoint")?.obj("browseEndpoint")?.string("browseId"))
        }
        if (linked.isNotEmpty()) return linked.distinctBy { it.name to it.id }
        val line = extractArtistLine(runs)?.takeIf { it.isNotBlank() } ?: return emptyList()
        return listOf(Artist(name = line, id = null))
    }

    private fun extractAlbum(runs: List<JsonObject>): Album? {
        for (run in runs) {
            val browseId = run.obj("navigationEndpoint")?.obj("browseEndpoint")?.string("browseId")
                ?.takeIf { it.startsWith("MPRE") } ?: continue
            val name = run.string("text")?.trim()?.takeIf { it.isNotBlank() } ?: continue
            return Album(name = name, id = browseId)
        }
        return null
    }

    private fun extractArtistLine(runs: List<JsonObject>): String? {
        if (runs.isEmpty()) return null
        val segments = mutableListOf<MutableList<JsonObject>>(mutableListOf())
        for (run in runs) {
            if (run.string("text").orEmpty().isBylineSeparator()) segments.add(mutableListOf())
            else segments.last() += run
        }
        fun List<JsonObject>.joined(): String =
            joinToString("") { it.string("text").orEmpty() }.replace(Regex("\\s+"), " ").trim()

        segments.firstOrNull { seg -> seg.any { it.isArtistRun() } }?.let { seg ->
            val first = seg.indexOfFirst { it.isArtistRun() }
            val last = seg.indexOfLast { it.isArtistRun() }
            val line = seg.subList(first, last + 1).joined()
            if (line.isLikelyArtistDetail()) return line
            seg.getOrNull(first)?.string("text")?.trim()?.takeIf { it.isNotBlank() }?.let { return it }
        }
        return segments.map { it.joined() }.firstOrNull { it.isLikelyArtistDetail() }
    }

    private fun JsonObject.isArtistRun(): Boolean {
        val browse = obj("navigationEndpoint")?.obj("browseEndpoint") ?: return false
        val id = browse.string("browseId").orEmpty()
        val pageType = browse.obj("browseEndpointContextSupportedConfigs")
            ?.obj("browseEndpointContextMusicConfig")?.string("pageType").orEmpty()
        return id.startsWith("UC") || pageType == "MUSIC_PAGE_TYPE_ARTIST"
    }

    private fun String.isBylineSeparator(): Boolean {
        val t = trim()
        return t == "•" || t == "·" || t == "|" || t == "/"
    }

    private fun String.isLikelyArtistDetail(): Boolean {
        if (isBlank()) return false
        val lower = lowercase()
        if (lower in TYPE_WORDS || DURATION_REGEX.matches(this) || TALLY_REGEX.matches(this)) return false
        if (toIntOrNull() in 1900..2100) return false
        return true
    }

    private fun bylineRuns(obj: JsonObject?): List<JsonObject> =
        obj?.array("runs")?.mapNotNull { it.asObject() }.orEmpty()

    private fun parseDuration(value: String): Int? {
        val parts = value.trim().split(':').mapNotNull(String::toIntOrNull)
        if (parts.size !in 2..3) return null
        return parts.fold(0) { total, part -> total * 60 + part }
    }

    private fun extractThumbnailsUrl(renderer: JsonElement): String? {
        val foundArrays = mutableListOf<JsonArray>()
        fun findThumbnails(el: JsonElement) {
            when (el) {
                is JsonObject -> {
                    el.array("thumbnails")?.takeIf { it.isNotEmpty() }?.let { foundArrays += it }
                    el.values.forEach { findThumbnails(it) }
                }
                is JsonArray -> el.forEach { findThumbnails(it) }
                else -> Unit
            }
        }
        val thumbnailNode = renderer.asObject()?.let {
            it.obj("thumbnail") ?: it.obj("thumbnailRenderer") ?: it
        } ?: renderer
        findThumbnails(thumbnailNode)
        val bestArray = foundArrays.firstOrNull { it.isNotEmpty() } ?: return null
        val bestUrl = bestArray.lastOrNull()?.asObject()?.string("url")
            ?: bestArray.firstOrNull()?.asObject()?.string("url")
            ?: return null
        val formatted = if (bestUrl.startsWith("//")) "https:$bestUrl" else bestUrl
        return formatted.highResolutionArtwork()
    }

    private fun hasNonSquareThumbnail(renderer: JsonObject): Boolean {
        val thumbs = renderer.obj("thumbnail")?.obj("musicThumbnailRenderer")
            ?.obj("thumbnail")?.array("thumbnails") ?: return false
        val last = thumbs.lastOrNull()?.asObject() ?: return false
        val w = last.int("width") ?: return false
        val h = last.int("height") ?: return false
        return h > 0 && w > h * 1.25
    }

    private fun hasExplicitBadge(renderer: JsonObject): Boolean {
        val badges = renderer.array("badges") ?: renderer.array("subtitleBadges") ?: return false
        return badges.any {
            it.asObject()?.obj("musicInlineBadgeRenderer")?.obj("icon")?.string("iconType") == "MUSIC_EXPLICIT_BADGE"
        }
    }

    private fun String.highResolutionArtwork(): String {
        val url = if (startsWith("//")) "https:$this" else this
        return if ((url.contains("googleusercontent.com") || url.contains("ggpht.com")) && '=' in url) {
            url.substringBeforeLast('=') + "=w544-h544-l90-rj"
        } else url
    }

    private fun isSuggestionItem(renderer: JsonObject): Boolean {
        val editEndpoints = mutableListOf<JsonObject>()
        collectObjects(renderer, "playlistEditEndpoint", editEndpoints)
        if (editEndpoints.isNotEmpty()) {
            val hasAdd = editEndpoints.any { ep ->
                ep.array("actions")?.any { act ->
                    val a = act.asObject()?.string("action").orEmpty()
                    a.contains("ACTION_ADD", ignoreCase = true) || a.contains("ADD_VIDEO", ignoreCase = true)
                } == true
            }
            if (hasAdd) return true
        }
        return false
    }

    private fun genericContinuationToken(root: JsonElement): String? {
        val commands = mutableListOf<JsonObject>()
        collectObjects(root, "continuationCommand", commands)
        commands.firstNotNullOfOrNull { cmd ->
            cmd.string("token")?.takeIf(String::isNotBlank)
        }?.let { return it }

        val legacyItems = mutableListOf<JsonObject>()
        collectObjects(root, "nextContinuationData", legacyItems)
        return legacyItems.firstNotNullOfOrNull { it.string("continuation")?.takeIf(String::isNotBlank) }
    }

    private fun collectObjects(element: JsonElement, key: String, output: MutableList<JsonObject>) {
        when (element) {
            is JsonObject -> element.forEach { (name, child) ->
                if (name == key && child is JsonObject) output += child
                collectObjects(child, key, output)
            }
            is JsonArray -> element.forEach { collectObjects(it, key, output) }
            else -> Unit
        }
    }

    private fun findString(element: JsonElement, key: String): String? = when (element) {
        is JsonObject -> (element[key] as? JsonPrimitive)?.contentOrNull
            ?: element.values.firstNotNullOfOrNull { findString(it, key) }
        is JsonArray -> element.firstNotNullOfOrNull { findString(it, key) }
        else -> null
    }

    private fun JsonObject.obj(key: String): JsonObject? = this[key] as? JsonObject
    private fun JsonObject.array(key: String): JsonArray? = this[key] as? JsonArray
    private fun JsonObject.string(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull
    private fun JsonObject.int(key: String): Int? = string(key)?.toIntOrNull()
    private fun JsonElement.asObject(): JsonObject? = this as? JsonObject
    private fun JsonElement.obj(key: String): JsonObject? = (this as? JsonObject)?.obj(key)
    private fun JsonElement.array(key: String): JsonArray? = (this as? JsonObject)?.array(key)
    private fun JsonElement.string(key: String): String? = (this as? JsonObject)?.string(key)

    private fun <T> Result<T>.rethrowCancellation(): Result<T> =
        onFailure { if (it is CancellationException) throw it }
}
