/*
 * ArchiveTune (2026)
 * © Chartreux Westia — github.com/ianshulyadav
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package unshoo.ianshulyadav.pixelmusic.innertube.search

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.put
import unshoo.ianshulyadav.pixelmusic.innertube.models.Artist
import unshoo.ianshulyadav.pixelmusic.innertube.models.ArtistItem
import unshoo.ianshulyadav.pixelmusic.innertube.models.MusicResponsiveListItemRenderer
import unshoo.ianshulyadav.pixelmusic.innertube.models.SongItem
import unshoo.ianshulyadav.pixelmusic.innertube.models.YTItem

/**
 * Raw-JSON walker for `youtubei/v1/search` — first page **and** continuation pages.
 *
 * The payload is not stable enough for a closed set of DTOs: the same endpoint answers with
 * `musicCardShelfRenderer` + N × `itemSectionRenderer` for the ranked All tab,
 * `musicShelfRenderer` when `params` filters are used, `gridRenderer` for video-heavy tabs, and
 * `appendContinuationItemsAction` for continuations. Anything a DTO does not model is silently
 * dropped — that is how a non-empty response used to turn into "no results".
 *
 * Everything here is shape tolerant: an unknown key is ignored, a malformed shelf costs one
 * shelf, a malformed row costs one row.
 */
internal object SearchResponseParser {

