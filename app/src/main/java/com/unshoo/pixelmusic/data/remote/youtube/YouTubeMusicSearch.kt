package com.unshoo.pixelmusic.data.remote.youtube

import com.unshoo.pixelmusic.data.model.SearchFilterType
import com.unshoo.pixelmusic.utils.ContentFilterUtils
import kotlinx.coroutines.CancellationException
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
import java.util.Locale

/**
 * YouTube Music search adapted from BitChord's unified InnerTube parser.
 */
internal object YouTubeMusicSearch {
    private val json = Json { ignoreUnknownKeys = true }

    private val TYPE_WORDS = setOf(
        "song", "video", "album", "single", "ep", "artist", "playlist", "podcast", "episode",
        "canción", "vídeo", "álbum", "artista", "lista", "canção", "chanson", "vidéo",
        "titel", "lied", "brano", "песня", "видео", "альбом",
    )
    private val DURATION = Regex("""^\d{1,2}:\d{2}(?::\d{2})?$""")
    private val TALLY = Regex("""^[\d.,]+\s*[KMBkmb]?\s+(?:plays?|views?|subscribers?|monthly\s+listeners?|songs?|tracks?)$""", RegexOption.IGNORE_CASE)

    private val filterParams = mapOf(
        SearchFilterType.ALL to null,
        SearchFilterType.SONGS to "EgWKAQIIAWoKEAkQBRAKEAMQBA==",
        SearchFilterType.VIDEOS to "EgWKAQIQAWoKEAkQChAFEAMQBA==",
        SearchFilterType.ALBUMS to "EgWKAQIYAWoKEAkQChAFEAMQBA==",
        SearchFilterType.ARTISTS to "EgWKAQIgAWoKEAkQChAFEAMQBA==",
        SearchFilterType.PLAYLISTS to "Eg-KAQwIABAAGAAgACgB",
    )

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
    ): Page {
        val trimmed = query.trim()
        if (trimmed.isBlank() || (rules.hideVideos && filter == SearchFilterType.VIDEOS)) {
            return Page(emptyList(), emptyList())
        }
        val raw = YouTube.rawSearchJson(
            query = trimmed,
            params = filterParams[filter],
            accountKey = accountKey,
        ).rethrowCancellation().getOrThrow()
        var page = parseSearchPage(json.parseToJsonElement(raw), filter, rules)
        val visited = hashSetOf<List<String>>()
        while (page.items.isEmpty() && page.continuations.isNotEmpty() && visited.add(page.continuations)) {
            page = nextPage(page.continuations, filter, rules, accountKey)
        }
        return page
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
    ): Page {
        val token = tokens.firstOrNull { it.isNotBlank() } ?: return Page(emptyList(), emptyList())
        val raw = YouTube.rawSearchJson(continuation = token, accountKey = accountKey)
            .rethrowCancellation()
            .getOrThrow()
        val parsed = parseSearchPage(json.parseToJsonElement(raw), filter, rules)
        return parsed.copy(continuations = parsed.continuations.filter { it != token })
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

    // ---- BitChord unified search parser -------------------------------------

    private data class Credits(
        val artistId: String? = null,
        val artistName: String? = null,
        val artists: List<Artist> = emptyList(),
        val album: Album? = null,
    )

    private fun parseSearchPage(root: JsonElement, filter: SearchFilterType, rules: ContentRules): Page {
        val includeVideos = filter == SearchFilterType.VIDEOS
        val cards = if (includeVideos) emptyList() else collectRenderers(root, "musicCardShelfRenderer")
        var rawFeaturedSongId: String? = null

        val topResults = cards.mapIndexedNotNull { index, card ->
            parseCardShelfSong(card)?.also { song ->
                if (index == 0 && !song.isVideo) rawFeaturedSongId = song.id
            } ?: parseCardShelfBrowse(card)
        }

        val cardCredits = cards.mapNotNull { card ->
            val credit = cardShelfCredit(card) ?: return@mapNotNull null
            collectRenderers(card, "musicResponsiveListItemRenderer").map { it to credit }
        }.flatten()

        val seen = HashSet<String>()
        val rawItems = buildList {
            topResults.forEach { item ->
                val key = if (item is SongItem) "v:${item.id}" else "b:${item.id}"
                if (seen.add(key)) add(item)
            }
            collectRenderers(root, "musicResponsiveListItemRenderer").forEach { renderer ->
                val browse = parseBrowseItem(renderer)
                if (browse != null) {
                    if (seen.add("b:${browse.id}")) add(browse)
                } else {
                    val fallback = cardCredits.firstOrNull { it.first === renderer }?.second ?: Credits()
                    parseResponsiveListItem(renderer, fallback, forceVideo = includeVideos)?.let { song ->
                        if (seen.add("v:${song.id}")) add(song)
                    }
                }
            }
        }

        val visible = visibleItems(rawItems, filter, rules)
        val featuredSongId = (visible.firstOrNull() as? SongItem)?.id?.takeIf { it == rawFeaturedSongId }
        return Page(
            items = visible,
            continuations = listOfNotNull(continuationToken(root)),
            featuredSongId = featuredSongId,
        )
    }

    private fun parseCardShelfSong(renderer: JsonObject): SongItem? {
        val videoId = renderer.o("onTap").o("watchEndpoint").s("videoId")
            ?: renderer.o("title").a("runs")?.firstNotNullOfOrNull { it.o("navigationEndpoint").o("watchEndpoint").s("videoId") }
            ?: return null
        val title = renderer.o("title").runs()
        if (title.isBlank()) return null

        val subtitleRuns = renderer.o("subtitle").a("runs").orEmpty()
        val parts = subtitleRuns.joinToString("") { it.s("text").orEmpty() }.split(" • ").filter { it.isNotBlank() }
        val duration = parts.lastOrNull()?.takeIf { it.matches(DURATION) }?.let(::parseDuration)
        val rowType = parts.firstOrNull { it.lowercase(Locale.ROOT) in TYPE_WORDS }?.lowercase(Locale.ROOT)
        val credits = creditsOf(subtitleRuns)
        val artistName = parts.firstOrNull {
            !it.matches(DURATION) && it.lowercase(Locale.ROOT) !in TYPE_WORDS && !it.matches(TALLY)
        }
        val artists = credits.artists.ifEmpty {
            listOfNotNull(artistName?.takeIf { it.isNotBlank() }?.let { Artist(name = it, id = credits.artistId) })
        }
        val thumbnails = renderer.o("thumbnail").o("musicThumbnailRenderer").o("thumbnail").a("thumbnails")
        return SongItem(
            id = videoId,
            title = title,
            artists = artists,
            album = credits.album,
            duration = duration,
            thumbnail = thumbnails.best().orEmpty(),
            explicit = renderer["subtitleBadges"].hasExplicitBadge(),
            endpoint = WatchEndpoint(videoId = videoId),
            isVideo = rowType == "video" || thumbnails.isNotSquare(),
        )
    }

    private fun cardShelfCredit(card: JsonObject): Credits? {
        val endpoint = card.o("onTap").o("browseEndpoint") ?: return null
        val pageType = endpoint.o("browseEndpointContextSupportedConfigs")
            .o("browseEndpointContextMusicConfig").s("pageType").orEmpty()
        if ("ARTIST" !in pageType) return null
        val name = card.o("title").runs().takeIf { it.isNotBlank() } ?: return null
        val id = endpoint.s("browseId")
        return Credits(artistId = id, artistName = name, artists = listOf(Artist(name = name, id = id)))
    }

    private fun parseCardShelfBrowse(renderer: JsonObject): YTItem? {
        val endpoint = renderer.o("onTap").o("browseEndpoint") ?: return null
        val browseId = endpoint.s("browseId") ?: return null
        val pageType = endpoint.o("browseEndpointContextSupportedConfigs")
            .o("browseEndpointContextMusicConfig").s("pageType").orEmpty()
        val title = renderer.o("title").runs()
        if (title.isBlank()) return null
        val subtitleRuns = renderer.o("subtitle").a("runs").orEmpty()
        val subtitle = subtitleRuns.joinToString("") { it.s("text").orEmpty() }
        val thumbnail = renderer.o("thumbnail").o("musicThumbnailRenderer").o("thumbnail").a("thumbnails").best()
        val credits = creditsOf(subtitleRuns)

        return when {
            "ARTIST" in pageType || browseId.startsWith("UC") -> ArtistItem(
                id = browseId,
                title = title,
                thumbnail = thumbnail,
                shuffleEndpoint = null,
                radioEndpoint = null,
                subscriberCountText = subtitle.takeIf { it.isNotBlank() },
            )
            "ALBUM" in pageType || browseId.startsWith("MPRE") || browseId.startsWith("OLAK") -> AlbumItem(
                browseId = browseId,
                playlistId = browseId,
                title = title,
                artists = credits.artists.takeIf { it.isNotEmpty() },
                year = null,
                thumbnail = thumbnail.orEmpty(),
                explicit = renderer["subtitleBadges"].hasExplicitBadge(),
            )
            "PLAYLIST" in pageType || browseId.startsWith("VL") || browseId.startsWith("PL") || browseId.startsWith("RD") -> PlaylistItem(
                id = browseId.removePrefix("VL"),
                title = title,
                author = credits.artists.firstOrNull(),
                songCountText = null,
                thumbnail = thumbnail,
                playEndpoint = null,
                shuffleEndpoint = null,
                radioEndpoint = null,
            )
            else -> null
        }
    }

    private fun parseBrowseItem(renderer: JsonObject): YTItem? {
        val endpoint = renderer.o("navigationEndpoint").o("browseEndpoint") ?: return null
        val browseId = endpoint.s("browseId") ?: return null
        val pageType = endpoint.o("browseEndpointContextSupportedConfigs")
            .o("browseEndpointContextMusicConfig").s("pageType").orEmpty()

        val columns = renderer.a("flexColumns").orEmpty()
        val title = columns.getOrNull(0).o("musicResponsiveListItemFlexColumnRenderer").o("text").runs()
        if (title.isBlank()) return null
        val subtitleRuns = columns.getOrNull(1).o("musicResponsiveListItemFlexColumnRenderer").o("text").a("runs").orEmpty()
        val thumbnail = renderer.o("thumbnail").o("musicThumbnailRenderer").o("thumbnail").a("thumbnails").best()
        val credits = creditsOf(subtitleRuns)

        return when {
            "ARTIST" in pageType || browseId.startsWith("UC") -> ArtistItem(
                id = browseId,
                title = title,
                thumbnail = thumbnail,
                shuffleEndpoint = null,
                radioEndpoint = null,
            )
            "ALBUM" in pageType || browseId.startsWith("MPRE") || browseId.startsWith("OLAK") -> AlbumItem(
                browseId = browseId,
                playlistId = browseId,
                title = title,
                artists = credits.artists.takeIf { it.isNotEmpty() },
                year = subtitleRuns.mapNotNull { it.s("text")?.trim()?.toIntOrNull() }.lastOrNull { it in 1900..2100 },
                thumbnail = thumbnail.orEmpty(),
                explicit = renderer["badges"].hasExplicitBadge(),
            )
            "PLAYLIST" in pageType || browseId.startsWith("VL") || browseId.startsWith("PL") || browseId.startsWith("RD") -> PlaylistItem(
                id = browseId.removePrefix("VL"),
                title = title,
                author = credits.artists.firstOrNull() ?: subtitleRuns.firstOrNull()?.s("text")?.trim()?.takeIf { it.isNotBlank() }?.let { Artist(name = it, id = null) },
                songCountText = subtitleRuns.mapNotNull { it.s("text") }.lastOrNull { "song" in it.lowercase() || "track" in it.lowercase() },
                thumbnail = thumbnail,
                playEndpoint = null,
                shuffleEndpoint = null,
                radioEndpoint = null,
            )
            else -> null
        }
    }

    private fun parseResponsiveListItem(
        renderer: JsonObject,
        fallback: Credits,
        forceVideo: Boolean,
    ): SongItem? {
        val videoId = renderer.o("playlistItemData").s("videoId")
            ?: renderer.o("overlay").o("musicItemThumbnailOverlayRenderer").o("content")
                .o("musicPlayButtonRenderer").o("playNavigationEndpoint").o("watchEndpoint").s("videoId")
            ?: return null

        val columns = renderer.a("flexColumns").orEmpty()
        val title = columns.getOrNull(0).o("musicResponsiveListItemFlexColumnRenderer").o("text").runs()
        if (title.isBlank()) return null

        val subtitleRuns = columns.getOrNull(1).o("musicResponsiveListItemFlexColumnRenderer").o("text").a("runs").orEmpty()
        val subtitle = subtitleRuns.joinToString("") { it.s("text").orEmpty() }
        val parts = subtitle.split(" • ").filter { it.isNotBlank() }
        val durationText = parts.lastOrNull()?.takeIf { it.matches(DURATION) }
            ?: renderer.a("fixedColumns").orEmpty().firstNotNullOfOrNull { col ->
                col.o("musicResponsiveListItemFixedColumnRenderer").o("text").runs().takeIf { it.matches(DURATION) }
            }
        val rowType = parts.firstOrNull { it.lowercase(Locale.ROOT) in TYPE_WORDS }?.lowercase(Locale.ROOT)
        val artistPart = parts.firstOrNull {
            !it.matches(DURATION) && it.lowercase(Locale.ROOT) !in TYPE_WORDS && !it.matches(TALLY)
        }
        val credits = creditsOf(columns.flatMap { it.o("musicResponsiveListItemFlexColumnRenderer").o("text").a("runs").orEmpty() })
        val artists = credits.artists.ifEmpty {
            val name = artistPart ?: fallback.artistName
            if (!name.isNullOrBlank()) listOf(Artist(name = name, id = fallback.artistId)) else fallback.artists
        }
        val thumbnails = renderer.o("thumbnail").o("musicThumbnailRenderer").o("thumbnail").a("thumbnails")
        return SongItem(
            id = videoId,
            title = title,
            artists = artists,
            album = credits.album ?: fallback.album,
            duration = durationText?.let(::parseDuration),
            thumbnail = thumbnails.best().orEmpty(),
            explicit = renderer["badges"].hasExplicitBadge(),
            endpoint = WatchEndpoint(videoId = videoId),
            isVideo = forceVideo || (rowType != "episode" && (rowType == "video" || thumbnails.isNotSquare())),
        )
    }

    private fun creditsOf(runs: List<JsonElement>): Credits {
        val artists = mutableListOf<Artist>()
        var album: Album? = null
        runs.forEach { run ->
            val endpoint = run.o("navigationEndpoint").o("browseEndpoint") ?: return@forEach
            val browseId = endpoint.s("browseId") ?: return@forEach
            val pageType = endpoint.o("browseEndpointContextSupportedConfigs")
                .o("browseEndpointContextMusicConfig").s("pageType").orEmpty()
            val text = run.s("text")?.trim()?.takeIf { it.isNotBlank() } ?: return@forEach
            when {
                "ARTIST" in pageType || browseId.startsWith("UC") -> artists += Artist(name = text, id = browseId)
                ("ALBUM" in pageType || browseId.startsWith("MPRE")) && album == null -> album = Album(name = text, id = browseId)
            }
        }
        val uniqueArtists = artists.distinctBy { it.name to it.id }
        return Credits(
            artistId = uniqueArtists.firstOrNull()?.id,
            artistName = uniqueArtists.joinToString(", ") { it.name }.takeIf { it.isNotBlank() },
            artists = uniqueArtists,
            album = album,
        )
    }

    private fun continuationToken(root: JsonElement): String? {
        collectRenderers(root, "continuationCommand").firstNotNullOfOrNull { it.s("token")?.takeIf(String::isNotBlank) }?.let { return it }
        return collectRenderers(root, "nextContinuationData").firstNotNullOfOrNull { it.s("continuation")?.takeIf(String::isNotBlank) }
    }

    private fun collectRenderers(root: JsonElement, name: String): List<JsonObject> {
        val out = mutableListOf<JsonObject>()
        fun walk(node: JsonElement) {
            when (node) {
                is JsonObject -> {
                    (node[name] as? JsonObject)?.let(out::add)
                    node.values.forEach(::walk)
                }
                is JsonArray -> node.forEach(::walk)
                else -> Unit
            }
        }
        walk(root)
        return out
    }

    private fun parseDuration(value: String): Int? {
        val parts = value.trim().split(':').mapNotNull(String::toIntOrNull)
        if (parts.size !in 2..3) return null
        return parts.fold(0) { total, part -> total * 60 + part }
    }

    private fun JsonElement?.o(key: String): JsonObject? = (this as? JsonObject)?.get(key) as? JsonObject
    private fun JsonElement?.a(key: String): JsonArray? = (this as? JsonObject)?.get(key) as? JsonArray
    private fun JsonElement?.s(key: String): String? = ((this as? JsonObject)?.get(key) as? JsonPrimitive)?.contentOrNull
    private fun JsonElement?.runs(): String = a("runs").orEmpty().joinToString("") { it.s("text").orEmpty() }.trim()
    private fun JsonArray?.best(): String? = this?.lastOrNull()?.s("url")?.let { if (it.startsWith("//")) "https:$it" else it }
    private fun JsonArray?.isNotSquare(): Boolean {
        val last = this?.lastOrNull() as? JsonObject ?: return false
        val w = (last["width"] as? JsonPrimitive)?.contentOrNull?.toIntOrNull() ?: return false
        val h = (last["height"] as? JsonPrimitive)?.contentOrNull?.toIntOrNull() ?: return false
        return h > 0 && w > h * 1.25
    }
    private fun JsonElement?.hasExplicitBadge(): Boolean = (this as? JsonArray)?.any {
        it.o("musicInlineBadgeRenderer").o("icon").s("iconType") == "MUSIC_EXPLICIT_BADGE"
    } == true

    private fun <T> Result<T>.rethrowCancellation(): Result<T> =
        onFailure { if (it is CancellationException) throw it }
}
