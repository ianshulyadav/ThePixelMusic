package com.unshoo.pixelmusic.data.feed

import android.content.Context
import androidx.compose.runtime.Immutable
import com.unshoo.pixelmusic.data.model.Song
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import javax.inject.Inject
import javax.inject.Singleton

@Immutable
@Serializable
data class PodcastShow(
    val browseId: String,
    val title: String,
    val author: String? = null,
    val artworkUrl: String? = null,
    /** Width / height of the artwork, when YouTube reports it. */
    val artworkAspect: Float? = null,
) {
    /** Podcast shows are backed by a regular playlist: MPSP + playlistId. */
    val playlistId: String get() = browseId.removePrefix("MPSP")
}

@Immutable
data class PodcastEpisode(
    val videoId: String,
    val title: String,
    val showTitle: String? = null,
    val showBrowseId: String? = null,
    val artworkUrl: String? = null,
    val durationSeconds: Int? = null,
    val dateText: String? = null,
    val description: String? = null,
    /** Width / height of the artwork, when YouTube reports it. */
    val artworkAspect: Float? = null,
) {
    fun toTrack(): YouTubeMusicTrack = YouTubeMusicTrack(
        videoId = videoId,
        title = title,
        artist = showTitle?.takeIf { it.isNotBlank() } ?: "Podcast",
        album = showTitle,
        artworkUrl = artworkUrl,
        durationSeconds = durationSeconds,
        isVideo = false,
    )

    /** Tagged with [PODCAST_GENRE] so playback treats it as a podcast (no YouTube history sync). */
    fun toSong(): Song = toTrack().toSong().copy(genre = PODCAST_GENRE)
}

/** Genre stamped on podcast episodes; MusicService plays these in guest mode. */
const val PODCAST_GENRE = "Podcast"


@Immutable
data class PodcastSection(
    val title: String,
    val shows: List<PodcastShow> = emptyList(),
    val episodes: List<PodcastEpisode> = emptyList(),
    /** YouTube Music's own "more" page for this shelf, when it has one. */
    val moreBrowseId: String? = null,
    val moreParams: String? = null,
) {
    val isEmpty: Boolean get() = shows.isEmpty() && episodes.isEmpty()
}

@Immutable
data class PodcastShowPage(
    val show: PodcastShow,
    val description: String? = null,
    val episodes: List<PodcastEpisode>,
    val continuation: String? = null,
)

/**
 * Podcast discovery on YouTube Music: the podcasts landing page, podcast-only search
 * (shows and episodes), show pages, and a small local history used for recommendations.
 */