    private const val SEPARATOR = "\u2022"
    private const val TOP_RESULT_SECTION = "Top result"
    private const val CONTINUATION_SECTION = "Results"

    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        coerceInputValues = true
        isLenient = true
    }

    // ------------------------------------------------------------------ first page

    fun parseFirstPage(contents: JsonElement?): SearchPage {
        val sections = mutableListOf<SearchSection>()
        val relatedToFeatured = mutableListOf<YTItem>()
        val continuations = mutableListOf<String>()
        var featured: YTItem? = null
        var featureCardType: String? = null
        var correctedQuery: String? = null

        fun consumeCard(card: JsonObject) {
            val parent = SearchCardParser.fromCardJson(card)
            if (featured == null) {
                featured = parent
                featureCardType = card.cardTypeLabel()
            }
            card["contents"].objects().forEach { element ->
                val row = element.singleObject("musicResponsiveListItemRenderer")?.let(::parseRow)
                    ?: return@forEach
                // YouTube can omit the byline for tracks nested under their artist.
                relatedToFeatured += if (parent is ArtistItem && row is SongItem && row.artists.isEmpty()) {
                    row.copy(artists = listOf(Artist(name = parent.title, id = parent.id)))
                } else row
            }
        }

        fun consumeShelf(shelf: JsonObject) {
            parseShelf(shelf)?.let { (section, tokens) ->
                sections += section
                continuations += tokens
            }
        }

        sectionNodes(contents).forEach { node ->
            val obj = node.asObject() ?: return@forEach
            when {
                obj["didYouMeanRenderer"] != null || obj["showingResultsForRenderer"] != null ->
                    correctedQuery = correctedQuery ?: obj.correctedQueryText()

                obj["musicCardShelfRenderer"] != null ->
                    consumeCard(obj.getValue("musicCardShelfRenderer").asObject() ?: return@forEach)

                obj["itemSectionRenderer"] != null ->
                    obj.getValue("itemSectionRenderer").asObject()
                        ?.get("contents").objects().orEmpty()
                        .forEach { element -> consumeItemSectionEntry(element, ::consumeCard, ::consumeShelf, sections) }

                obj["musicShelfRenderer"] != null ->
                    consumeShelf(obj.getValue("musicShelfRenderer").asObject() ?: return@forEach)

                obj["gridRenderer"] != null ->
                    parseGrid(obj.getValue("gridRenderer").asObject() ?: return@forEach)?.let(sections::add)

                obj["musicCarouselShelfRenderer"] != null ->
                    parseCarousel(obj.getValue("musicCarouselShelfRenderer").asObject() ?: return@forEach)
                        ?.let(sections::add)
            }
        }

        if (relatedToFeatured.isNotEmpty()) {
            sections.add(
                0,
                SearchSection(
                    TOP_RESULT_SECTION,
                    relatedToFeatured.distinctBy { "${it::class.simpleName}:${it.id}" },
                ),
            )
        }

        return SearchPage.fromSections(
            sections = mergeSections(sections),
            featured = featured,
            featureCardType = featureCardType,
            correctedQuery = correctedQuery,
            continuations = continuations.distinct(),
        )
    }

    private fun consumeItemSectionEntry(
        element: JsonElement,
        consumeCard: (JsonObject) -> Unit,
        consumeShelf: (JsonObject) -> Unit,
        sections: MutableList<SearchSection>,
    ) {
        val item = element.asObject() ?: return
        when {
            item["musicCardShelfRenderer"] != null ->
                consumeCard(item.getValue("musicCardShelfRenderer").asObject() ?: return)

            item["musicShelfRenderer"] != null ->
                consumeShelf(item.getValue("musicShelfRenderer").asObject() ?: return)

            item["gridRenderer"] != null ->
                parseGrid(item.getValue("gridRenderer").asObject() ?: return)?.let(sections::add)

            item["musicResponsiveListItemRenderer"] != null -> {
                val renderer = item.getValue("musicResponsiveListItemRenderer").asObject() ?: return
                parseRow(renderer)?.let { parsed ->
                    // One row per item section: group them by their own kind so the UI still
                    // renders "Songs" / "Artists" / ... shelves.
                    sections += SearchSection(rowSectionTitle(renderer, parsed), listOf(parsed))
                }
            }
        }
    }

    // ------------------------------------------------------------------ continuation

    /**
     * Continuations arrive through three carriers depending on which shelf was paged. The old
     * implementation only understood `musicShelfContinuation`, so every other shape returned an
     * empty page and paging looked broken.
     */
    fun parseContinuation(response: JsonObject): SearchPage {
        val sections = mutableListOf<SearchSection>()
        val continuations = mutableListOf<String>()

        fun consumeItems(nodes: List<JsonElement>) {
            nodes.forEach { element ->
                val obj = element.asObject() ?: return@forEach
                when {
                    obj["musicResponsiveListItemRenderer"] != null ->
                        parseRow(obj.getValue("musicResponsiveListItemRenderer").asObject() ?: return@forEach)
                            ?.let { sections += SearchSection(CONTINUATION_SECTION, listOf(it)) }

                    obj["continuationItemRenderer"] != null ->
                        obj.getValue("continuationItemRenderer").asObject()?.continuationToken()
                            ?.let(continuations::add)

                    obj["musicShelfRenderer"] != null ->
                        obj.getValue("musicShelfRenderer").asObject()?.let(::parseShelf)?.let { (section, tokens) ->
                            sections += section
                            continuations += tokens
                        }
                }
            }
        }

        // 1. continuationContents.<anyRenderer>.contents + continuations
        response["continuationContents"].asObject()?.forEach { (_, value) ->
            val container = value.asObject() ?: return@forEach
            consumeItems(container["contents"].objects())
            container["continuations"].objects().forEach { element ->
                continuationTokenOf(element)?.let(continuations::add)
            }
        }

        // 2. onResponseReceivedActions / onResponseReceivedCommands
        val appended = buildList {
            response["onResponseReceivedActions"].objects()
                .plus(response["onResponseReceivedCommands"].objects())
                .forEach { action ->
                    action.singleObject("appendContinuationItemsAction")
                        ?.get("continuationItems").objects().let(::addAll)
                    action.singleObject("reloadContinuationItemsCommand")
                        ?.get("continuationItems").objects().let(::addAll)
                }
        }
        consumeItems(appended)

        // 3. Some continuations re-send a whole section list.
        sectionNodes(response["contents"]).forEach { node ->
            node.asObject()?.singleObject("musicShelfRenderer")?.let(::parseShelf)?.let { (section, tokens) ->
                sections += section
                continuations += tokens
            }
        }

        return SearchPage.fromSections(
            sections = mergeSections(sections),
            continuations = continuations.distinct(),
        )
    }

    // ------------------------------------------------------------------ shelves

    private fun parseShelf(shelf: JsonObject): Pair<SearchSection, List<String>>? {
        val title = shelf["title"].runsText()?.takeIf { it.isNotBlank() } ?: "Results"
        val items = shelf["contents"].objects()
            .mapNotNull { it.singleObject("musicResponsiveListItemRenderer") }
            .mapNotNull(::parseRow)
            .distinctBy { "${it::class.simpleName}:${it.id}" }
        val tokens = buildList {
            shelf["continuations"].objects().forEach { element ->
                continuationTokenOf(element)?.let(::add)
            }
            shelf["contents"].objects().forEach { element ->
                element.singleObject("continuationItemRenderer")?.continuationToken()?.let(::add)
            }
        }
        if (items.isEmpty()) return null
        return SearchSection(title, items) to tokens
    }

    private fun parseGrid(grid: JsonObject): SearchSection? {
        val title = grid.singleObject("header")
            ?.singleObject("gridHeaderRenderer")
            ?.get("title").runsText()
            ?: "Results"
        val items = grid["items"].objects()
            .mapNotNull { it.singleObject("musicTwoRowItemRenderer") }
            .mapNotNull(SearchCardParser::fromTwoRowJson)
            .distinctBy { "${it::class.simpleName}:${it.id}" }
        if (items.isEmpty()) return null
        return SearchSection(title, items)
    }

    private fun parseCarousel(carousel: JsonObject): SearchSection? {
        val title = carousel.singleObject("header")
            ?.singleObject("musicCarouselShelfBasicHeaderRenderer")
            ?.get("title").runsText()
            ?: "Results"
        val items = carousel["contents"].objects().mapNotNull { element ->
            element.singleObject("musicResponsiveListItemRenderer")?.let(::parseRow)
                ?: element.singleObject("musicTwoRowItemRenderer")?.let(SearchCardParser::fromTwoRowJson)
        }.distinctBy { "${it::class.simpleName}:${it.id}" }
        if (items.isEmpty()) return null
        return SearchSection(title, items)
    }

    // ------------------------------------------------------------------ rows

    /** Shared with the suggestion parser: one place decides what a row is. */
    fun parseRow(renderer: JsonObject): YTItem? =
        rendererFromJson(renderer)?.let(SearchItemParser::toYTItem)

    /**
     * Bridges a raw row into [MusicResponsiveListItemRenderer] so the single row classifier
     * ([SearchItemParser]) is the only place that decides what a row is.
     *
     * Only keys the DTO understands are copied, and they are copied in a shape the DTO accepts,
     * so decoding can never fail because YouTube added a renderer field.
     */
    private fun rendererFromJson(obj: JsonObject): MusicResponsiveListItemRenderer? = runCatching {
        json.decodeFromJsonElement(MusicResponsiveListItemRenderer.serializer(), sanitizeRow(obj))
    }.getOrNull()

    private fun sanitizeRow(obj: JsonObject): JsonObject {
        val flexColumns = obj["flexColumns"].objects().map { column ->
            val flex = column.singleObject("musicResponsiveListItemFlexColumnRenderer")
            val text = flex?.get("text").asObject()
            buildJsonObject {
                put(
                    "musicResponsiveListItemFlexColumnRenderer",
                    buildJsonObject {
                        if (text != null) {
                            put(
                                "text",
                                buildJsonObject {
                                    text["runs"].asArray()?.let { runs ->
                                        put(
                                            "runs",
                                            JsonArray(
                                                runs.map { runElement ->
                                                    val run = runElement.asObject()
                                                        ?: return@map JsonObject(emptyMap())
                                                    buildJsonObject {
                                                        run.string("text")?.let { put("text", it) }
                                                        run["navigationEndpoint"].asObject()
                                                            ?.let { put("navigationEndpoint", it) }
                                                    }
                                                },
                                            ),
                                        )
                                    }
                                    text.string("simpleText")?.let { put("simpleText", it) }
                                },
                            )
                        }
                        flex?.string("displayPriority")?.let { put("displayPriority", it) }
                    },
                )
            }
        }

        return buildJsonObject {
            put("flexColumns", JsonArray(flexColumns))
            obj["badges"].asArray()?.let { put("badges", it) }
            obj["thumbnail"].asObject()?.let { put("thumbnail", it) }
            obj["menu"].asObject()?.let { put("menu", it) }
            obj["overlay"].asObject()?.let { put("overlay", it) }
            obj["navigationEndpoint"].asObject()?.let { put("navigationEndpoint", it) }
            obj["playlistItemData"].asObject()?.let { put("playlistItemData", it) }
            obj.string("likeStatus")?.let { put("likeStatus", it) }
        }
    }

    private fun rowSectionTitle(row: JsonObject, parsed: YTItem): String {
        val label = row["flexColumns"].objects()
            .getOrNull(1)
            ?.singleObject("musicResponsiveListItemFlexColumnRenderer")
            ?.get("text").runsText()
            ?.split(SEPARATOR)
            ?.firstOrNull()
            ?.trim()
        // Singular type labels ("Song", "Album") become the shelf titles the UI expects.
        sectionTitleFor(label)?.let { return it }
        return when (parsed) {
            is unshoo.ianshulyadav.pixelmusic.innertube.models.SongItem -> "Songs"
            is unshoo.ianshulyadav.pixelmusic.innertube.models.AlbumItem -> "Albums"
            is unshoo.ianshulyadav.pixelmusic.innertube.models.ArtistItem -> "Artists"
            is unshoo.ianshulyadav.pixelmusic.innertube.models.PlaylistItem -> "Playlists"
        }
    }

    private fun sectionTitleFor(label: String?): String? = when (label?.trim()?.lowercase()) {
        "song", "songs" -> "Songs"
        "video", "videos" -> "Videos"
        "album", "albums" -> "Albums"
        "single", "singles" -> "Singles"
        "ep", "eps" -> "EPs"
        "artist", "artists" -> "Artists"
        "playlist", "playlists" -> "Playlists"
        else -> null
    }

    private fun JsonObject.cardTypeLabel(): String? =
        this["subtitle"].asObject()?.get("runs").objects()
            .joinToString(separator = "") { it.string("text").orEmpty() }
            .split(SEPARATOR)
            .firstOrNull()
            ?.trim()
            ?.takeIf { it.isNotBlank() }

    private fun JsonObject.continuationToken(): String? =
        singleObject("continuationEndpoint")
            ?.singleObject("continuationCommand")
            ?.string("token")
            ?.takeIf { it.isNotBlank() }

    private fun JsonObject.correctedQueryText(): String? =
        singleObject("didYouMeanRenderer")?.let(::correctedQueryOf)
            ?: singleObject("showingResultsForRenderer")?.let(::correctedQueryOf)

    private fun correctedQueryOf(card: JsonObject): String? =
        card.singleObject("didYouMeanEndpoint")
            ?.singleObject("searchEndpoint")
            ?.string("query")
            ?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: card.singleObject("correctedQueryEndpoint")
                ?.singleObject("searchEndpoint")
                ?.string("query")
                ?.trim()
                ?.takeIf { it.isNotBlank() }
            ?: card["correctedQuery"].runsText()?.trim()?.takeIf { it.isNotBlank() }
            ?: card.singleObject("navigationEndpoint")
                ?.singleObject("searchEndpoint")
                ?.string("query")
                ?.trim()
                ?.takeIf { it.isNotBlank() }

    // ------------------------------------------------------------------ containers

    /**
     * Sections of the tab that actually carries results. The old code picked the first tab whose
     * content happened to be a `sectionListRenderer`, then fell back to a `contents.sectionListRenderer`
     * that does not exist for search responses — an empty list and a blank screen.
     */
    private fun sectionNodes(contents: JsonElement?): List<JsonElement> {
        val root = contents.asObject() ?: return emptyList()
        root.singleObject("tabbedSearchResultsRenderer")?.let { tabbed ->
            tabbed["tabs"].objects().forEach { tab ->
                val content = tab.singleObject("tabRenderer")?.get("content").asObject() ?: return@forEach
                content.singleObject("sectionListRenderer")?.get("contents").asArray()?.let { sections ->
                    if (sections.isNotEmpty()) return sections.toList()
                }
                content.singleObject("gridRenderer")?.let { grid ->
                    return listOf(buildJsonObject { put("gridRenderer", grid) })
                }
            }
        }
        root.singleObject("sectionListRenderer")?.get("contents").let { sections ->
            if (sections is JsonArray && sections.isNotEmpty()) return sections.toList()
        }
        return emptyList()
    }

    /** Groups sections that share a title (item sections produce one section per row). */
    private fun mergeSections(sections: List<SearchSection>): List<SearchSection> {
        if (sections.isEmpty()) return emptyList()
        val merged = LinkedHashMap<String, MutableList<YTItem>>()
        sections.forEach { section ->
            val bucket = merged.getOrPut(section.title) { mutableListOf() }
            section.items.forEach { item ->
                if (bucket.none { it.id == item.id && it::class == item::class }) bucket += item
            }
        }
        return merged.mapNotNull { (title, items) ->
            if (items.isEmpty()) null else SearchSection(title, items)
        }
    }

    private fun continuationTokenOf(element: JsonElement): String? {
        val obj = element.asObject() ?: return null
        return obj.singleObject("nextContinuationData")?.string("continuation")
            ?: obj.singleObject("nextRadioContinuationData")?.string("continuation")
            ?: obj.continuationToken()
            ?: obj.singleObject("continuationItemRenderer")?.continuationToken()
    }
}