@Singleton
class PodcastRepository @Inject constructor(
    private val api: FeedInnerTubeApi,
    @ApplicationContext context: Context,
) {
    private val prefs = context.getSharedPreferences("podcast_prefs", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }

    private val _recentShows = MutableStateFlow(loadRecentShows())
    val recentShows: StateFlow<List<PodcastShow>> = _recentShows.asStateFlow()

    private val _recentQueries = MutableStateFlow(loadRecentQueries())
    val recentQueries: StateFlow<List<String>> = _recentQueries.asStateFlow()

    // ---------- Home ----------

    @Volatile private var homeCache: Pair<Long, List<PodcastSection>>? = null

    /** Last home sections fetched this session, if still fresh; lets the screen render instantly. */
    fun cachedHomeSections(): List<PodcastSection>? =
        homeCache?.takeIf { System.currentTimeMillis() - it.first < HOME_CACHE_MS }?.second

    /**
     * YouTube Music's podcast categories (History, Films, News, Comedy, ...). They come from the
     * home feed with the "Podcasts" chip selected, a few shelves per page, so [onPage] receives
     * the growing list after every page and the screen can show shelves as they arrive.
     */
    /** A home category by its title, from the sections already loaded this session. */
    fun findSection(title: String): PodcastSection? =
        (homeCache?.second ?: latestSections).firstOrNull { it.title.equals(title, ignoreCase = true) }

    /** Shelves shown so far, kept while the remaining category pages are still loading. */
    @Volatile private var latestSections: List<PodcastSection> = emptyList()

    /**
     * Everything YouTube Music lists for a category: its own "more" page when the shelf has one,
     * otherwise just the shelf's items (callers extend it with a topic search).
     */
    suspend fun fetchCategory(section: PodcastSection): PodcastSection = withContext(Dispatchers.IO) {
        val id = section.moreBrowseId ?: return@withContext section
        val root = runCatching { api.rawBrowse(id, params = section.moreParams) }.getOrNull()
            ?: return@withContext section
        val (shows, episodes) = parseItems(collectAll(root, skipHeader = true))
        section.copy(
            shows = (section.shows + shows).distinctBy { it.browseId },
            episodes = (section.episodes + episodes).distinctBy { it.videoId },
        )
    }

    suspend fun fetchHomeSections(
        force: Boolean = false,
        onPage: (List<PodcastSection>) -> Unit = {},
    ): List<PodcastSection> {
        if (!force) cachedHomeSections()?.let { onPage(it); return it }
        val track: (List<PodcastSection>) -> Unit = { latestSections = it; onPage(it) }
        val sections = loadCategorySections(track).ifEmpty { loadLandingSections().also(track) }
        if (sections.isNotEmpty()) homeCache = System.currentTimeMillis() to sections
        return sections
    }

    private suspend fun loadCategorySections(onPage: (List<PodcastSection>) -> Unit): List<PodcastSection> =
        withContext(Dispatchers.IO) {
            val params = podcastChipParams()
            var root = runCatching { api.rawBrowse(HOME_BROWSE_ID, params = params) }.getOrNull()
                ?: return@withContext emptyList()
            val sections = LinkedHashMap<String, PodcastSection>()
            var pages = 0
            while (true) {
                parseShelves(root).forEach { section ->
                    val key = section.title.lowercase()
                    if (key !in sections) sections[key] = section
                }
                if (sections.isNotEmpty()) withContext(Dispatchers.Main) { onPage(sections.values.toList()) }
                val token = collect(root, "nextContinuationData").firstNotNullOfOrNull { it.string("continuation") }
                if (token.isNullOrBlank() || ++pages >= MAX_CATEGORY_PAGES) break
                root = runCatching { api.rawBrowse(continuation = token) }.getOrNull() ?: break
            }
            sections.values.toList()
        }

    /** Params of the home feed's "Podcasts" chip; looked up live, with a known value as fallback. */
    @Volatile private var chipParams: String? = null

    private suspend fun podcastChipParams(): String {
        chipParams?.let { return it }
        val found = runCatching {
            collect(api.rawBrowse(HOME_BROWSE_ID), "chipCloudChipRenderer").firstNotNullOfOrNull { chip ->
                val endpoint = chip.obj("navigationEndpoint")?.obj("browseEndpoint")
                val isPodcasts = chip.obj("text")?.runsText()?.contains("podcast", ignoreCase = true) == true
                endpoint?.string("params")?.takeIf { isPodcasts && endpoint.string("browseId") == HOME_BROWSE_ID }
            }
        }.getOrNull()
        return (found ?: PODCASTS_CHIP_PARAMS).also { chipParams = it }
    }

    /** Older podcasts landing page; only used if the category feed is unavailable. */
    private suspend fun loadLandingSections(): List<PodcastSection> = withContext(Dispatchers.IO) {
        val root = runCatching { api.rawBrowse(PODCASTS_BROWSE_ID) }.getOrNull() ?: return@withContext emptyList()
        parseShelves(root)
    }

    private fun parseShelves(root: JsonElement): List<PodcastSection> {
        val sections = mutableListOf<PodcastSection>()
        collect(root, "musicCarouselShelfRenderer").forEach { shelf ->
            val header = shelf.obj("header")?.obj("musicCarouselShelfBasicHeaderRenderer")
            val title = header?.obj("title")?.runsText() ?: return@forEach
            val more = header.obj("moreContentButton")?.obj("buttonRenderer")
                ?.obj("navigationEndpoint")?.obj("browseEndpoint")
            val (shows, episodes) = parseItems(shelf.array("contents"))
            val section = PodcastSection(
                title = title,
                shows = shows.distinctBy { it.browseId },
                episodes = episodes.distinctBy { it.videoId },
                moreBrowseId = more?.string("browseId"),
                moreParams = more?.string("params"),
            )
            if (!section.isEmpty) sections += section
        }
        return sections
    }

    /** Shows similar to the ones the user opened most recently. */
    suspend fun fetchSimilarShows(seed: PodcastShow, limit: Int = 12): List<PodcastShow> {
        val query = seed.author?.takeIf { it.isNotBlank() && !it.equals("Podcast", true) }
            ?.let { "${seed.title} $it" } ?: seed.title
        val known = _recentShows.value.map { it.browseId }.toSet()
        return runCatching { searchShows(query) }.getOrDefault(emptyList())
            .filter { it.browseId != seed.browseId && it.browseId !in known }
            .take(limit)
    }

    private val topicCache = java.util.concurrent.ConcurrentHashMap<String, List<PodcastShow>>()

    fun cachedTopicShows(topic: String): List<PodcastShow>? = topicCache[topic]

    suspend fun fetchTopicShows(topic: String, limit: Int = 15): List<PodcastShow> {
        topicCache[topic]?.let { return it }
        val shows = runCatching { searchShows("$topic podcast") }.getOrDefault(emptyList()).take(limit)
        if (shows.isNotEmpty()) topicCache[topic] = shows
        return shows
    }

    // ---------- Search ----------

    suspend fun searchShows(query: String): List<PodcastShow> = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext emptyList()
        val root = api.rawSearch(query, PODCAST_SHOWS_FILTER)
        var shows = parseItems(collectAll(root)).first
        if (shows.isEmpty()) {
            shows = parseItems(collectAll(api.rawSearch("$query podcast"))).first
        }
        shows.distinctBy { it.browseId }
    }

    suspend fun searchEpisodes(query: String): List<PodcastEpisode> = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext emptyList()
        val root = api.rawSearch(query, PODCAST_EPISODES_FILTER)
        parseItems(collectAll(root)).second.distinctBy { it.videoId }
    }

    suspend fun search(query: String): Pair<List<PodcastShow>, List<PodcastEpisode>> = coroutineScope {
        val shows = async { runCatching { searchShows(query) }.getOrDefault(emptyList()) }
        val episodes = async { runCatching { searchEpisodes(query) }.getOrDefault(emptyList()) }
        shows.await() to episodes.await()
    }

    /** One page of podcast search results plus the token for the next page (null when done). */
    data class SearchPage<T>(val items: List<T>, val continuation: String?)

    /** First page when [continuation] is null, otherwise the page that token points to. */
    suspend fun searchShowsPage(query: String, continuation: String? = null): SearchPage<PodcastShow> =
        withContext(Dispatchers.IO) {
            val root = api.rawSearch(query, PODCAST_SHOWS_FILTER, continuation)
            SearchPage(parseItems(collectAll(root)).first, searchContinuation(root))
        }

    suspend fun searchEpisodesPage(query: String, continuation: String? = null): SearchPage<PodcastEpisode> =
        withContext(Dispatchers.IO) {
            val root = api.rawSearch(query, PODCAST_EPISODES_FILTER, continuation)
            SearchPage(parseItems(collectAll(root)).second, searchContinuation(root))
        }

    private fun searchContinuation(root: JsonElement): String? =
        collect(root, "nextContinuationData").firstNotNullOfOrNull { it.string("continuation") }
            ?: collect(root, "continuationCommand").firstNotNullOfOrNull { it.string("token") }

    // ---------- Show page ----------

    suspend fun fetchShow(browseId: String, fallback: PodcastShow? = null): PodcastShowPage? = withContext(Dispatchers.IO) {
        val id = if (browseId.startsWith("MPSP")) browseId else "MPSP$browseId"
        val root = runCatching { api.rawBrowse(id) }.getOrNull()
            ?: runCatching { api.rawBrowse(id, authenticated = false) }.getOrNull()

        val header = root?.let { collect(it, "musicResponsiveHeaderRenderer").firstOrNull() }
        val title = header?.obj("title")?.runsText() ?: fallback?.title
        val author = header?.obj("straplineTextOne")?.runsText() ?: fallback?.author
        val headerArt = header?.let(::extractArtworkInfo)
        val artwork = headerArt?.url ?: fallback?.artworkUrl
        val artworkAspect = headerArt?.aspect ?: fallback?.artworkAspect
        val description = root?.let { collect(it, "musicDescriptionShelfRenderer").firstOrNull() }
            ?.obj("description")?.runsText()
            ?: header?.obj("description")?.let { collect(it, "musicDescriptionShelfRenderer").firstOrNull() }
                ?.obj("description")?.runsText()

        val show = PodcastShow(id, title ?: "Podcast", author, artwork, artworkAspect)
        val episodes = mutableListOf<PodcastEpisode>()
        var token: String? = null
        if (root != null) {
            episodes += parseItems(collectAll(root, skipHeader = true)).second
            token = continuationToken(root)
        }
        if (episodes.isEmpty()) {
            // Some shows only resolve through their backing playlist.
            api.fetchPlaylist(show.playlistId)?.tracks?.forEach { t ->
                episodes += PodcastEpisode(
                    videoId = t.videoId,
                    title = t.title,
                    showTitle = show.title,
                    showBrowseId = id,
                    artworkUrl = t.artworkUrl,
                    durationSeconds = t.durationSeconds,
                )
            }
        }
        if (root == null && episodes.isEmpty()) return@withContext null
        val finalEpisodes = episodes
            .map { if (it.showTitle.isNullOrBlank()) it.copy(showTitle = show.title, showBrowseId = id) else it }
            .distinctBy { it.videoId }
        PodcastShowPage(show, description, finalEpisodes, token)
    }

    /** Next page of a show's episodes; returns the new episodes and the following token. */
    suspend fun fetchMoreEpisodes(page: PodcastShowPage): PodcastShowPage = withContext(Dispatchers.IO) {
        val token = page.continuation ?: return@withContext page
        val next = runCatching { api.rawBrowse(continuation = token) }.getOrNull()
            ?: return@withContext page
        val known = page.episodes.map { it.videoId }.toSet()
        val more = parseItems(collectAll(next)).second
            .filter { it.videoId !in known }
            .map { if (it.showTitle.isNullOrBlank()) it.copy(showTitle = page.show.title, showBrowseId = page.show.browseId) else it }
        page.copy(episodes = page.episodes + more, continuation = continuationToken(next).takeIf { more.isNotEmpty() })
    }

    // ---------- Local history ----------

    fun rememberShow(show: PodcastShow) {
        val updated = (listOf(show) + _recentShows.value.filterNot { it.browseId == show.browseId }).take(MAX_RECENT_SHOWS)
        _recentShows.value = updated
        prefs.edit().putString(KEY_RECENT_SHOWS, json.encodeToString(ListSerializer(PodcastShow.serializer()), updated)).apply()
    }

    fun rememberQuery(query: String) {
        val q = query.trim().takeIf { it.isNotBlank() } ?: return
        val updated = (listOf(q) + _recentQueries.value.filterNot { it.equals(q, ignoreCase = true) }).take(MAX_RECENT_QUERIES)
        _recentQueries.value = updated
        prefs.edit().putString(KEY_RECENT_QUERIES, updated.joinToString(QUERY_SEPARATOR)).apply()
    }

    fun clearQueries() {
        _recentQueries.value = emptyList()
        prefs.edit().remove(KEY_RECENT_QUERIES).apply()
    }

    private fun loadRecentShows(): List<PodcastShow> = runCatching {
        prefs.getString(KEY_RECENT_SHOWS, null)
            ?.let { json.decodeFromString(ListSerializer(PodcastShow.serializer()), it) }
    }.getOrNull().orEmpty()

    private fun loadRecentQueries(): List<String> =
        prefs.getString(KEY_RECENT_QUERIES, null)?.split(QUERY_SEPARATOR)?.filter { it.isNotBlank() }.orEmpty()

    // ---------- Parsing ----------

    /** Every list/card renderer under [root], in document order. */
    private fun collectAll(root: JsonElement, skipHeader: Boolean = false): JsonArray {
        val out = mutableListOf<JsonElement>()
        fun walk(el: JsonElement) {
            when (el) {
                is JsonObject -> el.forEach { (key, child) ->
                    if (skipHeader && key == "header") return@forEach
                    if (key in ITEM_RENDERERS && child is JsonObject) {
                        out += JsonObject(mapOf(key to child))
                    } else {
                        walk(child)
                    }
                }
                is JsonArray -> el.forEach(::walk)
                else -> Unit
            }
        }
        walk(root)
        return JsonArray(out)
    }

    private fun parseItems(items: JsonArray?): Pair<List<PodcastShow>, List<PodcastEpisode>> {
        val shows = mutableListOf<PodcastShow>()
        val episodes = mutableListOf<PodcastEpisode>()
        items?.forEach { wrapper ->
            wrapper.obj("musicTwoRowItemRenderer")?.let { r ->
                parseTwoRowShow(r)?.let(shows::add) ?: parseTwoRowEpisode(r)?.let(episodes::add)
            }
            wrapper.obj("musicResponsiveListItemRenderer")?.let { r ->
                parseListShow(r)?.let(shows::add) ?: parseListEpisode(r)?.let(episodes::add)
            }
            wrapper.obj("musicMultiRowListItemRenderer")?.let { r -> parseMultiRowEpisode(r)?.let(episodes::add) }
        }
        return shows to episodes
    }

    private fun showBrowseId(endpoint: JsonObject?): String? {
        val browse = endpoint?.obj("browseEndpoint") ?: return null
        val id = browse.string("browseId") ?: return null
        val pageType = browse.obj("browseEndpointContextSupportedConfigs")
            ?.obj("browseEndpointContextMusicConfig")?.string("pageType")
        return id.takeIf { it.startsWith("MPSP") || pageType == PODCAST_PAGE_TYPE }
    }

    private fun parseTwoRowShow(r: JsonObject): PodcastShow? {
        val id = showBrowseId(r.obj("navigationEndpoint")) ?: return null
        val title = r.obj("title")?.runsText() ?: return null
        val art = extractArtworkInfo(r.obj("thumbnailRenderer") ?: r)
        return PodcastShow(id, title, authorFrom(r.obj("subtitle")), art?.url, art?.aspect)
    }

    private fun parseTwoRowEpisode(r: JsonObject): PodcastEpisode? {
        val videoId = r.obj("navigationEndpoint")?.obj("watchEndpoint")?.string("videoId") ?: return null
        if (!isEpisodeEndpoint(r.obj("navigationEndpoint"))) return null
        val title = r.obj("title")?.runsText() ?: return null
        val subtitleRuns = r.obj("subtitle")?.array("runs")
        return PodcastEpisode(
            videoId = videoId,
            title = title,
            showTitle = authorFrom(r.obj("subtitle")),
            showBrowseId = subtitleRuns?.firstNotNullOfOrNull { showBrowseId(it.obj("navigationEndpoint")) },
            artworkUrl = extractArtwork(r.obj("thumbnailRenderer") ?: r),
            artworkAspect = extractArtworkInfo(r.obj("thumbnailRenderer") ?: r)?.aspect,
            durationSeconds = subtitleRuns.texts().firstNotNullOfOrNull(::parseSpokenDuration),
        )
    }

    private fun parseListShow(r: JsonObject): PodcastShow? {
        val id = showBrowseId(r.obj("navigationEndpoint")) ?: return null
        val columns = r.array("flexColumns")
        val title = columns.flexText(0) ?: return null
        val detail = columns?.getOrNull(1)?.obj("musicResponsiveListItemFlexColumnRenderer")?.obj("text")
        val art = extractArtworkInfo(r.obj("thumbnail") ?: r)
        return PodcastShow(id, title, authorFrom(detail), art?.url, art?.aspect)
    }

    private fun parseListEpisode(r: JsonObject): PodcastEpisode? {
        val endpoint = r.obj("navigationEndpoint")
            ?: r.obj("overlay")?.obj("musicItemThumbnailOverlayRenderer")?.obj("content")
                ?.obj("musicPlayButtonRenderer")?.obj("playNavigationEndpoint")
        val videoId = r.obj("playlistItemData")?.string("videoId")
            ?: endpoint?.obj("watchEndpoint")?.string("videoId")
            ?: return null
        val columns = r.array("flexColumns")
        val title = columns.flexText(0) ?: return null
        val detailRuns = columns?.getOrNull(1)?.obj("musicResponsiveListItemFlexColumnRenderer")
            ?.obj("text")?.array("runs")
        val texts = detailRuns.texts()
        val looksLikeEpisode = isEpisodeEndpoint(endpoint) ||
            texts.any { it.equals("Episode", true) } ||
            detailRuns?.any { showBrowseId(it.obj("navigationEndpoint")) != null } == true
        if (!looksLikeEpisode) return null
        val showRun = detailRuns?.firstOrNull { showBrowseId(it.obj("navigationEndpoint")) != null }
        val fixed = r.array("fixedColumns")?.firstOrNull()
            ?.obj("musicResponsiveListItemFixedColumnRenderer")?.obj("text")?.runsText()
        return PodcastEpisode(
            videoId = videoId,
            title = title,
            showTitle = showRun?.string("text") ?: texts.lastOrNull { isMeaningful(it) && parseSpokenDuration(it) == null },
            showBrowseId = showRun?.let { showBrowseId(it.obj("navigationEndpoint")) },
            artworkUrl = extractArtwork(r.obj("thumbnail") ?: r),
            artworkAspect = extractArtworkInfo(r.obj("thumbnail") ?: r)?.aspect,
            durationSeconds = (texts + listOfNotNull(fixed)).firstNotNullOfOrNull(::parseSpokenDuration),
            dateText = texts.firstOrNull { DATE_HINT.containsMatchIn(it) },
        )
    }

    private fun parseMultiRowEpisode(r: JsonObject): PodcastEpisode? {
        val titleRuns = r.obj("title")?.array("runs")
        val videoId = r.obj("onTap")?.obj("watchEndpoint")?.string("videoId")
            ?: titleRuns?.firstOrNull()?.obj("navigationEndpoint")?.obj("watchEndpoint")?.string("videoId")
            ?: return null
        val title = r.obj("title")?.runsText() ?: return null
        val subtitleTexts = r.obj("subtitle")?.array("runs").texts()
        val secondRuns = r.obj("secondTitle")?.array("runs")
        return PodcastEpisode(
            videoId = videoId,
            title = title,
            showTitle = r.obj("secondTitle")?.runsText(),
            showBrowseId = secondRuns?.firstNotNullOfOrNull { showBrowseId(it.obj("navigationEndpoint")) },
            artworkUrl = extractArtwork(r.obj("thumbnail") ?: r),
            artworkAspect = extractArtworkInfo(r.obj("thumbnail") ?: r)?.aspect,
            durationSeconds = subtitleTexts.firstNotNullOfOrNull(::parseSpokenDuration),
            dateText = subtitleTexts.firstOrNull { DATE_HINT.containsMatchIn(it) && parseSpokenDuration(it) == null },
            description = r.obj("description")?.runsText(),
        )
    }

    private fun isEpisodeEndpoint(endpoint: JsonObject?): Boolean =
        endpoint?.obj("watchEndpoint")?.obj("watchEndpointMusicSupportedConfigs")
            ?.obj("watchEndpointMusicConfig")?.string("musicVideoType") == EPISODE_VIDEO_TYPE

    private fun authorFrom(text: JsonObject?): String? {
        val runs = text?.array("runs") ?: return null
        runs.firstOrNull { it.obj("navigationEndpoint")?.obj("browseEndpoint") != null }
            ?.string("text")?.trim()?.takeIf { it.isNotBlank() }?.let { return it }
        return runs.texts().firstOrNull { isMeaningful(it) && parseSpokenDuration(it) == null && !DATE_HINT.containsMatchIn(it) }
    }

    private fun isMeaningful(text: String): Boolean {
        val t = text.trim()
        return t.isNotBlank() && t.any(Char::isLetterOrDigit) && t.lowercase() !in TYPE_LABELS
    }

    private fun continuationToken(root: JsonElement): String? =
        collect(root, "continuationCommand").firstNotNullOfOrNull { it.string("token") }
            ?: collect(root, "nextContinuationData").firstNotNullOfOrNull { it.string("continuation") }

    private data class ArtworkInfo(val url: String, val aspect: Float?)

    private fun extractArtwork(el: JsonElement): String? = extractArtworkInfo(el)?.url

    private fun extractArtworkInfo(el: JsonElement): ArtworkInfo? {
        val thumbs = collect(el, "musicThumbnailRenderer").firstOrNull()?.obj("thumbnail")?.array("thumbnails")
            ?: findThumbnails(el)
            ?: return null
        // Pick the smallest rendition that is still sharp on a card (~400px+), never the
        // full-resolution original: those are several MB and made artwork crawl in.
        // Sized by the shorter side, which sets the card height; the width follows the aspect.
        data class Thumb(val shortSide: Int, val url: String, val aspect: Float?)
        val sized = thumbs.mapNotNull { t ->
            val url = t.string("url") ?: return@mapNotNull null
            val width = t.string("width")?.toIntOrNull() ?: 0
            val height = t.string("height")?.toIntOrNull() ?: width
            val aspect = if (width > 0 && height > 0) width.toFloat() / height else null
            Thumb(minOf(width, height), url, aspect)
        }
        val pick = sized.filter { it.shortSide >= ARTWORK_MIN_WIDTH }.minByOrNull { it.shortSide }
            ?: sized.maxByOrNull { it.shortSide }
            ?: return null
        val url = if (pick.url.startsWith("//")) "https:${pick.url}" else pick.url
        return ArtworkInfo(url, pick.aspect)
    }

    private fun findThumbnails(el: JsonElement): JsonArray? = when (el) {
        is JsonObject -> el.array("thumbnails")?.takeIf { it.isNotEmpty() }
            ?: el.values.firstNotNullOfOrNull(::findThumbnails)
        is JsonArray -> el.firstNotNullOfOrNull(::findThumbnails)
        else -> null
    }

    private fun collect(el: JsonElement, key: String): List<JsonObject> {
        val out = mutableListOf<JsonObject>()
        fun walk(e: JsonElement) {
            when (e) {
                is JsonObject -> e.forEach { (k, v) ->
                    if (k == key && v is JsonObject) out += v
                    walk(v)
                }
                is JsonArray -> e.forEach(::walk)
                else -> Unit
            }
        }
        walk(el)
        return out
    }

    private fun JsonArray?.flexText(index: Int): String? =
        this?.getOrNull(index)?.obj("musicResponsiveListItemFlexColumnRenderer")?.obj("text")?.runsText()

    private fun JsonArray?.texts(): List<String> =
        this?.mapNotNull { it.string("text")?.trim() }?.filter { it.isNotBlank() && it != "•" }.orEmpty()

    private fun JsonObject.runsText(): String? =
        (array("runs")?.joinToString("") { it.string("text").orEmpty() } ?: string("simpleText"))
            ?.trim()?.takeIf { it.isNotBlank() }

    private fun JsonElement.obj(key: String): JsonObject? = (this as? JsonObject)?.get(key) as? JsonObject
    private fun JsonElement.array(key: String): JsonArray? = (this as? JsonObject)?.get(key) as? JsonArray
    private fun JsonElement.string(key: String): String? =
        ((this as? JsonObject)?.get(key) as? JsonPrimitive)?.contentOrNull

    companion object {
        const val PODCASTS_BROWSE_ID = "FEmusic_podcasts"
        private const val HOME_BROWSE_ID = "FEmusic_home"
        private const val PODCASTS_CHIP_PARAMS =
            "ggNCSgQIDBADSgQIDRABSgQIBxABSgQICBABSgQIDhABSgQIChABSgQIAxABSgQIBRABSgQICRABSgQIBBABSgQIBhAB"
        private const val MAX_CATEGORY_PAGES = 8
        const val PODCAST_SHOWS_FILTER = "EgWKAQJQAWoQEBAQCRAEEAMQBRAKEBUQEQ=="
        const val PODCAST_EPISODES_FILTER = "EgWKAQJIAWoQEBAQCRAEEAMQBRAKEBUQEQ=="
        private const val PODCAST_PAGE_TYPE = "MUSIC_PAGE_TYPE_PODCAST_SHOW_DETAIL_PAGE"
        private const val EPISODE_VIDEO_TYPE = "MUSIC_VIDEO_TYPE_PODCAST_EPISODE"
        private const val KEY_RECENT_SHOWS = "recent_shows"
        private const val KEY_RECENT_QUERIES = "recent_queries"
        private const val QUERY_SEPARATOR = "\u001F"
        private const val MAX_RECENT_SHOWS = 12
        private const val MAX_RECENT_QUERIES = 10
        private const val HOME_CACHE_MS = 30 * 60 * 1000L
        private const val ARTWORK_MIN_WIDTH = 400
        private val ITEM_RENDERERS = setOf(
            "musicTwoRowItemRenderer",
            "musicResponsiveListItemRenderer",
            "musicMultiRowListItemRenderer",
        )
        private val TYPE_LABELS = setOf("podcast", "episode", "show", "video", "song")
        private val DATE_HINT = Regex(
            "(?i)\\b(ago|today|yesterday|jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)\\b|\\d{4}"
        )

        /** Parses "1:02:03", "45:10", "1 hr 5 min", "38 min", "50 sec". */
        fun parseSpokenDuration(text: String): Int? {
            val t = text.trim()
            if (Regex("^\\d{1,2}(:\\d{2}){1,2}$").matches(t)) {
                return t.split(':').map { it.toInt() }.fold(0) { acc, p -> acc * 60 + p }
            }
            val h = Regex("(\\d+)\\s*(h|hr|hrs|hour|hours)\\b", RegexOption.IGNORE_CASE).find(t)?.groupValues?.get(1)?.toInt()
            val m = Regex("(\\d+)\\s*(m|min|mins|minute|minutes)\\b", RegexOption.IGNORE_CASE).find(t)?.groupValues?.get(1)?.toInt()
            val s = Regex("(\\d+)\\s*(s|sec|secs|second|seconds)\\b", RegexOption.IGNORE_CASE).find(t)?.groupValues?.get(1)?.toInt()
            if (h == null && m == null && s == null) return null
            return (h ?: 0) * 3600 + (m ?: 0) * 60 + (s ?: 0)
        }
    }
}
